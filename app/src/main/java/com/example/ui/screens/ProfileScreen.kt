package com.example.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.CommandConstants
import com.example.model.haversineMeters
import com.example.model.initialsForName
import com.example.ui.CommandUiState
import com.example.ui.components.SectionHeader
import com.example.ui.components.SosActiveBanner
import com.example.ui.components.StatBox
import com.example.ui.components.StatusPill
import com.example.ui.components.TacticalCard
import com.example.ui.theme.CardSurfaceElevated
import com.example.ui.theme.CommandGold
import com.example.ui.theme.LiveGreen
import com.example.ui.theme.LiveGreenDeep
import com.example.ui.theme.RadarCyan
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun ProfileScreen(
    uiState: CommandUiState,
    onPermissionsUpdated: () -> Unit,
    onOpenWall: () -> Unit,
    onOpenCctv: () -> Unit,
    onOpenMap: () -> Unit,
    onSyncGpsNow: () -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val op = uiState.myOperator

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { _ ->
        onPermissionsUpdated()
        onSyncGpsNow()
    }

    LaunchedEffect(Unit) {
        onPermissionsUpdated()
    }

    val activeSos = uiState.alerts.firstOrNull { it.activeAlert }
    val allGranted = uiState.permissions.cameraGranted &&
        uiState.permissions.micGranted &&
        uiState.permissions.locationGranted

    val hqDistanceText = uiState.myLocation?.let { loc ->
        val dist = haversineMeters(loc.latitude, loc.longitude, CommandConstants.HQ_LAT, CommandConstants.HQ_LNG)
        if (dist <= CommandConstants.HQ_GEOFENCE_METERS) "WITHIN 60m — NEAR HQ" else "${dist.toInt()}m from HQ"
    } ?: "GPS standby"

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 640.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (activeSos != null) {
                SosActiveBanner(alert = activeSos)
            }

            // Operator Hero Card
            TacticalCard(borderColor = CommandGold.copy(alpha = 0.35f)) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(if (uiState.isCommander) CommandGold else LiveGreenDeep),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = initialsForName(op?.name ?: "OP"),
                            style = MaterialTheme.typography.headlineMedium,
                            color = if (uiState.isCommander) Color.Black else Color.White,
                            fontWeight = FontWeight.Black,
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = op?.name ?: "Operator",
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary,
                    )
                    Text(
                        text = "${op?.role ?: "Guard"} • ${op?.zone ?: "Bamunanika"}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatusPill(
                            text = op?.status ?: "APPROVED",
                            containerColor = LiveGreen.copy(alpha = 0.16f),
                            contentColor = LiveGreen,
                        )
                        val code = op?.activationCode
                        if (!code.isNullOrBlank()) {
                            StatusPill(
                                text = code,
                                containerColor = CommandGold.copy(alpha = 0.16f),
                                contentColor = CommandGold,
                            )
                        }
                    }
                }
            }

            // Permissions Card
            TacticalCard(
                borderColor = if (allGranted) LiveGreen.copy(alpha = 0.45f) else CommandGold.copy(alpha = 0.55f),
            ) {
                SectionHeader(
                    title = "PERMISSIONS — CAMERA • MIC • GPS",
                    icon = Icons.Filled.Security,
                    accentColor = if (allGranted) LiveGreen else CommandGold,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PermissionBadgeTile(
                        label = "Camera",
                        granted = uiState.permissions.cameraGranted,
                        icon = Icons.Filled.CameraAlt,
                        modifier = Modifier.weight(1f),
                    )
                    PermissionBadgeTile(
                        label = "Mic",
                        granted = uiState.permissions.micGranted,
                        icon = Icons.Filled.Mic,
                        modifier = Modifier.weight(1f),
                    )
                    PermissionBadgeTile(
                        label = "GPS",
                        granted = uiState.permissions.locationGranted,
                        icon = Icons.Filled.LocationOn,
                        modifier = Modifier.weight(1f),
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Button(
                    onClick = {
                        permissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.CAMERA,
                                Manifest.permission.RECORD_AUDIO,
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION,
                            )
                        )
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (allGranted) LiveGreenDeep else CommandGold,
                        contentColor = if (allGranted) Color.White else Color.Black,
                    ),
                    shape = RoundedCornerShape(13.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .testTag("grant_permissions_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(
                        text = if (allGranted) "PERMISSIONS READY — SYNC GPS NOW" else "ALLOW CAMERA + MIC + GPS NOW",
                        fontWeight = FontWeight.Black,
                    )
                }
            }

            // Quick Command Center Launchpad
            TacticalCard {
                SectionHeader(
                    title = "MY COMMAND CENTER",
                    icon = Icons.Filled.Dashboard,
                    accentColor = CommandGold,
                )

                Button(
                    onClick = onOpenWall,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CommandGold,
                        contentColor = Color.Black,
                    ),
                    shape = RoundedCornerShape(13.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .testTag("shortcut_command_wall"),
                ) {
                    Icon(Icons.Filled.Dashboard, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(8.dp))
                    Text("COMMAND WALL — SOS + INCIDENTS", fontWeight = FontWeight.Black)
                }

                Spacer(modifier = Modifier.height(8.dp))

                Button(
                    onClick = onOpenCctv,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RadarCyan,
                        contentColor = Color.Black,
                    ),
                    shape = RoundedCornerShape(13.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .testTag("shortcut_my_cctv"),
                ) {
                    Icon(Icons.Filled.Videocam, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(8.dp))
                    Text("MY CCTV + 100m NEARBY SYNC", fontWeight = FontWeight.Black)
                }

                Spacer(modifier = Modifier.height(8.dp))

                Button(
                    onClick = onOpenMap,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CardSurfaceElevated,
                        contentColor = RadarCyan,
                    ),
                    shape = RoundedCornerShape(13.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .testTag("shortcut_live_map"),
                ) {
                    Icon(Icons.Filled.Map, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(8.dp))
                    Text("LIVE MAP — ALL MEMBERS & TRAILS", fontWeight = FontWeight.Bold)
                }
            }

            // Operator Info & Telemetry
            TacticalCard {
                SectionHeader(
                    title = "OPERATOR CREDENTIALS",
                    icon = Icons.Filled.Badge,
                    accentColor = TextPrimary,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    StatBox(
                        label = "Live Units",
                        value = "${uiState.unitStatuses.size}",
                        subtitle = hqDistanceText,
                        valueColor = LiveGreen,
                        modifier = Modifier.weight(1f),
                    )
                    StatBox(
                        label = "Live CCTV",
                        value = "${uiState.liveCameras.size}",
                        subtitle = "${uiState.ipCameras.size} IP Cams",
                        valueColor = RadarCyan,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = buildString {
                        appendLine("Name: ${op?.name ?: "--"}")
                        appendLine("Phone: ${op?.phone ?: "--"}")
                        appendLine("Role: ${op?.role ?: "--"} • Zone: ${op?.zone ?: "--"}")
                        appendLine("NIN: ${op?.nin ?: "--"}")
                        append("Code: ${op?.activationCode?.ifBlank { "APPROVED" } ?: "--"}")
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                )
            }

            // System Info + Secure Logout
            TacticalCard {
                SectionHeader(
                    title = "SYSTEM & SECURITY",
                    icon = Icons.Filled.Info,
                    accentColor = TextSecondary,
                )
                Text(
                    text = "BAMUNANIKA COMMAND CENTER • Native Android\nCloud Sync: Firestore Enterprise + Google Sign-In\nHQ Geofence: 0.3476, 32.5825 (60m Zone)",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(
                    onClick = onLogout,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                    shape = RoundedCornerShape(13.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .testTag("profile_logout_button"),
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = TextPrimary)
                    Spacer(modifier = Modifier.size(8.dp))
                    Text("SECURE LOGOUT — LOCK ALL PAGES", color = TextPrimary, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun PermissionBadgeTile(
    label: String,
    granted: Boolean,
    icon: ImageVector,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = if (granted) LiveGreen.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.04f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(
            1.dp,
            if (granted) LiveGreen.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.1f),
        ),
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (granted) LiveGreen else TextSecondary,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = TextPrimary,
            )
            Text(
                text = if (granted) "ALLOWED" else "NEEDED",
                style = MaterialTheme.typography.labelSmall,
                color = if (granted) LiveGreen else CommandGold,
            )
        }
    }
}
