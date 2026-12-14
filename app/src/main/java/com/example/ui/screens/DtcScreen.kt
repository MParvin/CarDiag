package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.CheckCircleOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.ConnectionState
import com.example.model.ResolvedDtc
import com.example.ui.components.severityColor
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.viewmodel.DtcUiState

@Composable
fun DtcScreen(
  connectionState: ConnectionState,
  dtcState: DtcUiState,
  manualLookupResult: ResolvedDtc?,
  onReadDtcs: () -> Unit,
  onClearDtcs: () -> Unit,
  onLookupCode: (String) -> Unit,
  modifier: Modifier = Modifier
) {
  val isConnected = connectionState is ConnectionState.Connected
  var showClearConfirmDialog by remember { mutableStateOf(false) }
  var lookupQuery by remember { mutableStateOf("") }

  Box(
    modifier = modifier.fillMaxSize(),
    contentAlignment = Alignment.TopCenter
  ) {
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 720.dp),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
      // Header & Actions
      item {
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
                  text = "Fault Codes (DTC) • کدهای خطا",
                  style = MaterialTheme.typography.titleLarge
                )
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                  Icon(
                    imageVector = Icons.Default.Storage,
                    contentDescription = "Offline database",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(15.dp)
                  )
                  Text(
                    text = "Offline bundled dictionary (${dtcState.dictionaryCount} codes, EN + فارسی)",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                  )
                }
              }
              if (dtcState.isBusy) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp)
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
              Button(
                onClick = onReadDtcs,
                enabled = isConnected && !dtcState.isBusy,
                modifier = Modifier
                  .weight(1f)
                  .height(48.dp)
                  .testTag("read_dtc_button")
              ) {
                Icon(Icons.Default.Search, contentDescription = "Read DTCs")
                Spacer(modifier = Modifier.width(6.dp))
                Text("Read DTCs (03)")
              }

              OutlinedButton(
                onClick = { showClearConfirmDialog = true },
                enabled = isConnected && !dtcState.isBusy,
                colors = ButtonDefaults.outlinedButtonColors(
                  contentColor = MaterialTheme.colorScheme.error
                ),
                border = BorderStroke(
                  1.dp,
                  if (isConnected) MaterialTheme.colorScheme.error.copy(alpha = 0.6f)
                  else MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier
                  .weight(1f)
                  .height(48.dp)
                  .testTag("clear_dtc_button")
              ) {
                Icon(Icons.Default.DeleteSweep, contentDescription = "Clear DTCs")
                Spacer(modifier = Modifier.width(6.dp))
                Text("Clear (04)")
              }
            }

            // ECU Status Banner
            val bannerColor = when {
              dtcState.lastActionWasError -> MaterialTheme.colorScheme.error
              dtcState.faults.isNotEmpty() -> MaterialTheme.colorScheme.secondary
              else -> MaterialTheme.colorScheme.primary
            }
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = bannerColor.copy(alpha = 0.12f),
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
              ) {
                Text(
                  text = dtcState.statusMessage,
                  style = MaterialTheme.typography.labelLarge,
                  color = bannerColor
                )
                if (dtcState.rawEcuResponse.isNotBlank()) {
                  Text(
                    text = "ECU: ${dtcState.rawEcuResponse}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                  )
                }
              }
            }
          }
        }
      }

      // Stored DTC Cards or Empty State
      if (dtcState.faults.isEmpty()) {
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
                imageVector = Icons.Default.CheckCircleOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.size(36.dp)
              )
              Text(
                text = "No Stored Fault Codes Displayed",
                style = MaterialTheme.typography.titleMedium
              )
              Text(
                text = if (isConnected) {
                  "Tap 'Read DTCs (03)' to query your Dena Plus ECU."
                } else {
                  "Connect your adapter on the Vehicle tab, or look up any code offline below."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
          }
        }
      } else {
        items(dtcState.faults, key = { it.code }) { fault ->
          DtcCard(fault = fault)
        }
      }

      // Offline Manual DTC Lookup Tool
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
            verticalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            Text(
              text = "Offline DTC Lookup • جستجوی آفلاین کد خطا",
              style = MaterialTheme.typography.titleMedium
            )
            OutlinedTextField(
              value = lookupQuery,
              onValueChange = { input ->
                val clean = input.uppercase().filter { it.isLetterOrDigit() }.take(5)
                lookupQuery = clean
                onLookupCode(clean)
              },
              label = { Text("Enter DTC Code (e.g. P0300, P0115, U0100)") },
              singleLine = true,
              modifier = Modifier
                .fillMaxWidth()
                .testTag("manual_dtc_lookup_input")
            )
            if (manualLookupResult != null) {
              DtcCard(fault = manualLookupResult)
            }
          }
        }
      }
    }
  }

  if (showClearConfirmDialog) {
    AlertDialog(
      onDismissRequest = { showClearConfirmDialog = false },
      icon = {
        Icon(
          imageVector = Icons.Default.Warning,
          contentDescription = "Warning",
          tint = MaterialTheme.colorScheme.error
        )
      },
      title = {
        Text("Clear Stored DTCs (Mode 04)?")
      },
      text = {
        Text(
          "This sends OBD-II command 04 to clear stored fault codes and turn off the Check Engine Light (MIL) on your دنا پلاس.\n\nEnsure the ignition is ON and the engine is OFF before clearing."
        )
      },
      confirmButton = {
        Button(
          onClick = {
            showClearConfirmDialog = false
            onClearDtcs()
          },
          colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
          modifier = Modifier.testTag("confirm_clear_dtc_button")
        ) {
          Text("Clear DTCs")
        }
      },
      dismissButton = {
        TextButton(onClick = { showClearConfirmDialog = false }) {
          Text("Cancel")
        }
      }
    )
  }
}

@Composable
private fun DtcCard(fault: ResolvedDtc) {
  val accent = severityColor(
    severity = fault.severity,
    errorColor = MaterialTheme.colorScheme.error,
    secondaryColor = MaterialTheme.colorScheme.secondary,
    primaryColor = MaterialTheme.colorScheme.primary
  )

  Card(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("dtc_card_${fault.code}"),
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          Box(
            modifier = Modifier
              .clip(RoundedCornerShape(8.dp))
              .background(accent.copy(alpha = 0.16f))
              .padding(horizontal = 10.dp, vertical = 6.dp)
          ) {
            Text(
              text = fault.code,
              fontFamily = JetBrainsMonoFamily,
              style = MaterialTheme.typography.titleLarge,
              color = accent,
              fontWeight = FontWeight.Bold
            )
          }
          Column {
            Text(
              text = fault.system,
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.onSurface
            )
            Text(
              text = if (fault.isKnownInDictionary) "Offline Dictionary Match" else "Generic Decode",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }

        Icon(
          imageVector = Icons.Default.ReportProblem,
          contentDescription = fault.severity,
          tint = accent
        )
      }

      Text(
        text = fault.titleEn,
        style = MaterialTheme.typography.bodyLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface
      )
      Text(
        text = fault.titleFa,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.primary
      )
      Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
      ) {
        Text(
          text = fault.hintFa,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(10.dp)
        )
      }
    }
  }
}
