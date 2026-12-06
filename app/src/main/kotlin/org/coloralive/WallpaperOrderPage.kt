package org.coloralive

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.itos.coui.backdrop.rememberCouiBackdrop
import com.itos.coui.checkbox.Checkbox
import com.itos.coui.scroll.rememberCouiOverscrollEffect
import com.itos.coui.text.CouiTextKind
import kotlin.math.roundToInt

private val sortMargin = 16.dp
private val sortColumnGap = 8.dp
private val sortRowGap = 12.dp
private const val liftScale = 1.045f

private data class DraggedWallpaper(
    val entry: GalleryEntry,
    val bounds: IntSize,
    val grabOffset: Offset,
    val pointer: Offset,
) {
    val topLeft: Offset get() = pointer - grabOffset
    val center: Offset get() = topLeft + Offset(bounds.width / 2f, bounds.height / 2f)
}

@Composable
internal fun WallpaperOrderPage(
    padding: PaddingValues,
    entries: List<GalleryEntry>,
    editing: Boolean,
    selected: Set<Long>,
    enabled: Boolean,
    onToggle: (Long) -> Unit,
    onMove: (Long, Long) -> Unit,
) {
    if (entries.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
            Text(text = "暂无壁纸", kind = CouiTextKind.ItemTitle, color = uiSurfaceVariant)
        }
        return
    }
    val state = rememberLazyGridState()
    val currentEntries by rememberUpdatedState(entries)
    val move by rememberUpdatedState(onMove)
    var dragged by remember { mutableStateOf<DraggedWallpaper?>(null) }
    val lift by animateFloatAsState(
        targetValue = if (dragged == null) 1f else liftScale,
        animationSpec = spring(dampingRatio = .58f, stiffness = Spring.StiffnessMediumLow),
        label = "wallpaper lift",
    )
    val density = LocalDensity.current
    val edge = with(density) { 64.dp.toPx() }
    val maxScroll = with(density) { 13.dp.toPx() }

    fun moveAtCenter(drag: DraggedWallpaper) {
        val center = drag.center
        val target = state.layoutInfo.visibleItemsInfo.firstOrNull {
            center.x >= it.offset.x && center.x < it.offset.x + it.size.width &&
                center.y >= it.offset.y && center.y < it.offset.y + it.size.height
        }
        val targetId = target?.key as? Long ?: return
        if (targetId != drag.entry.id) move(drag.entry.id, targetId)
    }

    LaunchedEffect(dragged?.entry?.id) {
        if (dragged == null) return@LaunchedEffect
        while (true) {
            withFrameNanos { }
            val drag = dragged ?: break
            val height = state.layoutInfo.viewportSize.height
            val top = ((edge - drag.pointer.y) / edge).coerceIn(0f, 1f)
            val bottom = ((drag.pointer.y - height + edge) / edge).coerceIn(0f, 1f)
            val distance = if (bottom > top) bottom * bottom else -top * top
            if (distance != 0f && state.scrollBy(distance * maxScroll) != 0f) moveAtCenter(drag)
        }
    }

    Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)
        .padding(horizontal = sortMargin).clipToBounds()) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            state = state,
            modifier = Modifier.fillMaxSize().pointerInput(editing, enabled) {
                if (editing || !enabled) return@pointerInput
                detectDragGesturesAfterLongPress(
                    onDragStart = { point ->
                        val item = state.layoutInfo.visibleItemsInfo.firstOrNull {
                            point.x >= it.offset.x && point.x < it.offset.x + it.size.width &&
                                point.y >= it.offset.y && point.y < it.offset.y + it.size.height
                        }
                        val entry = currentEntries.firstOrNull { it.id == item?.key }
                        if (item != null && entry != null) {
                            val origin = Offset(item.offset.x.toFloat(), item.offset.y.toFloat())
                            dragged = DraggedWallpaper(entry, item.size, point - origin, point)
                        }
                    },
                    onDragEnd = { dragged = null },
                    onDragCancel = { dragged = null },
                    onDrag = { change, amount ->
                        val activeDrag = dragged
                        if (activeDrag != null) {
                            change.consume()
                            val next = activeDrag.copy(pointer = activeDrag.pointer + amount)
                            dragged = next
                            moveAtCenter(next)
                        }
                    },
                )
            },
            horizontalArrangement = Arrangement.spacedBy(sortColumnGap),
            verticalArrangement = Arrangement.spacedBy(sortRowGap),
            overscrollEffect = if (materialUi) androidx.compose.foundation.rememberOverscrollEffect() else rememberCouiOverscrollEffect(),
        ) {
            items(entries, key = { it.id }) { entry ->
                val moving = dragged?.entry?.id == entry.id
                val index = entries.indexOf(entry)
                val action = Modifier.semantics {
                    contentDescription = entry.name
                    if (!editing && enabled) customActions = buildList {
                        entries.getOrNull(index - 1)?.let { previous ->
                            add(CustomAccessibilityAction("前移") { onMove(entry.id, previous.id); true })
                        }
                        entries.getOrNull(index + 1)?.let { next ->
                            add(CustomAccessibilityAction("后移") { onMove(entry.id, next.id); true })
                        }
                    }
                }
                val toggle = if (editing) Modifier.toggleable(entry.id in selected, enabled = enabled, role = Role.Checkbox) {
                    onToggle(entry.id)
                } else Modifier
                OrderTile(
                    entry, editing, entry.id in selected,
                    Modifier.animateItem(
                        fadeInSpec = null,
                        placementSpec = spring(dampingRatio = .58f, stiffness = Spring.StiffnessMediumLow),
                        fadeOutSpec = null,
                    ).aspectRatio(tileRatio).then(toggle).then(action)
                        .graphicsLayer { alpha = if (moving) .18f else 1f },
                )
            }
        }
        dragged?.let { activeDrag ->
            val topLeft = activeDrag.topLeft
            OrderTile(
                activeDrag.entry, false, false,
                Modifier.offset { IntOffset(topLeft.x.roundToInt(), topLeft.y.roundToInt()) }
                    .requiredSize(with(density) { activeDrag.bounds.width.toDp() },
                        with(density) { activeDrag.bounds.height.toDp() })
                    .graphicsLayer { scaleX = lift; scaleY = lift },
            )
        }
    }
}

@Composable
private fun OrderTile(entry: GalleryEntry, editing: Boolean, selected: Boolean, modifier: Modifier) {
    val shape = if (materialUi) MaterialTheme.shapes.large else compactWallpaperShape
    val backdrop = if (entry.status != null && !materialUi) rememberCouiBackdrop() else null
    Box(modifier.clip(shape)) {
        WallpaperCardImage(entry, Modifier.matchParentSize().badgeSource(backdrop))
        if (editing) {
            if (materialUi) androidx.compose.material3.Checkbox(
                checked = selected, onCheckedChange = null,
                modifier = Modifier.align(Alignment.TopEnd).padding(10.dp),
            ) else Checkbox(
                checked = selected,
                modifier = Modifier.align(Alignment.TopEnd).padding(10.dp),
            )
        }
        entry.status?.let {
            WallpaperStatusBadge(it, Modifier.align(Alignment.BottomEnd).padding(waterfallBadgeInset), backdrop)
        }
    }
}
