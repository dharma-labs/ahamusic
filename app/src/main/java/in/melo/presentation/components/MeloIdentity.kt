package `in`.melo.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.melo.R
import kotlin.math.cos
import kotlin.math.sin

/** The record is decorative and static; it never competes with album artwork. */
@Composable
fun MeloRecord(modifier: Modifier = Modifier) {
    val ink = MaterialTheme.colorScheme.onSurface
    val grooves = MaterialTheme.colorScheme.outlineVariant
    Canvas(modifier.clearAndSetSemantics {}) {
        val radius = size.minDimension / 2f
        val center = Offset(size.width / 2f, size.height / 2f)
        for (ring in 4..12) {
            drawCircle(grooves, radius * ring / 12.5f, center, style = Stroke(1.dp.toPx()))
        }
        for (ring in 5..11) {
            val count = ring * 8
            for (dot in 0 until count) {
                val angle = dot * 2 * Math.PI / count
                val r = radius * ring / 12f
                drawCircle(ink.copy(alpha = if (dot % 8 < 4) 0.65f else 0.18f), radius * 0.009f,
                    Offset(center.x + (cos(angle) * r).toFloat(), center.y + (sin(angle) * r).toFloat()))
            }
        }
        drawCircle(ink, radius * 0.22f, center, style = Stroke(1.dp.toPx()))
        drawCircle(ink, radius * 0.035f, center)
    }
}

@Composable
fun MeloWordmark(modifier: Modifier = Modifier) {
    // The lockup is a dot-matrix wordmark, in the spirit of Nothing's type. The signature
    // sits under it in the same face, one step smaller, so the page says whose app this is.
    Column(modifier) {
        Text(
            text = stringResource(R.string.aham_lockup),
            color = MaterialTheme.colorScheme.onSurface,
            fontFamily = `in`.melo.ui.theme.DotMatrixFamily,
            fontSize = 20.sp, lineHeight = 23.sp,
            fontWeight = FontWeight.Bold, letterSpacing = 2.sp, maxLines = 1,
        )
        Text(
            text = stringResource(R.string.aham_signature),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontFamily = `in`.melo.ui.theme.DotMatrixFamily,
            fontSize = 9.sp, lineHeight = 12.sp,
            fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp, maxLines = 1,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

@Composable
fun ListeningHomeHeader(title: String? = null) {
    Text(
        text = title ?: stringResource(R.string.melo_home_compact_title),
        modifier = Modifier.fillMaxWidth().padding(horizontal = `in`.melo.ui.theme.MeloLayout.PageGutter),
        style = androidx.compose.material3.MaterialTheme.typography.headlineSmall,
        fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
    )
}
