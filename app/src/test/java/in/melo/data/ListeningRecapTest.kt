package `in`.melo.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

/**
 * The recap's arithmetic, with no Android and no files in it: a window, the plays inside it, the
 * stretches those plays turned into, and the numbers the cards are allowed to print.
 */
class ListeningRecapTest {
    private val utc = ZoneOffset.UTC
    private val now = at("2026-12-03T12:00:00Z")

    private fun at(text: String) = Instant.parse(text).toEpochMilli()

    private fun play(id: String, title: String, artist: String, playedAt: Long) =
        HistoryEntry(Music(id, title, artist, MusicKind.Track, imageUrl = "https://art/$id"), playedAt)

    private fun listened(id: String, startedAt: String, playedMs: Long) = ListeningSegment(at(startedAt), playedMs, id)

    @Test fun monthWindowStartsAtTheFirstOfTheMonthInTheListenersOwnZone() {
        assertEquals(at("2026-12-01T00:00:00Z"), recapStart(RecapPeriod.Month, now, utc))
        assertEquals(at("2026-01-01T00:00:00Z"), recapStart(RecapPeriod.Year, now, utc))
        assertEquals(0L, recapStart(RecapPeriod.All, now, utc))
    }

    @Test fun playsOutsideTheWindowAreNotCounted() {
        val entries = listOf(play("ytm:a", "A", "Alpha", at("2026-11-30T23:59:00Z")), play("ytm:b", "B", "Beta", at("2026-12-02T09:00:00Z")))
        val segments = listOf(listened("ytm:a", "2026-11-30T23:59:00Z", 200_000), listened("ytm:b", "2026-12-02T09:00:00Z", 200_000))
        assertEquals(1, recapOf(entries, segments, RecapPeriod.Month, now, utc).plays)
        assertEquals(2, recapOf(entries, segments, RecapPeriod.All, now, utc).plays)
        // Only the December stretch is inside the month: three minutes of it, not the whole file.
        assertEquals(3L, recapOf(entries, segments, RecapPeriod.Month, now, utc).minutes)
        assertEquals(6L, recapOf(entries, segments, RecapPeriod.All, now, utc).minutes)
    }

    @Test fun aTrackPausedEarlyCountsTheSecondsItActuallyPlayed() {
        val entries = listOf(play("ytm:a", "A", "Alpha", at("2026-12-02T09:00:00Z")))
        val segments = listOf(listened("ytm:a", "2026-12-02T09:00:00Z", 20_000))
        val stats = recapOf(entries, segments, RecapPeriod.Month, now, utc)
        assertEquals(0L, stats.minutes)
        assertEquals(1, stats.plays)
    }

    @Test fun artistsAreCreditedAsWholeAndRankedByStarts() {
        val entries = listOf(
            play("ytm:a", "A", "Asha Bhosle", at("2026-12-02T09:00:00Z")),
            play("ytm:b", "B", "Asha Bhosle", at("2026-12-02T10:00:00Z")),
            play("ytm:c", "C", "Lata Mangeshkar", at("2026-12-02T11:00:00Z")),
            play("ytm:d", "D", " ", at("2026-12-02T12:00:00Z")),
        )
        val stats = recapOf(entries, emptyList(), RecapPeriod.Month, now, utc)
        assertEquals(2, stats.artists)
        assertEquals(listOf("Asha Bhosle", "Lata Mangeshkar"), stats.topArtists.map { it.name })
        assertEquals(listOf(2, 1), stats.topArtists.map { it.plays })
        assertEquals("https://art/ytm:a", stats.topArtists.first().artworkUrl)
    }

    @Test fun fiveIsTheWholeDeckAndTheSameTrackKeepsOneSleeve() {
        val entries = (1..9).map { play("ytm:t$it", "T$it", "Artist", at("2026-12-02T0${it % 6}:00:00Z")) } +
            play("ytm:t1", "T1 again", "Artist", at("2026-12-02T07:00:00Z"))
        val stats = recapOf(entries, emptyList(), RecapPeriod.Month, now, utc)
        assertEquals(5, stats.topTracks.size)
        val first = stats.topTracks.first()
        assertEquals("T1", first.name)
        assertEquals(2, first.plays)
        assertEquals(1, stats.topTracks.count { it.name.startsWith("T1") })
    }

    @Test fun minutesChooseTheBandOfTheDay() {
        val entries = listOf(play("ytm:a", "A", "Alpha", at("2026-12-02T23:30:00Z")))
        val segments = listOf(
            listened("ytm:a", "2026-12-02T23:30:00Z", 900_000),
            listened("ytm:a", "2026-12-02T14:00:00Z", 60_000),
        )
        val stats = recapOf(entries, segments, RecapPeriod.Month, now, utc)
        assertEquals(23, stats.busiestHour)
        assertEquals(ListeningPersona.Night, stats.persona)
        assertEquals(ListeningPersona.Dawn, personaOf(6))
        assertEquals(ListeningPersona.LateNight, personaOf(4))
        assertEquals(ListeningPersona.Evening, personaOf(17))
    }

    @Test fun nothingListenedToYetIsAnEmptyRecap() {
        val stats = recapOf(emptyList(), emptyList(), RecapPeriod.Year, now, utc)
        assertTrue(stats.isEmpty)
        assertNull(stats.persona)
        assertTrue(stats.topArtists.isEmpty() && stats.topTracks.isEmpty())
    }

    /**
     * YouTube Music hands over its bylines already joined with separators of its own, and the card
     * prints the artist's name as the largest thing on it. A count token is not a person either.
     */
    @Test fun bylinesAreCleanedOfSeparatorsAndSubscriberCounts() {
        assertEquals("Abeer Pandit · Rohansh Pandit · Akasa",
            recapArtistName("& · Abeer Pandit · • · 6.7M Rohansh Pandit · , · Akasa ·"))
        assertEquals("Ariana Grande · Doja Cat", recapArtistName("Ariana Grande, Doja Cat"))
        assertEquals("Ariana Grande · Doja Cat", recapArtistName("Ariana Grande & Doja Cat"))
        assertEquals("Alpha", recapArtistName("Alpha"))
        assertEquals("a name that opens like a count keeps its opening", "8Miles", recapArtistName("8Miles"))
        assertEquals("a byline of nothing but separators says nothing", "", recapArtistName("  · , · "))
    }

    @Test fun oneArtistUnderThreeBylineSpellingsIsStillOneRow() {
        val entries = listOf(
            play("ytm:1", "One", "Jaydon, 1.2M", at("2026-12-02T10:00:00Z")),
            play("ytm:2", "Two", "Jaydon · • ·", at("2026-12-02T11:00:00Z")),
            play("ytm:3", "Three", "Jaydon", at("2026-12-02T12:00:00Z")),
        )
        val stats = recapOf(entries, emptyList(), RecapPeriod.Month, now, utc)
        assertEquals(listOf("Jaydon"), stats.topArtists.map(RecapItem::name))
        assertEquals(3, stats.topArtists.single().plays)
    }

    /** The wave card's columns: every minute in one, oldest first, none of them invented. */
    @Test fun bucketsAreTheWindowCutIntoWeeksOldestFirst() {
        val entries = listOf(
            play("ytm:a", "A", "Alpha", at("2026-11-25T10:00:00Z")),
            play("ytm:b", "B", "Alpha", at("2026-12-02T10:00:00Z")),
        )
        val segments = listOf(
            listened("ytm:b", "2026-12-02T10:00:00Z", 300_000),
            listened("ytm:a", "2026-11-25T10:00:00Z", 120_000),
        )
        val month = recapOf(entries, segments, RecapPeriod.Month, now, utc)
        assertEquals(listOf("2026-11-30"), month.buckets.map(RecapSlice::name))
        assertEquals(listOf(5L), month.buckets.map(RecapSlice::minutes))

        val everything = recapOf(entries, segments, RecapPeriod.All, now, utc)
        assertEquals(listOf("2026-11", "2026-12"), everything.buckets.map(RecapSlice::name))
        assertEquals(listOf(2L, 5L), everything.buckets.map(RecapSlice::minutes))
        assertEquals(2.0 / 7.0, everything.buckets.first().share, 1e-6)
    }
}
