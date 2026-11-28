package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

object CommandConstants {
    const val HQ_LAT = 0.3476
    const val HQ_LNG = 32.5825
    const val HQ_GEOFENCE_METERS = 60.0
    const val COMMANDER_MASTER_PIN = "7391"
    const val BOOTSTRAPPED_ADMIN_EMAIL = "shonwilliam82@gmail.com"
    val ZONES = listOf("Bamunanika", "Katabi", "Entebbe", "Other")
    val ROLES = listOf("Guard", "Resident", "Leader", "Commander")
    val INCIDENT_TYPES = listOf("Theft", "Intruder", "Fire", "Medical", "Suspicious Person", "Other")
    val INCIDENT_SEVERITIES = listOf("LOW", "MEDIUM", "HIGH - URGENT")
    val SYNC_RANGES_METERS = listOf(50, 100, 200, 500)
}

@Keep
@IgnoreExtraProperties
data class OperatorProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val phone: String = "",
    val nin: String = "",
    val zone: String = "Bamunanika",
    val requestedRole: String = "Guard",
    val role: String = "Guard",
    val status: String = "PENDING",
    val activationCode: String = "",
    val rejectionReason: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class UnitStatus(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val initials: String = "",
    val zone: String = "Bamunanika",
    val role: String = "Guard",
    val status: String = "APPROVED",
    val lastLat: Double? = null,
    val lastLng: Double? = null,
    val lastSeenLabel: String = "",
    val cctvLive: Boolean = false,
    val cctvId: String = "",
    val viewerUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class LiveCamera(
    @DocumentId val id: String = "",
    val userId: String = "",
    val cctvId: String = "",
    val name: String = "",
    val zone: String = "Bamunanika",
    val locationLabel: String = "",
    val lat: Double? = null,
    val lng: Double? = null,
    val localIp: String = "",
    val startedAtLabel: String = "",
    val facing: String = "environment",
    val micEnabled: Boolean = false,
    val viewerUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class IpCamera(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val ipAddress: String = "",
    val zone: String = "Bamunanika",
    val streamUrl: String = "",
    val streamType: String = "mjpeg",
    val subnet: String = "",
    val addedBy: String = "",
    val viewerUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class IncidentReport(
    @DocumentId val id: String = "",
    val userId: String = "",
    val type: String = "Other",
    val severity: String = "LOW",
    val description: String = "",
    val reportedBy: String = "",
    val zone: String = "Bamunanika",
    val timestampLabel: String = "",
    val viewerUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class SosAlert(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val body: String = "",
    val zone: String = "Bamunanika",
    val drill: Boolean = false,
    val activeAlert: Boolean = true,
    val timestampLabel: String = "",
    val viewerUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class CommanderBroadcast(
    @DocumentId val id: String = "",
    val userId: String = "",
    val message: String = "",
    val sentBy: String = "",
    val timestampLabel: String = "",
    val viewerUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class GuestEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val guestName: String = "",
    val guestPhone: String = "",
    val purpose: String = "",
    val checkedInBy: String = "",
    val zone: String = "Bamunanika",
    val timestampLabel: String = "",
    val viewerUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class FuelEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val litres: Double = 0.0,
    val costUgx: Long = 0L,
    val vehicle: String = "",
    val loggedBy: String = "",
    val timestampLabel: String = "",
    val viewerUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class TrailPoint(
    @DocumentId val id: String = "",
    val userId: String = "",
    val operatorName: String = "",
    val lat: Double = 0.0,
    val lng: Double = 0.0,
    val timestampLabel: String = "",
    val viewerUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class AuditLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val action: String = "",
    val detail: String = "",
    val actor: String = "",
    val timestampLabel: String = "",
    val viewerUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
)

data class NearbyCameraMatch(
    val camera: LiveCamera,
    val distanceMeters: Double,
    val autoConnected: Boolean,
)

fun haversineMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
    val earthRadius = 6_371_000.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLng = Math.toRadians(lng2 - lng1)
    val a = sin(dLat / 2).pow(2) +
        cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLng / 2).pow(2)
    return earthRadius * 2.0 * atan2(sqrt(a), sqrt(1.0 - a))
}

fun initialsForName(name: String): String {
    val parts = name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    if (parts.isEmpty()) return "OP"
    return parts.take(2).joinToString("") { it.first().uppercaseChar().toString() }
}

fun subnetPrefix(ip: String): String {
    val parts = ip.trim().split(".")
    return if (parts.size == 4) "${parts[0]}.${parts[1]}.${parts[2]}." else ""
}

fun cctvIdFor(phone: String, name: String): String {
    val digits = phone.filter { it.isDigit() }
    val last4 = if (digits.length >= 4) digits.takeLast(4) else digits.padStart(4, '0')
    val firstWord = name.trim().split(Regex("\\s+")).firstOrNull()?.uppercase()?.replace(Regex("[^A-Z0-9]"), "") ?: "UNIT"
    return "BAMA-$last4-${firstWord.ifBlank { "UNIT" }}"
}
