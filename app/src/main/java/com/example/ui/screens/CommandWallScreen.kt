package com.example.ui.screens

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
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.CommandConstants
import com.example.model.OperatorProfile
import com.example.model.haversineMeters
import com.example.ui.CommandUiState
import com.example.ui.components.SectionHeader
import com.example.ui.components.SosActiveBanner
import com.example.ui.components.StatBox
import com.example.ui.components.StatusPill
import com.example.ui.components.TacticalCard
import com.example.ui.components.TacticalDropdown
import com.example.ui.components.TacticalTextField
import com.example.ui.theme.CommandGold
import com.example.ui.theme.DividerSubtle
import com.example.ui.theme.EmergencyRed
import com.example.ui.theme.EmergencyRedSoft
import com.example.ui.theme.LiveGreen
import com.example.ui.theme.LiveGreenDeep
import com.example.ui.theme.RadarCyan
import com.example.ui.theme.TacticalBlue
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun CommandWallScreen(
    uiState: CommandUiState,
    onUpdateLocation: () -> Unit,
    onSendSos: (Boolean) -> Unit,
    onClearAlerts: () -> Unit,
    onSendBroadcast: (String) -> Unit,
    onSubmitIncident: (type: String, severity: String, desc: String) -> Unit,
    onCheckInGuest: (name: String, phone: String, purpose: String) -> Unit,
    onLogFuel: (litres: String, cost: String, vehicle: String) -> Unit,
    onApproveOperator: (OperatorProfile) -> Unit,
    onRejectOrRevokeOperator: (OperatorProfile, String) -> Unit,
    onNotifyCopied: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val clipboard = LocalClipboardManager.current

    var broadcastText by remember { mutableStateOf("") }
    var incidentType by remember { mutableStateOf("Theft") }
    var incidentSeverity by remember { mutableStateOf("MEDIUM") }
    var incidentDesc by remember { mutableStateOf("") }

    var guestName by remember { mutableStateOf("") }
    var guestPhone by remember { mutableStateOf("") }
    var guestPurpose by remember { mutableStateOf("") }

    var fuelLitres by remember { mutableStateOf("") }
    var fuelCost by remember { mutableStateOf("") }
    var fuelVehicle by remember { mutableStateOf("") }

    var rejectTarget by remember { mutableStateOf<OperatorProfile?>(null) }
    var rejectReason by remember { mutableStateOf("") }

    val activeAlerts = uiState.alerts.filter { it.activeAlert }
    val totalLitres = uiState.fuels.sumOf { it.litres }
    val totalCostUgx = uiState.fuels.sumOf { it.costUgx }

    val pendingOps = uiState.allOperators.filter { it.status == "PENDING" }
    val approvedOps = uiState.allOperators.filter { it.status == "APPROVED" }
    val rejectedOps = uiState.allOperators.filter { it.status == "REJECTED" }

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
            if (activeAlerts.isNotEmpty()) {
                SosActiveBanner(alert = activeAlerts.first())
            }

            // 1. SOS Emergency Panel
            TacticalCard(borderColor = EmergencyRed.copy(alpha = 0.45f)) {
                SectionHeader(
                    title = "SOS ALERTS",
                    icon = Icons.Filled.Warning,
                    accentColor = EmergencyRedSoft,
                    trailing = {
                        StatusPill(
                            text = if (activeAlerts.isEmpty()) "NOMINAL" else "${activeAlerts.size} ACTIVE",
                            containerColor = if (activeAlerts.isEmpty()) LiveGreen.copy(alpha = 0.14f) else EmergencyRed.copy(alpha = 0.2f),
                            contentColor = if (activeAlerts.isEmpty()) LiveGreen else EmergencyRedSoft,
                        )
                    },
                )
                if (activeAlerts.isEmpty()) {
                    Text(
                        text = "No Active SOS — All units safe.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                    )
                } else {
                    activeAlerts.take(3).forEach { alert ->
                        Surface(
                            color = EmergencyRed.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 6.dp),
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(alert.title, style = MaterialTheme.typography.labelLarge, color = EmergencyRedSoft)
                                Text("${alert.body} • ${alert.timestampLabel}", style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = { onSendSos(false) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmergencyRed,
                        contentColor = Color.White,
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .testTag("send_sos_button"),
                ) {
                    Text("SEND SOS NOW", fontWeight = FontWeight.Black)
                }
                if (uiState.isCommander) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onSendSos(true) },
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("sos_drill_button"),
                        ) {
                            Text("SOS DRILL", color = TextPrimary, style = MaterialTheme.typography.labelMedium)
                        }
                        OutlinedButton(
                            onClick = onClearAlerts,
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("clear_alert_button"),
                        ) {
                            Text("CLEAR ALERT", color = CommandGold, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }

            // 2. Commander Broadcast
            TacticalCard(borderColor = CommandGold.copy(alpha = 0.35f)) {
                SectionHeader(
                    title = "COMMANDER BROADCAST",
                    icon = Icons.Filled.Campaign,
                    accentColor = CommandGold,
                )
                if (uiState.isCommander) {
                    TacticalTextField(
                        value = broadcastText,
                        onValueChange = { broadcastText = it },
                        label = "Message To All Units",
                        placeholder = "All guards report to Gate 1",
                        testTag = "broadcast_input",
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = {
                            if (broadcastText.isNotBlank()) {
                                onSendBroadcast(broadcastText)
                                broadcastText = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CommandGold,
                            contentColor = Color.Black,
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("transmit_broadcast_button"),
                    ) {
                        Text("TRANSMIT TO ALL", fontWeight = FontWeight.Black)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }
                if (uiState.broadcasts.isEmpty()) {
                    Text(
                        text = "No broadcasts transmitted yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                } else {
                    uiState.broadcasts.take(4).forEach { b ->
                        Surface(
                            color = Color.Black.copy(alpha = 0.28f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, DividerSubtle),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 6.dp),
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(b.sentBy.uppercase(), style = MaterialTheme.typography.labelSmall, color = CommandGold)
                                Text(b.message, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                                Text(b.timestampLabel, style = MaterialTheme.typography.bodySmall, color = TextMuted)
                            }
                        }
                    }
                }
            }

            // 3. Personnel Tracking Roster
            TacticalCard {
                SectionHeader(
                    title = "PERSONNEL TRACKING",
                    icon = Icons.Filled.Groups,
                    accentColor = TextPrimary,
                    trailing = {
                        StatusPill(
                            text = "${uiState.unitStatuses.size} UNITS",
                            containerColor = RadarCyan.copy(alpha = 0.14f),
                            contentColor = RadarCyan,
                        )
                    },
                )
                if (uiState.unitStatuses.isEmpty()) {
                    Text(
                        text = "No approved personnel tracked yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                } else {
                    uiState.unitStatuses.forEach { unit ->
                        val distLabel = if (unit.lastLat != null && unit.lastLng != null) {
                            val d = haversineMeters(unit.lastLat, unit.lastLng, CommandConstants.HQ_LAT, CommandConstants.HQ_LNG)
                            val coords = "${"%.4f".format(unit.lastLat)}, ${"%.4f".format(unit.lastLng)}"
                            "$coords (${if (d <= 60) "NEAR HQ" else "${d.toInt()}m"})"
                        } else "GPS OFF"
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(if (unit.cctvLive) LiveGreenDeep else TacticalBlue),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(unit.initials, style = MaterialTheme.typography.labelMedium, color = Color.White)
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${unit.name} • ${unit.role}", style = MaterialTheme.typography.bodyMedium, color = TextPrimary, fontWeight = FontWeight.Bold)
                                Text("${unit.zone} — $distLabel", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            }
                            StatusPill(
                                text = if (unit.cctvLive) "LIVE" else if (unit.lastLat != null) "PATROL" else "OFF",
                                containerColor = when {
                                    unit.cctvLive -> LiveGreen.copy(alpha = 0.15f)
                                    unit.lastLat != null -> CommandGold.copy(alpha = 0.15f)
                                    else -> Color.White.copy(alpha = 0.08f)
                                },
                                contentColor = when {
                                    unit.cctvLive -> LiveGreen
                                    unit.lastLat != null -> CommandGold
                                    else -> TextSecondary
                                },
                            )
                        }
                        HorizontalDivider(color = DividerSubtle)
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onUpdateLocation,
                    border = BorderStroke(1.dp, RadarCyan.copy(alpha = 0.45f)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("wall_update_location_button"),
                ) {
                    Icon(Icons.Filled.MyLocation, contentDescription = null, tint = RadarCyan, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.size(8.dp))
                    Text("UPDATE MY LOCATION", color = RadarCyan, fontWeight = FontWeight.Bold)
                }
            }

            // 4. Incident Report & Live Feed
            TacticalCard {
                SectionHeader(
                    title = "INCIDENT REPORT & LIVE FEED",
                    icon = Icons.Filled.ReportProblem,
                    accentColor = CommandGold,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TacticalDropdown(
                        label = "Type",
                        selected = incidentType,
                        options = CommandConstants.INCIDENT_TYPES,
                        onSelected = { incidentType = it },
                        modifier = Modifier.weight(1f),
                        testTag = "incident_type_dropdown",
                    )
                    TacticalDropdown(
                        label = "Severity",
                        selected = incidentSeverity,
                        options = CommandConstants.INCIDENT_SEVERITIES,
                        onSelected = { incidentSeverity = it },
                        modifier = Modifier.weight(1f),
                        testTag = "incident_severity_dropdown",
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                TacticalTextField(
                    value = incidentDesc,
                    onValueChange = { incidentDesc = it },
                    label = "Description + Exact Location",
                    placeholder = "What happened? Where?",
                    singleLine = false,
                    minLines = 2,
                    testTag = "incident_desc_input",
                )
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = {
                        if (incidentDesc.trim().length >= 3) {
                            onSubmitIncident(incidentType, incidentSeverity, incidentDesc)
                            incidentDesc = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmergencyRed,
                        contentColor = Color.White,
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("submit_incident_button"),
                ) {
                    Text("SUBMIT INCIDENT — SYNC TO ALL", fontWeight = FontWeight.Black)
                }
                if (uiState.incidents.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    uiState.incidents.take(8).forEach { inc ->
                        Surface(
                            color = Color.Black.copy(alpha = 0.28f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, DividerSubtle),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 6.dp),
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = "${inc.type} — ${inc.severity} • ${inc.zone}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (inc.severity.startsWith("HIGH")) EmergencyRedSoft else CommandGold,
                                )
                                Text(inc.description, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                                Text("By ${inc.reportedBy} • ${inc.timestampLabel}", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                            }
                        }
                    }
                }
            }

            // 5. Guest Check-In
            TacticalCard {
                SectionHeader(
                    title = "GUEST CHECK-IN",
                    icon = Icons.Filled.PersonAdd,
                    accentColor = CommandGold,
                )
                TacticalTextField(
                    value = guestName,
                    onValueChange = { guestName = it },
                    label = "Guest Name",
                    placeholder = "Visitor full name",
                    testTag = "guest_name_input",
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TacticalTextField(
                        value = guestPhone,
                        onValueChange = { guestPhone = it },
                        label = "Phone",
                        placeholder = "07xxxxxxxx",
                        modifier = Modifier.weight(1f),
                        testTag = "guest_phone_input",
                    )
                    TacticalTextField(
                        value = guestPurpose,
                        onValueChange = { guestPurpose = it },
                        label = "Purpose",
                        placeholder = "Visiting / Delivery",
                        modifier = Modifier.weight(1f),
                        testTag = "guest_purpose_input",
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = {
                        if (guestName.trim().length >= 2) {
                            onCheckInGuest(guestName, guestPhone, guestPurpose)
                            guestName = ""
                            guestPhone = ""
                            guestPurpose = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CommandGold,
                        contentColor = Color.Black,
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("check_in_guest_button"),
                ) {
                    Text("CHECK IN GUEST", fontWeight = FontWeight.Black)
                }
                if (uiState.guests.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    uiState.guests.take(5).forEach { g ->
                        Text(
                            text = "• ${g.guestName} (${g.purpose}) — ${g.guestPhone.ifBlank { "No phone" }} • By ${g.checkedInBy} • ${g.timestampLabel}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            modifier = Modifier.padding(vertical = 2.dp),
                        )
                    }
                }
            }

            // 6. Fuel Log
            TacticalCard {
                SectionHeader(
                    title = "FUEL LOG",
                    icon = Icons.Filled.LocalGasStation,
                    accentColor = CommandGold,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatBox(
                        label = "Logged Volume",
                        value = "${"%.1f".format(totalLitres)} L",
                        subtitle = "${uiState.fuels.size} entries",
                        valueColor = CommandGold,
                        modifier = Modifier.weight(1f),
                    )
                    StatBox(
                        label = "Total Cost",
                        value = "UGX $totalCostUgx",
                        subtitle = "Cloud Synced",
                        valueColor = RadarCyan,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TacticalTextField(
                        value = fuelLitres,
                        onValueChange = { fuelLitres = it },
                        label = "Litres",
                        placeholder = "20",
                        modifier = Modifier.weight(1f),
                        testTag = "fuel_litres_input",
                    )
                    TacticalTextField(
                        value = fuelCost,
                        onValueChange = { fuelCost = it },
                        label = "Cost UGX",
                        placeholder = "105000",
                        modifier = Modifier.weight(1f),
                        testTag = "fuel_cost_input",
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                TacticalTextField(
                    value = fuelVehicle,
                    onValueChange = { fuelVehicle = it },
                    label = "Vehicle / Generator",
                    placeholder = "Patrol Boda / Generator",
                    testTag = "fuel_vehicle_input",
                )
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = {
                        onLogFuel(fuelLitres, fuelCost, fuelVehicle)
                        fuelLitres = ""
                        fuelCost = ""
                        fuelVehicle = ""
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RadarCyan,
                        contentColor = Color.Black,
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("log_fuel_button"),
                ) {
                    Icon(Icons.Filled.DirectionsCar, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("LOG FUEL", fontWeight = FontWeight.Black)
                }
                if (uiState.fuels.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    uiState.fuels.take(5).forEach { f ->
                        Text(
                            text = "• ${f.litres}L — UGX ${f.costUgx} — ${f.vehicle} (By ${f.loggedBy} • ${f.timestampLabel})",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            modifier = Modifier.padding(vertical = 2.dp),
                        )
                    }
                }
            }

            // 7. Commander Approvals Queue
            if (uiState.isCommander) {
                TacticalCard(borderColor = CommandGold.copy(alpha = 0.45f)) {
                    SectionHeader(
                        title = "APPROVALS — COMMANDER ONLY",
                        icon = Icons.Filled.VerifiedUser,
                        accentColor = CommandGold,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StatBox(
                            label = "Pending",
                            value = "${pendingOps.size}",
                            subtitle = "Awaiting clearance",
                            valueColor = CommandGold,
                            modifier = Modifier.weight(1f),
                        )
                        StatBox(
                            label = "Approved",
                            value = "${approvedOps.size}",
                            subtitle = "Active roster",
                            valueColor = LiveGreen,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("Pending Queue", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                    Spacer(modifier = Modifier.height(6.dp))
                    if (pendingOps.isEmpty()) {
                        Text("Queue empty.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    } else {
                        pendingOps.forEach { u ->
                            Surface(
                                color = Color.Black.copy(alpha = 0.3f),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, CommandGold.copy(alpha = 0.3f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 8.dp),
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text("${u.name} — ${u.role} • ${u.zone}", style = MaterialTheme.typography.bodyMedium, color = TextPrimary, fontWeight = FontWeight.Bold)
                                    Text("Phone: ${u.phone} • NIN: ${u.nin}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = { onApproveOperator(u) },
                                            colors = ButtonDefaults.buttonColors(containerColor = CommandGold, contentColor = Color.Black),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("approve_operator_${u.userId}"),
                                        ) {
                                            Text("APPROVE", fontWeight = FontWeight.Black)
                                        }
                                        Button(
                                            onClick = {
                                                rejectTarget = u
                                                rejectReason = ""
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = EmergencyRed, contentColor = Color.White),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("reject_operator_${u.userId}"),
                                        ) {
                                            Text("REJECT", fontWeight = FontWeight.Black)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Approved Registry", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                    Spacer(modifier = Modifier.height(6.dp))
                    approvedOps.forEach { u ->
                        Surface(
                            color = Color.Black.copy(alpha = 0.25f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, DividerSubtle),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp),
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text("${u.name} — ${u.role} • ${u.zone}", style = MaterialTheme.typography.bodyMedium, color = TextPrimary, fontWeight = FontWeight.Bold)
                                if (u.activationCode.isNotBlank()) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(u.activationCode, style = MaterialTheme.typography.labelLarge, color = CommandGold)
                                        IconButton(
                                            onClick = {
                                                clipboard.setText(AnnotatedString(u.activationCode))
                                                onNotifyCopied(u.activationCode)
                                            },
                                            modifier = Modifier.size(48.dp),
                                        ) {
                                            Icon(Icons.Filled.ContentCopy, contentDescription = "Copy Code", tint = RadarCyan)
                                        }
                                    }
                                }
                                if (u.userId != uiState.myOperator?.userId) {
                                    OutlinedButton(
                                        onClick = {
                                            rejectTarget = u
                                            rejectReason = "Revoked by Commander"
                                        },
                                        border = BorderStroke(1.dp, EmergencyRed.copy(alpha = 0.5f)),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp),
                                    ) {
                                        Text("REVOKE ACCESS", color = EmergencyRedSoft)
                                    }
                                }
                            }
                        }
                    }

                    if (rejectedOps.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Rejected (${rejectedOps.size})", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                        rejectedOps.forEach { u ->
                            Text(
                                text = "• ${u.name}: ${u.rejectionReason.ifBlank { "Rejected" }}",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextMuted,
                            )
                        }
                    }
                }
            }

            // 8. Audit Trail
            TacticalCard {
                SectionHeader(
                    title = "AUDIT TRAIL",
                    icon = Icons.Filled.History,
                    accentColor = TextSecondary,
                )
                if (uiState.auditLogs.isEmpty()) {
                    Text("No audit records yet.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                } else {
                    uiState.auditLogs.take(15).forEach { log ->
                        Column(modifier = Modifier.padding(vertical = 6.dp)) {
                            Text(log.action, style = MaterialTheme.typography.labelMedium, color = RadarCyan)
                            Text(log.detail, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                            Text("${log.timestampLabel} • ${log.actor}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        }
                        HorizontalDivider(color = DividerSubtle)
                    }
                }
            }
        }
    }

    rejectTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { rejectTarget = null },
            title = { Text("Reject / Revoke ${target.name}") },
            text = {
                TacticalTextField(
                    value = rejectReason,
                    onValueChange = { rejectReason = it },
                    label = "Reason",
                    placeholder = "Enter reason",
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRejectOrRevokeOperator(target, rejectReason)
                        rejectTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmergencyRed),
                ) {
                    Text("CONFIRM")
                }
            },
            dismissButton = {
                TextButton(onClick = { rejectTarget = null }) {
                    Text("CANCEL")
                }
            },
        )
    }
}
