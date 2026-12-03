/*
 * The light the app draws for itself.
 *
 * Seven scenes, every one of them built from radial gradients, the AHAM mark and a seeded scatter
 * of points. Nothing is a picture someone else made: no bitmap ships in the APK, no licence has to
 * be cleared, and a scene stays sharp at 1080x1920 on a tablet or a phone because it is drawn at
 * the size it is shown.
 *
 * [drift] is the scene's phase. The deck lets it run for a slow breath on screen; the card being
 * exported passes a fixed one, so the same numbers always leave the phone in the same light.
 */
package `in`.melo.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import `in`.melo.R
import `in`.melo.ui.theme.ArtworkPalette
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Which scene to draw. */
enum class Scenery { Thermal, Fog, Silk, Nebula, Eclipse, Prism, Sparkle }

/** The three colours a scene is built from: the ground it sits on, its cool light, its warm light. */
data class SceneryTint(val ground: Color, val cool: Color, val warm: Color)

/**
 * A scene filling its bounds. [mark] is the butterfly to fly in it, in the scene's own cool light;
 * pass a size of 0 to leave the sky empty.
 */
@Composable
fun AhamScenery(
    style: Scenery,
    tint: SceneryTint,
    seed: Long,
    drift: Float,
    modifier: Modifier = Modifier,
    markAlpha: Float = 1f,
) {
    val pathData = stringResource(R.string.aham_mark_path)
    val mark = remember(pathData) { PathParser().parsePathString(pathData).toPath() }
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val slow = drift * 0.18f
        drawRect(brush = Brush.verticalGradient(listOf(tint.ground, mix(tint.ground, tint.cool, 0.16f), tint.ground)))
        when (style) {
            Scenery.Thermal -> thermal(mark, tint, seed, w, h, slow, markAlpha)
            Scenery.Fog -> fog(mark, tint, seed, w, h, slow, markAlpha)
            Scenery.Silk -> silk(mark, tint, seed, w, h, slow, markAlpha)
            Scenery.Nebula -> nebula(mark, tint, seed, w, h, slow, markAlpha)
            Scenery.Eclipse -> eclipse(mark, tint, seed, w, h, slow, markAlpha)
            Scenery.Prism -> prism(mark, tint, seed, w, h, slow, markAlpha)
            Scenery.Sparkle -> sparkle(mark, tint, seed, w, h, slow, markAlpha)
        }
        grain(seed, w, h)
    }
}

// ── the scenes ───────────────────────────────────────────────────────────────

/** The hand's heat: a butterfly of light above ridges of warm and cool air. */
private fun DrawScope.thermal(mark: Path, tint: SceneryTint, seed: Long, w: Float, h: Float, drift: Float, markAlpha: Float) {
    val cx = w * 0.5f
    val cy = h * 0.30f
    glow(cx, cy - w * 0.04f, w * 0.62f, w * 0.44f, tint.cool, 0.30f)
    glow(cx - w * 0.16f, cy + w * 0.05f, w * 0.30f, w * 0.20f, tint.warm, 0.34f)
    glow(cx + w * 0.19f, cy - w * 0.10f, w * 0.26f, w * 0.17f, tint.warm, 0.26f)
    flyMark(mark, cx, cy, w * 0.40f, tint.cool, tint.warm, markAlpha)
    // Four ridges, fanning out of where the hand would be, each a bar of heat.
    val rnd = Random(seed)
    for (i in 0 until 5) {
        val t = i / 4f
        val y = h * (0.56f + 0.10f * t) + sin(drift * 2f + i) * h * 0.006f
        val lean = (t - 0.5f) * 0.5f
        bar(w * (0.5f + lean * 0.7f), y, w * (0.44f - 0.10f * t), w * 0.055f, if (i % 2 == 0) tint.cool else tint.warm, 0.30f, -18f + lean * 40f)
        bar(w * (0.5f + lean * 0.5f), y - w * 0.05f, w * (0.30f - 0.07f * t), w * 0.030f, tint.warm, 0.20f, -12f + lean * 30f)
    }
    glow(w * (0.18f + rnd.nextFloat() * 0.1f), h * 0.92f, w * 0.5f, w * 0.22f, tint.cool, 0.16f)
}

/** A pale wing in mist: the mark lit from the fog itself, over a dark bank. */
private fun DrawScope.fog(mark: Path, tint: SceneryTint, seed: Long, w: Float, h: Float, drift: Float, markAlpha: Float) {
    drawRect(brush = Brush.verticalGradient(listOf(mix(tint.ground, Color.White, 0.26f), mix(tint.ground, Color.White, 0.06f), tint.ground)))
    glow(w * 0.5f, h * 0.32f, w * 0.60f, w * 0.42f, Color.White, 0.16f)
    flyMark(mark, w * 0.5f, h * 0.33f + sin(drift) * h * 0.004f, w * 0.40f, mix(tint.cool, Color.White, 0.35f), mix(tint.warm, Color.White, 0.4f), markAlpha)
    val rnd = Random(seed)
    for (i in 0 until 6) {
        val y = h * (0.46f + 0.085f * i) + cos(drift * 1.4f + i) * h * 0.005f
        bar(w * (0.3f + rnd.nextFloat() * 0.4f), y, w * (0.55f - 0.05f * i), w * 0.022f, Color.White, 0.13f, 0f)
    }
    drawRect(brush = Brush.verticalGradient(listOf(Color.Transparent, tint.ground.copy(alpha = 0.9f)), startY = h * 0.72f), topLeft = Offset(0f, h * 0.72f), size = Size(w, h * 0.28f))
}

/** Satin: long diagonal folds of cool light, the mark set in front of them. */
private fun DrawScope.silk(mark: Path, tint: SceneryTint, seed: Long, w: Float, h: Float, drift: Float, markAlpha: Float) {
    val rnd = Random(seed)
    for (i in 0 until 6) {
        val t = i / 5f
        val x = w * (0.12f + 0.76f * t) + sin(drift + i) * w * 0.01f
        bar(x, h * (0.18f + 0.62f * rnd.nextFloat()), w * 0.15f, h * 0.30f, if (i % 2 == 0) tint.cool else mix(tint.cool, Color.White, 0.5f), 0.24f, 22f - 36f * t)
    }
    glow(w * 0.72f, h * 0.24f, w * 0.30f, w * 0.30f, Color.White, 0.12f)
    flyMark(mark, w * 0.5f, h * 0.34f, w * 0.30f, mix(tint.cool, Color.White, 0.4f), tint.warm, markAlpha)
}

/** Deep field: violet clouds, a scatter of stars, the mark lit from inside. */
private fun DrawScope.nebula(mark: Path, tint: SceneryTint, seed: Long, w: Float, h: Float, drift: Float, markAlpha: Float) {
    glow(w * 0.62f, h * 0.30f, w * 0.58f, w * 0.40f, tint.cool, 0.26f)
    glow(w * 0.34f, h * 0.52f, w * 0.46f, w * 0.34f, tint.warm, 0.18f)
    stars(seed, w, h, 130, drift)
    flyMark(mark, w * 0.58f, h * 0.30f, w * 0.30f, mix(tint.cool, Color.White, 0.45f), tint.warm, markAlpha)
}

/** The wing at the centre of an eclipse: a ring with the spectrum caught on its edge. */
private fun DrawScope.eclipse(mark: Path, tint: SceneryTint, seed: Long, w: Float, h: Float, drift: Float, markAlpha: Float) {
    val cx = w * 0.5f
    val cy = h * 0.42f
    val r = w * 0.34f
    // The lit limb, drawn as a ring whose colour runs warm into cool, then bitten away by the dark disc.
    withTransform({ translate(cx, cy); rotate(22.9f * drift * 0.4f) }) {
        drawCircle(
            brush = Brush.sweepGradient(
                listOf(tint.warm, mix(tint.warm, Color.White, 0.6f), tint.cool, Color.Transparent, Color.Transparent, tint.warm),
            ),
            radius = r,
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = r * 0.13f),
        )
    }
    glow(cx + r * 0.16f, cy, r * 0.92f, r * 0.92f, tint.ground, 1f)
    glow(cx, cy, r * 1.5f, r * 1.2f, tint.cool, 0.16f)
    flyMark(mark, cx, cy, w * 0.30f, tint.cool, tint.warm, markAlpha)
    stars(seed, w, h, 40, drift)
}

/** A prism held over the wing: the spectrum smeared diagonally behind it. */
private fun DrawScope.prism(mark: Path, tint: SceneryTint, seed: Long, w: Float, h: Float, drift: Float, markAlpha: Float) {
    val spectrum = listOf(Color(0xFFFF6B4A), Color(0xFFFFB347), Color(0xFFD7E34A), Color(0xFF4FD6A0), Color(0xFF4AA8FF), Color(0xFF9B6BFF))
    for (i in spectrum.indices) {
        val t = i / (spectrum.size - 1f)
        val x = w * (0.18f + 0.66f * t) + sin(drift + i) * w * 0.012f
        bar(x, h * (0.44f + 0.10f * t), w * 0.20f, h * 0.34f, spectrum[i], 0.34f, 16f)
    }
    glow(w * 0.5f, h * 0.42f, w * 0.36f, w * 0.26f, Color.Black, 0.5f)
    flyMark(mark, w * 0.5f, h * 0.42f, w * 0.36f, mix(tint.cool, Color.White, 0.5f), tint.warm, markAlpha)
}

/** The trail: the mark climbing out of a scatter of its own dust. */
private fun DrawScope.sparkle(mark: Path, tint: SceneryTint, seed: Long, w: Float, h: Float, drift: Float, markAlpha: Float) {
    val rnd = Random(seed)
    glow(w * 0.6f, h * 0.3f, w * 0.44f, w * 0.32f, tint.cool, 0.26f)
    for (i in 0 until 90) {
        val t = rnd.nextFloat()
        val x = w * (0.62f - 0.42f * t) + rnd.nextFloat() * w * 0.05f
        val y = h * (0.32f + 0.56f * t) + sin(drift * 2f + i) * h * 0.004f
        val r = w * (0.006f + 0.022f * (1f - t) * rnd.nextFloat())
        val c = if (i % 5 == 0) tint.warm else mix(tint.cool, Color.White, 0.4f)
        drawCircle(c.copy(alpha = 0.14f + 0.6f * (1f - t)), r, Offset(x, y))
    }
    flyMark(mark, w * 0.62f, h * 0.30f, w * 0.30f, mix(tint.cool, Color.White, 0.5f), tint.warm, markAlpha)
}

// ── the brushes ──────────────────────────────────────────────────────────────

/** A soft ellipse of light: a unit circle, scaled into shape, filled with a gradient that dies out. */
private fun DrawScope.glow(cx: Float, cy: Float, rx: Float, ry: Float, color: Color, alpha: Float) {
    if (rx <= 0f || ry <= 0f || alpha <= 0f) return
    val brush = Brush.radialGradient(listOf(color.copy(alpha = alpha), color.copy(alpha = alpha * 0.45f), Color.Transparent))
    withTransform({ translate(cx, cy); scale(rx, ry, Offset.Zero) }) { drawCircle(brush, radius = 1f) }
}

/** A bar of light, turned by [degrees]. */
private fun DrawScope.bar(cx: Float, cy: Float, rx: Float, ry: Float, color: Color, alpha: Float, degrees: Float) {
    withTransform({ translate(cx, cy); rotate(degrees); scale(rx, ry, Offset.Zero) }) {
        drawCircle(Brush.radialGradient(listOf(color.copy(alpha = alpha), Color.Transparent)), radius = 1f)
    }
}

/** The AHAM mark as light: the wing filled with a ramp, haloed behind, and rimmed warm. */
private fun DrawScope.flyMark(mark: Path, cx: Float, cy: Float, width: Float, cool: Color, warm: Color, alpha: Float) {
    if (alpha <= 0f) return
    glow(cx, cy, width * 1.15f, width * 0.95f, cool, 0.22f * alpha)
    // The trace lives in a 100-unit box with the wing 62 units across, so the box is what gets centred.
    val scale = width / 62f
    val box = 100f * scale
    withTransform({ translate(cx - box / 2f, cy - box / 2f); scale(scale, scale, Offset.Zero) }) {
        drawPath(
            path = mark,
            brush = Brush.linearGradient(
                listOf(warm, cool, mix(cool, Color.White, 0.55f), cool),
                start = Offset(10f, 20f),
                end = Offset(52f, 80f),
            ),
            alpha = alpha,
        )
    }
}

/** A scatter of points that never moves, so a scene is the same scene twice. */
private fun DrawScope.stars(seed: Long, w: Float, h: Float, count: Int, drift: Float) {
    val rnd = Random(seed)
    for (i in 0 until count) {
        val x = rnd.nextFloat() * w
        val y = rnd.nextFloat() * h
        val twinkle = 0.35f + 0.65f * (0.5f + 0.5f * sin(drift * 3f + i))
        drawCircle(Color.White.copy(alpha = 0.15f + 0.7f * twinkle * rnd.nextFloat()), w * 0.0016f + rnd.nextFloat() * w * 0.0022f, Offset(x, y))
    }
}

/** The film grain every scene carries, so no flat gradient ever reads as a screenshot. */
private fun DrawScope.grain(seed: Long, w: Float, h: Float) {
    val rnd = Random(seed xor 0x51A7L)
    val dots = ArrayList<Offset>(1400)
    repeat(1400) { dots += Offset(rnd.nextFloat() * w, rnd.nextFloat() * h) }
    // PointMode.Points draws one square per point, side [strokeWidth]; at this size none can tell it from a dot.
    drawPoints(dots, androidx.compose.ui.graphics.PointMode.Points, Color.White.copy(alpha = 0.030f), strokeWidth = w * 0.0035f)
}

private fun mix(a: Color, b: Color, t: Float): Color = Color(
    a.red + (b.red - a.red) * t,
    a.green + (b.green - a.green) * t,
    a.blue + (b.blue - a.blue) * t,
    a.alpha + (b.alpha - a.alpha) * t,
)

// ── the recap's own use of the scenes ────────────────────────────────────────

/** The scene each card of the recap deck wears, in deck order. */
private val DeckScenes = listOf(Scenery.Thermal, Scenery.Nebula, Scenery.Prism, Scenery.Silk, Scenery.Eclipse)

/** Which scene a deck page is drawn on. */
fun recapScenery(page: Int): Scenery = DeckScenes[page.mod(DeckScenes.size)]

/**
 * The three colours a recap scene is cut from, taken from the palette the sleeve set.
 *
 * A light palette gets dark light: on a nearly white page a white glow does nothing, so the scene
 * paints with shade instead, and the type stays where it was put.
 */
fun recapTint(palette: ArtworkPalette): SceneryTint {
    val dark = palette.background.luminance() < 0.5f
    val cool = if (dark) mix(palette.accent, Color.White, 0.28f) else mix(palette.accent, Color.Black, 0.18f)
    val warm = if (dark) Color(0xFFFFB35C) else Color(0xFF9A6330)
    return SceneryTint(palette.background, cool, warm)
}

/**
 * The AHAM mark on its own, filled with the scene's light rather than the surrounding text colour.
 * Used where a card carries the logo itself instead of a word.
 */
@Composable
fun AhamMark(
    cool: Color,
    warm: Color,
    height: Dp,
    modifier: Modifier = Modifier,
    halo: Boolean = false,
) {
    val pathData = stringResource(R.string.aham_mark_path)
    val path = remember(pathData) { PathParser().parsePathString(pathData).toPath() }
    Canvas(modifier.height(height).aspectRatio(62f / 57.32f)) {
        val scale = minOf(size.width / 62f, size.height / 57.32f)
        val cx = size.width / 2f
        val cy = size.height / 2f
        if (halo) glow(cx, cy, scale * 46f, scale * 42f, cool, 0.30f)
        flyMark(path, cx, cy, scale * 62f, cool, warm, 1f)
    }
}
