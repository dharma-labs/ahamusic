package `in`.melo.data

import java.time.Instant
import java.time.ZoneId

/** The window a recap is read over. */
enum class RecapPeriod { Month, Year, All }

/**
 * The band of the day you listen most in. Named the way a person would describe it back to them —
 * "you listen at night" is the finding, "17% of minutes fell in hour 22" is not.
 */
enum class ListeningPersona { LateNight, Dawn, Morning, Afternoon, Evening, Night }

/** An artist or track, with how often it was started inside the window. */
data class RecapItem(val name: String, val plays: Int, val artworkUrl: String?)

/** Everything one recap card reads. Built from the device's own history, never from a request. */
data class RecapStats(
    val minutes: Long,
    val plays: Int,
    val artists: Int,
    val persona: ListeningPersona?,
    val busiestHour: Int?,
    val topArtists: List<RecapItem>,
    val topTracks: List<RecapItem>,
) {
    val isEmpty: Boolean get() = plays == 0 && minutes == 0L
}

/**
 * The first instant inside [period], in the listener's own time zone: the start of this calendar
 * month, of this calendar year, or the beginning of everything kept.
 */
internal fun recapStart(period: RecapPeriod, now: Long, zone: ZoneId): Long {
    if (period == RecapPeriod.All) return 0L
    val firstDay = Instant.ofEpochMilli(now).atZone(zone).toLocalDate().let {
        if (period == RecapPeriod.Month) it.withDayOfMonth(1) else it.withDayOfYear(1)
    }
    return firstDay.atStartOfDay(zone).toInstant().toEpochMilli()
}

/**
 * Adds up what was listened to. [entries] are the plays kept on this device — one per track
 * started — and [segments] the stretches of listening those plays turned into, so a track paused
 * after twenty seconds counts as twenty seconds and not as three minutes.
 *
 * Artists are counted as credited: the artist line the track carries is the artist, so a duet is
 * one artist rather than two invented ones.
 */
internal fun recapOf(
    entries: List<HistoryEntry>,
    segments: List<ListeningSegment>,
    period: RecapPeriod,
    now: Long = System.currentTimeMillis(),
    zone: ZoneId = ZoneId.systemDefault(),
): RecapStats {
    val from = recapStart(period, now, zone)
    val played = entries.filter { it.playedAt >= from }
    val listened = segments.filter { it.startedAt >= from }

    val minutes = listened.sumOf { it.playedMs } / 60_000L
    val byHour = HashMap<Int, Long>(24)
    for (segment in listened) {
        val hour = Instant.ofEpochMilli(segment.startedAt).atZone(zone).hour
        byHour[hour] = (byHour[hour] ?: 0L) + segment.playedMs
    }
    val busiestHour = byHour.maxByOrNull { it.value }?.takeIf { it.value > 0 }?.key

    val byArtist = LinkedHashMap<String, Int>()
    val artistArtwork = HashMap<String, String>()
    for (entry in played) {
        val artist = recapArtistName(entry.track.subtitle)
        if (artist.isEmpty()) continue
        byArtist[artist] = (byArtist[artist] ?: 0) + 1
        // A credited artist gets the sleeve of the first of its tracks that had one.
        if (artist !in artistArtwork && entry.track.imageUrl != null) artistArtwork[artist] = entry.track.imageUrl
    }
    // One play of the same track seen twice keeps the name and the artwork it was credited with first.
    val byTrack = LinkedHashMap<String, RecapItem>()
    for (entry in played) {
        val seen = byTrack[entry.track.id]
        byTrack[entry.track.id] = RecapItem(
            name = seen?.name ?: entry.track.title,
            plays = (seen?.plays ?: 0) + 1,
            artworkUrl = seen?.artworkUrl ?: entry.track.imageUrl,
        )
    }

    return RecapStats(
        minutes = minutes,
        plays = played.size,
        artists = byArtist.size,
        persona = busiestHour?.let(::personaOf),
        busiestHour = busiestHour,
        topArtists = byArtist.entries.sortedByDescending { it.value }.take(TOP)
            .map { RecapItem(it.key, it.value, artistArtwork[it.key]) },
        topTracks = byTrack.values.sortedByDescending { it.plays }.take(TOP),
    )
}

/** Hours weighted by minutes, folded into the six bands a listener would recognise. */
internal fun personaOf(hour: Int): ListeningPersona = when (hour) {
    in 0..4 -> ListeningPersona.LateNight
    in 5..7 -> ListeningPersona.Dawn
    in 8..11 -> ListeningPersona.Morning
    in 12..16 -> ListeningPersona.Afternoon
    in 17..21 -> ListeningPersona.Evening
    else -> ListeningPersona.Night
}

/**
 * An artist line as it would be said back to the listener.
 *
 * The sources hand over a credited line with every separator they have in it — commas, bullets,
 * middots, bare ampersands — and, on the artist pages, a subscriber count standing where a name
 * should be. Split on all of them, drop what is only punctuation or a count, rebuild with one.
 */
internal fun recapArtistName(raw: String): String {
    val parts = raw.split(',', ';', '/', '&', '·', '•', '|', '\n')
        .map { it.trim().trimStart('-').trim().replace(LeadingCount, "").trim() }
        .filter { it.isNotEmpty() }
        .distinct()
    return parts.joinToString(" · ")
}

/**
 * A subscriber count standing where a name should be, glued to the name after it or left alone.
 * Only a count with a boundary after it counts, so "8Miles" keeps its opening.
 */
private val LeadingCount = Regex("""^\d{1,3}(?:[.,]\d+)?[KkMmBb](?:\s|$)""")

private const val TOP = 5
