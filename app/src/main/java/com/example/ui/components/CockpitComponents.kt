package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.material.icons.filled.BluetoothDisabled
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.ConnectionState
import com.example.model.VehicleProfile

@Composable
fun ConnectionStatusBadge(
  state: ConnectionState,
  modifier: Modifier = Modifier
) {
  val (label, color, icon) = when (state) {
    is ConnectionState.Disconnected -> Triple(
      "Disconnected",
      MaterialTheme.colorScheme.onSurfaceVariant,
      Icons.Default.BluetoothDisabled
    )
    is ConnectionState.Connecting -> Triple(
      "Connecting...",
      MaterialTheme.colorScheme.secondary,
      Icons.Default.Sync
    )
    is ConnectionState.Initializing -> Triple(
      "Initializing ELM327",
      MaterialTheme.colorScheme.secondary,
      Icons.Default.Sync
    )
    is ConnectionState.Connected -> Triple(
      "Connected",
      MaterialTheme.colorScheme.tertiary,
      Icons.Default.BluetoothConnected
    )
    is ConnectionState.Error -> Triple(
      "Error",
      MaterialTheme.colorScheme.error,
      Icons.Default.ErrorOutline
    )
  }

  Surface(
    modifier = modifier.testTag("connection_status_badge"),
    shape = RoundedCornerShape(999.dp),
    color = color.copy(alpha = 0.14f),
    border = androidx.compose.foundation.BorderStroke(1.dp, color.copy(alpha = 0.45f))
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
      Box(
        modifier = Modifier
          .size(8.dp)
          .clip(CircleShape)
          .background(color)
      )
      Icon(
        imageVector = icon,
        contentDescription = label,
        tint = color,
        modifier = Modifier.size(16.dp)
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = color,
        fontWeight = FontWeight.SemiBold
      )
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditDenaProfileDialog(
  profile: VehicleProfile,
  onDismiss: () -> Unit,
  onSave: (protocol: String, customHeader: String, ecuNotes: String) -> Unit
) {
  var selectedProtocol by remember(profile) { mutableStateOf(profile.defaultProtocol) }
  var customHeader by remember(profile) { mutableStateOf(profile.customHeader) }
  var ecuNotes by remember(profile) { mutableStateOf(profile.ecuNotes) }
  var protocolMenuExpanded by remember { mutableStateOf(false) }

  val selectedOption = profile.supportedProtocols.firstOrNull { it.code == selectedProtocol }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Text(
        text = "پروفایل دنا پلاس • Profile Settings",
        style = MaterialTheme.typography.titleLarge
      )
    },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        Text(
          text = "Engine: ${profile.engineFamily}",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        ExposedDropdownMenuBox(
          expanded = protocolMenuExpanded,
          onExpandedChange = { protocolMenuExpanded = !protocolMenuExpanded }
        ) {
          OutlinedTextField(
            value = selectedOption?.label ?: selectedProtocol,
            onValueChange = {},
            readOnly = true,
            label = { Text("OBD-II Protocol (ATSP)") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = protocolMenuExpanded) },
            modifier = Modifier
              .menuAnchor()
              .fillMaxWidth()
              .testTag("protocol_dropdown")
          )
          ExposedDropdownMenu(
            expanded = protocolMenuExpanded,
            onDismissRequest = { protocolMenuExpanded = false }
          ) {
            profile.supportedProtocols.forEach { option ->
              DropdownMenuItem(
                text = {
                  Column {
                    Text(option.label, style = MaterialTheme.typography.bodyLarge)
                    Text(
                      option.description,
                      style = MaterialTheme.typography.bodyMedium,
                      color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                  }
                },
                onClick = {
                  selectedProtocol = option.code
                  protocolMenuExpanded = false
                }
              )
            }
          }
        }

        OutlinedTextField(
          value = customHeader,
          onValueChange = { input ->
            customHeader = input.uppercase().filter { it.isLetterOrDigit() }.take(8)
          },
          label = { Text("Custom Header ATSH (Optional)") },
          placeholder = { Text("Leave blank for standard, or e.g. 7E0") },
          singleLine = true,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("custom_header_input")
        )

        OutlinedTextField(
          value = ecuNotes,
          onValueChange = { ecuNotes = it },
          label = { Text("Engine / ECU Notes (یادداشت فنی)") },
          minLines = 3,
          maxLines = 5,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("ecu_notes_input")
        )
      }
    },
    confirmButton = {
      TextButton(
        onClick = { onSave(selectedProtocol, customHeader, ecuNotes) },
        modifier = Modifier.testTag("save_profile_button")
      ) {
        Text("Save Offline")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("Cancel")
      }
    }
  )
}

@Composable
fun OfflineModeChip(modifier: Modifier = Modifier) {
  Row(
    modifier = modifier
      .clip(RoundedCornerShape(6.dp))
      .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
      .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
      .padding(horizontal = 8.dp, vertical = 3.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Box(
      modifier = Modifier
        .size(6.dp)
        .clip(CircleShape)
        .background(MaterialTheme.colorScheme.primary)
    )
    Spacer(modifier = Modifier.width(6.dp))
    Text(
      text = "100% OFFLINE",
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.primary,
      fontWeight = FontWeight.Bold
    )
  }
}

@Composable
fun SectionHeader(title: String, subtitle: String? = null) {
  Column(modifier = Modifier.fillMaxWidth()) {
    Text(
      text = title,
      style = MaterialTheme.typography.titleMedium,
      color = MaterialTheme.colorScheme.onBackground
    )
    if (subtitle != null) {
      Spacer(modifier = Modifier.height(2.dp))
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
    }
  }
}

fun severityColor(severity: String, errorColor: Color, secondaryColor: Color, primaryColor: Color): Color {
  return when (severity.uppercase()) {
    "HIGH" -> errorColor
    "MEDIUM" -> secondaryColor
    else -> primaryColor
  }
}
