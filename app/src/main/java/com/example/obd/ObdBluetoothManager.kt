package com.example.obd

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.model.BluetoothDeviceInfo
import com.example.model.ConnectionState
import com.example.model.TerminalDirection
import com.example.model.TerminalEntry
import com.example.model.VehicleProfile
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

/**
 * Thread-safe Bluetooth Classic SPP (RFCOMM) manager and serialized ELM327 session controller.
 * Ensures zero overlapping TX/RX commands via a Mutex-guarded command queue on Dispatchers.IO.
 */
class ObdBluetoothManager(private val context: Context) {

  companion object {
    val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    private const val DEFAULT_COMMAND_TIMEOUT_MS = 3500L
    private const val RESET_TIMEOUT_MS = 5000L
    private const val MAX_TERMINAL_LOG_SIZE = 400
  }

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val commandMutex = Mutex()
  private val logCounter = AtomicLong(1L)
  private val timeFormatter = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)

  private val bluetoothManager: BluetoothManager? =
    context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
  private val bluetoothAdapter: BluetoothAdapter?
    get() = bluetoothManager?.adapter

  private var socket: BluetoothSocket? = null
  private var inputStream: InputStream? = null
  private var outputStream: OutputStream? = null

  private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
  val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

  private val _bondedDevices = MutableStateFlow<List<BluetoothDeviceInfo>>(emptyList())
  val bondedDevices: StateFlow<List<BluetoothDeviceInfo>> = _bondedDevices.asStateFlow()

  private val _discoveredDevices = MutableStateFlow<List<BluetoothDeviceInfo>>(emptyList())
  val discoveredDevices: StateFlow<List<BluetoothDeviceInfo>> = _discoveredDevices.asStateFlow()

  private val _isScanning = MutableStateFlow(false)
  val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

  private val _terminalLogs = MutableStateFlow<List<TerminalEntry>>(emptyList())
  val terminalLogs: StateFlow<List<TerminalEntry>> = _terminalLogs.asStateFlow()

  private var discoveryReceiverRegistered = false

  private val discoveryReceiver = object : BroadcastReceiver() {
    @SuppressLint("MissingPermission")
    override fun onReceive(ctx: Context?, intent: Intent?) {
      when (intent?.action) {
        BluetoothDevice.ACTION_FOUND -> {
          if (!hasScanPermission()) return
          val device: BluetoothDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
          } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
          }
          device?.let { btDevice ->
            val info = BluetoothDeviceInfo(
              name = safeDeviceName(btDevice),
              address = btDevice.address ?: return@let,
              isBonded = btDevice.bondState == BluetoothDevice.BOND_BONDED
            )
            _discoveredDevices.update { current ->
              if (current.any { it.address == info.address }) current else current + info
            }
          }
        }
        BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
          _isScanning.value = false
        }
      }
    }
  }

  fun isBluetoothSupported(): Boolean = bluetoothAdapter != null

  fun isBluetoothEnabled(): Boolean = bluetoothAdapter?.isEnabled == true

  fun hasConnectPermission(): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      ContextCompat.checkSelfPermission(context, android.Manifest.permission.BLUETOOTH_CONNECT) ==
        PackageManager.PERMISSION_GRANTED
    } else {
      true
    }
  }

  fun hasScanPermission(): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      ContextCompat.checkSelfPermission(context, android.Manifest.permission.BLUETOOTH_SCAN) ==
        PackageManager.PERMISSION_GRANTED
    } else {
      ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED
    }
  }

  fun requiredRuntimePermissions(): List<String> {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      listOf(
        android.Manifest.permission.BLUETOOTH_CONNECT,
        android.Manifest.permission.BLUETOOTH_SCAN
      )
    } else {
      listOf(android.Manifest.permission.ACCESS_FINE_LOCATION)
    }
  }

  @SuppressLint("MissingPermission")
  fun refreshBondedDevices() {
    if (!hasConnectPermission() || bluetoothAdapter == null) {
      _bondedDevices.value = emptyList()
      return
    }
    val devices = bluetoothAdapter?.bondedDevices
      ?.map { device ->
        BluetoothDeviceInfo(
          name = safeDeviceName(device),
          address = device.address,
          isBonded = true
        )
      }
      ?.sortedBy { it.name }
      .orEmpty()
    _bondedDevices.value = devices
  }

  @SuppressLint("MissingPermission")
  fun startDiscovery() {
    val adapter = bluetoothAdapter ?: return
    if (!adapter.isEnabled || !hasScanPermission()) return

    registerDiscoveryReceiverIfNeeded()
    _discoveredDevices.value = emptyList()
    if (adapter.isDiscovering) {
      adapter.cancelDiscovery()
    }
    _isScanning.value = adapter.startDiscovery()
    if (!_isScanning.value) {
      appendLog(TerminalDirection.ERR, "Failed to start Bluetooth discovery.")
    } else {
      appendLog(TerminalDirection.SYS, "Scanning for nearby Bluetooth Classic OBD-II adapters...")
    }
  }

  @SuppressLint("MissingPermission")
  fun stopDiscovery() {
    val adapter = bluetoothAdapter ?: return
    if (hasScanPermission() && adapter.isDiscovering) {
      adapter.cancelDiscovery()
    }
    _isScanning.value = false
  }

  private fun registerDiscoveryReceiverIfNeeded() {
    if (discoveryReceiverRegistered) return
    val filter = IntentFilter().apply {
      addAction(BluetoothDevice.ACTION_FOUND)
      addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
    }
    ContextCompat.registerReceiver(
      context,
      discoveryReceiver,
      filter,
      ContextCompat.RECEIVER_NOT_EXPORTED
    )
    discoveryReceiverRegistered = true
  }

  @SuppressLint("MissingPermission")
  suspend fun connectAndInitialize(
    deviceInfo: BluetoothDeviceInfo,
    profile: VehicleProfile
  ) = withContext(Dispatchers.IO) {
    if (bluetoothAdapter == null) {
      _connectionState.value = ConnectionState.Error("Bluetooth hardware not available on this device.")
      return@withContext
    }
    if (!isBluetoothEnabled()) {
      _connectionState.value = ConnectionState.Error("Bluetooth is turned off. Please enable Bluetooth.")
      return@withContext
    }
    if (!hasConnectPermission()) {
      _connectionState.value = ConnectionState.Error("BLUETOOTH_CONNECT permission is required.")
      return@withContext
    }

    stopDiscovery()
    closeSocketQuietly()

    _connectionState.value = ConnectionState.Connecting(deviceInfo.name, deviceInfo.address)
    appendLog(TerminalDirection.SYS, "Connecting to ${deviceInfo.name} (${deviceInfo.address}) via SPP...")

    val btSocket = try {
      val remoteDevice = bluetoothAdapter!!.getRemoteDevice(deviceInfo.address)
      val createdSocket = remoteDevice.createRfcommSocketToServiceRecord(SPP_UUID)
      createdSocket.connect()
      createdSocket
    } catch (primaryEx: IOException) {
      appendLog(TerminalDirection.ERR, "Primary RFCOMM failed (${primaryEx.message}); trying fallback channel...")
      try {
        val remoteDevice = bluetoothAdapter!!.getRemoteDevice(deviceInfo.address)
        val fallbackMethod = remoteDevice.javaClass.getMethod("createRfcommSocket", Int::class.javaPrimitiveType)
        val fallbackSocket = fallbackMethod.invoke(remoteDevice, 1) as BluetoothSocket
        fallbackSocket.connect()
        fallbackSocket
      } catch (fallbackEx: Exception) {
        val msg = "Unable to open SPP connection to ${deviceInfo.name}"
        appendLog(TerminalDirection.ERR, "$msg: ${fallbackEx.message}")
        _connectionState.value = ConnectionState.Error(msg, fallbackEx.message)
        closeSocketQuietly()
        return@withContext
      }
    }

    socket = btSocket
    inputStream = btSocket.inputStream
    outputStream = btSocket.outputStream

    // Run safe ELM327 initialization sequence
    try {
      _connectionState.value = ConnectionState.Initializing("Resetting ELM327 (ATZ)...")
      val atzResponse = initializeWithRetry("ATZ", timeoutMs = RESET_TIMEOUT_MS, retries = 1)
      delay(250)

      val initCommands = listOf(
        "ATE0" to "Disabling echo (ATE0)...",
        "ATL0" to "Disabling linefeeds (ATL0)...",
        "ATS0" to "Compact spacing (ATS0)...",
        "ATH1" to "Enabling ECU headers (ATH1)...",
        profile.defaultProtocol to "Setting protocol (${profile.defaultProtocol})..."
      )

      for ((cmd, stepLabel) in initCommands) {
        _connectionState.value = ConnectionState.Initializing(stepLabel)
        val resp = sendCommandInternal(cmd, DEFAULT_COMMAND_TIMEOUT_MS)
        val lines = Elm327ProtocolParser.cleanRawLines(resp, cmd)
        if (lines.any { it == "?" }) {
          appendLog(TerminalDirection.ERR, "Adapter did not recognize $cmd (received '?'). Continuing safely.")
        }
      }

      val cleanHeader = profile.customHeader.trim().uppercase(Locale.US)
      if (cleanHeader.isNotEmpty()) {
        _connectionState.value = ConnectionState.Initializing("Applying header ATSH$cleanHeader...")
        sendCommandInternal("ATSH$cleanHeader", DEFAULT_COMMAND_TIMEOUT_MS)
      }

      _connectionState.value = ConnectionState.Initializing("Detecting protocol & adapter info...")
      val atiRaw = sendCommandInternal("ATI", DEFAULT_COMMAND_TIMEOUT_MS)
      val atrvRaw = sendCommandInternal("ATRV", DEFAULT_COMMAND_TIMEOUT_MS)
      // Trigger a fast 0100 probe so ATSP0 locks onto the Dena Plus ECU protocol before ATDP
      sendCommandInternal("0100", 4500L)
      val atdpRaw = sendCommandInternal("ATDP", DEFAULT_COMMAND_TIMEOUT_MS)

      val adapterId = Elm327ProtocolParser.cleanRawLines(atiRaw, "ATI").firstOrNull()
        ?: Elm327ProtocolParser.cleanRawLines(atzResponse, "ATZ").firstOrNull()
        ?: "ELM327 Compatible"
      val voltage = Elm327ProtocolParser.cleanRawLines(atrvRaw, "ATRV").firstOrNull() ?: "--"
      val detectedProtocol = Elm327ProtocolParser.cleanRawLines(atdpRaw, "ATDP").firstOrNull()
        ?: profile.defaultProtocol

      appendLog(TerminalDirection.SYS, "Connected: $adapterId | Protocol: $detectedProtocol | $voltage")
      _connectionState.value = ConnectionState.Connected(
        deviceName = deviceInfo.name,
        address = deviceInfo.address,
        detectedProtocol = detectedProtocol,
        adapterIdentity = adapterId,
        adapterVoltage = voltage
      )
    } catch (e: Exception) {
      val msg = "ELM327 initialization failed"
      appendLog(TerminalDirection.ERR, "$msg: ${e.message}")
      _connectionState.value = ConnectionState.Error(msg, e.message)
      closeSocketQuietly()
    }
  }

  private suspend fun initializeWithRetry(cmd: String, timeoutMs: Long, retries: Int): String {
    var lastError: Exception? = null
    repeat(retries + 1) { attempt ->
      try {
        return sendCommandInternal(cmd, timeoutMs)
      } catch (e: Exception) {
        lastError = e
        if (attempt < retries) {
          appendLog(TerminalDirection.SYS, "Retrying $cmd...")
          delay(300)
        }
      }
    }
    throw lastError ?: IOException("Failed $cmd")
  }

  /**
   * Public serialized command sender. Safe to call concurrently from telemetry polling, DTC screen, or terminal.
   */
  suspend fun sendCommand(command: String, timeoutMs: Long = DEFAULT_COMMAND_TIMEOUT_MS): Result<String> {
    return try {
      val response = sendCommandInternal(command, timeoutMs)
      Result.success(response)
    } catch (e: Exception) {
      if (e is IOException) {
        handleUnexpectedDisconnect(e)
      }
      Result.failure(e)
    }
  }

  private suspend fun sendCommandInternal(command: String, timeoutMs: Long): String = commandMutex.withLock {
    withContext(Dispatchers.IO) {
      val out = outputStream ?: throw IOException("Bluetooth SPP output stream not connected")
      val input = inputStream ?: throw IOException("Bluetooth SPP input stream not connected")

      val cleanCmd = command.trim().uppercase(Locale.US)
      if (cleanCmd.isEmpty()) throw IllegalArgumentException("Empty command")

      // Drain any stale bytes left in buffer before transmitting
      while (input.available() > 0) {
        input.read()
      }

      appendLog(TerminalDirection.TX, cleanCmd)
      out.write("$cleanCmd\r".toByteArray(Charsets.US_ASCII))
      out.flush()

      val rawResponse = withTimeout(timeoutMs) {
        readUntilPrompt(input)
      }

      val logText = rawResponse.replace("\r", " ").replace("\n", " ").trim()
      appendLog(TerminalDirection.RX, logText.ifEmpty { "<empty>" })
      rawResponse
    }
  }

  private suspend fun readUntilPrompt(input: InputStream): String {
    val buffer = StringBuilder()
    val byteBuf = ByteArray(256)
    while (true) {
      val available = input.available()
      if (available > 0) {
        val count = input.read(byteBuf, 0, minOf(available, byteBuf.size))
        if (count == -1) {
          throw IOException("Bluetooth socket closed by remote adapter")
        }
        val chunk = String(byteBuf, 0, count, Charsets.US_ASCII)
        buffer.append(chunk)
        if (chunk.contains('>')) {
          break
        }
      } else {
        // Yield briefly to avoid busy spinning while waiting for ECU/ELM327 reply
        delay(12)
      }
    }
    return buffer.toString()
  }

  private fun handleUnexpectedDisconnect(e: IOException) {
    appendLog(TerminalDirection.ERR, "Connection lost: ${e.message}")
    closeSocketQuietly()
    _connectionState.value = ConnectionState.Error("Dongle disconnected", e.message)
  }

  fun disconnect() {
    scope.launch {
      commandMutex.withLock {
        closeSocketQuietly()
        appendLog(TerminalDirection.SYS, "Disconnected from OBD-II adapter.")
        _connectionState.value = ConnectionState.Disconnected
      }
    }
  }

  fun clearLogs() {
    _terminalLogs.value = emptyList()
  }

  fun appendSystemNote(note: String) {
    appendLog(TerminalDirection.SYS, note)
  }

  private fun appendLog(direction: TerminalDirection, payload: String) {
    val entry = TerminalEntry(
      id = logCounter.getAndIncrement(),
      timestamp = synchronized(timeFormatter) { timeFormatter.format(Date()) },
      direction = direction,
      payload = payload
    )
    _terminalLogs.update { current ->
      val updated = current + entry
      if (updated.size > MAX_TERMINAL_LOG_SIZE) {
        updated.takeLast(MAX_TERMINAL_LOG_SIZE)
      } else {
        updated
      }
    }
  }

  private fun closeSocketQuietly() {
    try {
      inputStream?.close()
    } catch (_: IOException) {
    }
    try {
      outputStream?.close()
    } catch (_: IOException) {
    }
    try {
      socket?.close()
    } catch (_: IOException) {
    }
    inputStream = null
    outputStream = null
    socket = null
  }

  fun release() {
    stopDiscovery()
    if (discoveryReceiverRegistered) {
      try {
        context.unregisterReceiver(discoveryReceiver)
      } catch (_: IllegalArgumentException) {
      }
      discoveryReceiverRegistered = false
    }
    closeSocketQuietly()
  }

  @SuppressLint("MissingPermission")
  private fun safeDeviceName(device: BluetoothDevice): String {
    return try {
      device.name?.takeIf { it.isNotBlank() } ?: "Unknown OBD Adapter"
    } catch (_: SecurityException) {
      "Bluetooth Device"
    }
  }
}
