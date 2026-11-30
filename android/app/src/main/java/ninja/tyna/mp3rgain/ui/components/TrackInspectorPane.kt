package ninja.tyna.mp3rgain.ui.components

import android.net.Uri
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.Audiotrack
import androidx.compose.material.icons.outlined.AutoGraph
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.onLayoutRectChanged
import androidx.compose.ui.mediaQuery
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.UiMediaScope
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import ninja.tyna.mp3rgain.R
import ninja.tyna.mp3rgain.model.EngineAction
import ninja.tyna.mp3rgain.model.EngineSnapshot
import ninja.tyna.mp3rgain.model.FileRow
import ninja.tyna.mp3rgain.ui.adaptive.DesktopIconButton
import ninja.tyna.mp3rgain.ui.adaptive.ScrubbableScrollStateScrollbar
import ninja.tyna.mp3rgain.ui.theme.TabularNumericStyle
import java.io.File
import kotlin.math.pow

/**
 * Placeholder shown in the right detail pane on expanded/desktop windows when no
 * track is selected yet (per `adaptive` skill Step 3.1 `detailPlaceholder`).
 */
@Composable
fun InspectorPlaceholderPane(modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.fillMaxSize(),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.secondaryContainer),
            ) {
                Icon(
                    imageVector = Icons.Outlined.GraphicEq,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(28.dp),
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = "Track & Loudness Inspector",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Select any audio file in the workspace to inspect its loudness gauge, ReplayGain & undo tags, and A/B normalized audio preview.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/**
 * Detail / Inspector pane for a selected [FileRow].
 *
 * - Deactivates mobile back-arrow automatically when displayed side-by-side in a
 *   multi-pane layout (`showBackButton = !isSideBySidePane`, per `adaptive` Step 3.1).
 * - Adapts to Foldable **Tabletop** posture (`mediaQuery { windowPosture == UiMediaScope.Posture.Tabletop }`,
 *   per `adaptive` Step 8): renders the visual loudness gauge & metadata above the physical
 *   hinge on the upright screen, and places audio preview & gain controls below the hinge
 *   on the flat surface!
 * - Preserves `ExoPlayer` playback state (`savedPositionMs` and `savedPlayWhenReady`) across
 *   configuration changes per `adaptive` Step 6.4.
 */
@OptIn(
    ExperimentalComposeUiApi::class,
    androidx.compose.ui.ExperimentalMediaQueryApi::class,
)
@Composable
fun TrackInspectorPane(
    row: FileRow,
    snapshot: EngineSnapshot,
    isSideBySidePane: Boolean,
    onBack: () -> Unit,
    onCloseDesktopInspector: () -> Unit,
    onRunAction: (EngineAction) -> Unit,
    onRevealFile: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isTabletop = mediaQuery { windowPosture.isTabletop }
    val adaptiveInfo = currentWindowAdaptiveInfoV2()
    val density = LocalDensity.current
    var containerWindowTopPx by remember { mutableFloatStateOf(0f) }

    val hingeBounds = remember(adaptiveInfo) {
        adaptiveInfo.windowPosture.hingeList.firstOrNull { !it.isVertical }?.bounds
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
            .fillMaxSize()
            .onLayoutRectChanged(throttleMillis = 32L, debounceMillis = 0L) { bounds ->
                containerWindowTopPx = bounds.positionInWindow.y.toFloat()
            },
    ) {
        if (isTabletop) {
            val localHingeTopDp = hingeBounds?.let { rect ->
                with(density) { (rect.top - containerWindowTopPx).coerceAtLeast(120f).toDp() }
            }
            val localHingeGapDp = hingeBounds?.let { rect ->
                with(density) { rect.height.coerceAtLeast(0f).toDp() }
            } ?: 16.dp

            Column(modifier = Modifier.fillMaxSize()) {
                // Upright Top Display: Visual Loudness Meter & Metadata
                val topScroll = rememberScrollState()
                Box(
                    modifier = if (localHingeTopDp != null) {
                        Modifier
                            .fillMaxWidth()
                            .height(localHingeTopDp)
                    } else {
                        Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    }
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(topScroll)
                            .padding(16.dp),
                    ) {
                        InspectorHeader(
                            row = row,
                            showBackButton = !isSideBySidePane,
                            showCloseButton = isSideBySidePane,
                            onBack = onBack,
                            onClose = onCloseDesktopInspector,
                        )
                        LoudnessGaugeCard(row = row, snapshot = snapshot)
                        MetadataAndTagsCard(row = row)
                    }
                    ScrubbableScrollStateScrollbar(
                        scrollState = topScroll,
                        modifier = Modifier.align(Alignment.CenterEnd),
                    )
                }

                Spacer(Modifier.height(localHingeGapDp))

                // Flat Bottom Surface: Hands-free Playback Scrubber & Gain Controls
                val bottomScroll = rememberScrollState()
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(bottomScroll)
                            .padding(16.dp),
                    ) {
                        AudioPreviewCard(row = row)
                        InspectorQuickActionsCard(
                            row = row,
                            isProcessing = snapshot.isProcessing,
                            onRunAction = onRunAction,
                            onRevealFile = onRevealFile,
                        )
                    }
                    ScrubbableScrollStateScrollbar(
                        scrollState = bottomScroll,
                        modifier = Modifier.align(Alignment.CenterEnd),
                    )
                }
            }
        } else {
            val scrollState = rememberScrollState()
            Box(modifier = Modifier.fillMaxSize()) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(scrollState)
                        .padding(start = 16.dp, end = 22.dp, top = 14.dp, bottom = 20.dp),
                ) {
                    InspectorHeader(
                        row = row,
                        showBackButton = !isSideBySidePane,
                        showCloseButton = isSideBySidePane,
                        onBack = onBack,
                        onClose = onCloseDesktopInspector,
                    )
                    LoudnessGaugeCard(row = row, snapshot = snapshot)
                    AudioPreviewCard(row = row)
                    InspectorQuickActionsCard(
                        row = row,
                        isProcessing = snapshot.isProcessing,
                        onRunAction = onRunAction,
                        onRevealFile = onRevealFile,
                    )
                    MetadataAndTagsCard(row = row)
                }

                ScrubbableScrollStateScrollbar(
                    scrollState = scrollState,
                    modifier = Modifier.align(Alignment.CenterEnd),
                )
            }
        }
    }
}

@Composable
private fun InspectorHeader(
    row: FileRow,
    showBackButton: Boolean,
    showCloseButton: Boolean,
    onBack: () -> Unit,
    onClose: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        // Detail screens MUST NOT show a back arrow when on a side-by-side list-detail layout
        if (showBackButton) {
            DesktopIconButton(
                tooltip = "Back to file list",
                onClick = onBack,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = "Back to file list",
                )
            }
        } else {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Audiotrack,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = row.filename,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (row.directory.isNotEmpty()) {
                Text(
                    text = row.directory,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (showCloseButton) {
            DesktopIconButton(
                tooltip = stringResource(R.string.cd_close_inspector),
                onClick = onClose,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = stringResource(R.string.cd_close_inspector),
                )
            }
        }
    }
}

/**
 * Custom zero-allocation `Modifier.drawWithCache` Loudness & Peak Headroom meter.
 */
@Composable
private fun LoudnessGaugeCard(
    row: FileRow,
    snapshot: EngineSnapshot,
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary
    val errorColor = MaterialTheme.colorScheme.error
    val trackBgColor = MaterialTheme.colorScheme.surfaceContainerHighest

    val displayedTarget = snapshot.settings.displayedTarget
    val measuredVol = row.volume
    val unit = snapshot.unitLabel

    ElevatedCard(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "Loudness & Gain Delta",
                    style = MaterialTheme.typography.titleSmall,
                )
                RowStatusBadge(row)
            }

            // Visual loudness bar cached in Draw phase (`drawWithCache`)
            val minScale = if (unit == "LUFS") -36.0 else 72.0
            val maxScale = if (unit == "LUFS") -4.0 else 104.0
            val targetFraction = ((displayedTarget - minScale) / (maxScale - minScale)).toFloat().coerceIn(0f, 1f)
            val currentFraction = measuredVol?.let {
                ((it - minScale) / (maxScale - minScale)).toFloat().coerceIn(0.02f, 1f)
            } ?: 0f

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(22.dp)
                    .drawWithCache {
                        val corner = CornerRadius(size.height / 2f, size.height / 2f)
                        val barColor = when {
                            row.hasAnyClippingRisk -> errorColor
                            measuredVol != null -> primaryColor
                            else -> trackBgColor
                        }
                        onDrawBehind {
                            drawRoundRect(
                                color = trackBgColor,
                                cornerRadius = corner,
                            )
                            if (currentFraction > 0f) {
                                drawRoundRect(
                                    color = barColor,
                                    size = Size(size.width * currentFraction, size.height),
                                    cornerRadius = corner,
                                )
                            }
                            // Target reference marker line
                            val markerX = size.width * targetFraction
                            drawLine(
                                color = tertiaryColor,
                                start = Offset(markerX, 0f),
                                end = Offset(markerX, size.height),
                                strokeWidth = 3.dp.toPx(),
                            )
                        }
                    },
            )

            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                GaugeStat("Current", measuredVol?.let { "%.1f %s".format(it, unit) } ?: "Unscanned")
                GaugeStat("Target", "%.1f %s".format(displayedTarget, unit))
                GaugeStat(
                    label = "Track Gain",
                    value = row.trackGain?.let { "%+.2f dB".format(it) } ?: "—",
                    isAlert = row.trackClip,
                )
                GaugeStat(
                    label = "Album Gain",
                    value = row.albumGain?.let { "%+.2f dB".format(it) } ?: "—",
                    isAlert = row.albumClip,
                )
            }
        }
    }
}

@Composable
private fun GaugeStat(label: String, value: String, isAlert: Boolean = false) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = TabularNumericStyle.copy(fontWeight = FontWeight.SemiBold),
            color = if (isAlert) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        )
    }
}

/**
 * Lossless Audio Preview card using Media3 [ExoPlayer] with full configuration-change
 * playback state preservation (`savedPositionMs` and `savedPlayWhenReady`, per `adaptive`
 * skill Step 6.4) plus an A/B Normalized Gain toggle!
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AudioPreviewCard(row: FileRow) {
    val inPreview = LocalInspectionMode.current
    val localFileExists = remember(row.stagedPath) {
        !inPreview && !row.stagedPath.contains("://") && File(row.stagedPath).isFile
    }
    var simulateGain by rememberSaveable(row.stagedPath) { mutableStateOf(true) }

    ElevatedCard(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "A/B Loudness Preview",
                    style = MaterialTheme.typography.titleSmall,
                )
                ToggleButton(
                    checked = simulateGain,
                    onCheckedChange = { simulateGain = it },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .pointerHoverIcon(PointerIcon.Hand),
                ) {
                    Text(
                        text = if (simulateGain) "Normalized (After)" else "Original (Before)",
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }

            if (localFileExists) {
                ExoPlayerPreviewControls(
                    stagedPath = row.stagedPath,
                    gainDb = if (simulateGain) (row.trackGain ?: 0.0) else 0.0,
                )
            } else {
                Text(
                    text = "Audio preview activates automatically when a local MP3, M4A, or AAC track is staged.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ExoPlayerPreviewControls(
    stagedPath: String,
    gainDb: Double,
) {
    val context = LocalContext.current
    var savedPositionMs by rememberSaveable(stagedPath) { mutableLongStateOf(0L) }
    var savedPlayWhenReady by rememberSaveable(stagedPath) { mutableStateOf(false) }
    var durationMs by remember(stagedPath) { mutableLongStateOf(0L) }

    val player = remember(stagedPath) {
        ExoPlayer.Builder(context.applicationContext).build().apply {
            setMediaItem(MediaItem.fromUri(Uri.fromFile(File(stagedPath))))
            repeatMode = Player.REPEAT_MODE_ONE
            playWhenReady = savedPlayWhenReady
            seekTo(savedPositionMs)
            prepare()
        }
    }

    // Apply live A/B ReplayGain linear amplitude factor (clamped to 0..1f for Media3 volume)
    LaunchedEffect(player, gainDb) {
        val linear = 10.0.pow(gainDb / 20.0).toFloat().coerceIn(0.05f, 1.0f)
        player.volume = linear
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                savedPlayWhenReady = playWhenReady
                savedPositionMs = player.currentPosition.coerceAtLeast(0L)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY && player.duration > 0L) {
                    durationMs = player.duration
                }
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int,
            ) {
                savedPositionMs = newPosition.positionMs.coerceAtLeast(0L)
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    LaunchedEffect(player, savedPlayWhenReady) {
        while (isActive && savedPlayWhenReady) {
            savedPositionMs = player.currentPosition.coerceAtLeast(0L)
            if (player.duration > 0L) durationMs = player.duration
            delay(200L)
        }
    }

    // Guard LifecycleStartEffect per `adaptive` skill Step 6.4 so paused audio never auto-plays
    // and onStopOrDispose preserves `wasPlaying`!
    LifecycleStartEffect(player) {
        if (savedPlayWhenReady) {
            player.play()
        }
        onStopOrDispose {
            val wasPlaying = player.playWhenReady
            savedPositionMs = player.currentPosition.coerceAtLeast(0L)
            player.pause()
            savedPlayWhenReady = wasPlaying
        }
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        val label = if (savedPlayWhenReady) {
            stringResource(R.string.cd_pause_preview)
        } else {
            stringResource(R.string.cd_play_preview)
        }
        DesktopIconButton(
            tooltip = label,
            onClick = {
                if (player.isPlaying || savedPlayWhenReady) {
                    player.pause()
                    savedPlayWhenReady = false
                } else {
                    player.play()
                    savedPlayWhenReady = true
                }
            },
            selected = savedPlayWhenReady,
        ) {
            Icon(
                imageVector = if (savedPlayWhenReady) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                contentDescription = label,
            )
        }

        val total = durationMs.coerceAtLeast(1L)
        val fraction = (savedPositionMs.toFloat() / total.toFloat()).coerceIn(0f, 1f)
        Slider(
            value = fraction,
            onValueChange = { ratio ->
                val seekTarget = (ratio * total).toLong().coerceAtLeast(0L)
                savedPositionMs = seekTarget
                player.seekTo(seekTarget)
            },
            modifier = Modifier.weight(1f),
        )

        Text(
            text = formatDurationMs(savedPositionMs),
            style = TabularNumericStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun formatDurationMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return "%d:%02d".format(min, sec)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InspectorQuickActionsCard(
    row: FileRow,
    isProcessing: Boolean,
    onRunAction: (EngineAction) -> Unit,
    onRevealFile: (Int) -> Unit,
) {
    ElevatedCard(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(16.dp),
        ) {
            Text(
                text = "Track Actions",
                style = MaterialTheme.typography.titleSmall,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                FilledTonalButton(
                    onClick = { onRunAction(EngineAction.TRACK_ANALYSIS) },
                    enabled = !isProcessing,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .pointerHoverIcon(if (!isProcessing) PointerIcon.Hand else PointerIcon.Default),
                ) {
                    Icon(Icons.Outlined.Analytics, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Analyze", maxLines = 1, softWrap = false)
                }

                Button(
                    onClick = { onRunAction(EngineAction.APPLY_TRACK_GAIN) },
                    enabled = !isProcessing,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .pointerHoverIcon(if (!isProcessing) PointerIcon.Hand else PointerIcon.Default),
                ) {
                    Icon(Icons.Outlined.AutoGraph, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Apply Gain", maxLines = 1, softWrap = false)
                }

                OutlinedButton(
                    onClick = { onRunAction(EngineAction.UNDO) },
                    enabled = !isProcessing,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .pointerHoverIcon(if (!isProcessing) PointerIcon.Hand else PointerIcon.Default),
                ) {
                    Icon(Icons.AutoMirrored.Outlined.Undo, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Undo", maxLines = 1, softWrap = false)
                }

                OutlinedButton(
                    onClick = { onRevealFile(row.index) },
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .pointerHoverIcon(PointerIcon.Hand),
                ) {
                    Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Show in Files", maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

@Composable
private fun MetadataAndTagsCard(row: FileRow) {
    val meta = row.meta

    ElevatedCard(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(16.dp),
        ) {
            Text(
                text = "Audio Stream & Stored Tags",
                style = MaterialTheme.typography.titleSmall,
            )

            InfoKeyValueRow("Container", meta?.container ?: "Audio")
            row.bitrateKbps?.let { kbps ->
                val modeSuffix = if (row.bitrateMode.isNotEmpty()) " (${row.bitrateMode})" else ""
                InfoKeyValueRow("Bitrate", "%.0f kbps%s".format(kbps, modeSuffix))
            }
            if (meta != null && meta.sizeBytes > 0L) {
                InfoKeyValueRow("File size", "%.2f MB".format(meta.sizeBytes / (1024.0 * 1024.0)))
            }
            meta?.artist?.let { InfoKeyValueRow("Artist", it) }
            meta?.album?.let { InfoKeyValueRow("Album", it) }
            if (meta?.track != null) {
                val pos = if (meta.disc != null) "Disc ${meta.disc}, Track ${meta.track}" else "Track ${meta.track}"
                InfoKeyValueRow("Position", pos)
            }
            row.albumLabel?.let { InfoKeyValueRow("Grouped album", it) }

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            Text(
                text = row.storedTagFormat?.let { "Stored ReplayGain / Undo ($it)" }
                    ?: "Stored ReplayGain / Undo",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )

            if (row.storedTags.isEmpty()) {
                Text(
                    text = if (row.storedTagFormat != null) {
                        "No ReplayGain or MP3GAIN_UNDO tags present in file."
                    } else {
                        "Run Check Stored Tags to inspect raw frame tags."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                row.storedTags.forEach { pair ->
                    InfoKeyValueRow(pair.key, pair.value)
                }
            }
        }
    }
}

@Composable
private fun InfoKeyValueRow(key: String, value: String) {
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = key,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.44f),
        )
        Text(
            text = value,
            style = TabularNumericStyle,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(0.56f),
        )
    }
}
