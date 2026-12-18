package com.gokhanergun.indirici

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.core.view.WindowCompat

data class AppTheme(val id: String, val name: String, val dark: Boolean, val bg: Long, val surface: Long, val primary: Long)

data class Accent(val id: String, val name: String, val color: Long)

val THEMES = listOf(
    AppTheme("light", "Aydınlık", false, 0xFFF4F6FB, 0xFFFFFFFF, 0xFF3D5AFE),
    AppTheme("dark", "Karanlık", true, 0xFF121316, 0xFF1D1F24, 0xFF8AB4F8),
    AppTheme("amoled", "AMOLED", true, 0xFF000000, 0xFF0E0E0E, 0xFF00E5FF),
    AppTheme("ocean", "Okyanus", true, 0xFF06202E, 0xFF0C3247, 0xFF4FC3F7),
    AppTheme("forest", "Orman", true, 0xFF0E1F14, 0xFF163021, 0xFF81C784),
    AppTheme("sunset", "Gün batımı", true, 0xFF2A1215, 0xFF3B1C20, 0xFFFF8A65),
    AppTheme("purple", "Mor gece", true, 0xFF1A1026, 0xFF261838, 0xFFCE93D8),
    AppTheme("sakura", "Sakura", false, 0xFFFFF1F5, 0xFFFFFFFF, 0xFFE91E63),
    AppTheme("mint", "Nane", false, 0xFFE8F7F1, 0xFFFFFFFF, 0xFF00A67E),
)

val ACCENTS = listOf(
    Accent("blue", "Mavi", 0xFF2979FF),
    Accent("red", "Kırmızı", 0xFFFF5252),
    Accent("orange", "Turuncu", 0xFFFF9100),
    Accent("yellow", "Sarı", 0xFFFFD600),
    Accent("green", "Yeşil", 0xFF00C853),
    Accent("teal", "Turkuaz", 0xFF1DE9B6),
    Accent("cyan", "Camgöbeği", 0xFF00E5FF),
    Accent("purple", "Mor", 0xFFAA00FF),
    Accent("pink", "Pembe", 0xFFFF4081),
    Accent("white", "Beyaz", 0xFFEEEEEE),
)

private fun on(c: Color): Color = if (c.luminance() > 0.5f) Color.Black else Color.White

private fun buildScheme(t: AppTheme, accent: Color?): ColorScheme {
    val pr = accent ?: Color(t.primary)
    val bg = Color(t.bg)
    val sf = Color(t.surface)
    val onBg = if (t.dark) Color(0xFFEDEDED) else Color(0xFF1B1B1F)
    val sv = lerp(sf, onBg, 0.08f)
    val base = if (t.dark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = pr, onPrimary = on(pr),
        primaryContainer = lerp(sf, pr, 0.28f), onPrimaryContainer = onBg,
        secondary = pr, onSecondary = on(pr),
        secondaryContainer = lerp(sf, pr, 0.22f), onSecondaryContainer = onBg,
        background = bg, onBackground = onBg,
        surface = sf, onSurface = onBg,
        surfaceVariant = sv, onSurfaceVariant = onBg.copy(alpha = 0.72f),
        outline = onBg.copy(alpha = 0.35f), outlineVariant = onBg.copy(alpha = 0.15f),
        surfaceTint = pr,
        surfaceContainer = sf, surfaceContainerHigh = sv, surfaceContainerHighest = sv,
        surfaceContainerLow = bg, surfaceContainerLowest = bg,
    )
}

@Composable
fun IndiriciTheme(content: @Composable () -> Unit) {
    val p = App.prefs
    val sysDark = isSystemInDarkTheme()
    val ctx = LocalContext.current
    val id = p.s("theme")
    val accent = ACCENTS.firstOrNull { it.id == p.s("accent") }?.let { Color(it.color) }

    val scheme: ColorScheme
    val dark: Boolean
    if (id == "system") {
        dark = sysDark
        scheme = if (p.b("dynamic") && Build.VERSION.SDK_INT >= 31) {
            val d = if (sysDark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
            if (accent != null) d.copy(primary = accent, onPrimary = on(accent)) else d
        } else {
            buildScheme(THEMES.first { it.id == if (sysDark) "dark" else "light" }, accent)
        }
    } else {
        val t = THEMES.firstOrNull { it.id == id } ?: THEMES[1]
        dark = t.dark
        scheme = buildScheme(t, accent)
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val w = (view.context as? Activity)?.window
            if (w != null) {
                val c = WindowCompat.getInsetsController(w, view)
                c.isAppearanceLightStatusBars = !dark
                c.isAppearanceLightNavigationBars = !dark
            }
        }
    }

    val d = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(d.density, d.fontScale * p.f("fontScale"))) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
