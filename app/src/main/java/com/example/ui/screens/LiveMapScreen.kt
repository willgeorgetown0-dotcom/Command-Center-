package com.example.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColor
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Route
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.CommandConstants
import com.example.model.UnitStatus
import com.example.model.haversineMeters
import com.example.ui.CommandUiState
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.TacticalCard
import com.example.ui.theme.CardSurfaceElevated
import com.example.ui.theme.CommandGold
import com.example.ui.theme.LiveGreen
import com.example.ui.theme.LiveGreenDeep
import com.example.ui.theme.RadarCyan
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

private val TRAIL_PALETTE = listOf(
    Color(0xFF00E676),
    Color(0xFFFFC107),
    Color(0xFF00D4FF),
    Color(0xFFFF5252),
    Color(0xFFFF8F00),
    Color(0xFF7C4DFF),
)

private fun trailColorFor(userId: String): Color {
    val hash = abs(userId.hashCode())
    return TRAIL_PALETTE[hash % TRAIL_PALETTE.size]
}

private fun projectToCanvas(
    lat: Double,
    lng: Double,
    originLat: Double,
    originLng: Double,
    canvasCenter: Offset,
    pixelsPerDegree: Float,
): Offset {
    val dx = ((lng - originLng) * pixelsPerDegree).toFloat()
    val dy = -((lat - originLat) * pixelsPerDegree).toFloat()
    return Offset(canvasCenter.x + dx, canvasCenter.y + dy)
}

@Composable
fun LiveMapScreen(
    uiState: CommandUiState,
    onPermissionsUpdated: () -> Unit,
    onToggleLiveTracking: (Boolean) -> Unit,
    onUpdateLocation: () -> Unit,
    onToggleTrail: (String) -> Unit,
    onShowAllTrails: () -> Unit,
    onHideAllTrails: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val trackedUnits = remember(uiState.unitStatuses) {
        uiState.unitStatuses.filter { it.lastLat != null && it.lastLng != null }
    }
    var selectedUnitId by remember { mutableStateOf<String?>(null) }
    val selectedUnit = remember(selectedUnitId, uiState.unitStatuses) {
        uiState.unitStatuses.firstOrNull { it.userId == selectedUnitId }
    }

    var mapOriginLat by remember { mutableDoubleStateOf(CommandConstants.HQ_LAT) }
    var mapOriginLng by remember { mutableDoubleStateOf(CommandConstants.HQ_LNG) }
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { _ ->
        onPermissionsUpdated()
        onUpdateLocation()
    }

    LaunchedEffect(Unit) {
        onPermissionsUpdated()
    }

    val isTrackingActive = uiState.permissions.locationGranted && uiState.isLiveTrackingEnabled
    val pulseTransition = rememberInfiniteTransition(label = "gpsPulse")
    val pulseColor by pulseTransition.animateColor(
        initialValue = LiveGreen,
        targetValue = LiveGreen.copy(alpha = 0.25f),
        animationSpec = infiniteRepeatable(
            animation = tween(850),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "gpsDotAlpha",
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 760.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (!uiState.permissions.locationGranted) {
                TacticalCard(borderColor = CommandGold.copy(alpha = 0.65f)) {
                    SectionHeader(
                        title = "LOCATION PERMISSION REQUIRED",
                        icon = Icons.Filled.GpsFixed,
                        accentColor = CommandGold,
                    )
                    Text(
                        text = "Grant Google Play Services Location access to broadcast your live patrol position and track security personnel in real time.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = {
                            locationPermissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION,
                                )
                            )
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CommandGold,
                            contentColor = Color.Black,
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("map_enable_location_button"),
                    ) {
                        Icon(Icons.Filled.GpsFixed, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.size(8.dp))
                        Text("ENABLE REAL-TIME GPS", fontWeight = FontWeight.Black)
                    }
                }
            }

            TacticalCard(borderColor = RadarCyan.copy(alpha = 0.4f)) {
                SectionHeader(
                    title = "LIVE MAP — REAL-TIME PERSONNEL",
                    icon = Icons.Filled.LocationOn,
                    accentColor = RadarCyan,
                    trailing = {
                        StatusPill(
                            text = "${trackedUnits.size} LIVE",
                            containerColor = LiveGreen.copy(alpha = 0.16f),
                            contentColor = LiveGreen,
                        )
                    },
                )

                // Real-time Fused Location telemetry strip
                Surface(
                    color = Color.Black.copy(alpha = 0.35f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(
                        1.dp,
                        if (isTrackingActive) LiveGreen.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.1f),
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(if (isTrackingActive) pulseColor else TextMuted),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            val fix = uiState.myLocation
                            Text(
                                text = when {
                                    !uiState.permissions.locationGranted -> "GPS Permission Needed"
                                    !uiState.isLiveTrackingEnabled -> "Play Services GPS Paused"
                                    fix != null ->
                                        "FUSED GPS: ${"%.5f".format(fix.latitude)}, ${"%.5f".format(fix.longitude)} (±${fix.accuracyMeters.toInt()}m)"
                                    else -> "Play Services GPS: Acquiring fix..."
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isTrackingActive) TextPrimary else TextSecondary,
                                fontWeight = FontWeight.Bold,
                            )
                            val subText = buildString {
                                val fix = uiState.myLocation
                                if (fix != null) {
                                    val dist = haversineMeters(
                                        fix.latitude,
                                        fix.longitude,
                                        CommandConstants.HQ_LAT,
                                        CommandConstants.HQ_LNG,
                                    )
                                    val zone = if (dist <= CommandConstants.HQ_GEOFENCE_METERS) {
                                        "AT HQ (<60m)"
                                    } else {
                                        "${dist.toInt()}m from HQ"
                                    }
                                    append(zone)
                                    append(" • ")
                                    append("${"%.1f".format(fix.speedMps * 3.6f)} km/h")
                                } else {
                                    append("5s real-time interval")
                                }
                                if (!uiState.lastCloudGpsSyncLabel.isNullOrBlank()) {
                                    append(" • Synced ${uiState.lastCloudGpsSyncLabel}")
                                }
                            }
                            Text(
                                text = subText,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isTrackingActive) LiveGreen else TextMuted,
                            )
                        }
                        OutlinedButton(
                            onClick = { onToggleLiveTracking(!uiState.isLiveTrackingEnabled) },
                            border = BorderStroke(
                                1.dp,
                                if (uiState.isLiveTrackingEnabled) LiveGreen.copy(alpha = 0.55f) else CommandGold.copy(alpha = 0.55f),
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("toggle_live_tracking_button"),
                        ) {
                            Icon(
                                imageVector = if (uiState.isLiveTrackingEnabled) Icons.Filled.PauseCircle else Icons.Filled.PlayCircle,
                                contentDescription = null,
                                tint = if (uiState.isLiveTrackingEnabled) LiveGreen else CommandGold,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.size(5.dp))
                            Text(
                                text = if (uiState.isLiveTrackingEnabled) "LIVE ON" else "PAUSED",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (uiState.isLiveTrackingEnabled) LiveGreen else CommandGold,
                                fontWeight = FontWeight.Black,
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = {
                            mapOriginLat = CommandConstants.HQ_LAT
                            mapOriginLng = CommandConstants.HQ_LNG
                            zoomScale = 1f
                            panOffset = Offset.Zero
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = RadarCyan,
                            contentColor = Color.Black,
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("center_map_button"),
                    ) {
                        Icon(Icons.Filled.CenterFocusStrong, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("CENTER HQ", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Black)
                    }

                    OutlinedButton(
                        onClick = {
                            val myLoc = uiState.myLocation
                            if (myLoc != null) {
                                mapOriginLat = myLoc.latitude
                                mapOriginLng = myLoc.longitude
                                panOffset = Offset.Zero
                                zoomScale = zoomScale.coerceAtLeast(1.6f)
                            } else {
                                onUpdateLocation()
                            }
                        },
                        border = BorderStroke(1.dp, CommandGold.copy(alpha = 0.55f)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("center_me_button"),
                    ) {
                        Icon(Icons.Filled.GpsFixed, contentDescription = null, tint = CommandGold, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("MY UNIT", color = CommandGold, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        onClick = onUpdateLocation,
                        border = BorderStroke(1.dp, LiveGreen.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("map_update_gps_button"),
                    ) {
                        Icon(Icons.Filled.MyLocation, contentDescription = null, tint = LiveGreen, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("SYNC NOW", color = LiveGreen, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Interactive Tactical Radar Canvas
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(350.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF06101F))
                        .onSizeChanged { canvasSize = it }
                        .pointerInput(trackedUnits, mapOriginLat, mapOriginLng, zoomScale, panOffset, canvasSize) {
                            detectTapGestures { tapOffset ->
                                if (canvasSize.width <= 0 || canvasSize.height <= 0) return@detectTapGestures
                                val minDim = min(canvasSize.width, canvasSize.height).toFloat()
                                val pixelsPerDegree = (minDim * 0.42f / 0.015f) * zoomScale
                                val originCenter = Offset(
                                    x = canvasSize.width / 2f + panOffset.x,
                                    y = canvasSize.height / 2f + panOffset.y,
                                )
                                val maxTapDistPx = with(density) { 32.dp.toPx() }
                                var nearest: UnitStatus? = null
                                var bestDist = maxTapDistPx
                                for (unit in trackedUnits) {
                                    val lat = unit.lastLat ?: continue
                                    val lng = unit.lastLng ?: continue
                                    val pt = projectToCanvas(lat, lng, mapOriginLat, mapOriginLng, originCenter, pixelsPerDegree)
                                    val d = hypot(tapOffset.x - pt.x, tapOffset.y - pt.y)
                                    if (d < bestDist) {
                                        bestDist = d
                                        nearest = unit
                                    }
                                }
                                if (nearest != null) {
                                    selectedUnitId = nearest.userId
                                }
                            }
                        }
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                zoomScale = (zoomScale * zoom).coerceIn(0.4f, 8f)
                                panOffset = Offset(
                                    x = (panOffset.x + pan.x).coerceIn(-1000f, 1000f),
                                    y = (panOffset.y + pan.y).coerceIn(-1000f, 1000f),
                                )
                            }
                        },
                ) {
                    TacticalMapCanvas(
                        units = trackedUnits,
                        uiState = uiState,
                        selectedUnitId = selectedUnitId,
                        originLat = mapOriginLat,
                        originLng = mapOriginLng,
                        zoomScale = zoomScale,
                        panOffset = panOffset,
                        textMeasurer = textMeasurer,
                        modifier = Modifier.fillMaxSize(),
                    )

                    Surface(
                        color = Color.Black.copy(alpha = 0.7f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp),
                    ) {
                        Text(
                            text = "HQ 0.3476, 32.5825 • ${"%.1f".format(zoomScale)}x • Tap unit to inspect",
                            style = MaterialTheme.typography.labelSmall,
                            color = CommandGold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    LegendDot(color = LiveGreen, label = "LIVE CCTV")
                    LegendDot(color = CommandGold, label = "PATROL GPS")
                    LegendDot(color = RadarCyan, label = "MY GPS")
                    LegendDot(color = TextMuted, label = "OFFLINE")
                }

                selectedUnit?.let { unit ->
                    Spacer(modifier = Modifier.height(10.dp))
                    val lat = unit.lastLat
                    val lng = unit.lastLng
                    val dist = if (lat != null && lng != null) {
                        val m = haversineMeters(lat, lng, CommandConstants.HQ_LAT, CommandConstants.HQ_LNG)
                        if (m <= CommandConstants.HQ_GEOFENCE_METERS) "WITHIN 60m — NEAR HQ" else "${m.toInt()}m from HQ"
                    } else "--"
                    val distFromMe = if (lat != null && lng != null && uiState.myLocation != null) {
                        val m = haversineMeters(lat, lng, uiState.myLocation.latitude, uiState.myLocation.longitude)
                        " • ${m.toInt()}m from you"
                    } else ""
                    Surface(
                        color = CardSurfaceElevated,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, RadarCyan.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "${unit.name} • ${unit.role} (${unit.zone})",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary,
                                    modifier = Modifier.weight(1f),
                                )
                                if (lat != null && lng != null) {
                                    OutlinedButton(
                                        onClick = {
                                            mapOriginLat = lat
                                            mapOriginLng = lng
                                            panOffset = Offset.Zero
                                            zoomScale = zoomScale.coerceAtLeast(1.8f)
                                        },
                                        border = BorderStroke(1.dp, RadarCyan.copy(alpha = 0.5f)),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    ) {
                                        Text("FOCUS", style = MaterialTheme.typography.labelSmall, color = RadarCyan)
                                    }
                                }
                            }
                            Text(
                                text = "$dist$distFromMe • ${if (unit.cctvLive) "● LIVE CCTV" else "○ Camera OFF"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (unit.cctvLive) LiveGreen else TextSecondary,
                            )
                            if (lat != null && lng != null) {
                                Text(
                                    text = "Coords: ${"%.5f".format(lat)}, ${"%.5f".format(lng)} • Updated: ${unit.lastSeenLabel.ifBlank { "--" }}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = RadarCyan,
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = onShowAllTrails,
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("show_all_trails_button"),
                    ) {
                        Text("SHOW ALL TRAILS", color = TextPrimary, style = MaterialTheme.typography.labelMedium)
                    }
                    OutlinedButton(
                        onClick = onHideAllTrails,
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("hide_all_trails_button"),
                    ) {
                        Text("HIDE ALL", color = TextSecondary, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            // Member list & trail toggles
            TacticalCard {
                SectionHeader(
                    title = "SECURITY PERSONNEL & PATROL TRAILS",
                    icon = Icons.Filled.Route,
                    accentColor = CommandGold,
                )
                if (uiState.unitStatuses.isEmpty()) {
                    Text(
                        text = "No approved units sharing location yet. Enable GPS or tap SYNC NOW to broadcast your live position.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                } else {
                    uiState.unitStatuses.forEach { unit ->
                        val hasTrail = unit.userId in uiState.visibleTrailUserIds
                        val isSelected = selectedUnitId == unit.userId
                        val distText = if (unit.lastLat != null && unit.lastLng != null) {
                            val d = haversineMeters(unit.lastLat, unit.lastLng, CommandConstants.HQ_LAT, CommandConstants.HQ_LNG)
                            if (d <= 60.0) "WITHIN 60m — NEAR HQ" else "${d.toInt()}m from HQ"
                        } else {
                            "GPS OFF"
                        }
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    selectedUnitId = unit.userId
                                    if (unit.lastLat != null && unit.lastLng != null) {
                                        mapOriginLat = unit.lastLat
                                        mapOriginLng = unit.lastLng
                                        panOffset = Offset.Zero
                                    }
                                },
                            color = if (isSelected) RadarCyan.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.28f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) RadarCyan.copy(alpha = 0.6f) else Color.White.copy(alpha = 0.08f),
                            ),
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(
                                            when {
                                                unit.cctvLive -> LiveGreenDeep
                                                unit.lastLat != null -> CommandGold
                                                else -> TextMuted
                                            }
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = unit.initials,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (!unit.cctvLive && unit.lastLat != null) Color.Black else Color.White,
                                        fontWeight = FontWeight.Black,
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${unit.name} • ${unit.role}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextPrimary,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        text = "${unit.zone} • $distText",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary,
                                    )
                                    if (unit.lastSeenLabel.isNotBlank()) {
                                        Text(
                                            text = "Seen ${unit.lastSeenLabel}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextMuted,
                                        )
                                    }
                                }
                                OutlinedButton(
                                    onClick = { onToggleTrail(unit.userId) },
                                    border = BorderStroke(
                                        1.dp,
                                        if (hasTrail) trailColorFor(unit.userId) else Color.White.copy(alpha = 0.16f),
                                    ),
                                    shape = RoundedCornerShape(20.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("toggle_trail_${unit.userId}"),
                                ) {
                                    Text(
                                        text = if (hasTrail) "TRAIL ON" else "TRAIL OFF",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (hasTrail) trailColorFor(unit.userId) else TextSecondary,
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

@Composable
private fun TacticalMapCanvas(
    units: List<UnitStatus>,
    uiState: CommandUiState,
    selectedUnitId: String?,
    originLat: Double,
    originLng: Double,
    zoomScale: Float,
    panOffset: Offset,
    textMeasurer: TextMeasurer,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val originCenter = Offset(size.width / 2f + panOffset.x, size.height / 2f + panOffset.y)
        val pixelsPerDegree = (size.minDimension * 0.42f / 0.015f) * zoomScale

        fun project(lat: Double, lng: Double): Offset =
            projectToCanvas(lat, lng, originLat, originLng, originCenter, pixelsPerDegree)

        fun metersToPixels(meters: Double): Float {
            return ((meters / 111_111.0) * pixelsPerDegree).toFloat()
        }

        // Background tactical grid
        val gridStep = 48f * zoomScale.coerceIn(0.6f, 2f)
        var x = originCenter.x % gridStep
        while (x < size.width) {
            drawLine(
                color = Color.White.copy(alpha = 0.05f),
                start = Offset(x, 0f),
                end = Offset(x, size.height),
                strokeWidth = 1f,
            )
            x += gridStep
        }
        var y = originCenter.y % gridStep
        while (y < size.height) {
            drawLine(
                color = Color.White.copy(alpha = 0.05f),
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = 1f,
            )
            y += gridStep
        }

        val hqCenter = project(CommandConstants.HQ_LAT, CommandConstants.HQ_LNG)

        // 500m tactical ring
        drawCircle(
            color = RadarCyan.copy(alpha = 0.16f),
            radius = metersToPixels(500.0),
            center = hqCenter,
            style = Stroke(width = 1.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f))),
        )
        // 100m nearby auto-sync ring
        drawCircle(
            color = LiveGreen.copy(alpha = 0.35f),
            radius = metersToPixels(100.0),
            center = hqCenter,
            style = Stroke(width = 2f),
        )
        // 60m HQ zone
        drawCircle(
            color = CommandGold.copy(alpha = 0.14f),
            radius = metersToPixels(CommandConstants.HQ_GEOFENCE_METERS),
            center = hqCenter,
        )
        drawCircle(
            color = CommandGold.copy(alpha = 0.7f),
            radius = metersToPixels(CommandConstants.HQ_GEOFENCE_METERS),
            center = hqCenter,
            style = Stroke(width = 2f),
        )

        // HQ Marker
        drawCircle(
            color = CommandGold,
            radius = 8.dp.toPx(),
            center = hqCenter,
        )
        drawText(
            textMeasurer = textMeasurer,
            text = "HQ",
            topLeft = Offset(hqCenter.x + 10.dp.toPx(), hqCenter.y - 8.dp.toPx()),
            style = TextStyle(color = CommandGold, fontSize = 11.sp, fontWeight = FontWeight.Black),
        )

        // Draw visible patrol trails
        uiState.visibleTrailUserIds.forEach { userId ->
            val pts = uiState.trailsByUser[userId].orEmpty()
            if (pts.size > 1) {
                val path = Path()
                pts.forEachIndexed { idx, pt ->
                    val p = project(pt.lat, pt.lng)
                    if (idx == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
                }
                drawPath(
                    path = path,
                    color = trailColorFor(userId),
                    style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round),
                )
            }
        }

        // Draw my real-time Fused Location accuracy halo + directional vector
        uiState.myLocation?.let { loc ->
            val myPt = project(loc.latitude, loc.longitude)
            val accPx = metersToPixels(loc.accuracyMeters.toDouble().coerceIn(5.0, 250.0))
            drawCircle(
                color = RadarCyan.copy(alpha = 0.14f),
                radius = accPx,
                center = myPt,
            )
            drawCircle(
                color = RadarCyan.copy(alpha = 0.45f),
                radius = accPx,
                center = myPt,
                style = Stroke(width = 1.5f),
            )
            loc.bearingDeg?.let { deg ->
                val rad = Math.toRadians(deg.toDouble())
                val len = 24.dp.toPx()
                val tip = Offset(
                    x = myPt.x + (sin(rad) * len).toFloat(),
                    y = myPt.y - (cos(rad) * len).toFloat(),
                )
                drawLine(
                    color = RadarCyan,
                    start = myPt,
                    end = tip,
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
            drawCircle(
                color = RadarCyan,
                radius = 6.dp.toPx(),
                center = myPt,
            )
        }

        // Draw security personnel unit dots & labels
        units.forEach { unit ->
            val lat = unit.lastLat ?: return@forEach
            val lng = unit.lastLng ?: return@forEach
            val pt = project(lat, lng)
            val isSelected = selectedUnitId == unit.userId
            val dotColor = when {
                unit.cctvLive -> LiveGreen
                unit.status == "APPROVED" || unit.status == "PATROL" -> CommandGold
                else -> TextMuted
            }
            if (isSelected) {
                drawCircle(
                    color = RadarCyan.copy(alpha = 0.3f),
                    radius = 22.dp.toPx(),
                    center = pt,
                )
                drawCircle(
                    color = RadarCyan,
                    radius = 20.dp.toPx(),
                    center = pt,
                    style = Stroke(width = 2.dp.toPx()),
                )
            }
            drawCircle(
                color = Color.White,
                radius = 14.dp.toPx(),
                center = pt,
            )
            drawCircle(
                color = dotColor,
                radius = 12.dp.toPx(),
                center = pt,
            )
            drawText(
                textMeasurer = textMeasurer,
                text = unit.initials,
                topLeft = Offset(pt.x - 8.dp.toPx(), pt.y - 7.dp.toPx()),
                style = TextStyle(
                    color = if (dotColor == CommandGold) Color.Black else Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Black,
                ),
            )
            val shortLabel = unit.name.trim().split(Regex("\\s+")).firstOrNull().orEmpty().take(12)
            if (shortLabel.isNotBlank()) {
                drawText(
                    textMeasurer = textMeasurer,
                    text = shortLabel,
                    topLeft = Offset(pt.x - 20.dp.toPx(), pt.y + 15.dp.toPx()),
                    style = TextStyle(
                        color = if (isSelected) RadarCyan else TextPrimary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                )
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
        )
    }
}
