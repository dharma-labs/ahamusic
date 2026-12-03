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
 *
 * Three arrangements, picked by the window being read, and four surfaces, picked by whoever asks
 * for the card. A month is a dial, a year is the poster, everything at once is a marquee: the same
 * numbers set differently is what makes the three of them worth swiping through.
 */
package `in`.melo.presentation.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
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

/** How the card is arranged. */
internal enum class RecapLayout {
    /** The figure first, then the record: a poster. */
    Poster,
    /** The figure inside a dial of how much of it the listed artists account for, then bars. */
    Dial,
    /** The name first, set as big as it can be, with the numbers underneath in cells. */
    Marquee,
}

/** What the card sits on. [Clear] leaves the picture transparent and takes the analytics with it. */
internal enum class RecapGround {
    /** One of the collected photographs, scrim and grain over it. */
    Photo,
    /** The same photograph, drained to grey and re-tinted with the page's own two colours. */
    Duotone,
    /** No photograph: the light the app draws for itself. */
    Drawn,
    /** Nothing behind the numbers at all. */
    Clear,
}

/** A figure and the word that says what it is, for the cards that set their numbers in cells. */
internal class RecapCardStat(val value: String, val label: String)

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
    val surface: RecapGround = RecapGround.Photo,
    val arrangement: RecapLayout = RecapLayout.Poster,
    /** The dial's sweep, and the line that says what it measures. */
    val ringFraction: Float = 0f,
    val ringLabel: String? = null,
    /** At most three, set side by side by the marquee. */
    val cells: List<RecapCardStat> = emptyList(),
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
    private val veil: Bitmap?,
    private val heroSize: Float,
    private val faces: CardFaces,
    private val mark: Drawable?,
) {
    val width: Int get() = RECAP_CARD_W
    val height: Int get() = RECAP_CARD_H

    /** A transparent card keeps the page's accent and swaps its ink for one a light surface can hold. */
    private val clear = data.surface == RecapGround.Clear
    private val ink = if (clear) CLEAR_INK else data.ink
    private val dim = if (clear) CLEAR_DIM else data.inkDim
    private val accent = if (clear) CLEAR_ACCENT else data.accent

    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
    private val grey = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG).apply {
        colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val clip = Path()
    private val rect = RectF()

    /** The card at [timeMs], into [into] when given. */
    fun render(timeMs: Long, into: Bitmap? = null): Bitmap {
        val bitmap = into ?: Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        if (clear) bitmap.eraseColor(Color.TRANSPARENT)
        drawOn(Canvas(bitmap), timeMs)
        return bitmap
    }

    fun drawOn(canvas: Canvas, timeMs: Long) {
        if (!clear) {
            drawBackdrop(canvas, timeMs)
            veil?.let { canvas.drawBitmap(it, 0f, 0f, bitmapPaint) }
            drawSweep(canvas, timeMs)
        }
        drawHeader(canvas, timeMs)
        when (data.arrangement) {
            RecapLayout.Poster -> {
                drawHero(canvas, timeMs)
                drawLead(canvas, timeMs, LEAD_LABEL_BASELINE, LEAD_ART_TOP)
                drawList(canvas, timeMs)
            }
            RecapLayout.Dial -> {
                drawDial(canvas, timeMs)
                drawLead(canvas, timeMs, DIAL_LEAD_LABEL_BASELINE, DIAL_LEAD_ART_TOP)
                drawBars(canvas, timeMs)
            }
            RecapLayout.Marquee -> {
                drawMarquee(canvas, timeMs)
                drawCells(canvas, timeMs)
                drawLedger(canvas, timeMs)
            }
        }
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
        if (data.surface == RecapGround.Duotone) {
            canvas.drawBitmap(picture, matrix, grey)
            tintDuotone(canvas)
        } else {
            canvas.drawBitmap(picture, matrix, bitmapPaint)
        }
    }

    /** Grey photograph, multiplied by the page's two colours: the card wears the sleeve, not the photo. */
    private fun tintDuotone(canvas: Canvas) {
        fill.shader = LinearGradient(
            0f, 0f, 0f, height.toFloat(),
            intArrayOf(blend(data.accent, Color.WHITE, 0.30f), blend(data.warm, Color.WHITE, 0.18f)),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP,
        )
        fill.xfermode = PorterDuffXfermode(PorterDuff.Mode.MULTIPLY)
        fill.alpha = 255
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), fill)
        fill.xfermode = null
        fill.shader = null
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

    // ── what every arrangement shares ────────────────────────────────────────

    private fun drawHeader(canvas: Canvas, timeMs: Long) {
        drawText(canvas, data.title, MARGIN, TITLE_BASELINE, faces.title(accent, 44f), eased(timeMs, TITLE_FROM, TITLE_TO))
        drawText(canvas, data.periodLabel, MARGIN, PERIOD_BASELINE, faces.body(32f, dim), eased(timeMs, PERIOD_FROM, PERIOD_TO))
    }

    private fun drawFooter(canvas: Canvas, timeMs: Long) {
        val at = eased(timeMs, FOOTER_FROM, FOOTER_TO)
        if (at <= 0f) return
        val side = FOOTER_MARK
        if (!clear) blob(canvas, MARGIN + side / 2f, FOOTER_BASELINE - side / 2f, side * 1.1f, accent, (70 * at).roundToInt())
        mark?.let {
            it.setBounds(MARGIN.roundToInt(), (FOOTER_BASELINE - side).roundToInt(), (MARGIN + side).roundToInt(), FOOTER_BASELINE.roundToInt())
            it.alpha = (at * 255f).roundToInt()
            it.draw(canvas)
        }
        val x = MARGIN + side + FOOTER_GUTTER
        drawText(canvas, BRAND, x, FOOTER_WORD_BASELINE, faces.title(ink, 34f, 0.30f), at)
        drawText(canvas, data.footerLine, x, FOOTER_NOTE_BASELINE, faces.body(25f, dim), at)
    }

    private fun plays(item: RecapCardItem): String = String.format(Locale.getDefault(), data.playsTemplate, item.plays)

    private fun rule(canvas: Canvas, y: Float, at: Float) {
        if (at <= 0f) return
        stroke.strokeWidth = 2f
        stroke.strokeCap = Paint.Cap.BUTT
        stroke.color = alphaOf(ink, 46 * at)
        canvas.drawLine(MARGIN, y, MARGIN + (width - MARGIN * 2f) * at, y, stroke)
    }

    // ── the poster ───────────────────────────────────────────────────────────

    private fun drawHero(canvas: Canvas, timeMs: Long) {
        val at = eased(timeMs, HERO_FROM, HERO_TO)
        if (at <= 0f) return
        val number = faces.number(heroSize, ink)
        val text = formatRecapCount((data.heroValue * at).roundToInt().toLong())
        // The count grows digits as it climbs. Anchoring it on the width of the final figure keeps
        // it still; centring on the text itself would shake it every time a digit arrived.
        val final = number.measureText(formatRecapCount(data.heroValue))
        val box = minOf(width - MARGIN * 2f, maxOf(final, number.measureText(text)))
        drawText(canvas, text, MARGIN + (box - number.measureText(text)) / 2f, HERO_BASELINE, number, at, rise = 0f)
        drawText(canvas, data.heroUnit, MARGIN, UNIT_BASELINE, faces.body(38f, dim), eased(timeMs, UNIT_FROM, UNIT_TO), span = box)
        drawText(canvas, data.statLine, MARGIN, STAT_BASELINE, faces.body(34f, ink, SEMI), eased(timeMs, STAT_FROM, STAT_TO))
        data.personaLine?.let {
            drawText(canvas, it, MARGIN, PERSONA_BASELINE, faces.body(34f, accent), eased(timeMs, PERSONA_FROM, PERSONA_TO))
        }
        rule(canvas, RULE_Y, eased(timeMs, RULE_FROM, RULE_TO))
    }

    /** The record of the window: the one name that outplayed the rest, with its sleeve. */
    private fun drawLead(canvas: Canvas, timeMs: Long, labelY: Float, artTop: Float) {
        val top = data.lead ?: return
        val at = eased(timeMs, LEAD_FROM, LEAD_TO)
        if (at <= 0f) return
        drawText(canvas, data.leadLabel, MARGIN, labelY, faces.caps(27f, accent), at)
        drawArt(canvas, top.art, MARGIN, artTop, LEAD_ART_SIZE, eased(timeMs, LEAD_ART_FROM, LEAD_ART_TO), LEAD_ART_RADIUS)
        val textX = MARGIN + LEAD_ART_SIZE + LEAD_GUTTER
        val room = width - MARGIN - textX
        val name = faces.body(48f, ink, BOLD)
        // Two lines at most, and the count set under whichever line the name ended on: a fixed
        // baseline for the count is a baseline the name can walk past.
        val rows = wrap(top.name, name, room).take(2)
        rows.forEachIndexed { index, row ->
            drawText(canvas, row, textX, artTop + LEAD_NAME_DROP + index * LEAD_NAME_LEAD, name, at)
        }
        drawText(canvas, plays(top), textX,
            artTop + LEAD_NAME_DROP + (rows.size - 1) * LEAD_NAME_LEAD + LEAD_PLAYS_LEAD,
            faces.body(30f, dim), at, room)
    }

    private fun drawList(canvas: Canvas, timeMs: Long) {
        if (data.list.isEmpty()) return
        drawText(canvas, data.listLabel, MARGIN, LIST_LABEL_BASELINE, faces.caps(27f, accent), eased(timeMs, LIST_FROM, LIST_TO))
        data.list.take(LIST_ROWS).forEachIndexed { index, item ->
            val at = eased(timeMs, LIST_ROW_FROM + index * LIST_ROW_STEP, LIST_ROW_TO + index * LIST_ROW_STEP)
            if (at <= 0f) return@forEachIndexed
            val top = LIST_TOP + index * LIST_PITCH
            // The rank leads the row rather than trailing it: a number out at the right margin
            // belongs to nothing, and the listener reads a chart from its place, not its total.
            val artX = MARGIN + LIST_RANK_W
            drawText(canvas, "${index + 1}", MARGIN + 6f, top + LIST_RANK_OFFSET, faces.number(38f, accent, 0f), at)
            drawArt(canvas, item.art, artX, top, LIST_ART_SIZE, at, LIST_ART_RADIUS)
            val textX = artX + LIST_ART_SIZE + LIST_GUTTER
            val room = width - MARGIN - textX
            drawText(canvas, item.name, textX, top + LIST_NAME_OFFSET, faces.body(34f, ink, SEMI), at, room)
            drawText(canvas, plays(item), textX, top + LIST_PLAYS_OFFSET, faces.body(26f, dim), at, room)
        }
    }

    // ── the dial ─────────────────────────────────────────────────────────────

    /**
     * The month, as a ring: the figure in the middle of it, the ring filled by the share of plays
     * that went to the names the card goes on to list. An arc with nothing behind it is decoration,
     * and this one has a finding.
     */
    private fun drawDial(canvas: Canvas, timeMs: Long) {
        val at = eased(timeMs, HERO_FROM, HERO_TO)
        if (at <= 0f) return
        val fraction = data.ringFraction.coerceIn(0f, 1f)
        rect.set(DIAL_CX - DIAL_R, DIAL_CY - DIAL_R, DIAL_CX + DIAL_R, DIAL_CY + DIAL_R)
        stroke.strokeCap = Paint.Cap.ROUND
        stroke.strokeWidth = DIAL_STROKE
        stroke.color = alphaOf(ink, 34f)
        canvas.drawArc(rect, DIAL_FROM, DIAL_SWEEP, false, stroke)
        stroke.color = accent
        canvas.drawArc(rect, DIAL_FROM, DIAL_SWEEP * fraction * at, false, stroke)
        // Twenty-four marks, one per hour of the day the ring stands for.
        stroke.strokeWidth = 3f
        stroke.color = alphaOf(dim, 70f)
        for (hour in 0 until 24) {
            val a = Math.toRadians((DIAL_FROM + DIAL_SWEEP * hour / 24f).toDouble())
            val ox = cos(a).toFloat()
            val oy = sin(a).toFloat()
            canvas.drawLine(DIAL_CX + ox * (DIAL_R + 26f), DIAL_CY + oy * (DIAL_R + 26f),
                DIAL_CX + ox * (DIAL_R + 44f), DIAL_CY + oy * (DIAL_R + 44f), stroke)
        }
        stroke.strokeCap = Paint.Cap.BUTT

        val number = faces.number(heroSize, ink)
        val text = formatRecapCount((data.heroValue * at).roundToInt().toLong())
        // The figure is centred in the ring, so everything written inside it hangs off its baseline.
        val base = DIAL_CY + heroSize * 0.36f
        drawText(canvas, text, DIAL_CX, base, number, at, span = 0f, centre = true, rise = 0f)
        drawText(canvas, data.heroUnit, DIAL_CX, base + 56f, faces.body(32f, dim),
            eased(timeMs, UNIT_FROM, UNIT_TO), centre = true)
        data.ringLabel?.let {
            // Under the ring rather than inside it: the arc's own bottom is where the gauge opens.
            drawText(canvas, it, DIAL_CX, DIAL_RING_BASELINE, faces.body(27f, accent),
                eased(timeMs, STAT_FROM, STAT_TO), centre = true, room = width - MARGIN * 2f)
        }
        drawText(canvas, data.statLine, MARGIN, DIAL_STAT_BASELINE, faces.body(32f, ink, SEMI),
            eased(timeMs, STAT_FROM, STAT_TO), width - MARGIN * 2f)
        data.personaLine?.let {
            drawText(canvas, it, MARGIN, DIAL_PERSONA_BASELINE, faces.body(32f, accent),
                eased(timeMs, PERSONA_FROM, PERSONA_TO), width - MARGIN * 2f)
        }
        rule(canvas, DIAL_RULE_Y, eased(timeMs, RULE_FROM, RULE_TO))
    }

    /** The list the ring is about, as bars rather than rows: the gap between them is the finding. */
    private fun drawBars(canvas: Canvas, timeMs: Long) {
        if (data.list.isEmpty()) return
        drawText(canvas, data.listLabel, MARGIN, BAR_LABEL_BASELINE, faces.caps(27f, accent), eased(timeMs, LIST_FROM, LIST_TO))
        val max = data.list.maxOf { it.plays }.coerceAtLeast(1).toFloat()
        data.list.take(BAR_ROWS).forEachIndexed { index, item ->
            val at = eased(timeMs, LIST_ROW_FROM + index * LIST_ROW_STEP, LIST_ROW_TO + index * LIST_ROW_STEP)
            if (at <= 0f) return@forEachIndexed
            val top = BAR_TOP + index * BAR_PITCH
            val count = faces.body(26f, dim)
            val text = plays(item)
            val countRoom = count.measureText(text)
            drawText(canvas, "${index + 1}", MARGIN, top + BAR_NAME_BASELINE, faces.number(34f, accent, 0f), at)
            val nameX = MARGIN + BAR_RANK_W
            val room = width - MARGIN - nameX - countRoom - BAR_GUTTER
            drawText(canvas, item.name, nameX, top + BAR_NAME_BASELINE, faces.body(32f, ink, SEMI), at, room)
            drawText(canvas, text, width - MARGIN - countRoom, top + BAR_NAME_BASELINE, count, at)
            fill.shader = null
            fill.color = alphaOf(accent, 210 * at)
            val long = (width - MARGIN * 2f) * (item.plays / max).coerceIn(0.012f, 1f) * at
            canvas.drawRoundRect(MARGIN, top + BAR_TRACK_TOP, MARGIN + long, top + BAR_TRACK_TOP + BAR_TRACK_H,
                BAR_TRACK_H / 2f, BAR_TRACK_H / 2f, fill)
        }
    }

    // ── the marquee ──────────────────────────────────────────────────────────

    /** Everything at once, led by the name that got there first, set as large as the card can hold. */
    private fun drawMarquee(canvas: Canvas, timeMs: Long) {
        val at = eased(timeMs, LEAD_FROM, LEAD_TO)
        drawText(canvas, data.leadLabel, MARGIN, MARQUEE_KICKER_BASELINE, faces.caps(27f, accent), at)
        val top = data.lead
        if (top != null) {
            drawArt(canvas, top.art, width - MARGIN - MARQUEE_ART, MARQUEE_KICKER_BASELINE - MARQUEE_ART + 6f,
                MARQUEE_ART, eased(timeMs, LEAD_ART_FROM, LEAD_ART_TO), 20f)
            val room = width - MARGIN * 2f - MARQUEE_ART - MARQUEE_ART_GAP
            val (size, rows) = marqueeFit(top.name, room)
            val name = faces.body(size, ink, BOLD)
            val lead = size * MARQUEE_LEAD
            rows.forEachIndexed { index, row ->
                drawText(canvas, row, MARGIN, MARQUEE_TOP + size * 0.78f + index * lead, name, at, room, rise = 12f)
            }
            drawText(canvas, plays(top), MARGIN, MARQUEE_TOP + size * 0.78f + (rows.size - 1) * lead + MARQUEE_PLAYS_LEAD,
                faces.body(30f, dim), at, room)
        }
        rule(canvas, MARQUEE_RULE_Y, eased(timeMs, RULE_FROM, RULE_TO))
    }

    /** The largest size the name can be set at and still keep to three lines of the block. */
    private fun marqueeFit(name: String, room: Float): Pair<Float, List<String>> {
        for (size in MARQUEE_LADDER) {
            val rows = wrap(name, faces.body(size, ink, BOLD), room).take(3)
            if (MARQUEE_TOP + size * 0.78f + (rows.size - 1) * size * MARQUEE_LEAD + size * 0.3f <= MARQUEE_BLOCK_BOTTOM) {
                return size to rows
            }
        }
        val smallest = MARQUEE_LADDER.last()
        return smallest to wrap(name, faces.body(smallest, ink, BOLD), room).take(3)
    }

    private fun drawCells(canvas: Canvas, timeMs: Long) {
        val cells = data.cells.take(3)
        if (cells.isEmpty()) return
        val room = width - MARGIN * 2f
        val column = room / cells.size
        cells.forEachIndexed { index, cell ->
            val at = eased(timeMs, STAT_FROM + index * 160L, STAT_TO + index * 160L)
            if (at <= 0f) return@forEachIndexed
            val left = MARGIN + index * column
            drawText(canvas, cell.value, left, CELLS_VALUE_BASELINE, faces.number(76f, ink), at, column - CELLS_GAP)
            drawText(canvas, cell.label, left, CELLS_LABEL_BASELINE, faces.caps(24f, dim), at, column - CELLS_GAP)
            if (index > 0) {
                stroke.strokeWidth = 2f
                stroke.color = alphaOf(ink, 40 * at)
                canvas.drawLine(left, CELLS_TOP, left, CELLS_BOTTOM, stroke)
            }
        }
    }

    /** The list again, this time as a ledger: one line each, the count out on the right. */
    private fun drawLedger(canvas: Canvas, timeMs: Long) {
        if (data.list.isEmpty()) return
        drawText(canvas, data.listLabel, MARGIN, LEDGER_LABEL_BASELINE, faces.caps(27f, accent), eased(timeMs, LIST_FROM, LIST_TO))
        data.list.take(LEDGER_ROWS).forEachIndexed { index, item ->
            val at = eased(timeMs, LIST_ROW_FROM + index * LIST_ROW_STEP, LIST_ROW_TO + index * LIST_ROW_STEP)
            if (at <= 0f) return@forEachIndexed
            val top = LEDGER_TOP + index * LEDGER_PITCH
            val count = faces.body(27f, dim)
            val text = plays(item)
            drawArt(canvas, item.art, MARGIN, top, LEDGER_ART, at, LEDGER_ART_RADIUS)
            val nameX = MARGIN + LEDGER_ART + LEDGER_GUTTER
            val room = width - MARGIN - nameX - count.measureText(text) - LEDGER_GUTTER
            drawText(canvas, item.name, nameX, top + LEDGER_NAME_BASELINE, faces.body(33f, ink, SEMI), at, room)
            drawText(canvas, text, width - MARGIN - count.measureText(text), top + LEDGER_NAME_BASELINE, count, at)
        }
    }

    // ── brushes ──────────────────────────────────────────────────────────────

    /**
     * [text] at its baseline, faded in over [at]. [room] cuts it off with an ellipsis, [span] centres
     * it inside that width from [x], [centre] centres it on [x] itself, and [rise] is how far it
     * still has left to climb.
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
        centre: Boolean = false,
        rise: Float = RISE,
    ) {
        if (at <= 0f || text.isEmpty()) return
        val cut = if (room > 0f && paint.measureText(text) > room) ellipsise(text, paint, room) else text
        val wide = paint.measureText(cut)
        val left = when {
            centre -> x - wide / 2f
            span > 0f -> x + (span - wide) / 2f
            else -> x
        }
        paint.alpha = (at * 255f).roundToInt()
        // Nothing behind a clear card to hold the type up, so the type carries its own shade.
        if (clear) paint.setShadowLayer(16f, 0f, 5f, CLEAR_SHADE)
        canvas.drawText(cut, left, y - (1f - at) * rise, paint)
    }

    /** A sleeve, clipped to its corner, arriving as it grows into place. */
    private fun drawArt(canvas: Canvas, art: Bitmap?, x: Float, y: Float, side: Float, at: Float, radius: Float) {
        if (at <= 0f) return
        rect.set(x, y, x + side, y + side)
        fill.shader = null
        if (art == null) {
            fill.color = if (clear) Color.argb((at * 70f).roundToInt(), 255, 255, 255)
            else Color.argb((at * 46f).roundToInt(), 255, 255, 255)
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

    private fun alphaOf(color: Int, alpha: Float) =
        Color.argb(alpha.coerceIn(0f, 255f).roundToInt(), Color.red(color), Color.green(color), Color.blue(color))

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
            val clear = data.surface == RecapGround.Clear
            val photo = if (clear || data.surface == RecapGround.Drawn) null else runCatching {
                context.resources.openRawResource(data.backdropRes).use { BitmapFactory.decodeStream(it) }
            }.getOrNull()
            val hero = heroSizeFor(faces, data)
            return RecapCardPainter(
                data, photo, if (clear) null else bakeVeil(data, photo, hero), hero, faces, mark(context),
            )
        }

        /** The biggest figure the card's width can hold. */
        private fun heroSizeFor(faces: CardFaces, data: RecapCardData): Float {
            val text = formatRecapCount(data.heroValue)
            if (data.arrangement == RecapLayout.Dial) {
                return DIAL_LADDER.firstOrNull { faces.number(it, Color.WHITE).measureText(text) <= DIAL_ROOM }
                    ?: DIAL_LADDER.last()
            }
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

            if (data.arrangement != RecapLayout.Dial) {
                // A pool of the page's own colour under the figure, so the number never sits on photo.
                paint.shader = RadialGradient(
                    RECAP_CARD_W * 0.5f, HERO_BASELINE - hero * 0.34f, RECAP_CARD_W * 0.70f,
                    intArrayOf(shade(0.55f), shade(0.20f), Color.TRANSPARENT), floatArrayOf(0f, 0.55f, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawRect(0f, HERO_BASELINE - RECAP_CARD_W * 0.7f, RECAP_CARD_W.toFloat(), HERO_BASELINE + 80f, paint)
            }

            // The vignette, so the frame reads as one object rather than a crop of someone's photo.
            paint.shader = RadialGradient(
                RECAP_CARD_W * 0.5f, RECAP_CARD_H * 0.42f, RECAP_CARD_H * 0.80f,
                intArrayOf(Color.TRANSPARENT, Color.argb(58, 0, 0, 0), Color.argb(140, 0, 0, 0)),
                floatArrayOf(0.55f, 0.85f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawRect(0f, 0f, RECAP_CARD_W.toFloat(), RECAP_CARD_H.toFloat(), paint)

            // Film grain, so the gradients don't band once an app has recompressed the card.
            val rnd = Random((data.periodLabel.hashCode().toLong() xor 0x51A7L) + data.arrangement.ordinal)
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
private const val LEAD_NAME_DROP = 62f
private const val LEAD_NAME_LEAD = 56f
private const val LEAD_PLAYS_LEAD = 54f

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

// the dial
private const val DIAL_CX = 540f
private const val DIAL_CY = 610f
private const val DIAL_R = 250f
private const val DIAL_STROKE = 18f
private const val DIAL_FROM = 135f
private const val DIAL_SWEEP = 270f
/** The line that says what the ring measures, set under the gauge where its arc opens. */
private const val DIAL_RING_BASELINE = 900f

/** How wide a figure the ring's inside will hold without touching the arc. */
private const val DIAL_ROOM = 300f
private const val DIAL_STAT_BASELINE = 962f
private const val DIAL_PERSONA_BASELINE = 1014f
private const val DIAL_RULE_Y = 1084f
private const val DIAL_LEAD_LABEL_BASELINE = 1160f
private const val DIAL_LEAD_ART_TOP = 1196f
private const val BAR_LABEL_BASELINE = 1490f
private const val BAR_TOP = 1524f
private const val BAR_PITCH = 84f
private const val BAR_ROWS = 3
private const val BAR_RANK_W = 62f
private const val BAR_NAME_BASELINE = 30f
private const val BAR_TRACK_TOP = 46f
private const val BAR_TRACK_H = 12f
private const val BAR_GUTTER = 26f

// the marquee
private const val MARQUEE_KICKER_BASELINE = 460f
private const val MARQUEE_TOP = 510f
private const val MARQUEE_BLOCK_BOTTOM = 1000f
private const val MARQUEE_LEAD = 1.04f
private const val MARQUEE_PLAYS_LEAD = 62f
private const val MARQUEE_ART = 168f
private const val MARQUEE_ART_GAP = 44f
private const val MARQUEE_RULE_Y = 1050f
private const val CELLS_TOP = 1120f
private const val CELLS_BOTTOM = 1260f
private const val CELLS_VALUE_BASELINE = 1208f
private const val CELLS_LABEL_BASELINE = 1252f
private const val CELLS_GAP = 40f
private const val LEDGER_LABEL_BASELINE = 1372f
private const val LEDGER_TOP = 1410f
private const val LEDGER_PITCH = 100f
private const val LEDGER_ROWS = 3
private const val LEDGER_ART = 72f
private const val LEDGER_ART_RADIUS = 12f
private const val LEDGER_GUTTER = 28f
private const val LEDGER_NAME_BASELINE = 46f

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

/** A name set as big as the card will allow, and still keep to three lines. */
private val MARQUEE_LADDER = floatArrayOf(150f, 128f, 108f, 90f, 76f)

private val HERO_LADDER = floatArrayOf(232f, 204f, 176f, 150f, 126f)

/** The figure inside the ring, stepped down until the ring's inside can hold it. */
private val DIAL_LADDER = floatArrayOf(132f, 112f, 96f, 84f)

// ── a card with nothing behind it ────────────────────────────────────────────
private val CLEAR_INK = Color.WHITE
private val CLEAR_DIM = Color.argb(222, 236, 236, 232)
private val CLEAR_ACCENT = Color.rgb(0xD8, 0xE5, 0x8C)
private val CLEAR_SHADE = Color.argb(150, 0, 0, 0)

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
