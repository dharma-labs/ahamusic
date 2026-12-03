/*
 * Getting the recap off the phone.
 *
 * Both outputs come out of the one painter in [RecapCardPainter]: the PNG is that drawing at the
 * moment everything has landed, and the MP4 is the same drawing at every moment of the clip. They
 * cannot drift apart, because there is only ever one of them.
 *
 * The video is the lyrics share's route — a picture held open for the clip's length with the card
 * painted over every frame — rather than a screen recording, so the file is the card and nothing
 * else: no status bar, no pager mid-swipe, and 1080×1920 that a story app takes as it is.
 */
package `in`.melo.presentation.components

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.annotation.OptIn
import androidx.compose.ui.graphics.toArgb
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import `in`.melo.R
import `in`.melo.data.RecapItem
import `in`.melo.data.RecapPeriod
import `in`.melo.data.RecapStats
import `in`.melo.ui.theme.ArtworkPalette
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.math.roundToInt

/**
 * The nine collected backdrops, by resource name, in the order the deck wears them.
 *
 * Looked up by name rather than by [in.melo.R] constant: the artwork is decorative and a fork is
 * asked to delete it, and a card should fall back to the light it draws for itself instead of
 * failing to build.
 */
private val BackdropNames = listOf(
    "recap_thermal", "recap_nightfall", "recap_fog", "recap_silk", "recap_eclipse",
    "recap_prism", "recap_sparkle", "recap_ghost", "recap_dawn",
)

/** Which picture a page of the deck sits on, or 0 when the artwork isn't in this build. */
internal fun recapBackdrop(context: Context, page: Int): Int {
    val name = BackdropNames[page.mod(BackdropNames.size)]
    return context.resources.getIdentifier(name, "drawable", context.packageName)
}

private var lastBackdrop = 0

/**
 * The next backdrop for a card that leaves the phone.
 *
 * An export moves on to a different picture each time rather than wearing the page it was read from:
 * a card sent twice should not be the same card twice. Returns 0 when the build carries no artwork,
 * which is the signal for the painter to draw its own light instead.
 */
internal fun recapNextBackdrop(context: Context): Int {
    val available = BackdropNames.mapNotNull { name ->
        context.resources.getIdentifier(name, "drawable", context.packageName).takeIf { it != 0 }
    }
    if (available.isEmpty()) return 0
    val pick = available.filter { it != lastBackdrop }.ifEmpty { available }.random()
    lastBackdrop = pick
    return pick
}

/** The layout a window is read as: a month is a dial, a year the poster, everything at once a marquee. */
internal fun recapLayoutFor(period: RecapPeriod): RecapLayout = when (period) {
    RecapPeriod.Month -> RecapLayout.Dial
    RecapPeriod.Year -> RecapLayout.Poster
    RecapPeriod.All -> RecapLayout.Marquee
}


/**
 * The card's words and colours, read off the deck's own numbers.
 *
 * The painter takes no resources of its own: every string arrives already translated, so a card made
 * on a French phone says French things without the drawing code knowing what language it is in.
 */
internal suspend fun buildRecapCard(
    context: Context,
    stats: RecapStats,
    periodLabel: String,
    palette: ArtworkPalette,
    heroValue: Long,
    heroUnit: String,
    arrangement: RecapLayout = RecapLayout.Poster,
    surface: RecapGround = RecapGround.Photo,
): RecapCardPainter = withContext(Dispatchers.Default) {
    val lead = stats.topArtists.firstOrNull()
    val tracks = stats.topTracks.take(3).toList()
    // Asked for up front, one after another: a card drawn while its sleeves are still arriving has
    // holes in it, and the export only happens once.
    val loaded = (listOfNotNull(lead) + tracks).mapNotNull(RecapItem::artworkUrl)
        .distinct().associateWith { loadArtwork(context, it) }
    fun of(item: RecapItem) = RecapCardItem(item.name, item.plays, item.artworkUrl, loaded[item.artworkUrl])
    // The dial's ring is the share of the window's plays held by the three tracks its bars go on to
    // draw — the same finding, told once as an arc and once as lengths.
    val listed = tracks.sumOf { it.plays }
    val share = if (stats.plays > 0) (listed * 100f / stats.plays).roundToInt() else 0
    val cells = listOf(
        RecapCardStat(
            formatRecapCount(heroValue),
            context.getString(if (stats.minutes >= HOURS_FROM_MINUTES) R.string.recap_cell_hours else R.string.recap_cell_minutes),
        ),
        RecapCardStat(formatRecapCount(stats.plays.toLong()), context.getString(R.string.recap_cell_plays)),
        RecapCardStat(formatRecapCount(stats.artists.toLong()), context.getString(R.string.recap_cell_artists)),
    )
    val data = RecapCardData(
        title = context.getString(R.string.recap_title),
        periodLabel = periodLabel,
        heroValue = heroValue,
        heroUnit = heroUnit,
        statLine = context.getString(R.string.recap_plays, stats.plays) + " · " +
            context.getString(R.string.recap_artists, stats.artists),
        personaLine = stats.persona?.let { context.getString(R.string.recap_persona, recapBandName(context, it)) },
        leadLabel = context.getString(R.string.recap_number_one),
        lead = lead?.let(::of),
        listLabel = context.getString(R.string.recap_top_tracks),
        list = tracks.map(::of),
        footerLine = context.getString(R.string.recap_card_footer),
        playsTemplate = context.getString(R.string.recap_started),
        ground = palette.background.toArgb(),
        accent = palette.accent.toArgb(),
        warm = 0xFFFFB35C.toInt(),
        ink = palette.onBackground.toArgb(),
        inkDim = palette.onBackgroundVariant.toArgb(),
        backdropRes = if (surface == RecapGround.Clear) 0 else recapNextBackdrop(context),
        surface = surface,
        arrangement = arrangement,
        ringFraction = if (stats.plays > 0) listed.toFloat() / stats.plays else 0f,
        ringLabel = context.getString(R.string.recap_ring_share, share),
        cells = cells,
    )
    RecapCardPainter.build(context, data, CardFaces(context))
}

// ── the still ───────────────────────────────────────────────────────────────

/** The card once every part of it has landed: what the PNG is, and the clip's last second. */
internal fun recapStill(painter: RecapCardPainter): Bitmap = painter.render(REST_MS)

/**
 * The card as a picture, [save]d to the gallery or handed to another app.
 *
 * Drawn off the main thread: a 1080×1920 card is a lot of type and a thousand and a half grains of
 * film, and the deck should not stutter while it is being made.
 */
internal suspend fun sendRecapImage(context: Context, painter: RecapCardPainter, label: String, save: Boolean): Boolean {
    val file = withContext(Dispatchers.Default) {
        val card = recapStill(painter)
        writeRecapCard(context, card)?.also { card.recycle() }
    } ?: return false
    return if (save) saveToGallery(context, file, label, video = false) else shareRecapFile(context, file, IMAGE_MIME)
}

/** The card's bytes, into the folder the FileProvider already serves. */
internal suspend fun writeRecapCard(context: Context, card: Bitmap): File? = withContext(Dispatchers.IO) {
    runCatching {
        val folder = File(context.cacheDir, SHARE_FOLDER).apply { mkdirs() }
        File(folder, IMAGE_FILE_NAME).also { file ->
            file.outputStream().use { card.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }.getOrNull()
}

// ── the clip ───────────────────────────────────────────────────────────────

/**
 * The card as six seconds of video: 1080×1920 at 30fps, H.264, silent.
 *
 * Silent on purpose. A recap is read, not listened to, and the song behind the numbers is someone
 * else's recording. Returns the file in the share folder, or null when nothing could be made.
 */
@OptIn(UnstableApi::class)
internal suspend fun exportRecapVideo(context: Context, painter: RecapCardPainter): File? {
    val folder = File(context.cacheDir, SHARE_FOLDER).apply { mkdirs() }
    val out = File(folder, CLIP_FILE_NAME)
    // The plate under the animation: the finished card, held for the clip's length. The overlay
    // paints over every frame of it, so all the plate has to do is set the frame's shape.
    val plate = File(folder, PLATE_FILE_NAME)
    val ready = withContext(Dispatchers.IO) {
        runCatching {
            val bitmap = painter.render(REST_MS)
            FileOutputStream(plate).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
            true
        }.getOrDefault(false)
    }
    if (!ready) return null
    val still = EditedMediaItem.Builder(
        MediaItem.Builder()
            .setUri(Uri.fromFile(plate))
            .setMimeType(MimeTypes.IMAGE_PNG)
            .setImageDurationMs(RECAP_CLIP_MS)
            .build(),
    )
        .setFrameRate(FRAME_RATE)
        .setEffects(Effects(emptyList(), listOf(fit(painter.width, painter.height))))
        .build()
    val composition = Composition.Builder(EditedMediaItemSequence.Builder(still).build())
        .setEffects(Effects(emptyList(), listOf(OverlayEffect(listOf(CardOverlay(painter))))))
        .build()
    return if (transform(context, composition, out)) out else null
}

/** The card as a clip, [save]d to the gallery or handed to another app. */
internal suspend fun sendRecapVideo(context: Context, painter: RecapCardPainter, label: String, save: Boolean): Boolean {
    val file = exportRecapVideo(context, painter) ?: return false
    return if (save) saveToGallery(context, file, label, video = true) else shareRecapFile(context, file, VIDEO_MIME)
}

/** The clip, handed to another app as a video. */
internal suspend fun shareRecapVideo(context: Context, file: File): Boolean = shareRecapFile(context, file, VIDEO_MIME)

@OptIn(UnstableApi::class)
private fun fit(width: Int, height: Int) =
    Presentation.createForWidthAndHeight(width, height, Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP)

/**
 * The card over every frame of the export. One bitmap, redrawn in place as the exporter asks for the
 * frame at a given moment; the redraw changes its contents, which is what tells the overlay to upload
 * it again.
 */
@OptIn(UnstableApi::class)
private class CardOverlay(private val painter: RecapCardPainter) : BitmapOverlay() {
    private val bitmap = Bitmap.createBitmap(painter.width, painter.height, Bitmap.Config.ARGB_8888)
    private var drawnAt = Long.MIN_VALUE

    override fun getBitmap(presentationTimeUs: Long): Bitmap {
        val ms = presentationTimeUs / 1000L
        if (ms != drawnAt) {
            bitmap.eraseColor(Color.BLACK)
            painter.drawOn(Canvas(bitmap), ms)
            drawnAt = ms
        }
        return bitmap
    }
}

@OptIn(UnstableApi::class)
private suspend fun transform(context: Context, composition: Composition, out: File): Boolean =
    withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { cont ->
            val transformer = Transformer.Builder(context)
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .setEncoderFactory(
                    DefaultEncoderFactory.Builder(context)
                        .setRequestedVideoEncoderSettings(
                            VideoEncoderSettings.Builder().setBitrate(CLIP_BITRATE).build(),
                        )
                        .build(),
                )
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        if (cont.isActive) cont.resume(true)
                    }

                    override fun onError(composition: Composition, exportResult: ExportResult, error: ExportException) {
                        Log.w(TAG, "recap clip export failed: ${error.errorCodeName}")
                        if (cont.isActive) cont.resume(false)
                    }
                })
                .build()
            out.delete()
            transformer.start(composition, out.path)
            // The sheet closed mid-export: stop encoding, on the thread it runs on.
            cont.invokeOnCancellation { Handler(Looper.getMainLooper()).post { transformer.cancel() } }
        }
    }

private suspend fun shareRecapFile(context: Context, file: File, mime: String): Boolean {
    val intent = shareFileIntent(context, file, mime) ?: return false
    return runCatching {
        context.startActivity(
            Intent.createChooser(intent, context.getString(R.string.recap_title))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        true
    }.getOrDefault(false)
}

private const val SHARE_FOLDER = "shared"
private const val IMAGE_FILE_NAME = "aham-recap.png"
private const val CLIP_FILE_NAME = "aham-recap.mp4"
private const val PLATE_FILE_NAME = "aham-recap-plate.png"
private const val FRAME_RATE = 30
private const val TAG = "RecapExport"

/** Past what a story app re-encodes 1080×1920 to, so the card's grain survives the upload. */
private const val CLIP_BITRATE = 10_000_000

/** Where the card sits once everything has arrived, and what the clip's last second holds. */
private const val REST_MS = 5_000L
