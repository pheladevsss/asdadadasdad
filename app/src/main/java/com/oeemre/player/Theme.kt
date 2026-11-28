package com.oeemre.player

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

/** null = Android 12+ dinamik renk (duvar kağıdından) */
val ACCENTS: List<Color?> = listOf(
    null, Color(0xFF7C4DFF), Color(0xFFE91E63), Color(0xFF00BFA5),
    Color(0xFFFF9800), Color(0xFF2196F3), Color(0xFF4CAF50)
)

@Composable
fun AppTheme(vm: PlayerVm, content: @Composable () -> Unit) {
    val dark = when (vm.themeMode) { 1 -> false; 2, 3 -> true; else -> isSystemInDarkTheme() }
    val ctx = LocalContext.current
    val seed = ACCENTS[vm.accent.coerceIn(0, ACCENTS.lastIndex)]
    var scheme = if (seed == null && Build.VERSION.SDK_INT >= 31) {
        if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
    } else {
        val c = seed ?: Color(0xFF6750A4)
        if (dark) darkColorScheme(primary = c, secondary = c, tertiary = c, primaryContainer = c.copy(alpha = 0.35f))
        else lightColorScheme(primary = c, secondary = c, tertiary = c, primaryContainer = c.copy(alpha = 0.2f))
    }
    if (vm.themeMode == 3) scheme = scheme.copy(background = Color.Black, surface = Color.Black)

    val view = LocalView.current
    SideEffect {
        val w = (view.context as? Activity)?.window ?: return@SideEffect
        val c = WindowCompat.getInsetsController(w, view)
        c.isAppearanceLightStatusBars = !dark
        c.isAppearanceLightNavigationBars = !dark
    }
    MaterialTheme(colorScheme = scheme, content = content)
}
