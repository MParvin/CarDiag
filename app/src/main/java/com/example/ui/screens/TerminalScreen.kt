package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.ConnectionState
import com.example.model.TerminalDirection
import com.example.model.TerminalEntry
import com.example.ui.theme.JetBrainsMonoFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val quickCommands = listOf(
  "ATI",
  "ATRV",
  "ATDP",
  "ATDPN",
  "0100",
  "010C",
  "03",
  "ATSH7E0",
  "ATZ"
)

@Composable
fun TerminalScreen(
  connectionState: ConnectionState,
  logs: List<TerminalEntry>,
  onSendCommand: (String) -> Unit,
  onClearLogs: () -> Unit,
  buildExportLogText: () -> String,
  modifier: Modifier = Modifier
) {
  var commandInput by remember { mutableStateOf("") }
  val listState = rememberLazyListState()
  val clipboardManager = LocalClipboardManager.current
  val context = LocalContext.current

  val exportLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("text/plain")
  ) { uri ->
    if (uri != null) {
      try {
        context.contentResolver.openOutputStream(uri)?.use { out ->
          out.write(buildExportLogText().toByteArray(Charsets.UTF_8))
        }
        Toast.makeText(context, "Session log saved offline.", Toast.LENGTH_SHORT).show()
      } catch (e: Exception) {
        Toast.makeText(context, "Export failed: ${e.message}", Toast.LENGTH_LONG).show()
      }
    }
  }

  LaunchedEffect(logs.size) {
    if (logs.isNotEmpty()) {
      listState.animateScrollToItem(logs.lastIndex)
    }
  }

  val submitCommand = {
    val cmd = commandInput.trim()
    if (cmd.isNotEmpty()) {
      onSendCommand(cmd)
      commandInput = ""
    }
  }

  Box(
    modifier = modifier.fillMaxSize(),
    contentAlignment = Alignment.TopCenter
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 840.dp)
        .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      // Top Toolbar
      Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Raw ELM327 Terminal",
                style = MaterialTheme.typography.titleLarge
              )
              Text(
                text = if (connectionState is ConnectionState.Connected) {
                  "Live AT / OBD / UDS console (${connectionState.detectedProtocol})"
                } else {
                  "Offline log viewer — connect adapter to transmit"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }

            Row {
              IconButton(
                onClick = {
                  clipboardManager.setText(AnnotatedString(buildExportLogText()))
                  Toast.makeText(context, "Log copied to clipboard", Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier.testTag("copy_log_button")
              ) {
                Icon(Icons.Default.ContentCopy, contentDescription = "Copy session log")
              }
              IconButton(
                onClick = {
                  val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                  exportLauncher.launch("dena_plus_obd_$stamp.txt")
                },
                modifier = Modifier.testTag("export_log_button")
              ) {
                Icon(Icons.Default.SaveAlt, contentDescription = "Save session log locally")
              }
              IconButton(
                onClick = onClearLogs,
                modifier = Modifier.testTag("clear_log_button")
              ) {
                Icon(Icons.Default.DeleteOutline, contentDescription = "Clear terminal log")
              }
            }
          }

          // Quick AT/OBD Command Chips
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            quickCommands.forEach { cmd ->
              AssistChip(
                onClick = { onSendCommand(cmd) },
                label = {
                  Text(
                    text = cmd,
                    fontFamily = JetBrainsMonoFamily,
                    style = MaterialTheme.typography.labelMedium
                  )
                },
                modifier = Modifier.testTag("quick_cmd_$cmd")
              )
            }
          }
        }
      }

      // Scrollable Terminal Log Window
      Surface(
        modifier = Modifier
          .weight(1f)
          .fillMaxWidth()
          .testTag("terminal_log_list"),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.background,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
      ) {
        if (logs.isEmpty()) {
          Box(
            modifier = Modifier
              .fillMaxSize()
              .padding(24.dp),
            contentAlignment = Alignment.Center
          ) {
            Text(
              text = "Timestamped TX / RX ELM327 frames will appear here.\nUse quick chips or enter custom AT / UDS hex commands below.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        } else {
          LazyColumn(
            state = listState,
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            items(logs, key = { it.id }) { entry ->
              TerminalLogRow(entry = entry)
            }
          }
        }
      }

      // Command Input Bar
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        OutlinedTextField(
          value = commandInput,
          onValueChange = { commandInput = it.uppercase() },
          placeholder = { Text("Enter AT or hex OBD/UDS (e.g. ATI, 22F190)") },
          textStyle = TextStyle(
            fontFamily = JetBrainsMonoFamily,
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurface
          ),
          singleLine = true,
          keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Characters,
            imeAction = ImeAction.Send
          ),
          keyboardActions = KeyboardActions(onSend = { submitCommand() }),
          modifier = Modifier
            .weight(1f)
            .testTag("terminal_command_input")
        )

        Surface(
          onClick = submitCommand,
          shape = RoundedCornerShape(14.dp),
          color = MaterialTheme.colorScheme.primary,
          modifier = Modifier
            .size(54.dp)
            .testTag("terminal_send_button")
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.Send,
              contentDescription = "Send command",
              tint = MaterialTheme.colorScheme.onPrimary
            )
          }
        }
      }
    }
  }
}

@Composable
private fun TerminalLogRow(entry: TerminalEntry) {
  val badgeColor = when (entry.direction) {
    TerminalDirection.TX -> MaterialTheme.colorScheme.primary
    TerminalDirection.RX -> MaterialTheme.colorScheme.tertiary
    TerminalDirection.SYS -> MaterialTheme.colorScheme.secondary
    TerminalDirection.ERR -> MaterialTheme.colorScheme.error
  }

  Row(
    modifier = Modifier
      .fillMaxWidth()
      .background(
        color = badgeColor.copy(alpha = 0.06f),
        shape = RoundedCornerShape(6.dp)
      )
      .padding(horizontal = 8.dp, vertical = 5.dp),
    verticalAlignment = Alignment.Top,
    horizontalArrangement = Arrangement.spacedBy(8.dp)
  ) {
    Text(
      text = entry.timestamp,
      fontFamily = JetBrainsMonoFamily,
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Text(
      text = entry.direction.name,
      fontFamily = JetBrainsMonoFamily,
      style = MaterialTheme.typography.labelSmall,
      fontWeight = FontWeight.Bold,
      color = badgeColor
    )
    Text(
      text = entry.payload,
      fontFamily = JetBrainsMonoFamily,
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onBackground,
      modifier = Modifier.weight(1f)
    )
  }
}
