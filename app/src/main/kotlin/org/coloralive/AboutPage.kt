package org.coloralive

import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.itos.coui.backdrop.couiBackdrop
import com.itos.coui.backdrop.rememberCouiBackdrop
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.text.CouiTextKind
import com.itos.coui.theme.CouiTheme
import com.itos.coui.topappbar.TopAppBarSurface

@Composable
internal fun AboutPage(
    padding: PaddingValues,
    version: String,
    checking: Boolean,
    onCheck: () -> Unit,
    onOpen: (String) -> Unit,
    onOpenBilibili: () -> Unit,
    onOpenProject: () -> Unit,
    onOpenReferences: () -> Unit,
) {
    val profiles = listOf(
        "GitHub 主页" to { onOpen("https://github.com/Coldtea233") },
        "酷安主页" to { onOpen("https://www.coolapk.com/u/23151213") },
        "B站主页" to onOpenBilibili,
    )
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val contentHeight = (maxHeight - padding.calculateTopPadding() - padding.calculateBottomPadding())
            .coerceAtLeast(0.dp)
        Column(
            Modifier.fillMaxSize().styleScroll(rememberScrollState())
                .padding(padding).consumeWindowInsets(padding).heightIn(min = contentHeight)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                Modifier.fillMaxWidth().padding(top = 24.dp + 56.dp, bottom = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Image(
                    painterResource(R.drawable.icon), contentDescription = null,
                    modifier = Modifier.size(76.dp).clip(RoundedCornerShape(18.dp)),
                )
                Spacer(Modifier.height(12.dp))
                Text(text = "ColorAlive", kind = CouiTextKind.TopBar)
                Spacer(Modifier.height(8.dp))
                CheckUpdateButton(checking, onCheck)
                if (version.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(text = version, kind = CouiTextKind.ItemSummary, color = uiSurfaceVariant)
                }
            }
            Column {
                Group(title = "关于作者") {
                    if (materialUi) Item(
                        first = true,
                        icon = { AuthorAvatar() },
                        title = { Text(text = "冷茶Reicha", kind = CouiTextKind.ItemTitle) },
                    ) else Row(
                        Modifier.fillMaxWidth().padding(start = 16.dp, top = 14.dp, end = 16.dp, bottom = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AuthorAvatar()
                        Text(text = "冷茶Reicha", kind = CouiTextKind.ItemTitle)
                    }
                    profiles.forEachIndexed { index, (label, openProfile) ->
                        Divider()
                        val last = index == profiles.lastIndex
                        val rowPadding = CouiPageDefaults.rowPadding
                        val contentPadding = CouiPageDefaults.contentPadding
                        Item(
                            modifier = if (last && !materialUi) Modifier.defaultMinSize(minHeight = CouiPageDefaults.rowMinHeight + 2.dp)
                                else Modifier,
                            last = last,
                            contentPadding = PaddingValues(
                                start = rowPadding, end = rowPadding, top = contentPadding,
                                bottom = contentPadding + if (last) 2.dp else 0.dp,
                            ),
                            title = { Text(text = label, kind = CouiTextKind.ItemTitle) },
                            trailing = { AboutLinkArrow() },
                            onClick = openProfile,
                        )
                    }
                }
                Group {
                    val rowPadding = CouiPageDefaults.rowPadding
                    val contentPadding = CouiPageDefaults.contentPadding
                    val rowModifier = if (materialUi) Modifier
                        else Modifier.defaultMinSize(minHeight = CouiPageDefaults.rowMinHeight + 2.dp)
                    Item(
                        modifier = rowModifier,
                        first = true,
                        contentPadding = PaddingValues(
                            start = rowPadding, end = rowPadding, top = contentPadding + 2.dp, bottom = contentPadding,
                        ),
                        title = { Text(text = REFERENCES_TITLE, kind = CouiTextKind.ItemTitle) },
                        trailing = { AboutLinkArrow() },
                        onClick = onOpenReferences,
                    )
                    Divider()
                    Item(
                        modifier = rowModifier,
                        last = true,
                        contentPadding = PaddingValues(
                            start = rowPadding, end = rowPadding, top = contentPadding, bottom = contentPadding + 2.dp,
                        ),
                        title = { Text(text = "项目地址", kind = CouiTextKind.ItemTitle) },
                        summary = {
                            Text(text = ProjectUpdates.repository, kind = CouiTextKind.ItemSummary,
                                color = uiSurfaceVariant)
                        },
                        trailing = { AboutLinkArrow() },
                        onClick = onOpenProject,
                    )
                }
            }
        }
    }
}

@Composable
private fun AuthorAvatar() {
    Image(
        painterResource(R.drawable.author_avatar), contentDescription = null,
        modifier = Modifier.size(48.dp).clip(CircleShape),
        contentScale = ContentScale.Crop,
    )
}

@Composable
private fun CheckUpdateButton(checking: Boolean, onCheck: () -> Unit) {
    val label = if (checking) "正在检查…" else "检查更新"
    if (materialUi) {
        androidx.compose.material3.Button(onClick = onCheck, enabled = !checking) {
            androidx.compose.material3.Text(label)
        }
        return
    }
    if (Build.VERSION.SDK_INT < 34) {
        GalleryButton(label, enabled = !checking, onClick = onCheck)
        return
    }

    val backdrop = rememberCouiBackdrop()
    val background = CouiTheme.colorScheme.background
    Box {
        Box(Modifier.matchParentSize().couiBackdrop(backdrop).background(background))
        TopAppBarSurface(
            backdrop = backdrop,
            gradientColor = Color.Transparent,
            bottomExtension = 0.dp,
        ) {
            ToolbarAction(onClick = onCheck, enabled = !checking, text = true) {
                Box(
                    Modifier.widthIn(min = 88.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(text = label, kind = CouiTextKind.ItemValue, maxLines = 1)
                }
            }
        }
    }
}

@Composable
internal fun AboutLinkArrow() {
    HomeIcon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, uiSurfaceVariant)
}
