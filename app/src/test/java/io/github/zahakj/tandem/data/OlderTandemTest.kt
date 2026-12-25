package io.github.zahakj.tandem.data

import io.github.zahakj.tandem.release01414.SortOrder as OldSort
import io.github.zahakj.tandem.release01414.SmartRule as OldRule
import io.github.zahakj.tandem.release01414.GameStatus as OldStatus
import io.github.zahakj.tandem.release01414.Store as OldStore
import kotlinx.serialization.encodeToString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.ExecutorService

/** Going back to Tandem 0.14.14 and forward again: its own loader (release01414) over the files of this one. */
class OlderTandemTest {
    @get:Rule val tmp = TemporaryFolder()

    private val own = OwnData(listOf(OwnStatus("own:a", "Dropped", "cross", "peach")), mapOf("snes/a" to 9, "snes/b" to 3))

    /** One test, since the release's store opens its folder once. */
    @Test fun thereAndBackLosesNothing() {
        val dir = tmp.root
        val meta = mapOf("snes/a" to GameMeta(title = "A", rating = 0.5f, status = "own:a", statusAt = 7), "snes/b" to GameMeta(title = "B", status = "playing"))
        File(dir, "library.json").writeText(Store.json.encodeToString(meta))
        File(dir, "settings.json").writeText(Store.json.encodeToString(Settings(sort = SortOrder.MyRating, showTitles = true, welcomeDone = true)))
        File(dir, OwnStore.FILE).writeText(OwnStore.encode(own))

        OldStore.initIn(dir)
        assertEquals("own:a", OldStore.meta["snes/a"]?.status)
        assertEquals(0.5f, OldStore.meta["snes/a"]?.rating)
        // It has no name for the status, so the game shows as without one there.
        assertNull(OldStatus.of("own:a"))
        // An order it doesn't know is by name; the settings around it stay.
        assertEquals(OldSort.Name, OldStore.allSettings.sort)
        assertTrue(OldStore.allSettings.showTitles && OldStore.allSettings.welcomeDone)

        // It writes its files again (a favourite, a setting), and this Tandem reads them after.
        OldStore.update("snes/a") { it.copy(favorite = true) }
        OldStore.updateSettings { it.copy(showTitles = false) }
        val writer = OldStore::class.java.getDeclaredField("writer").apply { isAccessible = true }.get(OldStore) as ExecutorService
        writer.submit {}.get()

        val back = SafeJson.read<Map<String, GameMeta>>(File(dir, "library.json"), Store.json) { emptyMap() }
        assertEquals(meta.getValue("snes/a").copy(favorite = true), back["snes/a"])
        assertEquals(own, SafeJson.read<OwnData>(File(dir, OwnStore.FILE), Store.json) { OwnData() })
    }

    /** What the release does by itself: ten minutes of play there make a status it doesn't know Playing. */
    @Test fun aLongSessionThereReplacesTheStatus() {
        val m = io.github.zahakj.tandem.release01414.GameMeta(status = "own:a")
        assertEquals("playing", OldStatus.afterSession(m, OldStatus.PLAYING_AFTER_SECONDS, 9).status)
    }

    /** A smart folder by your own rating still opens there: it leaves that rule out. */
    @Test fun aRuleByYourRatingStillReads() {
        val text = Store.json.encodeToString(SmartRule(systems = listOf("snes"), statuses = listOf("own:a"), myRatingFrom = 0.8f, sort = SmartRule.SORT_MINE))
        val old = OldStore.json.decodeFromString<OldRule>(text)
        assertEquals(listOf("snes"), old.systems)
        assertEquals(listOf("own:a"), old.statuses)
    }

    /** 0.14.14's files as they are: no own.json, and every built-in status and downloaded rating read the same. */
    @Test fun itsFilesReadHere() {
        val old = OldStatus.entries.associate { "snes/${it.id}" to io.github.zahakj.tandem.release01414.GameMeta(rating = 0.7f, status = it.id) }
        val f = File(tmp.root, "library.json").apply { writeText(OldStore.json.encodeToString(old)) }
        val now = SafeJson.read<Map<String, GameMeta>>(f, Store.json) { emptyMap() }
        assertEquals(old.mapValues { it.value.status }, now.mapValues { it.value.playStatus?.id })
        assertTrue(now.values.all { it.rating == 0.7f })
        assertEquals(OwnData(), SafeJson.read<OwnData>(File(tmp.root, "none.json"), Store.json) { OwnData() })
    }
}
