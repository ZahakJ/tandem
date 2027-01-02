package io.github.zahakj.tandem.ui

import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

/** What a screen reader finds while one of the four tools fills both screens (Stats is the Journal over a year): its own buttons, and none of the page's behind it, which isn't drawn. */
@Config(qualifiers = "w2740dp-h1000dp-land-mdpi")
class FadedRowAloudShot : OneScreenPages() {
    private val tools = listOf("play next", "journal Month evening", "achievements played", "journal Year evening")

    private fun composed(v: View): View? = if (v is RootForTest) v else (v as? ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { composed(g.getChildAt(it)) } }

    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap(::all)

    /** Every button hint a screen reader can come to. */
    private fun heard(): List<SemanticsNode> {
        val v = composed(rule.activity.window.decorView)!!
        return all((v as RootForTest).semanticsOwner.unmergedRootSemanticsNode).filter { it.layoutInfo.isPlaced && v.accessibilityNodeProvider.createAccessibilityNodeInfo(it.id)?.isVisibleToUser == true }
    }

    private fun words(n: SemanticsNode) = all(n).flatMap { x -> x.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + x.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }.joinToString(" ")

    @Test fun onlyWhatShowsIsRead() {
        size = Size(832, 468); other = Size(538, 468)
        open()
        val some = pages().filter { it.first in tools }
        assertEquals(tools.toSet(), some.map { it.first }.toSet())
        val wrong = ArrayList<String>()
        for ((name, layout, open) in some) {
            go(layout, "en", {}, open); settle(900)
            shoot("aloud $name") { now ->
                val hints = heard().filter { it.config.getOrNull(SemanticsProperties.TestTag) == "button-hint" }
                if (hints.isEmpty()) wrong += "$name: its own buttons aren't read"
                val unseen = hints.filter { !drawn(now, it.boundsInRoot) }
                if (unseen.isNotEmpty()) wrong += "$name: read without being seen: ${unseen.map(::words)}"
                // One row shows, and no button stands in it twice: said twice, the other is the row behind.
                val twice = listOf("A", "B", "X", "Y").filter { b -> hints.count { b in words(it).split(' ') } > 1 }
                if (twice.isNotEmpty()) wrong += "$name: $twice read twice: ${hints.map(::words)}"
            }
        }
        sheetOut("aloud")
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }
}
