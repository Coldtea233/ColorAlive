package org.coloralive

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.backdrop.couiBackdrop
import com.itos.coui.backdrop.drawCouiBackdrop
import com.itos.coui.backdrop.rememberCouiBackdrop
import com.itos.coui.effect.couiButtonFeedback
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.scroll.rememberCouiOverscrollEffect
import com.itos.coui.shape.CouiShape
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.rememberCouiTextStyle
import com.itos.coui.theme.CouiTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.absoluteValue
import kotlin.math.floor
import kotlin.math.roundToInt

internal data class GalleryEntry(
    val id: Long,
    val name: String,
    val picture: String,
    val thumbnail: String,
    val status: String?,
    val action: String?,
) {
    val inUse: Boolean get() = status != null && action == null
}

internal const val tileRatio = .51f
internal val compactWallpaperShape = CouiShape(19.dp)
private val relaxedWallpaperShape = CouiShape(24.dp)
internal val waterfallBadgeInset = 9.dp
private const val flowRatio = .487f
private const val flowWidthFraction = .59f
private const val flowReflectionFraction = .54f
private const val flowPageGapFraction = .09f
private val flowTop = 16.dp
private val flowOuterTop = 8.dp
private val flowOuterBottom = 12.dp
private val applyButtonFill = Color(0xE6F4F5F5)
private val applyButtonText = Color(0xFF1A1B1B)

@Composable
internal fun WallpaperGallery(
    layout: LibraryLayout,
    padding: PaddingValues,
    entries: List<GalleryEntry>,
    activeId: Long?,
    busy: Boolean,
    onApply: (Long) -> Unit,
    onEdit: (Long) -> Unit,
    onScrolledChange: (Boolean) -> Unit,
    revealId: Long?,
    onRevealed: (Long) -> Unit,
    showEmptyPrompt: Boolean = true,
    reserveBottom: Dp = 0.dp,
) {
    val reportScroll by rememberUpdatedState(onScrolledChange)
    if (entries.isEmpty()) {
        LaunchedEffect(Unit) { reportScroll(false) }
        if (!showEmptyPrompt) {
            Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding))
            return
        }
        Column(
            Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding),
        ) {
            Column(
                Modifier.fillMaxWidth().weight(1f).padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
            ) {
                val tint = if (materialUi) MaterialTheme.colorScheme.onSurfaceVariant else if (CouiTheme.isDark) Color(0xFF919191) else Color(0xFF6D6D6D)
                Image(
                    painter = painterResource(R.drawable.ic_image_off),
                    contentDescription = null,
                    modifier = Modifier.size(36.dp),
                    colorFilter = ColorFilter.tint(tint),
                )
                BasicText(
                    text = "在右下角添加你的第一张壁纸",
                    style = (if (materialUi) MaterialTheme.typography.bodyLarge else rememberCouiTextStyle(CouiTextKind.ItemTitle)).copy(
                        color = tint,
                        fontSize = 16.sp,
                        lineHeight = 22.sp,
                        textAlign = TextAlign.Center,
                    ),
                )
            }
        }
        return
    }
    if (layout == LibraryLayout.Flow) {
        BoxWithConstraints(Modifier.fillMaxSize().consumeWindowInsets(padding)) {
            val viewportHeight = maxHeight - padding.calculateTopPadding() - padding.calculateBottomPadding()
            val heightBudget = (viewportHeight - flowOuterTop - flowOuterBottom - flowTop).coerceAtLeast(320.dp)
            val cardWidth = minOf(maxWidth * flowWidthFraction, 320.dp,
                heightBudget / (1f / flowRatio + flowReflectionFraction))
            FlowRoomBackground(cardWidth, padding.calculateTopPadding() + flowOuterTop)
            val scroll = rememberScrollState()
            LaunchedEffect(scroll) {
                snapshotFlow { scroll.value > 0 }.collect { reportScroll(it) }
            }
            Column(Modifier.fillMaxSize().styleScroll(scroll).padding(padding)
                .padding(top = flowOuterTop, bottom = (if (materialUi) 76.dp else flowOuterBottom) + reserveBottom)) {
                key(entries.size) {
                    FlowGallery(entries, activeId, busy, onApply, onEdit, cardWidth, revealId, onRevealed)
                }
            }
        }
        return
    }
    val columns = if (layout == LibraryLayout.Compact) 3 else 2
    val tileShape = if (materialUi) MaterialTheme.shapes.large else if (columns == 3) compactWallpaperShape else relaxedWallpaperShape
    val overscroll = if (materialUi) androidx.compose.foundation.rememberOverscrollEffect() else rememberCouiOverscrollEffect()
    val listState = rememberLazyListState()
    val revealIndex = entries.indexOfFirst { it.id == revealId }
    LaunchedEffect(revealId, revealIndex) {
        if (revealId != null && revealIndex >= 0) {
            listState.scrollToItem(revealIndex / columns)
            onRevealed(revealId)
        }
    }
    LaunchedEffect(listState) {
        snapshotFlow { listState.canScrollBackward }.collect { reportScroll(it) }
    }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().consumeWindowInsets(padding),
        contentPadding = PaddingValues(
            top = padding.calculateTopPadding() + 8.dp,
            bottom = padding.calculateBottomPadding() + (if (materialUi) 84.dp else 20.dp) + reserveBottom,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        overscrollEffect = overscroll,
    ) {
        entries.chunked(columns).forEach { row ->
            item(key = "row-${row.first().id}") {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = if (columns == 3) 16.dp else 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    row.forEach { entry ->
                        key(entry.id) {
                            Box(Modifier.weight(1f)) { Tile(entry, tileShape) { onEdit(entry.id) } }
                        }
                    }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun Tile(entry: GalleryEntry, shape: Shape, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val backdrop = if (entry.inUse && !materialUi) rememberCouiBackdrop() else null
    val feedback = if (materialUi) Modifier.clickable(role = Role.Button, onClick = onClick)
        else Modifier.couiButtonFeedback(CouiTheme.isDark, source, enabled = true)
            .clickable(source, indication = null, role = Role.Button, onClickLabel = "编辑壁纸", onClick = onClick)
    Box(
        Modifier.fillMaxWidth().aspectRatio(tileRatio).clip(shape)
            .semantics {
                contentDescription = entry.name
                entry.status?.let { stateDescription = it }
            }
            .then(feedback),
    ) {
        WallpaperCardImage(entry, Modifier.matchParentSize().badgeSource(backdrop))
        entry.status?.let {
            WallpaperStatusBadge(it, Modifier.align(Alignment.BottomEnd).padding(waterfallBadgeInset), backdrop)
        }
    }
}

@Composable
private fun FlowRoomBackground(cardWidth: Dp, top: Dp) {
    val dark = LocalAppDarkMode.current
    val page = uiBackground
    if (dark) return
    val cardBottom = flowTop + cardWidth / flowRatio
    val floor = cardWidth * flowReflectionFraction
    Box(Modifier.fillMaxWidth().padding(top = top).height(cardBottom + floor * 1.65f).drawWithCache {
        val peak = (cardBottom + floor * .08f).toPx() / size.height
        val shoulder = lerp(page, Color.Black, .085f)
        val shadow = Brush.verticalGradient(
            0f to page,
            (peak * .54f) to page,
            (peak * .82f) to lerp(page, shoulder, .55f),
            peak to shoulder,
            (peak + (1f - peak) * .34f) to lerp(shoulder, page, .29f),
            (peak + (1f - peak) * .66f) to lerp(shoulder, page, .8f),
            (peak + (1f - peak) * .88f) to lerp(shoulder, page, .98f),
            1f to page,
        )
        val center = Offset(size.width / 2f, (cardBottom + floor * .25f).toPx())
        val radius = size.width * .49f
        val spotlight = Brush.radialGradient(
            0f to page.copy(alpha = .73f),
            .55f to page.copy(alpha = .49f),
            1f to page.copy(alpha = 0f),
            center = center,
            radius = radius,
        )
        onDrawBehind {
            drawRect(shadow)
            scale(1f, .52f, pivot = center) { drawCircle(spotlight, radius, center) }
        }
    })
}

@Composable
private fun FlowGallery(
    entries: List<GalleryEntry>,
    activeId: Long?,
    busy: Boolean,
    onApply: (Long) -> Unit,
    onEdit: (Long) -> Unit,
    cardWidth: Dp,
    revealId: Long?,
    onRevealed: (Long) -> Unit,
) {
    val revealIndex = entries.indexOfFirst { it.id == revealId }
    val state = rememberPagerState(initialPage = revealIndex.takeIf { it >= 0 }
        ?: entries.indexOfFirst { it.id == activeId }.coerceAtLeast(0)) { entries.size }
    LaunchedEffect(revealId, revealIndex) {
        if (revealId != null && revealIndex >= 0) {
            state.scrollToPage(revealIndex)
            onRevealed(revealId)
        }
    }
    val position = (state.currentPage + state.currentPageOffsetFraction).coerceIn(0f, entries.lastIndex.toFloat())
    val leftIndex = floor(position).toInt()
    val rightIndex = (leftIndex + 1).coerceAtMost(entries.lastIndex)
    val fade = position - leftIndex
    val reflections = ((state.currentPage - 1).coerceAtLeast(0)..(state.currentPage + 1).coerceAtMost(entries.lastIndex))
        .associateWith { index ->
            val entry = entries[index]
            key(entry.id) { rememberReflection(entry.thumbnail.ifEmpty { entry.picture }) }
        }
    val left = reflections[leftIndex]
    val right = reflections[rightIndex]
    val page = uiBackground
    val tint = lerp(left?.tint ?: right?.tint ?: page, right?.tint ?: left?.tint ?: page, fade)
    val settle = PagerDefaults.flingBehavior(
        state = state,
        pagerSnapDistance = PagerSnapDistance.atMost(entries.size.coerceAtLeast(1)),
        snapAnimationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow),
    )
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val cardHeight = cardWidth / flowRatio
        val side = (maxWidth - cardWidth) / 2
        val head = flowTop
        val floor = cardWidth * flowReflectionFraction
        Box(
            Modifier.fillMaxWidth().height(head + cardHeight + floor),
        ) {
            WallpaperReflection(
                left?.image, right?.image, fade, tint,
                Modifier.fillMaxWidth().offset(y = head + cardHeight - 10.dp).height(floor + 10.dp),
                cardWidth,
            )
            HorizontalPager(
                state = state,
                modifier = Modifier.fillMaxWidth().padding(top = head).height(cardHeight + floor),
                verticalAlignment = Alignment.Top,
                contentPadding = PaddingValues(horizontal = side),
                pageSpacing = cardWidth * flowPageGapFraction,
                flingBehavior = settle,
                beyondViewportPageCount = 1,
                key = { entries[it].id },
            ) { index ->
                val entry = entries[index]
                val selected = index == state.currentPage
                val source = remember { MutableInteractionSource() }
                val shape = if (materialUi) MaterialTheme.shapes.extraLarge else RoundedCornerShape((cardWidth * .095f))
                val backdrop = if (selected) rememberCouiBackdrop() else null
                val openEditor = { onEdit(entry.id) }
                val click = if (materialUi) Modifier.clickable(role = Role.Button, onClickLabel = "编辑壁纸", onClick = openEditor)
                    else Modifier.clickable(source, indication = null, role = Role.Button, onClickLabel = "编辑壁纸", onClick = openEditor)
                Box(
                    Modifier.fillMaxWidth().aspectRatio(flowRatio).graphicsLayer {
                        val distance = (state.currentPage - index + state.currentPageOffsetFraction)
                            .absoluteValue.coerceIn(0f, 1f)
                        scaleX = 1f - .08f * distance
                        scaleY = scaleX
                    }.clip(shape).then(if (materialUi) Modifier else Modifier.border(1.dp, Color.White.copy(alpha = .24f), shape)),
                ) {
                    WallpaperCardImage(
                        entry,
                        Modifier.matchParentSize().badgeSource(backdrop)
                            .semantics {
                                contentDescription = entry.name
                                entry.status?.let { stateDescription = it }
                            }
                            .then(click),
                    )
                    if (selected && entry.inUse) {
                        WallpaperStatusBadge(
                            text = requireNotNull(entry.status),
                            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 25.dp),
                            backdrop = backdrop,
                            prominent = true,
                        )
                    } else if (selected) {
                        WallpaperApplyButton(
                            text = requireNotNull(entry.action),
                            enabled = !busy,
                            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 17.dp),
                            backdrop = requireNotNull(backdrop),
                            onClick = { onApply(entry.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun Modifier.badgeSource(backdrop: CouiBackdrop?): Modifier {
    return if (backdrop != null) couiBackdrop(backdrop).background(CouiTheme.colorScheme.container) else this
}

@Composable
internal fun WallpaperStatusBadge(
    text: String,
    modifier: Modifier,
    backdrop: CouiBackdrop?,
    prominent: Boolean = false,
) {
    if (materialUi && !prominent) {
        Surface(modifier = modifier, shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer) {
            androidx.compose.material3.Text(text, Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
        return
    }
    val tint = if (prominent) Color(0x614E5867) else Color.Black.copy(alpha = .44f)
    val surface = if (backdrop != null) {
        Modifier.drawCouiBackdrop(
            backdrop,
            shape = { CircleShape },
            effects = { blur((if (prominent) 15.dp else 10.dp).toPx()) },
            onDrawSurface = {
                drawRect(tint)
                if (prominent) drawRect(Color.White.copy(alpha = .15f))
            },
        )
    } else {
        Modifier.background(Color.Black.copy(alpha = .52f), CircleShape)
    }
    val badgeSize = if (prominent) Modifier.defaultMinSize(minWidth = 81.dp, minHeight = 36.dp) else Modifier
    Box(
        modifier.then(badgeSize).then(surface)
            .padding(horizontal = if (prominent) 11.dp else 7.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            kind = if (prominent) CouiTextKind.ItemTitle else CouiTextKind.GroupTitle,
            color = if (prominent) Color(0xFFAEB5C0) else Color.White,
            maxLines = 1,
        )
    }
}

@Composable
private fun WallpaperApplyButton(
    text: String, enabled: Boolean, modifier: Modifier, backdrop: CouiBackdrop, onClick: () -> Unit,
) {
    val shape = CircleShape
    val source = remember { MutableInteractionSource() }
    Box(
        modifier.heightIn(min = 48.dp)
            .clickable(source, indication = null, enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.heightIn(min = 32.dp).widthIn(min = 74.dp).clip(shape)
                .drawCouiBackdrop(
                    backdrop,
                    shape = { shape },
                    effects = { blur(15.dp.toPx()) },
                    onDrawSurface = { drawRect(applyButtonFill) },
                )
                .couiButtonFeedback(dark = false, interactionSource = source, enabled = enabled)
                .padding(horizontal = 12.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(text = text, kind = CouiTextKind.ItemTitle,
                color = applyButtonText.copy(alpha = if (enabled) 1f else .45f))
        }
    }
}

@Composable
internal fun WaterfallEditorApplyButton(text: String, entry: GalleryEntry, enabled: Boolean, onClick: () -> Unit) {
    var pressed by remember(enabled) { mutableStateOf(false) }
    val feedbackScope = rememberCoroutineScope()
    val dark = LocalAppDarkMode.current
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) .94f else 1f,
        animationSpec = spring(
            dampingRatio = if (pressed) Spring.DampingRatioNoBouncy else Spring.DampingRatioMediumBouncy,
            stiffness = if (pressed) Spring.StiffnessHigh else Spring.StiffnessMedium,
        ),
        label = "apply card press",
    )
    val background = Color(0xFF777777)
    Box(
        Modifier.fillMaxWidth().padding(horizontal = CouiPageDefaults.horizontalMargin, vertical = 8.dp)
            .heightIn(min = 56.dp)
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                var release: Job? = null
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    release?.cancel()
                    pressed = true
                    var up: androidx.compose.ui.input.pointer.PointerInputChange? = null
                    try {
                        while (true) {
                            val change = awaitPointerEvent(PointerEventPass.Initial).changes
                                .firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                up = change
                                break
                            }
                            val afterScroll = awaitPointerEvent(PointerEventPass.Final).changes
                                .firstOrNull { it.id == down.id } ?: break
                            if (afterScroll.isConsumed) break
                        }
                    } finally {
                        val remaining = up?.let { 72L - (it.uptimeMillis - down.uptimeMillis) } ?: 0L
                        if (remaining > 0) {
                            release = feedbackScope.launch {
                                delay(remaining)
                                pressed = false
                            }
                        } else {
                            pressed = false
                        }
                    }
                }
            }
            .clickable(interactionSource = null, indication = null, enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.matchParentSize()
                .graphicsLayer { scaleX = scale; scaleY = scale },
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.matchParentSize().clip(CircleShape).background(background)) {
                WallpaperCardImage(entry, Modifier.matchParentSize().blur(20.dp), background)
                if (dark) Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = .46f)))
            }
            Box(
                Modifier.heightIn(min = 32.dp).widthIn(min = 74.dp)
                    .shadow(4.dp, CircleShape)
                    .background(Color.White.copy(alpha = .80f), CircleShape)
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(text = text, kind = CouiTextKind.ItemTitle,
                    color = applyButtonText.copy(alpha = if (enabled) 1f else .45f))
            }
        }
    }
}

@Composable
private fun WallpaperReflection(
    left: android.graphics.Bitmap?,
    right: android.graphics.Bitmap?,
    progress: Float,
    tint: Color,
    modifier: Modifier,
    cardWidth: Dp,
) {
    Box(
        modifier.graphicsLayer {
            compositingStrategy = CompositingStrategy.Offscreen
            val radius = 7.dp.toPx()
            renderEffect = BlurEffect(radius, radius, TileMode.Decal)
        }.drawWithCache {
            val cardPixels = cardWidth.toPx()
            val centerX = size.width / 2
            val height = size.height
            val glow = Brush.radialGradient(
                colors = listOf(lerp(tint, Color.White, .25f).copy(alpha = .58f), tint.copy(alpha = .18f), Color.Transparent),
                center = Offset(centerX, 1.dp.toPx()), radius = size.width * .6f,
            )
            val fade = Brush.verticalGradient(
                0f to Color.Transparent, .13f to Color.White, .47f to Color.White.copy(alpha = .68f),
                .84f to Color.White.copy(alpha = .12f), 1f to Color.Transparent,
            )
            val sideFade = Brush.horizontalGradient(
                0f to Color.Transparent, .15f to Color.White.copy(alpha = .6f),
                .34f to Color.White, .66f to Color.White,
                .85f to Color.White.copy(alpha = .6f), 1f to Color.Transparent,
            )
            // Mirror the bottom crop into a trapezoid whose wider edge faces the viewer.
            fun projection(image: android.graphics.Bitmap) = Matrix().apply {
                val width = image.width.toFloat()
                val bottom = image.height.toFloat()
                setPolyToPoly(
                    floatArrayOf(0f, bottom, width, bottom, width, bottom * .72f, 0f, bottom * .72f), 0,
                    floatArrayOf(
                        centerX - cardPixels / 2, 0f, centerX + cardPixels / 2, 0f,
                        centerX + cardPixels * .94f, height, centerX - cardPixels * .94f, height,
                    ), 0, 4,
                )
            }
            val leftProjection = left?.let(::projection)
            val rightProjection = right?.let(::projection)
            val reflectionClip = Path().apply {
                moveTo(centerX - cardPixels / 2, 0f)
                lineTo(centerX + cardPixels / 2, 0f)
                lineTo(centerX + cardPixels * .94f, height)
                lineTo(centerX - cardPixels * .94f, height)
                close()
            }
            val reflectionPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
            val opacity = (164 + 63 * tint.luminance()).toInt()
            onDrawBehind {
                scale(1f, .46f, pivot = Offset(centerX, 0f)) {
                    drawRect(glow, size = size.copy(height = height / .46f))
                }
                if (leftProjection != null || rightProjection != null) {
                    drawIntoCanvas {
                        val canvas = it.nativeCanvas
                        val saved = canvas.save()
                        canvas.clipPath(reflectionClip)
                        if (left != null && leftProjection != null) {
                            reflectionPaint.alpha = if (rightProjection == null) opacity else (opacity * (1f - progress)).toInt()
                            canvas.drawBitmap(left, leftProjection, reflectionPaint)
                        }
                        if (right != null && rightProjection != null && progress > 0f) {
                            reflectionPaint.alpha = if (leftProjection == null) opacity else (opacity * progress).toInt()
                            canvas.drawBitmap(right, rightProjection, reflectionPaint)
                        }
                        canvas.restoreToCount(saved)
                    }
                }
                scale(1f, .15f, pivot = Offset(centerX, 0f)) {
                    drawRect(Brush.radialGradient(
                        listOf(lerp(tint, Color.White, .78f).copy(alpha = .54f), Color.Transparent),
                        center = Offset(centerX, 16.dp.toPx()), radius = cardPixels * .60f,
                    ), size = size.copy(height = height / .15f))
                }
                drawRect(fade, blendMode = BlendMode.DstIn)
                drawRect(sideFade, blendMode = BlendMode.DstIn)
            }
        },
    )
}

@Composable
internal fun GalleryButton(
    text: String, enabled: Boolean, modifier: Modifier = Modifier, icon: ImageVector? = null, onClick: () -> Unit,
) {
    if (materialUi) {
        FilledTonalButton(onClick = onClick, modifier = modifier, enabled = enabled) {
            if (icon != null) {
                androidx.compose.material3.Icon(icon, null)
                Spacer(Modifier.width(8.dp))
            }
            androidx.compose.material3.Text(text)
        }
        return
    }
    val source = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(24.dp)
    val tint = CouiTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else .45f)
    Row(
        modifier.heightIn(min = 48.dp).clip(shape).background(CouiTheme.colorScheme.surface)
            .couiButtonFeedback(CouiTheme.isDark, source, enabled)
            .clickable(source, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (icon != null) HomeIcon(icon, null, tint)
        Text(text = text, kind = CouiTextKind.ItemValue, color = tint)
    }
}

@Composable
internal fun WallpaperCardImage(
    entry: GalleryEntry,
    modifier: Modifier,
    background: Color = if (materialUi) MaterialTheme.colorScheme.surfaceContainer else CouiTheme.colorScheme.container,
) {
    val context = LocalContext.current
    BoxWithConstraints(modifier.background(background)) {
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val bitmap by key(entry.picture, entry.thumbnail, width, height, context) {
            produceState<Bitmap?>(null) {
                if (width == 0 || height == 0) return@produceState
                value = withContext(Dispatchers.IO) {
                    runCatching {
                        decodeCardImage(context.filesDir, entry.picture, width, height)
                    }.getOrNull() ?: runCatching {
                        decodeWallpaperThumbnail(context.filesDir, entry.thumbnail)
                    }.getOrNull()
                }
            }
        }
        bitmap?.let { image ->
            Image(
                painter = remember(image) { BitmapPainter(image.asImageBitmap(), filterQuality = FilterQuality.High) },
                contentDescription = null,
                modifier = Modifier.matchParentSize(),
                contentScale = ContentScale.Crop,
            )
        }
    }
}

private data class Reflection(val image: android.graphics.Bitmap, val tint: Color)
private val localImageName = Regex("[A-Za-z0-9_][A-Za-z0-9._-]*")

private fun decodeCardImage(directory: File, path: String, width: Int, height: Int): Bitmap? {
    if (!path.matches(localImageName)) return null
    val source = ImageDecoder.createSource(File(directory, path))
    return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
        val size = info.size
        val scale = maxOf(width.toDouble() / size.width, height.toDouble() / size.height).coerceAtMost(1.0)
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        decoder.setTargetSize(
            (size.width * scale).roundToInt().coerceAtLeast(1),
            (size.height * scale).roundToInt().coerceAtLeast(1),
        )
    }
}

private fun decodeWallpaperThumbnail(directory: File, path: String): android.graphics.Bitmap? {
    if (!path.matches(localImageName)) return null
    return BitmapFactory.decodeFile(File(directory, path).path, BitmapFactory.Options().apply {
        inSampleSize = if (path.startsWith("library-thumb-")) 1 else 4
    })
}

@Composable
private fun rememberReflection(path: String): Reflection? {
    val context = LocalContext.current
    val result by produceState<Reflection?>(null, path, context) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val bitmap = decodeWallpaperThumbnail(context.filesDir, path) ?: return@runCatching null
                var red = 0
                var green = 0
                var blue = 0
                for (y in 0..7) for (x in 0..7) {
                    val pixel = bitmap.getPixel(x * (bitmap.width - 1) / 7, (8 + y) * (bitmap.height - 1) / 15)
                    red += android.graphics.Color.red(pixel)
                    green += android.graphics.Color.green(pixel)
                    blue += android.graphics.Color.blue(pixel)
                }
                Reflection(bitmap, Color(red / 64, green / 64, blue / 64))
            }.getOrNull()
        }
    }
    return result
}
