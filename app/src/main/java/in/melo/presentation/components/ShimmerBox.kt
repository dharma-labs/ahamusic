package `in`.melo.presentation.components

import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush

@Composable
fun ShimmerBox(modifier: Modifier = Modifier) {
    val baseColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val highlightColor = MaterialTheme.colorScheme.surfaceContainerHighest
    if (`in`.melo.presentation.utils.rememberReducedMotion()) {
        Box(modifier.background(baseColor))
        return
    }

    val transition = rememberInfiniteTransition(label = "shimmer")
    val translateAnim = transition.animateFloat(
        initialValue = 0f,
        targetValue = 1000f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400, delayMillis = 200),
        ),
        label = "shimmerTranslate"
    )

    // The running value is read while drawing, never in composition. A loading screen is a screenful
    // of these boxes, and a value read up here recomposes every one of them sixty times a second,
    // which is what made a list of placeholders feel like the app was thinking hard.
    Box(
        modifier.drawBehind {
            val at = translateAnim.value
            drawRect(
                Brush.linearGradient(
                    colors = listOf(baseColor, highlightColor, baseColor),
                    start = Offset.Zero,
                    end = Offset(at, at),
                ),
            )
        },
    )
}
