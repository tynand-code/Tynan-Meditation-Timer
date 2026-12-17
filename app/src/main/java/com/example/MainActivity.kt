package com.example

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.SelfImprovement
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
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
import com.example.auth.signOutUser
import com.example.data.LocalPrefsStore
import com.example.data.MeditationRepository
import com.example.data.ThemeMode
import com.example.data.UserProfile
import com.example.dnd.DoNotDisturbController
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ChimesScreen
import com.example.ui.screens.StreaksScreen
import com.example.ui.screens.TimerScreen
import com.example.ui.theme.StillbellTheme
import com.example.viewmodel.DataUiState
import com.example.viewmodel.StillbellViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            StillbellRoot()
        }
    }
}

private enum class StillbellTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
) {
    TIMER(
        labelRes = R.string.nav_timer,
        selectedIcon = Icons.Rounded.SelfImprovement,
        unselectedIcon = Icons.Outlined.SelfImprovement,
        tag = "nav_tab_timer"
    ),
    CHIMES(
        labelRes = R.string.nav_chimes,
        selectedIcon = Icons.Rounded.NotificationsActive,
        unselectedIcon = Icons.Outlined.NotificationsActive,
        tag = "nav_tab_chimes"
    ),
    STREAKS(
        labelRes = R.string.nav_streaks,
        selectedIcon = Icons.Rounded.LocalFireDepartment,
        unselectedIcon = Icons.Outlined.LocalFireDepartment,
        tag = "nav_tab_streaks"
    )
}

@Composable
private fun StillbellRoot() {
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
        StillbellTheme(themeMode = ThemeMode.DARK) {
            AuthScreen(
                onAuthSuccess = { currentUser = Firebase.auth.currentUser }
            )
        }
    } else {
        val uid = user.uid
        key(uid) {
            AuthenticatedStillbellApp(
                currentUserId = uid,
                displayName = user.displayName,
                userEmail = user.email,
                onSignedOut = { currentUser = null }
            )
        }
    }
}

@Composable
private fun AuthenticatedStillbellApp(
    currentUserId: String,
    displayName: String?,
    userEmail: String?,
    onSignedOut: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: StillbellViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                StillbellViewModel(
                    appContext = app.applicationContext,
                    repository = MeditationRepository(db),
                    localPrefsStore = LocalPrefsStore(app.applicationContext),
                    dndController = DoNotDisturbController(app.applicationContext),
                    currentUserId = currentUserId,
                    displayName = displayName
                )
            }
        }
    )

    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val sessionsState by viewModel.sessionsState.collectAsStateWithLifecycle()
    val streakSummary by viewModel.streakSummary.collectAsStateWithLifecycle()
    val timerState by viewModel.timerState.collectAsStateWithLifecycle()
    val selectedMinutes by viewModel.selectedMinutes.collectAsStateWithLifecycle()
    val dndAccessGranted by viewModel.dndAccessGranted.collectAsStateWithLifecycle()
    val ytMusicLaunched by viewModel.ytMusicLaunchedForNextSession.collectAsStateWithLifecycle()
    val completedBanner by viewModel.completedBanner.collectAsStateWithLifecycle()
    val nextChimeMillis by viewModel.nextChimeEpochMillis.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    val profile = (profileState as? DataUiState.Success)?.data
        ?: UserProfile(userId = currentUserId, displayName = displayName)

    var activeTab by rememberSaveable { mutableStateOf(StillbellTab.TIMER) }
    val snackbarHostState = remember { SnackbarHostState() }

    // Pending action after runtime notification permission check on Android 13+
    var pendingStartAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        pendingStartAction?.invoke()
        pendingStartAction = null
    }

    fun ensureNotificationPermissionThen(action: () -> Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                pendingStartAction = action
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
        }
        action()
    }

    // Refresh Do Not Disturb access status whenever returning from Android Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshDndAccessStatus()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Keep screen awake during active meditation when user preference is enabled
    val shouldKeepAwake = timerState.isSessionActive && profile.keepScreenOn
    DisposableEffect(shouldKeepAwake) {
        val window = (context as? Activity)?.window
        if (shouldKeepAwake) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    // Back navigation from secondary tabs returns to Timer tab first
    BackHandler(enabled = activeTab != StillbellTab.TIMER) {
        activeTab = StillbellTab.TIMER
    }

    StillbellTheme(themeMode = profile.resolvedThemeMode()) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavigationRail = maxWidth >= 600.dp

            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                bottomBar = {
                    if (!useNavigationRail) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 0.dp,
                            windowInsets = WindowInsets.navigationBars
                        ) {
                            StillbellTab.entries.forEach { tab ->
                                val selected = activeTab == tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { activeTab = tab },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = stringResource(tab.labelRes)
                                        )
                                    },
                                    label = { Text(text = stringResource(tab.labelRes)) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    modifier = Modifier.testTag(tab.tag)
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useNavigationRail) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars)
                        ) {
                            StillbellTab.entries.forEach { tab ->
                                val selected = activeTab == tab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { activeTab = tab },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = stringResource(tab.labelRes)
                                        )
                                    },
                                    label = { Text(text = stringResource(tab.labelRes)) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    modifier = Modifier.testTag(tab.tag)
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f)) {
                        when (activeTab) {
                            StillbellTab.TIMER -> TimerScreen(
                                profile = profile,
                                streakSummary = streakSummary,
                                selectedMinutes = selectedMinutes,
                                timerState = timerState,
                                dndAccessGranted = dndAccessGranted,
                                ytMusicLaunchedForSession = ytMusicLaunched,
                                completedEvent = completedBanner,
                                onSelectDuration = viewModel::selectDuration,
                                onToggleAutoDnd = viewModel::setAutoDoNotDisturb,
                                onToggleKeepScreenOn = viewModel::setKeepScreenOn,
                                onToggleAutoPauseMusic = viewModel::setAutoPauseExternalAudio,
                                onOpenDndSettings = { viewModel.openDndSettings(context) },
                                onLaunchYouTubeMusic = { url -> viewModel.launchYouTubeMusic(context, url) },
                                onAddYouTubeMusicLink = viewModel::addYouTubeMusicLink,
                                onRemoveYouTubeMusicLink = viewModel::removeYouTubeMusicLink,
                                onPreviewBowl = viewModel::previewSingingBowl,
                                onRequestBeginSession = { useDnd ->
                                    ensureNotificationPermissionThen {
                                        viewModel.startMeditation(useDnd = useDnd)
                                    }
                                },
                                onPauseSession = viewModel::pauseMeditation,
                                onResumeSession = viewModel::resumeMeditation,
                                onStopSession = viewModel::stopMeditationEarly,
                                onDismissCompleted = viewModel::dismissCompletedBanner
                            )

                            StillbellTab.CHIMES -> ChimesScreen(
                                config = profile.toChimeConfig(),
                                nextChimeEpochMillis = nextChimeMillis,
                                onUpdateConfig = { updated ->
                                    if (updated.enabled && !profile.chimeEnabled) {
                                        ensureNotificationPermissionThen {
                                            viewModel.updateChimeSchedule(updated)
                                        }
                                    } else {
                                        viewModel.updateChimeSchedule(updated)
                                    }
                                },
                                onPreviewChime = viewModel::previewDaytimeChime
                            )

                            StillbellTab.STREAKS -> StreaksScreen(
                                profile = profile,
                                userEmail = userEmail,
                                streakSummary = streakSummary,
                                sessionsState = sessionsState,
                                onSelectTheme = viewModel::setThemeMode,
                                onDeleteSession = viewModel::deleteSession,
                                onSignOut = {
                                    signOutUser(
                                        credentialManager = credentialManager,
                                        scope = scope,
                                        onSignOutComplete = onSignedOut
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
