package org.coloralive

import android.os.Build
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.itos.coui.effect.CouiFloatingRenderer
import com.itos.coui.floatingtoolbar.CouiFloatingToolbarItem
import com.itos.coui.floatingtoolbar.FloatingToolbar
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.text.CouiTextKind

internal class CropChrome(
    activity: ComponentActivity,
    editor: View,
    cancel: Runnable,
    save: Runnable,
    reset: Runnable,
) {
    var ready by mutableStateOf(false)
    var saving by mutableStateOf(false)

    init {
        activity.enableEdgeToEdge()
        activity.setContent {
            ColorAliveTheme(activity) {
                BackHandler(enabled = saving) { }
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = uiBackground,
                    topBar = {
                        TopAppBar(
                            title = { PageTitle("裁切照片", compact = true) },
                            navigationIcon = {
                                ToolbarAction(onClick = cancel::run, enabled = !saving) {
                                    HomeIcon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
                                }
                            },
                            actions = {
                                ToolbarAction(onClick = save::run, enabled = ready && !saving, text = true) {
                                    Text(text = if (saving) "保存中" else "完成", kind = CouiTextKind.ItemValue)
                                }
                            },
                        )
                    },
                    bottomBar = { CropReset(ready && !saving, reset::run) },
                ) { padding ->
                    AndroidView(
                        factory = { editor },
                        modifier = Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding),
                    )
                }
            }
        }
    }
}

@Composable
private fun CropReset(enabled: Boolean, onReset: () -> Unit) {
    if (materialUi) {
        Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp), contentAlignment = Alignment.Center) {
            androidx.compose.material3.FilledTonalButton(onClick = onReset, enabled = enabled) {
                androidx.compose.material3.Icon(Icons.Filled.Refresh, null)
                Spacer(Modifier.width(8.dp))
                androidx.compose.material3.Text("复位")
            }
        }
        return
    }
    if (Build.VERSION.SDK_INT >= 34) {
        val renderer = remember { runCatching { CouiFloatingRenderer.standalone() }.getOrNull() }
        if (renderer != null) {
            FloatingToolbar(
                items = listOf(CouiFloatingToolbarItem(Unit, "复位", Icons.Filled.Refresh, enabled)),
                renderer = renderer,
                onItemClick = { onReset() },
            )
            return
        }
    }
    Box(
        Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Group(modifier = Modifier.width(144.dp)) {
            val colors = CouiPageDefaults.themeColors()
            val tint = if (enabled) colors.title else colors.disabled
            Item(
                title = { Text(text = "复位", kind = CouiTextKind.ItemTitle, color = tint) },
                trailing = { HomeIcon(Icons.Filled.Refresh, null, tint) },
                enabled = enabled,
                onClick = onReset,
            )
        }
    }
}
