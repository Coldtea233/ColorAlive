package org.coloralive

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.dialog.CouiDialogAction
import com.itos.coui.dialog.CouiDialogMaterial
import com.itos.coui.dialog.CouiSingleChoiceItem
import com.itos.coui.dialog.Dialog as CouiDialog
import com.itos.coui.dialog.SingleChoiceDialog as CouiChoiceDialog
import com.itos.coui.layout.Group as CouiGroup
import com.itos.coui.layout.Item as CouiItem
import com.itos.coui.layout.Divider as CouiDivider
import com.itos.coui.layout.Scaffold as CouiScaffold
import com.itos.coui.layout.CouiPageDefaults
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

@Composable
internal fun materialRowShape(first: Boolean, last: Boolean): Shape {
    val shapes = MaterialTheme.shapes
    val top = if (first) shapes.extraLarge else shapes.small
    val bottom = if (last) shapes.extraLarge else shapes.small
    return RoundedCornerShape(top.topStart, top.topEnd, bottom.bottomEnd, bottom.bottomStart)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun <T> MaterialChoiceButton(
    value: String, choices: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    var anchorWidth by remember { mutableIntStateOf(0) }
    Box {
        SplitButtonLayout(
            modifier = Modifier.onSizeChanged { anchorWidth = it.width },
            leadingButton = {
                SplitButtonDefaults.LeadingButton(onClick = { expanded = !expanded }) {
                    androidx.compose.material3.Text(value, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            },
            trailingButton = {
                SplitButtonDefaults.TrailingButton(
                    checked = expanded,
                    onCheckedChange = { expanded = it },
                ) {
                    Icon(if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, "选择")
                }
            },
        )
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
    androidx.compose.material3.Text(text, modifier, color = color, style = style, maxLines = maxLines, overflow = overflow)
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
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        title?.let {
            androidx.compose.material3.Text(it, Modifier.padding(start = 12.dp, bottom = 8.dp),
                style = MaterialTheme.typography.titleMedium)
        }
        Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge),
            verticalArrangement = Arrangement.spacedBy(3.dp), content = content)
        footer?.let {
            androidx.compose.material3.Text(it, Modifier.padding(12.dp, 8.dp),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun Item(
    modifier: Modifier = Modifier, icon: (@Composable () -> Unit)? = null,
    summary: (@Composable () -> Unit)? = null, trailing: @Composable () -> Unit = {},
    onClick: (() -> Unit)? = null, enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = CouiPageDefaults.rowPadding, vertical = CouiPageDefaults.contentPadding),
    first: Boolean = false, last: Boolean = false,
    title: @Composable () -> Unit,
) {
    if (!materialUi) {
        CouiItem(modifier, icon = icon, summary = summary, trailing = trailing, onClick = onClick,
            enabled = enabled, contentPadding = contentPadding, title = title)
        return
    }
    ListItem(
        modifier = Modifier.fillMaxWidth().heightIn(min = 70.dp).then(modifier).clip(materialRowShape(first, last))
            .then(if (onClick != null) Modifier.clickable(enabled = enabled, onClick = onClick) else Modifier),
        headlineContent = title, supportingContent = summary, leadingContent = icon,
        trailingContent = trailing,
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    )
}

@Composable
internal fun MaterialRowIcon(icon: ImageVector) {
    MaterialRowIcon { Icon(icon, null, modifier = Modifier.size(20.dp)) }
}

@Composable
internal fun MaterialRowIcon(content: @Composable () -> Unit) {
    Box(Modifier.size(40.dp).background(MaterialTheme.colorScheme.secondaryContainer, CircleShape),
        contentAlignment = Alignment.Center) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSecondaryContainer, content = content)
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
        floatingActionButton = floatingActionButton, containerColor = MaterialTheme.colorScheme.surface, content = content)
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
) {
    if (!materialUi) {
        CouiDialog(visible = visible, onDismissRequest = onDismissRequest, title = title, message = message,
            confirmAction = confirmAction, dismissAction = dismissAction, neutralAction = neutralAction,
            backdrop = backdrop, material = material)
    } else if (visible) {
        val confirm = neutralAction ?: confirmAction
        val dismiss = if (neutralAction != null) confirmAction else dismissAction
        AlertDialog(
            onDismissRequest = onDismissRequest, title = title?.let { { androidx.compose.material3.Text(it) } },
            text = message?.let { { androidx.compose.material3.Text(it) } },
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
