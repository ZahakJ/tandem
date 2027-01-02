package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.graphics.RenderNode
import io.github.zahakj.tandem.HeapMap
import java.util.IdentityHashMap

/**
 * What Tandem holds in pictures and in layers at a moment, each with who holds it. A picture counts while anything of
 * Tandem's reaches it, on a screen or in a cache. A layer is a surface the graphics chip keeps for as long as its node is
 * drawn, seen or not: Android makes one for whatever is see-through as a whole or asks for it, in steps of 64 pixels.
 */
internal class HeldNow(vararg screens: Any) {
    class Thing(val bytes: Long, val what: String, val by: String)
    val pictures = ArrayList<Thing>()
    val layers = ArrayList<Thing>()
    /** Pictures no screen has: what a cache or a leftover keeps. */
    val beside = ArrayList<Thing>()
    /** Boxes of a page that was put away, still held by something that is on no screen: all their pictures with them. */
    var leftovers = 0
        private set
    val leftoversBy = HashMap<String, Int>()
    private val from = IdentityHashMap<Any, Any>()

    init {
        val todo = ArrayDeque<Any>()
        fun meet(o: Any, by: Any) { if (!foreign(o) && o !in from) { from[o] = by; todo.addLast(o) } }
        for (s in screens) meet(s, "screen")
        var onScreen = true
        val roots = HeapMap.roots()
        while (true) {
            if (todo.isEmpty()) { if (!onScreen) break; onScreen = false; for ((n, o) in roots) meet(o, n); continue }
            val o = todo.removeFirst()
            when {
                o is Bitmap -> if (!o.isRecycled) Thing(o.allocationByteCount.toLong(), "${o.width}x${o.height}", way(o)).let { pictures += it; if (!onScreen) beside += it }
                o is RenderNode -> layer(o)?.let { layers += it }
                // What only waits to be cleared holds nothing.
                o is java.lang.ref.Reference<*> -> Unit
                else -> { if (o.javaClass.name == NODE && !ask(o, "isAttached")) { if (!onScreen) leftovers++; leftoversBy.merge(holder(o), 1, Int::plus) }; HeapMap.parts(o).forEach { meet(it, o) } }
            }
        }
    }

    private fun layer(n: RenderNode): Thing? {
        if (!n.hasDisplayList() || n.width <= 0 || n.height <= 0 || !drawn(n)) return null
        val asked = n.useCompositingLayer
        if (!asked && !(n.alpha > 0f && n.alpha < 1f && n.hasOverlappingRendering())) return null
        fun up(v: Int) = (v + 63) / 64 * 64L
        return Thing(up(n.width) * up(n.height) * 4, "${n.width}x${n.height}${if (asked) " own" else ""} alpha ${n.alpha}", way(n))
    }

    private fun ask(node: Any, what: String) = node.javaClass.getMethod(what).invoke(node) == true

    /** Its box stands on a screen: one that isn't placed is in nobody's picture, and its surface is given back. */
    private fun drawn(o: Any): Boolean {
        var at: Any? = generateSequence(o) { from[it] }.take(400).firstOrNull { it.javaClass.name == NODE } ?: return true
        val up = at!!.javaClass.methods.firstOrNull { it.name.startsWith("getParent") && it.parameterCount == 0 && it.returnType.name == NODE }
        while (at != null) { if (!ask(at, "isPlaced") || !ask(at, "isAttached")) return false; at = up?.invoke(at) }
        return true
    }

    /** Who of Tandem's holds [o], the nearest first. */
    private fun way(o: Any): String {
        val names = ArrayList<String>()
        var at: Any? = o
        var steps = 0
        while (at != null && steps++ < 4000 && names.size < 4) {
            val n = if (at is String) at else at.javaClass.name.let { c -> if (c.startsWith("io.github.zahakj.")) c.substringAfterLast('.').substringBefore("\$\$Lambda").take(60) else if (c.startsWith("coil.memory.")) "coil" else null }
            if (n != null && names.lastOrNull() != n) names += n
            if (at is String) break
            at = from[at]
        }
        // A layer seldom knows who made it: its box's own modifiers do.
        return (if (o is RenderNode || o is Bitmap && o.allocationByteCount > 4_000_000) near(o) + " | " else "") + names.joinToString(" < ")
    }

    /** What holds a page that was put away: the last thing before its first box. */
    private fun holder(o: Any): String {
        val up = generateSequence(o) { from[it] }.take(4000).toList()
        val first = up.indexOfLast { it.javaClass.name == NODE && !ask(it, "isAttached") }
        return up.drop(first + 1).take(9).joinToString("<") { if (it is String) it else it.javaClass.name.substringAfterLast('.').substringBefore("\$\$Lambda").take(40) }
    }

    private fun near(o: Any): String {
        var at: Any? = o
        val said = LinkedHashSet<String>()
        var steps = 0
        while (at != null && at !is String && steps++ < 400 && said.size < 6) {
            if (at.javaClass.name.startsWith("androidx.compose.ui.")) for (p in HeapMap.parts(at)) {
                val c = p.javaClass.name
                if (c.startsWith("io.github.zahakj.")) said += c.substringAfterLast('.').substringBefore("\$\$Lambda").take(60)
            }
            at = from[at]
        }
        return said.joinToString(",")
    }

    private fun foreign(o: Any): Boolean = o !is Bitmap && o !is RenderNode && o !is android.graphics.Paint && o !is android.graphics.Shader && o !is android.graphics.drawable.Drawable && o !is android.view.View && (
        o is Class<*> || o is ClassLoader || o is Thread || o is ThreadGroup || o is android.content.Context || o is String || o is Number ||
            o.javaClass.name.let { n -> n.startsWith("android.") || FOREIGN.any(n::startsWith) })

    fun sum(l: List<Thing>) = l.sumOf { it.bytes } / 1048576.0

    fun said(title: String, most: Int = 14): String = buildString {
        append("== %s: pictures %.1f MB in %d, of them on no screen %.1f MB in %d, layers %.1f MB in %d, leftover boxes %d\n".format(title, sum(pictures), pictures.size, sum(beside), beside.size, sum(layers), layers.size, leftovers))
        if (leftoversBy.isNotEmpty()) append("  leftover by %s\n".format(leftoversBy.entries.sortedByDescending { it.value }.take(8).joinToString { "${it.key} x${it.value}" }))
        for ((what, l) in listOf("picture" to pictures, "layer" to layers)) {
            l.groupBy { it.by }.map { (by, g) -> Triple(by, g.sumOf { it.bytes } / 1048576.0, g) }.sortedByDescending { it.second }.take(most)
                .forEach { (by, mb, g) -> append("  %s %6.2f MB x%d  %s  [%s]\n".format(what, mb, g.size, by, g.groupingBy { it.what }.eachCount().entries.sortedByDescending { it.value }.take(3).joinToString { "${it.value} ${it.key}" })) }
        }
    }

    private companion object { const val NODE = "androidx.compose.ui.node.LayoutNode"; val FOREIGN = listOf("org.robolectric.", "jdk.", "sun.", "java.lang.reflect", "java.lang.invoke", "org.junit.", "androidx.test.", "libcore.", "com.android.") }
}
