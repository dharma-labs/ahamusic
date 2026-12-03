package `in`.melo.presentation.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import `in`.melo.R
import kotlin.math.min
import `in`.melo.presentation.utils.LocalReducedMotion

// The mark is drawn in a 100-unit box: 62 units across, centred on (50, 50).
private const val MarkUnits = 100f
private const val MarkWidthUnits = 62f
private const val MarkHeightUnits = 57.32f
private const val MarkFill = 0.9f

/** Width over height of the butterfly as the trace comes out. */
private const val MarkAspect = 1.082f

/**
 * The AHAM mark, the butterfly the app icon is cut from, set in the surrounding text colour.
 *
 * It doubles as the pull-to-refresh indicator: it stretches while you pull and settles
 * back on a spring, and it breathes gently while a refresh runs. With motion reduced
 * it holds still.
 */
@Composable
fun MeloMark(
    refreshing: Boolean,
    pullFraction: () -> Float,
    animate: Boolean,
    height: Dp,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    val reduced = LocalReducedMotion.current || !animate
    val pathData = stringResource(R.string.aham_mark_path)
    val path = remember(pathData) { PathParser().parsePathString(pathData).toPath() }

    val breathe by animateFloatAsState(
        targetValue = if (refreshing && !reduced) 1.05f else 1f,
        animationSpec = if (reduced) tween(0) else spring(dampingRatio = 0.55f, stiffness = 220f),
        label = "markBreathe",
    )
    val pull by animateFloatAsState(
        targetValue = if (reduced) 0f else pullFraction().coerceIn(0f, 1f),
        animationSpec = tween(120, easing = FastOutSlowInEasing),
        label = "markPull",
    )

    val top = MaterialTheme.colorScheme.onSurface
    val bottom = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f)
    val labelling = if (contentDescription != null) {
        Modifier.semantics { this.contentDescription = contentDescription }
    } else Modifier

    Canvas(modifier.height(height).aspectRatio(MarkAspect).then(labelling)) {
        val fit = min(size.width * 0.92f / MarkWidthUnits, size.height * MarkFill / MarkHeightUnits)
        val scale = fit * breathe
        val stretch = 1f + pull * 0.22f
        val drawnWidth = MarkUnits * scale
        val drawnHeight = MarkUnits * scale * stretch
        val left = size.width / 2f - drawnWidth / 2f
        val topOffset = size.height / 2f - drawnHeight / 2f
        withTransform({
            translate(left, topOffset)
            scale(scale, scale * stretch, Offset.Zero)
        }) {
            drawPath(
                path = path,
                brush = Brush.verticalGradient(
                    colors = listOf(top, bottom),
                    startY = 50f - MarkHeightUnits / 2f,
                    endY = 50f + MarkHeightUnits / 2f,
                ),
            )
        }
    }
}
