package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.OfflineAssetRepository
import com.example.data.ProfilePreferencesRepository
import com.example.model.BluetoothDeviceInfo
import com.example.model.ConnectionState
import com.example.model.ObdPid
import com.example.model.PidReading
import com.example.model.PidStatus
import com.example.model.ResolvedDtc
import com.example.model.TerminalEntry
import com.example.model.VehicleProfile
import com.example.obd.Elm327ProtocolParser
import com.example.obd.ObdBluetoothManager
import java.util.Locale
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class DtcUiState(
  val isBusy: Boolean = false,
  val statusMessage: String = "Ready to scan stored fault codes (Mode 03).",
  val rawEcuResponse: String = "",
  val faults: List<ResolvedDtc> = emptyList(),
  val lastActionWasError: Boolean = false,
  val dictionaryCount: Int = 0
)

data class TelemetryUiState(
  val isPolling: Boolean = false,
  val pollingIntervalMs: Long = 500L,
  val showRawHex: Boolean = false,
  val readings: Map<ObdPid, PidReading> = ObdPid.entries.associateWith { PidReading(pid = it) }
)

class DiagnosticsViewModel(application: Application) : AndroidViewModel(application) {

  private val assetRepository = OfflineAssetRepository(application)
  private val prefsRepository = ProfilePreferencesRepository(application)
  val bluetoothManager = ObdBluetoothManager(application)

  private val _baseProfile = MutableStateFlow<VehicleProfile?>(null)

  val vehicleProfile: StateFlow<VehicleProfile?> = combine(
    _baseProfile,
    prefsRepository.overridesFlow
  ) { base, overrides ->
    base?.copy(
      defaultProtocol = overrides.selectedProtocol ?: base.defaultProtocol,
      customHeader = overrides.customHeader ?: base.customHeader,
      ecuNotes = overrides.ecuNotes ?: base.ecuNotes,
      defaultPollingIntervalMs = overrides.pollingIntervalMs ?: base.defaultPollingIntervalMs
    )
  }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

  val connectionState: StateFlow<ConnectionState> = bluetoothManager.connectionState
  val bondedDevices: StateFlow<List<BluetoothDeviceInfo>> = bluetoothManager.bondedDevices
  val discoveredDevices: StateFlow<List<BluetoothDeviceInfo>> = bluetoothManager.discoveredDevices
  val isScanning: StateFlow<Boolean> = bluetoothManager.isScanning
  val terminalLogs: StateFlow<List<TerminalEntry>> = bluetoothManager.terminalLogs

  private val _selectedDevice = MutableStateFlow<BluetoothDeviceInfo?>(null)
  val selectedDevice: StateFlow<BluetoothDeviceInfo?> = _selectedDevice.asStateFlow()

  private val _hasBtPermissions = MutableStateFlow(false)
  val hasBtPermissions: StateFlow<Boolean> = _hasBtPermissions.asStateFlow()

  private val _isBtEnabled = MutableStateFlow(false)
  val isBtEnabled: StateFlow<Boolean> = _isBtEnabled.asStateFlow()

  private val _telemetryState = MutableStateFlow(TelemetryUiState())
  val telemetryState: StateFlow<TelemetryUiState> = _telemetryState.asStateFlow()

  private val _dtcState = MutableStateFlow(DtcUiState())
  val dtcState: StateFlow<DtcUiState> = _dtcState.asStateFlow()

  private val _manualDtcLookup = MutableStateFlow<ResolvedDtc?>(null)
  val manualDtcLookup: StateFlow<ResolvedDtc?> = _manualDtcLookup.asStateFlow()

  private var pollingJob: Job? = null

  init {
    viewModelScope.launch {
      val profile = assetRepository.loadDefaultDenaPlusProfile()
      _baseProfile.value = profile
      val dict = assetRepository.loadDtcDictionary()
      _dtcState.update { it.copy(dictionaryCount = dict.size) }
    }

    viewModelScope.launch {
      prefsRepository.overridesFlow.collect { overrides ->
        overrides.pollingIntervalMs?.let { interval ->
          _telemetryState.update { it.copy(pollingIntervalMs = interval) }
        }
        val lastAddr = overrides.lastDeviceAddress
        if (lastAddr != null && _selectedDevice.value == null) {
          bondedDevices.value.firstOrNull { it.address == lastAddr }?.let {
            _selectedDevice.value = it
          }
        }
      }
    }

    viewModelScope.launch {
      connectionState.collect { state ->
        if (state !is ConnectionState.Connected && pollingJob != null) {
          stopPolling()
        }
      }
    }

    refreshEnvironmentState()
  }

  fun refreshEnvironmentState() {
    val hasPerms = bluetoothManager.hasConnectPermission()
    _hasBtPermissions.value = hasPerms
    _isBtEnabled.value = bluetoothManager.isBluetoothEnabled()
    if (hasPerms) {
      bluetoothManager.refreshBondedDevices()
      if (_selectedDevice.value == null && bluetoothManager.bondedDevices.value.isNotEmpty()) {
        _selectedDevice.value = bluetoothManager.bondedDevices.value.first()
      }
    }
  }

  fun requiredBluetoothPermissions(): Array<String> {
    return bluetoothManager.requiredRuntimePermissions().toTypedArray()
  }

  fun selectDevice(device: BluetoothDeviceInfo) {
    _selectedDevice.value = device
    viewModelScope.launch {
      prefsRepository.saveLastDeviceAddress(device.address)
    }
  }

  fun startDiscovery() {
    bluetoothManager.startDiscovery()
  }

  fun stopDiscovery() {
    bluetoothManager.stopDiscovery()
  }

  fun connectSelected() {
    val device = _selectedDevice.value ?: return
    val profile = vehicleProfile.value ?: return
    viewModelScope.launch {
      bluetoothManager.connectAndInitialize(device, profile)
    }
  }

  fun disconnect() {
    stopPolling()
    bluetoothManager.disconnect()
  }

  fun saveProfileSettings(protocol: String, customHeader: String, ecuNotes: String) {
    viewModelScope.launch {
      prefsRepository.saveProfileSettings(protocol, customHeader, ecuNotes)
      bluetoothManager.appendSystemNote(
        "Updated دنا پلاس profile: protocol=$protocol, header=${customHeader.ifBlank { "default" }}"
      )
    }
  }

  fun setPollingInterval(intervalMs: Long) {
    _telemetryState.update { it.copy(pollingIntervalMs = intervalMs) }
    viewModelScope.launch {
      prefsRepository.savePollingInterval(intervalMs)
    }
  }

  fun toggleShowRawHex(show: Boolean) {
    _telemetryState.update { it.copy(showRawHex = show) }
  }

  fun togglePolling() {
    if (_telemetryState.value.isPolling) {
      stopPolling()
    } else {
      startPolling()
    }
  }

  fun startPolling() {
    if (connectionState.value !is ConnectionState.Connected) return
    if (pollingJob?.isActive == true) return

    _telemetryState.update { it.copy(isPolling = true) }
    pollingJob = viewModelScope.launch {
      while (isActive && connectionState.value is ConnectionState.Connected) {
        val pids = ObdPid.entries
        for (pid in pids) {
          if (!isActive || connectionState.value !is ConnectionState.Connected) break
          val result = bluetoothManager.sendCommand(pid.command, timeoutMs = 2500L)
          result.onSuccess { raw ->
            var reading = Elm327ProtocolParser.decodePid(pid, raw)

            // Fallback for 0142 Control Module Voltage via adapter ATRV
            if (pid == ObdPid.CONTROL_MODULE_VOLTAGE &&
              (reading.status == PidStatus.NO_DATA || reading.status == PidStatus.NOT_SUPPORTED)
            ) {
              val atrvResult = bluetoothManager.sendCommand("ATRV", timeoutMs = 1500L)
              val fallbackVolts = atrvResult.getOrNull()?.let { Elm327ProtocolParser.parseAtrvVoltage(it) }
              if (fallbackVolts != null) {
                reading = reading.copy(
                  numericValue = fallbackVolts,
                  formattedValue = String.format(Locale.US, "%.2f", fallbackVolts),
                  status = PidStatus.LIVE,
                  rawHex = "ATRV -> ${atrvResult.getOrNull()?.trim().orEmpty()}",
                  statusNote = "Fallback via ELM327 ATRV (0142 unsupported)"
                )
              }
            }

            _telemetryState.update { state ->
              val nextMap = state.readings.toMutableMap()
              nextMap[pid] = reading
              state.copy(readings = nextMap)
            }
          }.onFailure { err ->
            _telemetryState.update { state ->
              val nextMap = state.readings.toMutableMap()
              nextMap[pid] = PidReading(
                pid = pid,
                status = PidStatus.ERROR,
                statusNote = err.message ?: "Read failed"
              )
              state.copy(readings = nextMap)
            }
          }
          delay(25)
        }
        delay(_telemetryState.value.pollingIntervalMs)
      }
      _telemetryState.update { it.copy(isPolling = false) }
    }
  }

  fun stopPolling() {
    pollingJob?.cancel()
    pollingJob = null
    _telemetryState.update { it.copy(isPolling = false) }
  }

  fun readStoredDtcs() {
    if (connectionState.value !is ConnectionState.Connected) {
      _dtcState.update {
        it.copy(
          statusMessage = "Connect to your Dena Plus OBD-II adapter first.",
          lastActionWasError = true
        )
      }
      return
    }
    val wasPolling = _telemetryState.value.isPolling
    if (wasPolling) stopPolling()

    viewModelScope.launch {
      _dtcState.update { it.copy(isBusy = true, statusMessage = "Reading stored DTCs (Mode 03)...") }
      val result = bluetoothManager.sendCommand("03", timeoutMs = 4500L)
      result.onSuccess { raw ->
        when (val decoded = Elm327ProtocolParser.decodeStoredDtcs(raw)) {
          is Elm327ProtocolParser.DtcReadResult.Success -> {
            val resolved = decoded.codes.map { assetRepository.resolveDtc(it) }
            val msg = if (resolved.isEmpty()) {
              "ECU responded: 0 stored fault codes."
            } else {
              "Found ${resolved.size} stored fault code(s)."
            }
            _dtcState.update {
              it.copy(
                isBusy = false,
                statusMessage = msg,
                rawEcuResponse = decoded.rawHex,
                faults = resolved,
                lastActionWasError = false
              )
            }
          }

          is Elm327ProtocolParser.DtcReadResult.Failure -> {
            if (decoded.error == Elm327ProtocolParser.ElmError.NoData) {
              _dtcState.update {
                it.copy(
                  isBusy = false,
                  statusMessage = "ECU returned NO DATA (typically means 0 stored fault codes).",
                  rawEcuResponse = decoded.rawHex,
                  faults = emptyList(),
                  lastActionWasError = false
                )
              }
            } else {
              _dtcState.update {
                it.copy(
                  isBusy = false,
                  statusMessage = "Failed to read DTCs: ${decoded.error}",
                  rawEcuResponse = decoded.rawHex,
                  lastActionWasError = true
                )
              }
            }
          }
        }
      }.onFailure { err ->
        _dtcState.update {
          it.copy(
            isBusy = false,
            statusMessage = "Bluetooth read error: ${err.message}",
            lastActionWasError = true
          )
        }
      }
    }
  }

  fun clearDtcs() {
    if (connectionState.value !is ConnectionState.Connected) return
    if (_telemetryState.value.isPolling) stopPolling()

    viewModelScope.launch {
      _dtcState.update { it.copy(isBusy = true, statusMessage = "Sending Clear DTCs command (Mode 04)...") }
      val result = bluetoothManager.sendCommand("04", timeoutMs = 4500L)
      result.onSuccess { raw ->
        when (val parsed = Elm327ProtocolParser.decodeClearDtcResponse(raw)) {
          is Elm327ProtocolParser.ClearDtcResult.Success -> {
            _dtcState.update {
              it.copy(
                isBusy = false,
                statusMessage = "ECU accepted Clear DTCs (04). MIL reset requested.",
                rawEcuResponse = parsed.rawResponse,
                faults = emptyList(),
                lastActionWasError = false
              )
            }
          }

          is Elm327ProtocolParser.ClearDtcResult.Failure -> {
            val detail = when (val err = parsed.error) {
              is Elm327ProtocolParser.ElmError.NegativeResponse -> err.description
              else -> err.toString()
            }
            _dtcState.update {
              it.copy(
                isBusy = false,
                statusMessage = "Clear DTCs rejected: $detail",
                rawEcuResponse = parsed.rawResponse,
                lastActionWasError = true
              )
            }
          }
        }
      }.onFailure { err ->
        _dtcState.update {
          it.copy(
            isBusy = false,
            statusMessage = "Clear command failed: ${err.message}",
            lastActionWasError = true
          )
        }
      }
    }
  }

  fun lookupOfflineDtcCode(query: String) {
    val cleaned = query.trim().uppercase(Locale.US)
    if (cleaned.length < 4) {
      _manualDtcLookup.value = null
      return
    }
    viewModelScope.launch {
      _manualDtcLookup.value = assetRepository.resolveDtc(cleaned)
    }
  }

  fun sendRawTerminalCommand(command: String) {
    val clean = command.trim()
    if (clean.isEmpty()) return
    if (connectionState.value !is ConnectionState.Connected) {
      bluetoothManager.appendSystemNote("Not connected: connect to an ELM327 adapter before sending '$clean'.")
      return
    }
    viewModelScope.launch {
      bluetoothManager.sendCommand(clean, timeoutMs = 4500L)
    }
  }

  fun clearTerminalLogs() {
    bluetoothManager.clearLogs()
  }

  fun buildExportLogText(): String {
    val profile = vehicleProfile.value
    val header = buildString {
      appendLine("=== Dena Diag (دنا پلاس) Offline OBD-II Session Log ===")
      appendLine("Vehicle: ${profile?.displayNameEn ?: "Dena Plus"} (${profile?.displayNameFa ?: "دنا پلاس"})")
      appendLine("Protocol Setting: ${profile?.defaultProtocol ?: "ATSP0"}")
      appendLine("Connection State: ${connectionState.value}")
      appendLine("--------------------------------------------------------")
    }
    val lines = terminalLogs.value.joinToString("\n") { entry ->
      "[${entry.timestamp}] ${entry.direction.name.padEnd(3)} | ${entry.payload}"
    }
    return header + lines + "\n"
  }

  override fun onCleared() {
    super.onCleared()
    stopPolling()
    bluetoothManager.release()
  }
}
