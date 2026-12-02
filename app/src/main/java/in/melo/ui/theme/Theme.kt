package `in`.melo.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import `in`.melo.presentation.viewmodel.ColorSchemePair
import androidx.core.graphics.ColorUtils

val LocalMeloDarkTheme = staticCompositionLocalOf { false }
val LocalShowScrollbar = staticCompositionLocalOf { true }

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Suppress("DEPRECATION")
@Composable
fun MeloStatusBarStyle(
    color: Color,
    useDarkIcons: Boolean = ColorUtils.calculateLuminance(color.toArgb()) > 0.55,
    navigationColor: Color? = null,
    useDarkNavigationIcons: Boolean = navigationColor
        ?.let { ColorUtils.calculateLuminance(it.toArgb()) > 0.55 }
        ?: useDarkIcons
) {
    val view = LocalView.current
    if (view.isInEditMode) return

    val updateNavigationBar = navigationColor != null
    SideEffect {
        val window = view.context.findActivity()?.window ?: return@SideEffect
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isStatusBarContrastEnforced = false
        }

        WindowCompat.getInsetsController(window, view).run {
            isAppearanceLightStatusBars = useDarkIcons

            if (updateNavigationBar) {
                window.navigationBarColor = android.graphics.Color.TRANSPARENT
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    window.isNavigationBarContrastEnforced = false
                }
                isAppearanceLightNavigationBars = useDarkNavigationIcons
            }
        }
    }
}

// Every Material role is neutral, including fixed roles used by transport controls.
// Explicit roles prevent Material's default lavender palette leaking into sheets.
//
// The greys follow the iOS system ladder Apple Music is drawn in: a black page,
// then #1C1C1E, #2C2C2E and #3A3A3C for each step a surface rises off it, with
// #8E8E93 for second-line text and #38383A hairlines. Light mode mirrors it: a
// white page, #F2F2F7 grouped surfaces, #6E6E73 second-line text.
// The accent stays monochrome (Melo's own identity); it is the primary role, so
// changing it here changes it everywhere.
/**
 * AHAM's palette: ink and warm paper, with sandstone as the second voice and terracotta
 * kept for the few places that should draw the eye. Nothing here is cold grey.
 *
 * Controls stay monochrome (primary is bone on ink, ink on paper) so the interface never
 * becomes a colour chart; the accent lives in [tertiary] and in the pages that opt in.
 */
val DarkColorScheme = darkColorScheme(
    primary = Color(0xFFF2EDE3), onPrimary = Color(0xFF14130F),
    primaryContainer = Color(0xFF232320), onPrimaryContainer = Color(0xFFF2EDE3),
    secondary = Color(0xFFD9C5A5), onSecondary = Color(0xFF1A1710),
    secondaryContainer = Color(0xFF262520), onSecondaryContainer = Color(0xFFEDE7DA),
    tertiary = Color(0xFFC9805F), onTertiary = Color(0xFF1A0E08),
    tertiaryContainer = Color(0xFF2A211C), onTertiaryContainer = Color(0xFFE8CDBE),
    background = Color(0xFF0B0B0A), onBackground = Color(0xFFF2EDE3),
    surface = Color(0xFF0F0F0E), onSurface = Color(0xFFF2EDE3),
    surfaceVariant = Color(0xFF1A1A18), onSurfaceVariant = Color(0xFF9C9385),
    surfaceContainerLowest = Color(0xFF080807), surfaceContainerLow = Color(0xFF141413),
    surfaceContainer = Color(0xFF1A1A18), surfaceContainerHigh = Color(0xFF212120),
    surfaceContainerHighest = Color(0xFF2A2A27), surfaceBright = Color(0xFF2A2A27),
    surfaceDim = Color(0xFF0F0F0E), surfaceTint = Color.Transparent,
    outline = Color(0xFF5E574D), outlineVariant = Color(0xFF2A2A26),
    inverseSurface = Color(0xFFF2EDE3), inverseOnSurface = Color(0xFF1A1A18),
    inversePrimary = Color(0xFF2A2A27),
    error = Color(0xFFE0B4A5), onError = Color(0xFF1A0E08),
    errorContainer = Color(0xFF3A241C), onErrorContainer = Color(0xFFF2EDE3),
    primaryFixed = Color(0xFFF2EDE3), primaryFixedDim = Color(0xFFD9C5A5),
    onPrimaryFixed = Color(0xFF14130F), onPrimaryFixedVariant = Color(0xFF2A2A27),
    secondaryFixed = Color(0xFFEDE7DA), secondaryFixedDim = Color(0xFFD9C5A5),
    onSecondaryFixed = Color(0xFF14130F), onSecondaryFixedVariant = Color(0xFF2A2A27),
    tertiaryFixed = Color(0xFFC9805F), tertiaryFixedDim = Color(0xFFB5714F),
    onTertiaryFixed = Color(0xFF1A0E08), onTertiaryFixedVariant = Color(0xFF3A2016),
)

val LightColorScheme = lightColorScheme(
    primary = Color(0xFF14130F), onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE4DBC9), onPrimaryContainer = Color(0xFF14130F),
    secondary = Color(0xFF6B635A), onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFEDE7DA), onSecondaryContainer = Color(0xFF14130F),
    tertiary = Color(0xFFA65F43), onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFF0DDD2), onTertiaryContainer = Color(0xFF3A2016),
    background = Color(0xFFFAF7F0), onBackground = Color(0xFF14130F),
    surface = Color(0xFFFFFFFF), onSurface = Color(0xFF14130F),
    surfaceVariant = Color(0xFFF2ECDF), onSurfaceVariant = Color(0xFF6B635A),
    surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFF7F2E7),
    surfaceContainer = Color(0xFFF2ECDF), surfaceContainerHigh = Color(0xFFE9E1D0),
    surfaceContainerHighest = Color(0xFFDED4C0), surfaceBright = Color(0xFFFFFFFF),
    surfaceDim = Color(0xFFE9E1D0), surfaceTint = Color.Transparent,
    outline = Color(0xFFB9AD9A), outlineVariant = Color(0xFFE4DBC9),
    inverseSurface = Color(0xFF1A1A18), inverseOnSurface = Color(0xFFF2EDE3),
    inversePrimary = Color(0xFFEDE7DA),
    error = Color(0xFF8C3B2A), onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF0DDD2), onErrorContainer = Color(0xFF3A2016),
    primaryFixed = Color(0xFF14130F), primaryFixedDim = Color(0xFF2A2A27),
    onPrimaryFixed = Color(0xFFFFFFFF), onPrimaryFixedVariant = Color(0xFFE4DBC9),
    secondaryFixed = Color(0xFF2A2A27), secondaryFixedDim = Color(0xFF3A3A36),
    onSecondaryFixed = Color(0xFFFFFFFF), onSecondaryFixedVariant = Color(0xFFE4DBC9),
    tertiaryFixed = Color(0xFFA65F43), tertiaryFixedDim = Color(0xFF8C4B33),
    onTertiaryFixed = Color(0xFFFFFFFF), onTertiaryFixedVariant = Color(0xFFF0DDD2),
)

@Composable
fun MeloTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    colorSchemePairOverride: ColorSchemePair? = null,
    content: @Composable () -> Unit
) {
    // AHAM keeps the interface ink, paper and sandstone regardless of wallpaper or artwork.
    val finalColorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MeloStatusBarStyle(
        color = finalColorScheme.background,
        navigationColor = finalColorScheme.background
    )

    val reducedMotion = `in`.melo.presentation.utils.observeReducedMotion()
    CompositionLocalProvider(
        LocalMeloDarkTheme provides darkTheme,
        `in`.melo.presentation.utils.LocalReducedMotion provides reducedMotion
    ) {
        MaterialTheme(
            colorScheme = finalColorScheme,
            typography = Typography,
            shapes = Shapes,
            content = content
        )
    }
}
