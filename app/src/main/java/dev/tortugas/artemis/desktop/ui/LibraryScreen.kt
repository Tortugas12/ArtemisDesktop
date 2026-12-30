package dev.tortugas.artemis.desktop.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.unit.dp
import dev.tortugas.artemis.desktop.bridge.ConnectedDevicesState
import dev.tortugas.artemis.desktop.bridge.DesktopLibraryState
import dev.tortugas.artemis.desktop.domain.ActiveInputSource
import dev.tortugas.artemis.desktop.domain.AppEntry
import dev.tortugas.artemis.desktop.domain.DesktopPreferences
import dev.tortugas.artemis.desktop.domain.HostConnectionState
import dev.tortugas.artemis.desktop.domain.HostSummary
import dev.tortugas.artemis.desktop.domain.InputMode
import dev.tortugas.artemis.desktop.domain.LaunchModeHint
import dev.tortugas.artemis.desktop.domain.LibraryLayoutPolicy
import dev.tortugas.artemis.desktop.domain.WindowMode
import dev.tortugas.artemis.desktop.ui.components.AmbientHeroBackdrop
import dev.tortugas.artemis.desktop.ui.components.DesktopEmptyState
import dev.tortugas.artemis.desktop.ui.components.DesktopErrorBanner
import dev.tortugas.artemis.desktop.ui.components.FloatingHostRail
import dev.tortugas.artemis.desktop.ui.components.FocusWhenActive
import dev.tortugas.artemis.desktop.ui.components.GamepadGlyphBar
import dev.tortugas.artemis.desktop.ui.components.HostRailActions
import dev.tortugas.artemis.desktop.ui.components.LaunchInspectorPanel
import dev.tortugas.artemis.desktop.ui.components.PosterAppCard

@Composable
fun LibraryScreen(
    libraryState: DesktopLibraryState,
    devicesState: ConnectedDevicesState,
    prefs: DesktopPreferences,
    launchWaiting: Boolean,
    modalOpen: Boolean,
    searchQuery: String,
    searchFocusRequester: FocusRequester,
    onSearchQueryChange: (String) -> Unit,
    hostActions: HostRailActions,
    onRefreshHost: (HostSummary) -> Unit,
    onOpenAddHost: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenLogs: () -> Unit,
    onLaunchApp: (AppEntry, LaunchModeHint, WindowMode?, Boolean?) -> Unit,
    onQuitRunningApp: (HostSummary) -> Unit,
    onSaveAppDefaults: (AppEntry, InputMode, WindowMode, Boolean) -> Unit,
    onCycleAppMode: (AppEntry) -> Unit = {},
    onDismissError: () -> Unit
) {
    val selectedHost = libraryState.hosts.firstOrNull { it.uuid == libraryState.selectedHostUuid }
    val allApps = selectedHost?.let { libraryState.appsByHost[it.uuid] }.orEmpty()
    val keyedApps = remember(allApps) { AppEntry.listKeys(allApps).zip(allApps) }
    val filteredApps = remember(keyedApps, searchQuery) {
        if (searchQuery.isBlank()) keyedApps else keyedApps.filter { it.second.name.contains(searchQuery.trim(), ignoreCase = true) }
    }
    val gamepadActive = devicesState.activeSource == ActiveInputSource.GAMEPAD
    val firstCard = remember { FocusRequester() }
    var railExpandedManual by remember { mutableStateOf(true) }
    var selectedAppKey by remember(selectedHost?.uuid) { mutableStateOf<String?>(null) }

    val isAppRunning: (AppEntry) -> Boolean = { app ->
        app.isRunning || (selectedHost != null && selectedHost.runningAppId != 0 && app.appId == selectedHost.runningAppId)
    }
    val activeRunningApp = allApps.firstOrNull(isAppRunning)
    val selectedEntry = keyedApps.firstOrNull { it.first == selectedAppKey }
        ?: keyedApps.firstOrNull { isAppRunning(it.second) }
        ?: filteredApps.firstOrNull()
        ?: keyedApps.firstOrNull()
    val selectedApp = selectedEntry?.second

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val layout = LibraryLayoutPolicy.compute(maxWidth.value.toInt(), railExpandedManual, gamepadActive)
        val showInspector = layout.showInspector
        AmbientHeroBackdrop(modifier = Modifier.fillMaxSize())

        Row(modifier = Modifier.fillMaxSize().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            FloatingHostRail(
                hosts = libraryState.hosts, selectedHostUuid = libraryState.selectedHostUuid, expanded = layout.railExpanded,
                hostActions = hostActions,
                onAddHost = onOpenAddHost, onToggleExpand = { railExpandedManual = !railExpandedManual },
                onOpenSettings = onOpenSettings, onOpenDiagnostics = onOpenDiagnostics, onOpenLogs = onOpenLogs,
                modifier = Modifier.fillMaxHeight()
            )
            Column(modifier = Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                LibraryTopToolbar(searchQuery, searchFocusRequester, devicesState, layout.devicePills, onSearchQueryChange, { selectedHost?.let(onRefreshHost) })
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
                    selectedHost.connectionState == HostConnectionState.OFFLINE -> DesktopEmptyState("${selectedHost.name} is Offline", "Wake the PC with Wake-on-LAN or check network connectivity.", "Send Wake-on-LAN", { hostActions.onWake(selectedHost) }, Modifier.fillMaxWidth())
                    !selectedHost.pairState -> DesktopEmptyState("${selectedHost.name} Needs Pairing", "Pair via PIN or Vibepollo/Apollo OTP to unlock your apps.", "Pair Now", { hostActions.onPair(selectedHost) }, Modifier.fillMaxWidth())
                    allApps.isEmpty() && (selectedHost.uuid in libraryState.loadingAppsFor || selectedHost.connectionState != HostConnectionState.ONLINE) ->
                        DesktopEmptyState("Loading Apps…", "Asking ${selectedHost.name} for its apps.", "Refresh Apps", { onRefreshHost(selectedHost) }, Modifier.fillMaxWidth())
                    allApps.isEmpty() -> DesktopEmptyState("No Apps Yet", "${selectedHost.name} has not sent any apps. Add some in Vibepollo/Apollo, then refresh.", "Refresh Apps", { onRefreshHost(selectedHost) }, Modifier.fillMaxWidth())
                    filteredApps.isEmpty() -> DesktopEmptyState("No Matching Apps", "Adjust search or refresh apps from ${selectedHost.name}.", "Refresh Apps", { onRefreshHost(selectedHost) }, Modifier.fillMaxWidth())
                    else -> {
                        FocusWhenActive(active = gamepadActive && !modalOpen, key = selectedHost.uuid, requester = firstCard)
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(layout.gridColumns),
                            contentPadding = PaddingValues(bottom = if (gamepadActive) 56.dp else 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(18.dp),
                            verticalArrangement = Arrangement.spacedBy(18.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            itemsIndexed(filteredApps, key = { _, entry -> entry.first }) { index, (key, app) ->
                                PosterAppCard(
                                    modifier = Modifier
                                        .then(if (index == 0) Modifier.focusRequester(firstCard) else Modifier)
                                        .onFocusChanged { if (it.isFocused && gamepadActive) selectedAppKey = key },
                                    app = app,
                                    resolvedMode = prefs.resolveInputMode(app),
                                    isRunning = isAppRunning(app),
                                    isSelected = selectedEntry?.first == key,
                                    gamepadActive = gamepadActive,
                                    onSelect = {
                                        if (showInspector) selectedAppKey = key
                                        else onLaunchApp(app, LaunchModeHint.AUTO, null, null)
                                    },
                                    onLaunchDefault = {
                                        selectedAppKey = key
                                        onLaunchApp(app, LaunchModeHint.AUTO, null, null)
                                    },
                                    onCycleMode = { onCycleAppMode(app) }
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
                    launchWaiting = launchWaiting,
                    onLaunch = { app, mode, windowMode, vd ->
                        val hint = if (mode == InputMode.DESKTOP_ABSOLUTE) LaunchModeHint.DESKTOP else LaunchModeHint.GAMING
                        onLaunchApp(app, hint, windowMode, vd)
                    },
                    onSaveAppDefaults = onSaveAppDefaults,
                    onQuitRunningApp = { selectedHost?.let(onQuitRunningApp) },
                    modifier = Modifier.width(LibraryLayoutPolicy.INSPECTOR.dp).fillMaxHeight()
                )
            }
        }
        GamepadGlyphBar(visible = gamepadActive, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp))
    }
}
