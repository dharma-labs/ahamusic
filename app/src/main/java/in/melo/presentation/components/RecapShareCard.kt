/*
 * The recap as a picture you can send.
 *
 * Unlike the lyrics card, which is drawn on a software canvas, this one is the deck's own Compose
 * UI recorded into a graphics layer: the numbers, the sleeves and the type are already laid out for
 * the screen, and a card built from a second copy of them drifts apart as soon as either changes.
 * The copy is composed at its export size and clipped to nothing, so what leaves the phone is what
 * the deck shows.
 */
package `in`.melo.presentation.components

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImagePainter
import `in`.melo.R
import `in`.melo.data.ListeningPersona
import `in`.melo.data.RecapItem
import `in`.melo.data.RecapStats
import `in`.melo.ui.theme.ArtworkPalette
import `in`.melo.ui.theme.DotMatrixFamily
import `in`.melo.ui.theme.GoogleSansRounded
import java.io.File
import java.text.NumberFormat
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The card's canvas, in its own pixels. A story frame is exactly this shape. */
private const val CARD_WIDTH_PX = 1080f
private const val CARD_HEIGHT_PX = 1920f

/** One pixel of the card, told in the units of the screen it is being built on. */
@Composable
fun recapPx(px: Float): Dp {
    val density = LocalDensity.current
    return with(density) { (px / density.density).dp }
}

/**
 * One pixel of the card's type, told as a text size. Type is measured in sp, which the screen
 * grows by the listener's own text size, and a card that came out differently for two people
 * would not be the card.
 */
@Composable
fun recapFontPx(px: Float): TextUnit {
    val density = LocalDensity.current
    val scale = density.fontScale.takeIf { it > 0f } ?: 1f
    return with(density) { (px / density.density / scale).sp }
}

/** Past ten hours the deck counts hours: "1,240 minutes" is not a figure anyone holds in their head. */
private const val HOURS_FROM_MINUTES = 600L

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

/**
 * Draws what it holds into [layer], and then draws that layer, so the recorded frame is one the
 * compositor really built rather than a display list nothing ever asked for.
 */
fun Modifier.recapCardCapture(layer: GraphicsLayer): Modifier = drawWithContent {
    val bounds = IntSize(size.width.toInt(), size.height.toInt())
    layer.record(bounds) { this@drawWithContent.drawContent() }
    drawLayer(layer)
}

/**
 * The shareable card: the period's minutes above, the artist that held them, the tracks behind
 * that, and the mark. [onArtworkState] reports each sleeve once it has settled, loaded or not, so
 * the deck can wait for them instead of exporting a card of placeholders.
 */
@Composable
fun RecapExportCard(
    stats: RecapStats,
    periodLabel: String,
    palette: ArtworkPalette,
    onArtworkState: (String, Boolean) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
) {
    val number = stringResource(R.string.recap_number_one)
    val tracks = stringResource(R.string.recap_top_tracks)
    val hero = recapHero(stats)
    val tint = recapTint(palette)
    val counted = stringResource(R.string.recap_plays, stats.plays) + " · " +
        stringResource(R.string.recap_artists, stats.artists) +
        stats.persona?.let { " · " + stringResource(R.string.recap_persona, recapPersonaBand(it)) }.orEmpty()
    Box(
        modifier = modifier
            .requiredWidth(recapPx(CARD_WIDTH_PX))
            .requiredHeight(recapPx(CARD_HEIGHT_PX))
            .clip(CardShape)
            .background(palette.background),
    ) {
        // Drawn at a fixed phase from the period's own name: the same period always leaves the
        // phone in the same light, and a month looks nothing like a year.
        AhamScenery(
            style = Scenery.Thermal,
            tint = tint,
            seed = periodLabel.hashCode().toLong(),
            drift = 0f,
            // The mark is the card's atmosphere; the footer lockup is the one meant to be read.
            markAlpha = 0.55f,
            modifier = Modifier.matchParentSize(),
        )
        // The scene is a backdrop, not a background: the type never sits on bare light.
        Box(
            Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            palette.background.copy(alpha = 0.34f),
                            palette.background.copy(alpha = 0.58f),
                            palette.background.copy(alpha = 0.88f),
                        ),
                    ),
                ),
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = recapPx(92f), vertical = recapPx(80f)),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(
                    stringResource(R.string.recap_title),
                    fontFamily = DotMatrixFamily,
                    color = palette.accent,
                    fontSize = recapFontPx(43f),
                    fontWeight = FontWeight.Medium,
                )
                Spacer(Modifier.height(recapPx(14f)))
                Text(periodLabel, color = palette.onBackgroundVariant, fontSize = recapFontPx(31f))
            }

            Column {
                Text(
                    hero.first,
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.Bold,
                    color = palette.onBackground,
                    fontSize = recapFontPx(182f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(hero.second, color = palette.onBackgroundVariant, fontSize = recapFontPx(37f))
                Spacer(Modifier.height(recapPx(26f)))
                Text(counted, color = palette.onBackground, fontSize = recapFontPx(33f))
            }

            stats.topArtists.firstOrNull()?.let { top ->
                Column(verticalArrangement = Arrangement.spacedBy(recapPx(22f))) {
                    Text(number, color = palette.accent, fontSize = recapFontPx(31f))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(recapPx(32f)),
                    ) {
                        RecapCardSleeve(top.artworkUrl, 170f, palette, onArtworkState)
                        Column {
                            Text(
                                top.name,
                                fontFamily = GoogleSansRounded,
                                fontWeight = FontWeight.Bold,
                                color = palette.onBackground,
                                fontSize = recapFontPx(52f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(recapPx(10f)))
                            Text(
                                stringResource(R.string.recap_started, top.plays),
                                color = palette.onBackgroundVariant,
                                fontSize = recapFontPx(31f),
                            )
                        }
                    }
                }
            }

            if (stats.topTracks.isNotEmpty()) {
                RecapCardList(tracks, stats.topTracks, palette, onArtworkState)
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(recapPx(28f)),
            ) {
                AhamMark(tint.cool, tint.warm, recapPx(78f), halo = true)
                Column(verticalArrangement = Arrangement.spacedBy(recapPx(6f))) {
                    Text(
                        BRAND,
                        fontFamily = DotMatrixFamily,
                        color = palette.onBackground,
                        fontSize = recapFontPx(33f),
                        letterSpacing = recapFontPx(9f),
                    )
                    Text(
                        stringResource(R.string.recap_card_footer),
                        color = palette.onBackgroundVariant,
                        fontSize = recapFontPx(25f),
                    )
                }
            }
        }
    }
}

private const val BRAND = "AHAM MUSIC"
private val CardShape = RoundedCornerShape(64f.dp)

/** Five of them, ranked, each with the sleeve it was listened to behind. */
@Composable
private fun RecapCardList(
    label: String,
    items: List<RecapItem>,
    palette: ArtworkPalette,
    onArtworkState: (String, Boolean) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(recapPx(24f))) {
        Text(label, color = palette.accent, fontSize = recapFontPx(31f))
        items.forEachIndexed { index, item ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(recapPx(24f))) {
                Text(
                    "${index + 1}",
                    fontFamily = DotMatrixFamily,
                    color = palette.onBackgroundVariant,
                    fontSize = recapFontPx(32f),
                    modifier = Modifier.width(recapPx(44f)),
                )
                RecapCardSleeve(item.artworkUrl, 88f, palette, onArtworkState)
                Column(Modifier.weight(1f)) {
                    Text(
                        item.name,
                        fontFamily = GoogleSansRounded,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.onBackground,
                        fontSize = recapFontPx(38f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        stringResource(R.string.recap_started, item.plays),
                        color = palette.onBackgroundVariant,
                        fontSize = recapFontPx(28f),
                    )
                }
            }
        }
    }
}

@Composable
private fun RecapCardSleeve(
    url: String?,
    sizePx: Float,
    palette: ArtworkPalette,
    onArtworkState: (String, Boolean) -> Unit,
) {
    val shape = RoundedCornerShape(recapPx(sizePx * 0.075f))
    Box(Modifier.size(recapPx(sizePx)).clip(shape).background(palette.divider)) {
        SmartImage(
            model = url,
            contentDescription = null,
            modifier = Modifier.size(recapPx(sizePx)),
            shape = shape,
            contentScale = ContentScale.Crop,
            allowHardware = false,
            crossfadeDurationMillis = 0,
            placeholderModel = null,
            placeHolderBackgroundColor = palette.divider,
            onState = { state -> if (url != null) onArtworkState(url, state !is AsyncImagePainter.State.Loading) },
        )
    }
}

/** The band of day, in the listener's own words rather than an hour. */
@Composable
fun recapPersonaBand(persona: ListeningPersona): String = stringResource(
    when (persona) {
        ListeningPersona.LateNight -> R.string.recap_band_late_night
        ListeningPersona.Dawn -> R.string.recap_band_dawn
        ListeningPersona.Morning -> R.string.recap_band_morning
        ListeningPersona.Afternoon -> R.string.recap_band_afternoon
        ListeningPersona.Evening -> R.string.recap_band_evening
        ListeningPersona.Night -> R.string.recap_band_night
    },
)

/** The card's bytes, into the folder the FileProvider already shares. */
internal suspend fun writeRecapImage(context: Context, card: Bitmap): File? = withContext(Dispatchers.IO) {
    runCatching {
        val folder = File(context.cacheDir, "shared").apply { mkdirs() }
        File(folder, "aham-recap.png").also { file ->
            file.outputStream().use { card.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }.getOrNull()
}

/**
 * [card] handed to another app. The share folder is what the FileProvider already serves, so no
 * permission is asked of the listener and nothing is written where a gallery would pick it up.
 */
internal suspend fun shareRecapCard(context: Context, card: Bitmap): Boolean {
    val file = writeRecapImage(context, card) ?: return false
    val intent = shareFileIntent(context, file, IMAGE_MIME) ?: return false
    return runCatching {
        context.startActivity(
            Intent.createChooser(intent, context.getString(R.string.recap_title))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        true
    }.getOrDefault(false)
}

internal fun formatRecapCount(value: Long): String = NumberFormat.getNumberInstance(Locale.getDefault()).format(value)
