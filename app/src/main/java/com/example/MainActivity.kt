package com.example

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Handyman
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Handyman
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.privileged.PrivilegeTier
import com.example.data.security.SecurityHardeningManager
import com.example.data.update.UpdateCheckResult
import com.example.ui.command.AppMainTab
import com.example.ui.command.CommandCenterScreen
import com.example.ui.command.CommandViewModel
import com.example.ui.command.DailySubTab
import com.example.ui.command.LabSubTab
import com.example.ui.daily.DailyFieldHubScreen
import com.example.ui.daily.DailyFieldViewModel
import com.example.ui.lab.SystemLabHubScreen
import com.example.ui.lab.SystemLabViewModel
import com.example.ui.light.LightMode
import com.example.ui.light.LightViewModel
import com.example.ui.security.SecurityCenterScreen
import com.example.ui.sensors.SensorsViewModel
import com.example.ui.system.SystemViewModel
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.LightMultitoolTheme
import com.example.ui.theme.LocalInstrumentColors
import com.example.ui.tools.ToolsViewModel
import com.example.ui.update.UpdateViewModel
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable
sealed interface AppRoute {
    @Serializable
    data object Command : AppRoute

    @Serializable
    data object DailyField : AppRoute

    @Serializable
    data object SystemLab : AppRoute

    @Serializable
    data object Security : AppRoute
}

private data class NavItem(
    val route: AppRoute,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
)

class MainActivity : FragmentActivity() {
    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.Transparent.toArgb()),
            navigationBarStyle = SystemBarStyle.dark(Color.Transparent.toArgb())
        )
        setContent {
            val windowSizeClass = calculateWindowSizeClass(this)
            val commandViewModel: CommandViewModel = viewModel()
            val commandState by commandViewModel.uiState.collectAsStateWithLifecycle()

            LaunchedEffect(commandState.themeMode) {
                val style = if (commandState.themeMode == AppThemeMode.ANODIZED_LIGHT) {
                    SystemBarStyle.light(Color.Transparent.toArgb(), Color.Transparent.toArgb())
                } else {
                    SystemBarStyle.dark(Color.Transparent.toArgb())
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }

            LaunchedEffect(commandState.flagSecureEnabled) {
                if (commandState.flagSecureEnabled) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }

            LightMultitoolTheme(themeMode = commandState.themeMode) {
                if (commandState.isAppLocked) {
                    BiometricLockGate(
                        activity = this@MainActivity,
                        onUnlocked = commandViewModel::unlockApp
                    )
                } else {
                    LightMultitoolApp(
                        widthSizeClass = windowSizeClass.widthSizeClass,
                        commandViewModel = commandViewModel
                    )
                }
            }
        }
    }
}

@Composable
private fun BiometricLockGate(
    activity: FragmentActivity,
    onUnlocked: () -> Unit
) {
    val securityManager = remember(activity) { SecurityHardeningManager(activity) }
    val title = stringResource(R.string.lock_screen_title)
    val subtitle = stringResource(R.string.lock_screen_subtitle)
    var errorText by remember { mutableStateOf<String?>(null) }

    fun triggerPrompt() {
        errorText = null
        securityManager.promptBiometric(
            activity = activity,
            title = title,
            subtitle = subtitle,
            onSuccess = onUnlocked,
            onError = { err -> errorText = err }
        )
    }

    LaunchedEffect(Unit) {
        triggerPrompt()
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier.widthIn(max = 360.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(48.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                errorText?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center
                    )
                }
                Button(
                    onClick = { triggerPrompt() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("unlock_app_button")
                ) {
                    Text(stringResource(R.string.lock_screen_button))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LightMultitoolApp(
    widthSizeClass: WindowWidthSizeClass,
    commandViewModel: CommandViewModel
) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    val lightViewModel: LightViewModel = viewModel()
    val sensorsViewModel: SensorsViewModel = viewModel()
    val toolsViewModel: ToolsViewModel = viewModel()
    val systemViewModel: SystemViewModel = viewModel()
    val dailyFieldViewModel: DailyFieldViewModel = viewModel()
    val systemLabViewModel: SystemLabViewModel = viewModel()
    val updateViewModel: UpdateViewModel = viewModel()

    val commandState by commandViewModel.uiState.collectAsStateWithLifecycle()
    val lightState by lightViewModel.uiState.collectAsStateWithLifecycle()
    val systemState by systemViewModel.uiState.collectAsStateWithLifecycle()
    val labState by systemLabViewModel.uiState.collectAsStateWithLifecycle()
    val updateState by updateViewModel.uiState.collectAsStateWithLifecycle()

    var selectedDailySubTab by rememberSaveable { mutableStateOf(DailySubTab.LIGHT) }
    var selectedLabSubTab by rememberSaveable { mutableStateOf(LabSubTab.TELEMETRY) }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        updateViewModel.refreshNotificationPermission()
    }

    LaunchedEffect(Unit) {
        systemLabViewModel.attachPrivilegeManager(commandViewModel.privilegeManager)
        systemViewModel.startMonitoring()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !updateState.hasNotificationPermission) {
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val items = remember {
        listOf(
            NavItem(
                route = AppRoute.Command,
                labelRes = R.string.nav_command,
                selectedIcon = Icons.Filled.Dashboard,
                unselectedIcon = Icons.Outlined.Dashboard,
                tag = "nav_command"
            ),
            NavItem(
                route = AppRoute.DailyField,
                labelRes = R.string.nav_daily_field,
                selectedIcon = Icons.Filled.Handyman,
                unselectedIcon = Icons.Outlined.Handyman,
                tag = "nav_daily_field"
            ),
            NavItem(
                route = AppRoute.SystemLab,
                labelRes = R.string.nav_system_lab,
                selectedIcon = Icons.Filled.Memory,
                unselectedIcon = Icons.Outlined.Memory,
                tag = "nav_system_lab"
            ),
            NavItem(
                route = AppRoute.Security,
                labelRes = R.string.nav_security,
                selectedIcon = Icons.Filled.Security,
                unselectedIcon = Icons.Outlined.Security,
                tag = "nav_security"
            )
        )
    }

    val useNavRail = widthSizeClass != WindowWidthSizeClass.Compact

    fun navigateTo(route: AppRoute) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val snappyTitle = stringResource(R.string.cmd_preset_snappy_title)
    val batteryTitle = stringResource(R.string.cmd_preset_battery_title)

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                actions = {
                    IconButton(
                        onClick = commandViewModel::cycleThemeMode,
                        modifier = Modifier.testTag("theme_toggle_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Palette,
                            contentDescription = stringResource(R.string.cd_toggle_theme)
                        )
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        bottomBar = {
            if (!useNavRail) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    items.forEach { item ->
                        val selected = currentDestination?.hasRoute(item.route::class) == true
                        NavigationBarItem(
                            selected = selected,
                            onClick = { navigateTo(item.route) },
                            icon = {
                                Icon(
                                    imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                    contentDescription = stringResource(item.labelRes)
                                )
                            },
                            label = {
                                Text(
                                    text = stringResource(item.labelRes),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            modifier = Modifier.testTag(item.tag)
                        )
                    }
                }
            }
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { innerPadding ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (useNavRail) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    Spacer(Modifier.weight(1f))
                    items.forEach { item ->
                        val selected = currentDestination?.hasRoute(item.route::class) == true
                        NavigationRailItem(
                            selected = selected,
                            onClick = { navigateTo(item.route) },
                            icon = {
                                Icon(
                                    imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                    contentDescription = stringResource(item.labelRes)
                                )
                            },
                            label = {
                                Text(
                                    text = stringResource(item.labelRes),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            modifier = Modifier.testTag(item.tag)
                        )
                    }
                    Spacer(Modifier.weight(1f))
                }
            }

            Column(modifier = Modifier.fillMaxSize()) {
                val availableUpdate = updateState.availableUpdate
                AnimatedVisibility(
                    visible = availableUpdate != null && !updateState.bannerDismissed
                ) {
                    if (availableUpdate != null) {
                        UpdateAvailableBanner(
                            update = availableUpdate,
                            installedVersion = updateState.installedVersion,
                            onDownload = {
                                val targetUrl = availableUpdate.apkDownloadUrl ?: availableUpdate.releaseUrl
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl)))
                            },
                            onDismiss = updateViewModel::dismissBanner
                        )
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    NavHost(
                        navController = navController,
                        startDestination = AppRoute.Command
                    ) {
                        composable<AppRoute.Command> {
                            CommandCenterScreen(
                                state = commandState,
                                allTools = commandViewModel.allTools,
                                battery = systemState.battery,
                                display = systemState.display,
                                device = systemState.device,
                                network = labState.network,
                                isTorchActive = lightState.mode == LightMode.TORCH && lightState.isMasterActive,
                                onSearchChange = commandViewModel::updateSearchQuery,
                                onOpenTool = { tool ->
                                    tool.dailySubTab?.let { selectedDailySubTab = it }
                                    tool.labSubTab?.let { selectedLabSubTab = it }
                                    when (tool.tab) {
                                        AppMainTab.COMMAND -> navigateTo(AppRoute.Command)
                                        AppMainTab.DAILY_FIELD -> navigateTo(AppRoute.DailyField)
                                        AppMainTab.SYSTEM_LAB -> navigateTo(AppRoute.SystemLab)
                                        AppMainTab.SECURITY -> navigateTo(AppRoute.Security)
                                    }
                                },
                                onToggleTorch = {
                                    if (lightState.mode != LightMode.TORCH) {
                                        lightViewModel.selectMode(LightMode.TORCH)
                                    }
                                    lightViewModel.toggleMasterPower()
                                },
                                onOpenCleanLink = {
                                    selectedDailySubTab = DailySubTab.PRIVACY_CRYPTO
                                    navigateTo(AppRoute.DailyField)
                                },
                                onOpenOledTest = {
                                    selectedLabSubTab = LabSubTab.HARDWARE_NET
                                    navigateTo(AppRoute.SystemLab)
                                },
                                onApplySnappy = {
                                    commandViewModel.applySnappyPreset { res ->
                                        scope.launch { snackbarHostState.showSnackbar(res.output) }
                                    }
                                },
                                onDryRunSnappy = {
                                    commandViewModel.previewDryRun(
                                        title = snappyTitle,
                                        command = "settings put global window_animation_scale 0.75 && " +
                                            "settings put global transition_animation_scale 0.75 && " +
                                            "settings put global animator_duration_scale 0.75"
                                    )
                                },
                                onApplyBattery = {
                                    commandViewModel.applyBatteryPreset { res ->
                                        scope.launch { snackbarHostState.showSnackbar(res.output) }
                                    }
                                },
                                onDryRunBattery = {
                                    commandViewModel.previewDryRun(
                                        title = batteryTitle,
                                        command = "settings put global low_power 1 || cmd power set-mode 1"
                                    )
                                },
                                onSavePins = commandViewModel::setPinnedToolIds,
                                onPrivilegePillClick = {
                                    if (commandState.privilege.tier == PrivilegeTier.SHIZUKU_PERMISSION_REQUIRED) {
                                        commandViewModel.requestShizukuPermission()
                                    } else {
                                        selectedLabSubTab = LabSubTab.SHIZUKU_ROOT
                                        navigateTo(AppRoute.SystemLab)
                                    }
                                },
                                onRunDryRunCommand = { cmd ->
                                    commandViewModel.executeCustomShell(cmd) { res ->
                                        scope.launch { snackbarHostState.showSnackbar(res.output) }
                                    }
                                },
                                onDismissDryRun = commandViewModel::dismissDryRun
                            )
                        }

                        composable<AppRoute.DailyField> {
                            DailyFieldHubScreen(
                                selectedSubTab = selectedDailySubTab,
                                onSelectSubTab = { selectedDailySubTab = it },
                                lightViewModel = lightViewModel,
                                sensorsViewModel = sensorsViewModel,
                                toolsViewModel = toolsViewModel,
                                dailyFieldViewModel = dailyFieldViewModel,
                                onShowMessage = { msg ->
                                    scope.launch { snackbarHostState.showSnackbar(msg) }
                                }
                            )
                        }

                        composable<AppRoute.SystemLab> {
                            SystemLabHubScreen(
                                selectedSubTab = selectedLabSubTab,
                                onSelectSubTab = { selectedLabSubTab = it },
                                systemViewModel = systemViewModel,
                                labViewModel = systemLabViewModel,
                                updateState = updateState,
                                privilegeState = commandState.privilege,
                                demoMaskEnabled = commandState.demoMaskEnabled,
                                onCheckUpdate = { updateViewModel.checkForUpdates(silentIfUnavailable = false) },
                                onDownloadUpdate = { url ->
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                },
                                onRequestNotifPermission = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                },
                                onRefreshPrivilege = commandViewModel::refreshPrivilege,
                                onRequestShizuku = commandViewModel::requestShizukuPermission,
                                onPowerAction = { action ->
                                    commandViewModel.runPowerAction(action) { res ->
                                        scope.launch { snackbarHostState.showSnackbar(res.output) }
                                    }
                                },
                                onShowMessage = { msg ->
                                    scope.launch { snackbarHostState.showSnackbar(msg) }
                                }
                            )
                        }

                        composable<AppRoute.Security> {
                            SecurityCenterScreen(
                                state = commandState,
                                onSelectTheme = commandViewModel::setThemeMode,
                                onToggleBiometricLock = commandViewModel::setBiometricLockEnabled,
                                onLockNow = commandViewModel::lockNow,
                                onToggleDemoMask = commandViewModel::setDemoMaskEnabled,
                                onToggleFlagSecure = commandViewModel::setFlagSecureEnabled,
                                onShowMessage = { msg ->
                                    scope.launch { snackbarHostState.showSnackbar(msg) }
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    val popupUpdate = updateState.availableUpdate
    if (popupUpdate != null && !updateState.dialogDismissed) {
        UpdateAvailableDialog(
            update = popupUpdate,
            installedVersion = updateState.installedVersion,
            onDownload = {
                val targetUrl = popupUpdate.apkDownloadUrl ?: popupUpdate.releaseUrl
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl)))
                updateViewModel.dismissDialog()
            },
            onDismiss = updateViewModel::dismissDialog
        )
    }
}

@Composable
private fun UpdateAvailableBanner(
    update: UpdateCheckResult.UpdateAvailable,
    installedVersion: String,
    onDownload: () -> Unit,
    onDismiss: () -> Unit
) {
    val instrument = LocalInstrumentColors.current
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .testTag("update_available_banner"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(1.dp, instrument.photonAmber.copy(alpha = 0.7f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.SystemUpdate,
                    contentDescription = null,
                    tint = instrument.photonAmber,
                    modifier = Modifier.size(22.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.update_banner_title, update.latestVersion),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = stringResource(R.string.update_banner_current, installedVersion),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.update_action_dismiss))
                }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = onDownload,
                    modifier = Modifier.testTag("download_update_button")
                ) {
                    Text(stringResource(R.string.update_action_download))
                }
            }
        }
    }
}

@Composable
private fun UpdateAvailableDialog(
    update: UpdateCheckResult.UpdateAvailable,
    installedVersion: String,
    onDownload: () -> Unit,
    onDismiss: () -> Unit
) {
    val instrument = LocalInstrumentColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Filled.SystemUpdate,
                contentDescription = null,
                tint = instrument.photonAmber,
                modifier = Modifier.size(32.dp)
            )
        },
        title = {
            Text(
                text = stringResource(R.string.update_banner_title, update.latestVersion),
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.update_banner_current, installedVersion),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = update.releaseNotes.ifBlank {
                        stringResource(R.string.update_notif_body)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onDownload,
                modifier = Modifier.testTag("dialog_download_update_button")
            ) {
                Text(stringResource(R.string.update_action_download))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.update_action_dismiss))
            }
        }
    )
}
