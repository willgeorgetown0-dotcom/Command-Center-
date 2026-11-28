package com.example.hardware

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Looper
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.net.Inet4Address
import java.net.NetworkInterface

data class GeoPointFix(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float,
    val speedMps: Float = 0f,
    val bearingDeg: Float? = null,
    val timestampMs: Long = System.currentTimeMillis(),
)

data class PermissionSnapshot(
    val cameraGranted: Boolean = false,
    val micGranted: Boolean = false,
    val locationGranted: Boolean = false,
)

object LocationAndWifiHelper {

    fun checkPermissions(context: Context): PermissionSnapshot {
        val cam = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        val mic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        return PermissionSnapshot(
            cameraGranted = cam,
            micGranted = mic,
            locationGranted = fine || coarse,
        )
    }

    @SuppressLint("MissingPermission")
    suspend fun getCurrentLocation(context: Context): GeoPointFix? {
        val perms = checkPermissions(context)
        if (!perms.locationGranted) return null
        val client = LocationServices.getFusedLocationProviderClient(context)
        return try {
            val priority = if (ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.ACCESS_FINE_LOCATION,
                ) == PackageManager.PERMISSION_GRANTED
            ) {
                Priority.PRIORITY_HIGH_ACCURACY
            } else {
                Priority.PRIORITY_BALANCED_POWER_ACCURACY
            }
            val current = client.getCurrentLocation(priority, null).await()
                ?: client.lastLocation.await()
            current?.let { loc ->
                GeoPointFix(
                    latitude = loc.latitude,
                    longitude = loc.longitude,
                    accuracyMeters = loc.accuracy,
                    speedMps = if (loc.hasSpeed()) loc.speed else 0f,
                    bearingDeg = if (loc.hasBearing()) loc.bearing else null,
                    timestampMs = loc.time,
                )
            }
        } catch (_: Exception) {
            null
        }
    }

    @SuppressLint("MissingPermission")
    fun observeLocationUpdates(context: Context, intervalMs: Long = 5_000L): Flow<GeoPointFix> = callbackFlow {
        if (!checkPermissions(context).locationGranted) {
            close()
            return@callbackFlow
        }
        val fineGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        val priority = if (fineGranted) {
            Priority.PRIORITY_HIGH_ACCURACY
        } else {
            Priority.PRIORITY_BALANCED_POWER_ACCURACY
        }

        val client = LocationServices.getFusedLocationProviderClient(context)
        // Emit immediate last-known fix while active GPS locks in
        client.lastLocation.addOnSuccessListener { loc ->
            if (loc != null) {
                trySend(
                    GeoPointFix(
                        latitude = loc.latitude,
                        longitude = loc.longitude,
                        accuracyMeters = loc.accuracy,
                        speedMps = if (loc.hasSpeed()) loc.speed else 0f,
                        bearingDeg = if (loc.hasBearing()) loc.bearing else null,
                        timestampMs = loc.time,
                    )
                )
            }
        }

        val request = LocationRequest.Builder(priority, intervalMs)
            .setMinUpdateIntervalMillis((intervalMs / 2L).coerceAtLeast(1_500L))
            .setMinUpdateDistanceMeters(3f)
            .build()
        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                result.lastLocation?.let { loc ->
                    trySend(
                        GeoPointFix(
                            latitude = loc.latitude,
                            longitude = loc.longitude,
                            accuracyMeters = loc.accuracy,
                            speedMps = if (loc.hasSpeed()) loc.speed else 0f,
                            bearingDeg = if (loc.hasBearing()) loc.bearing else null,
                            timestampMs = loc.time,
                        )
                    )
                }
            }
        }
        try {
            client.requestLocationUpdates(request, callback, Looper.getMainLooper())
        } catch (se: SecurityException) {
            close(se)
            return@callbackFlow
        }
        awaitClose { client.removeLocationUpdates(callback) }
    }

    fun getLocalIpv4Address(): String? {
        return try {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
            for (intf in interfaces) {
                if (!intf.isUp || intf.isLoopback) continue
                val addrs = intf.inetAddresses
                for (addr in addrs) {
                    if (!addr.isLoopbackAddress && addr is Inet4Address) {
                        val host = addr.hostAddress
                        if (!host.isNullOrBlank()) return host
                    }
                }
            }
            null
        } catch (_: Exception) {
            null
        }
    }
}
