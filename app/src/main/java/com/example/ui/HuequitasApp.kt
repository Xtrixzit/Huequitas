package com.example.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material.icons.outlined.NearMe
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.BuildConfig
import com.example.R
import com.example.auth.AuthHelper
import com.example.data.HuequitasRepository
import com.example.promo.DeliveryPromoListenerService
import com.example.promo.DetectedPromoStore
import com.example.promo.NearbyPromoSyncJobService
import com.example.update.GitHubUpdateManager
import com.example.util.GeoPoint
import com.example.util.GeoUtils
import com.example.util.NetworkMonitor
import com.example.util.PromoNotificationHelper
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

private enum class HuequitasTab(val label: String) {
    MAPA("Mapa"),
    CERCANAS("Cercanas"),
    PROMOS("Promos"),
    GUARDADAS("Guardadas")
}

@Composable
fun AppContent(
    initialHuecaId: String? = null,
    initialOpenPromosTab: Boolean = false,
    onConsumeInitialHuecaId: () -> Unit = {},
    onConsumeOpenPromosTab: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    var showAuthScreen by remember { mutableStateOf(false) }

    val pendingUpdate by GitHubUpdateManager.pendingUpdate.collectAsStateWithLifecycle()
    val isCheckingUpdate by GitHubUpdateManager.isChecking.collectAsStateWithLifecycle()

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
            if (auth.currentUser != null) {
                showAuthScreen = false
            }
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose {
            Firebase.auth.removeAuthStateListener(listener)
        }
    }

    LaunchedEffect(Unit) {
        if (Firebase.auth.currentUser == null) {
            AuthHelper.attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = {
                    currentUser = Firebase.auth.currentUser
                    showAuthScreen = false
                },
                onUnauthenticated = {},
                scope = scope
            )
        }
        val update = GitHubUpdateManager.checkForMandatoryUpdate(context)
        if (update != null && GitHubUpdateManager.shouldNotifyForUpdate(context, update)) {
            PromoNotificationHelper.notifyAppUpdateRequired(context, update)
            GitHubUpdateManager.markUpdateNotified(context, update)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                scope.launch {
                    val update = GitHubUpdateManager.checkForMandatoryUpdate(context)
                    if (update != null && GitHubUpdateManager.shouldNotifyForUpdate(context, update)) {
                        PromoNotificationHelper.notifyAppUpdateRequired(context, update)
                        GitHubUpdateManager.markUpdateNotified(context, update)
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val user = currentUser
    if (showAuthScreen && user == null) {
        AuthScreen(
            onAuthSuccess = {
                currentUser = Firebase.auth.currentUser
                showAuthScreen = false
            },
            onExploreMapClick = {
                showAuthScreen = false
            }
        )
    } else if (user == null) {
        HuequitasMainScreen(
            viewModel = null,
            isSignedIn = false,
            userDisplayName = "Visitante Urbano",
            userEmail = "",
            initialHuecaId = initialHuecaId,
            initialOpenPromosTab = initialOpenPromosTab,
            onConsumeInitialHuecaId = onConsumeInitialHuecaId,
            onConsumeOpenPromosTab = onConsumeOpenPromosTab,
            onRequestSignIn = { showAuthScreen = true }
        )
    } else {
        val uid = user.uid
        key(uid) {
            val viewModel: HuequitasViewModel = viewModel(
                key = uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY]) {
                            "APPLICATION_KEY missing from CreationExtras"
                        }
                        val dbId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(dbId)
                        HuequitasViewModel(HuequitasRepository(db), uid)
                    }
                }
            )
            HuequitasMainScreen(
                viewModel = viewModel,
                isSignedIn = true,
                userDisplayName = user.displayName ?: user.email?.substringBefore("@") ?: "Foodie",
                userEmail = user.email ?: "",
                initialHuecaId = initialHuecaId,
                initialOpenPromosTab = initialOpenPromosTab,
                onConsumeInitialHuecaId = onConsumeInitialHuecaId,
                onConsumeOpenPromosTab = onConsumeOpenPromosTab,
                onRequestSignIn = { showAuthScreen = true }
            )
        }
    }

    pendingUpdate?.let { update ->
        ForceUpdateDialog(
            update = update,
            currentVersionName = BuildConfig.VERSION_NAME,
            isChecking = isCheckingUpdate,
            onUpdateNow = { GitHubUpdateManager.launchUpdateDownload(context, update) },
            onRecheck = {
                scope.launch {
                    GitHubUpdateManager.checkForMandatoryUpdate(context)
                }
            }
        )
    }
}

@SuppressLint("MissingPermission")
private fun fetchDeviceLocation(
    context: Context,
    onLocation: (Double, Double) -> Unit
) {
    val hasFine = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_FINE_LOCATION
    ) == PackageManager.PERMISSION_GRANTED
    val hasCoarse = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_COARSE_LOCATION
    ) == PackageManager.PERMISSION_GRANTED
    if (!hasFine && !hasCoarse) return

    val fusedClient = LocationServices.getFusedLocationProviderClient(context)
    fusedClient.lastLocation.addOnSuccessListener { loc ->
        if (loc != null) {
            PromoNotificationHelper.saveLastKnownLocation(context, loc.latitude, loc.longitude)
            onLocation(loc.latitude, loc.longitude)
        } else {
            fusedClient.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, null)
                .addOnSuccessListener { fresh ->
                    if (fresh != null) {
                        PromoNotificationHelper.saveLastKnownLocation(context, fresh.latitude, fresh.longitude)
                        onLocation(fresh.latitude, fresh.longitude)
                    }
                }
        }
    }
}

@Composable
fun HuequitasMainScreen(
    viewModel: HuequitasViewModel?,
    isSignedIn: Boolean,
    userDisplayName: String,
    userEmail: String,
    initialHuecaId: String? = null,
    initialOpenPromosTab: Boolean = false,
    onConsumeInitialHuecaId: () -> Unit = {},
    onConsumeOpenPromosTab: () -> Unit = {},
    onRequestSignIn: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var guestFilters by remember { mutableStateOf(FilterState()) }
    var guestUserLocation by remember { mutableStateOf<GeoPoint?>(null) }
    var guestFeedback by remember { mutableStateOf<String?>(null) }

    val huecasState by (viewModel?.huecasUiState
        ?: remember { kotlinx.coroutines.flow.MutableStateFlow<UiState<List<HuecaWithDistance>>>(UiState.Success(emptyList())) })
        .collectAsStateWithLifecycle()
    val nearbyPromos by (viewModel?.nearbyPromos
        ?: remember { kotlinx.coroutines.flow.MutableStateFlow<List<HuecaWithDistance>>(emptyList()) })
        .collectAsStateWithLifecycle()
    val detectedExternalPromos by DetectedPromoStore.promos.collectAsStateWithLifecycle()
    val vmFilters by (viewModel?.filters
        ?: remember { kotlinx.coroutines.flow.MutableStateFlow(FilterState()) })
        .collectAsStateWithLifecycle()
    val vmUserLocation by (viewModel?.userLocation
        ?: remember { kotlinx.coroutines.flow.MutableStateFlow<GeoPoint?>(null) })
        .collectAsStateWithLifecycle()
    val selectedHuecaId by (viewModel?.selectedHuecaId
        ?: remember { kotlinx.coroutines.flow.MutableStateFlow<String?>(null) })
        .collectAsStateWithLifecycle()
    val reviewsState by (viewModel?.selectedHuecaReviews
        ?: remember { kotlinx.coroutines.flow.MutableStateFlow<UiState<List<com.example.data.HuecaReview>>>(UiState.Success(emptyList())) })
        .collectAsStateWithLifecycle()
    val isSubmitting by (viewModel?.isSubmitting
        ?: remember { kotlinx.coroutines.flow.MutableStateFlow(false) })
        .collectAsStateWithLifecycle()
    val vmFeedbackMessage by (viewModel?.feedbackMessage
        ?: remember { kotlinx.coroutines.flow.MutableStateFlow<String?>(null) })
        .collectAsStateWithLifecycle()
    val addHuecaError by (viewModel?.addHuecaError
        ?: remember { kotlinx.coroutines.flow.MutableStateFlow<String?>(null) })
        .collectAsStateWithLifecycle()
    val detailError by (viewModel?.detailError
        ?: remember { kotlinx.coroutines.flow.MutableStateFlow<String?>(null) })
        .collectAsStateWithLifecycle()

    val filters = if (viewModel != null) vmFilters else guestFilters
    val userLocation = if (viewModel != null) vmUserLocation else guestUserLocation
    val feedbackMessage = if (viewModel != null) vmFeedbackMessage else guestFeedback

    var configuredGithubRepo by remember {
        mutableStateOf(GitHubUpdateManager.getConfiguredRepo(context))
    }
    var updateCheckStatus by remember { mutableStateOf<String?>(null) }
    val isCheckingUpdate by GitHubUpdateManager.isChecking.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(HuequitasTab.MAPA) }
    var showFiltersSheet by remember { mutableStateOf(false) }
    var showAddHuecaSheet by remember { mutableStateOf(false) }
    var detailHuecaId by remember { mutableStateOf<String?>(null) }
    var dismissedPromoBannerId by remember { mutableStateOf<String?>(null) }

    var isListenerPermissionGranted by remember {
        mutableStateOf(DeliveryPromoListenerService.isPermissionGranted(context))
    }

    var hasLocationPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.ACCESS_FINE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED
        )
    }

    var hasNotificationPermission by remember {
        mutableStateOf(PromoNotificationHelper.hasNotificationPermission(context))
    }
    var promoAlertsEnabled by remember {
        mutableStateOf(PromoNotificationHelper.isAlertsEnabled(context))
    }
    var manualNetRefreshTick by remember { mutableStateOf(0) }
    val networkOnlineFlow = remember(context) { NetworkMonitor.observeIsOnline(context) }
    val observedOnline by networkOnlineFlow.collectAsStateWithLifecycle(
        initialValue = NetworkMonitor.isOnline(context)
    )
    val isOnline = remember(observedOnline, manualNetRefreshTick) {
        observedOnline && NetworkMonitor.isOnline(context)
    }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        DetectedPromoStore.loadIfNeeded(context)
        DeliveryPromoListenerService.ensureServiceBound(context)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isListenerPermissionGranted = DeliveryPromoListenerService.isPermissionGranted(context)
                if (isListenerPermissionGranted) {
                    DeliveryPromoListenerService.ensureServiceBound(context)
                }
                hasNotificationPermission = PromoNotificationHelper.hasNotificationPermission(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPermission = granted
        if (granted) {
            promoAlertsEnabled = true
            PromoNotificationHelper.setAlertsEnabled(context, true)
            PromoNotificationHelper.notifyNearbyPromosIfNeeded(context, nearbyPromos)
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val granted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        hasLocationPermission = granted
        if (granted) {
            fetchDeviceLocation(context) { lat, lng ->
                if (viewModel != null) {
                    viewModel.updateUserLocation(lat, lng)
                } else {
                    guestUserLocation = GeoPoint(lat, lng)
                }
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(Unit) {
        if (hasLocationPermission) {
            fetchDeviceLocation(context) { lat, lng ->
                if (viewModel != null) {
                    viewModel.updateUserLocation(lat, lng)
                } else {
                    guestUserLocation = GeoPoint(lat, lng)
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        } else {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                    Manifest.permission.ACCESS_FINE_LOCATION
                )
            )
        }
    }

    LaunchedEffect(promoAlertsEnabled, hasNotificationPermission) {
        if (promoAlertsEnabled && hasNotificationPermission) {
            NearbyPromoSyncJobService.schedulePeriodicSync(context)
        } else {
            NearbyPromoSyncJobService.cancelSync(context)
        }
    }

    LaunchedEffect(nearbyPromos, promoAlertsEnabled, hasNotificationPermission, isOnline) {
        if (isOnline && promoAlertsEnabled && hasNotificationPermission) {
            PromoNotificationHelper.notifyNearbyPromosIfNeeded(context, nearbyPromos)
        }
    }

    LaunchedEffect(initialHuecaId, isSignedIn) {
        if (!initialHuecaId.isNullOrBlank() && viewModel != null) {
            viewModel.selectHueca(initialHuecaId)
            detailHuecaId = initialHuecaId
            onConsumeInitialHuecaId()
        }
    }

    LaunchedEffect(initialOpenPromosTab) {
        if (initialOpenPromosTab) {
            currentTab = HuequitasTab.PROMOS
            onConsumeOpenPromosTab()
        }
    }

    LaunchedEffect(showAddHuecaSheet) {
        if (showAddHuecaSheet && viewModel != null) {
            viewModel.clearAddHuecaError()
            if (userLocation == null && hasLocationPermission) {
                fetchDeviceLocation(context) { lat, lng ->
                    viewModel.updateUserLocation(lat, lng)
                }
            }
        }
    }

    LaunchedEffect(feedbackMessage) {
        val msg = feedbackMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            if (viewModel != null) {
                viewModel.consumeFeedback()
            } else {
                guestFeedback = null
            }
        }
    }

    val allItems = (huecasState as? UiState.Success)?.data ?: emptyList()
    val selectedPreviewItem = allItems.firstOrNull { it.hueca.id == selectedHuecaId }
    val detailItem = allItems.firstOrNull { it.hueca.id == detailHuecaId }
    val topNearbyPromo = if (isOnline) {
        nearbyPromos.firstOrNull { it.hueca.id != dismissedPromoBannerId }
    } else {
        null
    }

    BackHandler(
        enabled = !showAddHuecaSheet && !showFiltersSheet && detailItem == null &&
            (selectedPreviewItem != null || currentTab != HuequitasTab.MAPA)
    ) {
        if (selectedPreviewItem != null) {
            viewModel?.selectHueca(null)
        } else if (currentTab != HuequitasTab.MAPA) {
            currentTab = HuequitasTab.MAPA
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 700.dp

        Row(modifier = Modifier.fillMaxSize()) {
            if (useRail) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxHeight()
                ) {
                    Spacer(modifier = Modifier.height(16.dp))
                    val totalPromosBadge = detectedExternalPromos.size + nearbyPromos.size
                    HuequitasTab.entries.forEach { tab ->
                        val selected = currentTab == tab
                        NavigationRailItem(
                            selected = selected,
                            onClick = { currentTab = tab },
                            icon = {
                                TabIcon(
                                    tab = tab,
                                    selected = selected,
                                    promoBadgeCount = if (tab == HuequitasTab.PROMOS) totalPromosBadge else 0
                                )
                            },
                            label = { Text(tab.label) },
                            modifier = Modifier.testTag("nav_rail_${tab.name}")
                        )
                    }
                }
            }

            Scaffold(
                modifier = Modifier.weight(1f),
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.navigationBars,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                floatingActionButton = {
                    val showFab = currentTab != HuequitasTab.PROMOS &&
                        !(currentTab == HuequitasTab.MAPA && selectedPreviewItem != null)
                    if (showFab) {
                        ExtendedFloatingActionButton(
                            onClick = {
                                if (isSignedIn) {
                                    showAddHuecaSheet = true
                                } else {
                                    onRequestSignIn()
                                }
                            },
                            icon = {
                                Icon(Icons.Filled.AddLocationAlt, contentDescription = null)
                            },
                            text = {
                                Text(
                                    text = "Nueva huequita",
                                    style = MaterialTheme.typography.labelLarge
                                )
                            },
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.testTag("fab_add_hueca")
                        )
                    }
                },
                bottomBar = {
                    if (!useRail) {
                        val totalPromosBadge = detectedExternalPromos.size + nearbyPromos.size
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 4.dp
                        ) {
                            HuequitasTab.entries.forEach { tab ->
                                val selected = currentTab == tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { currentTab = tab },
                                    icon = {
                                        TabIcon(
                                            tab = tab,
                                            selected = selected,
                                            promoBadgeCount = if (tab == HuequitasTab.PROMOS) totalPromosBadge else 0
                                        )
                                    },
                                    label = { Text(tab.label) },
                                    modifier = Modifier.testTag("nav_bar_${tab.name}")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    val onSearchChangeAction: (String) -> Unit = { q ->
                        if (viewModel != null) viewModel.updateSearchQuery(q)
                        else guestFilters = guestFilters.copy(searchQuery = q)
                    }
                    val onToggleCuisineAction: (com.example.data.CuisineType) -> Unit = { c ->
                        if (viewModel != null) viewModel.toggleCuisine(c)
                        else {
                            val updated = if (c in guestFilters.selectedCuisines) guestFilters.selectedCuisines - c else guestFilters.selectedCuisines + c
                            guestFilters = guestFilters.copy(selectedCuisines = updated)
                        }
                    }
                    val onTogglePriceAction: (com.example.data.PriceRange) -> Unit = { p ->
                        if (viewModel != null) viewModel.togglePrice(p)
                        else {
                            val updated = if (p in guestFilters.selectedPrices) guestFilters.selectedPrices - p else guestFilters.selectedPrices + p
                            guestFilters = guestFilters.copy(selectedPrices = updated)
                        }
                    }
                    val onToggle24hAction: (Boolean) -> Unit = { enabled ->
                        if (viewModel != null) viewModel.setOnlyOpen24h(enabled)
                        else guestFilters = guestFilters.copy(onlyOpen24h = enabled)
                    }
                    val onTogglePromoAction: (Boolean) -> Unit = { enabled ->
                        if (viewModel != null) viewModel.setOnlyWithPromo(enabled)
                        else guestFilters = guestFilters.copy(onlyWithPromo = enabled)
                    }
                    val onCenterGpsAction: () -> Unit = {
                        if (hasLocationPermission) {
                            fetchDeviceLocation(context) { lat, lng ->
                                if (viewModel != null) viewModel.updateUserLocation(lat, lng)
                                else guestUserLocation = GeoPoint(lat, lng)
                            }
                        } else {
                            locationPermissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_COARSE_LOCATION,
                                    Manifest.permission.ACCESS_FINE_LOCATION
                                )
                            )
                        }
                    }

                    when (currentTab) {
                        HuequitasTab.MAPA -> {
                            MapExplorerTab(
                                huecasState = huecasState,
                                filters = filters,
                                userLocation = userLocation,
                                isSignedIn = isSignedIn,
                                selectedPreviewItem = selectedPreviewItem,
                                topNearbyPromo = topNearbyPromo,
                                externalPromoCount = if (isOnline) detectedExternalPromos.size + nearbyPromos.size else 0,
                                isOnline = isOnline,
                                isListenerPermissionGranted = isListenerPermissionGranted,
                                onSearchChange = onSearchChangeAction,
                                onToggleCuisine = onToggleCuisineAction,
                                onTogglePrice = onTogglePriceAction,
                                onToggle24h = onToggle24hAction,
                                onTogglePromo = onTogglePromoAction,
                                onOpenFullFilters = { showFiltersSheet = true },
                                onSelectHueca = { item ->
                                    viewModel?.selectHueca(item.hueca.id)
                                },
                                onDismissPreview = { viewModel?.selectHueca(null) },
                                onDismissPromoBanner = { promoId -> dismissedPromoBannerId = promoId },
                                onOpenPromosRadar = { currentTab = HuequitasTab.PROMOS },
                                onOpenDetails = { item ->
                                    viewModel?.clearDetailError()
                                    viewModel?.selectHueca(item.hueca.id)
                                    detailHuecaId = item.hueca.id
                                },
                                onToggleFavorite = { item ->
                                    if (viewModel != null) {
                                        viewModel.toggleFavorite(item.hueca.id, item.isFavorite)
                                    } else {
                                        onRequestSignIn()
                                    }
                                },
                                onRequestCenterGps = onCenterGpsAction,
                                onAddFirstHueca = {
                                    if (isSignedIn) showAddHuecaSheet = true else onRequestSignIn()
                                },
                                onRequestSignIn = onRequestSignIn
                            )
                        }

                        HuequitasTab.CERCANAS -> {
                            NearbyHuecasTab(
                                huecasState = huecasState,
                                filters = filters,
                                isSignedIn = isSignedIn,
                                hasLocationPermission = hasLocationPermission,
                                topNearbyPromo = topNearbyPromo,
                                onRequestLocation = {
                                    locationPermissionLauncher.launch(
                                        arrayOf(
                                            Manifest.permission.ACCESS_COARSE_LOCATION,
                                            Manifest.permission.ACCESS_FINE_LOCATION
                                        )
                                    )
                                },
                                onSearchChange = onSearchChangeAction,
                                onToggleCuisine = onToggleCuisineAction,
                                onTogglePrice = onTogglePriceAction,
                                onToggle24h = onToggle24hAction,
                                onTogglePromo = onTogglePromoAction,
                                onOpenFullFilters = { showFiltersSheet = true },
                                onClearFilters = {
                                    if (viewModel != null) viewModel.clearFilters() else guestFilters = FilterState()
                                },
                                onDismissPromoBanner = { promoId -> dismissedPromoBannerId = promoId },
                                onOpenDetails = { item ->
                                    viewModel?.clearDetailError()
                                    viewModel?.selectHueca(item.hueca.id)
                                    detailHuecaId = item.hueca.id
                                },
                                onToggleFavorite = { item ->
                                    if (viewModel != null) {
                                        viewModel.toggleFavorite(item.hueca.id, item.isFavorite)
                                    } else {
                                        onRequestSignIn()
                                    }
                                },
                                onAddFirstHueca = {
                                    if (isSignedIn) showAddHuecaSheet = true else onRequestSignIn()
                                },
                                onRequestSignIn = onRequestSignIn
                            )
                        }

                        HuequitasTab.PROMOS -> {
                            PromosRadarTab(
                                detectedPromos = detectedExternalPromos,
                                nearbyHuecaPromos = nearbyPromos,
                                userLocation = userLocation,
                                isOnline = isOnline,
                                isListenerPermissionGranted = isListenerPermissionGranted,
                                onRetryConnection = {
                                    manualNetRefreshTick++
                                    if (!NetworkMonitor.isOnline(context)) {
                                        scope.launch {
                                            snackbarHostState.showSnackbar("Aún sin conexión a internet. Verifica tu Wi-Fi o datos.")
                                        }
                                    }
                                },
                                onOpenListenerSettings = {
                                    DeliveryPromoListenerService.openNotificationListenerSettings(context)
                                },
                                onDismissDetectedPromo = { promoId ->
                                    DetectedPromoStore.removePromo(context, promoId)
                                },
                                onClearAllDetectedPromos = {
                                    DetectedPromoStore.clearAll(context)
                                },
                                onOpenHuecaDetails = { item ->
                                    viewModel?.clearDetailError()
                                    viewModel?.selectHueca(item.hueca.id)
                                    detailHuecaId = item.hueca.id
                                }
                            )
                        }

                        HuequitasTab.GUARDADAS -> {
                            FavoritesAndProfileTab(
                                huecasState = huecasState,
                                isSignedIn = isSignedIn,
                                userDisplayName = userDisplayName,
                                userEmail = userEmail,
                                promoAlertsEnabled = promoAlertsEnabled && hasNotificationPermission,
                                isDeletingAccount = isSubmitting,
                                configuredGithubRepo = configuredGithubRepo,
                                isCheckingUpdate = isCheckingUpdate,
                                updateStatusText = updateCheckStatus,
                                onSaveGithubRepo = { raw ->
                                    val saved = GitHubUpdateManager.setConfiguredRepo(context, raw)
                                    configuredGithubRepo = saved
                                    updateCheckStatus = if (saved.isBlank()) {
                                        "Formato inválido. Usa usuario/repositorio."
                                    } else {
                                        "Repositorio guardado: $saved"
                                    }
                                },
                                onCheckGithubUpdate = {
                                    val targetRepo = GitHubUpdateManager.getConfiguredRepo(context)
                                    if (targetRepo.isBlank()) {
                                        updateCheckStatus = "Ingresa primero tu repositorio (usuario/repositorio)."
                                    } else {
                                        updateCheckStatus = "Consultando GitHub..."
                                        scope.launch {
                                            val found = GitHubUpdateManager.checkForMandatoryUpdate(context)
                                            updateCheckStatus = if (found != null) {
                                                if (GitHubUpdateManager.shouldNotifyForUpdate(context, found)) {
                                                    PromoNotificationHelper.notifyAppUpdateRequired(context, found)
                                                    GitHubUpdateManager.markUpdateNotified(context, found)
                                                }
                                                "¡Actualización ${found.versionName} encontrada!"
                                            } else {
                                                "Ya tienes la última versión publicada en $targetRepo."
                                            }
                                        }
                                    }
                                },
                                onTogglePromoAlerts = { enabled ->
                                    if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission) {
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        promoAlertsEnabled = enabled
                                        PromoNotificationHelper.setAlertsEnabled(context, enabled)
                                        if (enabled) {
                                            PromoNotificationHelper.notifyNearbyPromosIfNeeded(context, nearbyPromos)
                                        }
                                    }
                                },
                                onOpenDetails = { item ->
                                    viewModel?.clearDetailError()
                                    viewModel?.selectHueca(item.hueca.id)
                                    detailHuecaId = item.hueca.id
                                },
                                onToggleFavorite = { item ->
                                    if (viewModel != null) {
                                        viewModel.toggleFavorite(item.hueca.id, item.isFavorite)
                                    } else {
                                        onRequestSignIn()
                                    }
                                },
                                onSignIn = onRequestSignIn,
                                onSignOut = {
                                    AuthHelper.signOut(credentialManager, scope)
                                },
                                onDeleteAccount = {
                                    viewModel?.deleteUserAccountAndData(context) {
                                        AuthHelper.signOut(credentialManager, scope)
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showFiltersSheet) {
        CustomFiltersSheet(
            filters = filters,
            onToggleCuisine = { c ->
                if (viewModel != null) viewModel.toggleCuisine(c)
                else {
                    val updated = if (c in guestFilters.selectedCuisines) guestFilters.selectedCuisines - c else guestFilters.selectedCuisines + c
                    guestFilters = guestFilters.copy(selectedCuisines = updated)
                }
            },
            onTogglePrice = { p ->
                if (viewModel != null) viewModel.togglePrice(p)
                else {
                    val updated = if (p in guestFilters.selectedPrices) guestFilters.selectedPrices - p else guestFilters.selectedPrices + p
                    guestFilters = guestFilters.copy(selectedPrices = updated)
                }
            },
            onSetMinRating = { r ->
                if (viewModel != null) viewModel.setMinRating(r)
                else guestFilters = guestFilters.copy(minRating = r)
            },
            onSetOnly24h = { v ->
                if (viewModel != null) viewModel.setOnlyOpen24h(v)
                else guestFilters = guestFilters.copy(onlyOpen24h = v)
            },
            onSetOnlyPromo = { v ->
                if (viewModel != null) viewModel.setOnlyWithPromo(v)
                else guestFilters = guestFilters.copy(onlyWithPromo = v)
            },
            onSetMaxDistance = { d ->
                if (viewModel != null) viewModel.setMaxDistanceKm(d)
                else guestFilters = guestFilters.copy(maxDistanceKm = d)
            },
            onClearAll = {
                if (viewModel != null) viewModel.clearFilters() else guestFilters = FilterState()
            },
            onDismiss = { showFiltersSheet = false }
        )
    }

    if (showAddHuecaSheet && viewModel != null) {
        AddHuecaSheet(
            userLocation = userLocation,
            isSubmitting = isSubmitting,
            errorMessage = addHuecaError,
            isOnline = isOnline,
            onClearError = { viewModel.clearAddHuecaError() },
            onRequestGpsLocation = {
                if (hasLocationPermission) {
                    fetchDeviceLocation(context) { lat, lng ->
                        viewModel.updateUserLocation(lat, lng)
                    }
                } else {
                    locationPermissionLauncher.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_COARSE_LOCATION,
                            Manifest.permission.ACCESS_FINE_LOCATION
                        )
                    )
                }
            },
            onCreateHueca = { name, cuisine, price, neighborhood, address, desc, hours, open24h, promoActive, promoTitle, promoDiscount, promoCode, googleLink, lat, lng, rating, review, photo ->
                viewModel.createHueca(
                    name = name,
                    cuisine = cuisine,
                    priceRange = price,
                    neighborhood = neighborhood,
                    address = address,
                    description = desc,
                    hoursText = hours,
                    open24h = open24h,
                    promoActive = promoActive,
                    promoTitle = promoTitle,
                    promoDiscountPercent = promoDiscount,
                    promoCode = promoCode,
                    googleMapsLink = googleLink,
                    latitude = lat,
                    longitude = lng,
                    initialRating = rating,
                    initialReviewComment = review,
                    photoBase64 = photo,
                    onSuccess = { newId ->
                        showAddHuecaSheet = false
                        currentTab = HuequitasTab.MAPA
                        viewModel.selectHueca(newId)
                    }
                )
            },
            onDismiss = {
                viewModel.clearAddHuecaError()
                showAddHuecaSheet = false
            }
        )
    }

    if (detailItem != null && viewModel != null) {
        HuecaDetailSheet(
            item = detailItem,
            currentUserId = viewModel.currentUserId,
            reviewsState = reviewsState,
            isSubmitting = isSubmitting,
            errorMessage = detailError,
            isOnline = isOnline,
            onClearError = { viewModel.clearDetailError() },
            onToggleFavorite = {
                viewModel.toggleFavorite(detailItem.hueca.id, detailItem.isFavorite)
            },
            onSubmitReview = { rating, comment, photo, _, onDone ->
                viewModel.addReview(detailItem.hueca.id, rating, comment, photo, onDone)
            },
            onUpdatePromo = { promoActive, promoTitle, discountPercent, promoCode, onDone ->
                viewModel.updateHuecaPromo(
                    huecaId = detailItem.hueca.id,
                    promoActive = promoActive,
                    promoTitle = promoTitle,
                    promoDiscountPercent = discountPercent,
                    promoCode = promoCode,
                    onSuccess = onDone
                )
            },
            onDeleteHueca = {
                val id = detailItem.hueca.id
                viewModel.deleteHueca(id) {
                    detailHuecaId = null
                    viewModel.selectHueca(null)
                }
            },
            onDeleteReview = { reviewId ->
                viewModel.deleteReview(detailItem.hueca.id, reviewId)
            },
            onDismiss = {
                viewModel.clearDetailError()
                detailHuecaId = null
            }
        )
    }
}

@Composable
private fun TabIcon(tab: HuequitasTab, selected: Boolean, promoBadgeCount: Int = 0) {
    val icon = when (tab) {
        HuequitasTab.MAPA -> if (selected) Icons.Filled.Explore else Icons.Outlined.Explore
        HuequitasTab.CERCANAS -> if (selected) Icons.Filled.NearMe else Icons.Outlined.NearMe
        HuequitasTab.PROMOS -> if (selected) Icons.Filled.LocalOffer else Icons.Outlined.LocalOffer
        HuequitasTab.GUARDADAS -> if (selected) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder
    }
    if (promoBadgeCount > 0) {
        BadgedBox(
            badge = {
                Badge {
                    Text(if (promoBadgeCount > 99) "99+" else promoBadgeCount.toString())
                }
            }
        ) {
            Icon(imageVector = icon, contentDescription = tab.label)
        }
    } else {
        Icon(imageVector = icon, contentDescription = tab.label)
    }
}

@Composable
private fun NearbyPromoAlertBanner(
    promoItem: HuecaWithDistance,
    onOpenPromo: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hueca = promoItem.hueca
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary),
        shadowElevation = 6.dp,
        modifier = modifier
            .fillMaxWidth()
            .clickable { onOpenPromo() }
            .testTag("nearby_promo_banner")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = MaterialTheme.colorScheme.secondary,
                shape = RoundedCornerShape(10.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.LocalOffer,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = hueca.promoBadgeText,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSecondary
                    )
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Promo cerca en ${hueca.name} (${GeoUtils.formatDistance(promoItem.distanceKm)})",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = hueca.promoTitle.ifBlank { "Descuento en combo activo" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                hueca.cleanPromoCode?.let { code ->
                    Spacer(modifier = Modifier.height(6.dp))
                    PromoCodeInfoPill(
                        code = code,
                        modifier = Modifier.testTag("banner_promo_code_${hueca.id}")
                    )
                }
            }
            IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Cerrar aviso",
                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        }
    }
}

@Composable
private fun MapExplorerTab(
    huecasState: UiState<List<HuecaWithDistance>>,
    filters: FilterState,
    userLocation: com.example.util.GeoPoint?,
    isSignedIn: Boolean,
    selectedPreviewItem: HuecaWithDistance?,
    topNearbyPromo: HuecaWithDistance?,
    externalPromoCount: Int,
    isOnline: Boolean = true,
    isListenerPermissionGranted: Boolean,
    onSearchChange: (String) -> Unit,
    onToggleCuisine: (com.example.data.CuisineType) -> Unit,
    onTogglePrice: (com.example.data.PriceRange) -> Unit,
    onToggle24h: (Boolean) -> Unit,
    onTogglePromo: (Boolean) -> Unit,
    onOpenFullFilters: () -> Unit,
    onSelectHueca: (HuecaWithDistance) -> Unit,
    onDismissPreview: () -> Unit,
    onDismissPromoBanner: (String) -> Unit,
    onOpenPromosRadar: () -> Unit,
    onOpenDetails: (HuecaWithDistance) -> Unit,
    onToggleFavorite: (HuecaWithDistance) -> Unit,
    onRequestCenterGps: () -> Unit,
    onAddFirstHueca: () -> Unit,
    onRequestSignIn: () -> Unit
) {
    val huecas = (huecasState as? UiState.Success)?.data ?: emptyList()
    val hasEmptyPrompt = huecasState is UiState.Success &&
        huecas.isEmpty() &&
        filters.activeFilterCount == 0 &&
        filters.searchQuery.isBlank()
    val bottomOverlayPad = when {
        selectedPreviewItem != null -> 224.dp
        huecas.isNotEmpty() -> 186.dp
        hasEmptyPrompt -> 182.dp
        else -> 16.dp
    }

    Box(modifier = Modifier.fillMaxSize()) {
        InteractiveHuecasMap(
            huecas = huecas,
            selectedHuecaId = selectedPreviewItem?.hueca?.id,
            userLocation = userLocation,
            bottomOverlayPadding = bottomOverlayPad,
            onSelectHueca = onSelectHueca,
            onRequestCenterLocation = onRequestCenterGps,
            onMapBackgroundTap = onDismissPreview
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            UrbanSearchAndFilterBar(
                filters = filters,
                onSearchChange = onSearchChange,
                onToggleCuisine = onToggleCuisine,
                onTogglePrice = onTogglePrice,
                onToggle24h = onToggle24h,
                onTogglePromo = onTogglePromo,
                onOpenFullFilters = onOpenFullFilters
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                    shape = CircleShape,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Text(
                        text = when {
                            !isOnline -> "Sin conexión a internet"
                            !isSignedIn -> "Mapa activo • Modo explorador"
                            huecasState is UiState.Loading -> "Cargando huequitas..."
                            huecasState is UiState.Error -> "Sin acceso al catálogo en este momento"
                            else -> "${huecas.size} huequitas en el mapa"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }

                Surface(
                    onClick = onOpenPromosRadar,
                    color = if (isListenerPermissionGranted) {
                        MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.94f)
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.94f)
                    },
                    shape = CircleShape,
                    border = BorderStroke(
                        1.dp,
                        if (isListenerPermissionGranted) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary
                    ),
                    modifier = Modifier.testTag("map_radar_promos_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.LocalOffer,
                            contentDescription = null,
                            tint = if (isListenerPermissionGranted) {
                                MaterialTheme.colorScheme.onTertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            },
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = when {
                                !isOnline -> "Sin red"
                                externalPromoCount > 0 -> "$externalPromoCount promos"
                                else -> "Promos"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isListenerPermissionGranted) {
                                MaterialTheme.colorScheme.onTertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            }
                        )
                    }
                }
            }

            if (topNearbyPromo != null && selectedPreviewItem == null) {
                Spacer(modifier = Modifier.height(8.dp))
                NearbyPromoAlertBanner(
                    promoItem = topNearbyPromo,
                    onOpenPromo = { onOpenDetails(topNearbyPromo) },
                    onDismiss = { onDismissPromoBanner(topNearbyPromo.hueca.id) }
                )
            }
        }

        if (huecasState is UiState.Success && huecas.isEmpty() && filters.activeFilterCount == 0 && filters.searchQuery.isBlank()) {
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shadowElevation = 8.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 86.dp)
                    .widthIn(max = 460.dp)
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_empty_huecas),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(14.dp))
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isSignedIn) "Aún no hay huequitas aquí" else "Explora y guarda tus huecas",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = if (isSignedIn) {
                                "¡Estrena el mapa registrando tu rincón favorito!"
                            } else {
                                "Conecta Google para cargar las huecas de la comunidad y subir fotos."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Button(
                        onClick = if (isSignedIn) onAddFirstHueca else onRequestSignIn,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag(
                            if (isSignedIn) "map_add_first_button" else "map_guest_sign_in_button"
                        )
                    ) {
                        Text(if (isSignedIn) "Agregar" else "Conectar")
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = huecas.isNotEmpty() && selectedPreviewItem == null,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 82.dp)
                .widthIn(max = 720.dp)
        ) {
            UberNearbyPeekStrip(
                huecas = huecas,
                onSelectHueca = onSelectHueca
            )
        }

        AnimatedVisibility(
            visible = selectedPreviewItem != null,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 14.dp)
                .padding(bottom = 14.dp)
                .widthIn(max = 560.dp)
        ) {
            selectedPreviewItem?.let { item ->
                HuecaMapPreviewCard(
                    item = item,
                    onDismiss = onDismissPreview,
                    onOpenDetails = { onOpenDetails(item) },
                    onToggleFavorite = { onToggleFavorite(item) }
                )
            }
        }
    }
}

@Composable
private fun NearbyHuecasTab(
    huecasState: UiState<List<HuecaWithDistance>>,
    filters: FilterState,
    isSignedIn: Boolean,
    hasLocationPermission: Boolean,
    topNearbyPromo: HuecaWithDistance?,
    onRequestLocation: () -> Unit,
    onSearchChange: (String) -> Unit,
    onToggleCuisine: (com.example.data.CuisineType) -> Unit,
    onTogglePrice: (com.example.data.PriceRange) -> Unit,
    onToggle24h: (Boolean) -> Unit,
    onTogglePromo: (Boolean) -> Unit,
    onOpenFullFilters: () -> Unit,
    onClearFilters: () -> Unit,
    onDismissPromoBanner: (String) -> Unit,
    onOpenDetails: (HuecaWithDistance) -> Unit,
    onToggleFavorite: (HuecaWithDistance) -> Unit,
    onAddFirstHueca: () -> Unit,
    onRequestSignIn: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "Huecas cercanas",
            style = MaterialTheme.typography.headlineMedium
        )
        Text(
            text = "Ordenadas por distancia para comer rico a cualquier hora",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (!isSignedIn) {
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Inicia sesión con Google para ver y compartir huequitas cercanas.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = onRequestSignIn,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("nearby_guest_sign_in_button")
                    ) {
                        Text("Conectar")
                    }
                }
            }
        }

        if (!hasLocationPermission) {
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.MyLocation,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Activa tu ubicación para calcular distancias exactas.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onRequestLocation) {
                        Text("Activar")
                    }
                }
            }
        }

        if (topNearbyPromo != null) {
            Spacer(modifier = Modifier.height(10.dp))
            NearbyPromoAlertBanner(
                promoItem = topNearbyPromo,
                onOpenPromo = { onOpenDetails(topNearbyPromo) },
                onDismiss = { onDismissPromoBanner(topNearbyPromo.hueca.id) }
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
        UrbanSearchAndFilterBar(
            filters = filters,
            onSearchChange = onSearchChange,
            onToggleCuisine = onToggleCuisine,
            onTogglePrice = onTogglePrice,
            onToggle24h = onToggle24h,
            onTogglePromo = onTogglePromo,
            onOpenFullFilters = onOpenFullFilters
        )
        Spacer(modifier = Modifier.height(10.dp))

        when (huecasState) {
            is UiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            is UiState.Error -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "No pudimos cargar las huequitas cercanas. Verifica tu conexión e intenta nuevamente.",
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            }
            is UiState.Success -> {
                if (huecasState.data.isEmpty()) {
                    EmptyHuecasState(
                        hasActiveFilters = filters.activeFilterCount > 0 || filters.searchQuery.isNotBlank(),
                        onClearFilters = onClearFilters,
                        onAddHueca = onAddFirstHueca
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 96.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        items(huecasState.data, key = { it.hueca.id }) { item ->
                            HuecaListCard(
                                item = item,
                                onClick = { onOpenDetails(item) },
                                onToggleFavorite = { onToggleFavorite(item) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FavoritesAndProfileTab(
    huecasState: UiState<List<HuecaWithDistance>>,
    isSignedIn: Boolean,
    userDisplayName: String,
    userEmail: String,
    promoAlertsEnabled: Boolean,
    isDeletingAccount: Boolean,
    configuredGithubRepo: String,
    isCheckingUpdate: Boolean,
    updateStatusText: String?,
    onSaveGithubRepo: (String) -> Unit,
    onCheckGithubUpdate: () -> Unit,
    onTogglePromoAlerts: (Boolean) -> Unit,
    onOpenDetails: (HuecaWithDistance) -> Unit,
    onToggleFavorite: (HuecaWithDistance) -> Unit,
    onSignIn: () -> Unit,
    onSignOut: () -> Unit,
    onDeleteAccount: () -> Unit
) {
    val favorites = (huecasState as? UiState.Success)?.data?.filter { it.isFavorite } ?: emptyList()
    var showDeleteAccountDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 10.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = userDisplayName.firstOrNull()?.uppercase() ?: "H",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = userDisplayName,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = if (isSignedIn && userEmail.isNotBlank()) {
                                    userEmail
                                } else {
                                    "Conecta Google para sincronizar favoritas"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (isSignedIn) {
                            OutlinedButton(
                                onClick = onSignOut,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.testTag("sign_out_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Logout,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Salir")
                            }
                        } else {
                            Button(
                                onClick = onSignIn,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.testTag("profile_sign_in_button")
                            ) {
                                Text("Conectar")
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.NotificationsActive,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "Push de promos y códigos cercanos",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "Alertas push de descuentos y cupones a menos de 5 km",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = promoAlertsEnabled,
                            onCheckedChange = onTogglePromoAlerts,
                            modifier = Modifier.testTag("switch_promo_alerts")
                        )
                    }

                    if (isSignedIn) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(
                                onClick = { showDeleteAccountDialog = true },
                                enabled = !isDeletingAccount,
                                colors = ButtonDefaults.textButtonColors(
                                    contentColor = MaterialTheme.colorScheme.error
                                ),
                                modifier = Modifier.testTag("delete_account_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.DeleteForever,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Eliminar cuenta y datos")
                            }
                        }
                    }
                }
            }
        }

        item {
            GitHubUpdatesCard(
                currentVersionName = BuildConfig.VERSION_NAME,
                currentVersionCode = BuildConfig.VERSION_CODE,
                configuredRepo = configuredGithubRepo,
                isChecking = isCheckingUpdate,
                statusText = updateStatusText,
                onSaveRepo = onSaveGithubRepo,
                onCheckNow = onCheckGithubUpdate
            )
        }

        item {
            Text(
                text = "Tus huecas guardadas (${favorites.size})",
                style = MaterialTheme.typography.headlineSmall
            )
        }

        if (favorites.isEmpty()) {
            item {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_empty_huecas),
                        contentDescription = "Sin guardadas aún",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .widthIn(max = 320.dp)
                            .fillMaxWidth()
                            .height(160.dp)
                            .clip(RoundedCornerShape(20.dp))
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = if (isSignedIn) "Guarda tus huecas imperdibles" else "Conecta Google para ver tus favoritas",
                        style = MaterialTheme.typography.titleLarge,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Toca el corazón en cualquier restaurante del mapa o de Cercanas para tenerlo siempre a mano.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            items(favorites, key = { it.hueca.id }) { item ->
                HuecaListCard(
                    item = item,
                    onClick = { onOpenDetails(item) },
                    onToggleFavorite = { onToggleFavorite(item) }
                )
            }
        }
    }

    if (showDeleteAccountDialog) {
        AlertDialog(
            onDismissRequest = { if (!isDeletingAccount) showDeleteAccountDialog = false },
            title = { Text("¿Eliminar cuenta y datos?") },
            text = {
                Text(
                    "Esta acción eliminará de forma permanente tu cuenta vinculada de Google en Huequitas, tu lista de huecas guardadas y el historial local de promos detectadas."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteAccountDialog = false
                        onDeleteAccount()
                    },
                    enabled = !isDeletingAccount,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_delete_account_button")
                ) {
                    Text("Eliminar definitivamente")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteAccountDialog = false },
                    enabled = !isDeletingAccount
                ) {
                    Text("Cancelar")
                }
            }
        )
    }
}

@Composable
private fun EmptyHuecasState(
    hasActiveFilters: Boolean,
    onClearFilters: () -> Unit,
    onAddHueca: () -> Unit
) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .widthIn(max = 340.dp)
                .padding(16.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_empty_huecas),
                contentDescription = "Ilustración de búsqueda de huequitas",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .clip(RoundedCornerShape(22.dp))
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = if (hasActiveFilters) {
                    "Ninguna hueca coincide con tus filtros"
                } else {
                    "¡Tu ciudad espera por sus huequitas!"
                },
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (hasActiveFilters) {
                    "Prueba quitando algún filtro de precio, cocina o distancia."
                } else {
                    "Registra ese puesto secreto o restaurante callejero con su foto y reseña."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = if (hasActiveFilters) onClearFilters else onAddHueca,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.height(48.dp)
            ) {
                Text(if (hasActiveFilters) "Limpiar filtros" else "Registrar primera hueca")
            }
        }
    }
}
