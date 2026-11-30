package ninja.tyna.mp3rgain.ui.adaptive

import android.content.ClipData
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Point
import android.graphics.Rect
import android.graphics.RectF
import android.os.Build
import android.view.DragEvent
import android.view.PointerIcon as AndroidPointerIcon
import android.view.View
import android.view.WindowInsets as PlatformWindowInsets
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.computedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.toAndroidDragEvent
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import kotlinx.coroutines.launch
import ninja.tyna.mp3rgain.model.ClickModeUi
import kotlin.math.abs
import kotlin.math.roundToInt

const val SCROLLBAR_VERTICAL_TAG = "mp3rgain_vertical_scrollbar"
const val SCROLLBAR_HORIZONTAL_TAG = "mp3rgain_horizontal_scrollbar"

val MIN_WINDOW_CONTROLS_RESERVE = 144.dp

data class CaptionBarMetrics(
    val height: Dp,
    val startReserve: Dp,
    val endReserve: Dp,
    val topStatusInset: Dp,
    val hasDesktopCaption: Boolean,
)

/**
 * Computes Googlebook / Android Desktop caption bar layout metrics:
 * - Enforces `>= 144.dp` minimum reserve on the window-controls side (`-`, `□`, `×`)
 *   whenever `capTopPx > 0`, even during narrow (`360dp`) freeform resizes when
 *   `getBoundingRects` may omit rects.
 * - Ignores/clamps oversized bounding rects (`> 45%` of window width) so header
 *   content never shifts toward the center when maximized (`1280dp+`).
 */
internal fun computeCaptionBarMetrics(
    windowWidthPx: Int,
    capTopPx: Int,
    statusTopPx: Int,
    cutoutTopPx: Int,
    boundingRects: List<Rect>,
    isRtl: Boolean,
    density: Density,
): CaptionBarMetrics = with(density) {
    val safeWidthPx = windowWidthPx.coerceAtLeast(1)
    val maxValidRectWidthPx = (safeWidthPx * 0.45f).roundToInt()

    var leftBlockedPx = 0
    var rightBlockedPx = 0
    if (capTopPx > 0) {
        val midX = safeWidthPx / 2
        for (rect in boundingRects) {
            val w = rect.width()
            if (w <= 0 || w > maxValidRectWidthPx) {
                // Clamp/ignore oversized rect (> 45% of window width) so left-aligned
                // title & search controls never shift to the center when maximized.
                continue
            }
            if (rect.centerX() < midX) {
                leftBlockedPx = maxOf(leftBlockedPx, rect.right.coerceAtLeast(0))
            } else {
                rightBlockedPx = maxOf(rightBlockedPx, (safeWidthPx - rect.left).coerceAtLeast(0))
            }
        }
    }

    val rawStartDp = (if (isRtl) rightBlockedPx else leftBlockedPx).toDp()
    val rawEndDp = (if (isRtl) leftBlockedPx else rightBlockedPx).toDp()
    val endReserve = if (capTopPx > 0) max(MIN_WINDOW_CONTROLS_RESERVE, rawEndDp) else 0.dp
    val startReserve = if (capTopPx > 0) rawStartDp else 0.dp

    val minHeaderHeight = (52f * density.fontScale.coerceIn(1f, 1.3f)).dp
    val topStatusInset = if (capTopPx == 0 && statusTopPx > 0) {
        maxOf(statusTopPx, cutoutTopPx).toDp()
    } else {
        0.dp
    }
    val totalHeight = if (capTopPx == 0 && statusTopPx > 0) {
        topStatusInset + minHeaderHeight
    } else {
        max(minHeaderHeight, capTopPx.toDp())
    }

    CaptionBarMetrics(
        height = totalHeight,
        startReserve = startReserve,
        endReserve = endReserve,
        topStatusInset = topStatusInset,
        hasDesktopCaption = capTopPx > 0,
    )
}

@Composable
fun rememberCaptionBarMetrics(): CaptionBarMetrics {
    val view = LocalView.current
    val density = LocalDensity.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    var revision by remember { mutableIntStateOf(0) }

    DisposableEffect(view) {
        val layoutListener = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            revision++
        }
        view.addOnLayoutChangeListener(layoutListener)
        ViewCompat.setOnApplyWindowInsetsListener(view) { _, insets ->
            revision++
            insets
        }
        onDispose {
            view.removeOnLayoutChangeListener(layoutListener)
            ViewCompat.setOnApplyWindowInsetsListener(view, null)
        }
    }

    return remember(view, density, isRtl, revision) {
        val rootCompat = ViewCompat.getRootWindowInsets(view)
        val capTopPx = rootCompat?.getInsets(WindowInsetsCompat.Type.captionBar())?.top ?: 0
        val statusTopPx = rootCompat?.getInsets(WindowInsetsCompat.Type.statusBars())?.top ?: 0
        val cutoutTopPx = rootCompat?.getInsets(WindowInsetsCompat.Type.displayCutout())?.top ?: 0
        val rects: List<Rect> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            view.rootWindowInsets?.getBoundingRects(PlatformWindowInsets.Type.captionBar()).orEmpty()
        } else {
            emptyList()
        }
        val widthPx = view.width.takeIf { it > 0 } ?: view.resources.displayMetrics.widthPixels
        computeCaptionBarMetrics(
            windowWidthPx = widthPx,
            capTopPx = capTopPx,
            statusTopPx = statusTopPx,
            cutoutTopPx = cutoutTopPx,
            boundingRects = rects,
            isRtl = isRtl,
            density = density,
        )
    }
}

/**
 * Wraps a single interactive control in a Material 3 [TooltipBox] + [PlainTooltip]
 * positioned below (or above) the anchor for mouse/trackpad hover, keyboard focus,
 * and touch education.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpressiveTooltipBox(
    tooltip: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val tooltipState = rememberTooltipState()
    val positionProvider = TooltipDefaults.rememberTooltipPositionProvider(
        positioning = TooltipAnchorPosition.Below,
    )
    TooltipBox(
        positionProvider = positionProvider,
        tooltip = {
            PlainTooltip {
                Text(text = tooltip)
            }
        },
        state = tooltipState,
        modifier = modifier,
        content = content,
    )
}

/**
 * Desktop-grade Material 3 icon button meeting Tier 2 & Tier 1 requirements:
 * - Guaranteed `>= 48.dp × 48.dp` hit target
 * - [TooltipBox] + [PlainTooltip] hover label
 * - Visual hover highlight and `2.dp` keyboard focus indicator
 * - [PointerIcon.Hand] when enabled, [PointerIcon.Default] when disabled
 */
@Composable
fun DesktopIconButton(
    tooltip: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    selected: Boolean = false,
    shape: Shape = CircleShape,
    content: @Composable () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val isHovered by interactionSource.collectIsHoveredAsState()
    val focusColor = MaterialTheme.colorScheme.primary
    val hoverContainer = if (selected) {
        MaterialTheme.colorScheme.secondaryContainer
    } else if (isHovered && enabled) {
        MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.85f)
    } else {
        Color.Transparent
    }

    ExpressiveTooltipBox(tooltip = tooltip, modifier = modifier) {
        IconButton(
            onClick = onClick,
            enabled = enabled,
            interactionSource = interactionSource,
            colors = IconButtonDefaults.iconButtonColors(
                containerColor = hoverContainer,
                contentColor = if (selected) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            ),
            modifier = Modifier
                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                .clip(shape)
                .then(
                    if (isFocused) {
                        Modifier.border(2.dp, focusColor, shape)
                    } else {
                        Modifier
                    }
                )
                .pointerHoverIcon(if (enabled) PointerIcon.Hand else PointerIcon.Default),
            content = content,
        )
    }
}

/**
 * Modifier adding a visible `2.dp` keyboard focus ring when navigated via `Tab`
 * or arrow keys.
 */
@Composable
fun Modifier.desktopFocusRing(
    interactionSource: MutableInteractionSource,
    shape: Shape = RoundedCornerShape(12.dp),
): Modifier {
    val isFocused by interactionSource.collectIsFocusedAsState()
    return if (isFocused) {
        this.border(2.dp, MaterialTheme.colorScheme.primary, shape)
    } else {
        this
    }
}

/** Pointer cursors for desktop resize splitters, draggable items, and busy regions. */
val HorizontalResizePointerIcon: PointerIcon
    get() = PointerIcon(AndroidPointerIcon.TYPE_HORIZONTAL_DOUBLE_ARROW)

val GrabPointerIcon: PointerIcon
    get() = PointerIcon(AndroidPointerIcon.TYPE_GRAB)

val GrabbingPointerIcon: PointerIcon
    get() = PointerIcon(AndroidPointerIcon.TYPE_GRABBING)

val WaitPointerIcon: PointerIcon
    get() = PointerIcon(AndroidPointerIcon.TYPE_WAIT)

/**
 * Visible, mouse/trackpad-scrubbable vertical scrollbar for [LazyListState].
 */
@Composable
fun ScrubbableVerticalScrollbar(
    listState: LazyListState,
    modifier: Modifier = Modifier,
    testTag: String = SCROLLBAR_VERTICAL_TAG,
) {
    val showScrollbar by remember(listState) {
        computedStateOf { listState.canScrollForward || listState.canScrollBackward }
    }
    if (!showScrollbar) return

    val scope = rememberCoroutineScope()
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    var isDragging by remember { mutableStateOf(false) }
    var trackHeightPx by remember { mutableIntStateOf(0) }

    val metrics by remember(listState, trackHeightPx) {
        computedStateOf {
            val info = listState.layoutInfo
            val totalItems = info.totalItemsCount.coerceAtLeast(1)
            val visibleCount = info.visibleItemsInfo.size.coerceAtLeast(1)
            val fractionVisible = (visibleCount.toFloat() / totalItems.toFloat()).coerceIn(0.08f, 1f)
            val thumbHeightPx = (trackHeightPx * fractionVisible).roundToInt().coerceAtLeast(36)
            val maxScrollItems = (totalItems - visibleCount).coerceAtLeast(1)
            val progress = (listState.firstVisibleItemIndex.toFloat() / maxScrollItems.toFloat()).coerceIn(0f, 1f)
            val thumbOffsetPx = ((trackHeightPx - thumbHeightPx).coerceAtLeast(0) * progress).roundToInt()
            Triple(thumbHeightPx, thumbOffsetPx, totalItems)
        }
    }

    val density = LocalDensity.current
    val thumbWidth = if (isHovered || isDragging) 10.dp else 6.dp
    val thumbColor = if (isDragging) {
        MaterialTheme.colorScheme.primary
    } else if (isHovered) {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
    }

    Box(
        modifier = modifier
            .fillMaxHeight()
            .width(14.dp)
            .padding(vertical = 4.dp, horizontal = 2.dp)
            .onSizeChanged { trackHeightPx = it.height }
            .hoverable(interactionSource)
            .pointerHoverIcon(if (isDragging) GrabbingPointerIcon else PointerIcon.Hand)
            .pointerInput(listState) {
                detectTapGestures { tapOffset ->
                    val total = listState.layoutInfo.totalItemsCount
                    if (total > 0 && trackHeightPx > 0) {
                        val ratio = (tapOffset.y / trackHeightPx.toFloat()).coerceIn(0f, 1f)
                        val targetIndex = (ratio * (total - 1)).roundToInt().coerceIn(0, total - 1)
                        scope.launch { listState.scrollToItem(targetIndex) }
                    }
                }
            }
            .pointerInput(listState) {
                var dragFraction = 0f
                detectVerticalDragGestures(
                    onDragStart = { startOffset ->
                        isDragging = true
                        dragFraction = if (trackHeightPx > 0) {
                            (startOffset.y / trackHeightPx.toFloat()).coerceIn(0f, 1f)
                        } else {
                            0f
                        }
                    },
                    onDragEnd = { isDragging = false },
                    onDragCancel = { isDragging = false },
                    onVerticalDrag = { change, dragAmount ->
                        change.consume()
                        if (trackHeightPx <= 0) return@detectVerticalDragGestures
                        val total = listState.layoutInfo.totalItemsCount
                        if (total <= 1) return@detectVerticalDragGestures
                        dragFraction = (dragFraction + dragAmount / trackHeightPx.toFloat()).coerceIn(0f, 1f)
                        val targetIndex = (dragFraction * (total - 1)).roundToInt().coerceIn(0, total - 1)
                        scope.launch { listState.scrollToItem(targetIndex) }
                    },
                )
            }
            .testTag(testTag),
        contentAlignment = Alignment.TopEnd,
    ) {
        val (thumbHeightPx, thumbOffsetPx, _) = metrics
        Box(
            modifier = Modifier
                .offset { IntOffset(0, thumbOffsetPx) }
                .width(thumbWidth)
                .height(with(density) { thumbHeightPx.toDp() })
                .clip(CircleShape)
                .background(thumbColor)
        )
    }
}

/**
 * Visible, mouse/trackpad-scrubbable vertical scrollbar for [LazyGridState].
 */
@Composable
fun ScrubbableGridVerticalScrollbar(
    gridState: LazyGridState,
    modifier: Modifier = Modifier,
    testTag: String = "${SCROLLBAR_VERTICAL_TAG}_grid",
) {
    val showScrollbar by remember(gridState) {
        computedStateOf { gridState.canScrollForward || gridState.canScrollBackward }
    }
    if (!showScrollbar) return

    val scope = rememberCoroutineScope()
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    var isDragging by remember { mutableStateOf(false) }
    var trackHeightPx by remember { mutableIntStateOf(0) }

    val metrics by remember(gridState, trackHeightPx) {
        computedStateOf {
            val info = gridState.layoutInfo
            val totalItems = info.totalItemsCount.coerceAtLeast(1)
            val visibleCount = info.visibleItemsInfo.size.coerceAtLeast(1)
            val fractionVisible = (visibleCount.toFloat() / totalItems.toFloat()).coerceIn(0.1f, 1f)
            val thumbHeightPx = (trackHeightPx * fractionVisible).roundToInt().coerceAtLeast(36)
            val maxScrollItems = (totalItems - visibleCount).coerceAtLeast(1)
            val progress = (gridState.firstVisibleItemIndex.toFloat() / maxScrollItems.toFloat()).coerceIn(0f, 1f)
            val thumbOffsetPx = ((trackHeightPx - thumbHeightPx).coerceAtLeast(0) * progress).roundToInt()
            thumbHeightPx to thumbOffsetPx
        }
    }

    val density = LocalDensity.current
    val thumbWidth = if (isHovered || isDragging) 10.dp else 6.dp
    val thumbColor = if (isDragging) {
        MaterialTheme.colorScheme.primary
    } else if (isHovered) {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
    }

    Box(
        modifier = modifier
            .fillMaxHeight()
            .width(14.dp)
            .padding(vertical = 4.dp, horizontal = 2.dp)
            .onSizeChanged { trackHeightPx = it.height }
            .hoverable(interactionSource)
            .pointerHoverIcon(if (isDragging) GrabbingPointerIcon else PointerIcon.Hand)
            .pointerInput(gridState) {
                var dragFraction = 0f
                detectVerticalDragGestures(
                    onDragStart = { offset ->
                        isDragging = true
                        dragFraction = if (trackHeightPx > 0) (offset.y / trackHeightPx).coerceIn(0f, 1f) else 0f
                    },
                    onDragEnd = { isDragging = false },
                    onDragCancel = { isDragging = false },
                    onVerticalDrag = { change, dragAmount ->
                        change.consume()
                        if (trackHeightPx <= 0) return@detectVerticalDragGestures
                        val total = gridState.layoutInfo.totalItemsCount
                        if (total <= 1) return@detectVerticalDragGestures
                        dragFraction = (dragFraction + dragAmount / trackHeightPx).coerceIn(0f, 1f)
                        val target = (dragFraction * (total - 1)).roundToInt().coerceIn(0, total - 1)
                        scope.launch { gridState.scrollToItem(target) }
                    },
                )
            }
            .testTag(testTag),
        contentAlignment = Alignment.TopEnd,
    ) {
        val (thumbHeightPx, thumbOffsetPx) = metrics
        Box(
            modifier = Modifier
                .offset { IntOffset(0, thumbOffsetPx) }
                .width(thumbWidth)
                .height(with(density) { thumbHeightPx.toDp() })
                .clip(CircleShape)
                .background(thumbColor)
        )
    }
}

/**
 * Visible, mouse/trackpad-scrubbable vertical or horizontal scrollbar for [ScrollState].
 */
@Composable
fun ScrubbableScrollStateScrollbar(
    scrollState: ScrollState,
    isVertical: Boolean = true,
    modifier: Modifier = Modifier,
    testTag: String = if (isVertical) "${SCROLLBAR_VERTICAL_TAG}_pane" else SCROLLBAR_HORIZONTAL_TAG,
) {
    val showScrollbar by remember(scrollState) {
        computedStateOf { scrollState.maxValue > 0 && scrollState.maxValue < Int.MAX_VALUE }
    }
    if (!showScrollbar) return

    val scope = rememberCoroutineScope()
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    var isDragging by remember { mutableStateOf(false) }
    var trackLengthPx by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current

    val thumbColor = if (isDragging) {
        MaterialTheme.colorScheme.primary
    } else if (isHovered) {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
    }

    if (isVertical) {
        val thickness = if (isHovered || isDragging) 10.dp else 6.dp
        Box(
            modifier = modifier
                .fillMaxHeight()
                .width(14.dp)
                .padding(vertical = 4.dp, horizontal = 2.dp)
                .onSizeChanged { trackLengthPx = it.height }
                .hoverable(interactionSource)
                .pointerHoverIcon(if (isDragging) GrabbingPointerIcon else PointerIcon.Hand)
                .pointerInput(scrollState) {
                    detectVerticalDragGestures(
                        onDragStart = { isDragging = true },
                        onDragEnd = { isDragging = false },
                        onDragCancel = { isDragging = false },
                        onVerticalDrag = { change, dragAmount ->
                            change.consume()
                            if (trackLengthPx <= 0) return@detectVerticalDragGestures
                            val contentTotal = trackLengthPx + scrollState.maxValue
                            val delta = (dragAmount / trackLengthPx.toFloat()) * contentTotal
                            scope.launch { scrollState.scrollBy(delta) }
                        },
                    )
                }
                .testTag(testTag),
            contentAlignment = Alignment.TopEnd,
        ) {
            val viewport = scrollState.viewportSize.coerceAtLeast(1)
            val total = (viewport + scrollState.maxValue).coerceAtLeast(1)
            val thumbPx = ((trackLengthPx * (viewport.toFloat() / total)).roundToInt()).coerceIn(32, trackLengthPx.coerceAtLeast(32))
            val maxOffset = (trackLengthPx - thumbPx).coerceAtLeast(0)
            val offsetPx = if (scrollState.maxValue > 0) {
                ((scrollState.value.toFloat() / scrollState.maxValue) * maxOffset).roundToInt()
            } else {
                0
            }
            Box(
                modifier = Modifier
                    .offset { IntOffset(0, offsetPx) }
                    .width(thickness)
                    .height(with(density) { thumbPx.toDp() })
                    .clip(CircleShape)
                    .background(thumbColor)
            )
        }
    } else {
        val thickness = if (isHovered || isDragging) 10.dp else 6.dp
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(14.dp)
                .padding(horizontal = 4.dp, vertical = 2.dp)
                .onSizeChanged { trackLengthPx = it.width }
                .hoverable(interactionSource)
                .pointerHoverIcon(if (isDragging) GrabbingPointerIcon else PointerIcon.Hand)
                .pointerInput(scrollState) {
                    detectHorizontalDragGestures(
                        onDragStart = { isDragging = true },
                        onDragEnd = { isDragging = false },
                        onDragCancel = { isDragging = false },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            if (trackLengthPx <= 0) return@detectHorizontalDragGestures
                            val contentTotal = trackLengthPx + scrollState.maxValue
                            val delta = (dragAmount / trackLengthPx.toFloat()) * contentTotal
                            scope.launch { scrollState.scrollBy(delta) }
                        },
                    )
                }
                .testTag(testTag),
            contentAlignment = Alignment.BottomStart,
        ) {
            val viewport = scrollState.viewportSize.coerceAtLeast(1)
            val total = (viewport + scrollState.maxValue).coerceAtLeast(1)
            val thumbPx = ((trackLengthPx * (viewport.toFloat() / total)).roundToInt()).coerceIn(36, trackLengthPx.coerceAtLeast(36))
            val maxOffset = (trackLengthPx - thumbPx).coerceAtLeast(0)
            val offsetPx = if (scrollState.maxValue > 0) {
                ((scrollState.value.toFloat() / scrollState.maxValue) * maxOffset).roundToInt()
            } else {
                0
            }
            Box(
                modifier = Modifier
                    .offset { IntOffset(offsetPx, 0) }
                    .width(with(density) { thumbPx.toDp() })
                    .height(thickness)
                    .clip(CircleShape)
                    .background(thumbColor)
            )
        }
    }
}

/**
 * Local drag state marker so in-app drag sessions recognize drops originating from
 * the same MP3RGain window without duplicating files.
 */
data class InternalAudioDragState(val paths: List<String>)

private class PillDragShadowBuilder(
    private val label: String,
    density: Float,
) : View.DragShadowBuilder() {
    private val scale = density.coerceAtLeast(1f)
    private val widthPx = ((label.length.coerceIn(8, 34) * 8.5f + 44f) * scale).roundToInt()
    private val heightPx = (38f * scale).roundToInt()

    override fun onProvideShadowMetrics(outShadowSize: Point, outShadowTouchPoint: Point) {
        outShadowSize.set(widthPx, heightPx)
        outShadowTouchPoint.set(widthPx / 3, heightPx / 2)
    }

    override fun onDrawShadow(canvas: Canvas) {
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xEE1A56DB.toInt()
        }
        val radius = heightPx / 2f
        canvas.drawRoundRect(RectF(0f, 0f, widthPx.toFloat(), heightPx.toFloat()), radius, radius, bgPaint)
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = 13.5f * scale
            isFakeBoldText = true
        }
        val shortLabel = if (label.length > 30) label.take(28) + "…" else label
        val textY = heightPx / 2f - (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText("♪  $shortLabel", 16f * scale, textY, textPaint)
    }
}

/**
 * Unified row interaction modifier supporting:
 * - Primary click with `Ctrl`/`Meta`/`Shift` multi-selection ([ClickModeUi])
 * - Mouse/trackpad right-click (`isSecondaryPressed`) context menu at cursor offset
 * - Touchscreen stationary long-press (`onLongPress`) context menu at touch offset
 * - Cross-app + touch drag-and-drop initiation via [View.startDragAndDrop]
 *   (`DRAG_FLAG_GLOBAL or DRAG_FLAG_GLOBAL_URI_READ`) on mouse drag or horizontal
 *   touch drag without interfering with vertical touch scrolling!
 */
@Composable
fun Modifier.desktopRowInteractions(
    key: Any,
    dragLabel: String,
    dragPathsProvider: () -> List<String>,
    clipDataBuilder: (List<String>) -> ClipData?,
    onClickWithMode: (ClickModeUi) -> Unit,
    onDoubleClick: () -> Unit,
    onOpenContextMenu: (Offset) -> Unit,
): Modifier {
    val view = LocalView.current
    val density = LocalDensity.current.density
    val currentClick by rememberUpdatedState(onClickWithMode)
    val currentDoubleClick by rememberUpdatedState(onDoubleClick)
    val currentContextMenu by rememberUpdatedState(onOpenContextMenu)
    val currentDragPaths by rememberUpdatedState(dragPathsProvider)
    val currentClipBuilder by rememberUpdatedState(clipDataBuilder)

    fun startExternalDrag() {
        val paths = currentDragPaths()
        if (paths.isEmpty()) return
        val clip = currentClipBuilder(paths) ?: return
        val flags = View.DRAG_FLAG_GLOBAL or View.DRAG_FLAG_GLOBAL_URI_READ
        view.startDragAndDrop(
            clip,
            PillDragShadowBuilder(dragLabel, density),
            InternalAudioDragState(paths),
            flags,
        )
    }

    return this
        // 1. Mouse secondary right-click + modifier-aware primary click + mouse drag-out
        .pointerInput(key) {
            var lastPrimaryClickUptime = 0L
            awaitPointerEventScope {
                while (true) {
                    val downEvent = awaitPointerEvent(PointerEventPass.Main)
                    if (downEvent.type != PointerEventType.Press) continue
                    val first = downEvent.changes.firstOrNull() ?: continue
                    val isMouseOrTrackpad = first.type == PointerType.Mouse || first.type == PointerType.Stylus

                    if (downEvent.buttons.isSecondaryPressed) {
                        first.consume()
                        currentContextMenu(first.position)
                        continue
                    }

                    if (!isMouseOrTrackpad) continue

                    val startPos = first.position
                    val mods = downEvent.keyboardModifiers
                    val clickMode = when {
                        mods.isShiftPressed && (mods.isCtrlPressed || mods.isMetaPressed) -> ClickModeUi.RANGE_ADD
                        mods.isShiftPressed -> ClickModeUi.RANGE
                        mods.isCtrlPressed || mods.isMetaPressed -> ClickModeUi.TOGGLE
                        else -> ClickModeUi.REPLACE
                    }

                    var dragged = false
                    while (true) {
                        val moveOrUp = awaitPointerEvent(PointerEventPass.Main)
                        val ch = moveOrUp.changes.firstOrNull { it.id == first.id } ?: break
                        if (!ch.pressed) {
                            ch.consume()
                            if (!dragged) {
                                val now = ch.uptimeMillis
                                if (now - lastPrimaryClickUptime in 1..350 && clickMode == ClickModeUi.REPLACE) {
                                    currentDoubleClick()
                                    lastPrimaryClickUptime = 0L
                                } else {
                                    currentClick(clickMode)
                                    lastPrimaryClickUptime = now
                                }
                            }
                            break
                        }
                        val delta = ch.position - startPos
                        if (!dragged && delta.getDistance() > viewConfiguration.touchSlop) {
                            dragged = true
                            ch.consume()
                            startExternalDrag()
                            break
                        }
                    }
                }
            }
        }
        // 2. Touch tap + double-tap + stationary long-press context menu parity
        .pointerInput(key) {
            detectTapGestures(
                onTap = { currentClick(ClickModeUi.REPLACE) },
                onDoubleTap = { currentDoubleClick() },
                onLongPress = { offset -> currentContextMenu(offset) },
            )
        }
        // 3. Horizontal touch drag initiates cross-app / touch drag-and-drop without
        //    stealing vertical touch scrolling or stationary long-press context menus.
        .pointerInput(key) {
            var accumX = 0f
            var started = false
            detectHorizontalDragGestures(
                onDragStart = {
                    accumX = 0f
                    started = false
                },
                onHorizontalDrag = { change, dragAmount ->
                    accumX += dragAmount
                    if (!started && abs(accumX) > viewConfiguration.touchSlop * 1.4f) {
                        started = true
                        change.consume()
                        startExternalDrag()
                    }
                },
            )
        }
}

/**
 * Incoming cross-app drag-and-drop target (`Modifier.dragAndDropTarget`) for dropping
 * audio files or folders from Googlebook Files or external apps onto MP3RGain.
 */
@Composable
fun Modifier.audioDropTarget(
    onHoverChanged: (Boolean) -> Unit,
    onDropDragEvent: (DragEvent) -> Boolean,
): Modifier {
    val currentHover by rememberUpdatedState(onHoverChanged)
    val currentDrop by rememberUpdatedState(onDropDragEvent)

    val target = remember {
        object : DragAndDropTarget {
            override fun onEntered(event: DragAndDropEvent) {
                val de = event.toAndroidDragEvent()
                if (de.localState !is InternalAudioDragState) {
                    currentHover(true)
                }
            }

            override fun onExited(event: DragAndDropEvent) {
                currentHover(false)
            }

            override fun onEnded(event: DragAndDropEvent) {
                currentHover(false)
            }

            override fun onDrop(event: DragAndDropEvent): Boolean {
                currentHover(false)
                val de = event.toAndroidDragEvent()
                if (de.localState is InternalAudioDragState) {
                    return false
                }
                return currentDrop(de)
            }
        }
    }

    return this.dragAndDropTarget(
        shouldStartDragAndDrop = { event ->
            val de = event.toAndroidDragEvent()
            de.localState !is InternalAudioDragState && de.clipDescription != null
        },
        target = target,
    )
}
