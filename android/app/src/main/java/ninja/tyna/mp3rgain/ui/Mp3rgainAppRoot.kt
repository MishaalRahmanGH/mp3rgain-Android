package ninja.tyna.mp3rgain.ui

import android.app.Activity
import android.content.ClipData
import android.net.Uri
import android.provider.DocumentsContract
import android.view.DragAndDropPermissions
import android.view.DragEvent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.layout.calculatePaneScaffoldDirective
import androidx.compose.material3.adaptive.navigation3.ListDetailSceneStrategy
import androidx.compose.material3.adaptive.navigation3.rememberListDetailSceneStrategy
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.rememberNavigationSuiteScaffoldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ComposeUiFlags
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.derivedMediaQuery
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.NavDisplay
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import androidx.window.core.layout.WindowSizeClass
import ninja.tyna.mp3rgain.Mp3rgainViewModel
import ninja.tyna.mp3rgain.R
import ninja.tyna.mp3rgain.model.AlbumGroupSummary
import ninja.tyna.mp3rgain.model.ClickModeUi
import ninja.tyna.mp3rgain.model.EngineAction
import ninja.tyna.mp3rgain.model.EngineSnapshot
import ninja.tyna.mp3rgain.model.NormalizationSettings
import ninja.tyna.mp3rgain.model.QuickFilter
import ninja.tyna.mp3rgain.model.SortColumnUi
import ninja.tyna.mp3rgain.model.ThemePreference
import ninja.tyna.mp3rgain.model.WorkspaceViewMode
import ninja.tyna.mp3rgain.ui.adaptive.CaptionBarMetrics
import ninja.tyna.mp3rgain.ui.adaptive.ExpressiveTooltipBox
import ninja.tyna.mp3rgain.ui.adaptive.audioDropTarget
import ninja.tyna.mp3rgain.ui.adaptive.rememberCaptionBarMetrics
import ninja.tyna.mp3rgain.ui.components.AboutMp3rgainDialog
import ninja.tyna.mp3rgain.ui.components.AlbumsOverviewScreen
import ninja.tyna.mp3rgain.ui.components.ChannelGainDialog
import ninja.tyna.mp3rgain.ui.components.DeleteTagsConfirmDialog
import ninja.tyna.mp3rgain.ui.components.ExpressiveStatusBar
import ninja.tyna.mp3rgain.ui.components.ExpressiveWorkflowRibbon
import ninja.tyna.mp3rgain.ui.components.GooglebookCaptionBar
import ninja.tyna.mp3rgain.ui.components.InspectorPlaceholderPane
import ninja.tyna.mp3rgain.ui.components.KeyboardShortcutsDialog
import ninja.tyna.mp3rgain.ui.components.ManualGainDialog
import ninja.tyna.mp3rgain.ui.components.NormalizationSettingsScreen
import ninja.tyna.mp3rgain.ui.components.TargetLoudnessDialog
import ninja.tyna.mp3rgain.ui.components.TrackInspectorPane
import ninja.tyna.mp3rgain.ui.components.WorkspaceFilesContent
import ninja.tyna.mp3rgain.ui.navigation.FileListPaneKey
import ninja.tyna.mp3rgain.ui.navigation.TopLevelDestination
import ninja.tyna.mp3rgain.ui.navigation.TrackInspectorPaneKey
import ninja.tyna.mp3rgain.ui.navigation.WorkspaceNavKey
import ninja.tyna.mp3rgain.ui.navigation.rememberWorkspaceBackStack
import ninja.tyna.mp3rgain.ui.theme.Mp3rgainTheme

const val APP_ROOT_TAG = "mp3rgain_app_root"

@Composable
fun Mp3rgainAppRoot(
    viewModel: Mp3rgainViewModel,
    onAddFiles: () -> Unit,
    onAddFolder: (recursive: Boolean) -> Unit,
    onRequestDropPermissions: (DragEvent) -> DragAndDropPermissions? = { null },
) {
    val snapshot by viewModel.state.collectAsStateWithLifecycle()
    val albumGroups by viewModel.albumGroups.collectAsStateWithLifecycle()
    val themePreference by viewModel.themePreference.collectAsStateWithLifecycle()
    val useDynamicColor by viewModel.useDynamicColor.collectAsStateWithLifecycle()

    val darkTheme = when (themePreference) {
        ThemePreference.SYSTEM -> isSystemInDarkTheme()
        ThemePreference.LIGHT -> false
        ThemePreference.DARK -> true
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect(darkTheme) {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                val mask = android.view.WindowInsetsController.APPEARANCE_LIGHT_CAPTION_BARS
                window.insetsController?.setSystemBarsAppearance(if (darkTheme) 0 else mask, mask)
            }
        }
    }

    Mp3rgainTheme(
        darkTheme = darkTheme,
        dynamicColor = useDynamicColor,
    ) {
        Mp3rgainAdaptiveShell(
            snapshot = snapshot,
            albumGroups = albumGroups,
            themePreference = themePreference,
            useDynamicColor = useDynamicColor,
            onThemePreferenceChange = viewModel::setThemePreference,
            onDynamicColorChange = viewModel::setUseDynamicColor,
            onAddFiles = onAddFiles,
            onAddFolder = onAddFolder,
            onClickRow = viewModel::clickRow,
            onSetSelection = viewModel::setSelection,
            onToggleSort = viewModel::toggleSort,
            onRunAction = viewModel::runAction,
            onRevealFile = viewModel::revealFile,
            onUpdateSettings = viewModel::updateSettings,
            clipDataBuilder = viewModel::buildDragClipData,
            onExternalDrop = { dragEvent ->
                val clip = dragEvent.clipData ?: return@Mp3rgainAdaptiveShell false
                val permissions = onRequestDropPermissions(dragEvent)
                viewModel.retainDropPermissions(permissions)

                val docUris = mutableListOf<Uri>()
                var importedAny = false
                for (i in 0 until clip.itemCount) {
                    val uri = clip.getItemAt(i)?.uri ?: continue
                    if (DocumentsContract.isTreeUri(uri)) {
                        viewModel.importTreeUri(uri, recursive = true)
                        importedAny = true
                    } else {
                        docUris += uri
                    }
                }
                if (docUris.isNotEmpty()) {
                    viewModel.importDocumentUris(docUris, recursive = true)
                    importedAny = true
                }
                importedAny
            },
        )
    }
}

/**
 * Pure adaptive shell composable used by both [Mp3rgainAppRoot] and `@FormFactorPreviews` /
 * Robolectric certification tests.
 */
@OptIn(
    ExperimentalMaterial3AdaptiveApi::class,
    ExperimentalComposeUiApi::class,
    androidx.compose.ui.ExperimentalMediaQueryApi::class,
)
@Composable
fun Mp3rgainAdaptiveShell(
    snapshot: EngineSnapshot,
    albumGroups: List<AlbumGroupSummary>,
    themePreference: ThemePreference = ThemePreference.SYSTEM,
    useDynamicColor: Boolean = true,
    captionMetricsOverride: CaptionBarMetrics? = null,
    initialDestination: TopLevelDestination = TopLevelDestination.WORKSPACE,
    initialInspectedPath: String? = null,
    initialDialogForPreview: String? = null,
    onThemePreferenceChange: (ThemePreference) -> Unit = {},
    onDynamicColorChange: (Boolean) -> Unit = {},
    onAddFiles: () -> Unit = {},
    onAddFolder: (recursive: Boolean) -> Unit = {},
    onClickRow: (fileIndex: Int, mode: ClickModeUi) -> Unit = { _, _ -> },
    onSetSelection: (IntArray) -> Unit = {},
    onToggleSort: (SortColumnUi) -> Unit = {},
    onRunAction: (EngineAction, Int, Int) -> Unit = { _, _, _ -> },
    onRevealFile: (fileIndex: Int) -> Unit = {},
    onUpdateSettings: (NormalizationSettings) -> Unit = {},
    clipDataBuilder: (List<String>) -> ClipData? = { null },
    onExternalDrop: (DragEvent) -> Boolean = { false },
) {
    @Suppress("OPT_IN_USAGE")
    ComposeUiFlags.isMediaQueryIntegrationEnabled = true

    val captionMetrics = captionMetricsOverride ?: rememberCaptionBarMetrics()
    val isCompactWidth by derivedMediaQuery {
        windowWidth < WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND.dp
    }

    // Preserved UI state across folding, rotation, dark/light switch, and freeform window resizes
    var topLevelDestination by rememberSaveable { mutableStateOf(initialDestination) }
    val workspaceBackStack = if (initialInspectedPath != null) {
        rememberWorkspaceBackStack(FileListPaneKey, TrackInspectorPaneKey(initialInspectedPath))
    } else {
        rememberWorkspaceBackStack(FileListPaneKey)
    }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var activeFilter by rememberSaveable { mutableStateOf(QuickFilter.ALL) }
    var viewMode by rememberSaveable { mutableStateOf(WorkspaceViewMode.TABLE) }
    var isDesktopInspectorEnabled by rememberSaveable { mutableStateOf(true) }

    // Preserved modal dialog states
    var showManualGainDialog by rememberSaveable { mutableStateOf(initialDialogForPreview == "manual_gain") }
    var showChannelGainDialog by rememberSaveable { mutableStateOf(initialDialogForPreview == "channel_gain") }
    var showTargetDialog by rememberSaveable { mutableStateOf(initialDialogForPreview == "target_loudness") }
    var showDeleteTagsConfirm by rememberSaveable { mutableStateOf(initialDialogForPreview == "delete_tags") }
    var showShortcutsDialog by rememberSaveable { mutableStateOf(initialDialogForPreview == "shortcuts") }
    var showAboutDialog by rememberSaveable { mutableStateOf(initialDialogForPreview == "about") }

    var isSearchFocused by remember { mutableStateOf(false) }
    var pendingSearchFocus by remember { mutableStateOf(false) }
    var isExternalDragHovering by remember { mutableStateOf(false) }
    val rootFocusRequester = remember { FocusRequester() }
    val searchFocusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current

    LaunchedEffect(Unit) {
        if (initialDialogForPreview == null) {
            runCatching { rootFocusRequester.requestFocus() }
        }
    }

    LaunchedEffect(pendingSearchFocus, topLevelDestination) {
        if (pendingSearchFocus && topLevelDestination == TopLevelDestination.WORKSPACE) {
            pendingSearchFocus = false
            runCatching { searchFocusRequester.requestFocus() }
        }
    }

    // Navigation 3 adaptive ListDetailSceneStrategy directive
    val windowAdaptiveInfo = currentWindowAdaptiveInfoV2()
    val baseDirective = remember(windowAdaptiveInfo) {
        calculatePaneScaffoldDirective(windowAdaptiveInfo)
            .copy(horizontalPartitionSpacerSize = 1.dp)
    }
    val isMultiPaneCapable = baseDirective.maxHorizontalPartitions > 1
    val effectiveDirective = remember(baseDirective, isDesktopInspectorEnabled, isMultiPaneCapable, snapshot.totalFiles) {
        if (isMultiPaneCapable && (!isDesktopInspectorEnabled || snapshot.totalFiles == 0)) {
            baseDirective.copy(maxHorizontalPartitions = 1)
        } else {
            baseDirective
        }
    }
    val isSideBySidePane = effectiveDirective.maxHorizontalPartitions > 1
    val listDetailStrategy = rememberListDetailSceneStrategy<WorkspaceNavKey>(directive = effectiveDirective)

    // Hide mobile NavigationBar when a single-pane detail inspector is open; keep rail visible on multi-pane
    val isSinglePaneInspectorOpen = !isSideBySidePane &&
        topLevelDestination == TopLevelDestination.WORKSPACE &&
        workspaceBackStack.lastOrNull() is TrackInspectorPaneKey
    val isNavBarVisible = !isSinglePaneInspectorOpen
    val navSuiteState = rememberNavigationSuiteScaffoldState()
    LaunchedEffect(isNavBarVisible) {
        if (isNavBarVisible) {
            navSuiteState.show()
        } else {
            navSuiteState.hide()
        }
    }

    // Predictive Back handler returning non-Workspace tabs to Workspace cleanly
    val topTabBackState = rememberNavigationEventState(currentInfo = NavigationEventInfo.None)
    NavigationBackHandler(
        state = topTabBackState,
        isBackEnabled = topLevelDestination != TopLevelDestination.WORKSPACE,
        onBackCompleted = { topLevelDestination = TopLevelDestination.WORKSPACE },
    )

    // Filtered files (memoized on snapshot.files + searchQuery + activeFilter)
    val visibleFiles = remember(snapshot.files, searchQuery, activeFilter) {
        val trimmed = searchQuery.trim().lowercase()
        snapshot.files.filter { row ->
            activeFilter.matches(row) && (
                trimmed.isEmpty() ||
                    row.filename.lowercase().contains(trimmed) ||
                    row.directory.lowercase().contains(trimmed) ||
                    (row.albumLabel?.lowercase()?.contains(trimmed) == true)
                )
        }
    }

    val currentInspectedPath = (workspaceBackStack.lastOrNull() as? TrackInspectorPaneKey)?.stagedPath

    val idle = !snapshot.isProcessing
    val hasFiles = snapshot.totalFiles > 0

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .audioDropTarget(
                onHoverChanged = { isExternalDragHovering = it },
                onDropDragEvent = { dragEvent ->
                    val accepted = onExternalDrop(dragEvent)
                    if (accepted) {
                        topLevelDestination = TopLevelDestination.WORKSPACE
                    }
                    accepted
                },
            )
            // Global modified keyboard shortcuts (1:1 parity with MainActivity.onProvideKeyboardShortcuts)
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val primaryMod = event.isCtrlPressed || event.isMetaPressed
                if (!primaryMod || event.isAltPressed) return@onPreviewKeyEvent false

                when (event.key) {
                    Key.O -> {
                        if (idle) {
                            if (event.isShiftPressed) onAddFolder(true) else onAddFiles()
                        }
                        true
                    }
                    Key.F -> {
                        if (!event.isShiftPressed) {
                            topLevelDestination = TopLevelDestination.WORKSPACE
                            if (runCatching { searchFocusRequester.requestFocus() }.isFailure) {
                                pendingSearchFocus = true
                            }
                            true
                        } else {
                            false
                        }
                    }
                    Key.A -> {
                        if (!event.isShiftPressed && !isSearchFocused && topLevelDestination == TopLevelDestination.WORKSPACE) {
                            if (idle && hasFiles) {
                                onRunAction(EngineAction.SELECT_ALL, 0, 0)
                            }
                            true
                        } else {
                            false
                        }
                    }
                    Key.R -> {
                        if (idle && hasFiles) {
                            val act = if (event.isShiftPressed) {
                                EngineAction.ALBUM_ANALYSIS
                            } else {
                                EngineAction.TRACK_ANALYSIS
                            }
                            onRunAction(act, 0, 0)
                        }
                        true
                    }
                    Key.G -> {
                        if (idle && hasFiles) {
                            val act = if (event.isShiftPressed) {
                                EngineAction.APPLY_ALBUM_GAIN
                            } else {
                                EngineAction.APPLY_TRACK_GAIN
                            }
                            onRunAction(act, 0, 0)
                        }
                        true
                    }
                    Key.Z -> {
                        if (!event.isShiftPressed && !isSearchFocused && idle && hasFiles) {
                            onRunAction(EngineAction.UNDO, 0, 0)
                            true
                        } else {
                            false
                        }
                    }
                    Key.One, Key.NumPad1 -> {
                        topLevelDestination = TopLevelDestination.WORKSPACE
                        true
                    }
                    Key.Two, Key.NumPad2 -> {
                        topLevelDestination = TopLevelDestination.ALBUMS
                        true
                    }
                    Key.Three, Key.NumPad3 -> {
                        topLevelDestination = TopLevelDestination.SETTINGS
                        true
                    }
                    Key.Slash -> {
                        showShortcutsDialog = true
                        true
                    }
                    else -> false
                }
            }
            // Bubble-phase unmodified keys (never intercepts focused TextField input!)
            .onKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                if (event.isCtrlPressed || event.isMetaPressed || event.isAltPressed) return@onKeyEvent false

                when (event.key) {
                    Key.Delete, Key.Backspace -> {
                        if (!isSearchFocused &&
                            topLevelDestination == TopLevelDestination.WORKSPACE &&
                            idle &&
                            snapshot.selectedCount > 0
                        ) {
                            onRunAction(EngineAction.REMOVE_SELECTED, 0, 0)
                            true
                        } else {
                            false
                        }
                    }
                    Key.Escape -> {
                        when {
                            isSearchFocused -> {
                                if (searchQuery.isNotEmpty()) {
                                    searchQuery = ""
                                } else {
                                    focusManager.clearFocus()
                                    runCatching { rootFocusRequester.requestFocus() }
                                }
                                true
                            }
                            snapshot.selectedCount > 0 -> {
                                onRunAction(EngineAction.CLEAR_SELECTION, 0, 0)
                                true
                            }
                            else -> false
                        }
                    }
                    else -> false
                }
            }
            .testTag(APP_ROOT_TAG)
            .let { mod ->
                mod
                    .then(androidx.compose.ui.Modifier.focusRequester(rootFocusRequester))
                    .then(androidx.compose.ui.Modifier.focusTarget())
            },
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Custom Googlebook / Android Desktop Window Caption Header
            GooglebookCaptionBar(
                metrics = captionMetrics,
                snapshot = snapshot,
                searchQuery = searchQuery,
                onSearchQueryChange = { searchQuery = it },
                searchFocusRequester = searchFocusRequester,
                isCompactWidth = isCompactWidth,
                viewMode = viewMode,
                onToggleViewMode = {
                    viewMode = if (viewMode == WorkspaceViewMode.TABLE) {
                        WorkspaceViewMode.CARDS
                    } else {
                        WorkspaceViewMode.TABLE
                    }
                },
                isInspectorVisible = isSideBySidePane && isDesktopInspectorEnabled,
                onToggleInspector = {
                    val nextEnabled = !isDesktopInspectorEnabled
                    isDesktopInspectorEnabled = nextEnabled
                    if (!nextEnabled) {
                        workspaceBackStack.removeAll { it is TrackInspectorPaneKey }
                    } else {
                        val candidate = snapshot.files.firstOrNull { it.selected } ?: snapshot.files.firstOrNull()
                        if (candidate != null && workspaceBackStack.none { it is TrackInspectorPaneKey }) {
                            workspaceBackStack.add(TrackInspectorPaneKey(candidate.stagedPath))
                        }
                    }
                },
                onShowShortcuts = { showShortcutsDialog = true },
                onShowAbout = { showAboutDialog = true },
                onSearchFocusChanged = { isSearchFocused = it },
            )

            // Adaptive NavigationSuiteScaffold (NavigationRail on Googlebooks/Tablets/Foldables, NavigationBar on Phones)
            // Note per `edge-to-edge` skill: never apply safeDrawingPadding to NavigationSuiteScaffold's parent!
            val workspaceLabel = stringResource(R.string.nav_workspace)
            val albumsLabel = stringResource(R.string.nav_albums)
            val settingsLabel = stringResource(R.string.nav_settings)

            NavigationSuiteScaffold(
                state = navSuiteState,
                navigationSuiteItems = {
                    item(
                        selected = topLevelDestination == TopLevelDestination.WORKSPACE,
                        onClick = { topLevelDestination = TopLevelDestination.WORKSPACE },
                        icon = {
                            ExpressiveTooltipBox(tooltip = "$workspaceLabel (Ctrl+1)") {
                                BadgedBox(
                                    badge = {
                                        if (snapshot.totalFiles > 0) {
                                            Badge {
                                                Text(snapshot.totalFiles.toString())
                                            }
                                        }
                                    },
                                ) {
                                    Icon(
                                        imageVector = if (topLevelDestination == TopLevelDestination.WORKSPACE) {
                                            Icons.Filled.GraphicEq
                                        } else {
                                            Icons.Outlined.GraphicEq
                                        },
                                        contentDescription = workspaceLabel,
                                    )
                                }
                            }
                        },
                        label = { Text(workspaceLabel, maxLines = 1, softWrap = false) },
                        modifier = Modifier.pointerHoverIcon(PointerIcon.Hand),
                    )

                    item(
                        selected = topLevelDestination == TopLevelDestination.ALBUMS,
                        onClick = { topLevelDestination = TopLevelDestination.ALBUMS },
                        icon = {
                            ExpressiveTooltipBox(tooltip = "$albumsLabel (Ctrl+2)") {
                                BadgedBox(
                                    badge = {
                                        if (albumGroups.isNotEmpty()) {
                                            Badge {
                                                Text(albumGroups.size.toString())
                                            }
                                        }
                                    },
                                ) {
                                    Icon(
                                        imageVector = if (topLevelDestination == TopLevelDestination.ALBUMS) {
                                            Icons.Filled.Album
                                        } else {
                                            Icons.Outlined.Album
                                        },
                                        contentDescription = albumsLabel,
                                    )
                                }
                            }
                        },
                        label = { Text(albumsLabel, maxLines = 1, softWrap = false) },
                        modifier = Modifier.pointerHoverIcon(PointerIcon.Hand),
                    )

                    item(
                        selected = topLevelDestination == TopLevelDestination.SETTINGS,
                        onClick = { topLevelDestination = TopLevelDestination.SETTINGS },
                        icon = {
                            ExpressiveTooltipBox(tooltip = "$settingsLabel (Ctrl+3)") {
                                Icon(
                                    imageVector = if (topLevelDestination == TopLevelDestination.SETTINGS) {
                                        Icons.Filled.Settings
                                    } else {
                                        Icons.Outlined.Settings
                                    },
                                    contentDescription = settingsLabel,
                                )
                            }
                        },
                        label = { Text(settingsLabel, maxLines = 1, softWrap = false) },
                        modifier = Modifier.pointerHoverIcon(PointerIcon.Hand),
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                when (topLevelDestination) {
                    TopLevelDestination.WORKSPACE -> {
                        Column(modifier = Modifier.fillMaxSize()) {
                            ExpressiveWorkflowRibbon(
                                snapshot = snapshot,
                                isCompactWidth = isCompactWidth,
                                searchQuery = searchQuery,
                                onSearchQueryChange = { searchQuery = it },
                                searchFocusRequester = searchFocusRequester,
                                onAddFiles = onAddFiles,
                                onAddFolder = onAddFolder,
                                onRunAction = { action -> onRunAction(action, 0, 0) },
                                onOpenManualGain = { showManualGainDialog = true },
                                onOpenChannelGain = { showChannelGainDialog = true },
                                onOpenDeleteTagsConfirm = { showDeleteTagsConfirm = true },
                                onOpenTargetDialog = { showTargetDialog = true },
                                onUpdateSettings = onUpdateSettings,
                                activeFilter = activeFilter,
                                onSelectFilter = { activeFilter = it },
                                onSearchFocusChanged = { isSearchFocused = it },
                            )

                            // Navigation 3 Multi-Pane Workspace (ListDetailSceneStrategy)
                            NavDisplay(
                                backStack = workspaceBackStack,
                                onBack = {
                                    if (workspaceBackStack.size > 1) {
                                        workspaceBackStack.removeLastOrNull()
                                    }
                                },
                                sceneStrategies = listOf(listDetailStrategy),
                                entryProvider = entryProvider {
                                    entry<FileListPaneKey>(
                                        metadata = ListDetailSceneStrategy.listPane(
                                            detailPlaceholder = {
                                                InspectorPlaceholderPane()
                                            },
                                        ) + ListDetailSceneStrategy.preferredPaneSize(0.60f, 1.0f),
                                    ) {
                                        WorkspaceFilesContent(
                                            snapshot = snapshot,
                                            visibleFiles = visibleFiles,
                                            viewMode = viewMode,
                                            inspectedPath = currentInspectedPath,
                                            onAddFiles = onAddFiles,
                                            onAddFolder = onAddFolder,
                                            onClickRow = onClickRow,
                                            onInspectRow = { row ->
                                                if (!isMultiPaneCapable || isDesktopInspectorEnabled) {
                                                    workspaceBackStack.removeAll { it is TrackInspectorPaneKey }
                                                    workspaceBackStack.add(TrackInspectorPaneKey(row.stagedPath))
                                                }
                                            },
                                            onToggleSort = onToggleSort,
                                            onRunAction = { action -> onRunAction(action, 0, 0) },
                                            onRevealFile = onRevealFile,
                                            onToggleFilenameOnly = { only ->
                                                onUpdateSettings(snapshot.settings.copy(showFilenameOnly = only))
                                            },
                                            clipDataBuilder = clipDataBuilder,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    }

                                    entry<TrackInspectorPaneKey>(
                                        metadata = ListDetailSceneStrategy.detailPane() +
                                            ListDetailSceneStrategy.preferredPaneSize(0.40f, 1.0f),
                                    ) { key ->
                                        val row = snapshot.files.firstOrNull { it.stagedPath == key.stagedPath }
                                        if (row == null) {
                                            LaunchedEffect(key.stagedPath) {
                                                workspaceBackStack.removeAll {
                                                    it is TrackInspectorPaneKey && it.stagedPath == key.stagedPath
                                                }
                                            }
                                            InspectorPlaceholderPane()
                                        } else {
                                            TrackInspectorPane(
                                                row = row,
                                                snapshot = snapshot,
                                                isSideBySidePane = isSideBySidePane,
                                                onBack = {
                                                    workspaceBackStack.removeAll { it is TrackInspectorPaneKey }
                                                },
                                                onCloseDesktopInspector = {
                                                    isDesktopInspectorEnabled = false
                                                    workspaceBackStack.removeAll { it is TrackInspectorPaneKey }
                                                },
                                                onRunAction = { action -> onRunAction(action, 0, 0) },
                                                onRevealFile = onRevealFile,
                                            )
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                            )

                            ExpressiveStatusBar(
                                snapshot = snapshot,
                                filteredCount = visibleFiles.size,
                                onCancelWork = { onRunAction(EngineAction.CANCEL_WORK, 0, 0) },
                                modifier = if (!isCompactWidth) Modifier.navigationBarsPadding() else Modifier,
                            )
                        }
                    }

                    TopLevelDestination.ALBUMS -> {
                        AlbumsOverviewScreen(
                            snapshot = snapshot,
                            albumGroups = albumGroups,
                            onUpdateSettings = onUpdateSettings,
                            onSelectGroupInWorkspace = { indices ->
                                onSetSelection(indices.toIntArray())
                                topLevelDestination = TopLevelDestination.WORKSPACE
                            },
                            onRunAlbumAnalysis = { onRunAction(EngineAction.ALBUM_ANALYSIS, 0, 0) },
                            onApplyAlbumGain = { onRunAction(EngineAction.APPLY_ALBUM_GAIN, 0, 0) },
                        )
                    }

                    TopLevelDestination.SETTINGS -> {
                        NormalizationSettingsScreen(
                            snapshot = snapshot,
                            themePreference = themePreference,
                            useDynamicColor = useDynamicColor,
                            onThemePreferenceChange = onThemePreferenceChange,
                            onDynamicColorChange = onDynamicColorChange,
                            onUpdateSettings = onUpdateSettings,
                            onOpenTargetDialog = { showTargetDialog = true },
                        )
                    }
                }
            }
        }

        // Visual Drop Scrim Overlay during external Googlebook Files drag-over
        AnimatedVisibility(
            visible = isExternalDragHovering,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.42f))
                    .padding(24.dp),
            ) {
                Surface(
                    shape = MaterialTheme.shapes.extraLarge,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    tonalElevation = 8.dp,
                    modifier = Modifier.border(
                        width = 3.dp,
                        color = MaterialTheme.colorScheme.primary,
                        shape = MaterialTheme.shapes.extraLarge,
                    ),
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(horizontal = 36.dp, vertical = 28.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.FileUpload,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(48.dp),
                        )
                        Text(
                            text = "Drop Audio Files or Folders to Import",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = "Supports MP3, M4A, and AAC files with lossless ReplayGain & EBU R128 normalization",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }

    // Responsive Material 3 Expressive Dialogs
    if (showManualGainDialog) {
        ManualGainDialog(
            targetFileCount = snapshot.targetActionCount,
            onDismiss = { showManualGainDialog = false },
            onConfirmSteps = { steps ->
                showManualGainDialog = false
                onRunAction(EngineAction.APPLY_MANUAL_GAIN, steps, 0)
            },
        )
    }

    if (showChannelGainDialog) {
        ChannelGainDialog(
            targetFileCount = snapshot.targetActionCount,
            onDismiss = { showChannelGainDialog = false },
            onConfirmChannelSteps = { ch, steps ->
                showChannelGainDialog = false
                onRunAction(EngineAction.APPLY_CHANNEL_GAIN, ch, steps)
            },
        )
    }

    if (showTargetDialog) {
        TargetLoudnessDialog(
            settings = snapshot.settings,
            unitLabel = snapshot.unitLabel,
            onDismiss = { showTargetDialog = false },
            onSaveTargetVolume = { targetRg1 ->
                showTargetDialog = false
                onUpdateSettings(snapshot.settings.copy(targetVolume = targetRg1))
            },
        )
    }

    if (showDeleteTagsConfirm) {
        DeleteTagsConfirmDialog(
            targetFileCount = snapshot.targetActionCount,
            onDismiss = { showDeleteTagsConfirm = false },
            onConfirmDelete = {
                showDeleteTagsConfirm = false
                onRunAction(EngineAction.DELETE_TAGS, 0, 0)
            },
        )
    }

    if (showShortcutsDialog) {
        KeyboardShortcutsDialog(
            onDismiss = { showShortcutsDialog = false },
        )
    }

    if (showAboutDialog) {
        AboutMp3rgainDialog(
            version = snapshot.version,
            onDismiss = { showAboutDialog = false },
        )
    }
}
