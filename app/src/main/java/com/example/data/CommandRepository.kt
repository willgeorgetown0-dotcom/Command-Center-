package com.example.data

import android.content.Context
import com.example.R
import com.example.model.AuditLog
import com.example.model.CommandConstants
import com.example.model.CommanderBroadcast
import com.example.model.FuelEntry
import com.example.model.GuestEntry
import com.example.model.IncidentReport
import com.example.model.IpCamera
import com.example.model.LiveCamera
import com.example.model.OperatorProfile
import com.example.model.SosAlert
import com.example.model.TrailPoint
import com.example.model.UnitStatus
import com.example.model.cctvIdFor
import com.example.model.initialsForName
import com.example.model.subnetPrefix
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.random.Random

class CommandRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun isBootstrappedCommander(): Boolean {
        val user = auth.currentUser ?: return false
        return user.email == CommandConstants.BOOTSTRAPPED_ADMIN_EMAIL && user.isEmailVerified
    }

    private fun nowDisplayLabel(): String {
        return SimpleDateFormat("dd MMM HH:mm", Locale.UK).format(Date())
    }

    private fun generateActivationCode(phone: String): String {
        val digits = phone.filter { it.isDigit() }
        val last4 = if (digits.length >= 4) digits.takeLast(4) else digits.padStart(4, '0')
        val suffix = Random.nextInt(1000, 9999)
        return "BAMA-$last4-$suffix"
    }

    fun observeMyOperator(uid: String): Flow<OperatorProfile?> = flow {
        if (uid.isBlank()) {
            emit(null)
            return@flow
        }
        val path = "operators/$uid"
        emitAll(
            db.collection("operators").document(uid)
                .snapshots()
                .map { it.toObject(OperatorProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeIsAdminDoc(uid: String): Flow<Boolean> = flow {
        if (uid.isBlank()) {
            emit(false)
            return@flow
        }
        if (isBootstrappedCommander()) {
            emit(true)
            return@flow
        }
        val path = "admins/$uid"
        emitAll(
            db.collection("admins").document(uid)
                .snapshots()
                .map { it.exists() }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    if (firestoreError != null && firestoreError.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                        emit(false)
                    } else {
                        val toLog = firestoreError ?: (error as? Exception)
                        if (toLog != null && auth.currentUser?.uid == uid) {
                            handleFirestoreError(toLog, OperationType.GET, path)
                        }
                        throw error
                    }
                }
        )
    }

    fun observeAllOperators(uid: String): Flow<List<OperatorProfile>> = flow {
        if (uid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "operators"
        emitAll(
            db.collection("operators")
                .snapshots()
                .map { snap ->
                    snap.toObjects(OperatorProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeUnitStatuses(uid: String): Flow<List<UnitStatus>> = observeViewerScopedCollection(
        uid = uid,
        collection = "unit_statuses",
        clazz = UnitStatus::class.java,
    ) { list -> list.sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) } }

    fun observeLiveCameras(uid: String): Flow<List<LiveCamera>> = observeViewerScopedCollection(
        uid = uid,
        collection = "live_cameras",
        clazz = LiveCamera::class.java,
    ) { list -> list.sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) } }

    fun observeIpCameras(uid: String): Flow<List<IpCamera>> = observeViewerScopedCollection(
        uid = uid,
        collection = "ip_cameras",
        clazz = IpCamera::class.java,
    ) { list -> list.sortedByDescending { it.createdAt ?: Timestamp(0, 0) } }

    fun observeIncidents(uid: String): Flow<List<IncidentReport>> = observeViewerScopedCollection(
        uid = uid,
        collection = "incidents",
        clazz = IncidentReport::class.java,
    ) { list -> list.sortedByDescending { it.createdAt ?: Timestamp(0, 0) } }

    fun observeAlerts(uid: String): Flow<List<SosAlert>> = observeViewerScopedCollection(
        uid = uid,
        collection = "alerts",
        clazz = SosAlert::class.java,
    ) { list -> list.sortedByDescending { it.createdAt ?: Timestamp(0, 0) } }

    fun observeBroadcasts(uid: String): Flow<List<CommanderBroadcast>> = observeViewerScopedCollection(
        uid = uid,
        collection = "broadcasts",
        clazz = CommanderBroadcast::class.java,
    ) { list -> list.sortedByDescending { it.createdAt ?: Timestamp(0, 0) } }

    fun observeGuests(uid: String): Flow<List<GuestEntry>> = observeViewerScopedCollection(
        uid = uid,
        collection = "guests",
        clazz = GuestEntry::class.java,
    ) { list -> list.sortedByDescending { it.createdAt ?: Timestamp(0, 0) } }

    fun observeFuels(uid: String): Flow<List<FuelEntry>> = observeViewerScopedCollection(
        uid = uid,
        collection = "fuels",
        clazz = FuelEntry::class.java,
    ) { list -> list.sortedByDescending { it.createdAt ?: Timestamp(0, 0) } }

    fun observeTrails(uid: String): Flow<List<TrailPoint>> = observeViewerScopedCollection(
        uid = uid,
        collection = "trails",
        clazz = TrailPoint::class.java,
    ) { list -> list.sortedBy { it.createdAt ?: Timestamp(0, 0) } }

    fun observeAuditLogs(uid: String): Flow<List<AuditLog>> = observeViewerScopedCollection(
        uid = uid,
        collection = "audit",
        clazz = AuditLog::class.java,
    ) { list -> list.sortedByDescending { it.createdAt ?: Timestamp(0, 0) } }

    private fun <T : Any> observeViewerScopedCollection(
        uid: String,
        collection: String,
        clazz: Class<T>,
        sorter: (List<T>) -> List<T>,
    ): Flow<List<T>> = flow {
        if (uid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            db.collection(collection)
                .whereArrayContains("viewerUids", uid)
                .snapshots()
                .map { snap ->
                    sorter(snap.toObjects(clazz, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE))
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, collection)
                    }
                    throw error
                }
        )
    }

    suspend fun bootstrapCommanderProfile(displayName: String?): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "operators/$uid"
        return try {
            val existing = db.collection("operators").document(uid).get().await()
            if (!existing.exists()) {
                val safeName = (displayName?.takeIf { it.length >= 2 } ?: "Commander").take(80)
                val payload = mapOf(
                    "userId" to uid,
                    "name" to safeName,
                    "phone" to "256759482885",
                    "nin" to "COMMANDER-001",
                    "zone" to "Bamunanika",
                    "requestedRole" to "Commander",
                    "role" to "Commander",
                    "status" to "APPROVED",
                    "activationCode" to "BAMA-CMD-2026",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                db.collection("operators").document(uid).set(payload).await()
                val unitPayload = mapOf(
                    "userId" to uid,
                    "name" to safeName,
                    "initials" to initialsForName(safeName),
                    "zone" to "Bamunanika",
                    "role" to "Commander",
                    "status" to "APPROVED",
                    "lastLat" to CommandConstants.HQ_LAT,
                    "lastLng" to CommandConstants.HQ_LNG,
                    "lastSeenLabel" to nowDisplayLabel(),
                    "cctvLive" to false,
                    "viewerUids" to listOf(uid),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                db.collection("unit_statuses").document(uid).set(unitPayload).await()
                writeAudit(
                    action = "COMMANDER_LOGIN",
                    detail = "Commander console initialized ($safeName)",
                    actor = safeName,
                    viewerUids = listOf(uid),
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun registerOperator(
        name: String,
        phone: String,
        nin: String,
        zone: String,
        requestedRole: String,
        isCommanderAccount: Boolean,
    ): Result<Unit> {
        var path = "operators"
        return try {
            val uid = requireUserId()
            path = "operators/$uid"
            val trimmedName = name.trim()
            val trimmedPhone = phone.trim()
            val trimmedNin = nin.trim().uppercase(Locale.US)
            require(trimmedName.length in 2..80) { "Full name must be 2–80 characters" }
            require(trimmedPhone.length in 6..24) { "Phone must be 6–24 characters" }
            require(trimmedNin.length in 4..30) { "NIN must be 4–30 characters" }
            require(zone in CommandConstants.ZONES) { "Select a valid zone" }
            require(requestedRole in CommandConstants.ROLES) { "Select a valid role" }

            val assignedRole = if (isCommanderAccount) requestedRole else {
                if (requestedRole == "Commander") "Guard" else requestedRole
            }
            val status = if (isCommanderAccount) "APPROVED" else "PENDING"

            val payload = mutableMapOf<String, Any>(
                "userId" to uid,
                "name" to trimmedName,
                "phone" to trimmedPhone,
                "nin" to trimmedNin,
                "zone" to zone,
                "requestedRole" to requestedRole,
                "role" to assignedRole,
                "status" to status,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (isCommanderAccount) {
                payload["activationCode"] = generateActivationCode(trimmedPhone)
            }
            db.collection("operators").document(uid).set(payload).await()

            if (isCommanderAccount) {
                val unitPayload = mapOf(
                    "userId" to uid,
                    "name" to trimmedName,
                    "initials" to initialsForName(trimmedName),
                    "zone" to zone,
                    "role" to assignedRole,
                    "status" to "APPROVED",
                    "cctvLive" to false,
                    "viewerUids" to listOf(uid),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                db.collection("unit_statuses").document(uid).set(unitPayload).await()
            }

            writeAudit(
                action = "REGISTRATION",
                detail = "Operator registered: $trimmedName ($requestedRole • $zone)",
                actor = trimmedName,
                viewerUids = listOf(uid),
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun approveOperator(target: OperatorProfile, currentViewerUids: List<String>): Result<String> {
        val path = "operators/${target.userId}"
        return try {
            val uid = requireUserId()
            val code = target.activationCode.ifBlank { generateActivationCode(target.phone) }
            db.collection("operators").document(target.userId).update(
                mapOf(
                    "status" to "APPROVED",
                    "activationCode" to code,
                    "rejectionReason" to "",
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()

            val mergedViewers = (currentViewerUids + uid + target.userId).distinct().take(100)
            val unitRef = db.collection("unit_statuses").document(target.userId)
            val unitSnap = unitRef.get().await()
            if (unitSnap.exists()) {
                unitRef.update(
                    mapOf(
                        "status" to "APPROVED",
                        "viewerUids" to mergedViewers,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                unitRef.set(
                    mapOf(
                        "userId" to target.userId,
                        "name" to target.name,
                        "initials" to initialsForName(target.name),
                        "zone" to target.zone,
                        "role" to target.role,
                        "status" to "APPROVED",
                        "cctvLive" to false,
                        "viewerUids" to mergedViewers,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }

            // Share existing Command Center collections with newly approved operator
            val sharedCollections = listOf(
                "unit_statuses", "live_cameras", "ip_cameras",
                "incidents", "alerts", "broadcasts", "guests", "fuels", "trails", "audit"
            )
            for (col in sharedCollections) {
                val docs = db.collection(col)
                    .whereArrayContains("viewerUids", uid)
                    .get()
                    .await()
                for (d in docs.documents) {
                    d.reference.update("viewerUids", FieldValue.arrayUnion(target.userId)).await()
                }
            }

            writeAudit(
                action = "APPROVED",
                detail = "Approved ${target.name} • Code $code",
                actor = "Commander",
                viewerUids = mergedViewers,
            )
            Result.success(code)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun rejectOrRevokeOperator(target: OperatorProfile, reason: String): Result<Unit> {
        val path = "operators/${target.userId}"
        return try {
            requireUserId()
            val cleanReason = reason.trim().ifBlank { "Revoked by Commander" }.take(200)
            db.collection("operators").document(target.userId).update(
                mapOf(
                    "status" to "REJECTED",
                    "rejectionReason" to cleanReason,
                    "activationCode" to "",
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            val unitRef = db.collection("unit_statuses").document(target.userId)
            if (unitRef.get().await().exists()) {
                unitRef.update(
                    mapOf(
                        "status" to "OFFLINE",
                        "cctvLive" to false,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateMyLocation(
        profile: OperatorProfile,
        lat: Double,
        lng: Double,
        viewerUids: List<String>,
        recordTrailPoint: Boolean = true,
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "unit_statuses/$uid"
        return try {
            require(lat in -90.0..90.0 && lng in -180.0..180.0) { "Invalid GPS coordinates" }
            val merged = (viewerUids + uid).distinct().take(100)
            val label = nowDisplayLabel()
            val unitRef = db.collection("unit_statuses").document(uid)
            if (unitRef.get().await().exists()) {
                unitRef.update(
                    mapOf(
                        "lastLat" to lat,
                        "lastLng" to lng,
                        "lastSeenLabel" to label,
                        "viewerUids" to merged,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                unitRef.set(
                    mapOf(
                        "userId" to uid,
                        "name" to profile.name,
                        "initials" to initialsForName(profile.name),
                        "zone" to profile.zone,
                        "role" to profile.role,
                        "status" to "APPROVED",
                        "lastLat" to lat,
                        "lastLng" to lng,
                        "lastSeenLabel" to label,
                        "cctvLive" to false,
                        "viewerUids" to merged,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }

            if (recordTrailPoint) {
                // Record GPS breadcrumb trail point
                val trailRef = db.collection("trails").document()
                trailRef.set(
                    mapOf(
                        "userId" to uid,
                        "operatorName" to profile.name,
                        "lat" to lat,
                        "lng" to lng,
                        "timestampLabel" to label,
                        "viewerUids" to merged,
                        "createdAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }

            // Also update live camera coordinates if currently broadcasting
            val camRef = db.collection("live_cameras").document(uid)
            if (camRef.get().await().exists()) {
                camRef.update(
                    mapOf(
                        "lat" to lat,
                        "lng" to lng,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun startLiveCctv(
        profile: OperatorProfile,
        locationLabel: String,
        facing: String,
        micEnabled: Boolean,
        lat: Double?,
        lng: Double?,
        localIp: String?,
        viewerUids: List<String>,
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "live_cameras/$uid"
        return try {
            val cctvId = cctvIdFor(profile.phone, profile.name)
            val cleanLoc = locationLabel.trim().ifBlank { "${profile.zone} — ${profile.name}" }.take(120)
            val merged = (viewerUids + uid).distinct().take(100)
            val payload = mutableMapOf<String, Any>(
                "userId" to uid,
                "cctvId" to cctvId,
                "name" to profile.name,
                "zone" to profile.zone,
                "locationLabel" to cleanLoc,
                "startedAtLabel" to nowDisplayLabel(),
                "facing" to if (facing == "user") "user" else "environment",
                "micEnabled" to micEnabled,
                "viewerUids" to merged,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (lat != null && lng != null) {
                payload["lat"] = lat
                payload["lng"] = lng
            }
            if (!localIp.isNullOrBlank()) {
                payload["localIp"] = localIp.take(64)
            }
            val camRef = db.collection("live_cameras").document(uid)
            if (camRef.get().await().exists()) {
                val updatePayload = mutableMapOf<String, Any>(
                    "locationLabel" to cleanLoc,
                    "facing" to if (facing == "user") "user" else "environment",
                    "micEnabled" to micEnabled,
                    "viewerUids" to merged,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                if (lat != null && lng != null) {
                    updatePayload["lat"] = lat
                    updatePayload["lng"] = lng
                }
                if (!localIp.isNullOrBlank()) {
                    updatePayload["localIp"] = localIp.take(64)
                }
                camRef.update(updatePayload).await()
            } else {
                camRef.set(payload).await()
            }

            val unitRef = db.collection("unit_statuses").document(uid)
            if (unitRef.get().await().exists()) {
                unitRef.update(
                    mapOf(
                        "cctvLive" to true,
                        "cctvId" to cctvId,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }

            writeAudit(
                action = "CCTV_STARTED",
                detail = "CCTV Live: ${profile.name} ($cctvId)",
                actor = profile.name,
                viewerUids = merged,
            )
            Result.success(cctvId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun stopLiveCctv(profile: OperatorProfile, viewerUids: List<String>): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "live_cameras/$uid"
        return try {
            db.collection("live_cameras").document(uid).delete().await()
            val unitRef = db.collection("unit_statuses").document(uid)
            if (unitRef.get().await().exists()) {
                unitRef.update(
                    mapOf(
                        "cctvLive" to false,
                        "cctvId" to "",
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            val merged = (viewerUids + uid).distinct().take(100)
            writeAudit(
                action = "CCTV_STOPPED",
                detail = "CCTV stopped: ${profile.name}",
                actor = profile.name,
                viewerUids = merged,
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun addIpCamera(
        profile: OperatorProfile,
        name: String,
        ipAddress: String,
        zone: String,
        streamUrl: String,
        streamType: String,
        viewerUids: List<String>,
    ): Result<Unit> {
        var path = "ip_cameras"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim()
            val cleanIp = ipAddress.trim()
            val cleanUrl = streamUrl.trim()
            val cleanZone = zone.trim().ifBlank { profile.zone }
            require(cleanName.length in 2..80) { "Camera name must be 2–80 chars" }
            require(cleanIp.length in 7..64) { "Valid camera IP address required" }
            require(cleanUrl.length in 8..500) { "Stream URL required" }
            require(!cleanUrl.startsWith("rtsp://", ignoreCase = true)) {
                "RTSP does not play natively in mobile HTTP view — use MediaMTX HLS or MJPEG URL"
            }
            require(cleanZone in CommandConstants.ZONES) { "Valid zone required" }
            require(streamType in listOf("mjpeg", "hls", "image")) { "Invalid stream type" }

            val docRef = db.collection("ip_cameras").document()
            path = docRef.path
            val merged = (viewerUids + uid).distinct().take(100)
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "name" to cleanName,
                    "ipAddress" to cleanIp,
                    "zone" to cleanZone,
                    "streamUrl" to cleanUrl,
                    "streamType" to streamType,
                    "subnet" to subnetPrefix(cleanIp),
                    "addedBy" to profile.name,
                    "viewerUids" to merged,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()

            writeAudit(
                action = "IP_CAM_ADDED",
                detail = "Added IP Camera $cleanName ($cleanIp)",
                actor = profile.name,
                viewerUids = merged,
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun removeIpCamera(cameraId: String): Result<Unit> {
        val path = "ip_cameras/$cameraId"
        return try {
            requireUserId()
            require(cameraId.isNotBlank()) { "Camera ID required" }
            db.collection("ip_cameras").document(cameraId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun sendSosAlert(
        profile: OperatorProfile,
        drill: Boolean,
        viewerUids: List<String>,
    ): Result<Unit> {
        var path = "alerts"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("alerts").document()
            path = docRef.path
            val merged = (viewerUids + uid).distinct().take(100)
            val title = if (drill) "SOS DRILL — TEST" else "SOS ACTIVE — ${profile.name}"
            val body = if (drill) "Training drill initiated by ${profile.name}" else "Zone: ${profile.zone} • Operator: ${profile.name}"
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "title" to title.take(120),
                    "body" to body.take(300),
                    "zone" to profile.zone,
                    "drill" to drill,
                    "activeAlert" to true,
                    "timestampLabel" to nowDisplayLabel(),
                    "viewerUids" to merged,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            writeAudit(
                action = if (drill) "SOS_DRILL" else "SOS_SENT",
                detail = "$title ($body)",
                actor = profile.name,
                viewerUids = merged,
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun clearActiveAlerts(alerts: List<SosAlert>, actorName: String, viewerUids: List<String>): Result<Unit> {
        return try {
            val uid = requireUserId()
            for (alert in alerts.filter { it.activeAlert && it.id.isNotBlank() }) {
                db.collection("alerts").document(alert.id).update("activeAlert", false).await()
            }
            writeAudit(
                action = "SOS_CLEARED",
                detail = "Active SOS alerts cleared",
                actor = actorName,
                viewerUids = (viewerUids + uid).distinct().take(100),
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "alerts")
            Result.failure(e)
        }
    }

    suspend fun sendBroadcast(
        profile: OperatorProfile,
        message: String,
        viewerUids: List<String>,
    ): Result<Unit> {
        var path = "broadcasts"
        return try {
            val uid = requireUserId()
            val cleanMsg = message.trim()
            require(cleanMsg.length in 2..400) { "Broadcast must be 2–400 chars" }
            val docRef = db.collection("broadcasts").document()
            path = docRef.path
            val merged = (viewerUids + uid).distinct().take(100)
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "message" to cleanMsg,
                    "sentBy" to profile.name,
                    "timestampLabel" to nowDisplayLabel(),
                    "viewerUids" to merged,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            writeAudit(
                action = "BROADCAST",
                detail = cleanMsg.take(200),
                actor = profile.name,
                viewerUids = merged,
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun submitIncident(
        profile: OperatorProfile,
        type: String,
        severity: String,
        description: String,
        viewerUids: List<String>,
    ): Result<Unit> {
        var path = "incidents"
        return try {
            val uid = requireUserId()
            val cleanDesc = description.trim()
            require(type in CommandConstants.INCIDENT_TYPES) { "Invalid incident type" }
            require(severity in CommandConstants.INCIDENT_SEVERITIES) { "Invalid severity" }
            require(cleanDesc.length in 3..500) { "Description must be 3–500 characters" }
            val docRef = db.collection("incidents").document()
            path = docRef.path
            val merged = (viewerUids + uid).distinct().take(100)
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "type" to type,
                    "severity" to severity,
                    "description" to cleanDesc,
                    "reportedBy" to profile.name,
                    "zone" to profile.zone,
                    "timestampLabel" to nowDisplayLabel(),
                    "viewerUids" to merged,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            writeAudit(
                action = "INCIDENT",
                detail = "$type ($severity) in ${profile.zone}: ${cleanDesc.take(120)}",
                actor = profile.name,
                viewerUids = merged,
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun checkInGuest(
        profile: OperatorProfile,
        guestName: String,
        guestPhone: String,
        purpose: String,
        viewerUids: List<String>,
    ): Result<Unit> {
        var path = "guests"
        return try {
            val uid = requireUserId()
            val cleanName = guestName.trim()
            val cleanPhone = guestPhone.trim().take(24)
            val cleanPurpose = purpose.trim().ifBlank { "Visiting" }
            require(cleanName.length in 2..80) { "Guest name must be 2–80 characters" }
            require(cleanPurpose.length in 2..120) { "Purpose must be 2–120 characters" }
            val docRef = db.collection("guests").document()
            path = docRef.path
            val merged = (viewerUids + uid).distinct().take(100)
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "guestName" to cleanName,
                    "guestPhone" to cleanPhone,
                    "purpose" to cleanPurpose,
                    "checkedInBy" to profile.name,
                    "zone" to profile.zone,
                    "timestampLabel" to nowDisplayLabel(),
                    "viewerUids" to merged,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun logFuel(
        profile: OperatorProfile,
        litres: Double,
        costUgx: Long,
        vehicle: String,
        viewerUids: List<String>,
    ): Result<Unit> {
        var path = "fuels"
        return try {
            val uid = requireUserId()
            val cleanVehicle = vehicle.trim().ifBlank { "Patrol Unit" }
            require(litres > 0 && litres <= 5000) { "Litres must be between 0.1 and 5000" }
            require(costUgx in 0..100_000_000) { "Cost out of valid range" }
            require(cleanVehicle.length in 2..80) { "Vehicle name must be 2–80 characters" }
            val docRef = db.collection("fuels").document()
            path = docRef.path
            val merged = (viewerUids + uid).distinct().take(100)
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "litres" to litres,
                    "costUgx" to costUgx,
                    "vehicle" to cleanVehicle,
                    "loggedBy" to profile.name,
                    "timestampLabel" to nowDisplayLabel(),
                    "viewerUids" to merged,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    private suspend fun writeAudit(
        action: String,
        detail: String,
        actor: String,
        viewerUids: List<String>,
    ) {
        val uid = auth.currentUser?.uid ?: return
        try {
            val docRef = db.collection("audit").document()
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "action" to action.take(60),
                    "detail" to detail.take(240),
                    "actor" to actor.take(80),
                    "timestampLabel" to nowDisplayLabel(),
                    "viewerUids" to (viewerUids + uid).distinct().take(100),
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "audit")
        }
    }
}
