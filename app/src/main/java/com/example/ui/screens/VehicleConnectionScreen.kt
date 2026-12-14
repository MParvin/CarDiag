package com.example.ui.screens

import android.bluetooth.BluetoothAdapter
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothSearching
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.BluetoothDeviceInfo
import com.example.model.ConnectionState
import com.example.model.VehicleProfile
import com.example.ui.components.ConnectionStatusBadge
import com.example.ui.components.EditDenaProfileDialog
import com.example.ui.components.OfflineModeChip
import com.example.ui.components.SectionHeader

@Composable
fun VehicleConnectionScreen(
  profile: VehicleProfile?,
  connectionState: ConnectionState,
  bondedDevices: List<BluetoothDeviceInfo>,
  discoveredDevices: List<BluetoothDeviceInfo>,
  selectedDevice: BluetoothDeviceInfo?,
  hasBtPermissions: Boolean,
  isBtEnabled: Boolean,
  isScanning: Boolean,
  requiredPermissions: Array<String>,
  onRefreshEnvironment: () -> Unit,
  onSelectDevice: (BluetoothDeviceInfo) -> Unit,
  onStartScan: () -> Unit,
  onStopScan: () -> Unit,
  onConnect: () -> Unit,
  onDisconnect: () -> Unit,
  onSaveProfile: (protocol: String, customHeader: String, ecuNotes: String) -> Unit,
  modifier: Modifier = Modifier
) {
  var showEditProfileDialog by remember { mutableStateOf(false) }

  val permissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestMultiplePermissions()
  ) {
    onRefreshEnvironment()
  }

  val enableBtLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.StartActivityForResult()
  ) {
    onRefreshEnvironment()
  }

  LaunchedEffect(Unit) {
    onRefreshEnvironment()
  }

  val allDevices = remember(bondedDevices, discoveredDevices) {
    val combined = linkedMapOf<String, BluetoothDeviceInfo>()
    bondedDevices.forEach { combined[it.address] = it }
    discoveredDevices.forEach { if (!combined.containsKey(it.address)) combined[it.address] = it }
    combined.values.toList()
  }

  val isBusyConnecting = connectionState is ConnectionState.Connecting ||
    connectionState is ConnectionState.Initializing

  Box(
    modifier = modifier.fillMaxSize(),
    contentAlignment = Alignment.TopCenter
  ) {
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 720.dp),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
      // Hero Vehicle Card: Dena Plus (دنا پلاس)
      item {
        Card(
          modifier = Modifier
            .fillMaxWidth()
            .testTag("dena_profile_card"),
          shape = RoundedCornerShape(20.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
          Column {
            Box(
              modifier = Modifier
                .fillMaxWidth()
                .height(156.dp)
            ) {
              Image(
                painter = painterResource(id = R.drawable.img_dena_cockpit_banner_1797223152470),
                contentDescription = stringResource(id = R.string.banner_content_description),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
              )
              Box(
                modifier = Modifier
                  .fillMaxSize()
                  .background(
                    Brush.verticalGradient(
                      colors = listOf(
                        Color.Black.copy(alpha = 0.25f),
                        MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.94f)
                      )
                    )
                  )
              )
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                OfflineModeChip()
                ConnectionStatusBadge(state = connectionState)
              }

              Column(
                modifier = Modifier
                  .align(Alignment.BottomStart)
                  .padding(horizontal = 16.dp, vertical = 12.dp)
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                  Icon(
                    imageVector = Icons.Default.DirectionsCar,
                    contentDescription = "Vehicle Profile",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                  )
                  Text(
                    text = "${profile?.displayNameFa ?: "دنا پلاس"}  •  ${profile?.displayNameEn ?: "Dena Plus"}",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                  )
                }
                Text(
                  text = profile?.engineFamily ?: "EF7 / EF7-TC (1.7L 16V / Turbo)",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant
                )
              }
            }

            Column(
              modifier = Modifier.padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = "Protocol: ${profile?.defaultProtocol ?: "ATSP0"}" +
                      if (!profile?.customHeader.isNullOrBlank()) "  |  Header: ${profile?.customHeader}" else "",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                  )
                  if (!profile?.ecuNotes.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                      text = profile?.ecuNotes.orEmpty(),
                      style = MaterialTheme.typography.bodyMedium,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      maxLines = 3,
                      overflow = TextOverflow.Ellipsis
                    )
                  }
                }
                Spacer(modifier = Modifier.width(8.dp))
                FilledTonalButton(
                  onClick = { showEditProfileDialog = true },
                  modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("edit_profile_button")
                ) {
                  Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = "Edit profile",
                    modifier = Modifier.size(18.dp)
                  )
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("Edit")
                }
              }

              // Live Connection / Protocol Readout when active or initializing
              when (connectionState) {
                is ConnectionState.Connecting -> {
                  StatusDetailBox(
                    title = "Opening RFCOMM SPP Socket",
                    detail = "${connectionState.deviceName} (${connectionState.address})",
                    showSpinner = true,
                    accentColor = MaterialTheme.colorScheme.secondary
                  )
                }
                is ConnectionState.Initializing -> {
                  StatusDetailBox(
                    title = "Initializing ELM327 Session",
                    detail = connectionState.stepLabel,
                    showSpinner = true,
                    accentColor = MaterialTheme.colorScheme.secondary
                  )
                }
                is ConnectionState.Connected -> {
                  StatusDetailBox(
                    title = "Protocol (ATDP): ${connectionState.detectedProtocol}",
                    detail = "Adapter: ${connectionState.adapterIdentity}  •  Battery: ${connectionState.adapterVoltage}",
                    showSpinner = false,
                    accentColor = MaterialTheme.colorScheme.tertiary
                  )
                }
                is ConnectionState.Error -> {
                  StatusDetailBox(
                    title = connectionState.message,
                    detail = connectionState.details ?: "Verify ignition ON and ELM327 dongle powered.",
                    showSpinner = false,
                    accentColor = MaterialTheme.colorScheme.error
                  )
                }
                ConnectionState.Disconnected -> Unit
              }

              // Primary Connect / Disconnect CTA
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
              ) {
                if (connectionState is ConnectionState.Connected || isBusyConnecting) {
                  Button(
                    onClick = onDisconnect,
                    colors = ButtonDefaults.buttonColors(
                      containerColor = MaterialTheme.colorScheme.errorContainer,
                      contentColor = MaterialTheme.colorScheme.onErrorContainer
                    ),
                    modifier = Modifier
                      .weight(1f)
                      .height(50.dp)
                      .testTag("disconnect_button")
                  ) {
                    Icon(Icons.Default.LinkOff, contentDescription = "Disconnect")
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Disconnect Adapter")
                  }
                } else {
                  Button(
                    onClick = onConnect,
                    enabled = selectedDevice != null && hasBtPermissions && isBtEnabled,
                    modifier = Modifier
                      .weight(1f)
                      .height(50.dp)
                      .testTag("connect_button")
                  ) {
                    Icon(Icons.Default.PowerSettingsNew, contentDescription = "Connect")
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                      text = if (selectedDevice != null) {
                        "Connect to ${selectedDevice.name}"
                      } else {
                        "Select OBD-II Adapter Below"
                      },
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis
                    )
                  }
                }
              }
            }
          }
        }
      }

      // Permission or Bluetooth Disabled Banner
      if (!hasBtPermissions || !isBtEnabled) {
        item {
          Card(
            colors = CardDefaults.cardColors(
              containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
            ),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)),
            shape = RoundedCornerShape(16.dp)
          ) {
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
              ) {
                Icon(
                  imageVector = Icons.Default.Security,
                  contentDescription = "Bluetooth Setup Required",
                  tint = MaterialTheme.colorScheme.secondary
                )
                Text(
                  text = if (!hasBtPermissions) {
                    "Bluetooth Permissions Required (Android 16)"
                  } else {
                    "Bluetooth Radio is Off"
                  },
                  style = MaterialTheme.typography.titleMedium
                )
              }
              Text(
                text = if (!hasBtPermissions) {
                  "Grant Nearby Devices (BLUETOOTH_CONNECT & BLUETOOTH_SCAN) so Dena Diag can communicate with your ELM327 dongle offline. No location access is requested."
                } else {
                  "Turn on Bluetooth on your Galaxy A73 5G to list paired OBD-II adapters."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
              Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!hasBtPermissions) {
                  Button(
                    onClick = { permissionLauncher.launch(requiredPermissions) },
                    modifier = Modifier.testTag("grant_bluetooth_permission_button")
                  ) {
                    Text("Grant Bluetooth Access")
                  }
                }
                if (!isBtEnabled) {
                  OutlinedButton(
                    onClick = {
                      enableBtLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
                    },
                    modifier = Modifier.testTag("enable_bluetooth_button")
                  ) {
                    Text("Enable Bluetooth")
                  }
                }
              }
            }
          }
        }
      }

      // Bluetooth Device Picker Header
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Box(modifier = Modifier.weight(1f)) {
            SectionHeader(
              title = "Bluetooth OBD-II Adapters (SPP)",
              subtitle = "Pair ELM327/STN in Android Settings or scan nearby"
            )
          }
          Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            IconButton(
              onClick = onRefreshEnvironment,
              modifier = Modifier.testTag("refresh_devices_button")
            ) {
              Icon(Icons.Default.Refresh, contentDescription = "Refresh paired devices")
            }
            OutlinedButton(
              onClick = { if (isScanning) onStopScan() else onStartScan() },
              enabled = hasBtPermissions && isBtEnabled,
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("scan_devices_button")
            ) {
              Icon(
                imageVector = Icons.Default.BluetoothSearching,
                contentDescription = "Scan",
                modifier = Modifier.size(18.dp)
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(if (isScanning) "Stop" else "Scan")
            }
          }
        }
      }

      if (allDevices.isEmpty()) {
        item {
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
          ) {
            Column(
              modifier = Modifier.padding(24.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              Icon(
                imageVector = Icons.Default.Bluetooth,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(36.dp)
              )
              Text(
                text = "No Paired OBD-II Adapters Found",
                style = MaterialTheme.typography.titleMedium
              )
              Text(
                text = "Pair your ELM327 / OBDII dongle in Android Bluetooth settings (usually PIN 1234 or 0000), then tap Refresh or Scan.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
          }
        }
      } else {
        items(allDevices, key = { it.address }) { device ->
          val isSelected = selectedDevice?.address == device.address
          DeviceRowCard(
            device = device,
            isSelected = isSelected,
            onClick = { onSelectDevice(device) }
          )
        }
      }

      // Extensible Dena Plus Custom PID Preview Card
      if (profile != null && profile.customPids.isNotEmpty()) {
        item {
          Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
          ) {
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                Icon(
                  imageVector = Icons.Default.Tune,
                  contentDescription = "Custom PIDs",
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(20.dp)
                )
                Text(
                  text = "Extensible Dena Plus Custom PIDs (dena_plus_profile.json)",
                  style = MaterialTheme.typography.titleMedium
                )
              }
              Text(
                text = "Bundled template includes ${profile.customPids.size} placeholder manufacturer DIDs you can verify in the Raw Terminal before enabling in future builds.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
              profile.customPids.forEach { customPid ->
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(10.dp),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(customPid.nameEn, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    Text(customPid.nameFa, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                  }
                  Text(
                    text = "${customPid.command} (${customPid.header})",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                  )
                }
              }
            }
          }
        }
      }

      item { Spacer(modifier = Modifier.height(16.dp)) }
    }
  }

  if (showEditProfileDialog && profile != null) {
    EditDenaProfileDialog(
      profile = profile,
      onDismiss = { showEditProfileDialog = false },
      onSave = { protocol, customHeader, ecuNotes ->
        onSaveProfile(protocol, customHeader, ecuNotes)
        showEditProfileDialog = false
      }
    )
  }
}

@Composable
private fun StatusDetailBox(
  title: String,
  detail: String,
  showSpinner: Boolean,
  accentColor: Color
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(12.dp))
      .background(accentColor.copy(alpha = 0.12f))
      .padding(12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    if (showSpinner) {
      CircularProgressIndicator(
        modifier = Modifier.size(20.dp),
        strokeWidth = 2.5.dp,
        color = accentColor
      )
    }
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = accentColor,
        fontWeight = FontWeight.SemiBold
      )
      Text(
        text = detail,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
    }
  }
}

@Composable
private fun DeviceRowCard(
  device: BluetoothDeviceInfo,
  isSelected: Boolean,
  onClick: () -> Unit
) {
  Surface(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(14.dp))
      .clickable(onClick = onClick)
      .testTag("bt_device_${device.address}"),
    shape = RoundedCornerShape(14.dp),
    color = if (isSelected) {
      MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
    } else {
      MaterialTheme.colorScheme.surfaceContainer
    },
    border = BorderStroke(
      width = if (isSelected) 1.5.dp else 1.dp,
      color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    )
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.weight(1f)
      ) {
        Icon(
          imageVector = Icons.Default.Bluetooth,
          contentDescription = null,
          tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Column {
          Text(
            text = device.name,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
          )
          Text(
            text = "${device.address} • ${if (device.isBonded) "Paired" else "Discovered"}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
      }
      if (isSelected) {
        Icon(
          imageVector = Icons.Default.CheckCircle,
          contentDescription = "Selected Adapter",
          tint = MaterialTheme.colorScheme.primary
        )
      }
    }
  }
}
