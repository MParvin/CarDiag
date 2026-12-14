package com.example.model

import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = false)
data class ProtocolOption(
  val code: String,
  val label: String,
  val description: String
)

@JsonClass(generateAdapter = false)
data class CustomPidDefinition(
  val id: String,
  val enabled: Boolean = false,
  val nameEn: String,
  val nameFa: String,
  val command: String,
  val header: String = "",
  val unit: String = "",
  val formulaHint: String = ""
)

@JsonClass(generateAdapter = false)
data class VehicleProfile(
  val profileId: String,
  val displayNameFa: String,
  val displayNameEn: String,
  val engineFamily: String,
  val defaultProtocol: String,
  val supportedProtocols: List<ProtocolOption>,
  val customHeader: String = "",
  val ecuNotes: String = "",
  val initSequence: List<String> = listOf("ATZ", "ATE0", "ATL0", "ATS0", "ATH1"),
  val defaultPollingIntervalMs: Long = 500L,
  val customPids: List<CustomPidDefinition> = emptyList()
)

@JsonClass(generateAdapter = false)
data class DtcDictionaryEntry(
  val code: String,
  val system: String,
  val severity: String,
  val titleEn: String,
  val titleFa: String,
  val hintFa: String
)

@JsonClass(generateAdapter = false)
data class DtcDictionaryFile(
  val version: String,
  val sourceNote: String,
  val codes: List<DtcDictionaryEntry>
)

data class ResolvedDtc(
  val code: String,
  val system: String,
  val severity: String,
  val titleEn: String,
  val titleFa: String,
  val hintFa: String,
  val isKnownInDictionary: Boolean
)

data class BluetoothDeviceInfo(
  val name: String,
  val address: String,
  val isBonded: Boolean
)

sealed interface ConnectionState {
  data object Disconnected : ConnectionState
  data class Connecting(val deviceName: String, val address: String) : ConnectionState
  data class Initializing(val stepLabel: String) : ConnectionState
  data class Connected(
    val deviceName: String,
    val address: String,
    val detectedProtocol: String,
    val adapterIdentity: String,
    val adapterVoltage: String
  ) : ConnectionState
  data class Error(val message: String, val details: String? = null) : ConnectionState
}

enum class ObdPid(
  val command: String,
  val pidByte: Int,
  val titleEn: String,
  val titleFa: String,
  val unit: String,
  val minRange: Float,
  val maxRange: Float,
  val fallbackNote: String? = null
) {
  RPM(
    command = "010C",
    pidByte = 0x0C,
    titleEn = "Engine RPM",
    titleFa = "دور موتور",
    unit = "rpm",
    minRange = 0f,
    maxRange = 7500f
  ),
  SPEED(
    command = "010D",
    pidByte = 0x0D,
    titleEn = "Vehicle Speed",
    titleFa = "سرعت خودرو",
    unit = "km/h",
    minRange = 0f,
    maxRange = 240f
  ),
  COOLANT_TEMP(
    command = "0105",
    pidByte = 0x05,
    titleEn = "Coolant Temp",
    titleFa = "دمای آب موتور",
    unit = "°C",
    minRange = -40f,
    maxRange = 130f
  ),
  INTAKE_AIR_TEMP(
    command = "010F",
    pidByte = 0x0F,
    titleEn = "Intake Air Temp",
    titleFa = "دمای هوای ورودی",
    unit = "°C",
    minRange = -40f,
    maxRange = 90f
  ),
  THROTTLE_POSITION(
    command = "0111",
    pidByte = 0x11,
    titleEn = "Throttle Position",
    titleFa = "موقعیت دریچه گاز",
    unit = "%",
    minRange = 0f,
    maxRange = 100f
  ),
  ENGINE_LOAD(
    command = "0104",
    pidByte = 0x04,
    titleEn = "Engine Load",
    titleFa = "بار محاسبه‌شده موتور",
    unit = "%",
    minRange = 0f,
    maxRange = 100f
  ),
  CONTROL_MODULE_VOLTAGE(
    command = "0142",
    pidByte = 0x42,
    titleEn = "Control Module Voltage",
    titleFa = "ولتاژ یونیت / باتری",
    unit = "V",
    minRange = 9f,
    maxRange = 16f,
    fallbackNote = "If PID 0142 is unsupported on this ECU, adapter ATRV voltage is shown as fallback."
  )
}

enum class PidStatus {
  IDLE,
  LIVE,
  NO_DATA,
  NOT_SUPPORTED,
  ERROR
}

data class PidReading(
  val pid: ObdPid,
  val numericValue: Double? = null,
  val formattedValue: String = "--",
  val status: PidStatus = PidStatus.IDLE,
  val rawHex: String = "",
  val statusNote: String? = null,
  val updatedAtMillis: Long = 0L
)

enum class TerminalDirection {
  TX,
  RX,
  SYS,
  ERR
}

data class TerminalEntry(
  val id: Long,
  val timestamp: String,
  val direction: TerminalDirection,
  val payload: String
)
