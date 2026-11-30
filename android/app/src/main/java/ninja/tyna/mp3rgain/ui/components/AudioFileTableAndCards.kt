package ninja.tyna.mp3rgain.ui.components

import android.content.ClipData
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Audiotrack
import androidx.compose.material.icons.outlined.AutoGraph
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ClearAll
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import ninja.tyna.mp3rgain.model.ClickModeUi
import ninja.tyna.mp3rgain.model.EngineAction
import ninja.tyna.mp3rgain.model.EngineSnapshot
import ninja.tyna.mp3rgain.model.FileRow
import ninja.tyna.mp3rgain.model.SortColumnUi
import ninja.tyna.mp3rgain.model.WorkspaceViewMode
import ninja.tyna.mp3rgain.ui.adaptive.ExpressiveTooltipBox
import ninja.tyna.mp3rgain.ui.adaptive.HorizontalResizePointerIcon
import ninja.tyna.mp3rgain.ui.adaptive.ScrubbableGridVerticalScrollbar
import ninja.tyna.mp3rgain.ui.adaptive.ScrubbableScrollStateScrollbar
import ninja.tyna.mp3rgain.ui.adaptive.ScrubbableVerticalScrollbar
import ninja.tyna.mp3rgain.ui.adaptive.desktopFocusRing
import ninja.tyna.mp3rgain.ui.adaptive.desktopRowInteractions
import ninja.tyna.mp3rgain.ui.theme.TabularNumericStyle

const val FILE_TABLE_TAG = "mp3rgain_file_table"
const val FILE_GRID_TAG = "mp3rgain_file_grid"
const val CONTEXT_MENU_TAG = "mp3rgain_row_context_menu"

/**
 * Main Workspace content area: renders the Empty Drop-Zone when no files are loaded,
 * or either the desktop Audio File Table (`LazyColumn` + scrubbable vertical & horizontal
 * scrollbars) or adaptive Multi-Column Card Grid (`LazyVerticalGrid(GridCells.Adaptive)`).
 */
@Composable
fun WorkspaceFilesContent(
    snapshot: EngineSnapshot,
    visibleFiles: List<FileRow>,
    viewMode: WorkspaceViewMode,
    inspectedPath: String?,
    onAddFiles: () -> Unit,
    onAddFolder: (recursive: Boolean) -> Unit,
    onClickRow: (fileIndex: Int, mode: ClickModeUi) -> Unit,
    onInspectRow: (FileRow) -> Unit,
    onToggleSort: (SortColumnUi) -> Unit,
    onRunAction: (EngineAction) -> Unit,
    onRevealFile: (fileIndex: Int) -> Unit,
    onToggleFilenameOnly: (Boolean) -> Unit,
    clipDataBuilder: (List<String>) -> ClipData?,
    modifier: Modifier = Modifier,
) {
    if (snapshot.totalFiles == 0) {
        ExpressiveEmptyDropZone(
            isProcessing = snapshot.isProcessing,
            onAddFiles = onAddFiles,
            onAddFolder = { onAddFolder(true) },
            modifier = modifier,
        )
        return
    }

    val selectedPaths = remember(snapshot.files) {
        snapshot.files.filter { it.selected }.map { it.stagedPath }
    }
    val selectedIndexSet = remember(snapshot.files) {
        snapshot.files.asSequence().filter { it.selected }.map { it.index }.toHashSet()
    }

    Column(modifier = modifier.fillMaxSize()) {
        // List Housekeeping Bar
        WorkspaceListHousekeepingBar(
            totalCount = snapshot.totalFiles,
            visibleCount = visibleFiles.size,
            selectedCount = snapshot.selectedCount,
            isProcessing = snapshot.isProcessing,
            showFilenameOnly = snapshot.settings.showFilenameOnly,
            onToggleFilenameOnly = onToggleFilenameOnly,
            onSelectAll = { onRunAction(EngineAction.SELECT_ALL) },
            onRemoveSelected = { onRunAction(EngineAction.REMOVE_SELECTED) },
            onClearAll = { onRunAction(EngineAction.CLEAR_FILES) },
        )

        if (visibleFiles.isEmpty()) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
            ) {
                Text(
                    text = "No audio files match the current search or filter.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else if (viewMode == WorkspaceViewMode.CARDS) {
            AdaptiveAudioCardGrid(
                files = visibleFiles,
                selectedIndexSet = selectedIndexSet,
                selectedPaths = selectedPaths,
                inspectedPath = inspectedPath,
                unitLabel = snapshot.unitLabel,
                isProcessing = snapshot.isProcessing,
                showFilenameOnly = snapshot.settings.showFilenameOnly,
                onClickRow = onClickRow,
                onInspectRow = onInspectRow,
                onRunAction = onRunAction,
                onRevealFile = onRevealFile,
                clipDataBuilder = clipDataBuilder,
                modifier = Modifier.weight(1f),
            )
        } else {
            DesktopAudioTable(
                snapshot = snapshot,
                files = visibleFiles,
                selectedIndexSet = selectedIndexSet,
                selectedPaths = selectedPaths,
                inspectedPath = inspectedPath,
                onClickRow = onClickRow,
                onInspectRow = onInspectRow,
                onToggleSort = onToggleSort,
                onRunAction = onRunAction,
                onRevealFile = onRevealFile,
                clipDataBuilder = clipDataBuilder,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun WorkspaceListHousekeepingBar(
    totalCount: Int,
    visibleCount: Int,
    selectedCount: Int,
    isProcessing: Boolean,
    showFilenameOnly: Boolean,
    onToggleFilenameOnly: (Boolean) -> Unit,
    onSelectAll: () -> Unit,
    onRemoveSelected: () -> Unit,
    onClearAll: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 4.dp),
    ) {
        val countLabel = buildString {
            append(if (totalCount == 1) "1 track" else "$totalCount tracks")
            if (visibleCount != totalCount) append(" ($visibleCount shown)")
            if (selectedCount > 0) append(" • $selectedCount selected")
        }
        Text(
            text = countLabel,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            softWrap = false,
        )

        Spacer(Modifier.weight(1f))

        TextButton(
            onClick = { onToggleFilenameOnly(!showFilenameOnly) },
            modifier = Modifier
                .heightIn(min = 48.dp)
                .pointerHoverIcon(PointerIcon.Hand),
        ) {
            Text(
                text = if (showFilenameOnly) "Full path" else "Filename only",
                maxLines = 1,
                softWrap = false,
            )
        }

        TextButton(
            onClick = onSelectAll,
            enabled = !isProcessing && totalCount > 0,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .pointerHoverIcon(if (!isProcessing && totalCount > 0) PointerIcon.Hand else PointerIcon.Default),
        ) {
            Icon(Icons.Outlined.SelectAll, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text("Select All", maxLines = 1, softWrap = false)
        }

        if (selectedCount > 0) {
            TextButton(
                onClick = onRemoveSelected,
                enabled = !isProcessing,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .pointerHoverIcon(if (!isProcessing) PointerIcon.Hand else PointerIcon.Default),
            ) {
                Icon(Icons.Outlined.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Remove ($selectedCount)", maxLines = 1, softWrap = false)
            }
        }

        TextButton(
            onClick = onClearAll,
            enabled = !isProcessing && totalCount > 0,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .pointerHoverIcon(if (!isProcessing && totalCount > 0) PointerIcon.Hand else PointerIcon.Default),
        ) {
            Icon(Icons.Outlined.ClearAll, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text("Clear", maxLines = 1, softWrap = false)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExpressiveEmptyDropZone(
    isProcessing: Boolean,
    onAddFiles: () -> Unit,
    onAddFolder: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
    ) {
        ElevatedCard(
            shape = MaterialTheme.shapes.extraLarge,
            colors = CardDefaults.elevatedCardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
            modifier = Modifier
                .widthIn(max = 620.dp)
                .fillMaxWidth()
                .border(
                    width = 1.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant,
                    shape = MaterialTheme.shapes.extraLarge,
                ),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 28.dp, vertical = 36.dp),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(72.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.GraphicEq,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(38.dp),
                    )
                }

                Text(
                    text = "Lossless MP3 & AAC Volume Normalization",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )

                Text(
                    text = "Drag and drop audio files or album folders directly from Googlebook Files, or choose files below. MP3RGain adjusts global_gain frame fields losslessly with zero re-encoding and full one-click undo.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )

                Spacer(Modifier.height(4.dp))

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = onAddFiles,
                        enabled = !isProcessing,
                        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 12.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .pointerHoverIcon(if (!isProcessing) PointerIcon.Hand else PointerIcon.Default),
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Add Audio Files", maxLines = 1, softWrap = false)
                    }

                    FilledTonalButton(
                        onClick = onAddFolder,
                        enabled = !isProcessing,
                        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 12.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .pointerHoverIcon(if (!isProcessing) PointerIcon.Hand else PointerIcon.Default),
                    ) {
                        Icon(Icons.Outlined.CreateNewFolder, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Add Album Folder", maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}

@Composable
private fun DesktopAudioTable(
    snapshot: EngineSnapshot,
    files: List<FileRow>,
    selectedIndexSet: Set<Int>,
    selectedPaths: List<String>,
    inspectedPath: String?,
    onClickRow: (fileIndex: Int, mode: ClickModeUi) -> Unit,
    onInspectRow: (FileRow) -> Unit,
    onToggleSort: (SortColumnUi) -> Unit,
    onRunAction: (EngineAction) -> Unit,
    onRevealFile: (fileIndex: Int) -> Unit,
    clipDataBuilder: (List<String>) -> ClipData?,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val horizontalScrollState = rememberScrollState()
    var pathColumnWidthDp by rememberSaveable { mutableFloatStateOf(240f) }
    val density = LocalDensity.current

    var contextMenuTarget by remember { mutableStateOf<FileRow?>(null) }
    var contextMenuOffset by remember { mutableStateOf(Offset.Zero) }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .horizontalScroll(horizontalScrollState)
                .padding(bottom = 12.dp, end = 12.dp),
        ) {
            // Sticky Sortable Column Header Row
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 1.dp,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.height(48.dp),
                ) {
                    SortableHeaderCell(
                        label = "Track / Path",
                        column = SortColumnUi.FILENAME,
                        activeColumn = snapshot.activeSortColumn,
                        descending = snapshot.sortDescending,
                        numeric = false,
                        width = pathColumnWidthDp.dp,
                        onToggleSort = onToggleSort,
                    )
                    // Resizable column splitter with horizontal double-arrow cursor
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .width(10.dp)
                            .fillMaxHeight()
                            .pointerHoverIcon(HorizontalResizePointerIcon)
                            .pointerInput(Unit) {
                                detectHorizontalDragGestures { change, dragAmount ->
                                    change.consume()
                                    val deltaDp = with(density) { dragAmount.toDp().value }
                                    pathColumnWidthDp = (pathColumnWidthDp + deltaDp).coerceIn(180f, 640f)
                                }
                            },
                    ) {
                        Box(
                            modifier = Modifier
                                .width(2.dp)
                                .height(22.dp)
                                .background(MaterialTheme.colorScheme.outlineVariant, CircleShape),
                        )
                    }

                    SortableHeaderCell(
                        label = snapshot.volumeHeader,
                        column = SortColumnUi.VOLUME,
                        activeColumn = snapshot.activeSortColumn,
                        descending = snapshot.sortDescending,
                        numeric = true,
                        width = 104.dp,
                        onToggleSort = onToggleSort,
                    )
                    StaticHeaderCell(label = "Clip", width = 56.dp)
                    SortableHeaderCell(
                        label = "Track Gain",
                        column = SortColumnUi.TRACK_GAIN,
                        activeColumn = snapshot.activeSortColumn,
                        descending = snapshot.sortDescending,
                        numeric = true,
                        width = 104.dp,
                        onToggleSort = onToggleSort,
                    )
                    SortableHeaderCell(
                        label = snapshot.albumVolumeHeader,
                        column = SortColumnUi.ALBUM_VOLUME,
                        activeColumn = snapshot.activeSortColumn,
                        descending = snapshot.sortDescending,
                        numeric = true,
                        width = 104.dp,
                        onToggleSort = onToggleSort,
                    )
                    SortableHeaderCell(
                        label = "Album Gain",
                        column = SortColumnUi.ALBUM_GAIN,
                        activeColumn = snapshot.activeSortColumn,
                        descending = snapshot.sortDescending,
                        numeric = true,
                        width = 104.dp,
                        onToggleSort = onToggleSort,
                    )
                    StaticHeaderCell(label = "Stored RG", width = 100.dp)
                    SortableHeaderCell(
                        label = "Bitrate",
                        column = SortColumnUi.BITRATE,
                        activeColumn = snapshot.activeSortColumn,
                        descending = snapshot.sortDescending,
                        numeric = true,
                        width = 96.dp,
                        onToggleSort = onToggleSort,
                    )
                    SortableHeaderCell(
                        label = "Mode",
                        column = SortColumnUi.BITRATE_MODE,
                        activeColumn = snapshot.activeSortColumn,
                        descending = snapshot.sortDescending,
                        numeric = false,
                        width = 72.dp,
                        onToggleSort = onToggleSort,
                    )
                    SortableHeaderCell(
                        label = "Status",
                        column = SortColumnUi.STATUS,
                        activeColumn = snapshot.activeSortColumn,
                        descending = snapshot.sortDescending,
                        numeric = false,
                        width = 176.dp,
                        onToggleSort = onToggleSort,
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Virtualized Audio File Rows (with primitive key, contentType, and deferred selection lambda)
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxHeight()
                    .testTag(FILE_TABLE_TAG),
            ) {
                items(
                    items = files,
                    key = { it.stagedPath },
                    contentType = { "audio_file_row" },
                ) { row ->
                    Box {
                        AudioTableRowItem(
                            row = row,
                            pathWidth = pathColumnWidthDp.dp + 10.dp,
                            showFilenameOnly = snapshot.settings.showFilenameOnly,
                            isSelectedProvider = { selectedIndexSet.contains(row.index) },
                            isInspected = inspectedPath == row.stagedPath,
                            dragPathsProvider = {
                                if (selectedIndexSet.contains(row.index) && selectedPaths.isNotEmpty()) {
                                    selectedPaths
                                } else {
                                    listOf(row.stagedPath)
                                }
                            },
                            clipDataBuilder = clipDataBuilder,
                            onClickWithMode = { mode ->
                                onClickRow(row.index, mode)
                                if (mode == ClickModeUi.REPLACE) {
                                    onInspectRow(row)
                                }
                            },
                            onActivate = { onInspectRow(row) },
                            onOpenContextMenu = { offset ->
                                if (!selectedIndexSet.contains(row.index)) {
                                    onClickRow(row.index, ClickModeUi.REPLACE)
                                }
                                contextMenuOffset = offset
                                contextMenuTarget = row
                            },
                        )

                        if (contextMenuTarget?.stagedPath == row.stagedPath) {
                            AudioRowContextMenu(
                                row = row,
                                offset = contextMenuOffset,
                                isProcessing = snapshot.isProcessing,
                                onDismiss = { contextMenuTarget = null },
                                onInspect = {
                                    contextMenuTarget = null
                                    onInspectRow(row)
                                },
                                onRunAction = { action ->
                                    contextMenuTarget = null
                                    onRunAction(action)
                                },
                                onReveal = {
                                    contextMenuTarget = null
                                    onRevealFile(row.index)
                                },
                            )
                        }
                    }
                }
            }
        }

        // Visible mouse/trackpad-scrubbable scrollbars (Tier 1 Scrollbar_Display)
        ScrubbableVerticalScrollbar(
            listState = listState,
            modifier = Modifier.align(Alignment.CenterEnd),
        )
        ScrubbableScrollStateScrollbar(
            scrollState = horizontalScrollState,
            isVertical = false,
            modifier = Modifier.align(Alignment.BottomStart),
        )
    }
}

@Composable
private fun SortableHeaderCell(
    label: String,
    column: SortColumnUi,
    activeColumn: SortColumnUi?,
    descending: Boolean,
    numeric: Boolean,
    width: Dp,
    onToggleSort: (SortColumnUi) -> Unit,
) {
    val active = activeColumn == column
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()

    ExpressiveTooltipBox(tooltip = "Sort by $label") {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (numeric) Arrangement.End else Arrangement.Start,
            modifier = Modifier
                .width(width)
                .heightIn(min = 48.dp)
                .background(
                    if (isHovered) MaterialTheme.colorScheme.surfaceContainerHighest else Color.Transparent
                )
                .desktopFocusRing(interactionSource, RoundedCornerShape(6.dp))
                .hoverable(interactionSource)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = { onToggleSort(column) },
                )
                .pointerHoverIcon(PointerIcon.Hand)
                .padding(horizontal = 10.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                ),
                color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (active) {
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = if (descending) Icons.Outlined.ArrowDownward else Icons.Outlined.ArrowUpward,
                    contentDescription = if (descending) "Sorted descending" else "Sorted ascending",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}

@Composable
private fun StaticHeaderCell(label: String, width: Dp) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .width(width)
            .heightIn(min = 48.dp)
            .padding(horizontal = 6.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
private fun AudioTableRowItem(
    row: FileRow,
    pathWidth: Dp,
    showFilenameOnly: Boolean,
    isSelectedProvider: () -> Boolean,
    isInspected: Boolean,
    dragPathsProvider: () -> List<String>,
    clipDataBuilder: (List<String>) -> ClipData?,
    onClickWithMode: (ClickModeUi) -> Unit,
    onActivate: () -> Unit,
    onOpenContextMenu: (Offset) -> Unit,
) {
    val isSelected = isSelectedProvider()
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val isHovered by interactionSource.collectIsHoveredAsState()

    val bgColor = when {
        isSelected -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
        isInspected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
        isHovered -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.7f)
        row.index % 2 == 1 -> MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.45f)
        else -> Color.Transparent
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .heightIn(min = 48.dp)
            .background(bgColor)
            .then(
                if (isFocused) {
                    Modifier.border(2.dp, MaterialTheme.colorScheme.primary)
                } else {
                    Modifier
                }
            )
            .hoverable(interactionSource)
            .focusable(interactionSource = interactionSource)
            .semantics {
                selected = isSelected
                role = Role.Button
            }
            .onKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (event.key) {
                    Key.Enter, Key.NumPadEnter, Key.Spacebar -> {
                        onClickWithMode(ClickModeUi.REPLACE)
                        onActivate()
                        true
                    }
                    Key.Menu -> {
                        onOpenContextMenu(Offset(24f, 24f))
                        true
                    }
                    Key.F10 -> {
                        if (event.isShiftPressed) {
                            onOpenContextMenu(Offset(24f, 24f))
                            true
                        } else {
                            false
                        }
                    }
                    else -> false
                }
            }
            .desktopRowInteractions(
                key = row.stagedPath,
                dragLabel = row.filename,
                dragPathsProvider = dragPathsProvider,
                clipDataBuilder = clipDataBuilder,
                onClickWithMode = onClickWithMode,
                onDoubleClick = onActivate,
                onOpenContextMenu = onOpenContextMenu,
            ),
    ) {
        // Active selection accent pill + Path/Filename
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .width(pathWidth)
                .padding(start = 6.dp, end = 10.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(26.dp)
                    .clip(CircleShape)
                    .background(if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent),
            )
            Spacer(Modifier.width(8.dp))
            Column(
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.padding(vertical = 6.dp),
            ) {
                Text(
                    text = row.filename,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!showFilenameOnly && row.directory.isNotEmpty()) {
                    Text(
                        text = row.directory,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // Volume
        NumericCell(
            text = row.volume?.let { "%.1f".format(it) } ?: "—",
            width = 104.dp,
            muted = row.volume == null,
        )

        // Clipping badge
        Box(contentAlignment = Alignment.Center, modifier = Modifier.width(56.dp)) {
            if (row.clipping) {
                ClipWarningBadge("CLIP")
            }
        }

        // Track Gain
        NumericCell(
            text = row.trackGain?.let { "%+.1f dB".format(it) } ?: "—",
            width = 104.dp,
            highlightError = row.trackClip,
            muted = row.trackGain == null,
        )

        // Album Volume
        NumericCell(
            text = row.albumVolume?.let { "%.1f".format(it) } ?: "—",
            width = 104.dp,
            muted = row.albumVolume == null,
        )

        // Album Gain
        NumericCell(
            text = row.albumGain?.let { "%+.1f dB".format(it) } ?: "—",
            width = 104.dp,
            highlightError = row.albumClip,
            muted = row.albumGain == null,
        )

        // Stored RG
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .width(100.dp)
                .padding(horizontal = 6.dp),
        ) {
            val tagSummary = row.storedTrackGain ?: row.storedTagFormat?.let { "none" } ?: ""
            if (tagSummary.isNotEmpty()) {
                Text(
                    text = tagSummary,
                    style = TabularNumericStyle,
                    color = if (row.storedTrackGain != null) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                    },
                    maxLines = 1,
                )
            }
        }

        // Bitrate
        NumericCell(
            text = row.bitrateKbps?.let { "%.0f kbps".format(it) } ?: "",
            width = 96.dp,
            muted = true,
        )

        // Mode (CBR/VBR)
        Box(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier
                .width(72.dp)
                .padding(horizontal = 8.dp),
        ) {
            if (row.bitrateMode.isNotEmpty()) {
                Text(
                    text = row.bitrateMode,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Status pill
        Box(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier
                .width(176.dp)
                .padding(horizontal = 8.dp),
        ) {
            RowStatusBadge(row)
        }
    }
}

@Composable
private fun NumericCell(
    text: String,
    width: Dp,
    highlightError: Boolean = false,
    muted: Boolean = false,
) {
    Box(
        contentAlignment = Alignment.CenterEnd,
        modifier = Modifier
            .width(width)
            .padding(horizontal = 10.dp),
    ) {
        Text(
            text = text,
            style = TabularNumericStyle,
            color = when {
                highlightError -> MaterialTheme.colorScheme.error
                muted -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                else -> MaterialTheme.colorScheme.onSurface
            },
            maxLines = 1,
        )
    }
}

@Composable
private fun ClipWarningBadge(label: String) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.errorContainer,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
        )
    }
}

@Composable
fun RowStatusBadge(row: FileRow) {
    if (row.statusLabel.isBlank() && row.statusKind == "pending") return

    val (containerColor, contentColor, icon) = when (row.statusKind) {
        "analyzed", "done", "done_from_tags" -> Triple(
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
            Icons.Outlined.CheckCircle,
        )
        "warning", "dry_run" -> Triple(
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer,
            Icons.Outlined.WarningAmber,
        )
        "error" -> Triple(
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer,
            Icons.Outlined.ErrorOutline,
        )
        else -> Triple(
            MaterialTheme.colorScheme.surfaceContainerHighest,
            MaterialTheme.colorScheme.onSurfaceVariant,
            null,
        )
    }

    val badgeContent: @Composable () -> Unit = {
        Surface(
            shape = CircleShape,
            color = containerColor,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            ) {
                if (icon != null) {
                    Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(13.dp))
                }
                Text(
                    text = row.statusLabel.ifBlank { row.statusKind },
                    style = MaterialTheme.typography.labelSmall,
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }

    if (!row.statusDetail.isNullOrBlank()) {
        ExpressiveTooltipBox(tooltip = row.statusDetail) {
            badgeContent()
        }
    } else {
        badgeContent()
    }
}

/**
 * Adaptive Multi-Column Expressive Card Grid (`GridCells.Adaptive(290.dp)`) per
 * `adaptive` skill Step 4.1, with visible scrubbable scrollbar and full keyboard/touch/mouse parity.
 */
@Composable
private fun AdaptiveAudioCardGrid(
    files: List<FileRow>,
    selectedIndexSet: Set<Int>,
    selectedPaths: List<String>,
    inspectedPath: String?,
    unitLabel: String,
    isProcessing: Boolean,
    showFilenameOnly: Boolean,
    onClickRow: (fileIndex: Int, mode: ClickModeUi) -> Unit,
    onInspectRow: (FileRow) -> Unit,
    onRunAction: (EngineAction) -> Unit,
    onRevealFile: (fileIndex: Int) -> Unit,
    clipDataBuilder: (List<String>) -> ClipData?,
    modifier: Modifier = Modifier,
) {
    val gridState = rememberLazyGridState()
    var contextMenuTarget by remember { mutableStateOf<FileRow?>(null) }
    var contextMenuOffset by remember { mutableStateOf(Offset.Zero) }

    Box(modifier = modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 290.dp),
            state = gridState,
            contentPadding = PaddingValues(start = 12.dp, end = 20.dp, top = 8.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxSize()
                .testTag(FILE_GRID_TAG),
        ) {
            items(
                items = files,
                key = { it.stagedPath },
                contentType = { "audio_file_card" },
            ) { row ->
                Box {
                    AudioFileCardItem(
                        row = row,
                        unitLabel = unitLabel,
                        showFilenameOnly = showFilenameOnly,
                        isSelectedProvider = { selectedIndexSet.contains(row.index) },
                        isInspected = inspectedPath == row.stagedPath,
                        dragPathsProvider = {
                            if (selectedIndexSet.contains(row.index) && selectedPaths.isNotEmpty()) {
                                selectedPaths
                            } else {
                                listOf(row.stagedPath)
                            }
                        },
                        clipDataBuilder = clipDataBuilder,
                        onClickWithMode = { mode ->
                            onClickRow(row.index, mode)
                            if (mode == ClickModeUi.REPLACE) {
                                onInspectRow(row)
                            }
                        },
                        onActivate = { onInspectRow(row) },
                        onOpenContextMenu = { offset ->
                            if (!selectedIndexSet.contains(row.index)) {
                                onClickRow(row.index, ClickModeUi.REPLACE)
                            }
                            contextMenuOffset = offset
                            contextMenuTarget = row
                        },
                    )

                    if (contextMenuTarget?.stagedPath == row.stagedPath) {
                        AudioRowContextMenu(
                            row = row,
                            offset = contextMenuOffset,
                            isProcessing = isProcessing,
                            onDismiss = { contextMenuTarget = null },
                            onInspect = {
                                contextMenuTarget = null
                                onInspectRow(row)
                            },
                            onRunAction = { action ->
                                contextMenuTarget = null
                                onRunAction(action)
                            },
                            onReveal = {
                                contextMenuTarget = null
                                onRevealFile(row.index)
                            },
                        )
                    }
                }
            }
        }

        ScrubbableGridVerticalScrollbar(
            gridState = gridState,
            modifier = Modifier.align(Alignment.CenterEnd),
        )
    }
}

@Composable
private fun AudioFileCardItem(
    row: FileRow,
    unitLabel: String,
    showFilenameOnly: Boolean,
    isSelectedProvider: () -> Boolean,
    isInspected: Boolean,
    dragPathsProvider: () -> List<String>,
    clipDataBuilder: (List<String>) -> ClipData?,
    onClickWithMode: (ClickModeUi) -> Unit,
    onActivate: () -> Unit,
    onOpenContextMenu: (Offset) -> Unit,
) {
    val isSelected = isSelectedProvider()
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val isHovered by interactionSource.collectIsHoveredAsState()

    val borderStroke = when {
        isFocused -> BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
        isSelected -> BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
        isInspected -> BorderStroke(1.5.dp, MaterialTheme.colorScheme.secondary)
        else -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = when {
            isSelected -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
            isHovered -> MaterialTheme.colorScheme.surfaceContainerHigh
            else -> MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = borderStroke,
        modifier = Modifier
            .fillMaxWidth()
            .hoverable(interactionSource)
            .focusable(interactionSource = interactionSource)
            .semantics {
                selected = isSelected
                role = Role.Button
            }
            .onKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (event.key) {
                    Key.Enter, Key.NumPadEnter, Key.Spacebar -> {
                        onClickWithMode(ClickModeUi.REPLACE)
                        onActivate()
                        true
                    }
                    Key.Menu -> {
                        onOpenContextMenu(Offset(24f, 24f))
                        true
                    }
                    else -> false
                }
            }
            .desktopRowInteractions(
                key = row.stagedPath,
                dragLabel = row.filename,
                dragPathsProvider = dragPathsProvider,
                clipDataBuilder = clipDataBuilder,
                onClickWithMode = onClickWithMode,
                onDoubleClick = onActivate,
                onOpenContextMenu = onOpenContextMenu,
            ),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Audiotrack,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = row.filename,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!showFilenameOnly && row.directory.isNotEmpty()) {
                        Text(
                            text = row.directory,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                RowStatusBadge(row)
            }

            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                MetricMiniColumn(
                    label = "Volume",
                    value = row.volume?.let { "%.1f %s".format(it, unitLabel) } ?: "—",
                )
                MetricMiniColumn(
                    label = "Track Gain",
                    value = row.trackGain?.let { "%+.1f dB".format(it) } ?: "—",
                    isAlert = row.trackClip,
                )
                MetricMiniColumn(
                    label = "Album Gain",
                    value = row.albumGain?.let { "%+.1f dB".format(it) } ?: "—",
                    isAlert = row.albumClip,
                )
            }
        }
    }
}

@Composable
private fun MetricMiniColumn(
    label: String,
    value: String,
    isAlert: Boolean = false,
) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = TabularNumericStyle,
            color = if (isAlert) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun AudioRowContextMenu(
    row: FileRow,
    offset: Offset,
    isProcessing: Boolean,
    onDismiss: () -> Unit,
    onInspect: () -> Unit,
    onRunAction: (EngineAction) -> Unit,
    onReveal: () -> Unit,
) {
    val density = LocalDensity.current
    val dpOffset = with(density) { DpOffset(offset.x.toDp(), 0.dp) }

    DropdownMenu(
        expanded = true,
        onDismissRequest = onDismiss,
        offset = dpOffset,
        modifier = Modifier.testTag(CONTEXT_MENU_TAG),
    ) {
        DropdownMenuItem(
            text = { Text("Inspect Track & Preview") },
            leadingIcon = { Icon(Icons.Outlined.Info, contentDescription = null) },
            onClick = onInspect,
        )
        HorizontalDivider()
        DropdownMenuItem(
            text = { Text("Track Analysis") },
            leadingIcon = { Icon(Icons.Outlined.Analytics, contentDescription = null) },
            enabled = !isProcessing,
            onClick = { onRunAction(EngineAction.TRACK_ANALYSIS) },
        )
        DropdownMenuItem(
            text = { Text("Album Analysis") },
            leadingIcon = { Icon(Icons.Outlined.Album, contentDescription = null) },
            enabled = !isProcessing,
            onClick = { onRunAction(EngineAction.ALBUM_ANALYSIS) },
        )
        HorizontalDivider()
        DropdownMenuItem(
            text = { Text("Apply Track Gain") },
            leadingIcon = { Icon(Icons.Outlined.AutoGraph, contentDescription = null) },
            enabled = !isProcessing,
            onClick = { onRunAction(EngineAction.APPLY_TRACK_GAIN) },
        )
        DropdownMenuItem(
            text = { Text("Apply Album Gain") },
            leadingIcon = { Icon(Icons.Outlined.Album, contentDescription = null) },
            enabled = !isProcessing,
            onClick = { onRunAction(EngineAction.APPLY_ALBUM_GAIN) },
        )
        DropdownMenuItem(
            text = { Text("Undo Gain") },
            leadingIcon = { Icon(Icons.AutoMirrored.Outlined.Undo, contentDescription = null) },
            enabled = !isProcessing,
            onClick = { onRunAction(EngineAction.UNDO) },
        )
        HorizontalDivider()
        DropdownMenuItem(
            text = { Text("Open File Location") },
            leadingIcon = { Icon(Icons.Outlined.FolderOpen, contentDescription = null) },
            onClick = onReveal,
        )
        HorizontalDivider()
        DropdownMenuItem(
            text = { Text("Remove from List", color = MaterialTheme.colorScheme.error) },
            leadingIcon = {
                Icon(
                    Icons.Outlined.DeleteOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                )
            },
            enabled = !isProcessing,
            onClick = { onRunAction(EngineAction.REMOVE_SELECTED) },
        )
    }
}
