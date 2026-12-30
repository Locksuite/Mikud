package org.mikud.app.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

/**
 * Mikud design system — Google Material You (M3 Expressive).
 *
 * Two harmonious palettes controlled by [MikudMode]:
 *   - LIGHT (default): serene teal-tinted surfaces inspired by Android Material You.
 *   - DARK: matching deep slate-teal dark theme.
 *
 * Screens should read semantic tokens from [LocalMikudColors] / [mikudColors].
 */
data class MikudColors(
    val isDark: Boolean,
    // Background & surfaces
    val bg: Color,
    val backgroundBrush: Brush,
    val surface: Color,
    val surfaceSub: Color,
    val line: Color,
    val lineStrong: Color,
    // Text
    val ink: Color,
    val muted: Color,
    // Accent
    val acc: Color,
    val accSoft: Color,
    val accText: Color,
    val onAcc: Color,
    // Hero banner
    val heroBrush: Brush,
    val heroInk: Color,
    val heroSub: Color,
    // Status: OK
    val ok: Color,
    val okSoft: Color,
    val okLine: Color,
    val okText: Color,
    // Status: warning
    val warn: Color,
    val warnSoft: Color,
    val warnLine: Color,
    // Status: danger / error
    val danger: Color,
    val dangerSoft: Color,
    val dangerLine: Color,
    val dangerText: Color,
    // Buttons
    val btnBrush: Brush,
    val btnFg: Color,
    val btnInkBg: Color,
    val btnInkFg: Color,
    // Navigation & bars
    val barBg: Color,
    val navBg: Color,
    val bezel: Color,
    val switchOffTrack: Color,
    // Sheets & blocking gate
    val sheetBg: Color,
    val sheetInk: Color,
    val gateBrush: Brush,
)

/** LIGHT — Google Material You (default). */
val MikudLightColors = MikudColors(
    isDark = false,
    bg = Color(0xFFF4F8F7),
    backgroundBrush = SolidColor(Color(0xFFF4F8F7)),
    surface = Color(0xFFFFFFFF),
    surfaceSub = Color(0xFFE6F1F0),
    line = Color(0xFFD8E4E3),
    lineStrong = Color(0xFFB5C7C8),
    ink = Color(0xFF111C1E),
    muted = Color(0xFF526366),
    acc = Color(0xFF006874),
    accSoft = Color(0xFFCDEFF3),
    accText = Color(0xFF00363D),
    onAcc = Color(0xFFFFFFFF),
    heroBrush = Brush.linearGradient(
        colors = listOf(Color(0xFFCDEFF3), Color(0xFFDFF5EC))
    ),
    heroInk = Color(0xFF00363D),
    heroSub = Color(0xFF1C5056),
    ok = Color(0xFF146C2E),
    okSoft = Color(0xFFC4EED0),
    okLine = Color(0xFF81C995),
    okText = Color(0xFF0B4B1F),
    warn = Color(0xFF8C5000),
    warnSoft = Color(0xFFFFDDB3),
    warnLine = Color(0xFFF0B96B),
    danger = Color(0xFFBA1A1A),
    dangerSoft = Color(0xFFFFDAD6),
    dangerLine = Color(0xFFF2B8B5),
    dangerText = Color(0xFF690005),
    btnBrush = SolidColor(Color(0xFF006874)),
    btnFg = Color(0xFFFFFFFF),
    btnInkBg = Color(0xFF111C1E),
    btnInkFg = Color(0xFFFFFFFF),
    barBg = Color(0xFFF4F8F7),
    navBg = Color(0xFFEAF2F1),
    bezel = Color(0xFF181A1F),
    switchOffTrack = Color(0xFFC8D5D7),
    sheetBg = Color(0xFFFFFFFF),
    sheetInk = Color(0xFF111C1E),
    gateBrush = Brush.verticalGradient(
        colors = listOf(Color(0xFF0D2429), Color(0xFF133239))
    ),
)

/** DARK — Google Material You Dark counterpart. */
val MikudDarkColors = MikudColors(
    isDark = true,
    bg = Color(0xFF0E1415),
    backgroundBrush = SolidColor(Color(0xFF0E1415)),
    surface = Color(0xFF172022),
    surfaceSub = Color(0xFF202C2F),
    line = Color(0xFF2B3A3E),
    lineStrong = Color(0xFF3E5258),
    ink = Color(0xFFE6EFF0),
    muted = Color(0xFF99AEB2),
    acc = Color(0xFF4FD8EB),
    accSoft = Color(0xFF004F58),
    accText = Color(0xFFA0F0FC),
    onAcc = Color(0xFF00363D),
    heroBrush = Brush.linearGradient(
        colors = listOf(Color(0xFF004F58), Color(0xFF123B36))
    ),
    heroInk = Color(0xFFE6F7F8),
    heroSub = Color(0xFFB2DCE0),
    ok = Color(0xFF6DD58C),
    okSoft = Color(0xFF0F381E),
    okLine = Color(0xFF1F5C34),
    okText = Color(0xFFC4EED0),
    warn = Color(0xFFFFB951),
    warnSoft = Color(0xFF3D2800),
    warnLine = Color(0xFF6B4500),
    danger = Color(0xFFFFB4AB),
    dangerSoft = Color(0xFF4A1412),
    dangerLine = Color(0xFF7D2622),
    dangerText = Color(0xFFFFDAD6),
    btnBrush = SolidColor(Color(0xFF4FD8EB)),
    btnFg = Color(0xFF00363D),
    btnInkBg = Color(0xFF4FD8EB),
    btnInkFg = Color(0xFF00363D),
    barBg = Color(0xFF0E1415),
    navBg = Color(0xFF141C1E),
    bezel = Color(0xFF04060B),
    switchOffTrack = Color(0xFF324246),
    sheetBg = Color(0xFF172022),
    sheetInk = Color(0xFFE6EFF0),
    gateBrush = Brush.verticalGradient(
        colors = listOf(Color(0xFF091214), Color(0xFF102024))
    ),
)

// Backwards-compatible aliases kept for any references to previous palette names.
val AuroraDark: MikudColors = MikudDarkColors
val ModernoLight: MikudColors = MikudLightColors

val LocalMikudColors = staticCompositionLocalOf { MikudLightColors }

@Composable
@ReadOnlyComposable
fun mikudColors(): MikudColors = LocalMikudColors.current

/**
 * Light/dark mode toggle state persisted in MDM preferences.
 * Defaults to Light (Google Material You).
 */
object MikudMode {
    private const val KEY = "mikud_dark_mode"
    var isDark by mutableStateOf(false)
        private set

    fun init(context: Context) {
        isDark = try {
            org.mikud.app.util.PrefsHelper.getMdmPrefs(context).getBoolean(KEY, false)
        } catch (_: Throwable) {
            false
        }
    }

    fun set(context: Context, dark: Boolean) {
        isDark = dark
        try {
            org.mikud.app.util.PrefsHelper.getMdmPrefs(context).edit().putBoolean(KEY, dark).apply()
        } catch (_: Throwable) { }
    }

    fun toggle(context: Context) = set(context, !isDark)
}

private fun MikudColors.toColorScheme(): ColorScheme {
    val base = if (isDark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = acc,
        onPrimary = onAcc,
        primaryContainer = accSoft,
        onPrimaryContainer = accText,
        secondary = acc,
        onSecondary = onAcc,
        secondaryContainer = accSoft,
        onSecondaryContainer = accText,
        tertiary = ok,
        onTertiary = if (isDark) Color(0xFF003915) else Color(0xFFFFFFFF),
        tertiaryContainer = okSoft,
        onTertiaryContainer = okText,
        background = bg,
        onBackground = ink,
        surface = surface,
        onSurface = ink,
        surfaceVariant = surfaceSub,
        onSurfaceVariant = muted,
        surfaceContainerLowest = surface,
        surfaceContainerLow = surface,
        surfaceContainer = navBg,
        surfaceContainerHigh = surfaceSub,
        surfaceContainerHighest = surfaceSub,
        error = danger,
        onError = if (isDark) Color(0xFF690005) else Color(0xFFFFFFFF),
        errorContainer = dangerSoft,
        onErrorContainer = dangerText,
        outline = lineStrong,
        outlineVariant = line,
    )
}

private val MikudM3Shapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun isCompactScreen(): Boolean {
    val cfg = LocalConfiguration.current
    return cfg.screenWidthDp < 360 || cfg.screenHeightDp < 600
}

@Composable
fun isVeryCompactScreen(): Boolean {
    val cfg = LocalConfiguration.current
    return cfg.screenWidthDp <= 330 || cfg.screenHeightDp <= 500
}

@Composable
fun mikudSwitchColors(): SwitchColors {
    val c = LocalMikudColors.current
    return SwitchDefaults.colors(
        checkedThumbColor = if (c.isDark) c.onAcc else Color(0xFFFFFFFF),
        checkedTrackColor = c.acc,
        checkedBorderColor = c.acc,
        uncheckedThumbColor = if (c.isDark) c.muted else Color(0xFFFFFFFF),
        uncheckedTrackColor = c.switchOffTrack,
        uncheckedBorderColor = Color.Transparent,
        disabledCheckedThumbColor = (if (c.isDark) c.onAcc else Color(0xFFFFFFFF)).copy(alpha = 0.6f),
        disabledCheckedTrackColor = c.acc.copy(alpha = 0.4f),
        disabledCheckedBorderColor = Color.Transparent,
        disabledUncheckedThumbColor = c.muted.copy(alpha = 0.5f),
        disabledUncheckedTrackColor = c.switchOffTrack.copy(alpha = 0.5f),
        disabledUncheckedBorderColor = Color.Transparent,
    )
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Root theme wrapper. Picks [MikudLightColors] or [MikudDarkColors] from [MikudMode],
 * exposes tokens via [LocalMikudColors], and keeps system bar colors/icons in sync.
 */
@Composable
fun MikudM3Theme(content: @Composable () -> Unit) {
    val colors = if (MikudMode.isDark) MikudDarkColors else MikudLightColors
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            try {
                val activity = view.context.findActivity() ?: return@SideEffect
                val window = activity.window ?: return@SideEffect
                @Suppress("DEPRECATION")
                window.statusBarColor = colors.bg.toArgb()
                @Suppress("DEPRECATION")
                window.navigationBarColor = colors.navBg.toArgb()
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !colors.isDark
                controller.isAppearanceLightNavigationBars = !colors.isDark
            } catch (_: Throwable) { }
        }
    }
    CompositionLocalProvider(LocalMikudColors provides colors) {
        MaterialTheme(
            colorScheme = colors.toColorScheme(),
            shapes = MikudM3Shapes,
            content = content,
        )
    }
}
