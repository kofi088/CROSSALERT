package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AlertEvent
import com.example.data.CrossAlertConfig
import com.example.data.CrossAlertRepository
import com.example.data.CrossingRequest
import com.example.data.CrossingStatus
import com.example.data.DemoSimulationState
import com.example.data.GeoUtils
import com.example.data.GpsReading
import com.example.data.NearbyAlertMatch
import com.example.data.PerformanceStats
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.data.UserRole
import com.example.data.friendlyFirestoreMessage
import com.example.services.AlertCapabilities
import com.example.services.AlertFeedbackManager
import com.example.services.LocationPermissionState
import com.example.services.LocationService
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class CrossAlertViewModel(
    private val repository: CrossAlertRepository,
    private val locationService: LocationService,
    private val feedbackManager: AlertFeedbackManager,
    val currentUserId: String,
    val initialDisplayName: String,
    val initialEmail: String,
) : ViewModel() {

    private var riderLocationJob: Job? = null
    private var riderQueryJob: Job? = null
    private var lastQueryAnchor: Pair<Double, Double>? = null
    private var latestNearbyCandidates: List<CrossingRequest> = emptyList()

    private val _tickerNowMillis = MutableStateFlow(System.currentTimeMillis())
    val tickerNowMillis: StateFlow<Long> = _tickerNowMillis.asStateFlow()

    val alertCapabilities: StateFlow<AlertCapabilities> = feedbackManager.capabilities

    val userProfileState: StateFlow<UiState<UserProfile?>> =
        repository.observeUserProfile(currentUserId)
            .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
            .catch { error -> emitUnwrappedError(error, "Failed to load user profile", this::emit) }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading,
            )

    val ownRequestsState: StateFlow<UiState<List<CrossingRequest>>> =
        repository.observeOwnCrossingRequests(currentUserId)
            .map<List<CrossingRequest>, UiState<List<CrossingRequest>>> { UiState.Success(it) }
            .catch { error -> emitUnwrappedError(error, "Failed to load crossing requests", this::emit) }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading,
            )

    val pedestrianAcknowledgementsState: StateFlow<UiState<List<AlertEvent>>> =
        repository.observePedestrianAcknowledgements(currentUserId)
            .map<List<AlertEvent>, UiState<List<AlertEvent>>> { UiState.Success(it) }
            .catch { error -> emitUnwrappedError(error, "Failed to load acknowledgements", this::emit) }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading,
            )

    val riderAlertEventsState: StateFlow<UiState<List<AlertEvent>>> =
        repository.observeRiderAlertEvents(currentUserId)
            .map<List<AlertEvent>, UiState<List<AlertEvent>>> { UiState.Success(it) }
            .catch { error -> emitUnwrappedError(error, "Failed to load alert history", this::emit) }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading,
            )

    private val _permissionState = MutableStateFlow(locationService.currentPermissionState())
    val permissionState: StateFlow<LocationPermissionState> = _permissionState.asStateFlow()

    private val _pedestrianGps = MutableStateFlow<GpsReading?>(null)
    val pedestrianGps: StateFlow<GpsReading?> = _pedestrianGps.asStateFlow()

    private val _pedestrianGpsBusy = MutableStateFlow(false)
    val pedestrianGpsBusy: StateFlow<Boolean> = _pedestrianGpsBusy.asStateFlow()

    private val _pedestrianStatusMessage = MutableStateFlow<String?>(null)
    val pedestrianStatusMessage: StateFlow<String?> = _pedestrianStatusMessage.asStateFlow()

    private val _pedestrianError = MutableStateFlow<String?>(null)
    val pedestrianError: StateFlow<String?> = _pedestrianError.asStateFlow()

    private val _isSubmittingRequest = MutableStateFlow(false)
    val isSubmittingRequest: StateFlow<Boolean> = _isSubmittingRequest.asStateFlow()

    private val _isSavingProfile = MutableStateFlow(false)
    val isSavingProfile: StateFlow<Boolean> = _isSavingProfile.asStateFlow()

    private val _profileFeedback = MutableStateFlow<String?>(null)
    val profileFeedback: StateFlow<String?> = _profileFeedback.asStateFlow()

    private val _profileFeedbackIsError = MutableStateFlow(false)
    val profileFeedbackIsError: StateFlow<Boolean> = _profileFeedbackIsError.asStateFlow()

    // Rider mode local-only tracking state (NEVER uploaded to Firestore)
    private val _riderTrackingActive = MutableStateFlow(false)
    val riderTrackingActive: StateFlow<Boolean> = _riderTrackingActive.asStateFlow()

    private val _riderLocalGps = MutableStateFlow<GpsReading?>(null)
    val riderLocalGps: StateFlow<GpsReading?> = _riderLocalGps.asStateFlow()

    private val _riderGpsWarning = MutableStateFlow<String?>(null)
    private val _riderFirestoreError = MutableStateFlow<String?>(null)
    val riderError: StateFlow<String?> = combine(_riderFirestoreError, _riderGpsWarning) { fsErr, gpsWarn ->
        when {
            fsErr != null && gpsWarn != null -> "$fsErr\n$gpsWarn"
            fsErr != null -> fsErr
            else -> gpsWarn
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = null,
    )

    private val _riderListenerConnected = MutableStateFlow(false)
    val riderListenerConnected: StateFlow<Boolean> = _riderListenerConnected.asStateFlow()

    private val _riderListenerFromCache = MutableStateFlow(true)
    val riderListenerFromCache: StateFlow<Boolean> = _riderListenerFromCache.asStateFlow()

    private val _riderNearbyMatches = MutableStateFlow<List<NearbyAlertMatch>>(emptyList())
    val riderNearbyMatches: StateFlow<List<NearbyAlertMatch>> = _riderNearbyMatches.asStateFlow()

    private val _activeRiderAlert = MutableStateFlow<NearbyAlertMatch?>(null)
    val activeRiderAlert: StateFlow<NearbyAlertMatch?> = _activeRiderAlert.asStateFlow()

    private val _warningRadiusMetres = MutableStateFlow(CrossAlertConfig.WARNING_RADIUS_METRES)
    val warningRadiusMetres: StateFlow<Double> = _warningRadiusMetres.asStateFlow()

    private val _maxAccuracyMetres = MutableStateFlow(CrossAlertConfig.MAX_GPS_ACCURACY_METRES)
    val maxAccuracyMetres: StateFlow<Double> = _maxAccuracyMetres.asStateFlow()

    // Strictly isolated Demo Mode state (never written to Firestore or stats)
    private val _demoState = MutableStateFlow(DemoSimulationState())
    val demoState: StateFlow<DemoSimulationState> = _demoState.asStateFlow()

    // Derived Testing Dashboard stats (real Firestore data ONLY)
    val performanceStats: StateFlow<PerformanceStats> = combine(
        ownRequestsState,
        pedestrianAcknowledgementsState,
        riderAlertEventsState,
        tickerNowMillis,
    ) { reqState, ackState, riderEvtState, nowMs ->
        val requests = (reqState as? UiState.Success)?.data.orEmpty()
        val pedAcks = (ackState as? UiState.Success)?.data.orEmpty()
        val riderEvts = (riderEvtState as? UiState.Success)?.data.orEmpty()

        val allEvents = (pedAcks + riderEvts).distinctBy { it.eventId.ifBlank { "${it.requestId}_${it.riderUid}" } }

        val activeCount = requests.count { it.isEffectivelyActive(nowMs) }
        val cancelledCount = requests.count { it.parsedStatus == CrossingStatus.CANCELLED }
        val expiredCount = requests.count { it.parsedStatus == CrossingStatus.ACTIVE && it.isExpired(nowMs) }

        val delays = allEvents.mapNotNull { it.deliveryDelayMillis }
        val avgDelay = if (delays.isNotEmpty()) delays.average().toLong() else null

        val accuracies = buildList {
            requests.forEach { add(it.accuracyMetres) }
            allEvents.mapNotNull { it.gpsAccuracyMetres }.forEach { add(it) }
        }
        val avgAcc = if (accuracies.isNotEmpty()) accuracies.average() else null

        val distances = allEvents.map { it.approximateDistanceMetres }
        val avgDist = if (distances.isNotEmpty()) distances.average() else null

        PerformanceStats(
            totalRequests = requests.size,
            activeRequests = activeCount,
            cancelledRequests = cancelledCount,
            expiredRequests = expiredCount,
            totalAlertEvents = allEvents.size,
            averageDeliveryDelayMs = avgDelay,
            averageGpsAccuracyMetres = avgAcc,
            averageAlertDistanceMetres = avgDist,
            falseAlertCount = allEvents.count { it.falseAlert },
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = PerformanceStats(),
    )

    init {
        // 1-second ticker to update countdowns and expire requests locally
        viewModelScope.launch {
            while (true) {
                delay(1000L)
                val now = System.currentTimeMillis()
                _tickerNowMillis.value = now
                if (_riderTrackingActive.value) {
                    evaluateNearbyCandidates(now, triggerNewAlerts = false)
                }
                _demoState.update { demo ->
                    if (demo.simulatedRequestActive && demo.simulatedCountdownSeconds > 0) {
                        val next = demo.simulatedCountdownSeconds - 1
                        if (next == 0) {
                            demo.copy(
                                simulatedRequestActive = false,
                                simulatedAlertTriggered = false,
                                simulatedCountdownSeconds = 90,
                            )
                        } else {
                            demo.copy(simulatedCountdownSeconds = next)
                        }
                    } else {
                        demo
                    }
                }
            }
        }
    }

    fun refreshPermissionState() {
        _permissionState.value = locationService.currentPermissionState()
    }

    // --- PROFILE & ROLE ---

    fun selectInitialRole(role: UserRole) {
        viewModelScope.launch {
            _isSavingProfile.value = true
            _profileFeedback.value = null
            _profileFeedbackIsError.value = false
            val result = repository.createUserProfile(
                displayName = initialDisplayName.ifBlank { "CrossAlert User" },
                email = initialEmail,
                role = role,
            )
            _isSavingProfile.value = false
            result.onFailure { err ->
                _profileFeedbackIsError.value = true
                _profileFeedback.value = friendlyFirestoreMessage(err, "Unable to save role.")
            }
        }
    }

    fun updateDisplayName(newName: String) {
        viewModelScope.launch {
            _isSavingProfile.value = true
            _profileFeedback.value = null
            _profileFeedbackIsError.value = false
            val result = repository.updateDisplayName(newName)
            _isSavingProfile.value = false
            result.fold(
                onSuccess = {
                    _profileFeedbackIsError.value = false
                    _profileFeedback.value = "Display name updated."
                },
                onFailure = {
                    _profileFeedbackIsError.value = true
                    _profileFeedback.value = friendlyFirestoreMessage(it, "Could not update display name.")
                },
            )
        }
    }

    fun deleteProfileData(onDeleted: () -> Unit) {
        viewModelScope.launch {
            _isSavingProfile.value = true
            _profileFeedbackIsError.value = false
            val result = repository.deleteUserProfile()
            _isSavingProfile.value = false
            result.fold(
                onSuccess = { onDeleted() },
                onFailure = {
                    _profileFeedbackIsError.value = true
                    _profileFeedback.value = friendlyFirestoreMessage(it, "Failed to delete profile.")
                },
            )
        }
    }

    fun clearProfileFeedback() {
        _profileFeedback.value = null
        _profileFeedbackIsError.value = false
    }

    // --- PEDESTRIAN MODE ---

    fun refreshPedestrianLocation() {
        refreshPermissionState()
        viewModelScope.launch {
            _pedestrianGpsBusy.value = true
            _pedestrianError.value = null
            val fixResult = locationService.getCurrentFix()
            _pedestrianGpsBusy.value = false
            fixResult.fold(
                onSuccess = { reading ->
                    _pedestrianGps.value = reading
                    if (reading.accuracyMetres > _maxAccuracyMetres.value) {
                        _pedestrianError.value =
                            "GPS accuracy is ${reading.accuracyMetres.toInt()} m (limit ${_maxAccuracyMetres.value.toInt()} m). Move to an open area for a clearer signal."
                    }
                },
                onFailure = { e ->
                    _pedestrianError.value = e.localizedMessage ?: "Location unavailable."
                },
            )
        }
    }

    fun requestCrossingAlert() {
        refreshPermissionState()
        if (_isSubmittingRequest.value) return
        val existingActive = (ownRequestsState.value as? UiState.Success)?.data
            ?.firstOrNull { it.isEffectivelyActive(System.currentTimeMillis()) }
        if (existingActive != null) {
            _pedestrianError.value =
                "You already have an active crossing request. Cancel it before sending another."
            return
        }
        viewModelScope.launch {
            _isSubmittingRequest.value = true
            _pedestrianError.value = null
            _pedestrianStatusMessage.value = null

            val fixResult = locationService.getCurrentFix()
            val reading = fixResult.getOrElse { e ->
                _isSubmittingRequest.value = false
                _pedestrianError.value = e.localizedMessage
                    ?: "GPS unavailable. Enable location and move outdoors."
                return@launch
            }
            _pedestrianGps.value = reading
            val nowMs = System.currentTimeMillis()

            if (!reading.isValidCoordinate) {
                _isSubmittingRequest.value = false
                _pedestrianError.value =
                    "Request blocked: invalid GPS coordinates received. Wait for a clear outdoor fix."
                return@launch
            }

            if (!reading.isFresh(nowMs)) {
                _isSubmittingRequest.value = false
                _pedestrianError.value =
                    "Request blocked: GPS reading is stale. Refresh location outdoors and try again."
                return@launch
            }

            if (reading.accuracyMetres > _maxAccuracyMetres.value) {
                _isSubmittingRequest.value = false
                _pedestrianError.value =
                    "Request blocked: GPS accuracy is ±${reading.accuracyMetres.toInt()} m, exceeding the ${_maxAccuracyMetres.value.toInt()} m prototype limit."
                return@launch
            }

            val createResult = repository.createCrossingRequest(reading)
            _isSubmittingRequest.value = false
            createResult.fold(
                onSuccess = {
                    _pedestrianStatusMessage.value = CrossAlertConfig.PEDESTRIAN_ACTIVE_CONFIRMATION
                },
                onFailure = { e ->
                    _pedestrianError.value = friendlyFirestoreMessage(
                        e,
                        "Failed to send crossing request. Check your connection.",
                    )
                },
            )
        }
    }

    fun cancelCrossingRequest(requestId: String, geohash: String) {
        viewModelScope.launch {
            _pedestrianError.value = null
            val res = repository.cancelCrossingRequest(requestId, geohash)
            res.fold(
                onSuccess = {
                    _pedestrianStatusMessage.value = "Crossing request cancelled."
                },
                onFailure = { e ->
                    _pedestrianError.value = friendlyFirestoreMessage(e, "Failed to cancel request.")
                },
            )
        }
    }

    fun deleteCrossingRequest(requestId: String) {
        viewModelScope.launch {
            val res = repository.deleteCrossingRequest(requestId)
            res.onFailure { e ->
                _pedestrianError.value = friendlyFirestoreMessage(e, "Failed to delete request.")
            }
        }
    }

    // --- RIDER MODE (FOREGROUND ONLY, NO LOCATION UPLOAD) ---

    fun enableVoiceAlert() {
        feedbackManager.enableVoiceAlert()
    }

    fun disableVoiceAlert() {
        feedbackManager.disableVoiceAlert()
    }

    fun startRiderMode() {
        refreshPermissionState()
        when (_permissionState.value) {
            LocationPermissionState.DENIED -> {
                _riderGpsWarning.value =
                    "Location permission is required to detect nearby crossing requests."
                return
            }
            LocationPermissionState.LOCATION_DISABLED -> {
                _riderGpsWarning.value =
                    "GPS/location services are turned off on this device."
                return
            }
            LocationPermissionState.COARSE_ONLY -> {
                _riderGpsWarning.value =
                    "Approximate location only — grant Precise Location for accurate proximity alerts."
            }
            LocationPermissionState.GRANTED -> Unit
        }

        if (_riderTrackingActive.value) return
        _riderTrackingActive.value = true
        if (_permissionState.value == LocationPermissionState.GRANTED) {
            _riderGpsWarning.value = null
        }
        _riderFirestoreError.value = null
        _riderListenerConnected.value = false
        _riderListenerFromCache.value = true
        latestNearbyCandidates = emptyList()
        lastQueryAnchor = null

        riderLocationJob = viewModelScope.launch {
            locationService.watchPosition(intervalMs = 2000L).collect { result ->
                result.fold(
                    onSuccess = { reading ->
                        val nowMs = System.currentTimeMillis()
                        _riderLocalGps.value = reading
                        val gpsIssue = when {
                            !reading.isValidCoordinate ->
                                "Invalid GPS coordinates received. Waiting for a valid satellite fix."
                            !reading.isFresh(nowMs) ->
                                "GPS fix is stale. Waiting for a fresh location update before matching."
                            !reading.isAccurateForTesting || reading.accuracyMetres > _maxAccuracyMetres.value ->
                                "Poor GPS accuracy (±${reading.accuracyMetres.toInt()} m, limit ${_maxAccuracyMetres.value.toInt()} m). Proximity alerts paused until signal improves."
                            else -> null
                        }
                        _riderGpsWarning.value = gpsIssue
                        if (gpsIssue == null) {
                            maybeAttachGeohashListener(reading)
                            evaluateNearbyCandidates(nowMs, triggerNewAlerts = true)
                        } else {
                            // Do not re-anchor or trigger alerts on inaccurate/stale GPS readings
                            evaluateNearbyCandidates(nowMs, triggerNewAlerts = false)
                        }
                    },
                    onFailure = { e ->
                        _riderGpsWarning.value = e.localizedMessage ?: "Rider GPS tracking unavailable."
                    },
                )
            }
        }
    }

    fun stopRiderMode() {
        riderLocationJob?.cancel()
        riderLocationJob = null
        riderQueryJob?.cancel()
        riderQueryJob = null
        lastQueryAnchor = null
        latestNearbyCandidates = emptyList()
        _riderTrackingActive.value = false
        _riderLocalGps.value = null
        _riderNearbyMatches.value = emptyList()
        _activeRiderAlert.value = null
        _riderGpsWarning.value = null
        _riderFirestoreError.value = null
        _riderListenerConnected.value = false
        _riderListenerFromCache.value = true
        // Preserve unexpired cooldowns so restarting Rider Mode cannot re-alert active requests
        feedbackManager.pruneExpiredCooldowns(System.currentTimeMillis())
    }

    fun dismissActiveRiderAlert() {
        _activeRiderAlert.value = null
    }

    fun showActiveRiderAlertFromNearest() {
        if (_activeRiderAlert.value == null) {
            _activeRiderAlert.value = _riderNearbyMatches.value.firstOrNull()
        }
    }

    private fun maybeAttachGeohashListener(reading: GpsReading) {
        val anchor = lastQueryAnchor
        val shouldReattach = anchor == null ||
            GeoUtils.haversineDistanceMetres(
                anchor.first,
                anchor.second,
                reading.latitude,
                reading.longitude,
            ) >= CrossAlertConfig.LISTENER_REATTACH_DISTANCE_METRES

        if (!shouldReattach) return
        lastQueryAnchor = reading.latitude to reading.longitude
        riderQueryJob?.cancel()
        riderQueryJob = viewModelScope.launch {
            repository.observeNearbyActiveRequests(
                centerLat = reading.latitude,
                centerLng = reading.longitude,
                radiusMetres = _warningRadiusMetres.value,
                paddingMetres = CrossAlertConfig.LISTENER_REATTACH_DISTANCE_METRES,
            )
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    _riderListenerConnected.value = false
                    _riderFirestoreError.value = friendlyFirestoreMessage(
                        fsErr ?: error,
                        "Nearby crossing listener error. Check connection.",
                    )
                }
                .collect { snap ->
                    _riderFirestoreError.value = null
                    _riderListenerConnected.value = true
                    _riderListenerFromCache.value = snap.isFromCache
                    latestNearbyCandidates = snap.requests
                    evaluateNearbyCandidates(System.currentTimeMillis(), triggerNewAlerts = true)
                }
        }
    }

    private fun evaluateNearbyCandidates(nowMillis: Long, triggerNewAlerts: Boolean) {
        val riderGps = _riderLocalGps.value ?: run {
            _riderNearbyMatches.value = emptyList()
            _activeRiderAlert.value = null
            return
        }
        val radius = _warningRadiusMetres.value
        val maxAcc = _maxAccuracyMetres.value
        val riderFixUsable = riderGps.isValidCoordinate &&
            riderGps.isFresh(nowMillis) &&
            riderGps.accuracyMetres.isFinite() &&
            riderGps.accuracyMetres in 0.0..maxAcc

        if (!riderFixUsable) {
            // Keep existing matches pruned for expiry/cancellation, but never match new alerts on bad GPS
            val stillValid = _riderNearbyMatches.value.filter { match ->
                val latest = latestNearbyCandidates.firstOrNull { it.requestId == match.request.requestId }
                latest != null && latest.parsedStatus == CrossingStatus.ACTIVE && !latest.isExpired(nowMillis)
            }
            _riderNearbyMatches.value = stillValid
            val currentAlert = _activeRiderAlert.value
            if (currentAlert != null && stillValid.none { it.request.requestId == currentAlert.request.requestId }) {
                _activeRiderAlert.value = null
            }
            return
        }

        val matches = latestNearbyCandidates
            .asSequence()
            .filter { req ->
                req.requestId.isNotBlank() &&
                    req.pedestrianUid != currentUserId &&
                    req.parsedStatus == CrossingStatus.ACTIVE &&
                    !req.isExpired(nowMillis) &&
                    GeoUtils.isValidCoordinate(req.latitude, req.longitude) &&
                    req.accuracyMetres.isFinite() &&
                    req.accuracyMetres in 0.0..maxAcc
            }
            .map { req ->
                val dist = GeoUtils.haversineDistanceMetres(
                    riderGps.latitude,
                    riderGps.longitude,
                    req.latitude,
                    req.longitude,
                )
                req to dist
            }
            .filter { (_, dist) -> dist.isFinite() && dist <= radius }
            .sortedBy { (_, dist) -> dist }
            // Keep at most one active match per pedestrian UID to avoid duplicate alerts from retries
            .distinctBy { (req, _) -> req.pedestrianUid.ifBlank { req.requestId } }
            .map { (req, dist) ->
                val bearing = GeoUtils.bearingDegrees(
                    riderGps.latitude,
                    riderGps.longitude,
                    req.latitude,
                    req.longitude,
                )
                val validHeading = if (riderGps.hasValidHeading) riderGps.bearingDegrees else null
                val (headingAvailable, deltaDeg, headingText) =
                    GeoUtils.evaluateHeadingAdvisory(validHeading, bearing)

                val existingMatch = _riderNearbyMatches.value.firstOrNull { it.request.requestId == req.requestId }
                NearbyAlertMatch(
                    request = req,
                    distanceMetres = dist,
                    bearingToPedestrianDeg = bearing,
                    headingAvailable = headingAvailable,
                    headingDeltaDeg = deltaDeg,
                    headingStatusText = headingText,
                    riderAccuracyMetres = riderGps.accuracyMetres,
                    alertType = existingMatch?.alertType ?: com.example.data.AlertType.VISUAL,
                    alertTimeMillis = existingMatch?.alertTimeMillis ?: nowMillis,
                    recordedEventId = existingMatch?.recordedEventId,
                    flaggedFalseAlert = existingMatch?.flaggedFalseAlert ?: false,
                )
            }
            .toList()

        _riderNearbyMatches.value = matches

        // Clear active alert if its request expired or was cancelled
        val currentAlert = _activeRiderAlert.value
        if (currentAlert != null && matches.none { it.request.requestId == currentAlert.request.requestId }) {
            _activeRiderAlert.value = null
        }

        if (!triggerNewAlerts || matches.isEmpty()) return

        // Atomically claim once per crossing request (and short per-pedestrian cooldown)
        val candidate = matches.firstOrNull {
            feedbackManager.tryClaimAlert(
                requestId = it.request.requestId,
                pedestrianUid = it.request.pedestrianUid,
                nowMillis = nowMillis,
            )
        } ?: return

        val deliveredType = feedbackManager.triggerAlert(
            requestId = candidate.request.requestId,
            message = CrossAlertConfig.VOICE_ALERT_MESSAGE,
            recordCooldown = false,
            pedestrianUid = candidate.request.pedestrianUid,
            nowMillis = nowMillis,
        )
        val triggeredMatch = candidate.copy(
            alertType = deliveredType,
            alertTimeMillis = nowMillis,
        )
        _activeRiderAlert.value = triggeredMatch

        // Record actual alert event in Firestore ONLY after displaying & triggering alert
        viewModelScope.launch {
            val res = repository.recordAlertEvent(
                request = candidate.request,
                approximateDistanceMetres = candidate.distanceMetres,
                gpsAccuracyMetres = riderGps.accuracyMetres,
                headingAvailable = candidate.headingAvailable,
                alertType = deliveredType,
            )
            res.onSuccess { eventId ->
                _riderNearbyMatches.update { list ->
                    list.map {
                        if (it.request.requestId == candidate.request.requestId) {
                            it.copy(recordedEventId = eventId)
                        } else it
                    }
                }
                _activeRiderAlert.update { cur ->
                    if (cur?.request?.requestId == candidate.request.requestId) {
                        cur.copy(recordedEventId = eventId)
                    } else cur
                }
            }.onFailure { e ->
                Log.w(TAG, "Failed to record alertEvent: ${e.message}")
                _riderFirestoreError.value = friendlyFirestoreMessage(
                    e,
                    "Alert displayed, but failed to record acknowledgement in Firestore.",
                )
            }
        }
    }

    fun flagFalseAlert(eventId: String, flag: Boolean) {
        viewModelScope.launch {
            val res = repository.setFalseAlertFlag(eventId, flag)
            res.onSuccess {
                _activeRiderAlert.update { cur ->
                    if (cur?.recordedEventId == eventId) cur.copy(flaggedFalseAlert = flag) else cur
                }
            }.onFailure { e ->
                _riderFirestoreError.value = friendlyFirestoreMessage(e, "Failed to update false alert flag.")
            }
        }
    }

    fun deleteAlertEvent(eventId: String) {
        viewModelScope.launch {
            val res = repository.deleteAlertEvent(eventId)
            res.onFailure { e ->
                _riderFirestoreError.value = friendlyFirestoreMessage(e, "Failed to delete alert event.")
            }
        }
    }

    // --- DEMO MODE (100% LOCAL SIMULATION) ---

    fun setDemoTabIsRider(isRider: Boolean) {
        _demoState.update { it.copy(activeTabIsRider = isRider) }
    }

    fun startDemoPedestrianRequest() {
        _demoState.update {
            it.copy(
                simulatedRequestActive = true,
                simulatedCountdownSeconds = 90,
                simulatedAlertTriggered = it.simulatedDistanceMetres <= CrossAlertConfig.WARNING_RADIUS_METRES,
                lastSimulatedAlertTimeMillis = if (it.simulatedDistanceMetres <= CrossAlertConfig.WARNING_RADIUS_METRES) {
                    System.currentTimeMillis()
                } else null,
            )
        }
    }

    fun cancelDemoPedestrianRequest() {
        _demoState.update {
            it.copy(
                simulatedRequestActive = false,
                simulatedAlertTriggered = false,
                simulatedCountdownSeconds = 90,
            )
        }
    }

    fun updateDemoDistance(distanceMetres: Double) {
        val clamped = distanceMetres.coerceIn(10.0, 250.0)
        _demoState.update { cur ->
            val approaching = clamped <= cur.simulatedDistanceMetres
            val triggered = cur.simulatedRequestActive && clamped <= CrossAlertConfig.WARNING_RADIUS_METRES
            cur.copy(
                simulatedDistanceMetres = clamped,
                simulatedApproaching = approaching,
                simulatedAlertTriggered = triggered,
                lastSimulatedAlertTimeMillis = if (triggered && !cur.simulatedAlertTriggered) {
                    System.currentTimeMillis()
                } else cur.lastSimulatedAlertTimeMillis,
            )
        }
    }

    fun toggleDemoHeading(available: Boolean) {
        _demoState.update { it.copy(simulatedHeadingAvailable = available) }
    }

    fun triggerDemoSampleAlert() {
        val sim = _demoState.value
        _demoState.update {
            it.copy(
                simulatedRequestActive = true,
                simulatedAlertTriggered = true,
                lastSimulatedAlertTimeMillis = System.currentTimeMillis(),
            )
        }
        feedbackManager.triggerAlert(
            requestId = "demo_sim_${sim.simulatedDistanceMetres.toInt()}",
            message = CrossAlertConfig.VOICE_ALERT_MESSAGE,
            recordCooldown = false,
        )
    }

    // --- SETTINGS & CSV EXPORT ---

    fun updateWarningRadius(radiusMetres: Double) {
        _warningRadiusMetres.value = radiusMetres.coerceIn(50.0, 500.0)
        if (_riderTrackingActive.value) {
            evaluateNearbyCandidates(System.currentTimeMillis(), triggerNewAlerts = false)
            _riderLocalGps.value?.let { reading ->
                if (reading.isValidCoordinate && reading.isAccurateForTesting) {
                    lastQueryAnchor = null
                    maybeAttachGeohashListener(reading)
                }
            }
        }
    }

    fun buildCsvExport(): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        val sb = StringBuilder()
        sb.appendLine("RecordType,ID,StatusOrAlertType,Timestamp,AccuracyMetres,DistanceMetres,DeliveryDelayMs,HeadingAvailable,FalseAlert")

        val requests = (ownRequestsState.value as? UiState.Success)?.data.orEmpty()
        requests.forEach { req ->
            val ts = req.createdAt?.toDate()?.let { fmt.format(it) } ?: ""
            sb.appendLine(
                "CROSSING_REQUEST,${req.requestId},${req.status},$ts,${"%.1f".format(Locale.US, req.accuracyMetres)},,,,",
            )
        }

        val riderEvents = (riderAlertEventsState.value as? UiState.Success)?.data.orEmpty()
        val pedAcks = (pedestrianAcknowledgementsState.value as? UiState.Success)?.data.orEmpty()
        val allEvents = (riderEvents + pedAcks).distinctBy { it.eventId }
        allEvents.forEach { ev ->
            val ts = ev.receivedAt?.toDate()?.let { fmt.format(it) } ?: ""
            val acc = ev.gpsAccuracyMetres?.let { "%.1f".format(Locale.US, it) } ?: ""
            val delay = ev.deliveryDelayMillis?.toString() ?: ""
            sb.appendLine(
                "ALERT_EVENT,${ev.eventId},${ev.alertType},$ts,$acc,${"%.1f".format(Locale.US, ev.approximateDistanceMetres)},$delay,${ev.headingAvailable},${ev.falseAlert}",
            )
        }
        return sb.toString()
    }

    fun shutdownForSignOut() {
        stopRiderMode()
        feedbackManager.clearCooldowns()
    }

    override fun onCleared() {
        super.onCleared()
        stopRiderMode()
        feedbackManager.shutdown()
    }

    private suspend fun <T> emitUnwrappedError(
        error: Throwable,
        fallback: String,
        emitFn: suspend (UiState<T>) -> Unit,
    ) {
        val fsErr = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (fsErr == null && error is CancellationException) throw error
        val root = fsErr ?: error
        Log.w(TAG, "Stream error: $fallback", root)
        emitFn(UiState.Error(friendlyFirestoreMessage(root, fallback)))
    }

    private companion object {
        const val TAG = "CrossAlertVM"
        const val STOP_TIMEOUT_MS = 5000L
    }
}
