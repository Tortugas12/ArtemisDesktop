package dev.tortugas.artemis.desktop.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.tortugas.artemis.desktop.bridge.ConnectedDevicesState
import dev.tortugas.artemis.desktop.bridge.DesktopLibraryState
import dev.tortugas.artemis.desktop.domain.ActiveInputSource
import dev.tortugas.artemis.desktop.domain.AppEntry
import dev.tortugas.artemis.desktop.domain.DesktopPreferences
import dev.tortugas.artemis.desktop.domain.HostConnectionState
import dev.tortugas.artemis.desktop.domain.HostSummary
import dev.tortugas.artemis.desktop.domain.InputMode
import dev.tortugas.artemis.desktop.domain.LaunchModeHint
import dev.tortugas.artemis.desktop.domain.WindowMode
import dev.tortugas.artemis.desktop.ui.components.AmbientHeroBackdrop
import dev.tortugas.artemis.desktop.ui.components.DesktopEmptyState
import dev.tortugas.artemis.desktop.ui.components.DesktopErrorBanner
import dev.tortugas.artemis.desktop.ui.components.FloatingHostRail
import dev.tortugas.artemis.desktop.ui.components.GamepadGlyphBar
import dev.tortugas.artemis.desktop.ui.components.LaunchInspectorPanel
import dev.tortugas.artemis.desktop.ui.components.PosterAppCard

@Composable
fun LibraryScreen(
    libraryState: DesktopLibraryState,
    devicesState: ConnectedDevicesState,
    prefs: DesktopPreferences,
    searchQuery: String,
    searchFocusRequester: FocusRequester,
    onSearchQueryChange: (String) -> Unit,
    onSelectHost: (HostSummary) -> Unit,
    onRefreshHost: (HostSummary) -> Unit,
    onPairHost: (HostSummary) -> Unit,
    onWakeHost: (HostSummary) -> Unit,
    onOpenAddHost: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenLogs: () -> Unit,
    onLaunchApp: (AppEntry, LaunchModeHint, WindowMode?, Boolean?) -> Unit,
    onQuitRunningApp: (HostSummary) -> Unit,
    onSaveAppDefaults: (AppEntry, InputMode, WindowMode, Boolean) -> Unit,
    onResetAppDefaults: (AppEntry) -> Unit = {},
    onRemoveHost: (HostSummary) -> Unit = {},
    onCycleAppMode: (AppEntry) -> Unit = {},
    onDismissError: () -> Unit
) {
    val selectedHost = libraryState.hosts.firstOrNull { it.uuid == libraryState.selectedHostUuid }
    val allApps = selectedHost?.let { libraryState.appsByHost[it.uuid] }.orEmpty()
    val filteredApps = remember(allApps, searchQuery) {
        if (searchQuery.isBlank()) allApps else allApps.filter { it.name.contains(searchQuery.trim(), ignoreCase = true) }
    }
    val gamepadActive = devicesState.activeSource == ActiveInputSource.GAMEPAD
    var railExpandedManual by remember { mutableStateOf(true) }
    var selectedAppKey by remember(selectedHost?.uuid) { mutableStateOf<String?>(null) }
    var compactInspectorApp by remember(selectedHost?.uuid) { mutableStateOf<AppEntry?>(null) }

    val isAppRunning: (AppEntry) -> Boolean = { app ->
        app.isRunning || (selectedHost != null && selectedHost.runningAppId != 0 && app.appId == selectedHost.runningAppId)
    }
    val activeRunningApp = allApps.firstOrNull(isAppRunning)
    val selectedApp = allApps.firstOrNull { "${it.hostUuid}:${it.appId}" == selectedAppKey }
        ?: activeRunningApp
        ?: filteredApps.firstOrNull()
        ?: allApps.firstOrNull()

    BoxWithConstraints(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
        val showInspector = maxWidth >= 960.dp
        val railExpanded = railExpandedManual && maxWidth >= 860.dp && !gamepadActive && !(showInspector && maxWidth < 1200.dp)
        AmbientHeroBackdrop(modifier = Modifier.fillMaxSize())

        Row(modifier = Modifier.fillMaxSize().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            FloatingHostRail(
                hosts = libraryState.hosts, selectedHostUuid = libraryState.selectedHostUuid, expanded = railExpanded,
                onSelectHost = onSelectHost, onPairHost = onPairHost, onWakeHost = onWakeHost,
                onAddHost = onOpenAddHost, onToggleExpand = { railExpandedManual = !railExpandedManual },
                onOpenSettings = onOpenSettings, onOpenDiagnostics = onOpenDiagnostics, onOpenLogs = onOpenLogs,
                modifier = Modifier.fillMaxHeight(),
                onRemoveHost = onRemoveHost
            )
            Column(modifier = Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                LibraryTopToolbar(searchQuery, searchFocusRequester, devicesState, onSearchQueryChange, { selectedHost?.let(onRefreshHost) })
                libraryState.error?.let { DesktopErrorBanner(it, { selectedHost?.let(onRefreshHost) }, onDismissError) }
                if (!showInspector) {
                    LibraryHeroStrip(
                        selectedHost, allApps,
                        { onLaunchApp(it, LaunchModeHint.DESKTOP, null, null) },
                        { onLaunchApp(it, LaunchModeHint.AUTO, null, null) },
                        { selectedHost?.let(onQuitRunningApp) }
                    )
                }

                when {
                    selectedHost == null -> DesktopEmptyState("No Gaming PCs Found Yet", "Scanning LAN/Tailscale, or add your Vibepollo/Apollo host manually.", "Add Host", onOpenAddHost, Modifier.fillMaxWidth())
                    !selectedHost.pairState -> DesktopEmptyState("${selectedHost.name} Needs Pairing", "Pair via PIN or Vibepollo/Apollo OTP to unlock your apps.", "Pair Now", { onPairHost(selectedHost) }, Modifier.fillMaxWidth())
                    selectedHost.connectionState == HostConnectionState.OFFLINE -> DesktopEmptyState("${selectedHost.name} is Offline", "Wake the PC with Wake-on-LAN or check network connectivity.", "Send Wake-on-LAN", { onWakeHost(selectedHost) }, Modifier.fillMaxWidth())
                    filteredApps.isEmpty() -> DesktopEmptyState("No Matching Apps", "Adjust search or refresh apps from ${selectedHost.name}.", "Refresh Apps", { onRefreshHost(selectedHost) }, Modifier.fillMaxWidth())
                    else -> {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 210.dp),
                            contentPadding = PaddingValues(bottom = if (gamepadActive) 56.dp else 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(18.dp),
                            verticalArrangement = Arrangement.spacedBy(18.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            items(filteredApps, key = { "${it.hostUuid}:${it.appId}" }, contentType = { "app_card" }) { app ->
                                val key = "${app.hostUuid}:${app.appId}"
                                PosterAppCard(
                                    app = app,
                                    resolvedMode = prefs.resolveInputMode(app),
                                    isRunning = isAppRunning(app),
                                    isSelected = selectedApp != null && "${selectedApp.hostUuid}:${selectedApp.appId}" == key,
                                    gamepadActive = gamepadActive,
                                    onSelect = {
                                        if (showInspector) selectedAppKey = key
                                        else onLaunchApp(app, LaunchModeHint.AUTO, null, null)
                                    },
                                    onLaunchDefault = {
                                        selectedAppKey = key
                                        onLaunchApp(app, LaunchModeHint.AUTO, null, null)
                                    },
                                    onCycleMode = { onCycleAppMode(app) },
                                    onInspect = {
                                        selectedAppKey = key
                                        if (!showInspector) compactInspectorApp = app
                                    }
                                )
                            }
                        }
                    }
                }
            }

            if (showInspector) {
                LaunchInspectorPanel(
                    selectedApp = selectedApp,
                    selectedHost = selectedHost,
                    prefs = prefs,
                    selectedAppIsRunning = selectedApp?.let(isAppRunning) == true,
                    anyAppRunningOnHost = activeRunningApp != null,
                    isQuittingSession = libraryState.isQuittingSession,
                    onLaunch = { app, mode, windowMode, vd ->
                        val hint = if (mode == InputMode.DESKTOP_ABSOLUTE) LaunchModeHint.DESKTOP else LaunchModeHint.GAMING
                        onLaunchApp(app, hint, windowMode, vd)
                    },
                    onSaveAppDefaults = onSaveAppDefaults,
                    onResetAppDefaults = onResetAppDefaults,
                    onQuitRunningApp = { selectedHost?.let(onQuitRunningApp) },
                    modifier = Modifier.width(348.dp).fillMaxHeight()
                )
            }
        }
        GamepadGlyphBar(visible = gamepadActive, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp))
        if (!showInspector) {
            compactInspectorApp?.let { inspected ->
                val freshApp = allApps.firstOrNull { it.hostUuid == inspected.hostUuid && it.appId == inspected.appId } ?: inspected
                Dialog(
                    onDismissRequest = { compactInspectorApp = null },
                    properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = true, dismissOnBackPress = true)
                ) {
                    LaunchInspectorPanel(
                        selectedApp = freshApp,
                        selectedHost = selectedHost,
                        prefs = prefs,
                        selectedAppIsRunning = isAppRunning(freshApp),
                        anyAppRunningOnHost = activeRunningApp != null,
                        isQuittingSession = libraryState.isQuittingSession,
                        onLaunch = { app, mode, windowMode, vd ->
                            compactInspectorApp = null
                            val hint = if (mode == InputMode.DESKTOP_ABSOLUTE) LaunchModeHint.DESKTOP else LaunchModeHint.GAMING
                            onLaunchApp(app, hint, windowMode, vd)
                        },
                        onSaveAppDefaults = onSaveAppDefaults,
                        onResetAppDefaults = onResetAppDefaults,
                        onQuitRunningApp = { selectedHost?.let(onQuitRunningApp) },
                        modifier = Modifier
                            .padding(24.dp)
                            .fillMaxWidth(0.92f)
                            .widthIn(max = 420.dp)
                            .heightIn(max = 560.dp)
                            .onPreviewKeyEvent {
                                if (it.key == Key.Escape && it.type == KeyEventType.KeyDown) { compactInspectorApp = null; true } else false
                            }
                    )
                }
            }
        }
    }
}
