package com.example.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.TwoWheeler
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.data.CrossAlertRepository
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.data.UserRole
import com.example.services.AlertFeedbackManager
import com.example.services.LocationService
import com.example.ui.auth.signOutFromCrossAlert
import com.example.ui.components.CrossAlertLogoMark
import com.example.ui.components.ErrorBanner
import com.example.ui.screens.AboutCrossAlertScreen
import com.example.ui.screens.AlertHistoryScreen
import com.example.ui.screens.DemoModeScreen
import com.example.ui.screens.LandingAndAuthScreen
import com.example.ui.screens.PedestrianDashboardScreen
import com.example.ui.screens.ProfileSettingsScreen
import com.example.ui.screens.RiderAlertScreen
import com.example.ui.screens.RiderDashboardScreen
import com.example.ui.screens.RoleSelectionScreen
import com.example.ui.screens.TestingDashboardScreen
import com.example.ui.theme.CyanBright
import com.example.ui.theme.CyanPulse
import com.example.ui.theme.NavyAbyss
import com.example.ui.theme.NavyBase
import com.example.ui.theme.NavyCard
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.CrossAlertViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private enum class AppTab(val route: String, val label: String, val icon: ImageVector) {
    HOME("dashboard", "Home", Icons.AutoMirrored.Filled.DirectionsWalk),
    DEMO("demo", "Demo", Icons.Filled.Science),
    HISTORY("history", "History", Icons.Filled.History),
    TESTING("testing", "Testing", Icons.Filled.Assessment),
    PROFILE("profile", "Profile", Icons.Filled.Person),
}

@Composable
fun CrossAlertApp() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        LandingAndAuthScreen(
            onAuthSuccess = { currentUser = Firebase.auth.currentUser },
        )
    } else {
        key(user.uid) {
            AuthenticatedCrossAlertShell(
                currentUserId = user.uid,
                displayName = user.displayName.orEmpty(),
                email = user.email.orEmpty(),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedCrossAlertShell(
    currentUserId: String,
    displayName: String,
    email: String,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: CrossAlertViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) { "APPLICATION_KEY missing" }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                CrossAlertViewModel(
                    repository = CrossAlertRepository(db),
                    locationService = LocationService(app),
                    feedbackManager = AlertFeedbackManager(app),
                    currentUserId = currentUserId,
                    initialDisplayName = displayName,
                    initialEmail = email,
                )
            }
        },
    )

    val profileState by viewModel.userProfileState.collectAsStateWithLifecycle()
    val isSavingProfile by viewModel.isSavingProfile.collectAsStateWithLifecycle()
    val profileFeedback by viewModel.profileFeedback.collectAsStateWithLifecycle()
    val profileFeedbackIsError by viewModel.profileFeedbackIsError.collectAsStateWithLifecycle()

    val performSignOut: () -> Unit = {
        signOutFromCrossAlert(
            credentialManager = credentialManager,
            scope = scope,
            onBeforeSignOut = { viewModel.shutdownForSignOut() },
        )
    }

    when (val state = profileState) {
        is UiState.Loading -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(NavyAbyss),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CircularProgressIndicator(color = CyanPulse)
                    Text("Loading CrossAlert profile...", color = TextSecondary)
                }
            }
        }

        is UiState.Error -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(NavyAbyss)
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    ErrorBanner(message = state.message)
                    androidx.compose.material3.Button(onClick = performSignOut) {
                        Text("Sign Out")
                    }
                }
            }
        }

        is UiState.Success -> {
            val profile = state.data
            if (profile == null || profile.parsedRole == null) {
                RoleSelectionScreen(
                    displayName = displayName,
                    isSaving = isSavingProfile,
                    errorMessage = profileFeedback,
                    onSelectRole = { role -> viewModel.selectInitialRole(role) },
                    onSignOut = performSignOut,
                )
            } else {
                CrossAlertMainScaffold(
                    viewModel = viewModel,
                    profile = profile,
                    onSignOut = performSignOut,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CrossAlertMainScaffold(
    viewModel: CrossAlertViewModel,
    profile: UserProfile,
    onSignOut: () -> Unit,
) {
    val role = profile.parsedRole ?: UserRole.PEDESTRIAN
    var activeTab by remember { mutableStateOf(AppTab.HOME) }
    var showAbout by remember { mutableStateOf(false) }
    var showFullRiderAlert by remember { mutableStateOf(false) }

    val nowMillis by viewModel.tickerNowMillis.collectAsStateWithLifecycle()
    val permissionState by viewModel.permissionState.collectAsStateWithLifecycle()
    val ownRequestsState by if (role == UserRole.PEDESTRIAN) {
        viewModel.ownRequestsState.collectAsStateWithLifecycle()
    } else {
        remember { mutableStateOf<UiState<List<com.example.data.CrossingRequest>>>(UiState.Success(emptyList())) }
    }
    val pedAcksState by if (role == UserRole.PEDESTRIAN) {
        viewModel.pedestrianAcknowledgementsState.collectAsStateWithLifecycle()
    } else {
        remember { mutableStateOf<UiState<List<com.example.data.AlertEvent>>>(UiState.Success(emptyList())) }
    }
    val riderEventsState by if (role == UserRole.RIDER) {
        viewModel.riderAlertEventsState.collectAsStateWithLifecycle()
    } else {
        remember { mutableStateOf<UiState<List<com.example.data.AlertEvent>>>(UiState.Success(emptyList())) }
    }
    val pedGps by viewModel.pedestrianGps.collectAsStateWithLifecycle()
    val pedGpsBusy by viewModel.pedestrianGpsBusy.collectAsStateWithLifecycle()
    val isSubmitting by viewModel.isSubmittingRequest.collectAsStateWithLifecycle()
    val pedMsg by viewModel.pedestrianStatusMessage.collectAsStateWithLifecycle()
    val pedErr by viewModel.pedestrianError.collectAsStateWithLifecycle()
    val riderTracking by viewModel.riderTrackingActive.collectAsStateWithLifecycle()
    val riderListenerConnected by viewModel.riderListenerConnected.collectAsStateWithLifecycle()
    val riderListenerFromCache by viewModel.riderListenerFromCache.collectAsStateWithLifecycle()
    val riderGps by viewModel.riderLocalGps.collectAsStateWithLifecycle()
    val riderMatches by viewModel.riderNearbyMatches.collectAsStateWithLifecycle()
    val activeRiderAlert by viewModel.activeRiderAlert.collectAsStateWithLifecycle()
    val riderErr by viewModel.riderError.collectAsStateWithLifecycle()
    val alertCaps by viewModel.alertCapabilities.collectAsStateWithLifecycle()
    val radiusMetres by viewModel.warningRadiusMetres.collectAsStateWithLifecycle()
    val maxAccMetres by viewModel.maxAccuracyMetres.collectAsStateWithLifecycle()
    val demoState by viewModel.demoState.collectAsStateWithLifecycle()
    val stats by viewModel.performanceStats.collectAsStateWithLifecycle()
    val isSavingProfile by viewModel.isSavingProfile.collectAsStateWithLifecycle()
    val profileFeedback by viewModel.profileFeedback.collectAsStateWithLifecycle()
    val profileFeedbackIsError by viewModel.profileFeedbackIsError.collectAsStateWithLifecycle()

    val ownRequests = (ownRequestsState as? UiState.Success)?.data.orEmpty()
    val pedAcks = (pedAcksState as? UiState.Success)?.data.orEmpty()
    val riderEvents = (riderEventsState as? UiState.Success)?.data.orEmpty()
    val pedStreamError = (ownRequestsState as? UiState.Error)?.message
        ?: (pedAcksState as? UiState.Error)?.message
    val riderStreamError = (riderEventsState as? UiState.Error)?.message
    val activeRequest = ownRequests.firstOrNull { it.isEffectivelyActive(nowMillis) }
    val activeAcks = if (activeRequest != null) {
        pedAcks.filter { it.requestId == activeRequest.requestId }
    } else {
        emptyList()
    }

    // Automatically open full-screen alert overlay when a new live crossing alert triggers
    val alertToShow = activeRiderAlert
    if (alertToShow != null && (showFullRiderAlert || role == UserRole.RIDER)) {
        RiderAlertScreen(
            alert = alertToShow,
            onDismiss = {
                showFullRiderAlert = false
                viewModel.dismissActiveRiderAlert()
            },
            onToggleFalseAlert = { id, flag -> viewModel.flagFalseAlert(id, flag) },
        )
        return
    }

    if (showAbout) {
        BackHandler { showAbout = false }
    } else if (activeTab != AppTab.HOME) {
        BackHandler { activeTab = AppTab.HOME }
    }

    val homeIcon = if (role == UserRole.RIDER) Icons.Filled.TwoWheeler else Icons.AutoMirrored.Filled.DirectionsWalk

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(NavyAbyss),
    ) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = NavyAbyss,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = NavyBase,
                        titleContentColor = TextPrimary,
                    ),
                    navigationIcon = {
                        if (showAbout) {
                            IconButton(onClick = { showAbout = false }) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Back",
                                    tint = TextPrimary,
                                )
                            }
                        } else {
                            Box(modifier = Modifier.padding(start = 12.dp, end = 4.dp)) {
                                CrossAlertLogoMark(size = 30.dp)
                            }
                        }
                    },
                    title = {
                        Text(
                            text = if (showAbout) "About CrossAlert" else "CROSSALERT",
                            style = MaterialTheme.typography.titleLarge,
                        )
                    },
                )
            },
            bottomBar = {
                if (!useRail && !showAbout) {
                    NavigationBar(
                        containerColor = NavyBase,
                    ) {
                        AppTab.entries.forEach { tab ->
                            val icon = if (tab == AppTab.HOME) homeIcon else tab.icon
                            NavigationBarItem(
                                selected = activeTab == tab,
                                onClick = { activeTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = tab.label,
                                        modifier = Modifier.size(22.dp),
                                    )
                                },
                                label = { Text(tab.label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = CyanBright,
                                    selectedTextColor = CyanBright,
                                    indicatorColor = NavyCard,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary,
                                ),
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
                if (useRail && !showAbout) {
                    NavigationRail(containerColor = NavyBase) {
                        AppTab.entries.forEach { tab ->
                            val icon = if (tab == AppTab.HOME) homeIcon else tab.icon
                            NavigationRailItem(
                                selected = activeTab == tab,
                                onClick = { activeTab = tab },
                                icon = { Icon(icon, contentDescription = tab.label) },
                                label = { Text(tab.label) },
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    if (showAbout) {
                        AboutCrossAlertScreen()
                    } else {
                        when (activeTab) {
                            AppTab.HOME -> {
                                if (role == UserRole.PEDESTRIAN) {
                                    PedestrianDashboardScreen(
                                        profile = profile,
                                        permissionState = permissionState,
                                        gpsReading = pedGps,
                                        gpsBusy = pedGpsBusy,
                                        isSubmitting = isSubmitting,
                                        activeRequest = activeRequest,
                                        acknowledgementsForActive = activeAcks,
                                        nowMillis = nowMillis,
                                        statusMessage = pedMsg,
                                        errorMessage = pedErr ?: pedStreamError,
                                        maxAccuracyMetres = maxAccMetres,
                                        onRefreshPermission = { viewModel.refreshPermissionState() },
                                        onRefreshLocation = { viewModel.refreshPedestrianLocation() },
                                        onRequestCrossingAlert = { viewModel.requestCrossingAlert() },
                                        onCancelRequest = { req -> viewModel.cancelCrossingRequest(req.requestId, req.geohash) },
                                    )
                                } else {
                                    RiderDashboardScreen(
                                        profile = profile,
                                        permissionState = permissionState,
                                        trackingActive = riderTracking,
                                        listenerConnected = riderListenerConnected,
                                        listenerFromCache = riderListenerFromCache,
                                        localGps = riderGps,
                                        nearbyMatches = riderMatches,
                                        alertCapabilities = alertCaps,
                                        warningRadiusMetres = radiusMetres,
                                        maxAccuracyMetres = maxAccMetres,
                                        errorMessage = riderErr ?: riderStreamError,
                                        onRefreshPermission = { viewModel.refreshPermissionState() },
                                        onStartRiderMode = { viewModel.startRiderMode() },
                                        onStopRiderMode = { viewModel.stopRiderMode() },
                                        onEnableVoiceAlert = { viewModel.enableVoiceAlert() },
                                        onDisableVoiceAlert = { viewModel.disableVoiceAlert() },
                                        onOpenAlertDetail = {
                                            viewModel.showActiveRiderAlertFromNearest()
                                            showFullRiderAlert = true
                                        },
                                    )
                                }
                            }

                            AppTab.DEMO -> DemoModeScreen(
                                demoState = demoState,
                                onSelectTab = { viewModel.setDemoTabIsRider(it) },
                                onStartSimulatedRequest = { viewModel.startDemoPedestrianRequest() },
                                onCancelSimulatedRequest = { viewModel.cancelDemoPedestrianRequest() },
                                onChangeDistance = { viewModel.updateDemoDistance(it) },
                                onToggleHeading = { viewModel.toggleDemoHeading(it) },
                                onTriggerSampleAlert = { viewModel.triggerDemoSampleAlert() },
                            )

                            AppTab.HISTORY -> AlertHistoryScreen(
                                role = role,
                                ownRequests = ownRequests,
                                alertEvents = riderEvents,
                                nowMillis = nowMillis,
                                errorMessage = if (role == UserRole.PEDESTRIAN) pedErr ?: pedStreamError else riderErr ?: riderStreamError,
                                onDeleteRequest = { viewModel.deleteCrossingRequest(it) },
                                onDeleteAlertEvent = { viewModel.deleteAlertEvent(it) },
                                onToggleFalseAlert = { id, flag -> viewModel.flagFalseAlert(id, flag) },
                            )

                            AppTab.TESTING -> TestingDashboardScreen(
                                stats = stats,
                                errorMessage = if (role == UserRole.PEDESTRIAN) pedStreamError else riderStreamError,
                                onBuildCsv = { viewModel.buildCsvExport() },
                            )

                            AppTab.PROFILE -> ProfileSettingsScreen(
                                profile = profile,
                                warningRadiusMetres = radiusMetres,
                                maxAccuracyMetres = maxAccMetres,
                                isSaving = isSavingProfile,
                                feedbackMessage = profileFeedback,
                                feedbackIsError = profileFeedbackIsError,
                                onUpdateDisplayName = { viewModel.updateDisplayName(it) },
                                onUpdateWarningRadius = { viewModel.updateWarningRadius(it) },
                                onOpenAbout = { showAbout = true },
                                onDeleteProfile = { viewModel.deleteProfileData(onSignOut) },
                                onSignOut = onSignOut,
                            )
                        }
                    }
                }
            }
        }
    }
}
