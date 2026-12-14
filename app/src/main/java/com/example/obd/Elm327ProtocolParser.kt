package com.example.obd

import com.example.model.ObdPid
import com.example.model.PidReading
import com.example.model.PidStatus
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Pure Kotlin ELM327 / OBD-II (SAE J1979 & J2012) frame parser, PID decoder, and DTC decoder.
 * Handles ATS0/ATS1, ATH0/ATH1 (11-bit CAN, 29-bit CAN, KWP2000/ISO-9141 headers), and ISO-TP multi-frame assembly.
 */
object Elm327ProtocolParser {

  sealed interface ElmError {
    data object NoData : ElmError
    data object UnableToConnect : ElmError
    data class BusOrCanError(val rawLine: String) : ElmError
    data object UnknownCommand : ElmError
    data class NegativeResponse(val serviceId: Int, val nrc: Int, val description: String) : ElmError
  }

  sealed interface ObdPayloadResult {
    data class Success(val frames: List<List<Int>>, val normalizedHex: String) : ObdPayloadResult
    data class Failure(val error: ElmError, val raw: String) : ObdPayloadResult
  }

  sealed interface DtcReadResult {
    data class Success(val codes: List<String>, val rawHex: String) : DtcReadResult
    data class Failure(val error: ElmError, val rawHex: String) : DtcReadResult
  }

  sealed interface ClearDtcResult {
    data class Success(val rawResponse: String) : ClearDtcResult
    data class Failure(val error: ElmError, val rawResponse: String) : ClearDtcResult
  }

  private val hexRegex = Regex("^[0-9A-Fa-f]+$")
  private val atrvRegex = Regex("""(\d+(?:\.\d+)?)\s*V?""", RegexOption.IGNORE_CASE)

  /**
   * Normalizes raw ELM327 text by removing prompts, echoes, and transient status messages like SEARCHING...
   */
  fun cleanRawLines(raw: String, sentCommand: String? = null): List<String> {
    val cleanCmd = sentCommand?.replace("\\s+".toRegex(), "")?.uppercase(Locale.US)
    return raw
      .replace("\r", "\n")
      .replace(">", "")
      .lines()
      .map { it.trim() }
      .filter { line ->
        if (line.isEmpty()) return@filter false
        val upper = line.uppercase(Locale.US)
        if (upper == "SEARCHING..." || upper == "SEARCHING") return@filter false
        if (cleanCmd != null && upper.replace("\\s+".toRegex(), "") == cleanCmd) return@filter false
        true
      }
  }

  fun classifyError(lines: List<String>): ElmError? {
    for (line in lines) {
      val upper = line.uppercase(Locale.US)
      when {
        upper.contains("NO DATA") -> return ElmError.NoData
        upper.contains("UNABLE TO CONNECT") -> return ElmError.UnableToConnect
        upper == "?" -> return ElmError.UnknownCommand
        upper.contains("BUS INIT") && upper.contains("ERROR") -> return ElmError.BusOrCanError(line)
        upper.contains("CAN ERROR") || upper.contains("BUS ERROR") || upper.contains("DATA ERROR") ||
          upper.contains("BUFFER FULL") || upper.contains("STOPPED") -> return ElmError.BusOrCanError(line)
      }
    }
    return null
  }

  /**
   * Extracts OBD response bytes starting from the positive service byte (e.g., 0x41 for mode 01, 0x43 for mode 03).
   * Supports headerless responses, 11-bit CAN (3-char header + PCI), 29-bit CAN (8-char header + PCI),
   * ISO-TP multi-frame (`0:`/`1:` or `10 xx`/`21 xx`), and KWP2000/ISO-9141 headers.
   */
  fun extractObdPayloads(
    raw: String,
    expectedServiceByte: Int,
    expectedPidByte: Int? = null,
    sentCommand: String? = null
  ): ObdPayloadResult {
    val lines = cleanRawLines(raw, sentCommand)
    val normalizedRaw = lines.joinToString(" | ")
    if (lines.isEmpty()) {
      return ObdPayloadResult.Failure(ElmError.NoData, raw.trim())
    }

    classifyError(lines)?.let { err ->
      return ObdPayloadResult.Failure(err, normalizedRaw)
    }

    // Check for negative response (7F <service> <nrc>) anywhere in lines
    for (line in lines) {
      val bytes = parseHexLineToBytes(stripIsoTpLinePrefixAndHeader(line))
      val negIdx = bytes.indexOf(0x7F)
      if (negIdx >= 0 && negIdx + 2 < bytes.size) {
        val reqService = bytes[negIdx + 1]
        val nrc = bytes[negIdx + 2]
        val expectedReq = expectedServiceByte - 0x40
        if (reqService == expectedReq) {
          return ObdPayloadResult.Failure(
            ElmError.NegativeResponse(reqService, nrc, describeNrc(nrc)),
            normalizedRaw
          )
        }
      }
    }

    // Check if lines represent ISO-TP multi-frame CAN segments (either "0:..." or "7E810..." / "7E8 10 ...")
    val reassembledPayloads = tryReassembleMultiFrameLines(lines, expectedServiceByte)
    if (reassembledPayloads.isNotEmpty()) {
      return ObdPayloadResult.Success(reassembledPayloads, normalizedRaw)
    }

    val matchedFrames = mutableListOf<List<Int>>()
    for (line in lines) {
      val payloadBytes = extractSingleFramePayload(line, expectedServiceByte, expectedPidByte)
      if (payloadBytes != null) {
        matchedFrames.add(payloadBytes)
      }
    }

    if (matchedFrames.isEmpty()) {
      // If ELM returned something unexpected (not standard error, not valid positive response)
      return ObdPayloadResult.Failure(ElmError.NoData, normalizedRaw)
    }
    return ObdPayloadResult.Success(matchedFrames, normalizedRaw)
  }

  private fun tryReassembleMultiFrameLines(lines: List<String>, expectedServiceByte: Int): List<List<Int>> {
    // Pattern A: ELM327 formatted ISO-TP lines with optional CAN header, e.g.:
    // "7E8 0: 43 02 03 00 01 15" or "7E80:4302..." or "0:4302..."
    val indexedFrames = mutableMapOf<String, MutableList<Pair<Int, List<Int>>>>()
    val colonRegex = Regex("""^([0-9A-Fa-f]{3}|[0-9A-Fa-f]{8})?\s*([0-9A-Fa-f]):\s*([0-9A-Fa-f\s]+)$""")
    var matchedColon = false
    for (line in lines) {
      val m = colonRegex.matchEntire(line.trim())
      if (m != null) {
        matchedColon = true
        val ecuHeader = m.groupValues[1].ifEmpty { "DEFAULT" }.uppercase(Locale.US)
        val seq = m.groupValues[2].toInt(16)
        val dataBytes = parseHexLineToBytes(m.groupValues[3])
        indexedFrames.getOrPut(ecuHeader) { mutableListOf() }.add(seq to dataBytes)
      }
    }

    if (matchedColon) {
      val results = mutableListOf<List<Int>>()
      for ((_, segments) in indexedFrames) {
        val combined = segments.sortedBy { it.first }.flatMap { it.second }
        // In ELM327 `0:` multiline, sometimes there is a length byte before 43/41 or 43 starts directly at index 0 or 1
        val serviceIdx = findServiceIndex(combined, expectedServiceByte, null)
        if (serviceIdx >= 0) {
          results.add(combined.subList(serviceIdx, combined.size))
        }
      }
      if (results.isNotEmpty()) return results
    }

    // Pattern B: Raw ISO-TP frames when ATH1 is active and ELM327 doesn't strip PCI bytes:
    // First Frame: <header> 10 <len> <data...> (or <header> 1x xx ...)
    // Consecutive Frame: <header> 21 <data...>, <header> 22 <data...>
    val rawIsoTp = mutableMapOf<String, Pair<Int?, MutableList<Int>>>()
    var foundRawIsoTp = false
    for (line in lines) {
      val stripped = stripCanHeader(line) ?: continue
      val header = stripped.first
      val bytes = parseHexLineToBytes(stripped.second)
      if (bytes.size >= 3 && (bytes[0] and 0xF0) == 0x10) {
        // First Frame (PCI 0x10..0x1F)
        val totalLen = ((bytes[0] and 0x0F) shl 8) or bytes[1]
        val data = bytes.drop(2)
        rawIsoTp[header] = totalLen to data.toMutableList()
        foundRawIsoTp = true
      } else if (bytes.size >= 2 && (bytes[0] and 0xF0) == 0x20 && rawIsoTp.containsKey(header)) {
        // Consecutive Frame (PCI 0x20..0x2F)
        rawIsoTp[header]?.second?.addAll(bytes.drop(1))
      }
    }

    if (foundRawIsoTp) {
      val results = mutableListOf<List<Int>>()
      for ((_, pair) in rawIsoTp) {
        val totalLen = pair.first
        val fullData = if (totalLen != null && totalLen > 0 && pair.second.size >= totalLen) {
          pair.second.take(totalLen)
        } else {
          pair.second
        }
        val idx = findServiceIndex(fullData, expectedServiceByte, null)
        if (idx >= 0) {
          results.add(fullData.subList(idx, fullData.size))
        }
      }
      if (results.isNotEmpty()) return results
    }

    return emptyList()
  }

  private fun extractSingleFramePayload(
    line: String,
    expectedServiceByte: Int,
    expectedPidByte: Int?
  ): List<Int>? {
    // 1. Check CAN header (11-bit: 3 hex chars, 29-bit: 8 hex chars) followed by single-frame PCI (0x01..0x07)
    val canStripped = stripCanHeader(line)
    if (canStripped != null) {
      val bytes = parseHexLineToBytes(canStripped.second)
      if (bytes.isNotEmpty()) {
        val pci = bytes[0]
        if (pci in 1..7 && bytes.size >= 1 + pci) {
          val sfData = bytes.subList(1, 1 + pci)
          if (sfData.isNotEmpty() && sfData[0] == expectedServiceByte &&
            (expectedPidByte == null || (sfData.size >= 2 && sfData[1] == expectedPidByte))
          ) {
            return sfData
          }
        }
        // Fallback if CAN header stripped but PCI absent
        val idx = findServiceIndex(bytes, expectedServiceByte, expectedPidByte)
        if (idx >= 0) return bytes.subList(idx, bytes.size)
      }
    }

    // 2. Check KWP2000 / ISO 9141-2 header (e.g., "48 6B 10 41 0C 1A F8 <chk>" or "84 F1 10 41 0C ...")
    val allBytes = parseHexLineToBytes(line)
    if (allBytes.isEmpty()) return null

    // If KWP/ISO9141 header is present (typically 3 header bytes + payload + 1 checksum byte)
    if (allBytes.size >= 5 && isLikelyKwpOrIso9141Header(allBytes)) {
      // Exclude trailing checksum byte
      val withoutChecksum = allBytes.dropLast(1)
      val idx = findServiceIndex(withoutChecksum.drop(3), expectedServiceByte, expectedPidByte)
      if (idx >= 0) {
        return withoutChecksum.drop(3 + idx)
      }
    }

    // 3. Headerless response (e.g. "410C1AF8" or "41 0C 1A F8")
    val idx = findServiceIndex(allBytes, expectedServiceByte, expectedPidByte)
    if (idx >= 0) {
      return allBytes.subList(idx, allBytes.size)
    }

    return null
  }

  private fun isLikelyKwpOrIso9141Header(bytes: List<Int>): Boolean {
    if (bytes.size < 5) return false
    // Standard ISO 9141-2 response header: 48 6B <ECU> ...
    if (bytes[0] == 0x48 && bytes[1] == 0x6B) return true
    // KWP2000 physical/functional response header: 8x F1 <ECU> (x = length 1..7) or C0..FF
    if ((bytes[0] and 0xF0) in listOf(0x80, 0xC0) && bytes[1] == 0xF1) return true
    return false
  }

  private fun stripCanHeader(line: String): Pair<String, String>? {
    val trimmed = line.trim()
    // Spaced format: "7E8 04 41 0C 1A F8" or "18DAF110 04 41 0C 1A F8"
    val spacedMatch = Regex("""^([0-9A-Fa-f]{3}|[0-9A-Fa-f]{8})\s+([0-9A-Fa-f\s]+)$""").matchEntire(trimmed)
    if (spacedMatch != null) {
      return spacedMatch.groupValues[1].uppercase(Locale.US) to spacedMatch.groupValues[2]
    }
    // Compact ATS0 format: "7E804410C1AF8" (3-char header + even number of hex chars)
    // Only treat as 3-char header if total length is odd (3 + 2*N) and >= 7!
    val compact = trimmed.replace("\\s+".toRegex(), "")
    if (hexRegex.matches(compact)) {
      if (compact.length >= 7 && compact.length % 2 == 1) {
        // 11-bit CAN header (3 hex nibbles) + even number of byte nibbles
        return compact.substring(0, 3).uppercase(Locale.US) to compact.substring(3)
      }
      if (compact.length >= 12 && compact.length % 2 == 0 &&
        (compact.startsWith("18DA", ignoreCase = true) || compact.startsWith("18DB", ignoreCase = true))
      ) {
        // 29-bit CAN header (8 hex nibbles)
        return compact.substring(0, 8).uppercase(Locale.US) to compact.substring(8)
      }
    }
    return null
  }

  private fun stripIsoTpLinePrefixAndHeader(line: String): String {
    val canStripped = stripCanHeader(line)
    return canStripped?.second ?: line
  }

  private fun findServiceIndex(
    bytes: List<Int>,
    expectedServiceByte: Int,
    expectedPidByte: Int?
  ): Int {
    for (i in bytes.indices) {
      if (bytes[i] == expectedServiceByte) {
        if (expectedPidByte == null) return i
        if (i + 1 < bytes.size && bytes[i + 1] == expectedPidByte) return i
      }
    }
    return -1
  }

  fun parseHexLineToBytes(hexStr: String): List<Int> {
    val cleaned = hexStr.replace("\\s+".toRegex(), "")
    if (cleaned.length < 2 || !hexRegex.matches(cleaned)) return emptyList()
    val usableLen = cleaned.length - (cleaned.length % 2)
    val bytes = ArrayList<Int>(usableLen / 2)
    var i = 0
    while (i < usableLen) {
      bytes.add(cleaned.substring(i, i + 2).toInt(16))
      i += 2
    }
    return bytes
  }

  fun decodePid(pid: ObdPid, rawResponse: String, timestampMillis: Long = System.currentTimeMillis()): PidReading {
    val extracted = extractObdPayloads(
      raw = rawResponse,
      expectedServiceByte = 0x41,
      expectedPidByte = pid.pidByte,
      sentCommand = pid.command
    )

    return when (extracted) {
      is ObdPayloadResult.Failure -> {
        val status = when (extracted.error) {
          ElmError.NoData -> PidStatus.NO_DATA
          is ElmError.NegativeResponse -> {
            if (extracted.error.nrc == 0x11 || extracted.error.nrc == 0x12 || extracted.error.nrc == 0x31) {
              PidStatus.NOT_SUPPORTED
            } else {
              PidStatus.ERROR
            }
          }
          else -> PidStatus.ERROR
        }
        val note = when (extracted.error) {
          ElmError.NoData -> "No Data / Not Supported"
          ElmError.UnableToConnect -> "ECU Not Connected"
          ElmError.UnknownCommand -> "Adapter rejected command (?)"
          is ElmError.BusOrCanError -> extracted.error.rawLine
          is ElmError.NegativeResponse -> "ECU NRC 0x${extracted.error.nrc.toString(16).uppercase(Locale.US)}: ${extracted.error.description}"
        }
        PidReading(
          pid = pid,
          numericValue = null,
          formattedValue = "--",
          status = status,
          rawHex = extracted.raw,
          statusNote = note,
          updatedAtMillis = timestampMillis
        )
      }

      is ObdPayloadResult.Success -> {
        // Use first matching ECU frame (typically Engine ECM 7E8)
        val frame = extracted.frames.first()
        // frame[0] = 0x41, frame[1] = pidByte, frame[2..] = A, B, C, D
        val dataBytes = frame.drop(2)
        decodePidDataBytes(pid, dataBytes, extracted.normalizedHex, timestampMillis)
      }
    }
  }

  private fun decodePidDataBytes(
    pid: ObdPid,
    data: List<Int>,
    rawHex: String,
    timestampMillis: Long
  ): PidReading {
    if (data.isEmpty()) {
      return PidReading(
        pid = pid,
        status = PidStatus.ERROR,
        rawHex = rawHex,
        statusNote = "Incomplete OBD payload",
        updatedAtMillis = timestampMillis
      )
    }

    val a = data[0]
    val b = data.getOrNull(1)

    return when (pid) {
      ObdPid.RPM -> {
        if (b == null) {
          incompleteReading(pid, rawHex, timestampMillis)
        } else {
          val rpm = ((a * 256) + b) / 4.0
          PidReading(
            pid = pid,
            numericValue = rpm,
            formattedValue = rpm.roundToInt().toString(),
            status = PidStatus.LIVE,
            rawHex = rawHex,
            updatedAtMillis = timestampMillis
          )
        }
      }

      ObdPid.SPEED -> {
        val speed = a.toDouble()
        PidReading(
          pid = pid,
          numericValue = speed,
          formattedValue = a.toString(),
          status = PidStatus.LIVE,
          rawHex = rawHex,
          updatedAtMillis = timestampMillis
        )
      }

      ObdPid.COOLANT_TEMP, ObdPid.INTAKE_AIR_TEMP -> {
        val tempC = (a - 40).toDouble()
        PidReading(
          pid = pid,
          numericValue = tempC,
          formattedValue = (a - 40).toString(),
          status = PidStatus.LIVE,
          rawHex = rawHex,
          updatedAtMillis = timestampMillis
        )
      }

      ObdPid.THROTTLE_POSITION, ObdPid.ENGINE_LOAD -> {
        val pct = (a * 100.0) / 255.0
        PidReading(
          pid = pid,
          numericValue = pct,
          formattedValue = String.format(Locale.US, "%.1f", pct),
          status = PidStatus.LIVE,
          rawHex = rawHex,
          updatedAtMillis = timestampMillis
        )
      }

      ObdPid.CONTROL_MODULE_VOLTAGE -> {
        if (b == null) {
          incompleteReading(pid, rawHex, timestampMillis)
        } else {
          val volts = ((a * 256) + b) / 1000.0
          PidReading(
            pid = pid,
            numericValue = volts,
            formattedValue = String.format(Locale.US, "%.2f", volts),
            status = PidStatus.LIVE,
            rawHex = rawHex,
            updatedAtMillis = timestampMillis
          )
        }
      }
    }
  }

  private fun incompleteReading(pid: ObdPid, rawHex: String, timestampMillis: Long) = PidReading(
    pid = pid,
    status = PidStatus.ERROR,
    rawHex = rawHex,
    statusNote = "Expected 2 data bytes",
    updatedAtMillis = timestampMillis
  )

  /**
   * Parses voltage string returned by ELM327 `ATRV` (e.g., "14.2V" -> 14.2)
   */
  fun parseAtrvVoltage(rawResponse: String): Double? {
    val lines = cleanRawLines(rawResponse, "ATRV")
    for (line in lines) {
      val match = atrvRegex.find(line)
      if (match != null) {
        return match.groupValues[1].toDoubleOrNull()
      }
    }
    return null
  }

  /**
   * Decodes Mode 03 (Stored DTCs) response into standard 5-character codes like P0300, P0115, U0100.
   */
  fun decodeStoredDtcs(rawResponse: String, sentCommand: String = "03"): DtcReadResult {
    val extracted = extractObdPayloads(
      raw = rawResponse,
      expectedServiceByte = 0x43,
      expectedPidByte = null,
      sentCommand = sentCommand
    )

    return when (extracted) {
      is ObdPayloadResult.Failure -> {
        // Note: on some ECUs, 0 stored DTCs returns NO DATA
        DtcReadResult.Failure(extracted.error, extracted.raw)
      }

      is ObdPayloadResult.Success -> {
        val codes = linkedSetOf<String>()
        for (frame in extracted.frames) {
          // frame[0] == 0x43
          val payload = frame.drop(1)
          if (payload.isEmpty()) continue

          // SAE J1979 CAN (ISO 15765) Mode 03 includes DTC count byte: [count, hi1, lo1, hi2, lo2, ...]
          // KWP2000 / ISO 9141-2 Mode 03 often omits count byte: [hi1, lo1, hi2, lo2, hi3, lo3] (always even length, 6 bytes padded with 00)
          val dtcBytes: List<Int> = if (payload.size % 2 == 1) {
            // Odd remaining bytes => first byte is DTC count (CAN standard)
            val count = payload[0]
            val pairs = payload.drop(1)
            if (count == 0) emptyList() else pairs.take(count * 2)
          } else {
            // Even remaining bytes => could be KWP (no count byte) or CAN if count+padding happened to be even.
            // Check heuristic: in CAN, payload[0] is count and last byte might be trailing, or if count*2 + 1 == payload.size it would be odd!
            // Since each DTC is 2 bytes, 1 count byte + 2*N bytes is ALWAYS odd!
            // Therefore even length in Mode 03 is KWP/ISO9141 (no count byte).
            payload
          }

          var idx = 0
          while (idx + 1 < dtcBytes.size) {
            val high = dtcBytes[idx]
            val low = dtcBytes[idx + 1]
            if (high != 0 || low != 0) {
              codes.add(decodeDtcPair(high, low))
            }
            idx += 2
          }
        }
        DtcReadResult.Success(codes.toList(), extracted.normalizedHex)
      }
    }
  }

  /**
   * Decodes a 2-byte SAE J2012 DTC pair into a 5-character diagnostic code (e.g. 0x03, 0x00 -> "P0300").
   */
  fun decodeDtcPair(highByte: Int, lowByte: Int): String {
    val systemChar = when ((highByte shr 6) and 0x03) {
      0 -> 'P'
      1 -> 'C'
      2 -> 'B'
      else -> 'U'
    }
    val secondDigit = (highByte shr 4) and 0x03
    val thirdDigit = highByte and 0x0F
    val fourthDigit = (lowByte shr 4) and 0x0F
    val fifthDigit = lowByte and 0x0F
    return String.format(
      Locale.US,
      "%c%d%X%X%X",
      systemChar,
      secondDigit,
      thirdDigit,
      fourthDigit,
      fifthDigit
    )
  }

  /**
   * Parses Mode 04 (Clear DTCs) response. Positive response is 0x44 (or OK on some adapters).
   */
  fun decodeClearDtcResponse(rawResponse: String): ClearDtcResult {
    val lines = cleanRawLines(rawResponse, "04")
    val normalized = lines.joinToString(" | ")
    if (lines.isEmpty()) {
      return ClearDtcResult.Failure(ElmError.NoData, rawResponse.trim())
    }
    val extracted = extractObdPayloads(rawResponse, expectedServiceByte = 0x44, sentCommand = "04")
    return when (extracted) {
      is ObdPayloadResult.Success -> ClearDtcResult.Success(normalized)
      is ObdPayloadResult.Failure -> {
        if (lines.any { it.equals("OK", ignoreCase = true) }) {
          ClearDtcResult.Success(normalized)
        } else {
          ClearDtcResult.Failure(extracted.error, normalized)
        }
      }
    }
  }

  private fun describeNrc(nrc: Int): String = when (nrc) {
    0x11 -> "Service not supported"
    0x12 -> "Sub-function / PID not supported"
    0x13 -> "Incorrect message length"
    0x22 -> "Conditions not correct (check ignition ON / engine OFF)"
    0x31 -> "Request out of range"
    0x33 -> "Security access denied"
    0x78 -> "Response pending"
    else -> "ECU rejected request"
  }
}
