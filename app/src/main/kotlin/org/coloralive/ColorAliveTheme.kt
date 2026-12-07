package org.coloralive

import android.app.Application
import android.app.UiModeManager
import android.app.WallpaperManager
import android.content.Context
import android.content.SharedPreferences
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import com.itos.coui.material3.CouiMaterial3Style
import com.itos.coui.effect.LocalCouiContourGlowEnabled
import com.itos.coui.theme.Coui
import com.itos.coui.theme.LocalCouiDarkTheme

internal val LocalUiStyle = staticCompositionLocalOf { UiStyle.Coui }
internal val LocalAppDarkMode = staticCompositionLocalOf { false }

class ColorAliveApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        ThemeMode.read(getSharedPreferences("appearance", MODE_PRIVATE)).applyToLaunchWindow(this)
        Coui.initialize(defaultStyle = CouiMaterial3Style())
    }
}

internal enum class ThemeMode(val label: String) {
    System("跟随系统"), Light("亮色模式"), Dark("深色模式");

    fun applyToLaunchWindow(context: Context) {
        val mode = when (this) {
            System -> UiModeManager.MODE_NIGHT_AUTO
            Light -> UiModeManager.MODE_NIGHT_NO
            Dark -> UiModeManager.MODE_NIGHT_YES
        }
        context.getSystemService(UiModeManager::class.java).setApplicationNightMode(mode)
    }

    companion object {
        const val KEY = "theme_mode"
        fun read(preferences: SharedPreferences) =
            entries.firstOrNull { it.name == preferences.getString(KEY, null) } ?: System
    }
}

internal enum class UiStyle(val label: String) {
    Coui("COUI"), Material("Material");

    companion object {
        const val KEY = "ui_style"

        fun read(preferences: SharedPreferences) =
            entries.firstOrNull { it.name == preferences.getString(KEY, null) } ?: Coui
    }
}

internal const val MONET_KEY = "monet_colors"

@Composable
private fun rememberSystemContourGlowEnabled(): Boolean {
    val resolver = LocalContext.current.contentResolver
    fun read() = Settings.System.getInt(resolver, "system_material_stroke_enable", 1) == 1 &&
        Settings.System.getInt(resolver, "super_powersave_mode_state", 0) != 1 &&
        Settings.Global.getInt(resolver, "low_power", 0) != 1
    var enabled by remember(resolver) { mutableStateOf(read()) }
    DisposableEffect(resolver) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                enabled = read()
            }
        }
        resolver.registerContentObserver(Settings.System.getUriFor("system_material_stroke_enable"), false, observer)
        resolver.registerContentObserver(Settings.System.getUriFor("super_powersave_mode_state"), false, observer)
        resolver.registerContentObserver(Settings.Global.getUriFor("low_power"), false, observer)
        enabled = read()
        onDispose { resolver.unregisterContentObserver(observer) }
    }
    return enabled
}

@Composable
internal fun ColorAliveTheme(activity: ComponentActivity, content: @Composable () -> Unit) {
    val preferences = remember(activity) { activity.getSharedPreferences("appearance", Context.MODE_PRIVATE) }
    var mode by remember { mutableStateOf(ThemeMode.read(preferences)) }
    var monet by remember { mutableStateOf(preferences.getBoolean(MONET_KEY, false)) }
    var style by remember { mutableStateOf(UiStyle.read(preferences)) }
    DisposableEffect(preferences) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == ThemeMode.KEY) mode = ThemeMode.read(preferences)
            if (key == MONET_KEY) monet = preferences.getBoolean(MONET_KEY, false)
            if (key == UiStyle.KEY) style = UiStyle.read(preferences)
        }
        preferences.registerOnSharedPreferenceChangeListener(listener)
        onDispose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val dark = when (mode) {
        ThemeMode.System -> isSystemInDarkTheme()
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
    }
    val contourGlowEnabled = rememberSystemContourGlowEnabled()
    SideEffect {
        val bars = SystemBarStyle.auto(0, 0) { dark }
        activity.enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
    }
    var paletteRevision by remember { mutableIntStateOf(0) }
    if (monet) DisposableEffect(activity) {
        val manager = WallpaperManager.getInstance(activity)
        val listener = WallpaperManager.OnColorsChangedListener { _, _ -> paletteRevision++ }
        manager.addOnColorsChangedListener(listener, Handler(Looper.getMainLooper()))
        onDispose { manager.removeOnColorsChangedListener(listener) }
    }
    val configuration = LocalConfiguration.current
    val colors = remember(activity, dark, monet, style, configuration, paletteRevision) {
        val scheme = when {
            style == UiStyle.Material && monet -> if (dark) dynamicDarkColorScheme(activity) else dynamicLightColorScheme(activity)
            style == UiStyle.Material -> if (dark) darkColorScheme() else lightColorScheme()
            monet -> {
                val scheme = if (dark) dynamicDarkColorScheme(activity) else dynamicLightColorScheme(activity)
                val surface = lerp(scheme.surface, scheme.primary, if (dark) .11f else .12f)
                scheme.copy(background = surface, surface = surface)
            }
            dark -> darkColorScheme(primary = Color(0xFF9DCBFF), background = Color(0xFF191919),
                surface = Color(0xFF191919), surfaceBright = Color(0xFF292929), onSurface = Color(0xFFF1F1F1))
            else -> lightColorScheme(primary = Color(0xFF1669CB), background = Color(0xFFF6F6F6),
                surface = Color(0xFFF6F6F6), surfaceBright = Color.White, onSurface = Color(0xFF191919))
        }
        if (!dark) scheme else if (style == UiStyle.Material) {
            val background = lerp(scheme.surface, Color.White, .025f)
            scheme.copy(surface = background, background = background)
        } else {
            val background = lerp(scheme.background, Color.Black, .22f)
            scheme.copy(background = background, surface = background)
        }
    }
    val themedContent: @Composable () -> Unit = {
        CompositionLocalProvider(
            LocalCouiDarkTheme provides dark,
            LocalAppDarkMode provides dark,
            LocalUiStyle provides style,
            LocalCouiContourGlowEnabled provides contourGlowEnabled,
            content = content,
        )
    }
    if (style == UiStyle.Material) {
        MaterialExpressiveTheme(
            colorScheme = colors,
            motionScheme = MotionScheme.expressive(),
            content = themedContent,
        )
    } else {
        MaterialTheme(colorScheme = colors, content = themedContent)
    }
}
