package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.CommandRepository
import com.example.data.authStateFlow
import com.example.data.signOutWithCleanup
import com.example.hardware.LocationAndWifiHelper
import com.example.ui.AccessGateState
import com.example.ui.CommandViewModel
import com.example.ui.components.CommandTopHeader
import com.example.ui.screens.CctvScreen
import com.example.ui.screens.CommandWallScreen
import com.example.ui.screens.GoogleSignInGateScreen
import com.example.ui.screens.LiveMapScreen
import com.example.ui.screens.OperatorAccessGateScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.theme.CardSurface
import com.example.ui.theme.CommandCenterTheme
import com.example.ui.theme.CommandGold
import com.example.ui.theme.EmergencyRed
import com.example.ui.theme.HeaderSurface
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VoidBackground
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

private const val ROUTE_PROFILE = "profile"
private const val ROUTE_COMMAND_WALL = "command_wall"
private const val ROUTE_CCTV = "cctv"
private const val ROUTE_LIVE_MAP = "live_map"

private data class CommandNavItem(
    val route: String,
    val labelRes: Int,
    val icon: ImageVector,
    val testTag: String,
)

private val NAV_ITEMS = listOf(
    CommandNavItem(ROUTE_PROFILE, R.string.nav_profile, Icons.Filled.Person, "nav_profile"),
    CommandNavItem(ROUTE_COMMAND_WALL, R.string.nav_wall, Icons.Filled.Dashboard, "nav_wall"),
    CommandNavItem(ROUTE_CCTV, R.string.nav_cctv, Icons.Filled.Videocam, "nav_cctv"),
    CommandNavItem(ROUTE_LIVE_MAP, R.string.nav_map, Icons.Filled.Map, "nav_map"),
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            CommandCenterTheme {
                CommandCenterRoot()
            }
        }
    }
}

@Composable
fun CommandCenterRoot() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val currentUser by Firebase.auth.authStateFlow().collectAsStateWithLifecycle(
        initialValue = Firebase.auth.currentUser
    )

    val user = currentUser
    if (user == null) {
        GoogleSignInGateScreen(onAuthSuccess = {})
        return
    }

    key(user.uid) {
        val viewModel: CommandViewModel = viewModel(
            key = user.uid,
            factory = viewModelFactory {
                initializer {
                    CommandViewModel(
                        repository = CommandRepository(context.applicationContext),
                        currentUserId = user.uid,
                        currentUserEmail = user.email,
                        isEmailVerified = user.isEmailVerified,
                        currentUserDisplayName = user.displayName,
                    )
                }
            },
        )
        val uiState by viewModel.uiState.collectAsStateWithLifecycle()

        LaunchedEffect(user.uid) {
            viewModel.refreshPermissionsAndNetwork(context)
        }

        val handleSignOut: () -> Unit = {
            signOutWithCleanup(
                credentialManager = credentialManager,
                scope = scope,
            )
        }

        val gate = uiState.accessGate
        if (gate !is AccessGateState.Approved) {
            OperatorAccessGateScreen(
                uiState = uiState,
                userEmail = user.email,
                onShieldTap = { viewModel.onShieldLogoTapped() },
                onVerifyCommanderPin = { viewModel.verifyCommanderPin(it) },
                onRegister = { name, phone, nin, zone, role ->
                    viewModel.registerOperator(name, phone, nin, zone, role)
                },
                onVerifyCode = { viewModel.verifyActivationCode(it) },
                onSignOut = handleSignOut,
            )
        } else {
            val navController = rememberNavController()
            val navBackStackEntry by navController.currentBackStackEntryAsState()
            val currentRoute = navBackStackEntry?.destination?.route ?: ROUTE_PROFILE
            val snackbarHostState = remember { SnackbarHostState() }

            LaunchedEffect(uiState.permissions.locationGranted, uiState.isLiveTrackingEnabled, gate.profile.userId) {
                if (uiState.permissions.locationGranted && uiState.isLiveTrackingEnabled) {
                    LocationAndWifiHelper.observeLocationUpdates(context, intervalMs = 5_000L)
                        .collect { fix ->
                            viewModel.onRealTimeLocationFix(fix)
                        }
                }
            }

            LaunchedEffect(uiState.statusMessage, uiState.errorMessage) {
                val msg = uiState.errorMessage ?: uiState.statusMessage
                if (!msg.isNullOrBlank()) {
                    snackbarHostState.showSnackbar(msg)
                    viewModel.clearBannerMessages()
                }
            }

            val navigateToTab: (String) -> Unit = { route ->
                navController.navigate(route) {
                    popUpTo(navController.graph.findStartDestination().id) {
                        saveState = true
                    }
                    launchSingleTop = true
                    restoreState = true
                }
            }

            val operatorChip = buildString {
                append(gate.profile.name)
                append(" • ")
                append(if (gate.isCommander) "COMMANDER" else gate.profile.role.uppercase())
            }

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .background(VoidBackground),
            ) {
                val useNavRail = maxWidth >= 600.dp

                Scaffold(
                    containerColor = VoidBackground,
                    snackbarHost = {
                        SnackbarHost(hostState = snackbarHostState) { data ->
                            val isError = uiState.errorMessage != null
                            Snackbar(
                                snackbarData = data,
                                containerColor = if (isError) EmergencyRed else CardSurface,
                                contentColor = TextPrimary,
                            )
                        }
                    },
                    topBar = {
                        CommandTopHeader(
                            operatorLabel = operatorChip,
                            isLiveCloud = true,
                            onShieldTap = { viewModel.onShieldLogoTapped() },
                        )
                    },
                    bottomBar = {
                        if (!useNavRail) {
                            NavigationBar(
                                containerColor = HeaderSurface,
                                contentColor = TextPrimary,
                                modifier = Modifier.navigationBarsPadding(),
                            ) {
                                NAV_ITEMS.forEach { item ->
                                    val selected = currentRoute == item.route
                                    val labelText = stringResource(item.labelRes)
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { navigateToTab(item.route) },
                                        icon = {
                                            Icon(
                                                imageVector = item.icon,
                                                contentDescription = labelText,
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = labelText,
                                                style = MaterialTheme.typography.labelSmall,
                                                maxLines = 1,
                                            )
                                        },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = Color.Black,
                                            selectedTextColor = CommandGold,
                                            indicatorColor = CommandGold,
                                            unselectedIconColor = TextSecondary,
                                            unselectedTextColor = TextSecondary,
                                        ),
                                        modifier = Modifier.testTag(item.testTag),
                                    )
                                }
                            }
                        }
                    },
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                    ) {
                        if (useNavRail) {
                            NavigationRail(
                                containerColor = HeaderSurface,
                                contentColor = TextPrimary,
                                modifier = Modifier.fillMaxHeight(),
                            ) {
                                NAV_ITEMS.forEach { item ->
                                    val selected = currentRoute == item.route
                                    val labelText = stringResource(item.labelRes)
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { navigateToTab(item.route) },
                                        icon = {
                                            Icon(
                                                imageVector = item.icon,
                                                contentDescription = labelText,
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = labelText,
                                                style = MaterialTheme.typography.labelSmall,
                                                maxLines = 1,
                                            )
                                        },
                                        colors = NavigationRailItemDefaults.colors(
                                            selectedIconColor = Color.Black,
                                            selectedTextColor = CommandGold,
                                            indicatorColor = CommandGold,
                                            unselectedIconColor = TextSecondary,
                                            unselectedTextColor = TextSecondary,
                                        ),
                                        modifier = Modifier.testTag(item.testTag),
                                    )
                                }
                            }
                        }

                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                            Column(modifier = Modifier.fillMaxSize()) {
                                NavHost(
                                    navController = navController,
                                    startDestination = ROUTE_PROFILE,
                                    modifier = Modifier.fillMaxSize(),
                                ) {
                                    composable(ROUTE_PROFILE) {
                                        ProfileScreen(
                                            uiState = uiState,
                                            onPermissionsUpdated = { viewModel.refreshPermissionsAndNetwork(context) },
                                            onOpenWall = { navigateToTab(ROUTE_COMMAND_WALL) },
                                            onOpenCctv = { navigateToTab(ROUTE_CCTV) },
                                            onOpenMap = { navigateToTab(ROUTE_LIVE_MAP) },
                                            onSyncGpsNow = { viewModel.updateMyLocationNow(context) },
                                            onLogout = handleSignOut,
                                        )
                                    }
                                    composable(ROUTE_COMMAND_WALL) {
                                        CommandWallScreen(
                                            uiState = uiState,
                                            onUpdateLocation = { viewModel.updateMyLocationNow(context) },
                                            onSendSos = { drill -> viewModel.sendSos(drill) },
                                            onClearAlerts = { viewModel.clearAlerts() },
                                            onSendBroadcast = { msg -> viewModel.sendBroadcast(msg) },
                                            onSubmitIncident = { type, sev, desc ->
                                                viewModel.submitIncident(type, sev, desc)
                                            },
                                            onCheckInGuest = { name, phone, purpose ->
                                                viewModel.checkInGuest(name, phone, purpose)
                                            },
                                            onLogFuel = { litres, cost, vehicle ->
                                                viewModel.logFuel(litres, cost, vehicle)
                                            },
                                            onApproveOperator = { target -> viewModel.approveOperator(target) },
                                            onRejectOrRevokeOperator = { target, reason ->
                                                viewModel.rejectOrRevokeOperator(target, reason)
                                            },
                                            onNotifyCopied = { code ->
                                                viewModel.notifyCopiedCode(code)
                                            },
                                        )
                                    }
                                    composable(ROUTE_CCTV) {
                                        CctvScreen(
                                            uiState = uiState,
                                            onPermissionsUpdated = { viewModel.refreshPermissionsAndNetwork(context) },
                                            onSetSyncRange = { meters -> viewModel.setSyncRangeMeters(meters) },
                                            onSetAutoSync = { enabled -> viewModel.setAutoSyncEnabled(enabled) },
                                            onScanNearby = { viewModel.updateMyLocationNow(context) },
                                            onConnectNearby = { cctvId -> viewModel.connectNearbyCamera(cctvId) },
                                            onStartCctv = { label -> viewModel.startCctvBroadcast(context, label) },
                                            onStopCctv = { viewModel.stopCctvBroadcast() },
                                            onSwitchCamera = { viewModel.switchCctvFacing() },
                                            onToggleMic = { viewModel.toggleCctvMic() },
                                            onAddIpCamera = { name, ip, zone, url, type ->
                                                viewModel.addIpCamera(name, ip, zone, url, type)
                                            },
                                            onRemoveIpCamera = { id -> viewModel.removeIpCamera(id) },
                                            onScanWifi = { viewModel.scanWifiIp() },
                                        )
                                    }
                                    composable(ROUTE_LIVE_MAP) {
                                        LiveMapScreen(
                                            uiState = uiState,
                                            onPermissionsUpdated = { viewModel.refreshPermissionsAndNetwork(context) },
                                            onToggleLiveTracking = { enabled -> viewModel.setLiveTrackingEnabled(enabled) },
                                            onUpdateLocation = { viewModel.updateMyLocationNow(context) },
                                            onToggleTrail = { uid -> viewModel.toggleTrail(uid) },
                                            onShowAllTrails = { viewModel.showAllTrails() },
                                            onHideAllTrails = { viewModel.hideAllTrails() },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
