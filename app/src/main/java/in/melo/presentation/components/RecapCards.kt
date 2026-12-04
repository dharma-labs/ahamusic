/*
 * The deck, as data.
 *
 * Every card the painter knows how to draw is written out here, in the listener's own language, from
 * the numbers the device keeps. Nothing is asked of the network and nothing is invented: a card with
 * no number behind it is left out of the deck rather than filled with a guess, which is why the deck
 * is a different length for one month than it is for everything since the first play.
 *
 * The order is the reading order. The figure first, because it is the thing a person repeats to
 * someone else; then the names that earned it; then the shape of the weeks; then, at the end, how the
 * listening was done rather than what was listened to.
 */
package `in`.melo.presentation.components

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.graphics.toArgb
import `in`.melo.R
import `in`.melo.data.ListeningMood
import `in`.melo.data.RecapItem
import `in`.melo.data.RecapPeriod
import `in`.melo.data.RecapStats
import `in`.melo.data.recapBucketTick
import `in`.melo.ui.theme.ArtworkPalette
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/**
 * The cards for one window, in the order they are swiped.
 *
 * [art] is the sleeves that were reachable, keyed by the URL they came from; a card whose portrait
 * never arrived draws its own placeholder instead of losing its page. [arrangement] is how the
 * opening card is set, which is the one thing the window decides rather than the deck.
 */
internal fun recapDeckOf(
    context: Context,
    stats: RecapStats,
    period: RecapPeriod,
    periodLabel: String,
    palette: ArtworkPalette,
    art: Map<String, Bitmap?>,
    arrangement: RecapLayout = RecapLayout.Poster,
    surface: RecapGround = RecapGround.Photo,
    backdropRes: Int = 0,
): List<RecapCardData> {
    val hero = recapHeroValueOf(context, stats)
    val base = RecapCardData(
        title = context.getString(R.string.recap_title),
        periodLabel = periodLabel,
        heroValue = hero.first,
        heroUnit = hero.second,
        statLine = context.getString(R.string.recap_plays, stats.plays) + " · " +
            context.getString(R.string.recap_artists, stats.artists),
        personaLine = stats.persona?.let { context.getString(R.string.recap_persona, recapBandName(context, it)) },
        leadLabel = context.getString(R.string.recap_number_one),
        lead = cardOf(stats.topArtists.firstOrNull(), art),
        listLabel = context.getString(R.string.recap_top_tracks),
        list = stats.topTracks.map { card(it, art) },
        footerLine = context.getString(R.string.recap_card_footer),
        playsTemplate = context.getString(R.string.recap_started),
        ground = palette.background.toArgb(),
        accent = palette.accent.toArgb(),
        warm = 0xFFFFB35C.toInt(),
        ink = palette.onBackground.toArgb(),
        inkDim = palette.onBackgroundVariant.toArgb(),
        backdropRes = if (surface == RecapGround.Clear) 0 else backdropRes,
        surface = surface,
        arrangement = arrangement,
        ringFraction = if (stats.plays > 0) stats.topTracks.take(3).sumOf { it.plays }.toFloat() / stats.plays else 0f,
        ringLabel = context.getString(R.string.recap_ring_share,
            if (stats.plays > 0) (stats.topTracks.take(3).sumOf { it.plays } * 100 / stats.plays) else 0),
        cells = recapCells(context, stats),
    )
    return buildList {
        add(base)
        artistCard(context, base, stats, art)?.let { add(it) }
        songCard(context, base, stats, art)?.let { add(it) }
        genreCard(context, base, stats)?.let { add(it) }
        timeCard(context, base, stats, period)?.let { add(it) }
        albumCard(context, base, stats, art)?.let { add(it) }
        personalityCard(context, base, stats)?.let { add(it) }
        findingsCard(context, base, stats)?.let { add(it) }
    }
}

/** The window's own size, told three ways, in the cells every card of figures carries. */
private fun recapCells(context: Context, stats: RecapStats): List<RecapCardStat> {
    val hours = stats.minutes >= HOURS_FROM_MINUTES
    return listOf(
        RecapCardStat(
            formatRecapCount(if (hours) stats.minutes / 60L else stats.minutes),
            context.getString(if (hours) R.string.recap_cell_hours else R.string.recap_cell_minutes),
        ),
        RecapCardStat(formatRecapCount(stats.plays.toLong()), context.getString(R.string.recap_cell_plays)),
        RecapCardStat(formatRecapCount(stats.artists.toLong()), context.getString(R.string.recap_cell_artists)),
    )
}

private fun card(item: RecapItem, art: Map<String, Bitmap?>) =
    RecapCardItem(item.name, item.plays, item.artworkUrl, art[item.artworkUrl])

private fun cardOf(item: RecapItem?, art: Map<String, Bitmap?>) = item?.let { card(it, art) }

/** The artist who held the most minutes, with the four things worth knowing about them. */
private fun artistCard(
    context: Context,
    base: RecapCardData,
    stats: RecapStats,
    art: Map<String, Bitmap?>,
): RecapCardData? {
    val top = stats.topArtists.firstOrNull() ?: return null
    return base.copy(
        arrangement = RecapLayout.Face,
        leadLabel = context.getString(R.string.recap_card_artist),
        lead = card(top, art),
        heroValue = top.minutes,
        heroUnit = context.getString(R.string.recap_cell_minutes),
        heroCaption = context.getString(R.string.recap_plays, top.plays),
        listLabel = context.getString(R.string.recap_top_artists),
        list = stats.topArtists.drop(1).map { card(it, art) },
        notes = listOfNotNull(
            note(context, R.string.recap_note_share, percent(top.minutes, stats.minutes)),
            RecapCardNote(context.getString(R.string.recap_note_rank),
                context.getString(R.string.recap_value_rank, 1, stats.artists.coerceAtLeast(1))),
            RecapCardNote(context.getString(R.string.recap_note_starts), formatRecapCount(top.plays.toLong())),
            span(context, top)?.let { note(context, R.string.recap_note_span, it) },
        ),
    )
}

/** The track that was started most, and the two dates it was there between. */
private fun songCard(
    context: Context,
    base: RecapCardData,
    stats: RecapStats,
    art: Map<String, Bitmap?>,
): RecapCardData? {
    val top = stats.topTracks.firstOrNull() ?: return null
    return base.copy(
        arrangement = RecapLayout.Face,
        leadLabel = context.getString(R.string.recap_card_song),
        lead = card(top, art),
        heroValue = top.plays.toLong(),
        heroUnit = context.getString(R.string.recap_cell_plays),
        heroCaption = context.getString(R.string.recap_value_minutes, top.minutes),
        statLine = context.getString(R.string.recap_plays, stats.plays),
        list = stats.topTracks.drop(1).map { card(it, art) },
        notes = listOfNotNull(
            RecapCardNote(context.getString(R.string.recap_note_held), formatRecapCount(top.minutes)),
            date(context, R.string.recap_note_first, top.firstPlayedAt),
            date(context, R.string.recap_note_last, top.lastPlayedAt),
            note(context, R.string.recap_note_share, percent(top.minutes, stats.minutes)),
        ),
    )
}

/**
 * The distribution: the ring is the leading genre's share of the window and the bars are where the
 * rest of it went, so the one finding is told as an arc and then as lengths.
 */
private fun genreCard(context: Context, base: RecapCardData, stats: RecapStats): RecapCardData? {
    val genres = stats.genres.filter { it.name.isNotBlank() }
    if (genres.isEmpty()) return null
    val leader = genres.first()
    return base.copy(
        arrangement = RecapLayout.Dial,
        lead = null,
        heroValue = (leader.share * 100).roundToInt().toLong(),
        heroUnit = context.getString(R.string.recap_hero_percent_unit),
        ringFraction = leader.share.toFloat(),
        ringLabel = context.getString(R.string.recap_genres_leader, leader.name),
        statLine = context.getString(R.string.recap_genres_count, genres.size),
        personaLine = null,
        listLabel = context.getString(R.string.recap_genre_bars),
        list = genres.take(5).map {
            RecapCardItem(it.name, it.minutes.toInt(), null, null,
                weight = it.minutes.toFloat(),
                caption = context.getString(R.string.recap_value_minutes, it.minutes))
        },
    )
}

/** The window as it was spent: a column per week or month, and three numbers under the chart. */
private fun timeCard(
    context: Context,
    base: RecapCardData,
    stats: RecapStats,
    period: RecapPeriod,
): RecapCardData? {
    if (stats.buckets.isEmpty()) return null
    val columns = stats.buckets.takeLast(WAVE_PAGE_COLUMNS)
    val figure = recapMinutesFigure(context, stats.minutes)
    return base.copy(
        arrangement = RecapLayout.Wave,
        lead = null,
        leadLabel = context.getString(R.string.recap_card_time),
        heroValue = figure.first,
        heroUnit = figure.second,
        heroCaption = null,
        personaLine = null,
        listLabel = context.getString(
            if (period == RecapPeriod.Month) R.string.recap_wave_weeks else R.string.recap_wave_months,
        ),
        list = emptyList(),
        columns = columns.map { it.minutes },
        columnStart = columns.firstOrNull()?.name?.let(::recapBucketTick),
        columnEnd = columns.lastOrNull()?.name?.let(::recapBucketTick),
        cells = listOf(
            RecapCardStat(formatRecapCount(stats.days.toLong()), context.getString(R.string.recap_note_days)),
            RecapCardStat(formatRecapCount(stats.dailyMinutes), context.getString(R.string.recap_note_per_day)),
            RecapCardStat(formatRecapCount(stats.longestRunMinutes), context.getString(R.string.recap_note_minutes)),
        ),
    )
}

/** The records, led by the one with the most minutes in it. */
private fun albumCard(
    context: Context,
    base: RecapCardData,
    stats: RecapStats,
    art: Map<String, Bitmap?>,
): RecapCardData? {
    val albums = stats.topAlbums
    val top = albums.firstOrNull() ?: return null
    return base.copy(
        arrangement = RecapLayout.Marquee,
        leadLabel = context.getString(R.string.recap_card_albums),
        lead = card(top, art),
        statLine = context.getString(R.string.recap_albums_count, albums.size),
        personaLine = null,
        listLabel = context.getString(R.string.recap_album_rest),
        list = albums.drop(1).map {
            RecapCardItem(it.name, it.plays, it.artworkUrl, art[it.artworkUrl],
                weight = it.minutes.toFloat(),
                caption = context.getString(R.string.recap_value_minutes, it.minutes))
        },
        cells = listOf(
            RecapCardStat(formatRecapCount(top.minutes), context.getString(R.string.recap_note_minutes)),
            RecapCardStat(formatRecapCount(top.plays.toLong()), context.getString(R.string.recap_cell_plays)),
            RecapCardStat(formatRecapCount(albums.size.toLong()), context.getString(R.string.recap_note_names)),
        ),
    )
}

/** How the listening was done, with the one meter the numbers actually fill. */
private fun personalityCard(context: Context, base: RecapCardData, stats: RecapStats): RecapCardData? {
    val mood = stats.mood ?: return null
    val minutesPerPlay = if (stats.plays > 0) stats.minutes / stats.plays else 0L
    val band = stats.persona?.let { recapBandName(context, it) }.orEmpty()
    val headline = context.getString(
        when (mood) {
            ListeningMood.Devoted -> R.string.recap_mood_devoted
            ListeningMood.Explorer -> R.string.recap_mood_explorer
            ListeningMood.Nocturnal -> R.string.recap_mood_nocturnal
            ListeningMood.Ritual -> R.string.recap_mood_ritual
            ListeningMood.Steady -> R.string.recap_mood_steady
        },
    )
    val line = when (mood) {
        ListeningMood.Devoted -> context.getString(R.string.recap_mood_devoted_line,
            (stats.topArtistShare * 100).roundToInt(), stats.topArtists.firstOrNull()?.name.orEmpty())
        ListeningMood.Explorer -> context.getString(R.string.recap_mood_explorer_line,
            stats.newArtists, stats.plays)
        ListeningMood.Nocturnal -> context.getString(R.string.recap_mood_nocturnal_line, band)
        ListeningMood.Ritual -> context.getString(R.string.recap_mood_ritual_line, minutesPerPlay, stats.days)
        ListeningMood.Steady -> context.getString(R.string.recap_mood_steady_line, stats.artists, stats.days)
    }
    return base.copy(
        arrangement = RecapLayout.Persona,
        lead = null,
        leadLabel = context.getString(R.string.recap_card_persona),
        headline = headline,
        statLine = line,
        personaLine = null,
        list = emptyList(),
        meter = stats.discoveryShare.toFloat(),
        meterLeft = context.getString(R.string.recap_meter_new),
        meterRight = context.getString(R.string.recap_meter_familiar),
        notes = listOfNotNull(
            RecapCardNote(context.getString(R.string.recap_note_names), formatRecapCount(stats.artists.toLong())),
            stats.genres.size.takeIf { it > 0 }
                ?.let { RecapCardNote(context.getString(R.string.recap_note_genres), "$it") },
            RecapCardNote(context.getString(R.string.recap_note_new), formatRecapCount(stats.newArtists.toLong())),
            stats.decade?.let { RecapCardNote(context.getString(R.string.recap_note_decade), it) },
        ),
    )
}

/** The findings with no card of their own, kept together rather than thrown away. */
private fun findingsCard(context: Context, base: RecapCardData, stats: RecapStats): RecapCardData? {
    val notes = listOfNotNull(
        stats.newArtists.takeIf { it > 0 }?.let {
            RecapCardNote(context.getString(R.string.recap_note_new), formatRecapCount(it.toLong()))
        },
        stats.decade?.let { RecapCardNote(context.getString(R.string.recap_note_decade), it) },
        stats.busiestMonth?.let { RecapCardNote(context.getString(R.string.recap_note_month), it) },
        stats.diversePeriod?.let {
            RecapCardNote(context.getString(R.string.recap_note_widest),
                "$it · " + context.getString(R.string.recap_value_names, stats.diversePeriodCount))
        },
    )
    if (notes.isEmpty()) return null
    // The longest sitting leads the card because it is the one finding the notes below it don't cover.
    val sitting = recapMinutesFigure(context, stats.longestRunMinutes)
    return base.copy(
        arrangement = RecapLayout.Face,
        lead = null,
        leadLabel = context.getString(R.string.recap_card_more),
        heroValue = sitting.first,
        heroUnit = sitting.second,
        heroCaption = context.getString(R.string.recap_note_longest),
        headline = context.getString(R.string.recap_subtitle),
        statLine = context.getString(R.string.recap_plays, stats.plays),
        personaLine = null,
        list = emptyList(),
        notes = notes,
    )
}

private fun note(context: Context, label: Int, value: String) =
    RecapCardNote(context.getString(label), value)

private fun note(context: Context, label: Int, percent: Int) =
    RecapCardNote(context.getString(label), context.getString(R.string.recap_value_percent, percent))

private fun date(context: Context, label: Int, at: Long): RecapCardNote? =
    formatRecapDay(at)?.let { RecapCardNote(context.getString(label), it) }

/** "12 Feb – 30 Nov", or the one date a track was only ever heard on. */
private fun span(context: Context, item: RecapItem): String? {
    val first = formatRecapDay(item.firstPlayedAt) ?: return null
    val last = formatRecapDay(item.lastPlayedAt) ?: return null
    return if (first == last) first else context.getString(R.string.recap_value_span, first, last)
}

private fun formatRecapDay(epochMs: Long): String? {
    if (epochMs <= 0L) return null
    return runCatching { DAY.format(Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault())) }.getOrNull()
}

private fun percent(part: Long, whole: Long): Int = if (whole <= 0L) 0 else (part * 100.0 / whole).roundToInt()

/** A day the way a card has room for it: no year, no padding, in the listener's own language. */
private val DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())

/** How many weeks or months one chart can hold before its columns get too thin to read. */
private const val WAVE_PAGE_COLUMNS = 14
