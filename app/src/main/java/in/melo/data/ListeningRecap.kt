package `in`.melo.data

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

/** The window a recap is read over. */
enum class RecapPeriod { Month, Year, All }

/**
 * The band of the day you listen most in. Named the way a person would describe it back to them —
 * "you listen at night" is the finding, "17% of minutes fell in hour 22" is not.
 */
enum class ListeningPersona { LateNight, Dawn, Morning, Afternoon, Evening, Night }

/**
 * One sentence about how the listening was done rather than what was listened to. Each rule is a
 * number the listener could check in their own history, so the card never claims a feeling it
 * cannot show the arithmetic for.
 */
enum class ListeningMood { Devoted, Explorer, Nocturnal, Ritual, Steady }

/** An artist, track or album, with how often it was started and how long it actually held the room. */
data class RecapItem(
    val name: String,
    val plays: Int,
    val artworkUrl: String?,
    val minutes: Long = 0L,
    val firstPlayedAt: Long = 0L,
    val lastPlayedAt: Long = 0L,
)

/** One genre's share of the window, for the distribution bar. */
data class RecapSlice(val name: String, val minutes: Long, val share: Double)

/** Everything one recap card reads. Built from the device's own history, never from a request. */
data class RecapStats(
    val minutes: Long,
    val plays: Int,
    val artists: Int,
    val persona: ListeningPersona?,
    val busiestHour: Int?,
    val topArtists: List<RecapItem>,
    val topTracks: List<RecapItem>,
    val topAlbums: List<RecapItem> = emptyList(),
    val genres: List<RecapSlice> = emptyList(),
    val days: Int = 0,
    val dailyMinutes: Long = 0L,
    val longestRunMinutes: Long = 0L,
    val newArtists: Int = 0,
    /** Share of the plays in the window that were a first listen with that artist. */
    val discoveryShare: Double = 0.0,
    /** Share of every minute in the window that went to the leading artist. */
    val topArtistShare: Double = 0.0,
    /** How far ahead of the rest of the artists heard the leading one is, as a percentage. */
    val topArtistPercentile: Double = 0.0,
    /** "90s", from the release years the files actually carry. Null when none of them do. */
    val decade: String? = null,
    /** The stretch of the window where the widest range of artists or genres came up. */
    val diversePeriod: String? = null,
    val diversePeriodCount: Int = 0,
    /** The calendar month with the most minutes in it, named the way a person would say it. */
    val busiestMonth: String? = null,
    val mood: ListeningMood? = null,
    /** The window cut into the stretches a person would name, oldest first: weeks, or months. */
    val buckets: List<RecapSlice> = emptyList(),
) {
    val isEmpty: Boolean get() = plays == 0 && minutes == 0L
    val hours: Double get() = minutes / 60.0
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

/** Two stretches this far apart are still one sitting; any longer and the room emptied. */
private const val RUN_GAP_MS = 90_000L

/**
 * Adds up what was listened to. [entries] are the plays kept on this device — one per track
 * started — and [segments] the stretches of listening those plays turned into, so a track paused
 * after twenty seconds counts as twenty seconds and not as three minutes.
 *
 * Artists are counted as credited: the artist line the track carries is the artist, so a duet is
 * one artist rather than two invented ones.
 *
 * Minutes always come from segments and never from a track's own length, because a track that was
 * started is not a track that was heard. Counts come from plays. Where the two disagree the card
 * says so rather than picking the flattering one.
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

    // The newest credit a track was ever filed under, across the whole history, so a track first
    // played last year still resolves to an artist, an album and a genre inside this window.
    val known = HashMap<String, Music>()
    for (entry in entries) known.putIfAbsent(entry.track.id, entry.track)

    // The first time each artist was ever heard on this device, which is what makes "discovered
    // this month" a fact rather than a guess.
    val firstArtistHear = HashMap<String, Long>()
    for (entry in entries) {
        val artist = recapArtistName(entry.track.subtitle)
        if (artist.isEmpty()) continue
        val seen = firstArtistHear[artist]
        if (seen == null || entry.playedAt < seen) firstArtistHear[artist] = entry.playedAt
    }

    var minutes = 0L
    val artistMinutes = HashMap<String, Long>()
    val trackMinutes = HashMap<String, Long>()
    val albumMinutes = HashMap<String, Long>()
    val genreMinutes = HashMap<String, Long>()
    val decadeMinutes = HashMap<Int, Long>()
    val byHour = HashMap<Int, Long>(24)
    val days = HashSet<LocalDate>()
    // The window read in the stretches a person would name: weeks for one month, months for a year.
    val spread = LinkedHashMap<String, MutableSet<String>>()
    val bucketMinutes = LinkedHashMap<String, Long>()
    val monthMinutes = LinkedHashMap<String, Long>()
    for (segment in listened) {
        minutes += segment.playedMs
        val at = Instant.ofEpochMilli(segment.startedAt).atZone(zone)
        byHour[at.hour] = (byHour[at.hour] ?: 0L) + segment.playedMs
        days += at.toLocalDate()
        val month = YearMonth.from(at).toString()
        monthMinutes[month] = (monthMinutes[month] ?: 0L) + segment.playedMs
        // Every minute belongs to a column, including the ones on a track no page ever described.
        val bucket = if (period == RecapPeriod.Month) recapWeek(at.toLocalDate()) else at.toLocalDate().toString().take(7)
        bucketMinutes[bucket] = (bucketMinutes[bucket] ?: 0L) + segment.playedMs
        val track = known[segment.trackId] ?: continue
        val artist = recapArtistName(track.subtitle)
        if (artist.isNotEmpty()) artistMinutes[artist] = (artistMinutes[artist] ?: 0L) + segment.playedMs
        trackMinutes[track.id] = (trackMinutes[track.id] ?: 0L) + segment.playedMs
        if (track.album.isNotBlank()) albumMinutes[track.album] = (albumMinutes[track.album] ?: 0L) + segment.playedMs
        if (track.genre.isNotBlank()) genreMinutes[track.genre] = (genreMinutes[track.genre] ?: 0L) + segment.playedMs
        val year = recapYear(track)
        if (year in 1900..2100) decadeMinutes[year / 10] = (decadeMinutes[year / 10] ?: 0L) + segment.playedMs
        spread.getOrPut(bucket) { HashSet() }.add(artist.ifEmpty { track.title })
    }

    val busiestHour = byHour.maxByOrNull { it.value }?.takeIf { it.value > 0 }?.key

    val byArtist = LinkedHashMap<String, Int>()
    val artistArtwork = HashMap<String, String>()
    val artistFirst = HashMap<String, Long>()
    val artistLast = HashMap<String, Long>()
    for (entry in played) {
        val artist = recapArtistName(entry.track.subtitle)
        if (artist.isEmpty()) continue
        byArtist[artist] = (byArtist[artist] ?: 0) + 1
        artistFirst[artist] = minOf(artistFirst[artist] ?: entry.playedAt, entry.playedAt)
        artistLast[artist] = maxOf(artistLast[artist] ?: entry.playedAt, entry.playedAt)
        // A credited artist gets the sleeve of the first of its tracks that had one.
        if (artist !in artistArtwork && entry.track.imageUrl != null) artistArtwork[artist] = entry.track.imageUrl
    }

    // One play of the same track seen twice keeps the name and the artwork it was credited with first.
    val byTrack = LinkedHashMap<String, RecapItem>()
    val albumPlays = HashMap<String, Int>()
    val albumArtwork = HashMap<String, String>()
    val albumFirst = HashMap<String, Long>()
    val albumLast = HashMap<String, Long>()
    for (entry in played) {
        val seen = byTrack[entry.track.id]
        byTrack[entry.track.id] = RecapItem(
            name = seen?.name ?: entry.track.title,
            plays = (seen?.plays ?: 0) + 1,
            artworkUrl = seen?.artworkUrl ?: entry.track.imageUrl,
            firstPlayedAt = minOf(seen?.firstPlayedAt ?: entry.playedAt, entry.playedAt),
            lastPlayedAt = maxOf(seen?.lastPlayedAt ?: entry.playedAt, entry.playedAt),
        )
        val album = entry.track.album
        if (album.isNotBlank()) {
            albumPlays[album] = (albumPlays[album] ?: 0) + 1
            albumFirst[album] = minOf(albumFirst[album] ?: entry.playedAt, entry.playedAt)
            albumLast[album] = maxOf(albumLast[album] ?: entry.playedAt, entry.playedAt)
            if (album !in albumArtwork && entry.track.imageUrl != null) albumArtwork[album] = entry.track.imageUrl
        }
    }
    // Minutes are a property of the track, not of the play, so they are added once here.
    val trackTotals = byTrack.map { (id, item) ->
        item.copy(
            minutes = trackMinutes[id] ?: 0L,
            artworkUrl = item.artworkUrl ?: known[id]?.imageUrl,
        )
    }

    val artistTotals = (byArtist.keys + artistMinutes.keys).distinct().map { artist ->
        RecapItem(
            name = artist,
            plays = byArtist[artist] ?: 0,
            artworkUrl = artistArtwork[artist],
            minutes = artistMinutes[artist] ?: 0L,
            firstPlayedAt = artistFirst[artist] ?: 0L,
            lastPlayedAt = artistLast[artist] ?: 0L,
        )
    }.sortedWith(compareByDescending<RecapItem> { it.minutes }.thenByDescending { it.plays })

    val albumTotals = (albumPlays.keys + albumMinutes.keys).distinct().map { album ->
        RecapItem(
            name = album,
            plays = albumPlays[album] ?: 0,
            artworkUrl = albumArtwork[album],
            minutes = albumMinutes[album] ?: 0L,
            firstPlayedAt = albumFirst[album] ?: 0L,
            lastPlayedAt = albumLast[album] ?: 0L,
        )
    }.sortedWith(compareByDescending<RecapItem> { it.minutes }.thenByDescending { it.plays })

    val genreTotals = genreMinutes.entries.sortedByDescending { it.value }.map { (name, ms) ->
        RecapSlice(name, ms / 60_000L, if (minutes > 0) ms.toDouble() / minutes else 0.0)
    }

    val discovered = played.count { entry ->
        val artist = recapArtistName(entry.track.subtitle)
        artist.isNotEmpty() && firstArtistHear[artist] == entry.playedAt
    }
    val topArtistMs = artistTotals.firstOrNull()?.minutes ?: 0L
    val ranked = artistTotals.size

    return RecapStats(
        minutes = minutes / 60_000L,
        plays = played.size,
        artists = byArtist.size,
        persona = busiestHour?.let(::personaOf),
        busiestHour = busiestHour,
        topArtists = artistTotals.take(TOP),
        topTracks = trackTotals.sortedWith(compareByDescending<RecapItem> { it.minutes }.thenByDescending { it.plays }).take(TOP),
        topAlbums = albumTotals.take(TOP),
        genres = genreTotals,
        days = days.size,
        dailyMinutes = if (days.isEmpty()) 0L else minutes / 60_000L / days.size,
        longestRunMinutes = longestRun(listened) / 60_000L,
        newArtists = discovered,
        discoveryShare = if (played.isEmpty()) 0.0 else discovered.toDouble() / played.size,
        topArtistShare = if (minutes > 0) topArtistMs.toDouble() / minutes else 0.0,
        topArtistPercentile = if (ranked > 1) 100.0 * (ranked - 1) / ranked else if (ranked == 1) 100.0 else 0.0,
        decade = decadeMinutes.maxByOrNull { it.value }?.key?.let { "${it * 10}s" },
        diversePeriod = spread.maxByOrNull { it.value.size }?.key?.let(::recapBucketLabel),
        diversePeriodCount = spread.maxByOrNull { it.value.size }?.value?.size ?: 0,
        busiestMonth = monthMinutes.maxByOrNull { it.value }?.key?.let(::recapBucketLabel),
        buckets = bucketMinutes.toSortedMap().map { (key, ms) ->
            RecapSlice(key, ms / 60_000L, if (minutes > 0) ms.toDouble() / minutes else 0.0)
        },
        mood = moodOf(
            topArtistShare = if (minutes > 0) topArtistMs.toDouble() / minutes else 0.0,
            discoveryShare = if (played.isEmpty()) 0.0 else discovered.toDouble() / played.size,
            persona = busiestHour?.let(::personaOf),
            minutesPerPlay = if (played.isEmpty()) 0.0 else minutes / 60.0 / played.size,
            days = days.size,
        ),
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
 * The one mood that the numbers support, taken in this order: a single artist that dominated, then
 * a listening habit that kept finding new names, then the hour, then the shape of the days.
 */
internal fun moodOf(
    topArtistShare: Double,
    discoveryShare: Double,
    persona: ListeningPersona?,
    minutesPerPlay: Double,
    days: Int,
): ListeningMood = when {
    topArtistShare >= 0.40 -> ListeningMood.Devoted
    discoveryShare >= 0.50 -> ListeningMood.Explorer
    persona == ListeningPersona.LateNight || persona == ListeningPersona.Night -> ListeningMood.Nocturnal
    minutesPerPlay >= 6.0 || days >= 20 -> ListeningMood.Ritual
    else -> ListeningMood.Steady
}

/** Longest unbroken sitting: consecutive stretches with no more than [RUN_GAP_MS] between them. */
internal fun longestRun(segments: List<ListeningSegment>): Long {
    if (segments.isEmpty()) return 0L
    val ordered = segments.sortedBy { it.startedAt }
    var best = 0L
    var runStart = ordered.first().startedAt
    var runMs = 0L
    for (segment in ordered) {
        if (segment.startedAt - (runStart + runMs) > RUN_GAP_MS) runStart = segment.startedAt
        runMs += segment.playedMs
        if (runMs > best) best = runMs
    }
    return best
}

/** The Monday of the week a date falls in, used as the bucket key for a month's recap. */
private fun recapWeek(date: LocalDate): String = date.with(java.time.DayOfWeek.MONDAY).toString()

/** A bucket key the way a person would say it: "the week of 30 Nov", or "March 2026". */
internal fun recapBucketLabel(bucket: String): String {
    val month = bucket.length == 7 && bucket[4] == '-'
    return if (month) {
        val parts = bucket.split('-')
        "${YearMonth.of(parts[0].toInt(), parts[1].toInt()).month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)} ${parts[0]}"
    } else runCatching {
        val monday = LocalDate.parse(bucket)
        "the week of ${monday.dayOfMonth} ${monday.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)}"
    }.getOrDefault(bucket)
}

/** The same bucket in the few letters a chart's axis can hold: "30 Nov", or "Mar". */
internal fun recapBucketTick(bucket: String): String {
    val month = bucket.length == 7 && bucket[4] == '-'
    return runCatching {
        if (month) YearMonth.parse(bucket).month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)
        else {
            val monday = LocalDate.parse(bucket)
            "${monday.dayOfMonth} ${monday.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)}"
        }
    }.getOrDefault(bucket)
}

/** The year a track was released, from the field the library fills or the note a page left behind. */
internal fun recapYear(track: Music): Int {
    if (track.year in 1900..2100) return track.year
    return NoteYear.find(track.note)?.value?.toIntOrNull() ?: 0
}

/** A bare four-digit year inside a note, compiled once because every segment asks for it. */
private val NoteYear = Regex("""\b(19|20)\d{2}\b""")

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
