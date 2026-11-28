package com.example.ui

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CommandRepository
import com.example.hardware.GeoPointFix
import com.example.hardware.LocationAndWifiHelper
import com.example.hardware.PermissionSnapshot
import com.example.model.AuditLog
import com.example.model.CommandConstants
import com.example.model.CommanderBroadcast
import com.example.model.FuelEntry
import com.example.model.GuestEntry
import com.example.model.IncidentReport
import com.example.model.IpCamera
import com.example.model.LiveCamera
import com.example.model.NearbyCameraMatch
import com.example.model.OperatorProfile
import com.example.model.SosAlert
import com.example.model.TrailPoint
import com.example.model.UnitStatus
import com.example.model.haversineMeters
import com.example.model.subnetPrefix
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface AccessGateState {
    data object Loading : AccessGateState
    data object NeedsRegistration : AccessGateState
    data class PendingApproval(val profile: OperatorProfile) : AccessGateState
    data class Rejected(val profile: OperatorProfile) : AccessGateState
    data class Approved(val profile: OperatorProfile, val isCommander: Boolean) : AccessGateState
}

data class CommandUiState(
    val accessGate: AccessGateState = AccessGateState.Loading,
    val myOperator: OperatorProfile? = null,
    val isCommander: Boolean = false,
    val allOperators: List<OperatorProfile> = emptyList(),
    val unitStatuses: List<UnitStatus> = emptyList(),
    val liveCameras: List<LiveCamera> = emptyList(),
    val ipCameras: List<IpCamera> = emptyList(),
    val incidents: List<IncidentReport> = emptyList(),
    val alerts: List<SosAlert> = emptyList(),
    val broadcasts: List<CommanderBroadcast> = emptyList(),
    val guests: List<GuestEntry> = emptyList(),
    val fuels: List<FuelEntry> = emptyList(),
    val trailsByUser: Map<String, List<TrailPoint>> = emptyMap(),
    val auditLogs: List<AuditLog> = emptyList(),
    val permissions: PermissionSnapshot = PermissionSnapshot(),
    val myLocation: GeoPointFix? = null,
    val isLiveTrackingEnabled: Boolean = true,
    val lastCloudGpsSyncLabel: String? = null,
    val localIpv4: String? = null,
    val localSubnet: String = "",
    val syncRangeMeters: Int = 100,
    val autoSyncEnabled: Boolean = true,
    val autoConnectedCameraIds: Set<String> = emptySet(),
    val nearbyMatches: List<NearbyCameraMatch> = emptyList(),
    val isBroadcastingCctv: Boolean = false,
    val cctvFacing: String = "environment",
    val cctvMicEnabled: Boolean = false,
    val cctvGuardingLabel: String = "",
    val visibleTrailUserIds: Set<String> = emptySet(),
    val secretCommanderBoxOpen: Boolean = false,
    val commanderPinAttempts: Int = 0,
    val commanderLockoutSecondsLeft: Int = 0,
    val commanderPinUnlockedLocally: Boolean = false,
    val isSubmitting: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class CommandViewModel(
    private val repository: CommandRepository,
    private val currentUserId: String,
    private val currentUserEmail: String?,
    private val isEmailVerified: Boolean,
    private val currentUserDisplayName: String?,
) : ViewModel() {

    private val _permissions = MutableStateFlow(PermissionSnapshot())
    private val _myLocation = MutableStateFlow<GeoPointFix?>(null)
    private val _isLiveTrackingEnabled = MutableStateFlow(true)
    private val _lastCloudGpsSyncLabel = MutableStateFlow<String?>(null)
    private val _localIpv4 = MutableStateFlow<String?>(null)
    private val _syncRangeMeters = MutableStateFlow(100)
    private val _autoSyncEnabled = MutableStateFlow(true)
    private val _autoConnectedIds = MutableStateFlow<Set<String>>(emptySet())
    private val _isBroadcasting = MutableStateFlow(false)
    private val _cctvFacing = MutableStateFlow("environment")
    private val _cctvMicEnabled = MutableStateFlow(false)
    private val _cctvGuardingLabel = MutableStateFlow("")
    private val _visibleTrailUserIds = MutableStateFlow<Set<String>>(emptySet())
    private val _secretBoxOpen = MutableStateFlow(false)
    private val _commanderAttempts = MutableStateFlow(0)
    private val _commanderLockoutSec = MutableStateFlow(0)
    private val _commanderPinUnlocked = MutableStateFlow(false)
    private val _isSubmitting = MutableStateFlow(false)
    private val _statusMessage = MutableStateFlow<String?>(null)
    private val _errorMessage = MutableStateFlow<String?>(null)
    private val _hasLoadedOperator = MutableStateFlow(false)

    private var shieldTapCount = 0
    private var lastShieldTapMs = 0L
    private var lastCloudSyncTimestampMs = 0L
    private var lastCloudSyncedLat: Double? = null
    private var lastCloudSyncedLng: Double? = null
    private var lastTrailLat: Double? = null
    private var lastTrailLng: Double? = null

    private val isBootstrappedAdmin: Boolean =
        currentUserEmail == CommandConstants.BOOTSTRAPPED_ADMIN_EMAIL && isEmailVerified

    private val myOperatorFlow: StateFlow<OperatorProfile?> = repository.observeMyOperator(currentUserId)
        .map { profile ->
            _hasLoadedOperator.value = true
            profile
        }
        .safeCatch("observeMyOperator", null)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    private val isAdminFlow: StateFlow<Boolean> = repository.observeIsAdminDoc(currentUserId)
        .map { docExists -> isBootstrappedAdmin || docExists }
        .safeCatch("observeIsAdmin", isBootstrappedAdmin)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), isBootstrappedAdmin)

    private val isApprovedOrAdminFlow: Flow<Boolean> = combine(myOperatorFlow, isAdminFlow) { op, admin ->
        admin || (op?.status == "APPROVED")
    }

    private val allOperatorsFlow: StateFlow<List<OperatorProfile>> = isAdminFlow
        .flatMapLatest { admin ->
            if (admin) repository.observeAllOperators(currentUserId).safeCatch("observeOperators", emptyList())
            else flowOf(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val unitStatusesFlow: StateFlow<List<UnitStatus>> = isApprovedOrAdminFlow
        .flatMapLatest { ok ->
            if (ok) repository.observeUnitStatuses(currentUserId).safeCatch("observeUnitStatuses", emptyList())
            else flowOf(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val liveCamerasFlow: StateFlow<List<LiveCamera>> = isApprovedOrAdminFlow
        .flatMapLatest { ok ->
            if (ok) repository.observeLiveCameras(currentUserId).safeCatch("observeLiveCameras", emptyList())
            else flowOf(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val ipCamerasFlow: StateFlow<List<IpCamera>> = isApprovedOrAdminFlow
        .flatMapLatest { ok ->
            if (ok) repository.observeIpCameras(currentUserId).safeCatch("observeIpCameras", emptyList())
            else flowOf(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val incidentsFlow: StateFlow<List<IncidentReport>> = isApprovedOrAdminFlow
        .flatMapLatest { ok ->
            if (ok) repository.observeIncidents(currentUserId).safeCatch("observeIncidents", emptyList())
            else flowOf(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val alertsFlow: StateFlow<List<SosAlert>> = isApprovedOrAdminFlow
        .flatMapLatest { ok ->
            if (ok) repository.observeAlerts(currentUserId).safeCatch("observeAlerts", emptyList())
            else flowOf(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val broadcastsFlow: StateFlow<List<CommanderBroadcast>> = isApprovedOrAdminFlow
        .flatMapLatest { ok ->
            if (ok) repository.observeBroadcasts(currentUserId).safeCatch("observeBroadcasts", emptyList())
            else flowOf(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val guestsFlow: StateFlow<List<GuestEntry>> = isApprovedOrAdminFlow
        .flatMapLatest { ok ->
            if (ok) repository.observeGuests(currentUserId).safeCatch("observeGuests", emptyList())
            else flowOf(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val fuelsFlow: StateFlow<List<FuelEntry>> = isApprovedOrAdminFlow
        .flatMapLatest { ok ->
            if (ok) repository.observeFuels(currentUserId).safeCatch("observeFuels", emptyList())
            else flowOf(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val trailsFlow: StateFlow<List<TrailPoint>> = isApprovedOrAdminFlow
        .flatMapLatest { ok ->
            if (ok) repository.observeTrails(currentUserId).safeCatch("observeTrails", emptyList())
            else flowOf(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val auditFlow: StateFlow<List<AuditLog>> = isApprovedOrAdminFlow
        .flatMapLatest { ok ->
            if (ok) repository.observeAuditLogs(currentUserId).safeCatch("observeAuditLogs", emptyList())
            else flowOf(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private data class CoreRecords(
        val myOp: OperatorProfile?,
        val isAdmin: Boolean,
        val allOps: List<OperatorProfile>,
        val units: List<UnitStatus>,
        val liveCams: List<LiveCamera>,
        val ipCams: List<IpCamera>,
    )

    private data class OpsFeedRecords(
        val incidents: List<IncidentReport>,
        val alerts: List<SosAlert>,
        val broadcasts: List<CommanderBroadcast>,
        val guests: List<GuestEntry>,
        val fuels: List<FuelEntry>,
        val trails: List<TrailPoint>,
        val audits: List<AuditLog>,
    )

    private data class HardwareState(
        val perms: PermissionSnapshot,
        val loc: GeoPointFix?,
        val liveTracking: Boolean,
        val lastCloudSync: String?,
        val ip: String?,
        val syncRange: Int,
        val autoSync: Boolean,
        val autoIds: Set<String>,
        val broadcasting: Boolean,
        val facing: String,
        val micOn: Boolean,
        val guardingLabel: String,
    )

    private data class UiMetaState(
        val trailsVisible: Set<String>,
        val secretOpen: Boolean,
        val attempts: Int,
        val lockoutSec: Int,
        val pinUnlocked: Boolean,
        val submitting: Boolean,
        val statusMsg: String?,
        val errorMsg: String?,
        val loadedOp: Boolean,
    )

    private val coreRecordsFlow = combine(
        myOperatorFlow,
        isAdminFlow,
        allOperatorsFlow,
        unitStatusesFlow,
        liveCamerasFlow,
        ipCamerasFlow,
    ) { arr ->
        @Suppress("UNCHECKED_CAST")
        CoreRecords(
            myOp = arr[0] as OperatorProfile?,
            isAdmin = arr[1] as Boolean,
            allOps = arr[2] as List<OperatorProfile>,
            units = arr[3] as List<UnitStatus>,
            liveCams = arr[4] as List<LiveCamera>,
            ipCams = arr[5] as List<IpCamera>,
        )
    }

    private val opsFeedFlow = combine(
        incidentsFlow,
        alertsFlow,
        broadcastsFlow,
        guestsFlow,
        fuelsFlow,
        trailsFlow,
        auditFlow,
    ) { arr ->
        @Suppress("UNCHECKED_CAST")
        OpsFeedRecords(
            incidents = arr[0] as List<IncidentReport>,
            alerts = arr[1] as List<SosAlert>,
            broadcasts = arr[2] as List<CommanderBroadcast>,
            guests = arr[3] as List<GuestEntry>,
            fuels = arr[4] as List<FuelEntry>,
            trails = arr[5] as List<TrailPoint>,
            audits = arr[6] as List<AuditLog>,
        )
    }

    private val hardwareFlow = combine(
        combine(_permissions, _myLocation, _isLiveTrackingEnabled, _lastCloudGpsSyncLabel, _localIpv4) { perms, loc, live, syncLabel, ip ->
            Triple(perms, loc, Triple(live, syncLabel, ip))
        },
        combine(_syncRangeMeters, _autoSyncEnabled, _autoConnectedIds, _isBroadcasting) { range, autoSync, autoIds, broadcasting ->
            listOf(range, autoSync, autoIds, broadcasting)
        },
        combine(_cctvFacing, _cctvMicEnabled, _cctvGuardingLabel) { facing, mic, guarding ->
            Triple(facing, mic, guarding)
        },
    ) { first, second, third ->
        @Suppress("UNCHECKED_CAST")
        HardwareState(
            perms = first.first,
            loc = first.second,
            liveTracking = first.third.first,
            lastCloudSync = first.third.second,
            ip = first.third.third,
            syncRange = second[0] as Int,
            autoSync = second[1] as Boolean,
            autoIds = second[2] as Set<String>,
            broadcasting = second[3] as Boolean,
            facing = third.first,
            micOn = third.second,
            guardingLabel = third.third,
        )
    }

    private val uiMetaFlow = combine(
        _visibleTrailUserIds,
        _secretBoxOpen,
        _commanderAttempts,
        _commanderLockoutSec,
        _commanderPinUnlocked,
        _isSubmitting,
        _statusMessage,
        _errorMessage,
        _hasLoadedOperator,
    ) { arr ->
        @Suppress("UNCHECKED_CAST")
        UiMetaState(
            trailsVisible = arr[0] as Set<String>,
            secretOpen = arr[1] as Boolean,
            attempts = arr[2] as Int,
            lockoutSec = arr[3] as Int,
            pinUnlocked = arr[4] as Boolean,
            submitting = arr[5] as Boolean,
            statusMsg = arr[6] as String?,
            errorMsg = arr[7] as String?,
            loadedOp = arr[8] as Boolean,
        )
    }

    val uiState: StateFlow<CommandUiState> = combine(
        coreRecordsFlow,
        opsFeedFlow,
        hardwareFlow,
        uiMetaFlow,
    ) { core, feed, hw, meta ->
        val effectiveCommander = core.isAdmin || (core.myOp?.role == "Commander" && core.myOp.status == "APPROVED")
        val gate = when {
            !meta.loadedOp -> AccessGateState.Loading
            core.myOp == null -> AccessGateState.NeedsRegistration
            core.myOp.status == "APPROVED" -> AccessGateState.Approved(core.myOp, effectiveCommander)
            core.myOp.status == "REJECTED" -> AccessGateState.Rejected(core.myOp)
            else -> AccessGateState.PendingApproval(core.myOp)
        }

        val nearby = computeNearbyMatches(
            myLoc = hw.loc,
            liveCameras = core.liveCams,
            unitStatuses = core.units,
            rangeMeters = hw.syncRange,
            autoSyncEnabled = hw.autoSync,
            alreadyConnected = hw.autoIds,
        )

        CommandUiState(
            accessGate = gate,
            myOperator = core.myOp,
            isCommander = effectiveCommander,
            allOperators = core.allOps,
            unitStatuses = core.units,
            liveCameras = core.liveCams,
            ipCameras = core.ipCams,
            incidents = feed.incidents,
            alerts = feed.alerts,
            broadcasts = feed.broadcasts,
            guests = feed.guests,
            fuels = feed.fuels,
            trailsByUser = feed.trails.groupBy { it.userId },
            auditLogs = feed.audits,
            permissions = hw.perms,
            myLocation = hw.loc,
            isLiveTrackingEnabled = hw.liveTracking,
            lastCloudGpsSyncLabel = hw.lastCloudSync,
            localIpv4 = hw.ip,
            localSubnet = hw.ip?.let { subnetPrefix(it) }.orEmpty(),
            syncRangeMeters = hw.syncRange,
            autoSyncEnabled = hw.autoSync,
            autoConnectedCameraIds = hw.autoIds,
            nearbyMatches = nearby,
            isBroadcastingCctv = hw.broadcasting,
            cctvFacing = hw.facing,
            cctvMicEnabled = hw.micOn,
            cctvGuardingLabel = hw.guardingLabel,
            visibleTrailUserIds = meta.trailsVisible,
            secretCommanderBoxOpen = meta.secretOpen,
            commanderPinAttempts = meta.attempts,
            commanderLockoutSecondsLeft = meta.lockoutSec,
            commanderPinUnlockedLocally = meta.pinUnlocked,
            isSubmitting = meta.submitting,
            statusMessage = meta.statusMsg,
            errorMessage = meta.errorMsg,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = CommandUiState(),
    )

    init {
        if (isBootstrappedAdmin) {
            viewModelScope.launch {
                repository.bootstrapCommanderProfile(currentUserDisplayName)
            }
        }
    }

    private fun <T> Flow<T>.safeCatch(label: String, fallback: T): Flow<T> = this.catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val root = firestoreError ?: error
        Log.w(TAG, "Error in $label", root)
        _errorMessage.value = root.localizedMessage ?: "Cloud sync warning ($label)"
        emit(fallback)
    }

    private fun computeNearbyMatches(
        myLoc: GeoPointFix?,
        liveCameras: List<LiveCamera>,
        unitStatuses: List<UnitStatus>,
        rangeMeters: Int,
        autoSyncEnabled: Boolean,
        alreadyConnected: Set<String>,
    ): List<NearbyCameraMatch> {
        if (myLoc == null) return emptyList()
        return liveCameras.mapNotNull { cam ->
            if (cam.userId == currentUserId) return@mapNotNull null
            val lat = cam.lat ?: unitStatuses.firstOrNull { it.userId == cam.userId }?.lastLat
            val lng = cam.lng ?: unitStatuses.firstOrNull { it.userId == cam.userId }?.lastLng
            if (lat == null || lng == null) return@mapNotNull null
            val dist = haversineMeters(myLoc.latitude, myLoc.longitude, lat, lng)
            if (dist <= rangeMeters) {
                NearbyCameraMatch(
                    camera = cam,
                    distanceMeters = dist,
                    autoConnected = autoSyncEnabled || (cam.cctvId in alreadyConnected),
                )
            } else null
        }.sortedBy { it.distanceMeters }
    }

    private fun currentViewerUids(): List<String> {
        val fromUnits = uiState.value.unitStatuses.map { it.userId }
        val fromOps = uiState.value.allOperators.filter { it.status == "APPROVED" }.map { it.userId }
        return (fromUnits + fromOps + currentUserId).distinct().take(100)
    }

    fun refreshPermissionsAndNetwork(context: Context) {
        _permissions.value = LocationAndWifiHelper.checkPermissions(context)
        _localIpv4.value = LocationAndWifiHelper.getLocalIpv4Address()
    }

    fun scanWifiIp() {
        val ip = LocationAndWifiHelper.getLocalIpv4Address()
        _localIpv4.value = ip
        _statusMessage.value = if (ip != null) {
            "WiFi IP detected: $ip (Subnet ${subnetPrefix(ip)}x)"
        } else {
            "No active IPv4 WiFi interface detected"
        }
    }

    fun setLiveTrackingEnabled(enabled: Boolean) {
        _isLiveTrackingEnabled.value = enabled
        _statusMessage.value = if (enabled) {
            "Real-time Play Services GPS tracking enabled"
        } else {
            "Real-time GPS tracking paused"
        }
    }

    fun onRealTimeLocationFix(fix: GeoPointFix) {
        _myLocation.value = fix
        val op = uiState.value.myOperator ?: return
        if (op.status != "APPROVED" && !uiState.value.isCommander) return

        val now = System.currentTimeMillis()
        val prevLat = lastCloudSyncedLat
        val prevLng = lastCloudSyncedLng
        val movedSinceCloud = if (prevLat != null && prevLng != null) {
            haversineMeters(prevLat, prevLng, fix.latitude, fix.longitude)
        } else {
            Double.MAX_VALUE
        }
        val elapsedMs = now - lastCloudSyncTimestampMs
        if (elapsedMs < 12_000L && movedSinceCloud < 8.0) return

        val tLat = lastTrailLat
        val tLng = lastTrailLng
        val movedSinceTrail = if (tLat != null && tLng != null) {
            haversineMeters(tLat, tLng, fix.latitude, fix.longitude)
        } else {
            Double.MAX_VALUE
        }
        val shouldRecordTrail = movedSinceTrail >= 10.0

        lastCloudSyncTimestampMs = now
        lastCloudSyncedLat = fix.latitude
        lastCloudSyncedLng = fix.longitude
        if (shouldRecordTrail) {
            lastTrailLat = fix.latitude
            lastTrailLng = fix.longitude
        }

        viewModelScope.launch {
            repository.updateMyLocation(
                profile = op,
                lat = fix.latitude,
                lng = fix.longitude,
                viewerUids = currentViewerUids(),
                recordTrailPoint = shouldRecordTrail,
            ).onSuccess {
                _lastCloudGpsSyncLabel.value = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.UK)
                    .format(java.util.Date())
            }
        }
    }

    fun updateMyLocationNow(context: Context) {
        viewModelScope.launch {
            refreshPermissionsAndNetwork(context)
            if (!_permissions.value.locationGranted) {
                _errorMessage.value = "Location permission required. Tap Allow Camera + Mic + GPS first."
                return@launch
            }
            val fix = LocationAndWifiHelper.getCurrentLocation(context)
            if (fix == null) {
                _errorMessage.value = "Could not acquire GPS fix. Check Location Services in settings."
                return@launch
            }
            _myLocation.value = fix
            val op = uiState.value.myOperator ?: return@launch
            if (op.status == "APPROVED" || uiState.value.isCommander) {
                lastCloudSyncTimestampMs = System.currentTimeMillis()
                lastCloudSyncedLat = fix.latitude
                lastCloudSyncedLng = fix.longitude
                lastTrailLat = fix.latitude
                lastTrailLng = fix.longitude
                repository.updateMyLocation(
                    profile = op,
                    lat = fix.latitude,
                    lng = fix.longitude,
                    viewerUids = currentViewerUids(),
                    recordTrailPoint = true,
                ).onSuccess {
                    _lastCloudGpsSyncLabel.value = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.UK)
                        .format(java.util.Date())
                    val dist = haversineMeters(fix.latitude, fix.longitude, CommandConstants.HQ_LAT, CommandConstants.HQ_LNG)
                    val zoneMsg = if (dist <= CommandConstants.HQ_GEOFENCE_METERS) "WITHIN 60m — NEAR HQ" else "${dist.toInt()}m from HQ"
                    _statusMessage.value = "GPS Synced: ${"%.5f".format(fix.latitude)}, ${"%.5f".format(fix.longitude)} • $zoneMsg"
                }.onFailure { _errorMessage.value = it.localizedMessage }
            } else {
                _statusMessage.value = "GPS fix acquired (${"%.5f".format(fix.latitude)}, ${"%.5f".format(fix.longitude)})"
            }
        }
    }

    fun onShieldLogoTapped() {
        val now = System.currentTimeMillis()
        if (now - lastShieldTapMs > 2000L) {
            shieldTapCount = 0
        }
        lastShieldTapMs = now
        shieldTapCount++
        if (shieldTapCount >= 5) {
            shieldTapCount = 0
            _secretBoxOpen.value = !_secretBoxOpen.value
        }
    }

    fun verifyCommanderPin(pin: String) {
        if (_commanderLockoutSec.value > 0) {
            _errorMessage.value = "LOCKED — Try again in ${_commanderLockoutSec.value}s"
            return
        }
        if (pin.trim() == CommandConstants.COMMANDER_MASTER_PIN) {
            _commanderAttempts.value = 0
            _secretBoxOpen.value = false
            _commanderPinUnlocked.value = true
            if (isBootstrappedAdmin) {
                viewModelScope.launch {
                    repository.bootstrapCommanderProfile(currentUserDisplayName)
                        .onSuccess { _statusMessage.value = "COMMANDER CONSOLE OPEN" }
                        .onFailure { _errorMessage.value = it.localizedMessage }
                }
            } else {
                _statusMessage.value = "Commander PIN verified. Cloud Commander privileges belong to ${CommandConstants.BOOTSTRAPPED_ADMIN_EMAIL}."
            }
        } else {
            val next = _commanderAttempts.value + 1
            if (next >= 3) {
                _commanderAttempts.value = 0
                _commanderLockoutSec.value = 60
                _errorMessage.value = "TOO MANY WRONG ATTEMPTS — Locked 60 seconds"
                viewModelScope.launch {
                    while (_commanderLockoutSec.value > 0) {
                        delay(1000L)
                        _commanderLockoutSec.update { (it - 1).coerceAtLeast(0) }
                    }
                }
            } else {
                _commanderAttempts.value = next
                _errorMessage.value = "Wrong Master PIN — Attempt $next/3"
            }
        }
    }

    fun registerOperator(
        name: String,
        phone: String,
        nin: String,
        zone: String,
        role: String,
    ) {
        viewModelScope.launch {
            _isSubmitting.value = true
            repository.registerOperator(
                name = name,
                phone = phone,
                nin = nin,
                zone = zone,
                requestedRole = role,
                isCommanderAccount = isBootstrappedAdmin,
            ).onSuccess {
                _statusMessage.value = if (isBootstrappedAdmin) {
                    "Commander profile active & synced to Cloud"
                } else {
                    "Registration submitted to Cloud — Waiting for Commander approval"
                }
            }.onFailure {
                _errorMessage.value = it.localizedMessage ?: "Registration failed"
            }
            _isSubmitting.value = false
        }
    }

    fun verifyActivationCode(code: String) {
        val op = uiState.value.myOperator
        val cleaned = code.trim().uppercase()
        if (cleaned.isBlank()) {
            _errorMessage.value = "Enter your BAMA-XXXX-XXXX activation code"
            return
        }
        if (op != null && op.status == "APPROVED" && op.activationCode.equals(cleaned, ignoreCase = true)) {
            _statusMessage.value = "Activation verified — Welcome ${op.name}"
        } else if (op != null && op.status == "PENDING") {
            _errorMessage.value = "Status is still PENDING — Commander must approve your account in Approvals Queue"
        } else {
            _errorMessage.value = "Invalid activation code for your signed-in operator account"
        }
    }

    fun approveOperator(target: OperatorProfile) {
        viewModelScope.launch {
            _isSubmitting.value = true
            repository.approveOperator(target, currentViewerUids())
                .onSuccess { code -> _statusMessage.value = "APPROVED ${target.name} • Code: $code" }
                .onFailure { _errorMessage.value = it.localizedMessage }
            _isSubmitting.value = false
        }
    }

    fun rejectOrRevokeOperator(target: OperatorProfile, reason: String) {
        viewModelScope.launch {
            _isSubmitting.value = true
            repository.rejectOrRevokeOperator(target, reason)
                .onSuccess { _statusMessage.value = "Updated ${target.name} to REJECTED" }
                .onFailure { _errorMessage.value = it.localizedMessage }
            _isSubmitting.value = false
        }
    }

    fun sendSos(drill: Boolean) {
        val op = uiState.value.myOperator ?: return
        viewModelScope.launch {
            _isSubmitting.value = true
            repository.sendSosAlert(op, drill = drill, viewerUids = currentViewerUids())
                .onSuccess { _statusMessage.value = if (drill) "SOS DRILL transmitted" else "SOS ALERT SENT TO ALL UNITS" }
                .onFailure { _errorMessage.value = it.localizedMessage }
            _isSubmitting.value = false
        }
    }

    fun clearAlerts() {
        val op = uiState.value.myOperator ?: return
        viewModelScope.launch {
            _isSubmitting.value = true
            repository.clearActiveAlerts(uiState.value.alerts, op.name, currentViewerUids())
                .onSuccess { _statusMessage.value = "All active SOS alerts cleared" }
                .onFailure { _errorMessage.value = it.localizedMessage }
            _isSubmitting.value = false
        }
    }

    fun sendBroadcast(message: String) {
        val op = uiState.value.myOperator ?: return
        viewModelScope.launch {
            _isSubmitting.value = true
            repository.sendBroadcast(op, message, currentViewerUids())
                .onSuccess { _statusMessage.value = "Broadcast transmitted to all units" }
                .onFailure { _errorMessage.value = it.localizedMessage }
            _isSubmitting.value = false
        }
    }

    fun submitIncident(type: String, severity: String, description: String) {
        val op = uiState.value.myOperator ?: return
        viewModelScope.launch {
            _isSubmitting.value = true
            repository.submitIncident(op, type, severity, description, currentViewerUids())
                .onSuccess { _statusMessage.value = "Incident synced to Command Wall" }
                .onFailure { _errorMessage.value = it.localizedMessage }
            _isSubmitting.value = false
        }
    }

    fun checkInGuest(name: String, phone: String, purpose: String) {
        val op = uiState.value.myOperator ?: return
        viewModelScope.launch {
            _isSubmitting.value = true
            repository.checkInGuest(op, name, phone, purpose, currentViewerUids())
                .onSuccess { _statusMessage.value = "Guest checked in: $name" }
                .onFailure { _errorMessage.value = it.localizedMessage }
            _isSubmitting.value = false
        }
    }

    fun logFuel(litresText: String, costText: String, vehicle: String) {
        val op = uiState.value.myOperator ?: return
        val litres = litresText.toDoubleOrNull()
        val cost = costText.toLongOrNull()
        if (litres == null || cost == null) {
            _errorMessage.value = "Enter valid numeric litres and cost in UGX"
            return
        }
        viewModelScope.launch {
            _isSubmitting.value = true
            repository.logFuel(op, litres, cost, vehicle, currentViewerUids())
                .onSuccess { _statusMessage.value = "Fuel log saved ($litres L)" }
                .onFailure { _errorMessage.value = it.localizedMessage }
            _isSubmitting.value = false
        }
    }

    fun startCctvBroadcast(context: Context, guardingLabel: String) {
        val op = uiState.value.myOperator ?: return
        refreshPermissionsAndNetwork(context)
        if (!_permissions.value.cameraGranted) {
            _errorMessage.value = "Camera permission is required to start Live CCTV"
            return
        }
        _cctvGuardingLabel.value = guardingLabel
        viewModelScope.launch {
            val loc = LocationAndWifiHelper.getCurrentLocation(context) ?: _myLocation.value
            if (loc != null) _myLocation.value = loc
            val ip = LocationAndWifiHelper.getLocalIpv4Address()
            _localIpv4.value = ip
            repository.startLiveCctv(
                profile = op,
                locationLabel = guardingLabel,
                facing = _cctvFacing.value,
                micEnabled = _cctvMicEnabled.value,
                lat = loc?.latitude,
                lng = loc?.longitude,
                localIp = ip,
                viewerUids = currentViewerUids(),
            ).onSuccess { cctvId ->
                _isBroadcasting.value = true
                _statusMessage.value = "CCTV LIVE — $cctvId synced to Commander"
            }.onFailure {
                _errorMessage.value = it.localizedMessage
            }
        }
    }

    fun stopCctvBroadcast() {
        val op = uiState.value.myOperator ?: return
        _isBroadcasting.value = false
        viewModelScope.launch {
            repository.stopLiveCctv(op, currentViewerUids())
                .onSuccess { _statusMessage.value = "CCTV broadcast stopped" }
                .onFailure { _errorMessage.value = it.localizedMessage }
        }
    }

    fun switchCctvFacing() {
        _cctvFacing.update { if (it == "environment") "user" else "environment" }
        if (_isBroadcasting.value) {
            val op = uiState.value.myOperator ?: return
            viewModelScope.launch {
                repository.startLiveCctv(
                    profile = op,
                    locationLabel = _cctvGuardingLabel.value,
                    facing = _cctvFacing.value,
                    micEnabled = _cctvMicEnabled.value,
                    lat = _myLocation.value?.latitude,
                    lng = _myLocation.value?.longitude,
                    localIp = _localIpv4.value,
                    viewerUids = currentViewerUids(),
                )
            }
        }
    }

    fun toggleCctvMic() {
        _cctvMicEnabled.update { !it }
    }

    fun addIpCamera(name: String, ip: String, zone: String, url: String, type: String) {
        val op = uiState.value.myOperator ?: return
        viewModelScope.launch {
            _isSubmitting.value = true
            repository.addIpCamera(op, name, ip, zone, url, type, currentViewerUids())
                .onSuccess { _statusMessage.value = "Real IP camera added & synced: $name" }
                .onFailure { _errorMessage.value = it.localizedMessage }
            _isSubmitting.value = false
        }
    }

    fun removeIpCamera(cameraId: String) {
        viewModelScope.launch {
            repository.removeIpCamera(cameraId)
                .onSuccess { _statusMessage.value = "IP camera removed" }
                .onFailure { _errorMessage.value = it.localizedMessage }
        }
    }

    fun setSyncRangeMeters(meters: Int) {
        _syncRangeMeters.value = meters
    }

    fun setAutoSyncEnabled(enabled: Boolean) {
        _autoSyncEnabled.value = enabled
        if (!enabled) _autoConnectedIds.value = emptySet()
    }

    fun connectNearbyCamera(cctvId: String) {
        _autoConnectedIds.update { it + cctvId }
        _statusMessage.value = "Connected to nearby feed $cctvId"
    }

    fun toggleTrail(userId: String) {
        _visibleTrailUserIds.update { current ->
            if (userId in current) current - userId else current + userId
        }
    }

    fun showAllTrails() {
        _visibleTrailUserIds.value = uiState.value.unitStatuses.map { it.userId }.toSet()
    }

    fun hideAllTrails() {
        _visibleTrailUserIds.value = emptySet()
    }

    fun notifyCopiedCode(code: String) {
        _statusMessage.value = "Copied activation code: $code"
    }

    fun clearBannerMessages() {
        _statusMessage.value = null
        _errorMessage.value = null
    }

    private companion object {
        const val TAG = "CommandVM"
    }
}
