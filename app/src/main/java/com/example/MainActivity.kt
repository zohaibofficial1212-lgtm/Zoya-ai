package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.ai.configureAppCheck
import com.example.auth.BiometricHelper
import com.example.auth.attemptAutoSignIn
import com.example.auth.authStateFlow
import com.example.data.model.UiState
import com.example.data.repository.ZoyaFirestoreRepository
import com.example.service.ZoyaFloatingService
import com.example.ui.screens.AutomationScreen
import com.example.ui.screens.BiometricLockScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.GestureScannerScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.MemoryScreen
import com.example.ui.screens.PermissionsPrivacyScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.VisionScreen
import com.example.ui.screens.VoiceAssistantScreen
import com.example.ui.screens.WelcomeAuthScreen
import com.example.ui.state.ZoyaTab
import com.example.ui.theme.ZoyaTheme
import com.example.ui.viewmodel.ZoyaViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : FragmentActivity() {

    private val requestedOverlayRoute = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // CRITICAL: Configure App Check with launch intent BEFORE setContent or ViewModels
        configureAppCheck(this, intent)
        requestedOverlayRoute.value = intent?.getStringExtra(ZoyaFloatingService.EXTRA_ZOYA_ROUTE)

        enableEdgeToEdge()
        setContent {
            ZoyaRootApp(
                activity = this,
                overlayRoute = requestedOverlayRoute.value,
                onOverlayRouteConsumed = { requestedOverlayRoute.value = null }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        requestedOverlayRoute.value = intent.getStringExtra(ZoyaFloatingService.EXTRA_ZOYA_ROUTE)
    }
}

@Composable
private fun ZoyaRootApp(
    activity: FragmentActivity,
    overlayRoute: String?,
    onOverlayRouteConsumed: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }
    val currentUser by Firebase.auth.authStateFlow().collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

    LaunchedEffect(Unit) {
        if (Firebase.auth.currentUser == null) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = {},
                onUnauthenticated = {},
                scope = scope
            )
        }
    }

    val user = currentUser
    if (user == null) {
        ZoyaTheme(darkTheme = true) {
            Surface(modifier = Modifier.fillMaxSize()) {
                WelcomeAuthScreen(onAuthSuccess = {})
            }
        }
    } else {
        key(user.uid) {
            val viewModel: ZoyaViewModel = viewModel(
                key = user.uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY])
                        val dbId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(dbId)
                        ZoyaViewModel(
                            appContext = app,
                            repository = ZoyaFirestoreRepository(db),
                            currentUserId = user.uid,
                            displayName = user.displayName ?: "Commander"
                        )
                    }
                }
            )
            AuthenticatedZoyaShell(
                activity = activity,
                viewModel = viewModel,
                overlayRoute = overlayRoute,
                onOverlayRouteConsumed = onOverlayRouteConsumed
            )
        }
    }
}

@Composable
private fun AuthenticatedZoyaShell(
    activity: FragmentActivity,
    viewModel: ZoyaViewModel,
    overlayRoute: String?,
    onOverlayRouteConsumed: () -> Unit
) {
    val profileState by viewModel.userProfileState.collectAsStateWithLifecycle()
    val toastBanner by viewModel.toastBanner.collectAsStateWithLifecycle()
    val pendingConfirmation by viewModel.pendingConfirmation.collectAsStateWithLifecycle()

    val profile = (profileState as? UiState.Success)?.data
    val darkTheme = profile?.darkThemeEnabled ?: true
    val biometricRequired = profile?.biometricLockEnabled ?: false

    var unlocked by remember { mutableStateOf(false) }
    var bioError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(biometricRequired) {
        if (!biometricRequired) unlocked = true
    }

    ZoyaTheme(darkTheme = darkTheme) {
        if (biometricRequired && !unlocked && BiometricHelper.isBiometricAvailable(activity)) {
            BiometricLockScreen(
                errorText = bioError,
                onUnlockClick = {
                    BiometricHelper.authenticate(
                        activity = activity,
                        onSuccess = {
                            bioError = null
                            unlocked = true
                        },
                        onError = { msg -> bioError = msg }
                    )
                }
            )
            return@ZoyaTheme
        }

        var currentTab by remember { mutableStateOf(ZoyaTab.DASHBOARD) }
        val snackbarHostState = remember { SnackbarHostState() }

        LaunchedEffect(overlayRoute) {
            when (overlayRoute) {
                "voice" -> {
                    currentTab = ZoyaTab.VOICE
                    onOverlayRouteConsumed()
                }
                "vision" -> {
                    currentTab = ZoyaTab.VISION
                    onOverlayRouteConsumed()
                }
                "dashboard" -> {
                    currentTab = ZoyaTab.DASHBOARD
                    onOverlayRouteConsumed()
                }
            }
        }

        LaunchedEffect(toastBanner) {
            val msg = toastBanner
            if (!msg.isNullOrBlank()) {
                snackbarHostState.showSnackbar(msg)
                viewModel.clearBanner()
            }
        }

        if (currentTab != ZoyaTab.DASHBOARD) {
            BackHandler { currentTab = ZoyaTab.DASHBOARD }
        }

        val isExpandedScreen = LocalConfiguration.current.screenWidthDp >= 700

        pendingConfirmation?.let { pending ->
            AlertDialog(
                onDismissRequest = { viewModel.cancelPendingAction() },
                title = { Text("Confirm Sensitive Action") },
                text = { Text(pending.description) },
                confirmButton = {
                    Button(onClick = { viewModel.confirmPendingAction() }) {
                        Text("Confirm")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { viewModel.cancelPendingAction() }) {
                        Text("Cancel")
                    }
                }
            )
        }

        Scaffold(
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                if (!isExpandedScreen) {
                    NavigationBar(modifier = Modifier.navigationBarsPadding()) {
                        Row(
                            modifier = Modifier
                                .horizontalScroll(rememberScrollState())
                                .widthIn(min = 360.dp)
                        ) {
                            ZoyaTab.entries.forEach { tab ->
                                NavigationBarItem(
                                    selected = currentTab == tab,
                                    onClick = { currentTab = tab },
                                    icon = { Icon(tabIcon(tab), contentDescription = tab.title) },
                                    label = { Text(tab.title, maxLines = 1) },
                                    modifier = Modifier.widthIn(min = 68.dp)
                                )
                            }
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
                if (isExpandedScreen) {
                    NavigationRail {
                        ZoyaTab.entries.forEach { tab ->
                            NavigationRailItem(
                                selected = currentTab == tab,
                                onClick = { currentTab = tab },
                                icon = { Icon(tabIcon(tab), contentDescription = tab.title) },
                                label = { Text(tab.title) }
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    when (currentTab) {
                        ZoyaTab.DASHBOARD -> DashboardScreen(viewModel) { currentTab = it }
                        ZoyaTab.VOICE -> VoiceAssistantScreen(viewModel)
                        ZoyaTab.VISION -> VisionScreen(viewModel)
                        ZoyaTab.GESTURES -> GestureScannerScreen(viewModel) { currentTab = it }
                        ZoyaTab.AUTOMATION -> AutomationScreen(viewModel)
                        ZoyaTab.HISTORY -> HistoryScreen(viewModel) { currentTab = it }
                        ZoyaTab.MEMORY -> MemoryScreen(viewModel)
                        ZoyaTab.PRIVACY -> PermissionsPrivacyScreen(viewModel)
                        ZoyaTab.SETTINGS -> SettingsScreen(viewModel, onSignedOut = {})
                    }
                }
            }
        }
    }
}

private fun tabIcon(tab: ZoyaTab): ImageVector = when (tab) {
    ZoyaTab.DASHBOARD -> Icons.Default.Dashboard
    ZoyaTab.VOICE -> Icons.Default.GraphicEq
    ZoyaTab.VISION -> Icons.Default.CameraAlt
    ZoyaTab.GESTURES -> Icons.Default.PanTool
    ZoyaTab.AUTOMATION -> Icons.Default.Build
    ZoyaTab.HISTORY -> Icons.Default.History
    ZoyaTab.MEMORY -> Icons.Default.Memory
    ZoyaTab.PRIVACY -> Icons.Default.Security
    ZoyaTab.SETTINGS -> Icons.Default.Settings
}
