package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.ConnectionState
import com.example.model.ObdPid
import com.example.model.PidReading
import com.example.model.PidStatus
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.viewmodel.TelemetryUiState

@Composable
fun TelemetryScreen(
  connectionState: ConnectionState,
  telemetryState: TelemetryUiState,
  onTogglePolling: () -> Unit,
  onSelectInterval: (Long) -> Unit,
  onToggleRawHex: (Boolean) -> Unit,
  modifier: Modifier = Modifier
) {
  val isConnected = connectionState is ConnectionState.Connected
  val readings = ObdPid.entries.map { telemetryState.readings[it] ?: PidReading(pid = it) }

  BoxWithConstraints(
    modifier = modifier.fillMaxSize(),
    contentAlignment = Alignment.TopCenter
  ) {
    val columns = if (maxWidth >= 600.dp) 2 else 1

    LazyVerticalGrid(
      columns = GridCells.Fixed(columns),
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 840.dp),
      contentPadding = PaddingValues(16.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      // Control Bar (Full Span)
      item(span = { GridItemSpan(columns) }) {
        Card(
          shape = RoundedCornerShape(18.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "Live Sensor Telemetry • سنسورهای زنده",
                  style = MaterialTheme.typography.titleLarge
                )
                Text(
                  text = if (isConnected) {
                    if (telemetryState.isPolling) "Serialized queue polling 7 OBD-II PIDs" else "Adapter ready — tap Start Polling"
                  } else {
                    "Connect to ELM327 on Vehicle tab to poll sensors"
                  },
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant
                )
              }

              Spacer(modifier = Modifier.width(12.dp))

              Button(
                onClick = onTogglePolling,
                enabled = isConnected,
                colors = if (telemetryState.isPolling) {
                  ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary
                  )
                } else {
                  ButtonDefaults.buttonColors()
                },
                modifier = Modifier
                  .height(48.dp)
                  .testTag("toggle_polling_button")
              ) {
                Icon(
                  imageVector = if (telemetryState.isPolling) Icons.Default.Pause else Icons.Default.PlayArrow,
                  contentDescription = if (telemetryState.isPolling) "Pause polling" else "Start polling"
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (telemetryState.isPolling) "Pause" else "Start")
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
              ) {
                Text(
                  text = "Cycle:",
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                listOf(250L, 500L, 1000L).forEach { ms ->
                  FilterChip(
                    selected = telemetryState.pollingIntervalMs == ms,
                    onClick = { onSelectInterval(ms) },
                    label = { Text("${ms}ms", style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.testTag("interval_${ms}ms")
                  )
                }
              }

              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
              ) {
                Text(
                  text = "Raw Hex",
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Switch(
                  checked = telemetryState.showRawHex,
                  onCheckedChange = onToggleRawHex,
                  modifier = Modifier.testTag("raw_hex_switch")
                )
              }
            }
          }
        }
      }

      if (!isConnected) {
        item(span = { GridItemSpan(columns) }) {
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f))
          ) {
            Row(
              modifier = Modifier.padding(14.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
              Icon(
                imageVector = Icons.Default.WarningAmber,
                contentDescription = "Not connected",
                tint = MaterialTheme.colorScheme.secondary
              )
              Text(
                text = "OBD-II dongle is disconnected. Cards below show live status once connected.",
                style = MaterialTheme.typography.bodyMedium
              )
            }
          }
        }
      }

      items(readings, key = { it.pid.command }) { reading ->
        PidTelemetryCard(
          reading = reading,
          showRawHex = telemetryState.showRawHex
        )
      }
    }
  }
}

@Composable
private fun PidTelemetryCard(
  reading: PidReading,
  showRawHex: Boolean
) {
  val pid = reading.pid
  val icon: ImageVector = when (pid) {
    ObdPid.RPM, ObdPid.SPEED -> Icons.Default.Speed
    ObdPid.COOLANT_TEMP, ObdPid.INTAKE_AIR_TEMP -> Icons.Default.Thermostat
    ObdPid.THROTTLE_POSITION, ObdPid.ENGINE_LOAD -> Icons.Default.Tune
    ObdPid.CONTROL_MODULE_VOLTAGE -> Icons.Default.BatteryChargingFull
  }

  val statusColor = when (reading.status) {
    PidStatus.LIVE -> when {
      pid == ObdPid.COOLANT_TEMP && (reading.numericValue ?: 0.0) >= 105.0 -> MaterialTheme.colorScheme.error
      pid == ObdPid.RPM && (reading.numericValue ?: 0.0) >= 5800.0 -> MaterialTheme.colorScheme.error
      else -> MaterialTheme.colorScheme.primary
    }
    PidStatus.NO_DATA, PidStatus.NOT_SUPPORTED -> MaterialTheme.colorScheme.secondary
    PidStatus.ERROR -> MaterialTheme.colorScheme.error
    PidStatus.IDLE -> MaterialTheme.colorScheme.onSurfaceVariant
  }

  val statusLabel = when (reading.status) {
    PidStatus.IDLE -> "IDLE"
    PidStatus.LIVE -> "LIVE"
    PidStatus.NO_DATA -> "NO DATA"
    PidStatus.NOT_SUPPORTED -> "UNSUPPORTED"
    PidStatus.ERROR -> "ERROR"
  }

  val normalizedProgress = if (reading.numericValue != null) {
    ((reading.numericValue.toFloat() - pid.minRange) / (pid.maxRange - pid.minRange)).coerceIn(0f, 1f)
  } else {
    0f
  }

  Card(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("pid_card_${pid.command}"),
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.weight(1f)
        ) {
          Box(
            modifier = Modifier
              .size(36.dp)
              .clip(RoundedCornerShape(10.dp))
              .background(statusColor.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
          ) {
            Icon(
              imageVector = icon,
              contentDescription = pid.titleEn,
              tint = statusColor,
              modifier = Modifier.size(20.dp)
            )
          }
          Column {
            Text(
              text = pid.titleEn,
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface
            )
            Text(
              text = "${pid.titleFa} • PID ${pid.command}",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }

        Surface(
          shape = RoundedCornerShape(6.dp),
          color = statusColor.copy(alpha = 0.14f)
        ) {
          Text(
            text = statusLabel,
            style = MaterialTheme.typography.labelSmall,
            color = statusColor,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
          )
        }
      }

      // Main Numeric Telemetry Readout
      Row(
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        Text(
          text = reading.formattedValue,
          fontFamily = JetBrainsMonoFamily,
          style = MaterialTheme.typography.displayMedium,
          color = if (reading.status == PidStatus.LIVE) {
            MaterialTheme.colorScheme.onSurface
          } else {
            MaterialTheme.colorScheme.onSurfaceVariant
          }
        )
        Text(
          text = pid.unit,
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(bottom = 5.dp)
        )
      }

      // Linear Gauge Bar
      val trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
      Canvas(
        modifier = Modifier
          .fillMaxWidth()
          .height(7.dp)
      ) {
        drawRoundRect(
          color = trackColor,
          size = size,
          cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
        )
        if (normalizedProgress > 0f) {
          drawRoundRect(
            color = statusColor,
            size = Size(width = size.width * normalizedProgress, height = size.height),
            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
          )
        }
      }

      if (reading.statusNote != null) {
        Text(
          text = reading.statusNote,
          style = MaterialTheme.typography.bodyMedium,
          color = statusColor
        )
      } else if (pid.fallbackNote != null && reading.status == PidStatus.IDLE) {
        Text(
          text = pid.fallbackNote,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }

      if (showRawHex && reading.rawHex.isNotBlank()) {
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = MaterialTheme.colorScheme.surfaceContainerHigh,
          modifier = Modifier.fillMaxWidth()
        ) {
          Text(
            text = "RX: ${reading.rawHex}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
          )
        }
      }
    }
  }
}
