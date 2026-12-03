/*
 * The recap card, drawn on a software canvas.
 *
 * One painter, three uses: the PNG that leaves the phone, every frame of the MP4, and the card held
 * up in the share sheet. A card captured from the screen would carry the deck's density, the
 * listener's text size and wherever the pager had got to; this is 1080×1920 on every phone, and the
 * clip and the still are the same drawing at two different moments.
 *
 * Time is an argument, not a state. [RecapCardPainter.render] is asked for the card at a moment and
 * answers, which lets the exporter pull frames on its own clock and a still pass the finished one.
 */
package `in`.melo.presentation.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import `in`.melo.R
import java.text.NumberFormat
import java.util.Locale
import java.util.Random
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** A story frame, exactly. */
internal const val RECAP_CARD_W = 1080
internal const val RECAP_CARD_H = 1920

/** The clip's length: long enough to read the card, short enough that no story trims it. */
internal const val RECAP_CLIP_MS = 6000L

/** Everything the card says, already in the listener's language. */
internal class RecapCardData(
    val title: String,
    val periodLabel: String,
    val heroValue: Long,
    val heroUnit: String,
    val statLine: String,
    val personaLine: String?,
    val leadLabel: String,
    val lead: RecapCardItem?,
    val listLabel: String,
    val list: List<RecapCardItem>,
    val footerLine: String,
    /** How the app tells how often something was started, with %1$d in it. */
    val playsTemplate: String,
    /** The page's own colours: the card is tinted by the sleeve it was read from. */
    val ground: Int,
    val accent: Int,
    val warm: Int,
    val ink: Int,
    val inkDim: Int,
    /** Which bundled backdrop to wear, and which scene to draw when it isn't there. */
    val backdropRes: Int,
)

internal class RecapCardItem(val name: String, val plays: Int, val artworkUrl: String?, var art: Bitmap? = null)

/** The card's faces. Inter for the figures, Doto for the brand, off the same files the app uses. */
internal class CardFaces(private val context: Context) {
    fun title(color: Int, size: Float, tracking: Float = 0.24f) = paint(dots, size, color, tracking)
    fun number(size: Float, color: Int, tracking: Float = -0.03f) = paint(bold, size, color, tracking)
    fun caps(size: Float, color: Int) = paint(medium, size, color, 0.16f)
    /** Which of the card's three faces a line is set in. */
    fun body(size: Float, color: Int, weight: Int = REGULAR) = paint(
        when (weight) {
            BOLD -> bold
            SEMI -> semi
            else -> sans
        },
        size,
        color,
        0f,
    )

    private val sans = font(R.font.inter_regular, Typeface.SANS_SERIF)
    private val medium = font(R.font.inter_medium, Typeface.SANS_SERIF)
    private val semi = font(R.font.inter_semibold, Typeface.SANS_SERIF)
    private val bold = font(R.font.inter_bold, Typeface.DEFAULT_BOLD)
    private val dots = font(R.font.doto_variable, Typeface.DEFAULT_BOLD)

    private fun paint(face: Typeface, size: Float, color: Int, tracking: Float) =
        Paint(Paint.ANTI_ALIAS_FLAG or Paint.LINEAR_TEXT_FLAG).apply {
            typeface = face
            textSize = size
            this.color = color
            letterSpacing = tracking
        }

    private fun font(id: Int, fallback: Typeface): Typeface =
        runCatching { ResourcesCompat.getFont(context, id) }.getOrNull() ?: fallback
}

/**
 * The card, laid out, ready to draw at any moment of its six seconds.
 *
 * Not thread-safe: it reuses its paints. One instance per drawing thread, which is how both the
 * exporter and the share sheet use it.
 */
internal class RecapCardPainter private constructor(
    private val data: RecapCardData,
    private val photo: Bitmap?,
    private val veil: Bitmap,
    private val heroSize: Float,
    private val faces: CardFaces,
    private val mark: Drawable?,
) {
    val width: Int get() = RECAP_CARD_W
    val height: Int get() = RECAP_CARD_H

    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val clip = Path()
    private val rect = RectF()

    /** The card at [timeMs], into [into] when given. */
    fun render(timeMs: Long, into: Bitmap? = null): Bitmap {
        val bitmap = into ?: Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        drawOn(Canvas(bitmap), timeMs)
        return bitmap
    }

    fun drawOn(canvas: Canvas, timeMs: Long) {
        drawBackdrop(canvas, timeMs)
        canvas.drawBitmap(veil, 0f, 0f, bitmapPaint)
        drawSweep(canvas, timeMs)
        drawHeader(canvas, timeMs)
        drawHero(canvas, timeMs)
        drawLead(canvas, timeMs)
        drawList(canvas, timeMs)
        drawFooter(canvas, timeMs)
    }

    // ── the frame ────────────────────────────────────────────────────────────

    /**
     * The picture, held a little wider than the frame so it never shows an edge. Everything that
     * does not move — the scrim, the pool of light, the vignette, the grain — is baked into [veil],
     * so a frame costs two bitmap draws rather than a thousand dots and four gradients.
     */
    private fun drawBackdrop(canvas: Canvas, timeMs: Long) {
        val t = (timeMs.toFloat() / RECAP_CLIP_MS).coerceIn(0f, 1f)
        val picture = photo
        if (picture == null) {
            drawProcedural(canvas, t)
            return
        }
        val cover = maxOf(width.toFloat() / picture.width, height.toFloat() / picture.height)
        val scale = cover * (BASE_SCALE - SETTLE * t)
        val dx = width / 2f + sin(t * TURNS) * DRIFT_X
        val dy = height / 2f - t * DRIFT_Y
        val matrix = Matrix().apply {
            setScale(scale, scale)
            postTranslate(dx - picture.width * scale / 2f, dy - picture.height * scale / 2f)
        }
        canvas.drawBitmap(picture, matrix, bitmapPaint)
    }

    /**
     * The same frame without a picture: the page's colours, the mark flying in the middle of them.
     * A fork that deletes the bundled artwork gets this instead of a blank card.
     */
    private fun drawProcedural(canvas: Canvas, t: Float) {
        val ground = data.ground
        fill.shader = LinearGradient(
            0f, 0f, 0f, height.toFloat(),
            intArrayOf(ground, blend(ground, data.accent, 0.16f), ground),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), fill)
        fill.shader = null
        blob(canvas, width * 0.50f, height * 0.30f, width * 0.62f, data.accent, 74)
        blob(canvas, width * 0.34f, height * 0.35f, width * 0.30f, data.warm, 84)
        blob(canvas, width * 0.72f, height * 0.26f, width * 0.26f, data.warm, 64)
        blob(canvas, width * 0.50f, height * (0.66f + 0.02f * sin(t * TURNS)), width * 0.50f, data.accent, 38)
        val drawn = mark ?: return
        val side = width * 0.40f
        val cy = height * 0.30f + sin(t * TURNS) * 10f
        drawn.setBounds(
            ((width - side) / 2f).roundToInt(), (cy - side / 2f).roundToInt(),
            ((width + side) / 2f).roundToInt(), (cy + side / 2f).roundToInt(),
        )
        drawn.alpha = 110
        drawn.draw(canvas)
    }

    private fun blob(canvas: Canvas, cx: Float, cy: Float, r: Float, color: Int, alpha: Int) {
        val a = alpha.coerceIn(0, 255)
        glow.shader = RadialGradient(
            cx, cy, r,
            intArrayOf(Color.argb(a, Color.red(color), Color.green(color), Color.blue(color)), Color.TRANSPARENT),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, r, glow)
        glow.shader = null
    }

    /** The light that passes down the frame once the figure has landed. */
    private fun drawSweep(canvas: Canvas, timeMs: Long) {
        val at = eased(timeMs, SWEEP_FROM, SWEEP_TO)
        if (at <= 0f || at >= 1f) return
        val y = -420f + at * (height + 420f)
        fill.shader = LinearGradient(
            0f, y, 0f, y + 460f,
            intArrayOf(Color.TRANSPARENT, Color.argb(22, 255, 255, 255), Color.TRANSPARENT),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, y, width.toFloat(), y + 460f, fill)
        fill.shader = null
    }

    // ── the type ─────────────────────────────────────────────────────────────

    private fun drawHeader(canvas: Canvas, timeMs: Long) {
        drawText(canvas, data.title, MARGIN, TITLE_BASELINE, faces.title(data.accent, 44f), eased(timeMs, TITLE_FROM, TITLE_TO))
        drawText(canvas, data.periodLabel, MARGIN, PERIOD_BASELINE, faces.body(32f, data.inkDim), eased(timeMs, PERIOD_FROM, PERIOD_TO))
    }

    private fun drawHero(canvas: Canvas, timeMs: Long) {
        val at = eased(timeMs, HERO_FROM, HERO_TO)
        if (at <= 0f) return
        val number = faces.number(heroSize, data.ink)
        val text = formatRecapCount((data.heroValue * at).roundToInt().toLong())
        // The count grows digits as it climbs. Anchoring it on the width of the final figure keeps
        // it still; centring on the text itself would shake it every time a digit arrived.
        val final = number.measureText(formatRecapCount(data.heroValue))
        val box = minOf(width - MARGIN * 2f, maxOf(final, number.measureText(text)))
        drawText(canvas, text, MARGIN + (box - number.measureText(text)) / 2f, HERO_BASELINE, number, at, rise = 0f)
        drawText(canvas, data.heroUnit, MARGIN, UNIT_BASELINE, faces.body(38f, data.inkDim), eased(timeMs, UNIT_FROM, UNIT_TO), span = box)
        drawText(canvas, data.statLine, MARGIN, STAT_BASELINE, faces.body(34f, data.ink, SEMI), eased(timeMs, STAT_FROM, STAT_TO))
        data.personaLine?.let {
            drawText(canvas, it, MARGIN, PERSONA_BASELINE, faces.body(34f, data.accent), eased(timeMs, PERSONA_FROM, PERSONA_TO))
        }
        val rule = eased(timeMs, RULE_FROM, RULE_TO)
        if (rule > 0f) {
            stroke.strokeWidth = 2f
            stroke.color = Color.argb((46 * rule).roundToInt(), Color.red(data.ink), Color.green(data.ink), Color.blue(data.ink))
            canvas.drawLine(MARGIN, RULE_Y, MARGIN + (width - MARGIN * 2f) * rule, RULE_Y, stroke)
        }
    }

    private fun drawLead(canvas: Canvas, timeMs: Long) {
        val top = data.lead ?: return
        val at = eased(timeMs, LEAD_FROM, LEAD_TO)
        if (at <= 0f) return
        drawText(canvas, data.leadLabel, MARGIN, LEAD_LABEL_BASELINE, faces.caps(27f, data.accent), at)
        drawArt(canvas, top.art, MARGIN, LEAD_ART_TOP, LEAD_ART_SIZE, eased(timeMs, LEAD_ART_FROM, LEAD_ART_TO), LEAD_ART_RADIUS)
        val textX = MARGIN + LEAD_ART_SIZE + LEAD_GUTTER
        val room = width - MARGIN - textX
        val name = faces.body(48f, data.ink, BOLD)
        val rows = wrap(top.name, name, room).take(2)
        var baseline = LEAD_NAME_BASELINE + (rows.size - 1) * LEAD_NAME_LEAD
        rows.forEach { row ->
            drawText(canvas, row, textX, baseline, name, at, rise = (baseline - LEAD_NAME_BASELINE))
            baseline -= LEAD_NAME_LEAD
        }
        drawText(canvas, plays(top), textX, LEAD_PLAYS_BASELINE, faces.body(30f, data.inkDim), at, room)
    }

    private fun drawList(canvas: Canvas, timeMs: Long) {
        if (data.list.isEmpty()) return
        drawText(canvas, data.listLabel, MARGIN, LIST_LABEL_BASELINE, faces.caps(27f, data.accent), eased(timeMs, LIST_FROM, LIST_TO))
        data.list.take(LIST_ROWS).forEachIndexed { index, item ->
            val at = eased(timeMs, LIST_ROW_FROM + index * LIST_ROW_STEP, LIST_ROW_TO + index * LIST_ROW_STEP)
            if (at <= 0f) return@forEachIndexed
            val top = LIST_TOP + index * LIST_PITCH
            // The rank leads the row rather than trailing it: a number out at the right margin
            // belongs to nothing, and the listener reads a chart from its place, not its total.
            val artX = MARGIN + LIST_RANK_W
            drawText(canvas, "${index + 1}", MARGIN + 6f, top + LIST_RANK_OFFSET, faces.number(38f, data.accent, 0f), at)
            drawArt(canvas, item.art, artX, top, LIST_ART_SIZE, at, LIST_ART_RADIUS)
            val textX = artX + LIST_ART_SIZE + LIST_GUTTER
            val room = width - MARGIN - textX
            drawText(canvas, item.name, textX, top + LIST_NAME_OFFSET, faces.body(34f, data.ink, SEMI), at, room)
            drawText(canvas, plays(item), textX, top + LIST_PLAYS_OFFSET, faces.body(26f, data.inkDim), at, room)
        }
    }

    private fun drawFooter(canvas: Canvas, timeMs: Long) {
        val at = eased(timeMs, FOOTER_FROM, FOOTER_TO)
        if (at <= 0f) return
        val side = FOOTER_MARK
        blob(canvas, MARGIN + side / 2f, FOOTER_BASELINE - side / 2f, side * 1.1f, data.accent, (70 * at).roundToInt())
        mark?.let {
            it.setBounds(MARGIN.roundToInt(), (FOOTER_BASELINE - side).roundToInt(), (MARGIN + side).roundToInt(), FOOTER_BASELINE.roundToInt())
            it.alpha = (at * 255f).roundToInt()
            it.draw(canvas)
        }
        val x = MARGIN + side + FOOTER_GUTTER
        drawText(canvas, BRAND, x, FOOTER_WORD_BASELINE, faces.title(data.ink, 34f, 0.30f), at)
        drawText(canvas, data.footerLine, x, FOOTER_NOTE_BASELINE, faces.body(25f, data.inkDim), at)
    }

    private fun plays(item: RecapCardItem): String = String.format(Locale.getDefault(), data.playsTemplate, item.plays)

    // ── brushes ──────────────────────────────────────────────────────────────

    /**
     * [text] at its baseline, faded in over [at]. [span] centres it inside that width from [x],
     * [room] cuts it off with an ellipsis, and [rise] is how far it still has left to climb.
     */
    private fun drawText(
        canvas: Canvas,
        text: String,
        x: Float,
        y: Float,
        paint: Paint,
        at: Float,
        room: Float = 0f,
        span: Float = 0f,
        rise: Float = RISE,
    ) {
        if (at <= 0f || text.isEmpty()) return
        val cut = if (room > 0f && paint.measureText(text) > room) ellipsise(text, paint, room) else text
        val wide = paint.measureText(cut)
        val left = when {
            span > 0f -> x + (span - wide) / 2f
            else -> x
        }
        paint.alpha = (at * 255f).roundToInt()
        canvas.drawText(cut, left, y - (1f - at) * rise, paint)
    }

    /** A sleeve, clipped to its corner, arriving as it grows into place. */
    private fun drawArt(canvas: Canvas, art: Bitmap?, x: Float, y: Float, side: Float, at: Float, radius: Float) {
        if (at <= 0f) return
        rect.set(x, y, x + side, y + side)
        fill.shader = null
        if (art == null) {
            fill.color = Color.argb((at * 46f).roundToInt(), 255, 255, 255)
            canvas.drawRoundRect(rect, radius, radius, fill)
            return
        }
        val save = canvas.save()
        clip.reset()
        clip.addRoundRect(rect, radius, radius, Path.Direction.CW)
        canvas.clipPath(clip)
        val shader = BitmapShader(art, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        val scale = maxOf(side / art.width, side / art.height) * (0.92f + 0.08f * at)
        shader.setLocalMatrix(Matrix().apply {
            setScale(scale, scale)
            postTranslate(x + (side - art.width * scale) / 2f, y + (side - art.height * scale) / 2f)
        })
        fill.shader = shader
        fill.color = Color.WHITE
        fill.alpha = (at * 255f).roundToInt()
        canvas.drawRect(rect, fill)
        canvas.restoreToCount(save)
        fill.shader = null
    }

    private fun wrap(text: String, paint: Paint, room: Float): List<String> {
        val out = mutableListOf<String>()
        var rest = text.trim()
        while (rest.isNotEmpty()) {
            val fit = paint.breakText(rest, true, room, null)
            if (fit <= 0) {
                out += rest
                break
            }
            val space = rest.lastIndexOf(' ', fit - 1)
            val take = if (space > 0 && fit < rest.length) space else fit
            out += rest.substring(0, take).trimEnd()
            rest = rest.substring(take).trimStart()
        }
        return out.filter { it.isNotEmpty() }.ifEmpty { listOf("") }
    }

    private fun ellipsise(text: String, paint: Paint, room: Float): String {
        val fit = paint.breakText(text, true, room - paint.measureText("…"), null)
        return text.take(fit.coerceAtLeast(0)).trimEnd() + "…"
    }

    private fun blend(color: Int, other: Int, t: Float): Int = Color.argb(
        Color.alpha(color),
        (Color.red(color) + (Color.red(other) - Color.red(color)) * t).roundToInt().coerceIn(0, 255),
        (Color.green(color) + (Color.green(other) - Color.green(color)) * t).roundToInt().coerceIn(0, 255),
        (Color.blue(color) + (Color.blue(other) - Color.blue(color)) * t).roundToInt().coerceIn(0, 255),
    )

    /** Out-cubic: everything arrives the way a finger lifting off a screen leaves things. */
    private fun eased(timeMs: Long, from: Long, to: Long): Float {
        if (to <= from) return if (timeMs >= to) 1f else 0f
        val t = ((timeMs - from).toFloat() / (to - from)).coerceIn(0f, 1f)
        return 1f - (1f - t) * (1f - t) * (1f - t)
    }

    companion object {
        /** The card, with its picture decoded and its veil baked. Sleeves come attached to [data]. */
        fun build(context: Context, data: RecapCardData, faces: CardFaces): RecapCardPainter {
            val photo = runCatching {
                context.resources.openRawResource(data.backdropRes).use { BitmapFactory.decodeStream(it) }
            }.getOrNull()
            val hero = heroSizeFor(faces, data)
            return RecapCardPainter(data, photo, bakeVeil(data, photo, hero), hero, faces, mark(context))
        }

        /** The biggest figure the card's width can hold. */
        private fun heroSizeFor(faces: CardFaces, data: RecapCardData): Float {
            val text = formatRecapCount(data.heroValue)
            for (size in HERO_LADDER) {
                if (faces.number(size, Color.WHITE).measureText(text) <= RECAP_CARD_W - MARGIN * 2f) return size
            }
            return HERO_LADDER.last()
        }

        private fun mark(context: Context): Drawable? = runCatching {
            ResourcesCompat.getDrawable(context.resources, R.drawable.ic_aham_dots, null)?.mutate()
        }.getOrNull()

        /** Scrim, light, vignette and grain, once, on a layer of its own. */
        private fun bakeVeil(data: RecapCardData, photo: Bitmap?, hero: Float): Bitmap {
            val bitmap = Bitmap.createBitmap(RECAP_CARD_W, RECAP_CARD_H, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            val ground = data.ground
            fun shade(alpha: Float) = Color.argb((alpha * 255f).roundToInt(), Color.red(ground), Color.green(ground), Color.blue(ground))
            if (photo != null) {
                paint.shader = LinearGradient(
                    0f, 0f, 0f, RECAP_CARD_H.toFloat(),
                    intArrayOf(shade(0.48f), shade(0.58f), shade(0.74f), shade(0.90f)),
                    floatArrayOf(0f, 0.34f, 0.68f, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawRect(0f, 0f, RECAP_CARD_W.toFloat(), RECAP_CARD_H.toFloat(), paint)
            } else {
                paint.shader = LinearGradient(
                    0f, 0f, 0f, RECAP_CARD_H.toFloat(),
                    intArrayOf(shade(0.00f), shade(0.18f), shade(0.42f)), floatArrayOf(0f, 0.55f, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawRect(0f, 0f, RECAP_CARD_W.toFloat(), RECAP_CARD_H.toFloat(), paint)
            }

            // A pool of the page's own colour under the figure, so the number never sits on photo.
            paint.shader = RadialGradient(
                RECAP_CARD_W * 0.5f, HERO_BASELINE - hero * 0.34f, RECAP_CARD_W * 0.70f,
                intArrayOf(shade(0.55f), shade(0.20f), Color.TRANSPARENT), floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawRect(0f, HERO_BASELINE - RECAP_CARD_W * 0.7f, RECAP_CARD_W.toFloat(), HERO_BASELINE + 80f, paint)

            // The vignette, so the frame reads as one object rather than a crop of someone's photo.
            paint.shader = RadialGradient(
                RECAP_CARD_W * 0.5f, RECAP_CARD_H * 0.42f, RECAP_CARD_H * 0.80f,
                intArrayOf(Color.TRANSPARENT, Color.argb(58, 0, 0, 0), Color.argb(140, 0, 0, 0)),
                floatArrayOf(0.55f, 0.85f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawRect(0f, 0f, RECAP_CARD_W.toFloat(), RECAP_CARD_H.toFloat(), paint)

            // Film grain, so the gradients don't band once an app has recompressed the card.
            val rnd = Random(data.periodLabel.hashCode().toLong() xor 0x51A7L)
            val dots = FloatArray(GRAIN * 2)
            repeat(GRAIN) { i ->
                dots[i * 2] = rnd.nextFloat() * RECAP_CARD_W
                dots[i * 2 + 1] = rnd.nextFloat() * RECAP_CARD_H
            }
            paint.shader = null
            paint.color = Color.argb(11, 255, 255, 255)
            paint.strokeWidth = 3f
            paint.strokeCap = Paint.Cap.ROUND
            canvas.drawPoints(dots, paint)
            return bitmap
        }
    }
}

private const val BRAND = "AHAM MUSIC"

private const val REGULAR = 0
private const val SEMI = 1
private const val BOLD = 2
// ── geometry, in the card's own pixels ───────────────────────────────────────
private const val MARGIN = 92f
private const val TITLE_BASELINE = 196f
private const val PERIOD_BASELINE = 258f
private const val HERO_BASELINE = 700f
private const val UNIT_BASELINE = 768f
private const val STAT_BASELINE = 872f
private const val PERSONA_BASELINE = 930f
private const val RULE_Y = 1010f
private const val LEAD_LABEL_BASELINE = 1092f
private const val LEAD_ART_TOP = 1128f
private const val LEAD_ART_SIZE = 176f
private const val LEAD_ART_RADIUS = 22f
private const val LEAD_GUTTER = 40f
private const val LEAD_NAME_BASELINE = 1200f
private const val LEAD_NAME_LEAD = 58f
private const val LEAD_PLAYS_BASELINE = 1274f
private const val LIST_LABEL_BASELINE = 1408f
private const val LIST_TOP = 1448f
private const val LIST_PITCH = 104f
private const val LIST_ROWS = 3
private const val LIST_ART_SIZE = 72f
private const val LIST_ART_RADIUS = 12f
private const val LIST_GUTTER = 30f
private const val LIST_RANK_W = 60f
private const val LIST_NAME_OFFSET = 36f
private const val LIST_PLAYS_OFFSET = 68f
private const val LIST_RANK_OFFSET = 56f
private const val FOOTER_MARK = 76f
private const val FOOTER_GUTTER = 28f
private const val FOOTER_BASELINE = 1852f
private const val FOOTER_WORD_BASELINE = 1836f
private const val FOOTER_NOTE_BASELINE = 1884f

/** How far a thing rises as it arrives. */
private const val RISE = 30f

/** The picture starts wide, settles, and walks a little all the way through. */
private const val BASE_SCALE = 1.14f
private const val SETTLE = 0.09f
private const val DRIFT_X = 26f
private const val DRIFT_Y = 44f
private const val TURNS = 1.6f
private const val GRAIN = 1500

private val HERO_LADDER = floatArrayOf(232f, 204f, 176f, 150f, 126f)

// ── the reveal, in milliseconds ──────────────────────────────────────────────
private const val TITLE_FROM = 120L
private const val TITLE_TO = 620L
private const val PERIOD_FROM = 260L
private const val PERIOD_TO = 700L
private const val HERO_FROM = 380L
private const val HERO_TO = 1450L
private const val UNIT_FROM = 1150L
private const val UNIT_TO = 1550L
private const val STAT_FROM = 1400L
private const val STAT_TO = 1800L
private const val PERSONA_FROM = 1600L
private const val PERSONA_TO = 2000L
private const val RULE_FROM = 1750L
private const val RULE_TO = 2200L
private const val LEAD_FROM = 2100L
private const val LEAD_TO = 2500L
private const val LEAD_ART_FROM = 2200L
private const val LEAD_ART_TO = 2700L
private const val LIST_FROM = 2900L
private const val LIST_TO = 3300L
private const val LIST_ROW_FROM = 3050L
private const val LIST_ROW_TO = 3450L
private const val LIST_ROW_STEP = 150L
private const val FOOTER_FROM = 3900L
private const val FOOTER_TO = 4400L
private const val SWEEP_FROM = 1500L
private const val SWEEP_TO = 4200L
