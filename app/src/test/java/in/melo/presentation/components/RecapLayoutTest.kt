package `in`.melo.presentation.components

import org.junit.Assert.assertEquals
import org.junit.Test
import `in`.melo.data.RecapPeriod

/**
 * The exported card is arranged by the window being read, not by whoever asked for it: a month is a
 * gauge, a year is the poster, everything at once is the name set as large as the card can hold.
 */
class RecapLayoutTest {
    @Test fun everyWindowIsReadAsADifferentLayout() {
        assertEquals(RecapLayout.Dial, recapLayoutFor(RecapPeriod.Month))
        assertEquals(RecapLayout.Poster, recapLayoutFor(RecapPeriod.Year))
        assertEquals(RecapLayout.Marquee, recapLayoutFor(RecapPeriod.All))
    }

    @Test fun theThreeArrangementsAreDistinct() {
        assertEquals(3, RecapLayout.entries.distinct().size)
        assertEquals(4, RecapGround.entries.distinct().size)
    }
}
