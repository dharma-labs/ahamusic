package `in`.melo.presentation.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import `in`.melo.presentation.utils.observeReducedMotion

/**
 * The cold-start brand moment: अहम्, Music, and the signature, on the same near-black the
 * splash holds. It sits under the iris, so the app opens around it, then it fades away
 * and leaves the composition for good. A restore or a rotation never replays it.
 *
 * Text is set in the platform's Devanagari face, so nothing has to be bundled or fetched.
 */
@Composable
fun AhamBrandCurtain(modifier: Modifier = Modifier) {
    var visible by rememberSaveable { mutableStateOf(true) }
    if (!visible) return

    val reducedMotion = observeReducedMotion()
    val fade = remember { Animatable(1f) }

    LaunchedEffect(Unit) {
        delay(if (reducedMotion) 1400L else 3000L)
        fade.animateTo(0f, tween(durationMillis = 300, easing = FastOutSlowInEasing))
        visible = false
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { alpha = fade.value }
            .background(INK)
            // Swallows taps while it is up, so nothing behind it is pressed by accident.
            .pointerInput(Unit) { detectTapGestures { } },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            // The mark in dots, the same drawing as the launcher icon and the splash.
            androidx.compose.foundation.Image(
                painter = painterResource(`in`.melo.R.drawable.ic_aham_dots),
                contentDescription = null,
                colorFilter = ColorFilter.tint(BONE),
                modifier = Modifier.size(112.dp),
            )
            Box(
                Modifier
                    .padding(top = 12.dp)
                    .width(26.dp)
                    .height(1.dp)
                    .background(HAIRLINE, RoundedCornerShape(1.dp)),
            )
            Text(
                text = "AHAM MUSIC",
                color = SILVER,
                fontFamily = `in`.melo.ui.theme.DotMatrixFamily,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 5.sp,
                modifier = Modifier.padding(top = 16.dp),
            )
            Text(
                text = "by Dharmendra",
                color = SLATE,
                fontSize = 12.sp,
                lineHeight = 18.sp,
                letterSpacing = 0.2.sp,
                modifier = Modifier.padding(top = 26.dp),
            )
        }
    }
}

private val INK = Color(0xFF0B0B0C)
private val BONE = Color(0xFFFBF7EF)
private val HAIRLINE = Color(0xFF2C2C2E)
private val SILVER = Color(0xFF8E8E93)
private val SLATE = Color(0xFF6E6E73)
