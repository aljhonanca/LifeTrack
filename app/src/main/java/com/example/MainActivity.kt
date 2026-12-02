package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.local.LifeTrackDatabase
import com.example.data.local.PreferencesManager
import com.example.data.local.ThemeMode
import com.example.data.remote.CircleMember
import com.example.data.remote.LifeTrackRepository
import com.example.ui.screens.ActivityScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.BrowserScreen
import com.example.ui.screens.CircleScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LockScreen
import com.example.ui.screens.MapScreen
import com.example.ui.screens.MemberHistoryScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.theme.LifeTrackTheme
import com.example.ui.viewmodel.LifeTrackViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

private enum class MainDestination(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME("Home", Icons.Filled.Home, Icons.Outlined.Home),
    MAP("Map", Icons.Filled.Map, Icons.Outlined.Map),
    CIRCLE("Circle", Icons.Filled.Groups, Icons.Outlined.Groups),
    ACTIVITY("Activity", Icons.Filled.History, Icons.Outlined.History),
    PROFILE("Profile", Icons.Filled.Person, Icons.Outlined.Person)
}

class MainActivity : FragmentActivity() {

    private var deepLinkCodeState by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleDeepLinkIntent(intent)

        setContent {
            LifeTrackRoot(
                pendingDeepLinkCode = deepLinkCodeState,
                onClearDeepLinkCode = { deepLinkCodeState = null }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleDeepLinkIntent(intent)
    }

    private fun handleDeepLinkIntent(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme == "lifetrack" && data.host == "join") {
            val code = data.getQueryParameter("code")?.trim()?.uppercase()
            if (!code.isNullOrBlank()) {
                deepLinkCodeState = code
            }
        }
    }
}

@Composable
private fun LifeTrackRoot(
    pendingDeepLinkCode: String?,
    onClearDeepLinkCode: () -> Unit
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val prefs = remember { PreferencesManager(appContext) }
    val db = remember { LifeTrackDatabase.getInstance(appContext) }
    val settings by prefs.settingsFlow.collectAsStateWithLifecycle(initialValue = com.example.data.local.UserSettings())

    val isDark = when (settings.themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose {
            Firebase.auth.removeAuthStateListener(listener)
        }
    }

    LifeTrackTheme(darkTheme = isDark) {
        val uid = currentUser?.uid
        if (uid == null) {
            AuthScreen(onAuthSuccess = {})
        } else {
            key(uid) {
                val viewModel: LifeTrackViewModel = viewModel(
                    key = uid,
                    factory = viewModelFactory {
                        initializer {
                            LifeTrackViewModel(
                                repository = LifeTrackRepository(
                                    db = com.google.firebase.firestore.FirebaseFirestore.getInstance(
                                        appContext.getString(R.string.firestore_database_id)
                                    ),
                                    localDb = db,
                                    prefs = prefs
                                ),
                                prefs = prefs,
                                currentUserId = uid,
                                appContext = appContext
                            )
                        }
                    }
                )
                AuthenticatedShell(
                    viewModel = viewModel,
                    pendingDeepLinkCode = pendingDeepLinkCode,
                    onClearDeepLinkCode = onClearDeepLinkCode
                )
            }
        }
    }
}

@Composable
private fun AuthenticatedShell(
    viewModel: LifeTrackViewModel,
    pendingDeepLinkCode: String?,
    onClearDeepLinkCode: () -> Unit
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    val lockRequired = settings.biometricLockEnabled || settings.pinHash.isNotBlank()
    var sessionUnlocked by rememberSaveable { mutableStateOf(false) }

    var currentTab by rememberSaveable { mutableStateOf(MainDestination.HOME) }
    var selectedMemberForHistory by remember { mutableStateOf<CircleMember?>(null) }
    var browserUrl by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(pendingDeepLinkCode) {
        if (!pendingDeepLinkCode.isNullOrBlank()) {
            selectedMemberForHistory = null
            browserUrl = null
            currentTab = MainDestination.CIRCLE
        }
    }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    if (lockRequired && !sessionUnlocked) {
        LockScreen(
            biometricEnabled = settings.biometricLockEnabled,
            pinHash = settings.pinHash,
            pinSalt = settings.pinSalt,
            onUnlocked = { sessionUnlocked = true }
        )
        return
    }

    when {
        selectedMemberForHistory != null -> {
            MemberHistoryScreen(
                member = selectedMemberForHistory!!,
                viewModel = viewModel,
                onBack = { selectedMemberForHistory = null }
            )
        }
        browserUrl != null -> {
            BrowserScreen(
                viewModel = viewModel,
                initialUrl = browserUrl!!,
                onBack = { browserUrl = null }
            )
        }
        else -> {
            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    NavigationBar(windowInsets = WindowInsets.navigationBars) {
                        MainDestination.entries.forEach { dest ->
                            val selected = currentTab == dest
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = dest },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label) },
                                modifier = Modifier.testTag("nav_${dest.name.lowercase()}")
                            )
                        }
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    when (currentTab) {
                        MainDestination.HOME -> HomeScreen(
                            viewModel = viewModel,
                            onNavigateToMap = { currentTab = MainDestination.MAP },
                            onNavigateToCircle = { currentTab = MainDestination.CIRCLE },
                            onNavigateToActivity = { currentTab = MainDestination.ACTIVITY }
                        )
                        MainDestination.MAP -> MapScreen(
                            viewModel = viewModel,
                            onOpenMemberHistory = { member -> selectedMemberForHistory = member }
                        )
                        MainDestination.CIRCLE -> CircleScreen(
                            viewModel = viewModel,
                            pendingDeepLinkCode = pendingDeepLinkCode,
                            onClearDeepLinkCode = onClearDeepLinkCode,
                            onOpenMemberHistory = { member -> selectedMemberForHistory = member }
                        )
                        MainDestination.ACTIVITY -> ActivityScreen(
                            viewModel = viewModel,
                            onOpenBrowser = { url -> browserUrl = url }
                        )
                        MainDestination.PROFILE -> ProfileScreen(viewModel = viewModel)
                    }
                }
            }
        }
    }
}
