package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.ReportProblem
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.components.ConnectionStatusBadge
import com.example.ui.screens.DtcScreen
import com.example.ui.screens.TelemetryScreen
import com.example.ui.screens.TerminalScreen
import com.example.ui.screens.VehicleConnectionScreen
import com.example.ui.theme.DenaDiagTheme
import com.example.viewmodel.DiagnosticsViewModel

private sealed class NavDestinationItem(
  val route: String,
  val labelRes: Int,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
  val testTag: String
) {
  data object Vehicle : NavDestinationItem(
    route = "vehicle_connection",
    labelRes = R.string.nav_vehicle,
    selectedIcon = Icons.Filled.DirectionsCar,
    unselectedIcon = Icons.Outlined.DirectionsCar,
    testTag = "nav_vehicle"
  )

  data object Telemetry : NavDestinationItem(
    route = "live_telemetry",
    labelRes = R.string.nav_telemetry,
    selectedIcon = Icons.Filled.Speed,
    unselectedIcon = Icons.Outlined.Speed,
    testTag = "nav_telemetry"
  )

  data object Dtc : NavDestinationItem(
    route = "fault_codes",
    labelRes = R.string.nav_dtc,
    selectedIcon = Icons.Filled.ReportProblem,
    unselectedIcon = Icons.Outlined.ReportProblem,
    testTag = "nav_dtc"
  )

  data object Terminal : NavDestinationItem(
    route = "elm_terminal",
    labelRes = R.string.nav_terminal,
    selectedIcon = Icons.Filled.Terminal,
    unselectedIcon = Icons.Outlined.Terminal,
    testTag = "nav_terminal"
  )
}

private val navItems = listOf(
  NavDestinationItem.Vehicle,
  NavDestinationItem.Telemetry,
  NavDestinationItem.Dtc,
  NavDestinationItem.Terminal
)

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      DenaDiagTheme {
        DenaDiagApp()
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DenaDiagApp(viewModel: DiagnosticsViewModel = viewModel()) {
  val navController = rememberNavController()
  val backStackEntry by navController.currentBackStackEntryAsState()
  val currentDestination = backStackEntry?.destination

  val profile by viewModel.vehicleProfile.collectAsStateWithLifecycle()
  val connectionState by viewModel.connectionState.collectAsStateWithLifecycle()
  val bondedDevices by viewModel.bondedDevices.collectAsStateWithLifecycle()
  val discoveredDevices by viewModel.discoveredDevices.collectAsStateWithLifecycle()
  val selectedDevice by viewModel.selectedDevice.collectAsStateWithLifecycle()
  val hasBtPermissions by viewModel.hasBtPermissions.collectAsStateWithLifecycle()
  val isBtEnabled by viewModel.isBtEnabled.collectAsStateWithLifecycle()
  val isScanning by viewModel.isScanning.collectAsStateWithLifecycle()
  val telemetryState by viewModel.telemetryState.collectAsStateWithLifecycle()
  val dtcState by viewModel.dtcState.collectAsStateWithLifecycle()
  val manualDtcLookup by viewModel.manualDtcLookup.collectAsStateWithLifecycle()
  val terminalLogs by viewModel.terminalLogs.collectAsStateWithLifecycle()

  val navigateToTab: (String) -> Unit = { route ->
    navController.navigate(route) {
      popUpTo(navController.graph.findStartDestination().id) {
        saveState = true
      }
      launchSingleTop = true
      restoreState = true
    }
  }

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val useNavigationRail = maxWidth >= 700.dp

    Scaffold(
      modifier = Modifier.fillMaxSize(),
      contentWindowInsets = WindowInsets.safeDrawing,
      topBar = {
        TopAppBar(
          title = {
            Text(
              text = "Dena Diag • دنا پلاس",
              style = MaterialTheme.typography.titleLarge
            )
          },
          actions = {
            ConnectionStatusBadge(
              state = connectionState,
              modifier = Modifier.padding(end = 12.dp)
            )
          },
          colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface
          )
        )
      },
      bottomBar = {
        if (!useNavigationRail) {
          NavigationBar(
            containerColor = MaterialTheme.colorScheme.surface
          ) {
            navItems.forEach { item ->
              val selected = currentDestination?.hierarchy?.any { it.route == item.route } == true
              val label = stringResource(id = item.labelRes)
              NavigationBarItem(
                selected = selected,
                onClick = { navigateToTab(item.route) },
                icon = {
                  Icon(
                    imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                    contentDescription = label
                  )
                },
                label = { Text(label) },
                modifier = Modifier.testTag(item.testTag)
              )
            }
          }
        }
      }
    ) { innerPadding ->
      Row(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding)
      ) {
        if (useNavigationRail) {
          NavigationRail(
            containerColor = MaterialTheme.colorScheme.surface
          ) {
            navItems.forEach { item ->
              val selected = currentDestination?.hierarchy?.any { it.route == item.route } == true
              val label = stringResource(id = item.labelRes)
              NavigationRailItem(
                selected = selected,
                onClick = { navigateToTab(item.route) },
                icon = {
                  Icon(
                    imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                    contentDescription = label
                  )
                },
                label = { Text(label) },
                modifier = Modifier.testTag(item.testTag)
              )
            }
          }
        }

        NavHost(
          navController = navController,
          startDestination = NavDestinationItem.Vehicle.route,
          modifier = Modifier.weight(1f)
        ) {
          composable(NavDestinationItem.Vehicle.route) {
            VehicleConnectionScreen(
              profile = profile,
              connectionState = connectionState,
              bondedDevices = bondedDevices,
              discoveredDevices = discoveredDevices,
              selectedDevice = selectedDevice,
              hasBtPermissions = hasBtPermissions,
              isBtEnabled = isBtEnabled,
              isScanning = isScanning,
              requiredPermissions = viewModel.requiredBluetoothPermissions(),
              onRefreshEnvironment = viewModel::refreshEnvironmentState,
              onSelectDevice = viewModel::selectDevice,
              onStartScan = viewModel::startDiscovery,
              onStopScan = viewModel::stopDiscovery,
              onConnect = viewModel::connectSelected,
              onDisconnect = viewModel::disconnect,
              onSaveProfile = viewModel::saveProfileSettings
            )
          }

          composable(NavDestinationItem.Telemetry.route) {
            TelemetryScreen(
              connectionState = connectionState,
              telemetryState = telemetryState,
              onTogglePolling = viewModel::togglePolling,
              onSelectInterval = viewModel::setPollingInterval,
              onToggleRawHex = viewModel::toggleShowRawHex
            )
          }

          composable(NavDestinationItem.Dtc.route) {
            DtcScreen(
              connectionState = connectionState,
              dtcState = dtcState,
              manualLookupResult = manualDtcLookup,
              onReadDtcs = viewModel::readStoredDtcs,
              onClearDtcs = viewModel::clearDtcs,
              onLookupCode = viewModel::lookupOfflineDtcCode
            )
          }

          composable(NavDestinationItem.Terminal.route) {
            TerminalScreen(
              connectionState = connectionState,
              logs = terminalLogs,
              onSendCommand = viewModel::sendRawTerminalCommand,
              onClearLogs = viewModel::clearTerminalLogs,
              buildExportLogText = viewModel::buildExportLogText
            )
          }
        }
      }
    }
  }
}
