/*
 * The recap, in words and numbers.
 *
 * The card itself is drawn on a software canvas — see [RecapCardPainter] — so that the PNG, the MP4
 * and the preview are the same picture on every phone. What is left here is the shared vocabulary:
 * which figure a period leads with, how it is written out, and the band of day a listener is filed
 * under, told in their own words rather than an hour.
 */
package `in`.melo.presentation.components

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.melo.R
import `in`.melo.data.ListeningPersona
import `in`.melo.data.RecapStats
import java.text.NumberFormat
import java.util.Locale

/** Past ten hours the deck counts hours: "1,240 minutes" is not a figure anyone holds in their head. */
internal const val HOURS_FROM_MINUTES = 600L

/** One pixel of a fixed-size drawing, told in the units of the screen it is being built on. */
@Composable
fun recapPx(px: Float): Dp {
    val density = LocalDensity.current
    return with(density) { (px / density.density).dp }
}

/**
 * One pixel of a card's type, told as a text size. Type is measured in sp, which the screen grows by
 * the listener's own text size, and a card that came out differently for two people would not be the
 * same card.
 */
@Composable
fun recapFontPx(px: Float): TextUnit {
    val density = LocalDensity.current
    val scale = density.fontScale.takeIf { it > 0f } ?: 1f
    return with(density) { (px / density.density / scale).sp }
}

/** The number a recap leads with, and the word that belongs under it. */
@Composable
fun recapHero(stats: RecapStats): Pair<String, String> = recapHeroValue(stats).let { formatRecapCount(it.first) to it.second }

/** The same pair with the number still a number, so the deck can count up to it. */
@Composable
fun recapHeroValue(stats: RecapStats): Pair<Long, String> {
    val hours = stats.minutes >= HOURS_FROM_MINUTES
    return (if (hours) stats.minutes / 60L else stats.minutes) to
        stringResource(if (hours) R.string.recap_hours else R.string.recap_minutes)
}

/** The hero again, for the card catalogue, which is built off the main thread and has no composer. */
internal fun recapHeroValueOf(context: Context, stats: RecapStats): Pair<Long, String> {
    val hours = stats.minutes >= HOURS_FROM_MINUTES
    return (if (hours) stats.minutes / 60L else stats.minutes) to
        context.getString(if (hours) R.string.recap_hours else R.string.recap_minutes)
}

/** How a figure of minutes should be written: hours once there are enough of them to warrant it. */
internal fun recapMinutesFigure(context: Context, minutes: Long): Pair<Long, String> =
    if (minutes >= HOURS_FROM_MINUTES) minutes / 60L to context.getString(R.string.recap_hours)
    else minutes to context.getString(R.string.recap_minutes)

/** The band of day a listener falls in, as words. Used by the deck and by the card alike. */
internal fun recapBandName(context: Context, persona: ListeningPersona): String = context.getString(
    bandRes(persona),
)

@Composable
fun recapPersonaBand(persona: ListeningPersona): String = stringResource(bandRes(persona))

private fun bandRes(persona: ListeningPersona): Int = when (persona) {
    ListeningPersona.LateNight -> R.string.recap_band_late_night
    ListeningPersona.Dawn -> R.string.recap_band_dawn
    ListeningPersona.Morning -> R.string.recap_band_morning
    ListeningPersona.Afternoon -> R.string.recap_band_afternoon
    ListeningPersona.Evening -> R.string.recap_band_evening
    ListeningPersona.Night -> R.string.recap_band_night
}

internal fun formatRecapCount(value: Long): String = NumberFormat.getNumberInstance(Locale.getDefault()).format(value)
