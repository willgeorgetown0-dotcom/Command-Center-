package com.example.ui.screens

import android.Manifest
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.hardware.IpCameraStreamPlayer
import com.example.model.CommandConstants
import com.example.model.IpCamera
import com.example.model.cctvIdFor
import com.example.ui.CommandUiState
import com.example.ui.components.LivePulseBadge
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatBox
import com.example.ui.components.StatusPill
import com.example.ui.components.TacticalCard
import com.example.ui.components.TacticalDropdown
import com.example.ui.components.TacticalTextField
import com.example.ui.theme.CommandGold
import com.example.ui.theme.EmergencyRed
import com.example.ui.theme.EmergencyRedSoft
import com.example.ui.theme.LiveGreen
import com.example.ui.theme.RadarCyan
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

private val DEFAULT_CAM_SLOTS = listOf(
    "CAM 01 — Gate 1" to "Gate 1 — Bamunanika",
    "CAM 02 — Market" to "Market — Bamunanika",
    "CAM 03 — Entebbe Rd" to "Airport Rd — Entebbe",
    "CAM 04 — Gate 2" to "Gate 2 — Bamunanika",
    "CAM 05 — Home 12" to "Home 12 — Bamunanika",
    "CAM 06 — Lake Side" to "Lake Side — Entebbe",
)

@Composable
fun CctvScreen(
    uiState: CommandUiState,
    onPermissionsUpdated: () -> Unit,
    onSetSyncRange: (Int) -> Unit,
    onSetAutoSync: (Boolean) -> Unit,
    onScanNearby: () -> Unit,
    onConnectNearby: (String) -> Unit,
    onStartCctv: (String) -> Unit,
    onStopCctv: () -> Unit,
    onSwitchCamera: () -> Unit,
    onToggleMic: () -> Unit,
    onAddIpCamera: (name: String, ip: String, zone: String, url: String, type: String) -> Unit,
    onRemoveIpCamera: (String) -> Unit,
    onScanWifi: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var guardingLabel by remember { mutableStateOf("Gate 1 — Bamunanika") }
    var ipCamName by remember { mutableStateOf("") }
    var ipCamIp by remember { mutableStateOf("") }
    var ipCamZone by remember { mutableStateOf("Bamunanika") }
    var ipCamUrl by remember { mutableStateOf("") }
    var ipCamType by remember { mutableStateOf("mjpeg") }
    var refreshNonce by remember { mutableIntStateOf(0) }
    var fullscreenIpCam by remember { mutableStateOf<IpCamera?>(null) }

    val cameraPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { _ ->
        onPermissionsUpdated()
    }

    LaunchedEffect(Unit) {
        onPermissionsUpdated()
    }

    val myCctvId = uiState.myOperator?.let { cctvIdFor(it.phone, it.name) } ?: "OFFLINE"

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 820.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // 1. 100m Nearby Auto-Sync Radar
            TacticalCard(borderColor = LiveGreen, borderWidthDp = 1.6f) {
                SectionHeader(
                    title = "NEARBY AUTO-SYNC — ${uiState.syncRangeMeters}m RADAR",
                    icon = Icons.Filled.Radar,
                    accentColor = LiveGreen,
                )
                Text(
                    text = "When an approved Guard phone is within ${uiState.syncRangeMeters}m, live CCTV telemetry auto-syncs to Commander using GPS + local IP / Peer ID.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TacticalDropdown(
                        label = "Sync Range",
                        selected = "${uiState.syncRangeMeters}m",
                        options = CommandConstants.SYNC_RANGES_METERS.map { "${it}m" },
                        onSelected = { label ->
                            label.removeSuffix("m").toIntOrNull()?.let(onSetSyncRange)
                        },
                        modifier = Modifier.weight(1f),
                        testTag = "sync_range_dropdown",
                    )
                    TacticalDropdown(
                        label = "Auto-Sync",
                        selected = if (uiState.autoSyncEnabled) "ON — Auto Connect" else "OFF — Manual",
                        options = listOf("ON — Auto Connect", "OFF — Manual"),
                        onSelected = { sel -> onSetAutoSync(sel.startsWith("ON")) },
                        modifier = Modifier.weight(1f),
                        testTag = "auto_sync_dropdown",
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatBox(
                        label = "Nearby Phones",
                        value = "${uiState.nearbyMatches.size}",
                        subtitle = "Within ${uiState.syncRangeMeters}m",
                        valueColor = LiveGreen,
                        modifier = Modifier.weight(1f),
                    )
                    StatBox(
                        label = "Auto-Connected",
                        value = "${uiState.nearbyMatches.count { it.autoConnected }}",
                        subtitle = "Live feeds",
                        valueColor = RadarCyan,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                if (uiState.nearbyMatches.isEmpty()) {
                    Text(
                        text = if (uiState.myLocation == null) {
                            "GPS standby — Tap SCAN NOW to acquire GPS and detect nearby phones."
                        } else {
                            "No phone within ${uiState.syncRangeMeters}m yet. My GPS: ${"%.5f".format(uiState.myLocation.latitude)}, ${"%.5f".format(uiState.myLocation.longitude)}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                } else {
                    uiState.nearbyMatches.forEach { match ->
                        Surface(
                            color = LiveGreen.copy(alpha = 0.08f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, LiveGreen.copy(alpha = 0.4f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp),
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("${match.camera.name} • ${match.camera.zone}", style = MaterialTheme.typography.bodyMedium, color = TextPrimary, fontWeight = FontWeight.Bold)
                                    StatusPill(
                                        text = "${match.distanceMeters.toInt()}m",
                                        containerColor = LiveGreen.copy(alpha = 0.2f),
                                        contentColor = LiveGreen,
                                    )
                                }
                                Text(
                                    text = "${match.camera.locationLabel} • ID: ${match.camera.cctvId}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                )
                                if (match.camera.localIp.isNotBlank()) {
                                    Text("IP: ${match.camera.localIp}", style = MaterialTheme.typography.labelSmall, color = RadarCyan)
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Button(
                                    onClick = { onConnectNearby(match.camera.cctvId) },
                                    colors = ButtonDefaults.buttonColors(containerColor = RadarCyan, contentColor = Color.Black),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp),
                                ) {
                                    Text(if (match.autoConnected) "AUTO-CONNECTED" else "CONNECT FEED", fontWeight = FontWeight.Black)
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onScanNearby,
                        colors = ButtonDefaults.buttonColors(containerColor = RadarCyan, contentColor = Color.Black),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("scan_nearby_button"),
                    ) {
                        Text("SCAN NOW", fontWeight = FontWeight.Black)
                    }
                    OutlinedButton(
                        onClick = { onSetAutoSync(false) },
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("stop_auto_sync_button"),
                    ) {
                        Text("STOP SYNC", color = TextPrimary)
                    }
                }
            }

            // 2. My Phone Is CCTV — CameraX Live Broadcaster
            TacticalCard(borderColor = RadarCyan.copy(alpha = 0.45f)) {
                SectionHeader(
                    title = "MY PHONE IS CCTV — GO LIVE",
                    icon = Icons.Filled.Videocam,
                    accentColor = RadarCyan,
                    trailing = {
                        if (uiState.isBroadcastingCctv) LivePulseBadge()
                    },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatBox(
                        label = "My CCTV ID",
                        value = if (uiState.isBroadcastingCctv) myCctvId else "STANDBY",
                        subtitle = "Auto-shared to Cloud",
                        valueColor = TextPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    StatBox(
                        label = "Signal",
                        value = if (uiState.isBroadcastingCctv) "LIVE" else "OFFLINE",
                        subtitle = if (uiState.isBroadcastingCctv) "Broadcasting" else "Tap Start",
                        valueColor = if (uiState.isBroadcastingCctv) LiveGreen else EmergencyRedSoft,
                        modifier = Modifier.weight(1f),
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.Black),
                    contentAlignment = Alignment.Center,
                ) {
                    if (uiState.permissions.cameraGranted) {
                        CameraXPreviewSurface(
                            useFrontCamera = uiState.cctvFacing == "user",
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(16.dp),
                        ) {
                            Text(
                                text = "Camera permission needed for live CCTV preview",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                            )
                            Button(
                                onClick = {
                                    cameraPermLauncher.launch(
                                        arrayOf(
                                            Manifest.permission.CAMERA,
                                            Manifest.permission.RECORD_AUDIO,
                                            Manifest.permission.ACCESS_FINE_LOCATION,
                                            Manifest.permission.ACCESS_COARSE_LOCATION,
                                        )
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = CommandGold, contentColor = Color.Black),
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text("ALLOW CAMERA", fontWeight = FontWeight.Black)
                            }
                        }
                    }

                    Surface(
                        color = Color.Black.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp),
                    ) {
                        Text(
                            text = if (uiState.cctvFacing == "user") "FRONT CAM" else "BACK CAM",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextPrimary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                TacticalTextField(
                    value = guardingLabel,
                    onValueChange = { guardingLabel = it },
                    label = "What Are You Guarding?",
                    placeholder = "Gate 1 — Bamunanika",
                    testTag = "cctv_guarding_label_input",
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onStartCctv(guardingLabel) },
                        colors = ButtonDefaults.buttonColors(containerColor = EmergencyRed, contentColor = Color.White),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 50.dp)
                            .testTag("start_live_cctv_button"),
                    ) {
                        Text("START LIVE CCTV", fontWeight = FontWeight.Black)
                    }
                    OutlinedButton(
                        onClick = onStopCctv,
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(0.65f)
                            .heightIn(min = 50.dp)
                            .testTag("stop_live_cctv_button"),
                    ) {
                        Text("STOP", color = TextPrimary, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onSwitchCamera,
                        border = BorderStroke(1.dp, RadarCyan.copy(alpha = 0.45f)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("switch_camera_button"),
                    ) {
                        Icon(Icons.Filled.Cameraswitch, contentDescription = null, tint = RadarCyan, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("SWITCH", color = RadarCyan, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onToggleMic,
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("toggle_mic_button"),
                    ) {
                        Icon(
                            imageVector = if (uiState.cctvMicEnabled) Icons.Filled.Mic else Icons.Filled.MicOff,
                            contentDescription = null,
                            tint = if (uiState.cctvMicEnabled) LiveGreen else TextSecondary,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("MIC: ${if (uiState.cctvMicEnabled) "ON" else "OFF"}", color = TextPrimary)
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Local WiFi IP: ${uiState.localIpv4 ?: "Not detected"} • Peer: $myCctvId",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                )
            }

            // 3. Real IP / WiFi Camera Manager
            TacticalCard(borderColor = RadarCyan, borderWidthDp = 1.5f) {
                SectionHeader(
                    title = "REAL CCTV — IP / WIFI CAMERA",
                    icon = Icons.Filled.Wifi,
                    accentColor = RadarCyan,
                )
                Text(
                    text = "Supports MJPEG (http://192.168.1.64/mjpeg), ESP32-CAM (:81/stream), JPEG Snapshots, or MediaMTX HLS. RTSP URLs must be converted via MediaMTX.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
                if (uiState.isCommander) {
                    Spacer(modifier = Modifier.height(10.dp))
                    TacticalTextField(
                        value = ipCamName,
                        onValueChange = { ipCamName = it },
                        label = "Camera Name *",
                        placeholder = "Gate 1 — Real CCTV",
                        testTag = "ip_cam_name_input",
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TacticalTextField(
                            value = ipCamIp,
                            onValueChange = { ipCamIp = it },
                            label = "Camera IP *",
                            placeholder = "192.168.1.64",
                            modifier = Modifier.weight(1f),
                            testTag = "ip_cam_ip_input",
                        )
                        TacticalDropdown(
                            label = "Zone",
                            selected = ipCamZone,
                            options = CommandConstants.ZONES,
                            onSelected = { ipCamZone = it },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    TacticalTextField(
                        value = ipCamUrl,
                        onValueChange = { ipCamUrl = it },
                        label = "Stream URL *",
                        placeholder = "http://192.168.1.64:80/mjpeg",
                        testTag = "ip_cam_url_input",
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    TacticalDropdown(
                        label = "Stream Type",
                        selected = ipCamType,
                        options = listOf("mjpeg", "image", "hls"),
                        onSelected = { ipCamType = it },
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = {
                            onAddIpCamera(ipCamName, ipCamIp, ipCamZone, ipCamUrl, ipCamType)
                            ipCamName = ""
                            ipCamIp = ""
                            ipCamUrl = ""
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = RadarCyan, contentColor = Color.Black),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .testTag("add_ip_camera_button"),
                    ) {
                        Icon(Icons.Filled.AddCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("ADD REAL IP CAMERA — SYNC", fontWeight = FontWeight.Black)
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onScanWifi,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("scan_wifi_button"),
                ) {
                    Text(
                        text = if (uiState.localIpv4 != null) "WIFI: ${uiState.localIpv4} (SUBNET ${uiState.localSubnet}x)" else "SCAN MY WIFI SUBNET",
                        color = TextPrimary,
                    )
                }

                if (uiState.ipCameras.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    uiState.ipCameras.forEach { cam ->
                        val sameWifi = uiState.localSubnet.isNotBlank() && cam.subnet == uiState.localSubnet
                        Surface(
                            color = Color.Black.copy(alpha = 0.35f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp),
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(cam.name, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                        Text("${cam.ipAddress} • ${cam.zone} • ${cam.streamType.uppercase()}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                    }
                                    if (uiState.isCommander) {
                                        IconButton(
                                            onClick = { onRemoveIpCamera(cam.id) },
                                            modifier = Modifier.size(48.dp),
                                        ) {
                                            Icon(Icons.Filled.Delete, contentDescription = "Remove IP Camera", tint = EmergencyRedSoft)
                                        }
                                    }
                                }
                                StatusPill(
                                    text = if (sameWifi) "SAME WIFI SUBNET" else "EXTERNAL / OTHER SUBNET",
                                    containerColor = if (sameWifi) LiveGreen.copy(alpha = 0.16f) else CommandGold.copy(alpha = 0.16f),
                                    contentColor = if (sameWifi) LiveGreen else CommandGold,
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(165.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { fullscreenIpCam = cam },
                                ) {
                                    IpCameraStreamPlayer(
                                        streamUrl = cam.streamUrl,
                                        streamType = cam.streamType,
                                        refreshNonce = refreshNonce,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                OutlinedButton(
                                    onClick = { refreshNonce++ },
                                    border = BorderStroke(1.dp, RadarCyan.copy(alpha = 0.45f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp),
                                ) {
                                    Icon(Icons.Filled.Refresh, contentDescription = null, tint = RadarCyan, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.size(6.dp))
                                    Text("REFRESH STREAM", color = RadarCyan)
                                }
                            }
                        }
                    }
                }
            }

            // 4. 6-Slot CCTV Wall Grid
            TacticalCard {
                SectionHeader(
                    title = "CCTV WALL — LIVE FEEDS",
                    icon = Icons.Filled.Videocam,
                    accentColor = RadarCyan,
                    trailing = {
                        StatusPill(
                            text = "${uiState.liveCameras.size} LIVE",
                            containerColor = LiveGreen.copy(alpha = 0.15f),
                            contentColor = LiveGreen,
                        )
                    },
                )
                if (uiState.liveCameras.isNotEmpty()) {
                    uiState.liveCameras.forEach { cam ->
                        Surface(
                            color = RadarCyan.copy(alpha = 0.08f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, RadarCyan.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${cam.name} • ${cam.zone}", style = MaterialTheme.typography.bodyMedium, color = TextPrimary, fontWeight = FontWeight.Bold)
                                    Text("${cam.locationLabel} • ${cam.cctvId}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                    Text("Started: ${cam.startedAtLabel} • Mic: ${if (cam.micEnabled) "ON" else "OFF"}", style = MaterialTheme.typography.labelSmall, color = RadarCyan)
                                }
                                LivePulseBadge()
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                }

                DEFAULT_CAM_SLOTS.chunked(2).forEach { rowSlots ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        rowSlots.forEachIndexed { idx, (label, zoneName) ->
                            val camIndex = DEFAULT_CAM_SLOTS.indexOf(label to zoneName)
                            val activeCam = uiState.liveCameras.getOrNull(camIndex)
                            Surface(
                                color = Color.Black,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                                modifier = Modifier.weight(1f),
                            ) {
                                Column {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(92.dp)
                                            .background(Color(0xFF0A101D)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = activeCam?.cctvId ?: "STANDBY",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (activeCam != null) LiveGreen else TextMuted,
                                        )
                                        Surface(
                                            color = Color.Black.copy(alpha = 0.7f),
                                            shape = RoundedCornerShape(999.dp),
                                            modifier = Modifier
                                                .align(Alignment.TopStart)
                                                .padding(6.dp),
                                        ) {
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = TextPrimary,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                            )
                                        }
                                    }
                                    Column(modifier = Modifier.padding(8.dp)) {
                                        Text(zoneName, style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                                        Text(
                                            text = activeCam?.let { "LIVE — ${it.name}" } ?: "Waiting...",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (activeCam != null) LiveGreen else TextSecondary,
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

    fullscreenIpCam?.let { cam ->
        Dialog(onDismissRequest = { fullscreenIpCam = null }) {
            Surface(
                color = Color.Black,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, RadarCyan),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(cam.name, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        IconButton(onClick = { fullscreenIpCam = null }) {
                            Icon(Icons.Filled.Close, contentDescription = "Close Fullscreen", tint = TextPrimary)
                        }
                    }
                    IpCameraStreamPlayer(
                        streamUrl = cam.streamUrl,
                        streamType = cam.streamType,
                        refreshNonce = refreshNonce,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(300.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun CameraXPreviewSurface(
    useFrontCamera: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember { PreviewView(context) }

    DisposableEffect(lifecycleOwner, useFrontCamera) {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        val executor = ContextCompat.getMainExecutor(context)
        val listener = Runnable {
            try {
                val cameraProvider = cameraProviderFuture.get()
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                val selector = if (useFrontCamera) {
                    CameraSelector.DEFAULT_FRONT_CAMERA
                } else {
                    CameraSelector.DEFAULT_BACK_CAMERA
                }
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(lifecycleOwner, selector, preview)
            } catch (e: Exception) {
                Log.w("CameraXPreview", "Failed to bind CameraX preview: ${e.message}")
            }
        }
        cameraProviderFuture.addListener(listener, executor)
        onDispose {
            try {
                cameraProviderFuture.get().unbindAll()
            } catch (_: Exception) {
            }
        }
    }

    AndroidView(
        factory = { previewView },
        modifier = modifier,
    )
}
