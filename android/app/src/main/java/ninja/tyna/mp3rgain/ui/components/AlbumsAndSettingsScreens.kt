package ninja.tyna.mp3rgain.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.AutoGraph
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ninja.tyna.mp3rgain.model.AlbumGroupSummary
import ninja.tyna.mp3rgain.model.AlbumGroupingUi
import ninja.tyna.mp3rgain.model.AnalysisModeUi
import ninja.tyna.mp3rgain.model.EngineAction
import ninja.tyna.mp3rgain.model.EngineSnapshot
import ninja.tyna.mp3rgain.model.NormalizationSettings
import ninja.tyna.mp3rgain.model.TagLayoutUi
import ninja.tyna.mp3rgain.model.ThemePreference
import ninja.tyna.mp3rgain.ui.adaptive.ScrubbableGridVerticalScrollbar
import ninja.tyna.mp3rgain.ui.adaptive.ScrubbableScrollStateScrollbar
import ninja.tyna.mp3rgain.ui.adaptive.desktopFocusRing
import ninja.tyna.mp3rgain.ui.theme.TabularNumericStyle

/**
 * Albums & Batch Loudness Analytics destination (`Ctrl+2`).
 * Uses an adaptive multi-column `LazyVerticalGrid(GridCells.Adaptive(320.dp))` with
 * a scroll-hiding `LargeTopAppBar` (`exitUntilCollapsedScrollBehavior`, per `adaptive`
 * skill Steps 4.1 & 5) and a mouse/trackpad-scrubbable vertical scrollbar.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AlbumsOverviewScreen(
    snapshot: EngineSnapshot,
    albumGroups: List<AlbumGroupSummary>,
    onUpdateSettings: (NormalizationSettings) -> Unit,
    onSelectGroupInWorkspace: (List<Int>) -> Unit,
    onRunAlbumAnalysis: () -> Unit,
    onApplyAlbumGain: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val gridState = rememberLazyGridState()
    val idle = !snapshot.isProcessing

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = {
                    Column {
                        Text("Albums & Batch Overview")
                        Text(
                            text = "Grouped by: ${snapshot.settings.groupingEnum.shortLabel} • ${albumGroups.size} album group(s)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    if (snapshot.totalFiles > 0) {
                        FilledTonalButton(
                            onClick = onRunAlbumAnalysis,
                            enabled = idle,
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .heightIn(min = 48.dp)
                                .pointerHoverIcon(if (idle) PointerIcon.Hand else PointerIcon.Default),
                        ) {
                            Icon(Icons.Outlined.Analytics, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Analyze All Albums", maxLines = 1, softWrap = false)
                        }
                        Button(
                            onClick = onApplyAlbumGain,
                            enabled = idle,
                            modifier = Modifier
                                .padding(end = 12.dp)
                                .heightIn(min = 48.dp)
                                .pointerHoverIcon(if (idle) PointerIcon.Hand else PointerIcon.Default),
                        ) {
                            Icon(Icons.Outlined.AutoGraph, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Apply Album Gain", maxLines = 1, softWrap = false)
                        }
                    }
                },
                scrollBehavior = scrollBehavior,
                windowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding),
        ) {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 320.dp),
                state = gridState,
                contentPadding = PaddingValues(start = 16.dp, end = 22.dp, top = 8.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                item(
                    key = "grouping_selector",
                    span = { GridItemSpan(maxLineSpan) },
                    contentType = "header_controls",
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SingleChoiceSegmentedButtonRow(
                            modifier = Modifier.widthIn(max = 560.dp),
                        ) {
                            AlbumGroupingUi.entries.forEachIndexed { idx, grp ->
                                val selected = snapshot.settings.groupingEnum == grp
                                SegmentedButton(
                                    selected = selected,
                                    onClick = {
                                        if (!selected && idle) {
                                            onUpdateSettings(snapshot.settings.copy(albumGrouping = grp.id))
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
                        Text(
                            text = snapshot.settings.groupingEnum.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                if (albumGroups.isEmpty()) {
                    item(
                        key = "empty_albums",
                        span = { GridItemSpan(maxLineSpan) },
                        contentType = "empty_state",
                    ) {
                        Surface(
                            shape = MaterialTheme.shapes.extraLarge,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 16.dp),
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(32.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Album,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(40.dp),
                                )
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    text = "No albums loaded yet",
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text(
                                    text = "Import audio tracks or folders in the Workspace tab to inspect album grouping and shared album ReplayGain.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                } else {
                    items(
                        items = albumGroups,
                        key = { "${it.label}_${it.fileIndices.firstOrNull() ?: 0}" },
                        contentType = { "album_card" },
                    ) { group ->
                        AlbumSummaryCard(
                            group = group,
                            unitLabel = snapshot.unitLabel,
                            onSelectInWorkspace = { onSelectGroupInWorkspace(group.fileIndices) },
                        )
                    }
                }
            }

            ScrubbableGridVerticalScrollbar(
                gridState = gridState,
                modifier = Modifier.align(Alignment.CenterEnd),
            )
        }
    }
}

@Composable
private fun AlbumSummaryCard(
    group: AlbumGroupSummary,
    unitLabel: String,
    onSelectInWorkspace: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()

    ElevatedCard(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.elevatedCardColors(
            containerColor = if (isHovered) {
                MaterialTheme.colorScheme.surfaceContainerHigh
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            },
        ),
        modifier = Modifier
            .fillMaxWidth()
            .desktopFocusRing(interactionSource, MaterialTheme.shapes.large)
            .hoverable(interactionSource)
            .focusable(interactionSource = interactionSource),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Album,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = group.label,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${group.trackCount} track(s) • ${group.analyzedCount} analyzed",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (group.mergedReleases) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.WarningAmber,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "Duplicate track numbers detected — multiple editions may share one album title.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column {
                    Text(
                        text = "Album Loudness",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = group.albumVolume?.let { "%.1f %s".format(it, unitLabel) } ?: "Run Album Analysis",
                        style = TabularNumericStyle,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "Album Gain",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = group.albumGainDb?.let { "%+.2f dB".format(it) } ?: "—",
                        style = TabularNumericStyle.copy(fontWeight = FontWeight.SemiBold),
                        color = if (group.clippingCount > 0) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                    )
                }
            }

            if (group.sampleTracks.isNotEmpty()) {
                Text(
                    text = group.sampleTracks.joinToString(" • "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            OutlinedButton(
                onClick = onSelectInWorkspace,
                modifier = Modifier
                    .align(Alignment.End)
                    .heightIn(min = 48.dp)
                    .pointerHoverIcon(PointerIcon.Hand),
            ) {
                Text("Select Album in Workspace", maxLines = 1, softWrap = false)
            }
        }
    }
}

/**
 * Normalization & Appearance Settings destination (`Ctrl+3`).
 * Uses a scroll-hiding `LargeTopAppBar` (`exitUntilCollapsedScrollBehavior`, per `adaptive`
 * skill Step 5) and a scrubbable vertical scrollbar.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NormalizationSettingsScreen(
    snapshot: EngineSnapshot,
    themePreference: ThemePreference,
    useDynamicColor: Boolean,
    onThemePreferenceChange: (ThemePreference) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onUpdateSettings: (NormalizationSettings) -> Unit,
    onOpenTargetDialog: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val scrollState = rememberScrollState()
    val settings = snapshot.settings
    val idle = !snapshot.isProcessing

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text("Normalization & App Settings") },
                scrollBehavior = scrollBehavior,
                windowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding),
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .padding(start = 16.dp, end = 24.dp, top = 8.dp, bottom = 28.dp),
            ) {
                Box(
                    contentAlignment = Alignment.TopCenter,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier
                            .widthIn(max = 840.dp)
                            .fillMaxWidth(),
                    ) {
                        // 1. Loudness Reference Standard
                        SettingsSectionCard(title = "Loudness Measurement Standard") {
                            AnalysisModeUi.entries.forEach { mode ->
                                SettingsRadioOptionRow(
                                    selected = settings.modeEnum == mode,
                                    enabled = idle,
                                    title = mode.fullLabel,
                                    subtitle = mode.description,
                                    onClick = {
                                        if (idle) onUpdateSettings(settings.copy(analysisMode = mode.id))
                                    },
                                )
                            }
                            HorizontalDivider()
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Target Loudness Level", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = "Shared offset across RG 1.0 (89 dB), RG 2.0 (-18 LUFS), and EBU R128 (-23 LUFS).",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                FilledTonalButton(
                                    onClick = onOpenTargetDialog,
                                    enabled = idle,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .pointerHoverIcon(if (idle) PointerIcon.Hand else PointerIcon.Default),
                                ) {
                                    Text(
                                        text = "%.1f %s".format(settings.displayedTarget, snapshot.unitLabel),
                                        style = TabularNumericStyle.copy(fontWeight = FontWeight.Bold),
                                    )
                                }
                            }
                        }

                        // 2. Write & Clipping Safety Options
                        SettingsSectionCard(title = "Write & Safety Options") {
                            SettingsSwitchRow(
                                checked = settings.preventClipping,
                                enabled = idle,
                                title = "Prevent clipping (-k)",
                                subtitle = "Automatically caps applied gain steps at the track or album peak headroom so output never clips.",
                                onCheckedChange = { onUpdateSettings(settings.copy(preventClipping = it)) },
                            )
                            SettingsSwitchRow(
                                checked = settings.preserveTimestamp,
                                enabled = idle,
                                title = "Preserve file modified timestamp (-p)",
                                subtitle = "Restores original mtime after lossless frame rewrite and SAF write-back.",
                                onCheckedChange = { onUpdateSettings(settings.copy(preserveTimestamp = it)) },
                            )
                            SettingsSwitchRow(
                                checked = settings.dryRun,
                                enabled = idle,
                                title = "Dry-run preview mode (-n)",
                                subtitle = "Calculates and displays exact gain steps without modifying any bytes on disk.",
                                onCheckedChange = { onUpdateSettings(settings.copy(dryRun = it)) },
                            )
                            SettingsSwitchRow(
                                checked = settings.useStoredTags,
                                enabled = idle && settings.modeEnum == AnalysisModeUi.RG1,
                                title = "Reuse stored ReplayGain tags (-s R)",
                                subtitle = "Applies gain from trusted existing REPLAYGAIN_* tags without re-decoding (RG 1.0 mode only).",
                                onCheckedChange = { onUpdateSettings(settings.copy(useStoredTags = it)) },
                            )
                            SettingsSwitchRow(
                                checked = settings.wrap,
                                enabled = idle,
                                title = "Wrap 8-bit global_gain values (-w)",
                                subtitle = "Wraps gain values around 0–255 instead of saturating. Leave off for normal audio libraries.",
                                onCheckedChange = { onUpdateSettings(settings.copy(wrap = it)) },
                            )
                        }

                        // 3. MP3 Tag Container Layout
                        SettingsSectionCard(title = "MP3 Tag Container Layout") {
                            TagLayoutUi.entries.forEach { layout ->
                                SettingsRadioOptionRow(
                                    selected = settings.tagLayoutEnum == layout,
                                    enabled = idle,
                                    title = layout.label,
                                    subtitle = layout.description,
                                    onClick = {
                                        if (idle) onUpdateSettings(settings.copy(tagLayout = layout.id))
                                    },
                                )
                            }
                        }

                        // 4. Appearance & Material You Personalization
                        SettingsSectionCard(title = "Appearance & Material 3 Expressive Theme") {
                            SettingsSwitchRow(
                                checked = useDynamicColor,
                                enabled = true,
                                title = "Material You dynamic color",
                                subtitle = "Harmonizes tonal surfaces and accents with your Googlebook or Android wallpaper.",
                                onCheckedChange = onDynamicColorChange,
                            )

                            Text(
                                text = "Color Mode",
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                            SingleChoiceSegmentedButtonRow(
                                modifier = Modifier.widthIn(max = 460.dp),
                            ) {
                                ThemePreference.entries.forEachIndexed { idx, pref ->
                                    SegmentedButton(
                                        selected = themePreference == pref,
                                        onClick = { onThemePreferenceChange(pref) },
                                        shape = SegmentedButtonDefaults.itemShape(
                                            index = idx,
                                            count = ThemePreference.entries.size,
                                        ),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .pointerHoverIcon(PointerIcon.Hand),
                                    ) {
                                        Text(pref.label, maxLines = 1, softWrap = false)
                                    }
                                }
                            }

                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                            Text(
                                text = "Engine Message Language",
                                style = MaterialTheme.typography.titleSmall,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                LanguageChip(
                                    label = "System default",
                                    selected = settings.uiLanguage == null,
                                    onClick = { onUpdateSettings(settings.copy(uiLanguage = null)) },
                                )
                                snapshot.languages.forEach { lang ->
                                    LanguageChip(
                                        label = lang.nativeName,
                                        selected = settings.uiLanguage == lang.code,
                                        onClick = { onUpdateSettings(settings.copy(uiLanguage = lang.code)) },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            ScrubbableScrollStateScrollbar(
                scrollState = scrollState,
                modifier = Modifier.align(Alignment.CenterEnd),
            )
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit,
) {
    ElevatedCard(
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(20.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            content()
        }
    }
}

@Composable
private fun SettingsRadioOptionRow(
    selected: Boolean,
    enabled: Boolean,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .desktopFocusRing(interactionSource, RoundedCornerShape(12.dp))
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .pointerHoverIcon(if (enabled) PointerIcon.Hand else PointerIcon.Default)
            .padding(vertical = 4.dp),
    ) {
        RadioButton(
            selected = selected,
            onClick = onClick,
            enabled = enabled,
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    checked: Boolean,
    enabled: Boolean,
    title: String,
    subtitle: String,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            modifier = Modifier.pointerHoverIcon(if (enabled) PointerIcon.Hand else PointerIcon.Default),
        )
    }
}

@Composable
private fun LanguageChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        shape = CircleShape,
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}
