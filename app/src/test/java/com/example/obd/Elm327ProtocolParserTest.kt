package com.example.obd

import com.example.model.ObdPid
import com.example.model.PidStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Elm327ProtocolParserTest {

  @Test
  fun `decode RPM from headerless and CAN ATH1 responses`() {
    // 0x1A 0xF8 = 6904 -> 6904 / 4 = 1726 rpm
    val headerless = Elm327ProtocolParser.decodePid(ObdPid.RPM, "41 0C 1A F8\r\r>")
    assertEquals(PidStatus.LIVE, headerless.status)
    assertEquals("1726", headerless.formattedValue)

    // Compact ATS0 + ATH1 11-bit CAN frame
    val canCompact = Elm327ProtocolParser.decodePid(ObdPid.RPM, "SEARCHING...\r7E804410C1AF8\r>")
    assertEquals(PidStatus.LIVE, canCompact.status)
    assertEquals("1726", canCompact.formattedValue)
  }

  @Test
  fun `decode Speed, Coolant, Intake, Throttle, Load, and Voltage PIDs`() {
    val speed = Elm327ProtocolParser.decodePid(ObdPid.SPEED, "7E8 03 41 0D 5A\r>")
    assertEquals(PidStatus.LIVE, speed.status)
    assertEquals("90", speed.formattedValue)

    // 0x82 = 130 -> 130 - 40 = 90°C
    val coolant = Elm327ProtocolParser.decodePid(ObdPid.COOLANT_TEMP, "48 6B 10 41 05 82 D4\r>")
    assertEquals(PidStatus.LIVE, coolant.status)
    assertEquals("90", coolant.formattedValue)

    // 0x41 = 65 -> 65 - 40 = 25°C
    val intake = Elm327ProtocolParser.decodePid(ObdPid.INTAKE_AIR_TEMP, "410F41\r>")
    assertEquals(PidStatus.LIVE, intake.status)
    assertEquals("25", intake.formattedValue)

    // 0x80 = 128 -> 128 * 100 / 255 = 50.2%
    val throttle = Elm327ProtocolParser.decodePid(ObdPid.THROTTLE_POSITION, "7E803411180\r>")
    assertEquals(PidStatus.LIVE, throttle.status)
    assertEquals("50.2", throttle.formattedValue)

    // 0xFF = 255 -> 100.0%
    val load = Elm327ProtocolParser.decodePid(ObdPid.ENGINE_LOAD, "4104FF\r>")
    assertEquals(PidStatus.LIVE, load.status)
    assertEquals("100.0", load.formattedValue)

    // 0x36 0xB0 = 14000 mV -> 14.00 V
    val voltage = Elm327ProtocolParser.decodePid(ObdPid.CONTROL_MODULE_VOLTAGE, "7E804414236B0\r>")
    assertEquals(PidStatus.LIVE, voltage.status)
    assertEquals("14.00", voltage.formattedValue)
  }

  @Test
  fun `gracefully handle NO DATA, unsupported NRC, and ATRV fallback`() {
    val noData = Elm327ProtocolParser.decodePid(ObdPid.CONTROL_MODULE_VOLTAGE, "0142\rNO DATA\r>")
    assertEquals(PidStatus.NO_DATA, noData.status)
    assertEquals("--", noData.formattedValue)

    val unsupported = Elm327ProtocolParser.decodePid(ObdPid.CONTROL_MODULE_VOLTAGE, "7E8 03 7F 01 12\r>")
    assertEquals(PidStatus.NOT_SUPPORTED, unsupported.status)

    val atrvVolts = Elm327ProtocolParser.parseAtrvVoltage("ATRV\r13.9V\r>")
    assertNotNull(atrvVolts)
    assertEquals(13.9, atrvVolts!!, 0.01)
    assertNull(Elm327ProtocolParser.parseAtrvVoltage("NO DATA"))
  }

  @Test
  fun `decode Mode 03 DTCs across CAN single-frame, ISO-TP multi-frame, and KWP2000`() {
    // CAN single frame with 2 DTCs: P0300 (03 00) and P0115 (01 15)
    val canSingle = Elm327ProtocolParser.decodeStoredDtcs("7E8 06 43 02 03 00 01 15\r>")
    assertTrue(canSingle is Elm327ProtocolParser.DtcReadResult.Success)
    assertEquals(listOf("P0300", "P0115"), (canSingle as Elm327ProtocolParser.DtcReadResult.Success).codes)

    // CAN ISO-TP ELM327 indexed multi-frame with 4 DTCs: P0300, P0115, C0121, U0100
    val isoTpIndexed = Elm327ProtocolParser.decodeStoredDtcs(
      "7E8 0: 43 04 03 00 01 15\r7E8 1: 41 21 C1 00 00 00\r>"
    )
    assertTrue(isoTpIndexed is Elm327ProtocolParser.DtcReadResult.Success)
    assertEquals(
      listOf("P0300", "P0115", "C0121", "U0100"),
      (isoTpIndexed as Elm327ProtocolParser.DtcReadResult.Success).codes
    )

    // KWP2000 6-byte padded response (no count byte): P0130, P0325, 0000
    val kwp = Elm327ProtocolParser.decodeStoredDtcs("48 6B 10 43 01 30 03 25 00 00 AB\r>")
    assertTrue(kwp is Elm327ProtocolParser.DtcReadResult.Success)
    assertEquals(listOf("P0130", "P0325"), (kwp as Elm327ProtocolParser.DtcReadResult.Success).codes)
  }

  @Test
  fun `decode DTC pair bitfields for P, C, B, U codes`() {
    assertEquals("P0300", Elm327ProtocolParser.decodeDtcPair(0x03, 0x00))
    assertEquals("P2138", Elm327ProtocolParser.decodeDtcPair(0x21, 0x38))
    assertEquals("C0121", Elm327ProtocolParser.decodeDtcPair(0x41, 0x21))
    assertEquals("B1004", Elm327ProtocolParser.decodeDtcPair(0x90, 0x04))
    assertEquals("U0100", Elm327ProtocolParser.decodeDtcPair(0xC1, 0x00))
  }

  @Test
  fun `decode Mode 04 clear DTC positive and negative responses`() {
    val okCan = Elm327ProtocolParser.decodeClearDtcResponse("7E8 01 44\r>")
    assertTrue(okCan is Elm327ProtocolParser.ClearDtcResult.Success)

    val okLiteral = Elm327ProtocolParser.decodeClearDtcResponse("OK\r>")
    assertTrue(okLiteral is Elm327ProtocolParser.ClearDtcResult.Success)

    val rejected = Elm327ProtocolParser.decodeClearDtcResponse("7E8 03 7F 04 22\r>")
    assertTrue(rejected is Elm327ProtocolParser.ClearDtcResult.Failure)
  }
}
