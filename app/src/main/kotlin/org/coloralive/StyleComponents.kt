package org.coloralive

import android.os.Build
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.dialog.CouiDialogAction
import com.itos.coui.dialog.CouiDialogDefaults
import com.itos.coui.dialog.CouiDialogMaterial
import com.itos.coui.dialog.CouiSingleChoiceItem
import com.itos.coui.dialog.Dialog as CouiDialog
import com.itos.coui.dialog.SingleChoiceDialog as CouiChoiceDialog
import com.itos.coui.layout.Group as CouiGroup
import com.itos.coui.layout.Item as CouiItem
import com.itos.coui.layout.Divider as CouiDivider
import com.itos.coui.layout.Scaffold as CouiScaffold
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.progressbar.ConicGlowProgressBar
import com.itos.coui.progressbar.CouiConicProgressDefaults
import com.itos.coui.progressbar.CouiConicProgressRenderer
import com.itos.coui.scroll.couiVerticalScroll
import com.itos.coui.switch.Switch as CouiSwitch
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import com.itos.coui.theme.CouiTheme
import com.itos.coui.topappbar.TopAppBar as CouiTopAppBar

internal val materialUi: Boolean
    @Composable get() = LocalUiStyle.current == UiStyle.Material

internal val uiSurfaceVariant: Color
    @Composable get() = if (materialUi) MaterialTheme.colorScheme.onSurfaceVariant else CouiTheme.colorScheme.onSurfaceVariant

internal val uiBackground: Color
    @Composable get() = if (materialUi) MaterialTheme.colorScheme.surface else CouiTheme.colorScheme.background

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun <T> MaterialChoiceButton(
    value: String, choices: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    var anchorWidth by remember { mutableIntStateOf(0) }
    val accent = MaterialTheme.colorScheme.primary
    Box(contentAlignment = Alignment.CenterEnd) {
        Row(
            modifier = Modifier.onSizeChanged { anchorWidth = it.width }
                .heightIn(min = 48.dp)
                .clip(MaterialTheme.shapes.small)
                .clickable(role = Role.Button, onClickLabel = "选择") { expanded = !expanded }
                .padding(start = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            androidx.compose.material3.Text(
                value, color = accent, style = MaterialTheme.typography.labelLarge,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Icon(
                if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                contentDescription = null, modifier = Modifier.size(20.dp), tint = accent,
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.widthIn(min = with(LocalDensity.current) { anchorWidth.toDp() }),
            shape = MaterialTheme.shapes.large,
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            choices.forEach { choice ->
                DropdownMenuItem(
                    modifier = Modifier.semantics { this.selected = choice == selected },
                    text = { androidx.compose.material3.Text(label(choice), fontWeight = FontWeight.SemiBold) },
                    onClick = { expanded = false; onSelect(choice) },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MaterialEffectSheet(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        androidx.compose.material3.Text("息屏效果", Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            style = MaterialTheme.typography.headlineSmall)
        content()
    }
}

@Composable
internal fun Text(
    text: String, kind: CouiTextKind, modifier: Modifier = Modifier,
    color: Color = Color.Unspecified, maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
) {
    if (!materialUi) {
        CouiText(text = text, kind = kind, modifier = modifier, color = color, maxLines = maxLines, overflow = overflow)
        return
    }
    val typography = MaterialTheme.typography
    val style = when (kind) {
        CouiTextKind.HomeTitle -> typography.headlineLarge
        CouiTextKind.TopBar, CouiTextKind.SheetTitle -> typography.titleLarge
        CouiTextKind.GroupTitle -> typography.titleSmall
        CouiTextKind.ItemTitle -> typography.bodyLarge
        CouiTextKind.ItemValue -> typography.labelLarge
        else -> typography.bodyMedium
    }
    androidx.compose.material3.Text(text, modifier, color = if (color == Color.Unspecified) MaterialTheme.colorScheme.onSurface else color,
        style = style, maxLines = maxLines, overflow = overflow)
}

@Composable
internal fun Group(
    modifier: Modifier = Modifier, title: String? = null, footer: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (!materialUi) {
        CouiGroup(modifier = modifier, title = title, footer = footer, content = content)
        return
    }
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        title?.let {
            androidx.compose.material3.Text(it, Modifier.padding(start = 12.dp, bottom = 6.dp),
                style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        }
        Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge),
            verticalArrangement = Arrangement.spacedBy(3.dp), content = content)
        footer?.let {
            androidx.compose.material3.Text(it, Modifier.padding(12.dp, 8.dp),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun Item(
    modifier: Modifier = Modifier, icon: (@Composable () -> Unit)? = null,
    summary: (@Composable () -> Unit)? = null, trailing: @Composable () -> Unit = {},
    onClick: (() -> Unit)? = null, enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = CouiPageDefaults.rowPadding, vertical = CouiPageDefaults.contentPadding),
    first: Boolean = false, last: Boolean = false,
    materialContentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
    title: @Composable () -> Unit,
) {
    if (!materialUi) {
        CouiItem(modifier, icon = icon, summary = summary, trailing = trailing, onClick = onClick,
            enabled = enabled, contentPadding = contentPadding, title = title)
        return
    }
    val shapes = ListItemDefaults.segmentedShapes(
        if (first) 0 else 1,
        if (last) (if (first) 1 else 2) else 3,
    )
    val row = Modifier.fillMaxWidth().heightIn(min = 64.dp).then(modifier)
    val colors = ListItemDefaults.segmentedColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    )
    if (onClick != null) {
        SegmentedListItem(
            onClick = onClick, shapes = shapes, modifier = row, enabled = enabled,
            colors = colors,
            contentPadding = materialContentPadding,
            supportingContent = summary, leadingContent = icon, trailingContent = trailing,
            content = title,
        )
    } else {
        SegmentedListItem(
            shapes = shapes, modifier = row, enabled = enabled,
            colors = colors,
            contentPadding = materialContentPadding,
            supportingContent = summary, leadingContent = icon, trailingContent = trailing,
            content = title,
        )
    }
}

@Composable
internal fun Divider() {
    if (!materialUi) CouiDivider()
}

@Composable
internal fun Switch(checked: Boolean, onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier, enabled: Boolean = true) {
    if (materialUi) {
        androidx.compose.material3.Switch(checked, onCheckedChange, modifier, enabled = enabled,
            thumbContent = if (checked) ({ Icon(Icons.Filled.Check, null, Modifier.size(16.dp)) }) else null)
    } else CouiSwitch(modifier = modifier, checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
}

@Composable
internal fun Modifier.styleScroll(state: ScrollState): Modifier =
    if (materialUi) verticalScroll(state) else couiVerticalScroll(state)

@Composable
internal fun Scaffold(
    modifier: Modifier = Modifier, containerColor: Color,
    topBar: @Composable () -> Unit = {}, bottomBar: @Composable () -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {}, content: @Composable (PaddingValues) -> Unit,
) {
    if (materialUi) androidx.compose.material3.Scaffold(modifier, topBar = topBar, bottomBar = bottomBar,
        floatingActionButton = floatingActionButton, containerColor = containerColor,
        contentColor = MaterialTheme.colorScheme.onSurface, content = content)
    else CouiScaffold(modifier, containerColor = containerColor, topBar = topBar, bottomBar = bottomBar, content = content)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TopAppBar(
    title: @Composable () -> Unit, navigationIcon: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
) {
    if (materialUi) androidx.compose.material3.TopAppBar(title = title, navigationIcon = navigationIcon, actions = actions)
    else CouiTopAppBar(title = title, navigationIcon = navigationIcon, actions = actions)
}

@Composable
internal fun Dialog(
    visible: Boolean, onDismissRequest: () -> Unit, title: String?, message: String? = null,
    confirmAction: CouiDialogAction, dismissAction: CouiDialogAction? = null,
    neutralAction: CouiDialogAction? = null, backdrop: CouiBackdrop? = null, material: CouiDialogMaterial? = null,
    content: (@Composable ColumnScope.() -> Unit)? = null,
) {
    if (!materialUi) {
        CouiDialog(visible = visible, onDismissRequest = onDismissRequest, title = title, message = message,
            confirmAction = confirmAction, dismissAction = dismissAction, neutralAction = neutralAction,
            backdrop = backdrop, material = material, content = { content?.invoke(this) })
    } else if (visible) {
        val confirm = neutralAction ?: confirmAction
        val dismiss = if (neutralAction != null) confirmAction else dismissAction
        AlertDialog(
            onDismissRequest = onDismissRequest, title = title?.let { { androidx.compose.material3.Text(it) } },
            text = if (message == null && content == null) null else {
                {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        message?.let { androidx.compose.material3.Text(it) }
                        content?.invoke(this)
                    }
                }
            },
            confirmButton = { TextButton(confirm.onClick, enabled = confirm.enabled) {
                androidx.compose.material3.Text(confirm.text, color = if (neutralAction != null) MaterialTheme.colorScheme.error else Color.Unspecified)
            } },
            dismissButton = dismiss?.let { action -> { TextButton(action.onClick, enabled = action.enabled) {
                androidx.compose.material3.Text(action.text)
            } } },
        )
    }
}

@Composable
internal fun UpdateDialogDetails(downloading: Boolean, downloadedBytes: Long, totalBytes: Long) {
    val useMaterial = materialUi
    val contentPadding = if (useMaterial) Modifier else Modifier.padding(
        start = CouiDialogDefaults.contentPadding,
        end = CouiDialogDefaults.contentPadding,
        bottom = 8.dp,
    )
    val textColor = uiSurfaceVariant
    Column(
        Modifier.fillMaxWidth().then(contentPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (downloading) {
            val progress = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes).coerceIn(0f, 1f) else null
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (useMaterial) {
                    if (progress == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                    else LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                } else {
                    CouiDownloadProgress(progress)
                }
                val downloaded = downloadedBytes / 1_048_576
                val text = if (progress == null) "$downloaded MB 已下载" else
                    "${(progress * 100).toInt()}% · $downloaded / ${totalBytes / 1_048_576} MB"
                if (useMaterial) {
                    androidx.compose.material3.Text(text, color = textColor, style = MaterialTheme.typography.bodySmall)
                } else {
                    CouiText(text = text, kind = CouiTextKind.ItemSummary, color = textColor)
                }
            }
        }
        val proxyHint = "应用内下载 GitHub 更新可能需要使用代理。下载失败时，可通过「手动更新」前往发布页"
        if (useMaterial) {
            androidx.compose.material3.Text(proxyHint, color = textColor, style = MaterialTheme.typography.bodySmall)
        } else {
            CouiText(text = proxyHint, kind = CouiTextKind.ItemSummary, color = textColor)
        }
    }
}

@Composable
private fun CouiDownloadProgress(progress: Float?) {
    val accent = CouiTheme.colorScheme.controlAccent
    val track = CouiConicProgressDefaults.trackColor(CouiTheme.isDark)
    if (progress != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val renderer = remember { runCatching { CouiConicProgressRenderer() }.getOrNull() }
        if (renderer != null) {
            ConicGlowProgressBar(
                modifier = Modifier.fillMaxWidth().height(CouiConicProgressDefaults.minHeight),
                progress = progress,
                playing = false,
                renderer = renderer,
                trackColor = track,
            )
            return
        }
    }

    // Match the COUI track while the total is unknown or a shader is unavailable.
    val travel = if (progress == null) {
        val transition = rememberInfiniteTransition(label = "COUI download")
        transition.animateFloat(
            initialValue = -.28f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(1200, easing = LinearEasing)),
            label = "Progress segment",
        )
    } else null
    val semantics = if (progress == null) Modifier.progressSemantics() else Modifier.progressSemantics(progress)
    Box(Modifier.fillMaxWidth().height(CouiConicProgressDefaults.minHeight).then(semantics),
        contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxWidth().height(4.dp)) {
            val radius = CornerRadius(size.height / 2)
            drawRoundRect(track, cornerRadius = radius)
            val position = travel?.value ?: 0f
            val start = position.coerceAtLeast(0f)
            val end = progress ?: (position + .28f).coerceAtMost(1f)
            if (end > start) {
                val x = if (layoutDirection == LayoutDirection.Rtl) 1f - end else start
                drawRoundRect(
                    accent, topLeft = Offset(x * size.width, 0f),
                    size = Size((end - start) * size.width, size.height), cornerRadius = radius,
                )
            }
        }
    }
}

@Composable
internal fun <T : Any> SingleChoiceDialog(
    visible: Boolean, title: String, items: List<CouiSingleChoiceItem<T>>, selectedValue: T?,
    onItemSelected: (T) -> Unit, onDismissRequest: () -> Unit,
) {
    if (!materialUi) {
        CouiChoiceDialog(visible = visible, title = title, items = items, selectedValue = selectedValue,
            onItemSelected = onItemSelected, onDismissRequest = onDismissRequest)
    } else if (visible) {
        AlertDialog(onDismissRequest = onDismissRequest,
            title = { androidx.compose.material3.Text(title) },
            text = {
                Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                    items.forEach { item ->
                        Row(Modifier.fillMaxWidth().clickable(enabled = item.enabled) { onItemSelected(item.value) },
                            verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = item.value == selectedValue, onClick = null, enabled = item.enabled,
                                modifier = Modifier.padding(12.dp))
                            androidx.compose.material3.Text(item.text, Modifier.padding(vertical = 14.dp))
                        }
                    }
                }
            }, confirmButton = { TextButton(onDismissRequest) { androidx.compose.material3.Text("关闭") } })
    }
}
