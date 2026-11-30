package ninja.tyna.mp3rgain.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.AutoGraph
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ClearAll
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Equalizer
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.TableRows
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.SplitButtonLayout
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ninja.tyna.mp3rgain.R
import ninja.tyna.mp3rgain.model.AlbumGroupingUi
import ninja.tyna.mp3rgain.model.AnalysisModeUi
import ninja.tyna.mp3rgain.model.EngineAction
import ninja.tyna.mp3rgain.model.EngineSnapshot
import ninja.tyna.mp3rgain.model.NormalizationSettings
import ninja.tyna.mp3rgain.model.QuickFilter
import ninja.tyna.mp3rgain.model.WorkspaceViewMode
import ninja.tyna.mp3rgain.ui.adaptive.CaptionBarMetrics
import ninja.tyna.mp3rgain.ui.adaptive.DesktopIconButton
import ninja.tyna.mp3rgain.ui.adaptive.ExpressiveTooltipBox
import ninja.tyna.mp3rgain.ui.adaptive.WaitPointerIcon
import ninja.tyna.mp3rgain.ui.adaptive.desktopFocusRing
import ninja.tyna.mp3rgain.ui.theme.TabularNumericStyle

const val CAPTION_BAR_TAG = "mp3rgain_caption_bar"
const val CAPTION_TRAILING_ACTION_TAG = "mp3rgain_caption_trailing_action"
const val SEARCH_FIELD_TAG = "mp3rgain_search_field"

/**
 * Googlebook / Android Desktop custom caption bar header.
 * Respects dynamic [CaptionBarMetrics] (`startReserve` / `endReserve` >= 144.dp
 * on desktop windows, `topStatusInset` on fullscreen tablets/phones).
 */
@OptIn(
    androidx.compose.ui.ExperimentalComposeUiApi::class,
    androidx.compose.ui.ExperimentalMediaQueryApi::class,
)
@Composable
fun GooglebookCaptionBar(
    metrics: CaptionBarMetrics,
    snapshot: EngineSnapshot,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    searchFocusRequester: FocusRequester,
    isCompactWidth: Boolean,
    viewMode: WorkspaceViewMode,
    onToggleViewMode: () -> Unit,
    isInspectorVisible: Boolean,
    onToggleInspector: () -> Unit,
    onShowShortcuts: () -> Unit,
    onShowAbout: () -> Unit,
    onSearchFocusChanged: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val useOverflowMenu by androidx.compose.ui.derivedMediaQuery {
        (windowWidth - metrics.startReserve - metrics.endReserve) < 310.dp
    }
    var overflowExpanded by rememberSaveable { mutableStateOf(false) }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 1.dp,
        modifier = modifier
            .fillMaxWidth()
            .height(metrics.height)
            .testTag(CAPTION_BAR_TAG),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    top = metrics.topStatusInset,
                    start = metrics.startReserve + 12.dp,
                    end = metrics.endReserve + 8.dp,
                ),
        ) {
            // Brand emblem + title
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = if (useOverflowMenu) Modifier.weight(1f) else Modifier,
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(if (useOverflowMenu) 28.dp else 32.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Equalizer,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(if (useOverflowMenu) 17.dp else 19.dp),
                    )
                }
                Column {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!isCompactWidth && !useOverflowMenu) {
                        val subtitle = buildString {
                            append(snapshot.settings.modeEnum.shortLabel)
                            append(" • ")
                            append("%.1f %s".format(snapshot.settings.displayedTarget, snapshot.unitLabel))
                            if (snapshot.settings.dryRun) append(" • Dry run")
                        }
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }

            // Desktop search/filter pill (hidden on compact / ultra-narrow windows where toolbar hosts search)
            if (!isCompactWidth && !useOverflowMenu) {
                Spacer(Modifier.width(8.dp))
                CompactSearchPill(
                    query = searchQuery,
                    onQueryChange = onSearchQueryChange,
                    focusRequester = searchFocusRequester,
                    onSearchFocusChanged = onSearchFocusChanged,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .widthIn(min = 180.dp, max = 360.dp),
                )
            }

            if (!useOverflowMenu) {
                Spacer(Modifier.weight(1f))

                // Quick window controls (all >= 48x48dp with hover tooltips & focus rings)
                DesktopIconButton(
                    tooltip = stringResource(R.string.cd_toggle_view_mode),
                    onClick = onToggleViewMode,
                    selected = viewMode == WorkspaceViewMode.CARDS,
                ) {
                    Icon(
                        imageVector = if (viewMode == WorkspaceViewMode.TABLE) {
                            Icons.Outlined.GridView
                        } else {
                            Icons.Outlined.TableRows
                        },
                        contentDescription = stringResource(R.string.cd_toggle_view_mode),
                    )
                }

                if (!isCompactWidth) {
                    DesktopIconButton(
                        tooltip = stringResource(R.string.cd_toggle_inspector),
                        onClick = onToggleInspector,
                        selected = isInspectorVisible,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Tune,
                            contentDescription = stringResource(R.string.cd_toggle_inspector),
                        )
                    }
                }

                DesktopIconButton(
                    tooltip = stringResource(R.string.cd_keyboard_shortcuts) + " (Ctrl+?)",
                    onClick = onShowShortcuts,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Keyboard,
                        contentDescription = stringResource(R.string.cd_keyboard_shortcuts),
                    )
                }

                DesktopIconButton(
                    tooltip = stringResource(R.string.cd_about_app),
                    onClick = onShowAbout,
                    modifier = Modifier.testTag(CAPTION_TRAILING_ACTION_TAG),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = stringResource(R.string.cd_about_app),
                    )
                }
            } else {
                // Ultra-narrow desktop freeform resize (< 310dp after 144dp window-controls reserve):
                // collapse actions into one >=48dp overflow button so nothing clips or overlaps window controls.
                Box {
                    DesktopIconButton(
                        tooltip = "More window actions",
                        onClick = { overflowExpanded = true },
                        modifier = Modifier.testTag(CAPTION_TRAILING_ACTION_TAG),
                    ) {
                        Icon(
                            imageVector = androidx.compose.material.icons.Icons.Outlined.Tune,
                            contentDescription = "More window actions",
                        )
                    }
                    DropdownMenu(
                        expanded = overflowExpanded,
                        onDismissRequest = { overflowExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.cd_toggle_view_mode)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (viewMode == WorkspaceViewMode.TABLE) {
                                        Icons.Outlined.GridView
                                    } else {
                                        Icons.Outlined.TableRows
                                    },
                                    contentDescription = null,
                                )
                            },
                            onClick = {
                                overflowExpanded = false
                                onToggleViewMode()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.cd_keyboard_shortcuts)) },
                            leadingIcon = { Icon(Icons.Outlined.Keyboard, contentDescription = null) },
                            onClick = {
                                overflowExpanded = false
                                onShowShortcuts()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.cd_about_app)) },
                            leadingIcon = { Icon(Icons.Outlined.Info, contentDescription = null) },
                            onClick = {
                                overflowExpanded = false
                                onShowAbout()
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CompactSearchPill(
    query: String,
    onQueryChange: (String) -> Unit,
    focusRequester: FocusRequester,
    onSearchFocusChanged: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val searchDescription = stringResource(R.string.cd_search_files)

    androidx.compose.runtime.DisposableEffect(isFocused) {
        onSearchFocusChanged(isFocused)
        onDispose { onSearchFocusChanged(false) }
    }

    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.72f),
        modifier = modifier
            .heightIn(min = 40.dp)
            .then(
                if (isFocused) {
                    Modifier.border(2.dp, MaterialTheme.colorScheme.primary, CircleShape)
                } else {
                    Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), CircleShape)
                }
            ),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 14.dp, end = 4.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Box(
                contentAlignment = Alignment.CenterStart,
                modifier = Modifier.weight(1f),
            ) {
                if (query.isEmpty()) {
                    Text(
                        text = "Search tracks or folders",
                        style = TextStyle(
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Clip,
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    interactionSource = interactionSource,
                    textStyle = TextStyle(
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .semantics { contentDescription = searchDescription }
                        .testTag(SEARCH_FIELD_TAG),
                )
            }
            if (query.isNotEmpty()) {
                DesktopIconButton(
                    tooltip = stringResource(R.string.cd_clear_search),
                    onClick = { onQueryChange("") },
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = stringResource(R.string.cd_clear_search),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

/**
 * Material 3 Expressive 3-step workflow ribbon:
 * 1. Add Files / Folder (`SplitButtonLayout`)
 * 2. Track / Album Analysis (`SplitButtonLayout`)
 * 3. Apply Track / Album / Manual / Channel Gain + Undo (`SplitButtonLayout`)
 */
@OptIn(
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalMaterial3Api::class,
    ExperimentalLayoutApi::class,
)
@Composable
fun ExpressiveWorkflowRibbon(
    snapshot: EngineSnapshot,
    isCompactWidth: Boolean,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    searchFocusRequester: FocusRequester,
    onAddFiles: () -> Unit,
    onAddFolder: (recursive: Boolean) -> Unit,
    onRunAction: (EngineAction) -> Unit,
    onOpenManualGain: () -> Unit,
    onOpenChannelGain: () -> Unit,
    onOpenDeleteTagsConfirm: () -> Unit,
    onOpenTargetDialog: () -> Unit,
    onUpdateSettings: (NormalizationSettings) -> Unit,
    activeFilter: QuickFilter,
    onSelectFilter: (QuickFilter) -> Unit,
    onSearchFocusChanged: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val idle = !snapshot.isProcessing
    val hasFiles = snapshot.totalFiles > 0
    val settings = snapshot.settings

    var importMenuExpanded by rememberSaveable { mutableStateOf(false) }
    var analyzeMenuExpanded by rememberSaveable { mutableStateOf(false) }
    var applyMenuExpanded by rememberSaveable { mutableStateOf(false) }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            if (isCompactWidth) {
                CompactSearchPill(
                    query = searchQuery,
                    onQueryChange = onSearchQueryChange,
                    focusRequester = searchFocusRequester,
                    onSearchFocusChanged = onSearchFocusChanged,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            // Primary Material 3 Expressive SplitButton Action Bar (horizontally scrollable on narrow screens
            // so buttons never wrap character-by-character on 360dp phones!)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
            ) {
                // Step 1: Import SplitButton
                Box {
                    val rotation by animateFloatAsState(
                        targetValue = if (importMenuExpanded) 180f else 0f,
                        label = "ImportChevron",
                    )
                    SplitButtonLayout(
                        leadingButton = {
                            ExpressiveTooltipBox(tooltip = "Add audio files (Ctrl+O)") {
                                SplitButtonDefaults.LeadingButton(
                                    onClick = onAddFiles,
                                    enabled = idle,
                                    colors = ButtonDefaults.filledTonalButtonColors(),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .pointerHoverIcon(if (idle) PointerIcon.Hand else PointerIcon.Default),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(SplitButtonDefaults.LeadingIconSize),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text("Add Files", maxLines = 1, softWrap = false)
                                }
                            }
                        },
                        trailingButton = {
                            val desc = stringResource(R.string.cd_add_files_more)
                            ExpressiveTooltipBox(tooltip = desc) {
                                SplitButtonDefaults.TrailingButton(
                                    checked = importMenuExpanded,
                                    onCheckedChange = { importMenuExpanded = it },
                                    enabled = idle,
                                    colors = ButtonDefaults.filledTonalButtonColors(),
                                    modifier = Modifier
                                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                        .semantics { contentDescription = desc }
                                        .pointerHoverIcon(if (idle) PointerIcon.Hand else PointerIcon.Default),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.KeyboardArrowDown,
                                        contentDescription = null,
                                        modifier = Modifier
                                            .size(SplitButtonDefaults.TrailingIconSize)
                                            .graphicsLayer { rotationZ = rotation },
                                    )
                                }
                            }
                        },
                    )
                    DropdownMenu(
                        expanded = importMenuExpanded,
                        onDismissRequest = { importMenuExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text("Add Folder (with subfolders)") },
                            leadingIcon = { Icon(Icons.Outlined.CreateNewFolder, contentDescription = null) },
                            trailingIcon = { Text("Ctrl+Shift+O", style = MaterialTheme.typography.labelSmall) },
                            onClick = {
                                importMenuExpanded = false
                                onAddFolder(true)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Add Folder (top-level only)") },
                            leadingIcon = { Icon(Icons.Outlined.FolderOpen, contentDescription = null) },
                            onClick = {
                                importMenuExpanded = false
                                onAddFolder(false)
                            },
                        )
                        if (hasFiles) {
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("Clear File List") },
                                leadingIcon = { Icon(Icons.Outlined.ClearAll, contentDescription = null) },
                                onClick = {
                                    importMenuExpanded = false
                                    onRunAction(EngineAction.CLEAR_FILES)
                                },
                            )
                        }
                    }
                }

                // Step 2: Analyze SplitButton
                Box {
                    val canAnalyze = idle && hasFiles
                    val rotation by animateFloatAsState(
                        targetValue = if (analyzeMenuExpanded) 180f else 0f,
                        label = "AnalyzeChevron",
                    )
                    SplitButtonLayout(
                        leadingButton = {
                            ExpressiveTooltipBox(
                                tooltip = if (canAnalyze) "Analyze track loudness (Ctrl+R)" else "Add audio files first",
                            ) {
                                SplitButtonDefaults.LeadingButton(
                                    onClick = { onRunAction(EngineAction.TRACK_ANALYSIS) },
                                    enabled = canAnalyze,
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    ),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .pointerHoverIcon(if (canAnalyze) PointerIcon.Hand else PointerIcon.Default),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Analytics,
                                        contentDescription = null,
                                        modifier = Modifier.size(SplitButtonDefaults.LeadingIconSize),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text("Track Analysis", maxLines = 1, softWrap = false)
                                }
                            }
                        },
                        trailingButton = {
                            val desc = stringResource(R.string.cd_analyze_more)
                            ExpressiveTooltipBox(tooltip = desc) {
                                SplitButtonDefaults.TrailingButton(
                                    checked = analyzeMenuExpanded,
                                    onCheckedChange = { analyzeMenuExpanded = it },
                                    enabled = canAnalyze,
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    ),
                                    modifier = Modifier
                                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                        .semantics { contentDescription = desc }
                                        .pointerHoverIcon(if (canAnalyze) PointerIcon.Hand else PointerIcon.Default),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.KeyboardArrowDown,
                                        contentDescription = null,
                                        modifier = Modifier
                                            .size(SplitButtonDefaults.TrailingIconSize)
                                            .graphicsLayer { rotationZ = rotation },
                                    )
                                }
                            }
                        },
                    )
                    DropdownMenu(
                        expanded = analyzeMenuExpanded,
                        onDismissRequest = { analyzeMenuExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text("Album Analysis") },
                            leadingIcon = { Icon(Icons.Outlined.Album, contentDescription = null) },
                            trailingIcon = { Text("Ctrl+Shift+R", style = MaterialTheme.typography.labelSmall) },
                            onClick = {
                                analyzeMenuExpanded = false
                                onRunAction(EngineAction.ALBUM_ANALYSIS)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Find Max Amplitude (Headroom)") },
                            leadingIcon = { Icon(Icons.Outlined.Speed, contentDescription = null) },
                            onClick = {
                                analyzeMenuExpanded = false
                                onRunAction(EngineAction.FIND_MAX_AMPLITUDE)
                            },
                        )
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text("Check Stored ReplayGain Tags") },
                            leadingIcon = { Icon(Icons.Outlined.LocalOffer, contentDescription = null) },
                            onClick = {
                                analyzeMenuExpanded = false
                                onRunAction(EngineAction.CHECK_STORED_TAGS)
                            },
                        )
                    }
                }

                // Album Analysis direct button on wider windows for 1-click desktop parity
                if (!isCompactWidth) {
                    val canAnalyze = idle && hasFiles
                    ExpressiveTooltipBox(tooltip = "Analyze album loudness (Ctrl+Shift+R)") {
                        OutlinedButton(
                            onClick = { onRunAction(EngineAction.ALBUM_ANALYSIS) },
                            enabled = canAnalyze,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .pointerHoverIcon(if (canAnalyze) PointerIcon.Hand else PointerIcon.Default),
                        ) {
                            Icon(Icons.Outlined.Album, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Album Analysis", maxLines = 1, softWrap = false)
                        }
                    }
                }

                // Step 3: Emphasized Primary Apply Gain SplitButton
                Box {
                    val canApply = idle && hasFiles
                    val rotation by animateFloatAsState(
                        targetValue = if (applyMenuExpanded) 180f else 0f,
                        label = "ApplyChevron",
                    )
                    SplitButtonLayout(
                        leadingButton = {
                            ExpressiveTooltipBox(
                                tooltip = if (canApply) "Losslessly apply track gain (Ctrl+G)" else "Add and analyze tracks first",
                            ) {
                                SplitButtonDefaults.LeadingButton(
                                    onClick = { onRunAction(EngineAction.APPLY_TRACK_GAIN) },
                                    enabled = canApply,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .pointerHoverIcon(if (canApply) PointerIcon.Hand else PointerIcon.Default),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.AutoGraph,
                                        contentDescription = null,
                                        modifier = Modifier.size(SplitButtonDefaults.LeadingIconSize),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = if (settings.dryRun) "Preview Track Gain" else "Apply Track Gain",
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                            }
                        },
                        trailingButton = {
                            val desc = stringResource(R.string.cd_apply_more)
                            ExpressiveTooltipBox(tooltip = desc) {
                                SplitButtonDefaults.TrailingButton(
                                    checked = applyMenuExpanded,
                                    onCheckedChange = { applyMenuExpanded = it },
                                    enabled = canApply,
                                    modifier = Modifier
                                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                        .semantics { contentDescription = desc }
                                        .pointerHoverIcon(if (canApply) PointerIcon.Hand else PointerIcon.Default),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.KeyboardArrowDown,
                                        contentDescription = null,
                                        modifier = Modifier
                                            .size(SplitButtonDefaults.TrailingIconSize)
                                            .graphicsLayer { rotationZ = rotation },
                                    )
                                }
                            }
                        },
                    )
                    DropdownMenu(
                        expanded = applyMenuExpanded,
                        onDismissRequest = { applyMenuExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text(if (settings.dryRun) "Preview Album Gain" else "Apply Album Gain") },
                            leadingIcon = { Icon(Icons.Outlined.Album, contentDescription = null) },
                            trailingIcon = { Text("Ctrl+Shift+G", style = MaterialTheme.typography.labelSmall) },
                            onClick = {
                                applyMenuExpanded = false
                                onRunAction(EngineAction.APPLY_ALBUM_GAIN)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Apply Manual Gain Steps…") },
                            leadingIcon = { Icon(Icons.Outlined.Tune, contentDescription = null) },
                            onClick = {
                                applyMenuExpanded = false
                                onOpenManualGain()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Apply Channel Gain (MP3)…") },
                            leadingIcon = { Icon(Icons.Outlined.Equalizer, contentDescription = null) },
                            onClick = {
                                applyMenuExpanded = false
                                onOpenChannelGain()
                            },
                        )
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = {
                                Text(if (snapshot.selectedCount > 0) "Undo Selected Gain" else "Undo All Gain")
                            },
                            leadingIcon = { Icon(Icons.AutoMirrored.Outlined.Undo, contentDescription = null) },
                            trailingIcon = { Text("Ctrl+Z", style = MaterialTheme.typography.labelSmall) },
                            onClick = {
                                applyMenuExpanded = false
                                onRunAction(EngineAction.UNDO)
                            },
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (snapshot.selectedCount > 0) {
                                        "Delete Stored Tags (Selected)…"
                                    } else {
                                        "Delete Stored Tags (All)…"
                                    },
                                    color = MaterialTheme.colorScheme.error,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    Icons.Outlined.DeleteOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            },
                            onClick = {
                                applyMenuExpanded = false
                                onOpenDeleteTagsConfirm()
                            },
                        )
                    }
                }

                if (!isCompactWidth) {
                    val canApply = idle && hasFiles
                    ExpressiveTooltipBox(tooltip = "Losslessly apply album gain (Ctrl+Shift+G)") {
                        OutlinedButton(
                            onClick = { onRunAction(EngineAction.APPLY_ALBUM_GAIN) },
                            enabled = canApply,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .pointerHoverIcon(if (canApply) PointerIcon.Hand else PointerIcon.Default),
                        ) {
                            Text(
                                text = if (settings.dryRun) "Preview Album Gain" else "Apply Album Gain",
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }

                    DesktopIconButton(
                        tooltip = "Undo gain changes (Ctrl+Z)",
                        onClick = { onRunAction(EngineAction.UNDO) },
                        enabled = canApply,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.Undo,
                            contentDescription = stringResource(R.string.shortcut_undo_gain),
                        )
                    }
                }
            }

            // Secondary Controls Bar: Mode Segmented Selector, Target Loudness Stepper, Grouping & Quick Filters
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
            ) {
                // Mode selector (RG 1.0 / RG 2.0 / R128)
                SingleChoiceSegmentedButtonRow {
                    AnalysisModeUi.entries.forEachIndexed { idx, mode ->
                        val active = settings.modeEnum == mode
                        SegmentedButton(
                            selected = active,
                            onClick = {
                                if (!active && idle) {
                                    onUpdateSettings(settings.copy(analysisMode = mode.id))
                                }
                            },
                            enabled = idle,
                            shape = SegmentedButtonDefaults.itemShape(
                                index = idx,
                                count = AnalysisModeUi.entries.size,
                            ),
                            modifier = Modifier
                                .widthIn(min = 116.dp)
                                .heightIn(min = 48.dp)
                                .pointerHoverIcon(if (idle) PointerIcon.Hand else PointerIcon.Default),
                        ) {
                            Text(mode.shortLabel, maxLines = 1, softWrap = false)
                        }
                    }
                }

                // Target Loudness Stepper (- / 89.0 dB / +)
                TargetLoudnessPill(
                    settings = settings,
                    unitLabel = snapshot.unitLabel,
                    enabled = idle,
                    onAdjustDelta = { delta ->
                        val next = (settings.targetVolume + delta).coerceIn(75.0, 100.0)
                        onUpdateSettings(settings.copy(targetVolume = next))
                    },
                    onOpenExactDialog = onOpenTargetDialog,
                )

                // Album Grouping Segmented Selector (on medium/wide layouts)
                if (!isCompactWidth) {
                    SingleChoiceSegmentedButtonRow {
                        AlbumGroupingUi.entries.forEachIndexed { idx, grp ->
                            val active = settings.groupingEnum == grp
                            SegmentedButton(
                                selected = active,
                                onClick = {
                                    if (!active && idle) {
                                        onUpdateSettings(settings.copy(albumGrouping = grp.id))
                                    }
                                },
                                enabled = idle,
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = idx,
                                    count = AlbumGroupingUi.entries.size,
                                ),
                                modifier = Modifier
                                    .widthIn(min = 138.dp)
                                    .heightIn(min = 48.dp)
                                    .pointerHoverIcon(if (idle) PointerIcon.Hand else PointerIcon.Default),
                            ) {
                                Text(grp.shortLabel, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }

                // Safety toggles & Filter chips
                FilterChip(
                    selected = settings.preventClipping,
                    onClick = {
                        if (idle) {
                            onUpdateSettings(settings.copy(preventClipping = !settings.preventClipping))
                        }
                    },
                    enabled = idle,
                    leadingIcon = if (settings.preventClipping) {
                        { Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    } else null,
                    label = { Text("Prevent clip", maxLines = 1, softWrap = false) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .pointerHoverIcon(if (idle) PointerIcon.Hand else PointerIcon.Default),
                )

                FilterChip(
                    selected = settings.dryRun,
                    onClick = {
                        if (idle) {
                            onUpdateSettings(settings.copy(dryRun = !settings.dryRun))
                        }
                    },
                    enabled = idle,
                    leadingIcon = if (settings.dryRun) {
                        { Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    } else null,
                    label = { Text("Dry run", maxLines = 1, softWrap = false) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .pointerHoverIcon(if (idle) PointerIcon.Hand else PointerIcon.Default),
                )

                if (hasFiles) {
                    QuickFilter.entries.forEach { filter ->
                        if (filter == QuickFilter.ALL && activeFilter == QuickFilter.ALL) return@forEach
                        FilterChip(
                            selected = activeFilter == filter,
                            onClick = {
                                onSelectFilter(if (activeFilter == filter) QuickFilter.ALL else filter)
                            },
                            label = { Text(filter.label, maxLines = 1, softWrap = false) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .pointerHoverIcon(PointerIcon.Hand),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TargetLoudnessPill(
    settings: NormalizationSettings,
    unitLabel: String,
    enabled: Boolean,
    onAdjustDelta: (Double) -> Unit,
    onOpenExactDialog: () -> Unit,
) {
    val pillInteraction = remember { MutableInteractionSource() }
    val isHovered by pillInteraction.collectIsHoveredAsState()

    Surface(
        shape = CircleShape,
        color = if (isHovered && enabled) {
            MaterialTheme.colorScheme.surfaceContainerHighest
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            DesktopIconButton(
                tooltip = stringResource(R.string.cd_decrease_target),
                onClick = { onAdjustDelta(-0.5) },
                enabled = enabled && settings.targetVolume > 75.0,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Remove,
                    contentDescription = stringResource(R.string.cd_decrease_target),
                    modifier = Modifier.size(18.dp),
                )
            }

            ExpressiveTooltipBox(tooltip = "Click to enter exact target loudness") {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .hoverable(pillInteraction)
                        .desktopFocusRing(pillInteraction, RoundedCornerShape(8.dp))
                        .focusable(enabled = enabled, interactionSource = pillInteraction)
                        .clickable(
                            enabled = enabled,
                            interactionSource = pillInteraction,
                            indication = null,
                            onClick = onOpenExactDialog,
                        )
                        .pointerHoverIcon(if (enabled) PointerIcon.Hand else PointerIcon.Default)
                        .padding(horizontal = 10.dp),
                ) {
                    Text(
                        text = "Target: %.1f %s".format(settings.displayedTarget, unitLabel),
                        style = TabularNumericStyle.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }

            DesktopIconButton(
                tooltip = stringResource(R.string.cd_increase_target),
                onClick = { onAdjustDelta(0.5) },
                enabled = enabled && settings.targetVolume < 100.0,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Add,
                    contentDescription = stringResource(R.string.cd_increase_target),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

/**
 * Material 3 Expressive bottom status bar featuring `LinearWavyProgressIndicator`
 * and `LoadingIndicator` while Rust multi-core workers are active.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveStatusBar(
    snapshot: EngineSnapshot,
    filteredCount: Int,
    onCancelWork: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (snapshot.isProcessing) Modifier.pointerHoverIcon(WaitPointerIcon) else Modifier
            ),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .padding(horizontal = 16.dp, vertical = 4.dp),
        ) {
            if (snapshot.isProcessing) {
                LoadingIndicator(
                    modifier = Modifier.size(24.dp),
                )
            }

            val statusText = when {
                snapshot.statusMessage.isNotBlank() -> snapshot.statusMessage
                snapshot.totalFiles == 0 -> "Ready — drag & drop MP3, M4A, or AAC files to begin"
                snapshot.selectedCount > 0 -> "${snapshot.selectedCount} of ${snapshot.totalFiles} selected"
                filteredCount != snapshot.totalFiles -> "Showing $filteredCount of ${snapshot.totalFiles} files"
                else -> "${snapshot.totalFiles} audio file(s) loaded"
            }

            Text(
                text = statusText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )

            if (snapshot.isProcessing) {
                val clampedProgress = snapshot.progress.coerceIn(0f, 1f)
                LinearWavyProgressIndicator(
                    progress = { clampedProgress },
                    modifier = Modifier
                        .widthIn(min = 100.dp, max = 220.dp)
                        .height(8.dp),
                )
                Text(
                    text = "${(clampedProgress * 100f).toInt()}%",
                    style = TabularNumericStyle,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                DesktopIconButton(
                    tooltip = stringResource(R.string.cd_cancel_worker),
                    onClick = onCancelWork,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = stringResource(R.string.cd_cancel_worker),
                    )
                }
            }
        }
    }
}
