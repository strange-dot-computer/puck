package computer.strange.puck.ui

import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.hardware.Sensor
import android.hardware.SensorManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.DevicesFold
import androidx.compose.material.icons.rounded.Gesture
import androidx.compose.material.icons.rounded.KeyboardHide
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mouse
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.SwipeVertical
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import computer.strange.puck.R
import computer.strange.puck.data.PuckPreferences
import computer.strange.puck.domain.CursorStyle
import computer.strange.puck.domain.DragStripMode
import computer.strange.puck.domain.HoldDragMode
import computer.strange.puck.domain.PointerStyle
import computer.strange.puck.domain.TrackpadConfig
import computer.strange.puck.domain.TrackpadNotches
import computer.strange.puck.domain.TrackpadThemeCatalog
import computer.strange.puck.ui.theme.availableTrackpadThemes
import computer.strange.puck.ui.theme.resolveCursorColors
import computer.strange.puck.ui.theme.resolveTrackpadThemePalette
import computer.strange.puck.rotation.UpsideDownFeature
import computer.strange.puck.service.PuckServiceController
import computer.strange.puck.service.PuckServiceState
import computer.strange.puck.service.PuckTileService
import computer.strange.puck.service.ShizukuStatus
import computer.strange.puck.service.ShizukuUserServiceConnection
import computer.strange.puck.ui.theme.PuckTheme
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import rikka.shizuku.Shizuku

private enum class SettingsDetailPage(val title: String) {
    POINTER("Pointer"),
    APPEARANCE("Appearance"),
    SCROLL_AND_HOLD("Scroll & hold"),
    HANDLE_AND_GESTURES("Handle & gestures"),
    SHIZUKU("Shizuku integration"),
}

class MainActivity : ComponentActivity() {

    private lateinit var preferences: PuckPreferences
    private val privilegedConnection by lazy { ShizukuUserServiceConnection.get(this) }
    private var showingSettings by mutableStateOf(false)
    private var showingDesktop by mutableStateOf(false)

    private val shizukuPermissionListener =
        Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
            if (requestCode == SHIZUKU_PERMISSION_REQUEST_CODE) {
                refreshShizukuStatus()
                if (grantResult == PackageManager.PERMISSION_GRANTED) {
                    Toast.makeText(this, "Shizuku integration enabled", Toast.LENGTH_SHORT).show()
                }
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        preferences = PuckPreferences(this)
        showingSettings = intent?.getBooleanExtra(EXTRA_OPEN_SETTINGS, false) == true

        runCatching {
            Shizuku.addRequestPermissionResultListener(shizukuPermissionListener)
        }

        // Seed controller with persisted settings even before the AccessibilityService connects.
        val currentState = PuckServiceController.state.value
        val isFoldableHardware = getSystemService(SensorManager::class.java)
            ?.getDefaultSensor(Sensor.TYPE_HINGE_ANGLE) != null
        PuckServiceController.updateDesktopPadBetaEnabled(
            preferences.loadDesktopPadBetaEnabled(),
        )
        if (!currentState.serviceConnected) {
            PuckServiceController.updateConfig(preferences.loadConfig())
            PuckServiceController.updateAutoShowWhenUnfolded(
                preferences.loadAutoShowWhenUnfolded(),
            )
            PuckServiceController.updateHideOnLockScreen(
                preferences.loadHideOnLockScreen(),
            )
            PuckServiceController.updateHideWhenKeyboardOpen(
                preferences.loadHideWhenKeyboardOpen(),
            )
        }
        refreshShizukuStatus()
        lifecycleScope.launch {
            PuckServiceController.state
                .map { it.serviceConnected to it.config.shizukuEnabled }
                .distinctUntilChanged()
                .collect { (serviceConnected, enabled) ->
                    if (!serviceConnected) privilegedConnection.update(enabled)
                }
        }

        setContent {
            PuckTheme {
                val uiState by PuckServiceController.state.collectAsState()
                var shizukuBannerDismissed by remember {
                    mutableStateOf(preferences.loadShizukuBannerDismissed())
                }
                var showAccessibilityDialog by remember { mutableStateOf(false) }

                val requestAccessibilityEnable = {
                    if (uiState.serviceConnected) {
                        openAccessibilitySettings()
                    } else {
                        showAccessibilityDialog = true
                    }
                }

                LaunchedEffect(uiState.serviceConnected) {
                    if (uiState.serviceConnected) {
                        showAccessibilityDialog = false
                    }
                }

                LaunchedEffect(uiState.desktopPadBetaEnabled) {
                    if (!uiState.desktopPadBetaEnabled) {
                        showingDesktop = false
                    }
                }

                if (showAccessibilityDialog) {
                    AlertDialog(
                        onDismissRequest = { showAccessibilityDialog = false },
                        icon = {
                            Icon(
                                imageVector = Icons.Rounded.AccessibilityNew,
                                contentDescription = null,
                            )
                        },
                        title = { Text("Enable Puck in Accessibility") },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = "Please turn on Puck Trackpad in Accessibility settings. This lets Puck draw the trackpad and cursor over other apps, and tap, scroll, or navigate for you.",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                Text(
                                    text = "If Puck is greyed out on a sideloaded install, open Puck in App info, tap the top-right menu, and choose Allow restricted settings.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        },
                        confirmButton = {
                            Button(
                                onClick = {
                                    showAccessibilityDialog = false
                                    openAccessibilitySettings()
                                },
                            ) {
                                Text("Open settings")
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { showAccessibilityDialog = false }) {
                                Text("Not now")
                            }
                        },
                    )
                }

                if (showingDesktop) {
                    DesktopTrackpadScreen(
                        state = uiState,
                        window = window,
                        onExit = { showingDesktop = false },
                        onEnable = requestAccessibilityEnable,
                    )
                } else AnimatedContent(
                    targetState = showingSettings,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "rootDestination",
                ) { inSettings ->
                    if (!inSettings) {
                        LandingPlaygroundScreen(
                            state = uiState,
                            onOpenSettings = { showingSettings = true },
                            onOpenDesktop = { showingDesktop = true },
                            onToggleOverlay = { visible ->
                                PuckServiceController.setOverlayVisible(visible)
                            },
                            onOpenAccessibilitySettings = requestAccessibilityEnable,
                        )
                    } else {
                        PuckSettingsApp(
                            state = uiState,
                            isFoldableHardware = uiState.isFoldableDevice || isFoldableHardware,
                            shizukuBannerDismissed = shizukuBannerDismissed,
                            onBackToLanding = { showingSettings = false },
                            onDismissShizukuBanner = {
                                shizukuBannerDismissed = true
                                preferences.saveShizukuBannerDismissed(true)
                            },
                            onOpenAccessibilitySettings = requestAccessibilityEnable,
                            onOpenDeveloperOptions = ::openDeveloperOptions,
                            onOpenShizukuApp = ::openShizukuApp,
                            onRequestShizukuPermission = ::requestShizukuPermission,
                            onRequestQuickSettingsTile = ::requestAddQuickSettingsTile,
                            onToggleOverlay = { visible ->
                                PuckServiceController.setOverlayVisible(visible)
                            },
                            onSelectDisplay = { displayId ->
                                PuckServiceController.selectTargetDisplay(displayId)
                            },
                            onResetBounds = {
                                PuckServiceController.resetOverlayBounds()
                            },
                            onConfigChange = { updated ->
                                val resolved = if (updated.pointerStyle != uiState.config.pointerStyle) {
                                    // Persist current style first, then load the newly selected style's own saved profile.
                                    preferences.saveConfig(uiState.config)
                                    preferences.loadConfigForStyle(updated.pointerStyle)
                                } else {
                                    updated
                                }
                                preferences.saveConfig(resolved)
                                PuckServiceController.updateConfig(resolved)
                            },
                            onDesktopPadBetaChange = { enabled ->
                                preferences.saveDesktopPadBetaEnabled(enabled)
                                PuckServiceController.updateDesktopPadBetaEnabled(enabled)
                            },
                            onAutoShowUnfoldedChange = { enabled ->
                                preferences.saveAutoShowWhenUnfolded(enabled)
                                PuckServiceController.updateAutoShowWhenUnfolded(enabled)
                            },
                            onHideOnLockScreenChange = { enabled ->
                                preferences.saveHideOnLockScreen(enabled)
                                PuckServiceController.updateHideOnLockScreen(enabled)
                            },
                            onHideWhenKeyboardOpenChange = { enabled ->
                                preferences.saveHideWhenKeyboardOpen(enabled)
                                PuckServiceController.updateHideWhenKeyboardOpen(enabled)
                            },
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(EXTRA_OPEN_SETTINGS, false)) {
            showingDesktop = false
            showingSettings = true
        }
    }

    override fun onResume() {
        super.onResume()
        val state = PuckServiceController.state.value
        if (state.serviceConnected) refreshShizukuStatus()
        else privilegedConnection.update(state.config.shizukuEnabled)
    }

    override fun onDestroy() {
        runCatching {
            Shizuku.removeRequestPermissionResultListener(shizukuPermissionListener)
        }
        if (!PuckServiceController.state.value.serviceConnected) {
            privilegedConnection.update(enabled = false)
        }
        super.onDestroy()
    }

    private fun refreshShizukuStatus() = privilegedConnection.refresh()

    private fun openDeveloperOptions() {
        val devIntent = Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { startActivity(devIntent) }.onFailure {
            startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    private fun openShizukuApp() {
        val launchIntent = packageManager.getLaunchIntentForPackage(ShizukuUserServiceConnection.SHIZUKU_PACKAGE)
        if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(launchIntent)
        } else {
            val playIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("market://details?id=${ShizukuUserServiceConnection.SHIZUKU_PACKAGE}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { startActivity(playIntent) }.onFailure {
                startActivity(
                    Intent(
                        Intent.ACTION_VIEW,
                        Uri.parse("https://shizuku.rikka.app/download/"),
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }
    }

    private fun requestShizukuPermission() {
        if (!Shizuku.pingBinder()) {
            openShizukuApp()
            return
        }
        if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
            refreshShizukuStatus()
            return
        }
        Shizuku.requestPermission(SHIZUKU_PERMISSION_REQUEST_CODE)
    }

    private fun openAccessibilitySettings() {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startActivity(intent)
    }

    private fun requestAddQuickSettingsTile() {
        val statusBarManager = getSystemService(StatusBarManager::class.java) ?: return
        val component = ComponentName(this, PuckTileService::class.java)
        val icon = Icon.createWithResource(this, R.drawable.ic_tile_trackpad)
        statusBarManager.requestAddTileService(
            component,
            getString(R.string.tile_label),
            icon,
            mainExecutor,
        ) { result ->
            val message = when (result) {
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> "Trackpad tile added to Quick Settings"
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> "Trackpad tile is already in Quick Settings"
                else -> "You can also add the Trackpad tile from Quick Settings edit"
            }
            Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
        }
    }

    companion object {
        const val EXTRA_OPEN_SETTINGS = "open_settings"
        private const val SHIZUKU_PERMISSION_REQUEST_CODE = 1001
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PuckSettingsApp(
    state: PuckServiceState,
    isFoldableHardware: Boolean,
    shizukuBannerDismissed: Boolean,
    onBackToLanding: () -> Unit,
    onDismissShizukuBanner: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenDeveloperOptions: () -> Unit,
    onOpenShizukuApp: () -> Unit,
    onRequestShizukuPermission: () -> Unit,
    onRequestQuickSettingsTile: () -> Unit,
    onToggleOverlay: (Boolean) -> Unit,
    onSelectDisplay: (Int) -> Unit,
    onResetBounds: () -> Unit,
    onConfigChange: (TrackpadConfig) -> Unit,
    onDesktopPadBetaChange: (Boolean) -> Unit,
    onAutoShowUnfoldedChange: (Boolean) -> Unit,
    onHideOnLockScreenChange: (Boolean) -> Unit,
    onHideWhenKeyboardOpenChange: (Boolean) -> Unit,
) {
    val isTwoPane = LocalConfiguration.current.screenWidthDp >= 600
    var selectedDetail by remember { mutableStateOf(SettingsDetailPage.POINTER) }
    var appearanceSubPage by remember { mutableStateOf(AppearanceSubPage.HUB) }
    var showingDetailOnCompact by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    val openDetail: (SettingsDetailPage) -> Unit = { page ->
        selectedDetail = page
        appearanceSubPage = AppearanceSubPage.HUB
        if (!isTwoPane) {
            showingDetailOnCompact = true
        }
    }

    BackHandler {
        val inAppearanceSubPage = selectedDetail == SettingsDetailPage.APPEARANCE &&
            appearanceSubPage != AppearanceSubPage.HUB &&
            (isTwoPane || showingDetailOnCompact)
        if (inAppearanceSubPage) {
            appearanceSubPage = AppearanceSubPage.HUB
        } else if (!isTwoPane && showingDetailOnCompact) {
            showingDetailOnCompact = false
        } else {
            onBackToLanding()
        }
    }

    val handleResetBounds = {
        onResetBounds()
        coroutineScope.launch {
            snackbarHostState.showSnackbar("Trackpad moved back to its default spot")
        }
        Unit
    }

    if (isTwoPane) {
        // Android 16 Pixel Fold two-pane: two full-bleed tonal canvases split cleanly down the exact 50% crease.
        Box(modifier = Modifier.fillMaxSize()) {
            Row(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                ) {
                    HomeSettingsPage(
                        state = state,
                        isFoldableHardware = isFoldableHardware,
                        shizukuBannerDismissed = shizukuBannerDismissed,
                        selectedDetailInTwoPane = selectedDetail,
                        showTwoPaneHeader = true,
                        onBackToLanding = onBackToLanding,
                        onDismissShizukuBanner = onDismissShizukuBanner,
                        onOpenAccessibilitySettings = onOpenAccessibilitySettings,
                        onToggleOverlay = onToggleOverlay,
                        onSelectDisplay = onSelectDisplay,
                        onSelectDetail = openDetail,
                        onDesktopPadBetaChange = onDesktopPadBetaChange,
                        onAutoShowUnfoldedChange = onAutoShowUnfoldedChange,
                        onHideOnLockScreenChange = onHideOnLockScreenChange,
                        onHideWhenKeyboardOpenChange = onHideWhenKeyboardOpenChange,
                        onResetBounds = handleResetBounds,
                        onRequestQuickSettingsTile = onRequestQuickSettingsTile,
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.surfaceContainer),
                ) {
                    AnimatedContent(
                        targetState = selectedDetail,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        modifier = Modifier.fillMaxSize(),
                        label = "twoPaneDetail",
                    ) { detail ->
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .statusBarsPadding(),
                        ) {
                            val showSubPageBack = detail == SettingsDetailPage.APPEARANCE &&
                                appearanceSubPage != AppearanceSubPage.HUB
                            val headerTitle = if (detail == SettingsDetailPage.APPEARANCE) {
                                appearanceSubPage.title
                            } else {
                                detail.title
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(
                                    start = if (showSubPageBack) 12.dp else 24.dp,
                                    end = 24.dp,
                                    top = if (showSubPageBack) 20.dp else 28.dp,
                                    bottom = 12.dp,
                                ),
                            ) {
                                if (showSubPageBack) {
                                    IconButton(
                                        onClick = { appearanceSubPage = AppearanceSubPage.HUB },
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                            contentDescription = "Back to Appearance",
                                            tint = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                }
                                Text(
                                    text = headerTitle,
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Normal,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            SettingsDetailContent(
                                detail = detail,
                                appearanceSubPage = appearanceSubPage,
                                state = state,
                                onSelectAppearanceSubPage = { appearanceSubPage = it },
                                onConfigChange = onConfigChange,
                                onOpenShizukuPage = { openDetail(SettingsDetailPage.SHIZUKU) },
                                onOpenDeveloperOptions = onOpenDeveloperOptions,
                                onOpenShizukuApp = onOpenShizukuApp,
                                onRequestShizukuPermission = onRequestShizukuPermission,
                                includeNavBarPadding = true,
                            )
                        }
                    }
                }
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding(),
            )
        }
    } else {
        val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
        val showCompactDetail = showingDetailOnCompact
        val topBarTitle = when {
            !showCompactDetail -> "Settings"
            selectedDetail == SettingsDetailPage.APPEARANCE -> appearanceSubPage.title
            else -> selectedDetail.title
        }

        Scaffold(
            modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                LargeTopAppBar(
                    title = { Text(topBarTitle) },
                    navigationIcon = {
                        IconButton(
                            onClick = {
                                if (showCompactDetail &&
                                    selectedDetail == SettingsDetailPage.APPEARANCE &&
                                    appearanceSubPage != AppearanceSubPage.HUB
                                ) {
                                    appearanceSubPage = AppearanceSubPage.HUB
                                } else if (showCompactDetail) {
                                    showingDetailOnCompact = false
                                } else {
                                    onBackToLanding()
                                }
                            },
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back",
                            )
                        }
                    },
                    colors = TopAppBarDefaults.largeTopAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ),
                    scrollBehavior = scrollBehavior,
                )
            },
        ) { innerPadding ->
            AnimatedContent(
                targetState = if (showingDetailOnCompact) selectedDetail else null,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                label = "compactSettingsPage",
            ) { detail ->
                if (detail == null) {
                    HomeSettingsPage(
                        state = state,
                        isFoldableHardware = isFoldableHardware,
                        shizukuBannerDismissed = shizukuBannerDismissed,
                        selectedDetailInTwoPane = null,
                        showTwoPaneHeader = false,
                        onBackToLanding = onBackToLanding,
                        onDismissShizukuBanner = onDismissShizukuBanner,
                        onOpenAccessibilitySettings = onOpenAccessibilitySettings,
                        onToggleOverlay = onToggleOverlay,
                        onSelectDisplay = onSelectDisplay,
                        onSelectDetail = openDetail,
                        onDesktopPadBetaChange = onDesktopPadBetaChange,
                        onAutoShowUnfoldedChange = onAutoShowUnfoldedChange,
                        onHideOnLockScreenChange = onHideOnLockScreenChange,
                        onHideWhenKeyboardOpenChange = onHideWhenKeyboardOpenChange,
                        onResetBounds = handleResetBounds,
                        onRequestQuickSettingsTile = onRequestQuickSettingsTile,
                    )
                } else {
                    SettingsDetailContent(
                        detail = detail,
                        appearanceSubPage = appearanceSubPage,
                        state = state,
                        onSelectAppearanceSubPage = { appearanceSubPage = it },
                        onConfigChange = onConfigChange,
                        onOpenShizukuPage = { openDetail(SettingsDetailPage.SHIZUKU) },
                        onOpenDeveloperOptions = onOpenDeveloperOptions,
                        onOpenShizukuApp = onOpenShizukuApp,
                        onRequestShizukuPermission = onRequestShizukuPermission,
                        includeNavBarPadding = false,
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsDetailContent(
    detail: SettingsDetailPage,
    appearanceSubPage: AppearanceSubPage,
    state: PuckServiceState,
    onSelectAppearanceSubPage: (AppearanceSubPage) -> Unit,
    onConfigChange: (TrackpadConfig) -> Unit,
    onOpenShizukuPage: () -> Unit,
    onOpenDeveloperOptions: () -> Unit,
    onOpenShizukuApp: () -> Unit,
    onRequestShizukuPermission: () -> Unit,
    includeNavBarPadding: Boolean,
) {
    when (detail) {
        SettingsDetailPage.POINTER -> PointerSettingsPage(
            config = state.config,
            onConfigChange = onConfigChange,
            includeNavBarPadding = includeNavBarPadding,
        )

        SettingsDetailPage.APPEARANCE -> AnimatedContent(
            targetState = appearanceSubPage,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "appearanceSubPage",
        ) { subPage ->
            when (subPage) {
                AppearanceSubPage.HUB -> AppearanceHubPage(
                    config = state.config,
                    includeNavBarPadding = includeNavBarPadding,
                    onOpenTrackpadTheme = { onSelectAppearanceSubPage(AppearanceSubPage.TRACKPAD) },
                    onOpenCursor = { onSelectAppearanceSubPage(AppearanceSubPage.CURSOR) },
                )

                AppearanceSubPage.TRACKPAD -> TrackpadThemeSettingsPage(
                    config = state.config,
                    onConfigChange = onConfigChange,
                    includeNavBarPadding = includeNavBarPadding,
                )

                AppearanceSubPage.CURSOR -> CursorAppearanceSettingsPage(
                    config = state.config,
                    onConfigChange = onConfigChange,
                    includeNavBarPadding = includeNavBarPadding,
                )
            }
        }

        SettingsDetailPage.SCROLL_AND_HOLD -> ScrollAndHoldSettingsPage(
            state = state,
            onConfigChange = onConfigChange,
            onOpenShizukuPage = onOpenShizukuPage,
            includeNavBarPadding = includeNavBarPadding,
        )

        SettingsDetailPage.HANDLE_AND_GESTURES -> HandleAndGesturesSettingsPage(
            config = state.config,
            onConfigChange = onConfigChange,
            includeNavBarPadding = includeNavBarPadding,
        )

        SettingsDetailPage.SHIZUKU -> ShizukuSettingsPage(
            state = state,
            onConfigChange = onConfigChange,
            onOpenDeveloperOptions = onOpenDeveloperOptions,
            onOpenShizukuApp = onOpenShizukuApp,
            onRequestShizukuPermission = onRequestShizukuPermission,
            includeNavBarPadding = includeNavBarPadding,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HomeSettingsPage(
    state: PuckServiceState,
    isFoldableHardware: Boolean,
    shizukuBannerDismissed: Boolean,
    selectedDetailInTwoPane: SettingsDetailPage?,
    showTwoPaneHeader: Boolean,
    onBackToLanding: () -> Unit,
    onDismissShizukuBanner: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onToggleOverlay: (Boolean) -> Unit,
    onSelectDisplay: (Int) -> Unit,
    onSelectDetail: (SettingsDetailPage) -> Unit,
    onDesktopPadBetaChange: (Boolean) -> Unit,
    onAutoShowUnfoldedChange: (Boolean) -> Unit,
    onHideOnLockScreenChange: (Boolean) -> Unit,
    onHideWhenKeyboardOpenChange: (Boolean) -> Unit,
    onResetBounds: () -> Unit,
    onRequestQuickSettingsTile: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val shizukuActive = state.shizukuStatus == ShizukuStatus.READY && state.config.shizukuEnabled

    val pointerSummary = if (state.config.pointerStyle == PointerStyle.SMOOTH) "Smooth" else "Trackball"
    val activeTheme = TrackpadThemeCatalog.resolveActive(
        themeId = state.config.themeId,
        catalog = availableTrackpadThemes(),
    )
    val appearanceSummary =
        "${activeTheme.name} · ${if (state.config.cursorStyle == CursorStyle.POINTER) "Pointer" else "Circle"}"
    val scrollSummary = if (shizukuActive) {
        val barLabel = if (state.config.dragStripMode == DragStripMode.LIVE_DRAG) "Side scroll" else "Slingshot"
        val holdLabel = if (state.config.holdDragMode == HoldDragMode.FINGER) "Touch hold" else "Mouse hold"
        "$barLabel · $holdLabel"
    } else {
        "Slingshot · Natural scroll ${if (state.config.naturalScrolling) "on" else "off"}"
    }
    val enabledHandleGestures = buildList {
        if (state.config.handleHomeGestureEnabled) add("Home")
        if (state.config.handleRecentsGestureEnabled) add("Multitasking")
        if (state.config.handleSwitchAppsGestureEnabled) add("Switch apps")
    }
    val handleSummary = if (enabledHandleGestures.isEmpty()) {
        "All handle gestures off"
    } else {
        enabledHandleGestures.joinToString(", ")
    }
    val shizukuSummary = when (state.shizukuStatus) {
        ShizukuStatus.READY -> if (state.config.shizukuEnabled) {
            "On · Side scroll & hold button active"
        } else {
            "Off · Tap to manage"
        }
        ShizukuStatus.NEEDS_PERMISSION -> "Running · Tap to grant access"
        ShizukuStatus.STOPPED -> "Installed · Tap to start"
        ShizukuStatus.NOT_INSTALLED -> "Optional · Unlock side scroll & hold button"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .let { if (showTwoPaneHeader) it.statusBarsPadding().navigationBarsPadding() else it }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (showTwoPaneHeader) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
            ) {
                IconButton(onClick = onBackToLanding) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back to playground",
                        tint = colors.onSurface,
                    )
                }
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Normal,
                    color = colors.onSurface,
                )
            }
        }

        // Primary Pixel master toggle pill (or Accessibility setup card)
        if (!state.serviceConnected) {
            Card(
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(
                    containerColor = colors.surfaceContainerLowest,
                ),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AccessibilityNew,
                            contentDescription = null,
                            tint = colors.primary,
                        )
                        Text(
                            text = "Enable Trackpad service",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Text(
                        text = "Puck uses Android Accessibility to show the floating trackpad and tap, scroll, or navigate for you.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                    Text(
                        text = "If Accessibility is greyed out on a sideloaded install, open Puck in App info, tap the top-right menu, and choose Allow restricted settings.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                    Button(
                        onClick = onOpenAccessibilitySettings,
                        shape = RoundedCornerShape(20.dp),
                    ) {
                        Text("Open Accessibility settings")
                    }
                }
            }
        } else {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp))
                    .clickable { onToggleOverlay(!state.overlayVisible) },
                shape = RoundedCornerShape(28.dp),
                color = colors.primaryContainer,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Use floating trackpad",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.onPrimaryContainer,
                            )
                            Text(
                                text = if (state.overlayVisible) "Active on screen" else "Off",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onPrimaryContainer.copy(alpha = 0.8f),
                            )
                        }
                        ExpressiveSwitch(
                            checked = state.overlayVisible,
                            onCheckedChange = onToggleOverlay,
                        )
                    }

                    if (state.displays.size > 1) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            state.displays.forEach { display ->
                                FilterChip(
                                    selected = display.displayId == state.targetDisplayId,
                                    onClick = { onSelectDisplay(display.displayId) },
                                    label = { Text(display.label) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = if (display.isExternal) {
                                                Icons.Rounded.DesktopWindows
                                            } else {
                                                Icons.Rounded.Smartphone
                                            },
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        // Compact single-row Pixel accent banner for optional Shizuku setup
        if (state.shizukuStatus != ShizukuStatus.READY && !shizukuBannerDismissed) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp))
                    .clickable { onSelectDetail(SettingsDetailPage.SHIZUKU) },
                shape = RoundedCornerShape(28.dp),
                color = colors.primary,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(colors.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = colors.onPrimaryContainer,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(1.dp),
                    ) {
                        Text(
                            text = "Best experience with Shizuku",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onPrimary,
                        )
                        Text(
                            text = when (state.shizukuStatus) {
                                ShizukuStatus.NEEDS_PERMISSION -> "Optional · Tap to finish granting access."
                                ShizukuStatus.STOPPED -> "Optional · Start Shizuku for side scroll & hold."
                                else -> "Optional · Unlock continuous scroll & hold button."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onPrimary.copy(alpha = 0.85f),
                        )
                    }
                    IconButton(
                        onClick = onDismissShizukuBanner,
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Dismiss",
                            tint = colors.onPrimary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }

        // Group 1: Trackpad sub-pages (colorful circular Pixel icon badges + pill selection)
        SettingsGroup {
            SettingsNavigationRow(
                icon = Icons.Rounded.Mouse,
                title = "Pointer",
                summary = pointerSummary,
                position = GroupPosition.FIRST,
                selected = selectedDetailInTwoPane == SettingsDetailPage.POINTER,
                showChevron = selectedDetailInTwoPane == null,
                badgeContainerColor = colors.primaryContainer,
                badgeIconColor = colors.onPrimaryContainer,
                onClick = { onSelectDetail(SettingsDetailPage.POINTER) },
            )
            SettingsNavigationRow(
                icon = Icons.Rounded.Palette,
                title = "Appearance",
                summary = appearanceSummary,
                position = GroupPosition.MIDDLE,
                selected = selectedDetailInTwoPane == SettingsDetailPage.APPEARANCE,
                showChevron = selectedDetailInTwoPane == null,
                badgeContainerColor = colors.tertiaryContainer,
                badgeIconColor = colors.onTertiaryContainer,
                onClick = { onSelectDetail(SettingsDetailPage.APPEARANCE) },
            )
            SettingsNavigationRow(
                icon = Icons.Rounded.SwipeVertical,
                title = "Scroll & hold",
                summary = scrollSummary,
                position = GroupPosition.MIDDLE,
                selected = selectedDetailInTwoPane == SettingsDetailPage.SCROLL_AND_HOLD,
                showChevron = selectedDetailInTwoPane == null,
                badgeContainerColor = colors.secondaryContainer,
                badgeIconColor = colors.onSecondaryContainer,
                onClick = { onSelectDetail(SettingsDetailPage.SCROLL_AND_HOLD) },
            )
            SettingsNavigationRow(
                icon = Icons.Rounded.Gesture,
                title = "Handle & gestures",
                summary = handleSummary,
                position = GroupPosition.LAST,
                selected = selectedDetailInTwoPane == SettingsDetailPage.HANDLE_AND_GESTURES,
                showChevron = selectedDetailInTwoPane == null,
                badgeContainerColor = colors.primaryContainer.copy(alpha = 0.78f),
                badgeIconColor = colors.onPrimaryContainer,
                onClick = { onSelectDetail(SettingsDetailPage.HANDLE_AND_GESTURES) },
            )
        }

        // Group 2: Display & behavior
        SettingsGroup {
            if (isFoldableHardware) {
                SettingsSwitchRow(
                    icon = Icons.Rounded.DevicesFold,
                    badgeContainerColor = colors.primaryContainer.copy(alpha = 0.72f),
                    badgeIconColor = colors.onPrimaryContainer,
                    title = "Auto-show when unfolded",
                    summary = "Open automatically when you unfold your phone.",
                    checked = state.autoShowWhenUnfolded,
                    position = GroupPosition.FIRST,
                    onCheckedChange = onAutoShowUnfoldedChange,
                )
            }
            SettingsSwitchRow(
                icon = Icons.Rounded.Lock,
                badgeContainerColor = colors.secondaryContainer.copy(alpha = 0.72f),
                badgeIconColor = colors.onSecondaryContainer,
                title = "Hide on lock screen",
                summary = "Hide the trackpad while your phone is locked.",
                checked = state.hideOnLockScreen,
                position = if (isFoldableHardware) GroupPosition.MIDDLE else GroupPosition.FIRST,
                onCheckedChange = onHideOnLockScreenChange,
            )
            SettingsSwitchRow(
                icon = Icons.Rounded.KeyboardHide,
                badgeContainerColor = colors.primaryContainer.copy(alpha = 0.72f),
                badgeIconColor = colors.onPrimaryContainer,
                title = "Hide when keyboard is open",
                summary = "Hide while typing and bring back when closed.",
                checked = state.hideWhenKeyboardOpen,
                position = GroupPosition.MIDDLE,
                onCheckedChange = onHideWhenKeyboardOpenChange,
            )
            SettingsSwitchRow(
                icon = Icons.Rounded.DesktopWindows,
                badgeContainerColor = colors.tertiaryContainer.copy(alpha = 0.72f),
                badgeIconColor = colors.onTertiaryContainer,
                title = "Desktop pad",
                badge = "Beta",
                summary = "Show a full-screen trackpad for external displays on the home screen.",
                checked = state.desktopPadBetaEnabled,
                position = GroupPosition.MIDDLE,
                onCheckedChange = onDesktopPadBetaChange,
            )
            SettingsActionRow(
                icon = Icons.Rounded.RestartAlt,
                badgeContainerColor = colors.surfaceContainerHigh,
                badgeIconColor = colors.onSurfaceVariant,
                title = "Reset size & position",
                summary = "Move the trackpad back to its default spot.",
                position = GroupPosition.LAST,
                enabled = state.serviceConnected,
                onClick = onResetBounds,
            )
        }

        // Group 3: Demoted Integrations & shortcuts
        Column {
            SettingsSectionHeader("Integrations & shortcuts")
            SettingsGroup {
                SettingsNavigationRow(
                    icon = Icons.Rounded.Bolt,
                    title = "Shizuku integration",
                    summary = shizukuSummary,
                    position = GroupPosition.FIRST,
                    selected = selectedDetailInTwoPane == SettingsDetailPage.SHIZUKU,
                    showChevron = selectedDetailInTwoPane == null,
                    badgeContainerColor = colors.surfaceContainerHigh,
                    badgeIconColor = colors.onSurfaceVariant,
                    onClick = { onSelectDetail(SettingsDetailPage.SHIZUKU) },
                )

                SettingsActionRow(
                    icon = Icons.Rounded.Add,
                    badgeContainerColor = colors.surfaceContainerHigh,
                    badgeIconColor = colors.onSurfaceVariant,
                    title = "Add Quick Settings tile",
                    summary = "Toggle the trackpad from Quick Settings.",
                    position = GroupPosition.LAST,
                    onClick = onRequestQuickSettingsTile,
                )
            }
        }

        UpsideDownFeature.SettingsSection(state.serviceConnected)

        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun PointerSettingsPage(
    config: TrackpadConfig,
    onConfigChange: (TrackpadConfig) -> Unit,
    includeNavBarPadding: Boolean,
) {
    val colors = MaterialTheme.colorScheme
    val activeTheme = TrackpadThemeCatalog.resolveActive(config.themeId, availableTrackpadThemes())
    val activePalette = resolveTrackpadThemePalette(activeTheme.id, colors)
    val cursorColors = resolveCursorColors(config.cursorColorMode, activePalette, colors.primary)
    val isSmooth = config.pointerStyle == PointerStyle.SMOOTH
    val speedLevels = if (isSmooth) TrackpadNotches.smoothSpeed else TrackpadNotches.trackballSpeed
    val accelLevels = if (isSmooth) TrackpadNotches.smoothAcceleration else TrackpadNotches.trackballAcceleration

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .let { if (includeNavBarPadding) it.navigationBarsPadding() else it }
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        PointerDemoCard(
            pointerStyle = config.pointerStyle,
            cursorStyle = config.cursorStyle,
            cursorFillColor = cursorColors.fill,
            cursorOutlineColor = cursorColors.outline,
        )

        SettingsGroup {
            SettingsSegmentedCard(
                icon = Icons.Rounded.Mouse,
                title = "Pointer motion",
                options = listOf(
                    PointerStyle.SMOOTH to "Smooth",
                    PointerStyle.TRACKBALL to "Trackball",
                ),
                selected = config.pointerStyle,
                position = GroupPosition.SINGLE,
                subtitle = if (isSmooth) {
                    "Glides smoothly and settles right where you stop."
                } else {
                    "Flick to send the cursor coasting, then tap to stop it."
                },
                onSelect = { onConfigChange(config.copy(pointerStyle = it)) },
            )
        }

        Column {
            SettingsSectionHeader(if (isSmooth) "Smooth tuning" else "Trackball tuning")
            SettingsGroup {
                SettingsSliderRow(
                    label = "Pointer speed",
                    levels = speedLevels,
                    levelLabels = TrackpadNotches.levelLabels,
                    currentValue = config.sensitivity,
                    position = GroupPosition.FIRST,
                    onValueSelected = { onConfigChange(config.copy(sensitivity = it)) },
                )
                SettingsSliderRow(
                    label = "Acceleration",
                    levels = accelLevels,
                    levelLabels = TrackpadNotches.offToHighLabels,
                    currentValue = config.acceleration,
                    position = GroupPosition.MIDDLE,
                    onValueSelected = { onConfigChange(config.copy(acceleration = it)) },
                )
                if (isSmooth) {
                    SettingsSliderRow(
                        label = "Smoothing",
                        levels = TrackpadNotches.cursorSmoothing,
                        levelLabels = TrackpadNotches.offToHighLabels,
                        currentValue = config.smoothing,
                        position = GroupPosition.LAST,
                        onValueSelected = { onConfigChange(config.copy(smoothing = it)) },
                    )
                } else {
                    SettingsSliderRow(
                        label = "Friction",
                        levels = TrackpadNotches.trackballFriction,
                        levelLabels = TrackpadNotches.levelLabels,
                        currentValue = config.trackballFriction,
                        position = GroupPosition.MIDDLE,
                        onValueSelected = { onConfigChange(config.copy(trackballFriction = it)) },
                    )
                    SettingsSliderRow(
                        label = "Max coast speed",
                        levels = TrackpadNotches.trackballMaxSpeed,
                        levelLabels = TrackpadNotches.levelLabels,
                        currentValue = config.maxCoastSpeedPxPerSec,
                        position = GroupPosition.MIDDLE,
                        onValueSelected = { onConfigChange(config.copy(maxCoastSpeedPxPerSec = it)) },
                    )
                    SettingsSwitchRow(
                        title = "Trackball haptics",
                        summary = "Light vibrations while the cursor spins.",
                        checked = config.trackballHaptics,
                        position = GroupPosition.LAST,
                        onCheckedChange = { onConfigChange(config.copy(trackballHaptics = it)) },
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun ScrollAndHoldSettingsPage(
    state: PuckServiceState,
    onConfigChange: (TrackpadConfig) -> Unit,
    onOpenShizukuPage: () -> Unit,
    includeNavBarPadding: Boolean,
) {
    val config = state.config
    val shizukuActive = state.shizukuStatus == ShizukuStatus.READY && config.shizukuEnabled
    val usingSlingshot = config.dragStripMode == DragStripMode.SLINGSHOT || !shizukuActive

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .let { if (includeNavBarPadding) it.navigationBarsPadding() else it }
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        ScrollAndHoldDemoCard(
            shizukuActive = shizukuActive,
            dragStripMode = config.dragStripMode,
        )

        Column {
            SettingsSectionHeader("Side scroll bar")
            SettingsGroup {
                SettingsSegmentedCard(
                    icon = Icons.Rounded.SwipeVertical,
                    title = "Scroll style",
                    options = listOf(
                        DragStripMode.LIVE_DRAG to "Side scroll",
                        DragStripMode.SLINGSHOT to "Slingshot",
                    ),
                    selected = if (shizukuActive) config.dragStripMode else DragStripMode.SLINGSHOT,
                    enabled = shizukuActive,
                    position = GroupPosition.FIRST,
                    subtitle = when {
                        shizukuActive && config.dragStripMode == DragStripMode.LIVE_DRAG ->
                            "Slide along the side bar to scroll smoothly."
                        shizukuActive ->
                            "Pull and release from the side bar to flick through pages."
                        state.shizukuStatus == ShizukuStatus.READY ->
                            "Turn on Shizuku integration to use continuous side scrolling."
                        else ->
                            "Set up Shizuku integration to unlock continuous side scrolling."
                    },
                    onSelect = { onConfigChange(config.copy(dragStripMode = it)) },
                )
                if (usingSlingshot) {
                    SettingsSliderRow(
                        label = "Slingshot power",
                        levels = TrackpadNotches.slingshotPower,
                        levelLabels = TrackpadNotches.levelLabels,
                        currentValue = config.scrollMultiplier,
                        position = GroupPosition.MIDDLE,
                        onValueSelected = { onConfigChange(config.copy(scrollMultiplier = it)) },
                    )
                } else {
                    SettingsSliderRow(
                        label = "Scroll speed",
                        levels = TrackpadNotches.nativeScrollSpeed,
                        levelLabels = TrackpadNotches.levelLabels,
                        currentValue = config.nativeScrollSpeed,
                        position = GroupPosition.MIDDLE,
                        onValueSelected = { onConfigChange(config.copy(nativeScrollSpeed = it)) },
                    )
                }
                SettingsSwitchRow(
                    title = "Natural scrolling",
                    summary = "Content moves in the same direction as your finger.",
                    checked = config.naturalScrolling,
                    position = GroupPosition.LAST,
                    onCheckedChange = { onConfigChange(config.copy(naturalScrolling = it)) },
                )
            }
        }

        Column {
            SettingsSectionHeader("Corner hold button")
            SettingsGroup {
                val hasRowsBelow = state.desktopPadBetaEnabled || !shizukuActive
                SettingsSegmentedCard(
                    title = "Hold button mode",
                    options = listOf(
                        HoldDragMode.FINGER to "Touch",
                        HoldDragMode.MOUSE to "Mouse",
                    ),
                    selected = config.holdDragMode,
                    enabled = shizukuActive,
                    position = if (hasRowsBelow) GroupPosition.FIRST else GroupPosition.SINGLE,
                    subtitle = when {
                        !shizukuActive ->
                            "Requires Shizuku integration. Press and hold to drag or select on screen."
                        config.holdDragMode == HoldDragMode.FINGER ->
                            "Drag, flick, and scroll content just like using your finger on screen."
                        else ->
                            "Hold like a mouse button to drag sliders, select text, or move windows without scrolling the page."
                    },
                    onSelect = { onConfigChange(config.copy(holdDragMode = it)) },
                )
                if (state.desktopPadBetaEnabled) {
                    SettingsSwitchRow(
                        title = "Desktop pad hold button",
                        badge = "Beta",
                        summary = "Show a dedicated click-and-hold square on Desktop pad. When off, hold one finger and tap or drag with another.",
                        checked = config.desktopHoldButtonEnabled,
                        position = if (!shizukuActive) GroupPosition.MIDDLE else GroupPosition.LAST,
                        onCheckedChange = { enabled ->
                            onConfigChange(config.copy(desktopHoldButtonEnabled = enabled))
                        },
                    )
                }
                if (!shizukuActive) {
                    SettingsActionRow(
                        icon = Icons.Rounded.Tune,
                        title = when (state.shizukuStatus) {
                            ShizukuStatus.READY -> "Manage Shizuku integration"
                            ShizukuStatus.NEEDS_PERMISSION -> "Finish Shizuku setup"
                            ShizukuStatus.STOPPED -> "Start Shizuku"
                            ShizukuStatus.NOT_INSTALLED -> "Set up Shizuku"
                        },
                        summary = "Unlock continuous side scrolling and the corner hold button.",
                        position = GroupPosition.LAST,
                        onClick = onOpenShizukuPage,
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun HandleAndGesturesSettingsPage(
    config: TrackpadConfig,
    onConfigChange: (TrackpadConfig) -> Unit,
    includeNavBarPadding: Boolean,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .let { if (includeNavBarPadding) it.navigationBarsPadding() else it }
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        HandleGesturesDemoCard(
            homeEnabled = config.handleHomeGestureEnabled,
            recentsEnabled = config.handleRecentsGestureEnabled,
            switchAppsEnabled = config.handleSwitchAppsGestureEnabled,
        )

        Column {
            SettingsSectionHeader("Bottom handle gestures")
            SettingsGroup {
                SettingsSwitchRow(
                    title = "Swipe up for Home",
                    summary = "Quick upward flick on the bottom pill.",
                    checked = config.handleHomeGestureEnabled,
                    position = GroupPosition.FIRST,
                    onCheckedChange = { enabled ->
                        onConfigChange(config.copy(handleHomeGestureEnabled = enabled))
                    },
                )
                SettingsSwitchRow(
                    title = "Pull up for Multitasking",
                    summary = "Pull up slowly or pause on the bottom pill.",
                    checked = config.handleRecentsGestureEnabled,
                    position = GroupPosition.MIDDLE,
                    onCheckedChange = { enabled ->
                        onConfigChange(config.copy(handleRecentsGestureEnabled = enabled))
                    },
                )
                SettingsSliderRow(
                    label = "Multitasking hold",
                    levels = TrackpadNotches.recentsHoldMs,
                    levelLabels = TrackpadNotches.holdDurationLabels,
                    currentValue = config.recentsHoldMs.toFloat(),
                    position = GroupPosition.MIDDLE,
                    enabled = config.handleRecentsGestureEnabled,
                    onValueSelected = { onConfigChange(config.copy(recentsHoldMs = it.toLong())) },
                )
                SettingsSwitchRow(
                    title = "Swipe sideways to switch apps",
                    summary = "Quick left or right swipe across the bottom pill.",
                    checked = config.handleSwitchAppsGestureEnabled,
                    position = GroupPosition.LAST,
                    onCheckedChange = { enabled ->
                        onConfigChange(config.copy(handleSwitchAppsGestureEnabled = enabled))
                    },
                )
            }
        }

        Column {
            SettingsSectionHeader("Trackpad gestures")
            val gestures = listOf(
                "Tap anywhere" to "Click where the cursor is pointing.",
                "Two-finger tap or hold" to "Long-press or open a context menu.",
                "Side scroll bar" to "Scroll up and down without moving the cursor.",
                "Corner hold button" to "Hold with one finger to drag, or hold while gliding with another finger.",
                "Hold bottom pill and drag" to "Move the trackpad anywhere on screen.",
                "Long-hold bottom pill" to "Open the trackpad menu to flip sides, resize, open Settings, or quit.",
            )
            SettingsGroup {
                gestures.forEachIndexed { index, (gesture, effect) ->
                    val pos = when {
                        gestures.size == 1 -> GroupPosition.SINGLE
                        index == 0 -> GroupPosition.FIRST
                        index == gestures.lastIndex -> GroupPosition.LAST
                        else -> GroupPosition.MIDDLE
                    }
                    SettingsGestureRow(
                        gesture = gesture,
                        effect = effect,
                        position = pos,
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun ShizukuSettingsPage(
    state: PuckServiceState,
    onConfigChange: (TrackpadConfig) -> Unit,
    onOpenDeveloperOptions: () -> Unit,
    onOpenShizukuApp: () -> Unit,
    onRequestShizukuPermission: () -> Unit,
    includeNavBarPadding: Boolean,
) {
    val colors = MaterialTheme.colorScheme
    val status = state.shizukuStatus
    val installed = status != ShizukuStatus.NOT_INSTALLED
    val running = status == ShizukuStatus.NEEDS_PERMISSION || status == ShizukuStatus.READY
    val granted = status == ShizukuStatus.READY
    var showDisableConfirmDialog by remember { mutableStateOf(false) }

    if (showDisableConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showDisableConfirmDialog = false },
            title = { Text("Turn off Shizuku?") },
            text = {
                Text(
                    "Turning off Shizuku will disable continuous side-bar scrolling and hide the corner hold button. Your trackpad will switch back to Slingshot scrolling.",
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDisableConfirmDialog = false
                        onConfigChange(state.config.copy(shizukuEnabled = false))
                    },
                ) {
                    Text("Turn off")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDisableConfirmDialog = false }) {
                    Text("Keep on")
                }
            },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .let { if (includeNavBarPadding) it.navigationBarsPadding() else it }
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Master toggle when Shizuku is installed, running, and permitted
        if (granted) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp))
                    .clickable {
                        if (state.config.shizukuEnabled) {
                            showDisableConfirmDialog = true
                        } else {
                            onConfigChange(state.config.copy(shizukuEnabled = true))
                        }
                    },
                shape = RoundedCornerShape(28.dp),
                color = if (state.config.shizukuEnabled) colors.primaryContainer else colors.surfaceContainerLowest,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Use Shizuku",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (state.config.shizukuEnabled) colors.onPrimaryContainer else colors.onSurface,
                        )
                        Text(
                            text = if (state.config.shizukuEnabled) {
                                "Active · Side scroll and hold button enabled"
                            } else {
                                "Off · Using Slingshot scrolling only"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (state.config.shizukuEnabled) {
                                colors.onPrimaryContainer.copy(alpha = 0.8f)
                            } else {
                                colors.onSurfaceVariant
                            },
                        )
                    }
                    ExpressiveSwitch(
                        checked = state.config.shizukuEnabled,
                        onCheckedChange = { next ->
                            if (!next) {
                                showDisableConfirmDialog = true
                            } else {
                                onConfigChange(state.config.copy(shizukuEnabled = true))
                            }
                        },
                    )
                }
            }
        }

        // Plain explanation of what Shizuku is
        Column {
            SettingsSectionHeader("What is Shizuku?")
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = colors.surfaceContainerLowest,
            ) {
                Text(
                    text = "Shizuku is a free, open-source helper app for Android. It uses Android's built-in Wireless debugging (no root needed) so apps like Puck can send smooth scrolling and click-and-hold input.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                )
            }
        }

        // What it unlocks in Puck
        Column {
            SettingsSectionHeader("What it unlocks")
            SettingsGroup {
                SettingsGestureRow(
                    gesture = "Continuous side-bar scrolling",
                    effect = "Slide smoothly up and down the side bar instead of pulling and releasing Slingshot.",
                    position = GroupPosition.FIRST,
                )
                SettingsGestureRow(
                    gesture = "Corner click-and-hold button",
                    effect = "Press and hold to drag items, select text, or scroll like a finger on screen.",
                    position = GroupPosition.LAST,
                )
            }
        }

        // Step-by-step installation and Wireless debugging guide
        Column {
            SettingsSectionHeader("How to set up Shizuku")
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = colors.surfaceContainerLowest,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    ShizukuStepRow(
                        title = "1. Install Shizuku",
                        subtitle = if (installed) {
                            "Shizuku is installed on this device."
                        } else {
                            "Download the free Shizuku app from Google Play (or shizuku.rikka.app if you don't use Play Store)."
                        },
                        completed = installed,
                    ) {
                        if (!installed) {
                            Button(
                                onClick = onOpenShizukuApp,
                                shape = RoundedCornerShape(16.dp),
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Install Shizuku")
                            }
                        }
                    }

                    ShizukuStepRow(
                        title = "2. Pair & start via Wireless debugging",
                        subtitle = if (running) {
                            "Shizuku is running."
                        } else {
                            "Open Developer options → Wireless debugging → Pair device with pairing code, enter the code in Shizuku's notification, then tap Start in Shizuku."
                        },
                        completed = running,
                    ) {
                        if (installed && !running) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = onOpenDeveloperOptions,
                                    shape = RoundedCornerShape(16.dp),
                                ) {
                                    Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Developer options")
                                }
                                Button(
                                    onClick = onOpenShizukuApp,
                                    shape = RoundedCornerShape(16.dp),
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Open Shizuku")
                                }
                            }
                        }
                    }

                    ShizukuStepRow(
                        title = "3. Grant Puck access",
                        subtitle = if (granted) {
                            "Puck has permission to use Shizuku."
                        } else {
                            "Once Shizuku is running, tap below and approve the permission prompt."
                        },
                        completed = granted,
                    ) {
                        if (status == ShizukuStatus.NEEDS_PERMISSION) {
                            Button(
                                onClick = onRequestShizukuPermission,
                                shape = RoundedCornerShape(16.dp),
                            ) {
                                Text("Grant access")
                            }
                        }
                    }

                    Text(
                        text = "Tip: Android turns off Wireless debugging after a phone restart, so open Shizuku and tap Start again if your device reboots.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun ShizukuStepRow(
    title: String,
    subtitle: String,
    completed: Boolean,
    action: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = if (completed) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = if (completed) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        action()
    }
}
