package org.coloralive

import android.app.WallpaperManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ext.SdkExtensions
import android.provider.MediaStore
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Slider as MaterialSlider
import androidx.compose.material3.SliderState
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.material3.rememberTooltipState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.lifecycleScope
import com.itos.coui.dialog.CouiDialogAction
import com.itos.coui.dialog.CouiDialogDefaults
import com.itos.coui.dialog.CouiSingleChoiceItem
import com.itos.coui.backdrop.couiBackdrop
import com.itos.coui.backdrop.rememberCouiBackdrop
import com.itos.coui.backdrop.drawCouiBackdrop
import com.itos.coui.scroll.couiVerticalScroll
import java.io.IOException
import com.itos.coui.effect.couiButtonFeedback
import com.itos.coui.icons.CouiIcons
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.material3.enhanceHctColor
import com.itos.coui.menu.CouiMenuItem
import com.itos.coui.menu.Menu
import com.itos.coui.menu.ProvideCouiMenuBackdrop
import com.itos.coui.menu.rememberCouiWindowBackdrop
import com.itos.coui.sheet.BottomSheet
import com.itos.coui.slider.Slider as CouiSlider
import com.itos.coui.text.CouiTextKind
import com.itos.coui.theme.CouiTheme
import com.itos.coui.topappbar.CouiTopAppBarDefaults
import com.itos.coui.topappbar.TopAppBarSurface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.roundToInt

class HomeActivity : ComponentActivity() {
    private val store by lazy { WallpaperStore.get(this) }
    private val wallpaperManager by lazy { WallpaperManager.getInstance(this) }
    private var entries by mutableStateOf(emptyList<WallpaperStore.Entry>())
    private var active by mutableStateOf<WallpaperStore.Active?>(null)
    private var draft by mutableStateOf<Draft?>(null)
    private var foreground by mutableStateOf(false)
    private var lsp by mutableStateOf<Boolean?>(null)
    private var root by mutableStateOf<RootAuthorization.Status?>(null)
    private var rootWatch: RootAuthorization.Registration? = null
    private var boundHome by mutableStateOf(false)
    private var boundLock by mutableStateOf(false)
    private var busy by mutableStateOf(false)
    private var failedRevision by mutableLongStateOf(-1)
    private val renderStatus = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            val revision = active?.revision ?: return
            if (store.failed(revision)) failedRevision = revision
        }
    }
    private var pendingPicker by mutableLongStateOf(0L)
    private var pickerConfirmed = false
    private var pickerCheck: Job? = null
    private var restartingScope by mutableStateOf(false)
    private var cropSource: String? = null
    private var cropRole = "photo"
    private var pendingUpdateApk: File? = null
    private var updatePermissionRequested = false
    private val appearance by lazy { getSharedPreferences("appearance", MODE_PRIVATE) }
    private val selectedTabState = mutableIntStateOf(0)
    private var launcherLibraryEntry by mutableStateOf(false)
    private var pageResetRevision by mutableIntStateOf(0)

    private data class Draft(val id: Long, val name: String, val config: JSONObject)
    private data class WallpaperScreen(val editor: Draft?, val sorting: Boolean) {
        val isHome: Boolean get() = editor == null && !sorting
    }
    private data class UpdateNotice(
        val title: String,
        val message: String,
        val url: String? = null,
        val release: ProjectUpdates.Release? = null,
    )

    private val choosePhoto = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode != RESULT_OK) return@registerForActivityResult
        val uri = result.data?.data ?: result.data?.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
        if (uri != null) importPhoto(uri)
    }
    private val cropPhoto = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val source = cropSource
        val role = cropRole
        cropSource = null
        val data = result.data
        val cropped = data?.getStringExtra("photo")
        if (result.resultCode == RESULT_OK && source != null && cropped != null) runWork {
            val thumb = if (role == "photo") thumbnail(cropped) else null
            val current = draft ?: Draft(0, "自选照片", JSONObject())
            val config = JSONObject(current.config.toString()).apply {
                put(role, cropped)
                put("${role}_source", source)
                put("${role}_x", data.getFloatExtra("x", .5f).toDouble())
                put("${role}_y", data.getFloatExtra("y", .5f).toDouble())
                put("${role}_zoom", data.getFloatExtra("zoom", 1f).toDouble())
                if (isAodCrop(role)) put("${role}_square", true)
                if (role == "photo") put("thumbnail", thumb)
                if (role == "home_photo") put("home_follow_lock", false)
                if (role == "frame_photo") put("frame_pair", true)
            }
            draft = current.copy(config = config)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ensurePositionPreviewWallpaper()
        enableEdgeToEdge()
        val state = savedInstanceState
        launcherLibraryEntry = state?.getBoolean(EXTRA_LAUNCHER_ENTRY)
            ?: intent.getBooleanExtra(EXTRA_LAUNCHER_ENTRY, false)
        selectedTabState.intValue = state?.getInt("selectedTab", 0) ?: 0
        if (state != null) {
            pendingPicker = state.getLong("picker")
            pickerConfirmed = state.getBoolean("pickerConfirmed")
            cropSource = state.getString("source")
            cropRole = state.getString("cropRole", "photo")
            state.getString("draft")?.let {
                val config = JSONObject(it)
                if (!WallpaperStore.isBuiltIn(config)) {
                    draft = Draft(state.getLong("id"), state.getString("name").orEmpty(), config)
                }
            }
        }
        setContent {
            ColorAliveTheme(this) {
                key(pageResetRevision) {
                    if (materialUi) Page(Modifier, selectedTabState, launcherLibraryEntry)
                    else ProvideCouiMenuBackdrop { windowSource ->
                        Page(windowSource, selectedTabState, launcherLibraryEntry)
                    }
                }
            }
        }
        lifecycleScope.launch {
            try {
                refresh()
            } catch (error: Exception) { showError(error) }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(EXTRA_LAUNCHER_ENTRY, launcherLibraryEntry)
        outState.putInt("selectedTab", selectedTabState.intValue)
        outState.putLong("picker", pendingPicker)
        outState.putBoolean("pickerConfirmed", pickerConfirmed)
        outState.putString("source", cropSource)
        outState.putString("cropRole", cropRole)
        draft?.let {
            outState.putLong("id", it.id)
            outState.putString("name", it.name)
            outState.putString("draft", it.config.toString())
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        launcherLibraryEntry = intent.getBooleanExtra(EXTRA_LAUNCHER_ENTRY, false)
        selectedTabState.intValue = 0
        draft = null
        pageResetRevision++
    }

    override fun onStart() {
        super.onStart()
        foreground = true
        contentResolver.registerContentObserver(WallpaperStore.RENDER_STATUS, false, renderStatus)
        renderStatus.onChange(false)
        ModuleActivation.request(this)
        rootWatch = RootAuthorization.watch(false) { root = it }
        lifecycleScope.launch {
            repeat(4) { attempt ->
                if (!foreground) return@launch
                val active = withContext(Dispatchers.IO) { ModuleActivation.active(this@HomeActivity) }
                if (active || attempt == 3) lsp = active
                if (active) return@launch
                delay(500)
            }
        }
        refreshBinding()
    }

    override fun onStop() {
        foreground = false
        contentResolver.unregisterContentObserver(renderStatus)
        rootWatch?.close()
        rootWatch = null
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        reconcilePicker()
        if (updatePermissionRequested) {
            updatePermissionRequested = false
            installPendingUpdate(allowPermissionPrompt = false)
        }
    }

    private fun refreshBinding() {
        runCatching {
            boundHome = AppliedWallpaper.supported(wallpaperManager.wallpaperInfo)
            boundLock = if (Build.VERSION.SDK_INT >= 34) {
                AppliedWallpaper.supported(AppliedWallpaper.lock(wallpaperManager))
            } else {
                boundHome && wallpaperManager.getWallpaperId(WallpaperManager.FLAG_LOCK) < 0
            }
        }
    }

    private fun restartScope() {
        if (restartingScope) return
        restartingScope = true
        lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) { RootBridge.restartSystemUi() }
                lsp = null
                repeat(12) { attempt ->
                    ModuleActivation.request(this@HomeActivity)
                    delay(500)
                    val active = withContext(Dispatchers.IO) { ModuleActivation.active(this@HomeActivity) }
                    if (active || attempt == 11) lsp = active
                    if (active) return@launch
                }
                showError(IOException("系统界面已重启，但未检测到 ColorAlive 注入\n请在 LSPosed 中启用 ColorAlive 并勾选系统界面"))
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                showError(error)
            } finally {
                restartingScope = false
            }
        }
    }

    private suspend fun refresh() {
        val snapshot = withContext(Dispatchers.IO) { store.entries() to store.active() }
        entries = snapshot.first
        active = snapshot.second
        if (store.failed(snapshot.second.revision)) failedRevision = snapshot.second.revision
        refreshBinding()
    }

    private fun runWork(action: suspend () -> Unit) {
        if (busy) return
        busy = true
        lifecycleScope.launch {
            try { action() }
            catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (error: Exception) { showError(error) }
            finally { busy = false }
        }
    }

    private fun showError(error: Exception) {
        android.util.Log.e("OpenAlive", "Wallpaper library", error)
        Toast.makeText(this, "操作失败：${error.localizedMessage.orEmpty()}", Toast.LENGTH_LONG).show()
    }

    private fun openLink(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, "没有可打开链接的应用", Toast.LENGTH_SHORT).show()
        }
    }

    private fun openProjectInBrowser() {
        val genericWeb = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com/"))
            .addCategory(Intent.CATEGORY_BROWSABLE)
        val flags = android.content.pm.PackageManager.MATCH_DEFAULT_ONLY
        val defaultBrowser = packageManager.resolveActivity(genericWeb, flags)?.activityInfo?.packageName
            ?.takeIf { name -> packageManager.queryIntentActivities(genericWeb, flags)
                .any { it.activityInfo.packageName == name } }
        val project = Intent(genericWeb).setData(Uri.parse(ProjectUpdates.project))
        try {
            if (defaultBrowser != null) startActivity(project.setPackage(defaultBrowser))
            else startActivity(Intent.createChooser(project, "选择浏览器"))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, "没有可打开链接的浏览器", Toast.LENGTH_SHORT).show()
        }
    }

    private fun openBilibiliProfile() {
        val profile = Intent(Intent.ACTION_VIEW, Uri.parse("bilibili://space/485642246"))
            .setPackage("tv.danmaku.bili")
        try {
            startActivity(profile)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, "找不到可打开主页的哔哩哔哩客户端", Toast.LENGTH_SHORT).show()
        }
    }

    private suspend fun checkForUpdates(installed: String): UpdateNotice {
        return try {
            val latest = withContext(Dispatchers.IO) { ProjectUpdates.latest() }
            val current = ProjectUpdates.version(installed)
            when {
                latest == null -> UpdateNotice("暂无可比较的版本", "可前往 GitHub 查看发布记录。", ProjectUpdates.releases)
                current == null -> UpdateNotice("GitHub 发布版本", "当前版本 $installed，发布版本 ${latest.tag}。", latest.url)
                latest.version > current -> UpdateNotice(
                    title = "发现新版本",
                    message = "当前版本 $installed，可更新到 ${latest.tag}。",
                    url = latest.url,
                    release = latest,
                )
                else -> UpdateNotice("暂无更新", "当前版本 $installed。")
            }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            android.util.Log.w("OpenAlive", "GitHub release check failed", error)
            UpdateNotice("检查更新失败", "暂时无法获取 GitHub 发布记录，请稍后重试。", ProjectUpdates.releases)
        }
    }

    private suspend fun downloadUpdate(
        release: ProjectUpdates.Release,
        onProgress: (Long, Long) -> Unit,
    ) {
        val remoteName = release.apkName?.takeIf { it.endsWith(".apk", ignoreCase = true) }
        val safeName = (remoteName ?: "ColorAlive-update.apk")
            .replace(Regex("""[^\w.\-]+"""), "_")
        val destination = File(cacheDir, "updates/$safeName")
        withContext(Dispatchers.IO) {
            ProjectUpdates.download(release, destination, onProgress)
        }
        pendingUpdateApk = destination
        installPendingUpdate()
    }

    private fun installPendingUpdate(allowPermissionPrompt: Boolean = true) {
        val file = pendingUpdateApk ?: return
        if (!file.isFile || file.length() == 0L) {
            pendingUpdateApk = null
            showError(IOException("更新文件不存在或为空"))
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !packageManager.canRequestPackageInstalls()
        ) {
            if (!allowPermissionPrompt) {
                Toast.makeText(this, "请允许 ColorAlive 安装未知来源应用后重试", Toast.LENGTH_LONG).show()
                return
            }
            updatePermissionRequested = true
            try {
                startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:$packageName"),
                    ),
                )
            } catch (_: ActivityNotFoundException) {
                startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))
            }
            return
        }
        pendingUpdateApk = null
        val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
        val installer = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try {
            startActivity(installer)
        } catch (error: ActivityNotFoundException) {
            showError(IOException("系统没有可用的安装器", error))
        }
    }

    private fun applyEntry(id: Long) = runWork { applyWallpaper(id) }

    private suspend fun applyWallpaper(id: Long) {
        refreshBinding()
        if (boundHome || boundLock) {
            withContext(Dispatchers.IO) { store.apply(id) }
            refresh()
        } else {
            pendingPicker = id
            pickerConfirmed = false
            store.stagePicker(id)
            try {
                WallpaperPicker.open(this, AppliedWallpaper.pickerComponent(this), PICKER)
            } catch (error: Exception) {
                pendingPicker = 0
                store.stagePicker(0)
                throw error
            }
        }
    }

    @Deprecated("Handles the OEM picker fallback's result contract")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != PICKER || pendingPicker == 0L) return
        pickerConfirmed = resultCode == RESULT_OK
        if (lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) reconcilePicker()
    }

    private fun reconcilePicker() {
        val id = pendingPicker
        if (id == 0L || pickerCheck?.isActive == true) return
        pickerCheck = lifecycleScope.launch {
            try {
                // ColorOS can hand off to a second editor and return before WallpaperManager updates.
                repeat(21) { attempt ->
                    refreshBinding()
                    if (boundHome || boundLock) {
                        withContext(Dispatchers.IO) { store.apply(id) }
                        refresh()
                        val ambient = AppliedWallpaper.supportsAmbient(AppliedWallpaper.lock(wallpaperManager))
                        if (!ambient) {
                            Toast.makeText(this@HomeActivity, R.string.standard_wallpaper_applied, Toast.LENGTH_LONG).show()
                        } else if (root == RootAuthorization.Status.GRANTED) lifecycleScope.launch(Dispatchers.IO) {
                            runCatching { RootBridge.prepareAod(this@HomeActivity) }
                                .onFailure { android.util.Log.w("OpenAlive", "AOD setup", it) }
                        }
                        return@launch
                    }
                    if (attempt < 20) delay(200)
                }
                if (pickerConfirmed && foreground) {
                    Toast.makeText(this@HomeActivity, "系统未绑定 ColorAlive，请重新设置壁纸", Toast.LENGTH_LONG).show()
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                showError(error)
            } finally {
                if (!isChangingConfigurations) {
                    store.stagePicker(0)
                    pendingPicker = 0
                }
            }
        }
    }

    private fun pickPhoto(role: String) {
        if (busy) return
        cropRole = role
        val gallery = Intent(Intent.ACTION_GET_CONTENT).apply {
            type = "image/*"
            addCategory(Intent.CATEGORY_OPENABLE)
            setPackage("com.coloros.gallery3d")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            choosePhoto.launch(gallery)
            return
        } catch (_: ActivityNotFoundException) {
            // Other devices can use their platform photo picker.
        }
        val fallback = if (Build.VERSION.SDK_INT >= 33 || SdkExtensions.getExtensionVersion(30) >= 2) {
            MediaStore.ACTION_PICK_IMAGES
        } else Intent.ACTION_PICK
        try {
            choosePhoto.launch(Intent(fallback).setType("image/*"))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, "找不到可用的相册", Toast.LENGTH_SHORT).show()
        }
    }

    private fun importPhoto(uri: Uri) = runWork {
        val source = withContext(Dispatchers.IO) {
            val output = File.createTempFile("library-source-", ".image", filesDir)
            try {
                requireNotNull(contentResolver.openInputStream(uri)).use { input ->
                    output.outputStream().use { stream ->
                        val buffer = ByteArray(64 * 1024)
                        var size = 0L
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            size += read
                            require(size <= 100L * 1024 * 1024) { "照片不能超过 100 MB" }
                            stream.write(buffer, 0, read)
                        }
                    }
                }
                output.name
            } catch (error: Exception) {
                output.delete()
                throw error
            }
        }
        openCrop(source, draft?.config, restore = false)
    }

    private fun openCrop(source: String, config: JSONObject?, restore: Boolean) {
        val square = isAodCrop(cropRole)
        cropSource = source
        cropPhoto.launch(Intent(this, PhotoCropActivity::class.java).putExtra("photo", source).apply {
            putExtra(PhotoCropActivity.SQUARE, square)
            if (restore && config != null && (!square || config.optBoolean("${cropRole}_square"))) {
                putExtra("x", config.optDouble("${cropRole}_x", .5).toFloat())
                putExtra("y", config.optDouble("${cropRole}_y", .5).toFloat())
                putExtra("zoom", config.optDouble("${cropRole}_zoom", 1.0).toFloat())
            }
        })
    }

    private fun isAodCrop(role: String) =
        role == "sail_sample" || role == "frame_photo" || role == "frame_shared"

    private fun availableCropSource(vararg names: String): String? = names.firstOrNull {
        it.matches(Regex("library-(source|crop)-[A-Za-z0-9._-]+")) && File(filesDir, it).isFile
    }

    private fun openAodCrop(role: String, source: String, config: JSONObject) {
        if (busy) return
        cropRole = role
        openCrop(source, config, config.optString("${role}_source") == source)
    }

    private suspend fun thumbnail(crop: String): String = withContext(Dispatchers.IO) {
        val image = requireNotNull(BitmapFactory.decodeFile(File(filesDir, crop).path,
            BitmapFactory.Options().apply { inSampleSize = 4 }))
        val target = File.createTempFile("library-thumb-", ".jpg", filesDir)
        try {
            target.outputStream().use { check(image.compress(Bitmap.CompressFormat.JPEG, 88, it)) }
            target.name
        } catch (error: Exception) {
            target.delete()
            throw error
        } finally { image.recycle() }
    }

    private fun update(key: String, value: Any) {
        val current = draft ?: return
        draft = current.copy(config = JSONObject(current.config.toString()).put(key, value))
    }

    @Composable
    @OptIn(ExperimentalMaterial3Api::class)
    private fun Page(windowSource: Modifier, selectedTab: MutableIntState, launcherEntry: Boolean) {
        var tab by selectedTab
        var newWallpaperToReveal by rememberSaveable { mutableStateOf<Long?>(null) }
        val tabs = rememberSaveableStateHolder()
        var showingReferences by rememberSaveable { mutableStateOf(false) }
        val referencesOpen = tab == 2 && showingReferences
        var layout by remember { mutableStateOf(LibraryLayout.fromPreference(appearance.getString("library_layout", null))) }
        var editingAodStyle by rememberSaveable { mutableStateOf<Int?>(null) }
        var editingWallpaperPosition by rememberSaveable { mutableStateOf(false) }
        var outgoingLibraryPadding by remember { mutableStateOf<PaddingValues?>(null) }
        var libraryPadding by remember { mutableStateOf<PaddingValues?>(null) }
        val layoutDirection = LocalLayoutDirection.current
        fun freezeLibraryPadding(padding: PaddingValues?) {
            outgoingLibraryPadding = padding?.let {
                PaddingValues(
                    start = it.calculateStartPadding(layoutDirection),
                    top = it.calculateTopPadding(),
                    end = it.calculateEndPadding(layoutDirection),
                    bottom = it.calculateBottomPadding(),
                )
            }
        }
        var sorting by rememberSaveable { mutableStateOf(false) }
        var selecting by rememberSaveable { mutableStateOf(false) }
        var selectedIds by remember { mutableStateOf(emptySet<Long>()) }
        var deleteSelectedVisible by rememberSaveable { mutableStateOf(false) }
        var confirmRestart by rememberSaveable { mutableStateOf(false) }
        var order by remember {
            val saved = appearance.getString("library_order_ids", "").orEmpty()
            mutableStateOf(saved.split(',').mapNotNull(String::toLongOrNull))
        }
        var themeMode by remember { mutableStateOf(ThemeMode.read(appearance)) }
        var monet by remember { mutableStateOf(appearance.getBoolean(MONET_KEY, false)) }
        var uiStyle by remember { mutableStateOf(UiStyle.read(appearance)) }
        var animationDurationPercent by remember { mutableIntStateOf(AnimationDuration.read(appearance)) }
        var hideActivation by remember { mutableStateOf(appearance.getBoolean(HIDE_ACTIVATION_KEY, false)) }
        var hideLauncherIcon by remember { mutableStateOf(appearance.getBoolean(HIDE_LAUNCHER_ICON_KEY, false)) }
        var launcherButtonEnabled by remember {
            mutableStateOf(appearance.getBoolean(LauncherSettingsProvider.WALLPAPER_BUTTON_KEY, true))
        }
        var hideLauncherIconPrompt by rememberSaveable { mutableStateOf(false) }
        val rootGranted = root == RootAuthorization.Status.GRANTED
        val canHideActivation = lsp == true && rootGranted
        val activationUnavailable = lsp == false || (root != null && !rootGranted)
        LaunchedEffect(activationUnavailable, hideActivation) {
            if (activationUnavailable && hideActivation) {
                hideActivation = false
                appearance.edit().putBoolean(HIDE_ACTIVATION_KEY, false).apply()
            }
        }
        var snapAodPosition by remember { mutableStateOf(appearance.getBoolean(AOD_SNAP_KEY, true)) }
        var deleting by remember { mutableStateOf<Draft?>(null) }
        var deleteVisible by remember { mutableStateOf(false) }
        var modeKey by rememberSaveable { mutableStateOf("aod") }
        var modeValue by rememberSaveable { mutableStateOf<Int?>(null) }
        var modeVisible by rememberSaveable { mutableStateOf(false) }
        val aodPickerVisible = rememberSaveable { mutableStateOf(false) }
        val version = remember { packageManager.getPackageInfo(packageName, 0).versionName.orEmpty() }
        val scope = rememberCoroutineScope()
        var checkingUpdate by remember { mutableStateOf(false) }
        var updateNotice by remember { mutableStateOf<UpdateNotice?>(null) }
        var updateVisible by remember { mutableStateOf(false) }
        var downloadingUpdate by remember { mutableStateOf(false) }
        var updateDownloadedBytes by remember { mutableLongStateOf(0L) }
        var updateTotalBytes by remember { mutableLongStateOf(-1L) }
        val backdrop = if (materialUi) null else rememberCouiWindowBackdrop()
        val material = if (backdrop != null && CouiDialogDefaults.isMaterialSupported()) {
            CouiDialogDefaults.material(CouiTheme.isDark)
        } else null
        val editor = draft
        val positionStyle = if (editor != null && editingWallpaperPosition) editor.config.optInt("aod", 0)
            else editingAodStyle.takeIf { tab == 1 && editor == null }
        val hideLauncherChrome = launcherEntry && tab == 0 && editor == null &&
            !sorting && !referencesOpen && positionStyle == null
        val gallery = remember(entries, active, boundHome, boundLock, failedRevision, order) {
            val byId = entries.associateBy { it.id }
            val ordered = if (order.isEmpty() && appearance.getString("library_order", null) == "Oldest") {
                entries.asReversed()
            } else (order.mapNotNull(byId::get) + entries).distinctBy { it.id }
            ordered.map { item ->
                val picture = item.config.optString("photo")
                val thumbnail = item.config.optString("thumbnail")
                val selected = item.id == active?.id
                val failed = selected && active?.revision == failedRevision
                val status = when {
                    failed -> "加载失败"
                    selected && (boundHome || boundLock) -> "使用中"
                    else -> null
                }
                val action = when {
                    failed -> "重试"
                    status != null -> null
                    boundHome || boundLock -> "应用"
                    else -> "设为系统壁纸"
                }
                GalleryEntry(item.id, item.name, picture, thumbnail, status, action)
            }
        }
        fun saveOrder(list: List<Long>) {
            order = list
            appearance.edit().putString("library_order_ids", list.joinToString(",")).apply()
        }
        fun closeSort() {
            if (selecting) {
                selecting = false
                selectedIds = emptySet()
            } else {
                sorting = false
            }
        }
        val settingsScrollBehavior = if (materialUi && editor == null && !sorting && tab == 1 && positionStyle == null) {
            TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())
        } else null
        val pageBackdrop = if (materialUi) rememberCouiBackdrop() else null
        var libraryScrolled by remember(layout, tab) { mutableStateOf(false) }
        val barTint = if (materialUi) MaterialTheme.colorScheme.surface.copy(alpha = .72f) else Color.Unspecified
        val backdropBase = uiBackground
        val drawBarSample: androidx.compose.ui.graphics.drawscope.DrawScope.(
            androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit,
        ) -> Unit = { sample ->
            // Pad beyond the viewport with opaque color before blurring the page.
            val overscan = 112.dp.toPx()
            drawRect(
                backdropBase,
                topLeft = androidx.compose.ui.geometry.Offset(-overscan, -overscan),
                size = androidx.compose.ui.geometry.Size(size.width + 2 * overscan, size.height + 2 * overscan),
            )
            sample()
        }
        fun closePositionEditor() {
            if (editor != null) editingWallpaperPosition = false else editingAodStyle = null
        }
        BackHandler(enabled = editor != null || positionStyle != null || sorting || tab != 0) {
            if (positionStyle != null) {
                closePositionEditor()
            } else if (editor != null) {
                if (!busy) draft = null
            } else if (sorting) {
                closeSort()
            } else if (referencesOpen) {
                showingReferences = false
            } else tab = 0
        }
        Scaffold(
            modifier = Modifier.fillMaxSize().then(windowSource).then(
                if (settingsScrollBehavior != null) Modifier.nestedScroll(settingsScrollBehavior.nestedScrollConnection)
                else Modifier,
            ),
            containerColor = uiBackground,
            topBar = {
                if (hideLauncherChrome) {
                    Spacer(Modifier.height(0.dp))
                } else if (positionStyle != null) {
                    TopAppBar(
                        title = { PageTitle("${modes("aod").first { it.first == positionStyle }.second}位置", compact = true) },
                        navigationIcon = {
                            ToolbarAction(onClick = ::closePositionEditor) {
                                HomeIcon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
                            }
                        },
                    )
                } else if (editor == null && sorting) {
                    TopAppBar(
                        title = { PageTitle(if (selecting) "已选 ${selectedIds.size} 张" else "壁纸排序", compact = true) },
                        navigationIcon = {
                            ToolbarAction(onClick = ::closeSort, enabled = !busy) {
                                HomeIcon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
                            }
                        },
                        actions = {
                            if (selecting) {
                                val allSelected = selectedIds.size == gallery.size
                                ToolbarAction(enabled = !busy && gallery.isNotEmpty(), onClick = {
                                    selectedIds = if (selectedIds.size == gallery.size) emptySet()
                                    else gallery.mapTo(mutableSetOf()) { it.id }
                                }) {
                                    if (allSelected) {
                                        HomeIcon(Icons.Filled.Close, "取消全选")
                                    } else {
                                        Image(
                                            painter = painterResource(R.drawable.ic_select_all_double_check),
                                            contentDescription = "全选",
                                            modifier = Modifier.size(22.dp),
                                            colorFilter = ColorFilter.tint(if (materialUi) MaterialTheme.colorScheme.onSurface else CouiTheme.colorScheme.onSurface),
                                        )
                                    }
                                }
                                ToolbarAction(onClick = { deleteSelectedVisible = true }, enabled = !busy && selectedIds.isNotEmpty()) {
                                    HomeIcon(Icons.Filled.Delete, "删除", if (materialUi) MaterialTheme.colorScheme.error else Color(0xFFE3674F))
                                }
                            } else {
                                ToolbarAction(onClick = { selecting = true }, enabled = !busy && gallery.isNotEmpty(), text = true) {
                                    Text(text = "编辑", kind = CouiTextKind.ItemValue)
                                }
                            }
                        },
                    )
                } else if (editor == null && referencesOpen) {
                    ReferencesTopBar(onBack = { showingReferences = false })
                } else if (pageBackdrop != null && editor == null && tab == 0) {
                    val shade = if (LocalAppDarkMode.current) .16f else .05f
                    val frost = if (libraryScrolled) Modifier.drawCouiBackdrop(
                        pageBackdrop,
                        shape = { androidx.compose.ui.graphics.RectangleShape },
                        effects = { blur(56.dp.toPx()); this.padding = 112.dp.toPx() },
                        onDrawBackdrop = drawBarSample,
                        onDrawSurface = { drawRect(barTint); drawRect(Color.Black.copy(alpha = shade)) },
                    ) else Modifier
                    Column(Modifier.fillMaxWidth().then(frost).statusBarsPadding()) {
                        LibraryHeader(canHideActivation && hideActivation,
                            onSort = { freezeLibraryPadding(libraryPadding); sorting = true },
                            onRestart = { confirmRestart = true })
                    }
                } else if (settingsScrollBehavior != null) {
                    MaterialSettingsHeader(settingsScrollBehavior)
                } else if (editor == null && tab == 0) {
                    TopAppBarSurface(
                        Modifier.fillMaxWidth(),
                        gradientColor = Color.Transparent,
                    ) {
                        val shade = if (CouiTheme.isDark) .18f else .065f
                        Column(Modifier.background(
                            Brush.verticalGradient(0f to Color.Black.copy(alpha = shade), 1f to Color.Transparent),
                        ).windowInsetsPadding(CouiTopAppBarDefaults.windowInsets)) {
                            LibraryHeader(
                                canHideActivation && hideActivation,
                                onSort = {
                                    freezeLibraryPadding(libraryPadding)
                                    sorting = true
                                },
                                onRestart = { confirmRestart = true },
                            )
                        }
                    }
                } else if (editor == null && tab == 1) {
                    TopAppBarSurface(Modifier.fillMaxWidth()) {
                        Column(Modifier.windowInsetsPadding(CouiTopAppBarDefaults.windowInsets)) {
                            PageTitle(
                                title = "设置",
                                modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 12.dp),
                            )
                        }
                    }
                } else if (editor != null) {
                    TopAppBar(
                        title = { PageTitle("编辑壁纸", compact = true) },
                        navigationIcon = {
                            ToolbarAction(onClick = { draft = null }, enabled = !busy) {
                                HomeIcon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
                            }
                        },
                        actions = {
                            LibraryHeaderAction(Icons.Filled.PlayArrow, "全屏预览", enabled = !busy) {
                                startActivity(WallpaperPreviewActivity.intent(this@HomeActivity, editor.config))
                            }
                            ToolbarAction(
                                enabled = editor.name.isNotBlank() && !busy, text = true,
                                onClick = {
                                    runWork {
                                        val savedId = withContext(Dispatchers.IO) { store.save(editor.id, editor.name, editor.config) }
                                        if (editor.id == 0L) newWallpaperToReveal = savedId
                                        draft = null
                                        refresh()
                                    }
                                },
                            ) { Text(text = "保存", kind = CouiTextKind.ItemValue) }
                        },
                    )
                }
            },
            floatingActionButton = {
                if (materialUi && editor == null && !sorting && tab == 0 && !hideLauncherChrome) {
                    MaterialAddButton { pickPhoto("photo") }
                }
            },
            bottomBar = {
                if (hideLauncherChrome) {
                    Box(
                        Modifier.fillMaxWidth()
                            .windowInsetsPadding(WindowInsets.navigationBars)
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        LauncherAddButton { pickPhoto("photo") }
                    }
                } else if (editor == null && !sorting && !referencesOpen) HomeNavigation(
                    selected = tab,
                    showAdd = tab == 0,
                    onAdd = { pickPhoto("photo") },
                    materialBackdrop = pageBackdrop?.let { backdrop ->
                        Modifier.drawCouiBackdrop(
                            backdrop,
                            shape = { androidx.compose.ui.graphics.RectangleShape },
                            effects = { blur(56.dp.toPx()); this.padding = 112.dp.toPx() },
                            onDrawBackdrop = drawBarSample,
                            onDrawSurface = { drawRect(barTint) },
                        )
                    },
                    onSelection = {
                        if (tab != it) editingAodStyle = null
                        tab = it
                    },
                )
            },
        ) { padding ->
            val destination = WallpaperScreen(editor, sorting)
            if (destination.isHome && tab == 0) SideEffect { libraryPadding = padding }
            AnimatedContent(
                targetState = destination,
                modifier = Modifier.fillMaxSize().then(
                    if (pageBackdrop != null && destination.isHome) {
                        Modifier.couiBackdrop(pageBackdrop).background(uiBackground)
                    } else Modifier,
                ),
                contentKey = { it.editor?.id ?: it.sorting },
                transitionSpec = {
                    val duration = 280
                    val entering = initialState.isHome && !targetState.isHome
                    val exiting = !initialState.isHome && targetState.isHome
                    if (entering || exiting) {
                        val enter = fadeIn(tween(duration)) +
                            slideInHorizontally(tween(duration, easing = FastOutSlowInEasing)) { width ->
                                if (entering) width / 4 else -width / 10
                            }
                        val exit = fadeOut(tween(200)) +
                            slideOutHorizontally(tween(duration, easing = FastOutSlowInEasing)) { width ->
                                if (entering) -width / 10 else width / 4
                            }
                        (enter togetherWith exit).using(SizeTransform(clip = false))
                    } else (EnterTransition.None togetherWith ExitTransition.None).using(SizeTransform(clip = false))
                },
                label = "wallpaper screen",
            ) { displayed ->
            val screen = displayed.editor
            if (screen != null) {
                if (editingWallpaperPosition && positionStyle != null) {
                    val style = positionStyle
                    key(screen.id, style) {
                        AodPositionEditor(
                            padding, style,
                            SceneOptions.positionX(screen.config, style, active?.positionX(style) ?: 0f),
                            SceneOptions.positionY(screen.config, style, active?.positionY(style) ?: 0f),
                            screen.config, foreground, false, snapAodPosition,
                            onSnapChange = {
                                snapAodPosition = it
                                appearance.edit().putBoolean(AOD_SNAP_KEY, it).apply()
                            },
                            onSave = { x, y -> updateWallpaperPosition(style, true, x, y) },
                        )
                    }
                } else {
                val apply = if (screen.id == 0L) null else gallery.firstOrNull { it.id == screen.id }?.action
                Editor(
                    padding, screen, apply, gallery.firstOrNull { it.id == screen.id },
                    applyBelowPreview = layout != LibraryLayout.Flow,
                    onApply = {
                        runWork {
                            withContext(Dispatchers.IO) { store.save(screen.id, screen.name, screen.config) }
                            draft = null
                            refresh()
                            applyWallpaper(screen.id)
                        }
                    },
                    onDelete = {
                        deleting = screen
                        deleteVisible = true
                    },
                    onChooseMode = { key, value ->
                        modeKey = key
                        modeValue = value
                        if (key == "aod") aodPickerVisible.value = true else modeVisible = true
                    },
                    onEditPosition = { editingWallpaperPosition = true },
                )
                }
            } else if (displayed.sorting) {
                WallpaperOrderPage(
                    padding, gallery, selecting, selectedIds, enabled = !busy,
                    onToggle = { id -> selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id },
                    onMove = { from, to ->
                        val ids = gallery.map { it.id }.toMutableList()
                        val oldIndex = ids.indexOf(from)
                        val newIndex = ids.indexOf(to)
                        if (oldIndex >= 0 && newIndex >= 0 && oldIndex != newIndex) {
                            ids.removeAt(oldIndex)
                            ids.add(newIndex, from)
                            saveOrder(ids)
                        }
                    },
                )
            } else tabs.SaveableStateProvider(if (referencesOpen) "references" else tab) {
                when (tab) {
                    0 -> key(layout) {
                        val galleryPadding = if (hideLauncherChrome) PaddingValues(
                            start = padding.calculateStartPadding(layoutDirection),
                            top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding(),
                            end = padding.calculateEndPadding(layoutDirection),
                            bottom = padding.calculateBottomPadding(),
                        ) else padding
                        WallpaperGallery(
                            layout, if (destination.isHome) galleryPadding else outgoingLibraryPadding ?: galleryPadding,
                            gallery, active?.id, busy || pendingPicker != 0L,
                            onApply = { applyEntry(it) },
                            onScrolledChange = { libraryScrolled = it },
                            revealId = newWallpaperToReveal.takeIf { destination.isHome },
                            onRevealed = { id -> if (newWallpaperToReveal == id) newWallpaperToReveal = null },
                            showEmptyPrompt = !launcherEntry,
                            onEdit = { id ->
                                if (!busy) entries.firstOrNull { it.id == id }?.let {
                                    freezeLibraryPadding(padding)
                                    draft = Draft(it.id, it.name, JSONObject(it.config.toString()))
                                }
                            },
                        )
                    }
                    1 -> if (positionStyle != null) {
                        key(positionStyle) { AodPositionEditor(
                            padding = padding,
                            style = positionStyle,
                            initialX = active?.positionX(positionStyle) ?: 0f,
                            initialY = active?.positionY(positionStyle) ?: 0f,
                            wallpaper = active?.takeIf { it.id != 0L }?.config,
                            running = foreground,
                            saving = busy,
                            snap = snapAodPosition,
                            onSnapChange = {
                                snapAodPosition = it
                                appearance.edit().putBoolean(AOD_SNAP_KEY, it).apply()
                            },
                            onSave = { x, y ->
                                runWork {
                                    withContext(Dispatchers.IO) { store.setAodPosition(positionStyle, x, y) }
                                    refresh()
                                }
                            },
                        ) }
                    } else SettingsPage(
                        padding, layout, themeMode, uiStyle, monet, animationDurationPercent,
                        hideActivation = canHideActivation && hideActivation,
                        canHideActivation = canHideActivation,
                        hideLauncherIcon = hideLauncherIcon,
                        launcherButtonEnabled = launcherButtonEnabled,
                        onChooseLayout = {
                            layout = it
                            appearance.edit().putString("library_layout", it.name).apply()
                        },
                        onChooseTheme = {
                            themeMode = it
                            appearance.edit().putString(ThemeMode.KEY, it.name).apply()
                            it.applyToLaunchWindow(this@HomeActivity)
                        },
                        onChooseUiStyle = {
                            uiStyle = it
                            appearance.edit().putString(UiStyle.KEY, it.name).apply()
                        },
                        onMonetChange = {
                            monet = it
                            appearance.edit().putBoolean(MONET_KEY, it).apply()
                        },
                        onAnimationDurationChange = {
                            if (it != animationDurationPercent) {
                                animationDurationPercent = it
                                appearance.edit().putInt(AnimationDuration.PREFERENCE_KEY, it).apply()
                            }
                        },
                        onHideActivationChange = {
                            if (canHideActivation) {
                                hideActivation = it
                                appearance.edit().putBoolean(HIDE_ACTIVATION_KEY, it).apply()
                            }
                        },
                        onHideLauncherIconChange = { requested ->
                            if (requested && !appearance.getBoolean(HIDE_LAUNCHER_ICON_PROMPTED_KEY, false)) {
                                hideLauncherIconPrompt = true
                            } else {
                                try {
                                    setLauncherIconHidden(requested)
                                    hideLauncherIcon = requested
                                } catch (error: Exception) {
                                    showError(error)
                                }
                            }
                        },
                        onLauncherButtonChange = {
                            launcherButtonEnabled = it
                            appearance.edit().putBoolean(LauncherSettingsProvider.WALLPAPER_BUTTON_KEY, it).apply()
                            contentResolver.notifyChange(LauncherSettingsProvider.URI, null)
                        },
                        onEditAodPosition = { editingAodStyle = it },
                    )
                    2 -> if (referencesOpen) {
                        ReferencesPage(padding, onOpen = ::openLink)
                    } else AboutPage(
                        padding, version, checkingUpdate, onOpen = ::openLink,
                        onOpenBilibili = ::openBilibiliProfile,
                        onOpenProject = ::openProjectInBrowser,
                        onOpenReferences = { showingReferences = true },
                        onCheck = {
                            if (!checkingUpdate) {
                                checkingUpdate = true
                                scope.launch {
                                    try {
                                        updateNotice = checkForUpdates(version)
                                        updateVisible = true
                                    } finally {
                                        checkingUpdate = false
                                    }
                                }
                            }
                        },
                    )
                }
            }
            }
        }
        Dialog(
            visible = hideLauncherIconPrompt,
            onDismissRequest = { hideLauncherIconPrompt = false },
            title = "隐藏桌面图标",
            message = "请确保已经在LSPosed设置中关闭了“强制显示桌面图标”",
            backdrop = backdrop, material = material,
            confirmAction = CouiDialogAction("隐藏图标", {
                hideLauncherIconPrompt = false
                try {
                    setLauncherIconHidden(true)
                    appearance.edit().putBoolean(HIDE_LAUNCHER_ICON_PROMPTED_KEY, true).apply()
                    hideLauncherIcon = true
                } catch (error: Exception) {
                    showError(error)
                }
            }),
            dismissAction = CouiDialogAction("取消", { hideLauncherIconPrompt = false }),
        )
        Dialog(
            visible = deleteVisible, onDismissRequest = { deleteVisible = false },
            title = deleting?.let { "删除「${it.name}」？" } ?: "删除壁纸",
            backdrop = backdrop, material = material,
            neutralAction = CouiDialogAction("删除", {
                deleteVisible = false
                deleting?.let { target ->
                    runWork {
                        withContext(Dispatchers.IO) { store.delete(target.id) }
                        draft = null
                        refresh()
                    }
                }
            }),
            confirmAction = CouiDialogAction("取消", { deleteVisible = false }),
        )
        Dialog(
            visible = deleteSelectedVisible && selectedIds.isNotEmpty(), onDismissRequest = { deleteSelectedVisible = false },
            title = "删除选中的 ${selectedIds.size} 张壁纸？",
            message = if (gallery.any { it.inUse && it.id in selectedIds }) "删除当前壁纸后，将应用列表中第一张保留的壁纸。" else null,
            backdrop = backdrop, material = material,
            neutralAction = CouiDialogAction("删除", {
                deleteSelectedVisible = false
                val targets = selectedIds
                runWork {
                    refreshBinding()
                    val bound = boundHome || boundLock
                    val ids = gallery.map { it.id }
                    if (bound && ids.all { it in targets }) throw IOException("当前系统正在使用 ColorAlive，请至少保留一张壁纸")
                    withContext(Dispatchers.IO) { store.deleteSelected(targets, ids, bound) }
                    saveOrder(ids.filterNot(targets::contains))
                    selectedIds = emptySet()
                    selecting = false
                    refresh()
                }
            }),
            confirmAction = CouiDialogAction("取消", { deleteSelectedVisible = false }),
        )
        Dialog(
            visible = confirmRestart,
            onDismissRequest = { confirmRestart = false },
            title = "重启 LSP 作用域",
            message = "重启系统界面需要 Root，屏幕会短暂闪烁\n变更系统框架作用域需重启手机",
            backdrop = backdrop, material = material,
            confirmAction = CouiDialogAction("重启系统界面", {
                confirmRestart = false
                restartScope()
            }, enabled = root == RootAuthorization.Status.GRANTED),
            dismissAction = CouiDialogAction("关闭", { confirmRestart = false }),
        )
        SingleChoiceDialog(
            visible = modeVisible, title = modeTitle(modeKey),
            items = remember(modeKey) { modes(modeKey).map { (value, label) -> CouiSingleChoiceItem(value, label) } },
            selectedValue = modeValue, onDismissRequest = { modeVisible = false },
            onItemSelected = { modeValue = it; update(modeKey, it); modeVisible = false },
        )
        AodEffectPicker(aodPickerVisible, modeValue, editor?.config, active, foreground) {
            modeValue = it
            update("aod", it)
            aodPickerVisible.value = false
        }
        val notice = updateNotice
        val releaseUrl = notice?.url
        val downloadableRelease = notice?.release?.takeIf { it.apkUrl != null }
        Dialog(
            visible = updateVisible && tab == 2,
            onDismissRequest = { if (!downloadingUpdate) updateVisible = false },
            title = notice?.title ?: "检查更新",
            message = if (downloadingUpdate) "正在下载并准备安装，请稍候…" else notice?.message,
            backdrop = backdrop,
            material = material,
            confirmAction = CouiDialogAction(
                when {
                    downloadingUpdate -> "下载中"
                    downloadableRelease != null -> if (notice.title == "下载失败") "重新下载" else "立即更新"
                    releaseUrl != null -> "手动更新"
                    else -> "确定"
                },
                {
                    val release = downloadableRelease
                    if (release != null) {
                        downloadingUpdate = true
                        updateDownloadedBytes = 0L
                        updateTotalBytes = -1L
                        scope.launch {
                            try {
                                downloadUpdate(release) { downloaded, total ->
                                    runOnUiThread {
                                        updateDownloadedBytes = downloaded
                                        updateTotalBytes = total
                                    }
                                }
                                updateVisible = false
                            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                                throw cancelled
                            } catch (error: Exception) {
                                android.util.Log.w("OpenAlive", "Update download failed", error)
                                updateNotice = UpdateNotice(
                                    title = "下载失败",
                                    message = if (error is ProjectUpdates.InvalidDownload) {
                                        "安装包校验失败，请重新下载，或到 GitHub 手动更新。"
                                    } else {
                                        "未能下载安装包，请检查网络或代理后重试，也可到 GitHub 手动更新。"
                                    },
                                    url = release.url,
                                    release = release,
                                )
                            } finally {
                                downloadingUpdate = false
                            }
                        }
                    } else {
                        updateVisible = false
                        if (releaseUrl != null) openLink(releaseUrl)
                    }
                },
                enabled = !downloadingUpdate,
            ),
            dismissAction = when {
                downloadingUpdate -> null
                downloadableRelease != null -> CouiDialogAction(
                    "手动更新",
                    {
                        updateVisible = false
                        if (releaseUrl != null) openLink(releaseUrl)
                    },
                )
                releaseUrl != null -> CouiDialogAction("关闭", { updateVisible = false })
                else -> null
            },
            content = {
                if (downloadableRelease != null) {
                    UpdateDialogDetails(
                        downloading = downloadingUpdate,
                        downloadedBytes = updateDownloadedBytes,
                        totalBytes = updateTotalBytes,
                    )
                }
            },
        )
    }

    @Composable
    private fun LibraryHeader(hideActivation: Boolean, onSort: () -> Unit, onRestart: () -> Unit) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 5.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                PageTitle("ColorAlive", Modifier.weight(1f))
                if (materialUi) {
                    ToolbarAction(onClick = onSort) {
                        androidx.compose.material3.Icon(painterResource(R.drawable.ic_material_sort), "壁纸排序")
                    }
                } else LibraryHeaderAction(CouiIcons.Outlined.ListFilter, "壁纸排序", onClick = onSort)
                LibraryHeaderAction(Icons.Filled.Refresh, "重启 LSP 作用域", !restartingScope, onClick = onRestart)
            }
            val bindingStatus = if ((active?.id ?: 0) != 0L && !boundLock) {
                if (boundHome) "仅桌面已绑定" else "系统未绑定"
            } else null
            if (!hideActivation || bindingStatus != null) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (!hideActivation) {
                        val lspLabel = when (lsp) {
                            true -> "LSP 已激活"
                            false -> "LSP 未激活"
                            null -> "LSP 检测中"
                        }
                        ActivationStatus(lspLabel, lsp == true)
                        ActivationStatus("ROOT ${root?.text?.removePrefix("Root ") ?: "检测中"}", root == RootAuthorization.Status.GRANTED)
                    }
                    bindingStatus?.let { Label(it) }
                }
            }
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun LibraryHeaderAction(
        icon: androidx.compose.ui.graphics.vector.ImageVector,
        label: String,
        enabled: Boolean = true,
        tint: Color = if (materialUi) MaterialTheme.colorScheme.onSurface else CouiTheme.colorScheme.onSurface,
        onClick: () -> Unit,
    ) {
        TooltipBox(
            positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
            tooltip = { PlainTooltip { Text(text = label, kind = CouiTextKind.ItemSummary) } },
            state = rememberTooltipState(),
        ) {
            ToolbarAction(onClick = onClick, enabled = enabled) {
                HomeIcon(icon, label, tint.copy(alpha = if (enabled) 1f else .38f))
            }
        }
    }

    @Composable
    private fun ActivationStatus(label: String, activated: Boolean) {
        val color = if (materialUi) MaterialTheme.colorScheme.onSurface else if (CouiTheme.isDark) Color.White else Color.Black
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            if (materialUi) {
                androidx.compose.material3.Icon(
                    if (activated) Icons.Filled.CheckCircle else Icons.Outlined.Warning,
                    null, Modifier.size(16.dp),
                    tint = if (!activated) MaterialTheme.colorScheme.error
                    else if (LocalAppDarkMode.current) MaterialTheme.colorScheme.primary
                    else androidx.compose.ui.graphics.lerp(MaterialTheme.colorScheme.primary, Color.Black, .16f),
                )
            } else Image(
                painter = painterResource(if (activated) R.drawable.ic_status_circle_check else R.drawable.ic_status_circle_x),
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                colorFilter = ColorFilter.tint(when {
                    !activated -> Color(0xFFE3674F)
                    LocalAppDarkMode.current -> Color(0xFF91E678)
                    else -> Color(0xFF448A36)
                }),
            )
            Text(text = label, kind = CouiTextKind.ItemSummary, color = color)
        }
    }

    @Composable
    private fun SettingsPage(
        padding: PaddingValues,
        layout: LibraryLayout,
        themeMode: ThemeMode,
        uiStyle: UiStyle,
        monet: Boolean,
        animationDurationPercent: Int,
        hideActivation: Boolean,
        canHideActivation: Boolean,
        hideLauncherIcon: Boolean,
        launcherButtonEnabled: Boolean,
        onChooseLayout: (LibraryLayout) -> Unit,
        onChooseTheme: (ThemeMode) -> Unit,
        onChooseUiStyle: (UiStyle) -> Unit,
        onMonetChange: (Boolean) -> Unit,
        onAnimationDurationChange: (Int) -> Unit,
        onHideActivationChange: (Boolean) -> Unit,
        onHideLauncherIconChange: (Boolean) -> Unit,
        onLauncherButtonChange: (Boolean) -> Unit,
        onEditAodPosition: (Int) -> Unit,
    ) {
        val scroll = rememberScrollState()
        val modifier = if (materialUi) Modifier.fillMaxSize()
            .padding(top = padding.calculateTopPadding()).consumeWindowInsets(padding)
            .styleScroll(scroll).padding(bottom = padding.calculateBottomPadding() + 20.dp) else pageScroll(padding)
        Column(modifier) {
            Group(title = "桌面") {
                SettingsMenuRow("主页显示模式", LibraryLayout.entries, layout, LibraryLayout::label, onChooseLayout,
                    first = true)
                Divider()
                Item(
                    modifier = if (materialUi) Modifier else Modifier.defaultMinSize(minHeight = CouiPageDefaults.rowMinHeight + 2.dp),
                    contentPadding = PaddingValues(start = CouiPageDefaults.rowPadding, end = CouiPageDefaults.rowPadding,
                        top = 2.dp, bottom = 4.dp),
                    title = {
                        val tint = if (materialUi) {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = if (canHideActivation) 1f else .38f)
                        } else {
                            val colors = CouiPageDefaults.themeColors()
                            if (canHideActivation) colors.title else colors.disabled
                        }
                        Text(text = "主页隐藏激活状态", kind = CouiTextKind.ItemTitle, color = tint)
                    },
                    trailing = {
                        Switch(
                            checked = hideActivation,
                            enabled = canHideActivation,
                            onCheckedChange = onHideActivationChange,
                            modifier = Modifier.semantics { contentDescription = "主页隐藏激活状态" },
                        )
                    },
                )
                Divider()
                Item(
                    modifier = Modifier.defaultMinSize(minHeight = CouiPageDefaults.rowMinHeight + 2.dp),
                    contentPadding = PaddingValues(
                        start = CouiPageDefaults.rowPadding,
                        end = CouiPageDefaults.rowPadding,
                        top = 6.dp,
                        bottom = 8.dp,
                    ),
                    materialContentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    last = true,
                    summary = {
                        Text(
                            text = "请先在 LSPosed 中关闭「强制显示桌面图标」",
                            kind = CouiTextKind.ItemSummary,
                            color = if (materialUi) MaterialTheme.colorScheme.onSurfaceVariant
                                else CouiPageDefaults.themeColors().summary,
                        )
                    },
                    title = { Text(text = "隐藏桌面图标", kind = CouiTextKind.ItemTitle) },
                    trailing = {
                        Switch(
                            checked = hideLauncherIcon,
                            onCheckedChange = onHideLauncherIconChange,
                            modifier = Modifier.semantics { contentDescription = "隐藏桌面图标" },
                        )
                    },
                )
            }
            Group(title = "外观") {
                SettingsMenuRow("主题模式", ThemeMode.entries, themeMode, ThemeMode::label, onChooseTheme,
                    first = true)
                Divider()
                SettingsMenuRow("界面风格", UiStyle.entries, uiStyle, UiStyle::label, onChooseUiStyle)
                Divider()
                Item(
                    contentPadding = PaddingValues(horizontal = CouiPageDefaults.rowPadding, vertical = 2.dp),
                    last = true,
                    title = { Text(text = "莫奈取色", kind = CouiTextKind.ItemTitle) },
                    trailing = { Switch(checked = monet, onCheckedChange = onMonetChange) },
                )
            }
            Group(title = "壁纸动画", footer = "100% 为原始时长") {
                val label = "过渡时长"
                val range = AnimationDuration.MIN_PERCENT.toFloat()..AnimationDuration.MAX_PERCENT.toFloat()
                val steps = (AnimationDuration.MAX_PERCENT - AnimationDuration.MIN_PERCENT) / 10 - 1
                val sliderState = remember(animationDurationPercent) {
                    SliderState(value = animationDurationPercent.toFloat(), steps = steps, trackRange = range)
                }
                val onChange: (Float) -> Unit = { sliderState.value = it }
                val onFinish: () -> Unit = { onAnimationDurationChange(sliderState.value.roundToInt()) }
                Item(
                    contentPadding = PaddingValues(horizontal = CouiPageDefaults.rowPadding, vertical = 6.dp),
                    first = true,
                    last = true,
                    title = {
                        Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(text = label, kind = CouiTextKind.ItemTitle)
                                Text(text = "${sliderState.value.roundToInt()}%", kind = CouiTextKind.ItemValue)
                            }
                            val slider = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                .semantics { contentDescription = label }
                            if (materialUi) MaterialSlider(
                                state = sliderState,
                                onValueChange = onChange,
                                modifier = slider,
                                onValueChangeFinished = onFinish,
                            ) else CouiSlider(
                                modifier = slider,
                                value = sliderState.value,
                                onValueChange = onChange,
                                valueRange = range,
                                steps = steps,
                                showTickMarks = false,
                                onValueChangeFinished = onFinish,
                            )
                        }
                    },
                )
            }
            Group(title = "息屏位置", footer = "使用AOD息屏模式以获取最佳效果") {
                val styles = modes("aod").filter { AodPosition.adjustable(it.first) }
                styles.forEachIndexed { index, (style, title) ->
                    if (index > 0) Divider()
                    val x = active?.positionX(style) ?: 0f
                    val y = active?.positionY(style) ?: 0f
                    EditorRow(title, first = index == 0, last = index == styles.lastIndex, compact = true,
                        onClick = { onEditAodPosition(style) }, trailing = {
                            ValueChevron(if (x == 0f && y == 0f) "默认" else "${Math.round(x * 100)}%, ${Math.round(y * 100)}%")
                        })
                }
            }
        }
    }

    @Composable
    private fun <T> SettingsMenuRow(
        title: String,
        choices: List<T>,
        selected: T,
        label: (T) -> String,
        onSelect: (T) -> Unit,
        first: Boolean = false,
    ) {
        var expanded by remember { mutableStateOf(false) }
        if (materialUi) {
            Item(
                title = { androidx.compose.material3.Text(title, style = MaterialTheme.typography.bodyLarge) },
                first = first,
                trailing = {
                    MaterialChoiceButton(label(selected), choices, selected, label, onSelect)
                },
            )
            return
        }
        val source = remember { MutableInteractionSource() }
        val valueColor = CouiTheme.colorScheme.onSurfaceVariant
        val horizontal = CouiPageDefaults.rowPadding
        Box(Modifier.fillMaxWidth()) {
            Item(
                modifier = (if (first) Modifier.defaultMinSize(minHeight = CouiPageDefaults.rowMinHeight + 2.dp) else Modifier)
                    .fillMaxWidth()
                    .couiButtonFeedback(interactionSource = source, list = true, hoverLocked = expanded)
                    .clickable(source, indication = null, role = Role.Button) { expanded = true },
                contentPadding = if (first) PaddingValues(start = horizontal, top = 6.dp, end = horizontal, bottom = 4.dp)
                    else PaddingValues(horizontal = horizontal, vertical = CouiPageDefaults.contentPadding),
                title = { Text(text = title, kind = CouiTextKind.ItemTitle) },
                trailing = {
                    Row(Modifier.padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(text = label(selected), kind = CouiTextKind.ItemValue, color = valueColor)
                        HomeIcon(CouiIcons.Outlined.Popup, null, valueColor)
                    }
                },
            )
            Box(Modifier.align(Alignment.CenterEnd).padding(end = 4.dp)) {
                Menu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false },
                    items = choices.map { CouiMenuItem(it, label(it), selected = it == selected) },
                    showSelectionCheckmark = true,
                    onItemClick = { item ->
                        expanded = false
                        onSelect(item.value)
                    },
                )
            }
        }
    }

    @Composable
    private fun AodPositionEditor(
        padding: PaddingValues,
        style: Int,
        initialX: Float,
        initialY: Float,
        wallpaper: JSONObject?,
        running: Boolean,
        saving: Boolean,
        snap: Boolean,
        onSnapChange: (Boolean) -> Unit,
        onSave: (Float, Float) -> Unit,
    ) {
        var position by remember { mutableStateOf(Offset(initialX, initialY)) }
        LaunchedEffect(initialX, initialY, saving) {
            if (!saving) position = Offset(initialX, initialY)
        }
        val anchorY = AodPosition.DEFAULT_ANCHOR_Y
        val config = remember(wallpaper?.toString(), style) {
            (wallpaper?.let { JSONObject(it.toString()) }
                ?: JSONObject().put("photo", POSITION_PREVIEW_WALLPAPER)).apply {
                put("aod", style)
                put(SceneOptions.SAIL_OFFSET_OVERRIDE, false)
                remove(SceneOptions.AOD_POSITIONS)
            }
        }
        val options = remember(config) { SceneOptions(config, anchorY, 0f, 0f, anchorY) }
        val screenHeight = LocalConfiguration.current.screenHeightDp.dp
        val previewHeight = (screenHeight * .52f).coerceIn(250.dp, 560.dp)
        val previewWidth = previewHeight * AOD_PREVIEW_ASPECT_RATIO
        val label = rememberUpdatedState(onSave)
        var dragging by remember { mutableStateOf(false) }
        var snappingX by remember { mutableStateOf(false) }
        val previewShape = if (materialUi) MaterialTheme.shapes.extraLarge else RoundedCornerShape(28.dp)
        Column(
            Modifier.fillMaxSize().styleScroll(rememberScrollState())
                .padding(padding).padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier.width(previewWidth).height(previewHeight)
                    .clip(previewShape)
                    .background(Color.Black)
                    .then(if (materialUi) Modifier else Modifier.border(1.dp, Color.White.copy(alpha = .16f), previewShape))
                    .pointerInput(snap, saving) {
                        if (saving) return@pointerInput
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            down.consume()
                            val start = position
                            var raw = start
                            var next = start
                            var previous = down.position
                            snappingX = snap && raw.x == 0f
                            try {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    change.consume()
                                    if (!change.pressed) {
                                        if (next != start) label.value(next.x, next.y)
                                        break
                                    }
                                    val amount = change.position - previous
                                    previous = change.position
                                    if (amount == Offset.Zero) continue
                                    dragging = true
                                    raw = Offset(
                                        AodPosition.clampX(raw.x + amount.x / size.width),
                                        AodPosition.clampOffsetY(style, raw.y + amount.y / size.height),
                                    )
                                    snappingX = snap && abs(raw.x) * size.width <= (if (snappingX) 9.dp else 5.dp).toPx()
                                    next = Offset(if (snappingX) 0f else raw.x, raw.y)
                                    position = next
                                }
                            } finally {
                                dragging = false
                                snappingX = false
                            }
                        }
                    }
                    .semantics { contentDescription = "息屏位置预览，可拖动调整" },
            ) {
                val previewModifier = Modifier.fillMaxSize().graphicsLayer {
                    translationX = position.x * size.width
                    translationY = -AodPosition.resolveY(anchorY, position.y) * size.height
                }
                AndroidView(
                    factory = { LibraryPreview(it, 0) },
                    modifier = previewModifier,
                    onRelease = { it.stop() },
                    update = { it.bind(options, running) },
                )
                if (snap) {
                    val accent = if (materialUi) MaterialTheme.colorScheme.primary else CouiTheme.colorScheme.checkboxAccent
                    androidx.compose.foundation.Canvas(Modifier.matchParentSize()) {
                        if (dragging) {
                            val guide = if (snappingX) accent else Color.White.copy(alpha = .4f)
                            drawLine(guide, Offset(center.x, 0f), Offset(center.x, size.height), 1.dp.toPx())
                        }
                    }
                }
            }
            AodPositionValue { position }
            Group {
                EditorRow("居中吸附", first = true, compact = true, trailing = {
                    Switch(checked = snap, onCheckedChange = onSnapChange)
                })
                Divider()
                EditorRow("恢复默认位置", last = true, compact = true,
                    onClick = {
                        position = Offset.Zero
                        onSave(0f, 0f)
                    },
                    trailing = { ValueChevron() },
                )
            }
        }
    }

    @Composable
    private fun AodPositionValue(position: () -> Offset) {
        val (x, y) = position()
        Text(
            text = "横向 ${Math.round(x * 100)}%    纵向 ${Math.round(y * 100)}%",
            kind = CouiTextKind.ItemValue,
            color = uiSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        )
    }

    @Composable
    private fun pageScroll(padding: PaddingValues, bounce: Boolean = false): Modifier {
        val state = rememberScrollState()
        val viewport = Modifier.fillMaxSize()
        val scrolling = if (bounce) viewport.couiVerticalScroll(state) else viewport.styleScroll(state)
        return scrolling.padding(padding).consumeWindowInsets(padding).padding(bottom = 20.dp)
    }

    @Composable
    private fun Editor(
        padding: PaddingValues,
        editor: Draft,
        apply: String?,
        entry: GalleryEntry?,
        applyBelowPreview: Boolean,
        onApply: () -> Unit,
        onDelete: () -> Unit,
        onChooseMode: (String, Int) -> Unit,
        onEditPosition: () -> Unit,
    ) {
        val positionSettings = active
        val options = remember(editor.config, positionSettings) { positionSettings?.optionsFor(editor.config) ?: SceneOptions(editor.config) }
        val canApply = editor.name.isNotBlank() && !busy && pendingPicker == 0L
        Column(pageScroll(padding, bounce = true)) {
            PreviewRow(options, foreground, onChooseMode)
            if (applyBelowPreview && apply != null && entry != null) {
                WaterfallEditorApplyButton(
                    text = apply,
                    entry = entry.copy(picture = options.photo, thumbnail = editor.config.optString("thumbnail", entry.thumbnail)),
                    enabled = canApply,
                    onClick = onApply,
                )
            }
            run {
                Group(title = "照片") {
                    val lockSource = editor.config.optString("photo_source")
                    val homeSource = editor.config.optString("home_photo_source")
                    EditorRow("锁屏照片", first = true, onClick = { pickPhoto("photo") }, trailing = { ValueChevron() })
                    Divider()
                    EditorRow("桌面照片", onClick = { pickPhoto("home_photo") }, trailing = { ValueChevron() })
                    if (homeSource.isNotEmpty()) {
                        Divider()
                        EditorRow("重新裁切桌面照片", onClick = {
                            cropRole = "home_photo"
                            openCrop(homeSource, editor.config, true)
                        }, trailing = { ValueChevron() })
                    }
                    Divider()
                    EditorRow("桌面跟随锁屏", last = lockSource.isEmpty(), trailing = {
                        Switch(checked = options.followLock, onCheckedChange = { update("home_follow_lock", it) })
                    })
                    if (lockSource.isNotEmpty()) {
                        Divider()
                        EditorRow("重新裁切", last = true, onClick = {
                            cropRole = "photo"
                            openCrop(lockSource, editor.config, true)
                        }, trailing = { ValueChevron() })
                    }
                }
                if (AodPosition.adjustable(options.aod)) Group(title = "息屏") {
                    val style = options.aod
                    val independent = SceneOptions.hasPositionOverride(editor.config, style)
                    val hasSampling = style == 0 || style == 1
                    val wallpaperSource = remember(editor.config) {
                        availableCropSource(editor.config.optString("photo_source"), editor.config.optString("photo"))
                    }
                    EditorRow("独立位置", first = true, last = !independent && !hasSampling, trailing = {
                        Switch(checked = independent, onCheckedChange = { enabled ->
                            updateWallpaperPosition(style, enabled)
                        })
                    })
                    if (independent) {
                        Divider()
                        EditorRow("调整独立位置", last = !hasSampling, onClick = onEditPosition, trailing = {
                            ValueChevron()
                        })
                    }
                    if (options.sail() && wallpaperSource != null) {
                        Divider()
                        EditorRow("取样区域", onClick = {
                            openAodCrop("sail_sample", wallpaperSource, editor.config)
                        }, trailing = { ValueChevron() })
                    }
                    if (style == 1) {
                        Divider()
                        EditorRow("使用独立相框", trailing = {
                            Switch(checked = options.framePair, onCheckedChange = { update("frame_pair", it) })
                        })
                        if (options.framePair || wallpaperSource != null) {
                            Divider()
                            EditorRow("流光相框照片", onClick = {
                                if (options.framePair) pickPhoto("frame_photo")
                                else if (wallpaperSource != null) openAodCrop("frame_shared", wallpaperSource, editor.config)
                            }, trailing = { ValueChevron() })
                        }
                        if (options.framePair) {
                            val frameSource = remember(editor.config) {
                                availableCropSource(
                                    editor.config.optString("frame_photo_source"),
                                    editor.config.optString("frame_photo"),
                                ) ?: wallpaperSource
                            }
                            if (frameSource != null) {
                                Divider()
                                EditorRow("取样区域", onClick = {
                                    openAodCrop("frame_photo", frameSource, editor.config)
                                }, trailing = { ValueChevron() })
                            }
                        }
                    }
                    if (hasSampling) {
                        Divider()
                        BlurRadiusRow(
                            wallpaperId = editor.id,
                            configKey = if (style == 0) "sail_blur_radius" else "frame_blur_radius",
                            savedRadius = options.aodBlurRadius,
                            maximum = 64f,
                            unit = " px",
                            accessibilityLabel = "息屏模糊半径",
                            last = !options.sail(),
                        )
                    }
                    if (options.sail()) {
                        Divider()
                        EditorRow("熄屏后持续旋转", last = true, trailing = {
                            Switch(checked = options.sailContinuousAod, onCheckedChange = { update("sail_continuous_aod", it) })
                        })
                    }
                }
            }
            if (options.home == SceneOptions.HOME_GAUSSIAN) {
                Group(title = "桌面") {
                    BlurRadiusRow(
                        wallpaperId = editor.id,
                        configKey = SceneOptions.HOME_BLUR_RADIUS,
                        savedRadius = options.homeBlurRadius,
                        maximum = SceneOptions.HOME_BLUR_MAX.toFloat(),
                        unit = "%",
                        accessibilityLabel = "桌面模糊半径",
                        first = true,
                        last = true,
                    )
                }
            }
            if (editor.id != 0L) {
                val enabled = editor.id != active?.id && !busy
                Group(footer = if (editor.id == active?.id) "请先应用另一张壁纸" else null) {
                    Item(first = true, last = true, enabled = enabled, onClick = onDelete, title = {
                        Text(
                            text = "删除壁纸", kind = CouiTextKind.ItemTitle,
                            color = when {
                                materialUi && enabled -> MaterialTheme.colorScheme.error
                                materialUi -> MaterialTheme.colorScheme.onSurface.copy(alpha = .38f)
                                !enabled -> CouiPageDefaults.themeColors().disabled
                                CouiTheme.isDark -> Color(0xFFFF7777)
                                else -> Color(0xFFC42D32)
                            },
                        )
                    })
                }
            }
        }
    }

    private fun updateWallpaperPosition(style: Int, enabled: Boolean, x: Float? = null, y: Float? = null) {
        val current = draft ?: return
        val config = JSONObject(current.config.toString())
        val positions = config.optJSONObject(SceneOptions.AOD_POSITIONS) ?: JSONObject()
        val position = positions.optJSONObject(style.toString()) ?: JSONObject().apply {
            put("x", SceneOptions.positionX(config, style, active?.positionX(style) ?: 0f).toDouble())
            put("y", SceneOptions.positionY(config, style, active?.positionY(style) ?: 0f).toDouble())
        }
        if (x != null && y != null) position.put("x", x.toDouble()).put("y", y.toDouble())
        position.put("enabled", enabled)
        positions.put(style.toString(), position)
        config.put(SceneOptions.AOD_POSITIONS, positions)
        draft = current.copy(config = config)
    }

    @Composable
    private fun BlurRadiusRow(
        wallpaperId: Long,
        configKey: String,
        savedRadius: Float,
        maximum: Float,
        unit: String,
        accessibilityLabel: String,
        first: Boolean = false,
        last: Boolean = false,
    ) {
        var radius by remember(wallpaperId, configKey, savedRadius) { mutableFloatStateOf(savedRadius) }
        val onChange: (Float) -> Unit = { radius = it }
        val onFinish: () -> Unit = {
            val value = radius.roundToInt()
            radius = value.toFloat()
            update(configKey, value)
        }
        Item(
            first = first,
            last = last,
            contentPadding = PaddingValues(horizontal = CouiPageDefaults.rowPadding, vertical = 6.dp),
            title = {
                Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("模糊半径", kind = CouiTextKind.ItemTitle)
                        Text("${radius.roundToInt()}$unit", kind = CouiTextKind.ItemValue)
                    }
                    val slider = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .semantics { contentDescription = accessibilityLabel }
                    if (materialUi) MaterialSlider(
                        value = radius, onValueChange = onChange, modifier = slider,
                        valueRange = 0f..maximum, onValueChangeFinished = onFinish,
                    ) else CouiSlider(
                        modifier = slider, value = radius, onValueChange = onChange,
                        valueRange = 0f..maximum, onValueChangeFinished = onFinish,
                    )
                }
            },
        )
    }

    @Composable
    private fun EditorRow(
        label: String, first: Boolean = false, last: Boolean = false, compact: Boolean = false,
        onClick: (() -> Unit)? = null, trailing: @Composable () -> Unit = {},
    ) {
        val vertical = if (compact) 4.dp else CouiPageDefaults.contentPadding
        val top = vertical + if (first) 2.dp else 0.dp
        val bottom = vertical + if (last) 2.dp else 0.dp
        val horizontal = CouiPageDefaults.rowPadding
        Item(
            modifier = if (!materialUi && (first || last)) Modifier.defaultMinSize(minHeight = CouiPageDefaults.rowMinHeight + 2.dp) else Modifier,
            contentPadding = PaddingValues(start = horizontal, top = top, end = horizontal, bottom = bottom),
            first = first,
            last = last,
            title = { Text(text = label, kind = CouiTextKind.ItemTitle) },
            onClick = onClick,
            trailing = trailing,
        )
    }

    @Composable
    private fun ValueChevron(value: String? = null) {
        val color = uiSurfaceVariant
        Row(Modifier.padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (value != null) Text(text = value, kind = CouiTextKind.ItemValue, color = color)
            HomeIcon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, color)
        }
    }

    @Composable
    private fun PreviewRow(options: SceneOptions, running: Boolean, onChooseMode: (String, Int) -> Unit) {
        val shape = if (materialUi) MaterialTheme.shapes.medium else RoundedCornerShape(8.dp)
        val container = if (materialUi) MaterialTheme.colorScheme.surfaceContainer else CouiTheme.colorScheme.container
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("aod" to options.aod, "lock" to options.lock, "home" to options.home)
                .forEachIndexed { mode, (key, effect) ->
                val title = modeTitle(key)
                Column(
                    Modifier.weight(1f).clip(shape).clickable(
                        role = Role.Button, onClickLabel = "更改${title}效果",
                        onClick = { onChooseMode(key, effect) },
                    ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.widthIn(max = 118.dp).fillMaxWidth().aspectRatio(.56f)
                        .clip(shape).background(container)) {
                        AndroidView(
                            factory = { LibraryPreview(it, mode) }, modifier = Modifier.matchParentSize(),
                            onRelease = { it.stop() }, onReset = null,
                            update = { it.bind(options, running) },
                        )
                    }
                    Spacer(Modifier.height(5.dp))
                    Label(title)
                }
            }
        }
    }

    @Composable
    private fun AodEffectPicker(
        visible: MutableState<Boolean>,
        selected: Int?,
        wallpaper: JSONObject?,
        positionSettings: WallpaperStore.Active?,
        running: Boolean,
        onSelect: (Int) -> Unit,
    ) {
        val effects = remember { modes("aod") }
        val selectedIndex = effects.indexOfFirst { it.first == selected }.coerceAtLeast(0)
        val pickerContent: @Composable ColumnScope.() -> Unit = {
            val listState = rememberLazyListState(initialFirstVisibleItemIndex = selectedIndex)
            LaunchedEffect(visible.value) {
                if (visible.value) listState.scrollToItem(selectedIndex)
            }
            val previewHeight = (LocalConfiguration.current.screenHeightDp * .21f).dp.coerceIn(104.dp, 176.dp)
            val previewWidth = previewHeight * AOD_PREVIEW_ASPECT_RATIO
            val material = materialUi
            val colors = if (material) null else CouiTheme.colorScheme
            val dark = !material && CouiTheme.isDark
            val primary = MaterialTheme.colorScheme.primary
            val selectedColor = remember(primary, dark) {
                enhanceHctColor(primary, tone = if (dark) 74.0 else 49.0)
            }
            val shape = if (material) MaterialTheme.shapes.large else RoundedCornerShape(16.dp)
            LazyRow(
                Modifier.fillMaxWidth().selectableGroup().padding(bottom = 20.dp),
                state = listState,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(effects, key = { it.first }) { (value, title) ->
                    val active = value == selected
                    val source = remember { MutableInteractionSource() }
                    Column(
                        modifier = Modifier.width(previewWidth).clip(shape)
                            .then(if (materialUi) Modifier.selectable(active, role = Role.RadioButton) { onSelect(value) }
                                else Modifier.couiButtonFeedback(dark, source, enabled = true)
                                    .selectable(active, source, indication = null, role = Role.RadioButton) { onSelect(value) }),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            Modifier.fillMaxWidth().height(previewHeight).clip(shape)
                                .background(Color.Black),
                        ) {
                            if (value != -1) {
                                val options = remember(wallpaper, positionSettings, value) {
                                    val config = wallpaper?.let { JSONObject(it.toString()) }
                                        ?: JSONObject().put("photo", POSITION_PREVIEW_WALLPAPER)
                                    config.put("aod", value)
                                    positionSettings?.optionsFor(config) ?: SceneOptions(config)
                                }
                                val inViewport by remember(listState, value) {
                                    derivedStateOf { listState.layoutInfo.visibleItemsInfo.any { it.key == value } }
                                }
                                AndroidView(
                                    factory = { LibraryPreview(it, 0) },
                                    modifier = Modifier.matchParentSize(),
                                    onRelease = { it.stop() },
                                    update = { it.bind(options, running && inViewport) },
                                )
                            }
                        }
                        Text(
                            modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
                            text = title, kind = CouiTextKind.ItemTitle,
                            color = if (materialUi) {
                                if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            } else if (active) selectedColor else requireNotNull(colors).onSurface,
                        )
                        if (materialUi) androidx.compose.material3.RadioButton(selected = active, onClick = null)
                        else {
                            val indicator = if (active) selectedColor else requireNotNull(colors).onSurfaceVariant.copy(alpha = .50f)
                            androidx.compose.foundation.Canvas(Modifier.padding(bottom = 3.dp).size(24.dp)) {
                                drawCircle(indicator, radius = 8.5.dp.toPx(),
                                    style = androidx.compose.ui.graphics.drawscope.Stroke(1.8.dp.toPx()))
                                if (active) drawCircle(indicator, radius = 4.6.dp.toPx())
                            }
                        }
                    }
                }
            }
        }
        if (materialUi) {
            if (visible.value) MaterialEffectSheet(onDismiss = { visible.value = false }, content = pickerContent)
        } else BottomSheet(
            visible = visible, showDragHandle = true, scrollableContent = false,
            titleContent = { Text(text = "息屏效果", kind = CouiTextKind.SheetTitle) },
        ) { pickerContent() }
    }

    @Composable
    private fun Label(text: String) {
        Text(text = text, kind = CouiTextKind.ItemSummary,
            color = uiSurfaceVariant,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
    }

    private fun modeTitle(key: String) = when (key) { "aod" -> "息屏"; "lock" -> "锁屏"; else -> "桌面" }
    private fun modes(key: String) = when (key) {
        "aod" -> listOf(0 to "启航", 1 to "流光", 2 to "星月", 3 to "轻启", 4 to "山脉", 5 to "银河", 101 to "全屏", -1 to "关闭")
        "lock" -> listOf(0 to "原图", 1 to "条纹玻璃", 2 to "曲纹玻璃", 3 to "磨砂玻璃", 6 to "高斯模糊",
            4 to "纯色", 5 to "滤色")
        else -> listOf(6 to "原图", 7 to "条纹玻璃", 8 to "曲纹玻璃", 9 to "磨砂玻璃", SceneOptions.HOME_GAUSSIAN to "高斯模糊")
    }

    private fun ensurePositionPreviewWallpaper() {
        val file = File(filesDir, POSITION_PREVIEW_WALLPAPER)
        if (file.isFile && file.length() > 0L) return
        val width = 360
        val height = 780
        val cell = 30
        val light = android.graphics.Color.rgb(232, 232, 232)
        val dark = android.graphics.Color.rgb(190, 190, 190)
        val pixels = IntArray(width * height) { index ->
            val x = index % width
            val y = index / width
            if ((x / cell + y / cell) % 2 == 0) light else dark
        }
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        try {
            bitmap.setPixels(pixels, 0, width, 0, 0, width, height)
            FileOutputStream(file).use {
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) {
                    throw IOException("无法生成透明网格预览壁纸")
                }
            }
        } finally {
            bitmap.recycle()
        }
    }

    private fun setLauncherIconHidden(hidden: Boolean) {
        val alias = ComponentName(packageName, "$packageName.LauncherAlias")
        check(appearance.edit().putBoolean(HIDE_LAUNCHER_ICON_KEY, hidden).commit()) {
            "无法保存桌面图标设置"
        }
        try {
            packageManager.setComponentEnabledSetting(
                alias,
                if (hidden) PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                else PackageManager.COMPONENT_ENABLED_STATE_DEFAULT,
                PackageManager.DONT_KILL_APP,
            )
        } catch (error: RuntimeException) {
            appearance.edit().putBoolean(HIDE_LAUNCHER_ICON_KEY, !hidden).commit()
            contentResolver.notifyChange(LauncherSettingsProvider.URI, null)
            throw error
        }
        contentResolver.notifyChange(LauncherSettingsProvider.URI, null)
    }

    private companion object {
        const val PICKER = 20
        const val EXTRA_LAUNCHER_ENTRY = "org.coloralive.extra.LAUNCHER_LIBRARY"
        const val AOD_PREVIEW_ASPECT_RATIO = .46f
        const val POSITION_PREVIEW_WALLPAPER = "position-preview-checkerboard.png"
        const val AOD_SNAP_KEY = "aod_center_snap"
        const val HIDE_ACTIVATION_KEY = "hide_activation_status"
        const val HIDE_LAUNCHER_ICON_KEY = "hide_launcher_icon"
        const val HIDE_LAUNCHER_ICON_PROMPTED_KEY = "hide_launcher_icon_prompted"
    }
}
