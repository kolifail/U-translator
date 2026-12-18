package com.example.ui.navigation

import android.Manifest
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.core.UTranslateContainer
import com.example.floating.FloatingTranslatorService
import com.example.ui.UTranslateViewModel
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.PermissionsGuideScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.WorkspaceScreen
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable
object DashboardRoute

@Serializable
data class WorkspaceRoute(val initialTab: Int = 0)

@Serializable
object HistoryRoute

@Serializable
object SettingsRoute

@Serializable
object PermissionsRoute

private data class NavTab(
    val label: String,
    val icon: ImageVector,
    val route: Any,
    val testTag: String
)

@Composable
fun UTranslateRoot(
    container: UTranslateContainer,
    viewModel: UTranslateViewModel,
    requestedRouteAction: String?
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val floatingState by viewModel.floatingState.collectAsStateWithLifecycle()
    val permissionStatus by viewModel.permissionStatus.collectAsStateWithLifecycle()
    val offlineStatus by viewModel.offlineModelStatus.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val recentHistory by viewModel.recentHistory.collectAsStateWithLifecycle()
    val filteredHistory by viewModel.filteredHistory.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val historyFilter by viewModel.historyFilter.collectAsStateWithLifecycle()
    val manualState by viewModel.manualState.collectAsStateWithLifecycle()
    val imageState by viewModel.imageState.collectAsStateWithLifecycle()
    val ttsState by viewModel.ttsPlaybackState.collectAsStateWithLifecycle()
    val isUrduTtsAvailable by viewModel.isUrduTtsAvailable.collectAsStateWithLifecycle()
    val ttsStatusMessage by viewModel.ttsStatusMessage.collectAsStateWithLifecycle()

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshSystemStatus()
    }

    val mediaProjectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { res ->
        if (res.resultCode == android.app.Activity.RESULT_OK && res.data != null) {
            if (!floatingState.isServiceRunning) {
                if (container.permissionManager.canDrawOverlays()) {
                    FloatingTranslatorService.start(context)
                }
            }
            val serviceIntent = Intent(context, FloatingTranslatorService::class.java).apply {
                action = FloatingTranslatorService.ACTION_MEDIA_PROJECTION_RESULT
                putExtra(FloatingTranslatorService.EXTRA_RESULT_CODE, res.resultCode)
                putExtra(FloatingTranslatorService.EXTRA_RESULT_DATA, res.data)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(serviceIntent)
            } else {
                context.startService(serviceIntent)
            }
        }
        viewModel.refreshSystemStatus()
    }

    LaunchedEffect(requestedRouteAction) {
        when (requestedRouteAction) {
            com.example.MainActivity.ROUTE_ACTION_IMAGE -> navController.navigate(WorkspaceRoute(initialTab = 0))
            com.example.MainActivity.ROUTE_ACTION_HISTORY -> navController.navigate(HistoryRoute)
            com.example.MainActivity.ROUTE_ACTION_SETTINGS -> navController.navigate(SettingsRoute)
        }
    }

    val tabs = remember {
        listOf(
            NavTab("Home", Icons.Filled.Dashboard, DashboardRoute, "nav_home"),
            NavTab("Translate", Icons.Filled.Translate, WorkspaceRoute(0), "nav_translate"),
            NavTab("History", Icons.Filled.History, HistoryRoute, "nav_history"),
            NavTab("Settings", Icons.Filled.Settings, SettingsRoute, "nav_settings"),
            NavTab("Setup", Icons.Filled.Security, PermissionsRoute, "nav_setup")
        )
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDest = navBackStackEntry?.destination

    fun navigateTopLevel(route: Any) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun handleStartFloating() {
        val started = viewModel.toggleFloatingService()
        if (!started) {
            scope.launch {
                snackbarHostState.showSnackbar("Enable 'Display over other apps' first.")
            }
            navigateTopLevel(PermissionsRoute)
        }
    }

    fun handleStartFloatingAction(action: String) {
        val started = viewModel.startFloatingWithAction(action)
        if (!started) {
            scope.launch {
                snackbarHostState.showSnackbar("Enable 'Display over other apps' first.")
            }
            navigateTopLevel(PermissionsRoute)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar {
                        tabs.forEach { tab ->
                            val selected = when (tab.route) {
                                is DashboardRoute -> currentDest?.hasRoute<DashboardRoute>() == true
                                is WorkspaceRoute -> currentDest?.hasRoute<WorkspaceRoute>() == true
                                is HistoryRoute -> currentDest?.hasRoute<HistoryRoute>() == true
                                is SettingsRoute -> currentDest?.hasRoute<SettingsRoute>() == true
                                is PermissionsRoute -> currentDest?.hasRoute<PermissionsRoute>() == true
                                else -> false
                            }
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTopLevel(tab.route) },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag(tab.testTag)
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
                if (useRail) {
                    NavigationRail {
                        tabs.forEach { tab ->
                            val selected = when (tab.route) {
                                is DashboardRoute -> currentDest?.hasRoute<DashboardRoute>() == true
                                is WorkspaceRoute -> currentDest?.hasRoute<WorkspaceRoute>() == true
                                is HistoryRoute -> currentDest?.hasRoute<HistoryRoute>() == true
                                is SettingsRoute -> currentDest?.hasRoute<SettingsRoute>() == true
                                is PermissionsRoute -> currentDest?.hasRoute<PermissionsRoute>() == true
                                else -> false
                            }
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopLevel(tab.route) },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = DashboardRoute,
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 840.dp)
                    ) {
                        composable<DashboardRoute> {
                            DashboardScreen(
                                prefs = prefs,
                                floatingState = floatingState,
                                permissionStatus = permissionStatus,
                                offlineModelStatus = offlineStatus,
                                isOnline = isOnline,
                                recentHistory = recentHistory,
                                onToggleFloatingService = ::handleStartFloating,
                                onStartFloatingMode = ::handleStartFloatingAction,
                                onOpenWorkspaceImage = { navController.navigate(WorkspaceRoute(initialTab = 0)) },
                                onOpenWorkspaceManual = { navController.navigate(WorkspaceRoute(initialTab = 1)) },
                                onOpenHistory = { navigateTopLevel(HistoryRoute) },
                                onOpenSettings = { navigateTopLevel(SettingsRoute) },
                                onOpenPermissions = { navigateTopLevel(PermissionsRoute) },
                                onToggleMangaMode = viewModel::updateMangaManhwaMode
                            )
                        }

                        composable<WorkspaceRoute> { entry ->
                            val route = entry.toRoute<WorkspaceRoute>()
                            WorkspaceScreen(
                                initialTab = route.initialTab,
                                prefs = prefs,
                                manualState = manualState,
                                imageState = imageState,
                                ttsState = ttsState,
                                isUrduTtsAvailable = isUrduTtsAvailable,
                                ttsStatusMessage = ttsStatusMessage,
                                onTranslateManual = viewModel::translateManualText,
                                onImagePicked = viewModel::translatePickedImage,
                                onSelectImageBlock = viewModel::selectImageBlock,
                                onStepImageBlock = viewModel::stepImageBlock,
                                onToggleImageOriginal = viewModel::toggleImageOriginal,
                                onToggleImageTranslation = viewModel::toggleImageTranslation,
                                onCopyUrdu = { text ->
                                    viewModel.copyToClipboard(text)
                                    Toast.makeText(context, "Copied Urdu translation", Toast.LENGTH_SHORT).show()
                                },
                                onSpeakUrdu = viewModel::speakUrdu,
                                onRepeatSpeech = viewModel::repeatSpeech,
                                onStopSpeech = viewModel::stopSpeech
                            )
                        }

                        composable<HistoryRoute> {
                            HistoryScreen(
                                prefs = prefs,
                                items = filteredHistory,
                                searchQuery = searchQuery,
                                activeFilter = historyFilter,
                                onSearchChange = viewModel::setSearchQuery,
                                onFilterChange = viewModel::setHistoryFilter,
                                onToggleFavorite = viewModel::toggleFavorite,
                                onCopyUrdu = { text ->
                                    viewModel.copyToClipboard(text)
                                    Toast.makeText(context, "Copied Urdu translation", Toast.LENGTH_SHORT).show()
                                },
                                onSpeakUrdu = viewModel::speakUrdu,
                                onDeleteItem = viewModel::deleteHistoryItem,
                                onClearAll = viewModel::clearHistory
                            )
                        }

                        composable<SettingsRoute> {
                            SettingsScreen(
                                prefs = prefs,
                                offlineModelStatus = offlineStatus,
                                isOnline = isOnline,
                                isUrduTtsAvailable = isUrduTtsAvailable,
                                ttsStatusMessage = ttsStatusMessage,
                                viewModel = viewModel,
                                onOpenPermissions = { navigateTopLevel(PermissionsRoute) },
                                onOpenTtsSettings = {
                                    runCatching {
                                        context.startActivity(container.ttsManager.createTtsSettingsIntent())
                                    }.onFailure {
                                        Toast.makeText(context, "Open device Settings → Accessibility → Text-to-Speech", Toast.LENGTH_LONG).show()
                                    }
                                }
                            )
                        }

                        composable<PermissionsRoute> {
                            PermissionsGuideScreen(
                                status = permissionStatus,
                                onRequestOverlay = {
                                    context.startActivity(container.permissionManager.createOverlayPermissionIntent())
                                },
                                onRequestNotification = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        viewModel.refreshSystemStatus()
                                    }
                                },
                                onRequestScreenCapture = {
                                    if (!container.permissionManager.canDrawOverlays()) {
                                        Toast.makeText(context, "Please allow Display over other apps first.", Toast.LENGTH_SHORT).show()
                                    } else {
                                        if (!floatingState.isServiceRunning) {
                                            FloatingTranslatorService.start(context)
                                        }
                                        mediaProjectionLauncher.launch(
                                            container.screenCaptureManager.createScreenCaptureIntent()
                                        )
                                    }
                                },
                                onInstallTtsVoice = {
                                    runCatching {
                                        context.startActivity(container.ttsManager.createInstallVoiceIntent())
                                    }.onFailure {
                                        runCatching {
                                            context.startActivity(container.ttsManager.createTtsSettingsIntent())
                                        }
                                    }
                                },
                                onOpenAppSettings = {
                                    context.startActivity(container.permissionManager.createAppDetailsIntent())
                                },
                                onRefreshStatus = viewModel::refreshSystemStatus
                            )
                        }
                    }
                }
            }
        }
    }
}
