package org.coloralive

import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationItemIconPosition
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.Text as MaterialText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itos.coui.effect.CouiFloatingRenderer
import com.itos.coui.effect.couiButtonFeedback
import com.itos.coui.floatingactionbutton.Fab
import com.itos.coui.icons.CouiIcons
import com.itos.coui.navigation.CouiNavigationBarAction
import com.itos.coui.navigation.CouiNavigationBarDefaults
import com.itos.coui.navigation.CouiNavigationItem
import com.itos.coui.navigation.NavigationBar
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text
import com.itos.coui.text.rememberCouiTextStyle
import com.itos.coui.theme.CouiTheme
import com.itos.coui.topappbar.TopAppBarButton

internal enum class LibraryLayout(val label: String) {
    Flow("流光平铺"), Compact("紧凑瀑布"), Relaxed("宽松瀑布");

    companion object {
        fun fromPreference(value: String?) = entries.firstOrNull { it.name == value } ?: Flow
    }
}

@Composable
internal fun PageTitle(title: String, modifier: Modifier = Modifier, compact: Boolean = false) {
    if (materialUi) {
        MaterialText(title, modifier.semantics { heading() }, color = MaterialTheme.colorScheme.onSurface,
            style = if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineLarge,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        return
    }
    val style = rememberCouiTextStyle(CouiTextKind.HomeTitle).copy(
        color = CouiTheme.colorScheme.onSurface,
        letterSpacing = 0.sp,
    )
    BasicText(
        text = title,
        modifier = modifier.semantics { heading() },
        style = if (compact) style.copy(fontSize = 24.sp, lineHeight = 29.sp)
            else style.copy(fontSize = 32.sp, lineHeight = 38.sp),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
internal fun HomeNavigation(
    selected: Int, showAdd: Boolean, onAdd: () -> Unit, onSelection: (Int) -> Unit,
    materialBackdrop: Modifier? = null,
) {
    if (materialUi) {
        ShortNavigationBar(
            modifier = materialBackdrop ?: Modifier,
            containerColor = if (materialBackdrop != null) Color.Transparent else MaterialTheme.colorScheme.surfaceContainer,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ) {
            listOf("壁纸", "设置", "关于").forEachIndexed { index, label ->
                val active = index == selected
                ShortNavigationBarItem(
                    selected = active,
                    onClick = { onSelection(index) },
                    icon = {
                        when (index) {
                            0 -> Icon(painterResource(R.drawable.ic_material_photo), null)
                            1 -> Icon(if (active) Icons.Filled.Settings else Icons.Outlined.Settings, null)
                            else -> Icon(if (active) Icons.Filled.Info else Icons.Outlined.Info, null)
                        }
                    },
                    label = { MaterialText(label) },
                    iconPosition = NavigationItemIconPosition.Top,
                )
            }
        }
        return
    }
    val photo = CouiIcons.Outlined.Photo
    val selectedPhoto = CouiIcons.Filled.Photo
    val destinations = remember(photo, selectedPhoto) {
        listOf(
            CouiNavigationItem("壁纸", photo, selectedPhoto),
            CouiNavigationItem("设置", Icons.Outlined.Settings, Icons.Filled.Settings),
            CouiNavigationItem("关于", Icons.Outlined.Info, Icons.Filled.Info),
        )
    }
    if (Build.VERSION.SDK_INT >= 34) {
        val renderer = remember { runCatching { CouiFloatingRenderer() }.getOrNull() }
        if (renderer != null) {
            NavigationBar(
                items = destinations, selectedIndex = selected, renderer = renderer, onSelection = onSelection,
                rightAction = CouiNavigationBarAction(
                    Icons.Filled.Add, "添加壁纸", visible = showAdd, onClick = onAdd,
                    style = CouiNavigationBarDefaults.coloredActionStyle(),
                ),
            )
            return
        }
    }
    Row(
        Modifier.fillMaxWidth().background(CouiTheme.colorScheme.surface)
            .windowInsetsPadding(WindowInsets.tappableElement.only(WindowInsetsSides.Bottom))
            .padding(horizontal = 8.dp)
            .selectableGroup(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        destinations.forEachIndexed { index, destination ->
            val active = index == selected
            val tint = if (active) CouiTheme.colorScheme.controlAccent else CouiTheme.colorScheme.onSurface
            Column(
                Modifier.weight(1f).heightIn(min = 60.dp)
                    .selectable(active, role = Role.Tab, onClick = { onSelection(index) }),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                HomeIcon(if (active) destination.selectedIcon else destination.icon, null, tint)
                Text(text = destination.title, kind = CouiTextKind.ItemSummary, color = tint)
            }
        }
        if (showAdd) {
            Box(
                Modifier.padding(start = 8.dp).size(56.dp).clip(CircleShape)
                    .background(CouiTheme.colorScheme.controlAccent)
                    .clickable(role = Role.Button, onClick = onAdd),
                contentAlignment = Alignment.Center,
            ) { HomeIcon(Icons.Filled.Add, "添加壁纸", Color.White, size = 30.dp) }
        }
    }
}

@Composable
internal fun HomeIcon(
    icon: ImageVector, description: String?, tint: Color = if (materialUi) MaterialTheme.colorScheme.onSurface else CouiTheme.colorScheme.onSurface,
    size: androidx.compose.ui.unit.Dp = 22.dp,
) {
    if (materialUi) Icon(icon, description, Modifier.size(size), tint = tint)
    else Image(rememberVectorPainter(icon), description, Modifier.size(size), colorFilter = ColorFilter.tint(tint))
}

@Composable
internal fun ToolbarAction(
    onClick: () -> Unit,
    enabled: Boolean = true,
    text: Boolean = false,
    content: @Composable () -> Unit,
) {
    if (materialUi) {
        if (text) TextButton(onClick = onClick, enabled = enabled) { content() }
        else IconButton(onClick = onClick, enabled = enabled) { content() }
        return
    }
    if (Build.VERSION.SDK_INT >= 34) {
        val renderer = remember { runCatching { CouiFloatingRenderer.standalone() }.getOrNull() }
        if (renderer != null) {
            TopAppBarButton(onClick = onClick, enabled = enabled, text = text, renderer = renderer) { content() }
            return
        }
    }
    val source = remember { MutableInteractionSource() }
    Box(
        Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .couiButtonFeedback(CouiTheme.isDark, source, enabled)
            .clickable(source, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
internal fun MaterialAddButton(onClick: () -> Unit) {
    FloatingActionButton(onClick = onClick,
        containerColor = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer) {
        Icon(Icons.Filled.Add, "添加壁纸")
    }
}

@Composable
internal fun LauncherAddButton(onClick: () -> Unit) {
    if (materialUi) {
        MaterialAddButton(onClick)
        return
    }
    if (Build.VERSION.SDK_INT >= 34) {
        val renderer = remember { runCatching { CouiFloatingRenderer.standalone() }.getOrNull() }
        if (renderer != null) {
            Fab(onClick = onClick, renderer = renderer) {
                HomeIcon(Icons.Filled.Add, null, Color.White, size = 30.dp)
            }
            return
        }
    }
    val source = remember { MutableInteractionSource() }
    Box(
        Modifier.size(56.dp).clip(CircleShape)
            .background(CouiTheme.colorScheme.controlAccent)
            .couiButtonFeedback(CouiTheme.isDark, source, enabled = true)
            .clickable(source, indication = null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        HomeIcon(Icons.Filled.Add, "添加壁纸", Color.White, size = 30.dp)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MaterialSettingsHeader(scrollBehavior: TopAppBarScrollBehavior) {
    val collapseRange = 64.dp
    val limit = with(LocalDensity.current) { -collapseRange.toPx() }
    val state = scrollBehavior.state
    SideEffect { state.heightOffsetLimit = limit }
    val progress = (state.heightOffset / limit).coerceIn(0f, 1f)
    Box(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)
            .statusBarsPadding().height(64.dp + collapseRange * (1f - progress))
            .padding(start = 18.dp, bottom = 12.dp),
        contentAlignment = Alignment.BottomStart,
    ) {
        MaterialText("设置", Modifier.semantics { heading() }.graphicsLayer {
            val scale = 1f - progress * .3125f
            scaleX = scale
            scaleY = scale
            transformOrigin = TransformOrigin(0f, 1f)
        }, style = MaterialTheme.typography.headlineLarge, maxLines = 1)
    }
}
