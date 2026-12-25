package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.LayoutInfo
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.ext.junit.rules.ActivityScenarioRule
import java.io.File

/**
 * Measures the room round everything a test shows: [faults] names each thing that touches or leaves its box, is cut, or
 * lies over its neighbour, and a page with one is drawn into [dir]. For the Settings pages (SettingsSpacingShot) and
 * the Shop (ShopSpacingShot).
 */
internal class SpacingSweep(private val rule: AndroidComposeTestRule<ActivityScenarioRule<ComponentActivity>, ComponentActivity>, private val density: Float, private val dir: File) {
    /** Something with a place: a box drawn behind others, or what lies in one. */
    private class Thing(val name: String, val at: Rect, val box: Boolean)

    val faults = LinkedHashSet<String>()

    private fun kids(n: LayoutInfo): List<LayoutInfo> {
        val m = n.javaClass.methods.first { it.name.startsWith("getChildren") && it.parameterCount == 0 }
        return (m.invoke(n) as List<*>).filterIsInstance<LayoutInfo>()
    }

    private fun solid(modifier: Any): Boolean {
        val c = modifier.javaClass
        if (c.simpleName != "BackgroundElement") return false
        fun field(n: String) = c.declaredFields.firstOrNull { it.name == n }?.apply { isAccessible = true }?.get(modifier)
        if (field("brush") != null) return true
        val alpha = (field("color") as? Long)?.let { androidx.compose.ui.graphics.Color(it.toULong()).alpha } ?: 1f
        return alpha > 0.05f
    }

    /** Where this is drawn, scaled as its layers scale it (a picture made smaller to fit). */
    private fun LayoutCoordinates.place(): Rect {
        val a = localToRoot(Offset.Zero)
        val b = localToRoot(Offset(size.width.toFloat(), size.height.toFloat()))
        return Rect(minOf(a.x, b.x), minOf(a.y, b.y), maxOf(a.x, b.x), maxOf(a.y, b.y))
    }

    /** What lies in [n], under the box [inside]: checks each box as it closes. */
    private fun walk(n: LayoutInfo, texts: Map<Int, TextLayoutResult>, where: String): List<Thing> {
        if (!n.isPlaced || !n.isAttached) return emptyList()
        val info = n.getModifierInfo()
        val inner = kids(n).flatMap { walk(it, texts, where) }.toMutableList()
        val at = n.coordinates.place()
        val shrunk = if (n.coordinates.size.width > 0) at.width / n.coordinates.size.width else 1f
        val text = texts[n.semanticsId]
        if (text != null && text.layoutInput.text.isNotBlank()) {
            val words = text.layoutInput.text.text.take(40)
            val given = n.coordinates.size
            var left = (0 until text.lineCount).minOf { text.getLineLeft(it) }
            var right = (0 until text.lineCount).maxOf { text.getLineRight(it) }
            // Words ranged to the end are measured in all the room there was, then drawn in a box their own size.
            if (left < -1 || right > given.width + 1) { right = minOf(right - left, given.width + 0f); left = 0f }
            // Ellipsized, or bigger than the place it was given (hasVisualOverflow says so of nearly everything here).
            if ((0 until text.lineCount).any { text.isLineEllipsized(it) } || text.lastBaseline > given.height + 1) faults += "$where: cut: \"$words\""
            // The letters, not their line boxes.
            val ink = text.layoutInput.style.fontSize.let { if (it.isSp) it.value * density * n.density.fontScale else 0f } * 0.72f
            val top = at.top + (text.firstBaseline - ink) * shrunk
            inner += Thing("\"$words\"", Rect(at.left + left * shrunk, top, at.left + right * shrunk, at.top + text.lastBaseline * shrunk), false)
        } else if (inner.isEmpty() && info.any { it.modifier.javaClass.simpleName.startsWith("DrawBehind") } && at.width > 0 && at.width < 48 * density) {
            inner += Thing("picture", at, false)
        }
        val back = info.firstOrNull { solid(it.modifier) } ?: return inner
        val box = back.coordinates.place()
        if (box.width < 2 || box.height < 2) return emptyList()
        check(box, inner, where)
        return listOf(Thing("box ${(box.width / density).toInt()}x${(box.height / density).toInt()}", box, true))
    }

    private fun check(box: Rect, things: List<Thing>, where: String) {
        val b = "in ${(box.width / density).toInt()}x${(box.height / density).toInt()} box"
        for (t in things) {
            // PictureFit's clear-space rule, the one the Make it yours sweep measures by: something that fills the
            // box across (or down) is meant to reach its ends.
            val across = PictureFit.across(box, t.at, density)
            val down = PictureFit.down(box, t.at, density)
            val tight = PictureFit.tight(box, t.at, if (t.box) PictureFit.Nested else PictureFit.Words, density, spans = true)
            if (tight.isNotEmpty() && box.width < 700 * density && !(t.box && (across || down))) faults += "$where: ${t.name} $b: ${tight.joinToString()}"
        }
        // One thing alone in a small box sits in its middle.
        val only = things.singleOrNull()
        if (only != null && box.width < 60 * density && box.height < 60 * density) {
            val dx = PictureFit.offMiddle(box, only.at, density).x
            if (kotlin.math.abs(dx) > PictureFit.Middle.value && !only.box) faults += "$where: ${only.name} $b: off centre by %.1f".format(dx)
        }
        for (i in things.indices) for (j in i + 1 until things.size) {
            val o = things[i].at.intersect(things[j].at)
            if (things[i].box && things[j].box) continue
            if (o.width > 1.5f * density && o.height > 1.5f * density) faults += "$where: ${things[i].name} over ${things[j].name}"
        }
    }

    private fun texts(n: SemanticsNode, into: HashMap<Int, TextLayoutResult>) {
        n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.let { get ->
            val l = ArrayList<TextLayoutResult>()
            get(l)
            l.firstOrNull()?.let { into[n.layoutInfo.semanticsId] = it }
        }
        n.children.forEach { texts(it, into) }
    }

    /** Measures what is shown now, called [where]; a picture of it is kept when it has faults, or to [draw]. */
    fun sweep(where: String, draw: Boolean) {
        rule.mainClock.advanceTimeBy(1200)
        val before = faults.size
        val root = rule.onRoot(useUnmergedTree = true).fetchSemanticsNode()
        val t = HashMap<Int, TextLayoutResult>().also { texts(root, it) }
        walk(root.layoutInfo, t, where)
        if (!draw && faults.size == before) return
        val b = root.boundsInRoot
        val h = root.children.maxOfOrNull { it.boundsInRoot.bottom }?.coerceIn(100f, 2760f) ?: b.bottom
        val all = SettingsClarityShot.picture(rule.activity)
        val bmp = Bitmap.createBitmap(all, 0, 0, b.right.toInt().coerceAtMost(all.width), h.toInt().coerceAtMost(all.height))
        File(dir, where.replace(Regex("[^A-Za-z0-9.-]+"), "-") + ".png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
