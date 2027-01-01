package io.github.zahakj.tandem.ui

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.data.StatSpan
import io.github.zahakj.tandem.data.StatTimes
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.DayOfWeek

/** Small things seen last: Move left and right at the ends, and a month's name inside a sentence. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LastLooksTest {
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()

    @Before fun words() { Lang.init(ctx); Lang.choose("en") }
    @After fun back() = Lang.choose(Lang.SYSTEM)

    @Test fun movingIsOfferedOnlyWhereThereIsAWay() {
        val bar = OwnApps.bar()
        assertTrue("$bar", bar.size > 2)
        fun ids(id: String) = OwnApps.moveActions(ctx, id, MoveWays()).map { it.id }
        assertEquals(listOf("right"), ids(bar.first()))
        assertEquals(listOf("left", "right"), ids(bar[1]))
        assertEquals(listOf("left"), ids(bar.last()))
        assertEquals(listOf(Glyph.Back, Glyph.Forward), OwnApps.moveActions(ctx, bar[1], MoveWays()).map { it.glyph })
    }

    /** What was offered stays while the menu is open: the row pressed never goes from under the highlight. */
    @Test fun aRowStaysWhileItsMenuIsOpen() {
        val ways = MoveWays()
        var at = 1
        fun ids() = ways.actions({ at + it in 0..2 }) { at += it }.map { it.id }
        assertEquals(listOf("left", "right"), ids())
        at = 2; assertEquals(listOf("left", "right"), ids())
        val fresh = MoveWays()
        assertEquals(listOf("left"), fresh.actions({ at + it in 0..2 }) {}.map { it.id })
    }

    @Test fun aMonthInASentenceIsWrittenAsTheLanguageDoes() {
        val month = StatTimes.back(StatSpan.Month, 0, StatsData.today, DayOfWeek.MONDAY)
        for (tag in listOf("fr", "es", "pt-BR")) {
            Lang.choose(tag)
            for (now in listOf(7_200L, 1_800L)) StatsText.change(month, now, 3_600L)!!.first.let { s -> assertTrue("$tag: $s", s.none(Char::isUpperCase)) }
            assertTrue("$tag, alone: ${StatsText.title(month)}", StatsText.title(month).first().isUpperCase())
        }
        Lang.choose("en")
        assertTrue(StatsText.change(month, 7_200L, 3_600L)!!.first.any(Char::isUpperCase))
    }
}
