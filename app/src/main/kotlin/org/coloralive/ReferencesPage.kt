package org.coloralive

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.itos.coui.effect.couiButtonFeedback
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.text.CouiTextKind
import com.itos.coui.theme.CouiTheme
import com.itos.coui.topappbar.CouiTopAppBarDefaults
import com.itos.coui.topappbar.TopAppBarSurface

internal const val REFERENCES_TITLE = "引用内容"

@Composable
internal fun ReferencesTopBar(onBack: () -> Unit) {
    val backIcon: @Composable () -> Unit = {
        HomeIcon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
    }
    if (materialUi) {
        Box(Modifier.fillMaxWidth().background(uiBackground).statusBarsPadding().padding(horizontal = 16.dp, vertical = 4.dp)) {
            FilledTonalIconButton(onClick = onBack, content = backIcon)
        }
    } else {
        TopAppBarSurface(Modifier.fillMaxWidth(), gradientColor = Color.Transparent) {
            Box(Modifier.windowInsetsPadding(CouiTopAppBarDefaults.windowInsets).padding(horizontal = 16.dp, vertical = 4.dp)) {
                if (Build.VERSION.SDK_INT >= 34) ToolbarAction(onClick = onBack, content = backIcon)
                else CouiReferenceButton(onBack, 40.dp, backIcon)
            }
        }
    }
}

@Composable
internal fun ReferencesPage(padding: PaddingValues, onOpen: (String) -> Unit) {
    var showThanks by rememberSaveable { mutableStateOf(true) }
    var expandedProject by rememberSaveable { mutableStateOf<String?>(null) }
    Column(
        Modifier.fillMaxSize().styleScroll(rememberScrollState())
            .padding(padding).consumeWindowInsets(padding).padding(bottom = 16.dp),
    ) {
        PageTitle(REFERENCES_TITLE, Modifier.padding(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 10.dp))
        AnimatedVisibility(showThanks) {
            val surface = if (materialUi) {
                Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.shapes.medium)
            } else Modifier
            Group {
                Row(
                    Modifier.fillMaxWidth().then(surface).padding(start = 16.dp, top = 8.dp, end = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "谨向以下开源项目致谢，ColorAlive的实现离不开他们的支持",
                        kind = CouiTextKind.ItemSummary,
                        modifier = Modifier.weight(1f),
                        color = uiSurfaceVariant,
                    )
                    val closeIcon: @Composable () -> Unit = { HomeIcon(Icons.Filled.Close, "关闭致谢", size = 16.dp) }
                    if (materialUi) FilledTonalIconButton(onClick = { showThanks = false }, content = closeIcon)
                    else CouiReferenceButton({ showThanks = false }, 28.dp, closeIcon)
                }
            }
        }
        val toggle: (String) -> Unit = { url -> expandedProject = if (url == expandedProject) null else url }
        ReferenceGroup("开源项目", openSourceProjects, expandedProject, toggle, onOpen)
        ReferenceGroup("运行环境与接口", externalProjects, expandedProject, toggle, onOpen)
    }
}

@Composable
private fun CouiReferenceButton(
    onClick: () -> Unit,
    diameter: Dp,
    content: @Composable () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    Box(
        Modifier.size(48.dp).clip(CircleShape)
            .couiButtonFeedback(CouiTheme.isDark, source, true)
            .clickable(source, indication = null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(diameter).background(CouiTheme.colorScheme.onSurface.copy(alpha = .14f), CircleShape),
            contentAlignment = Alignment.Center) { content() }
    }
}

@Composable
private fun ReferenceGroup(
    title: String, projects: List<ProjectReference>, expandedProject: String?,
    onToggle: (String) -> Unit, onOpen: (String) -> Unit,
) {
    projects.forEachIndexed { index, project ->
        val expanded = project.url == expandedProject
        Group(title = title.takeIf { index == 0 }) {
            val surface = if (materialUi) {
                Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh)
            } else Modifier
            Column(Modifier.fillMaxWidth().then(surface)) {
                Item(
                    modifier = Modifier.semantics { stateDescription = if (expanded) "已展开" else "已收起" },
                    first = true,
                    last = true,
                    title = { Text(project.name, CouiTextKind.ItemTitle) },
                    summary = {
                        Text(
                            listOfNotNull(project.author, project.version, project.license).joinToString(" | "),
                            CouiTextKind.ItemSummary, color = uiSurfaceVariant,
                        )
                    },
                    trailing = { Text(if (expanded) "收起" else "详情", CouiTextKind.ItemValue, color = uiSurfaceVariant) },
                    onClick = { onToggle(project.url) },
                )
                AnimatedVisibility(expanded) {
                    ReferenceDetails(project, onOpen)
                }
            }
        }
    }
}

@Composable
private fun ReferenceDetails(project: ProjectReference, onOpen: (String) -> Unit) {
    Column {
        Divider()
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(project.description, CouiTextKind.ItemSummary, color = uiSurfaceVariant)
            if (project.artifacts.isNotEmpty()) {
                Text("依赖坐标", CouiTextKind.ItemTitle)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    project.artifacts.forEach { artifact ->
                        Text(artifact, CouiTextKind.ItemSummary, color = uiSurfaceVariant)
                    }
                }
            }
            project.scm?.let {
                Text("SCM 地址", CouiTextKind.ItemTitle)
                Text(it, CouiTextKind.ItemSummary, color = uiSurfaceVariant)
            }
        }
        val links = listOf("源码地址" to (project.source ?: project.url)) + project.licenseLinks
        links.forEachIndexed { index, (label, url) ->
            Divider()
            val last = index == links.lastIndex
            val rowPadding = CouiPageDefaults.rowPadding
            val contentPadding = CouiPageDefaults.contentPadding
            Item(
                modifier = if (last && !materialUi) Modifier.defaultMinSize(minHeight = CouiPageDefaults.rowMinHeight + 2.dp)
                    else Modifier,
                first = true,
                last = true,
                contentPadding = PaddingValues(start = rowPadding, end = rowPadding, top = contentPadding,
                    bottom = contentPadding + if (last) 2.dp else 0.dp),
                title = { Text(label, CouiTextKind.ItemTitle) },
                trailing = { AboutLinkArrow() },
                onClick = { onOpen(url) },
            )
        }
    }
}

private data class ProjectReference(
    val name: String,
    val author: String,
    val license: String,
    val url: String,
    val description: String,
    val version: String? = null,
    val artifacts: List<String> = emptyList(),
    val source: String? = null,
    val scm: String? = null,
    val licenseLinks: List<Pair<String, String>> = listOf("许可证全文" to "https://spdx.org/licenses/$license.html"),
)

// Keep this list aligned with releaseRuntimeClasspath, Cargo.lock, and THIRD_PARTY.md.
private val openSourceProjects = listOf(
    ProjectReference("OpenAlive", "Maga-King", "MIT", "https://github.com/Maga-King/OpenAlive", "ColorAlive 的上游项目。",
        licenseLinks = listOf("许可证全文" to "https://github.com/Maga-King/OpenAlive/blob/main/LICENSE")),
    ProjectReference(
        "COUI-Kit", "ItosEO", "MPL-2.0", "https://github.com/ItosEO/COUI-Kit",
        "面向 Jetpack Compose 的 ColorOS 风格组件、材质和图标，含 Material 3 主题适配。",
        version = "0.0.1-alpha24",
        artifacts = listOf("coui", "coui-material3", "coui-icons").map { "io.github.itoseo:$it:0.0.1-alpha24" },
        source = "https://github.com/ItosEO/COUI-Kit/tree/v0.0.1-alpha24",
        scm = "https://github.com/ItosEO/COUI-Kit.git",
        licenseLinks = listOf(
            "许可证全文" to "https://github.com/ItosEO/COUI-Kit/blob/v0.0.1-alpha24/LICENSE",
            "第三方声明" to "https://github.com/ItosEO/COUI-Kit/blob/v0.0.1-alpha24/NOTICE",
        ),
    ),
    ProjectReference(
        "AndroidX / Jetpack Compose", "Android Open Source Project", "Apache-2.0", "https://github.com/androidx/androidx",
        "Compose 界面、Material 3 组件，以及 Activity、Lifecycle、Core 等 AndroidX 库。",
        artifacts = listOf("androidx.activity:activity-compose:1.13.0", "androidx.compose.material3:material3:1.5.0",
            "androidx.compose.material:material-icons-core:1.7.8"),
    ),
    ProjectReference("Material Design Icons", "Google", "Apache-2.0", "https://github.com/google/material-design-icons", "Material 界面图标。"),
    ProjectReference("Kotlin Standard Library", "JetBrains", "Apache-2.0", "https://github.com/JetBrains/kotlin", "Kotlin 标准库。",
        "2.4.20", listOf("org.jetbrains.kotlin:kotlin-stdlib:2.4.20")),
    ProjectReference("kotlinx.coroutines", "JetBrains", "Apache-2.0", "https://github.com/Kotlin/kotlinx.coroutines", "协程与 Android 调度。",
        "1.9.0", listOf("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0", "org.jetbrains.kotlinx:kotlinx-coroutines-core:1.9.0")),
    ProjectReference("kotlinx.serialization", "JetBrains", "Apache-2.0", "https://github.com/Kotlin/kotlinx.serialization", "Kotlin 序列化核心库。",
        "1.7.3", listOf("org.jetbrains.kotlinx:kotlinx-serialization-core:1.7.3")),
    ProjectReference("JetBrains Annotations", "JetBrains", "Apache-2.0", "https://github.com/JetBrains/java-annotations", "随 Kotlin 运行库引入的注解。",
        "23.0.0", listOf("org.jetbrains:annotations:23.0.0")),
    ProjectReference("Guava ListenableFuture", "Google", "Apache-2.0", "https://github.com/google/guava", "AndroidX 使用的 Future 接口。",
        "1.0", listOf("com.google.guava:listenablefuture:1.0")),
    ProjectReference("JSpecify", "JSpecify", "Apache-2.0", "https://github.com/jspecify/jspecify", "Java 空值语义注解。",
        "1.0.0", listOf("org.jspecify:jspecify:1.0.0")),
    ProjectReference("MaterialKolor", "Jordon de Hoog", "MIT", "https://github.com/jordond/MaterialKolor", "COUI-Kit 的动态取色依赖。",
        "5.0.1", listOf("com.materialkolor:material-color-utilities:5.0.1"),
        licenseLinks = listOf("许可证全文" to "https://github.com/jordond/MaterialKolor/blob/main/LICENSE")),
    ProjectReference("Material Color Utilities", "Google", "Apache-2.0",
        "https://github.com/material-foundation/material-color-utilities", "MaterialKolor 取色实现的上游。"),
    ProjectReference("Poko Annotations", "Drew Hamilton", "Apache-2.0", "https://github.com/drewhamilton/Poko", "MaterialKolor 使用的注解。",
        "0.23.1", listOf("dev.drewhamilton.poko:poko-annotations:0.23.1")),
    ProjectReference("Skia", "Google", "BSD-3-Clause", "https://github.com/google/skia", "COUI-Kit 阴影几何代码的来源。"),
    ProjectReference("jni-sys", "Steven Fackler", "MIT OR Apache-2.0", "https://crates.io/crates/jni-sys/0.3.0", "Rust 渲染层使用的 JNI 接口。",
        "0.3.0", source = "https://docs.rs/crate/jni-sys/0.3.0/source/",
        licenseLinks = listOf("MIT 全文" to "https://docs.rs/crate/jni-sys/0.3.0/source/LICENSE-MIT",
            "Apache-2.0 全文" to "https://docs.rs/crate/jni-sys/0.3.0/source/LICENSE-APACHE")),
    ProjectReference("webgl-noise", "Ashima Arts / Stefan Gustavson", "MIT", "https://github.com/stegu/webgl-noise", "壁纸渲染使用的 GLSL 噪声函数。",
        licenseLinks = listOf("许可证全文" to "https://github.com/stegu/webgl-noise/blob/master/LICENSE")),
    ProjectReference("Lucide", "Lucide Contributors", "ISC / MIT", "https://github.com/lucide-icons/lucide", "部分状态、空白页和全选图标的路径来源。",
        licenseLinks = listOf("许可证全文" to "https://github.com/lucide-icons/lucide/blob/main/LICENSE")),
    ProjectReference("OShin", "suqi8", "AGPL-3.0", "https://github.com/suqi8/OShin",
        "为引用内容页提供界面灵感。",
        licenseLinks = listOf("许可证全文" to "https://github.com/suqi8/OShin/blob/master/LICENSE")),
)

private val externalProjects = listOf(
    ProjectReference("XposedBridge API", "rovo89 / Tungstwenty", "Apache-2.0", "https://github.com/rovo89/XposedBridge",
        "仅用于编译，不随 APK 分发。", "82", listOf("de.robv.android.xposed:api:82"),
        licenseLinks = listOf("上游许可与声明" to "https://github.com/rovo89/XposedBridge/blob/art/NOTICE.txt",
            "许可证全文" to "https://www.apache.org/licenses/LICENSE-2.0")),
    ProjectReference("LSPosed", "LSPosed", "GPL-3.0", "https://github.com/LSPosed/LSPosed", "由用户安装的模块运行环境，不随 APK 分发。",
        licenseLinks = listOf("许可证全文" to "https://github.com/LSPosed/LSPosed/blob/master/LICENSE")),
)

