package io.github.zahakj.tandem

import java.io.File
import java.lang.reflect.Modifier
import java.util.IdentityHashMap

/**
 * What holds the memory, by name: everything reachable from Tandem's own statics, each thing counted once, for the first
 * that holds it. Sizes are a 64-bit JVM's with small pointers, which are Android's within a few percent.
 */
internal object HeapMap {
    private val unsafe = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
    private val u = unsafe.javaClass
    private val offset = u.getMethod("objectFieldOffset", java.lang.reflect.Field::class.java)
    private val staticOffset = u.getMethod("staticFieldOffset", java.lang.reflect.Field::class.java)
    private val staticBase = u.getMethod("staticFieldBase", java.lang.reflect.Field::class.java)
    private val getObject = u.getMethod("getObject", Any::class.java, Long::class.javaPrimitiveType)

    private class Shape(val size: Long, val refs: LongArray)
    private val shapes = HashMap<Class<*>, Shape>()
    private fun width(t: Class<*>) = when (t) { java.lang.Long.TYPE, java.lang.Double.TYPE -> 8L; java.lang.Integer.TYPE, java.lang.Float.TYPE -> 4L; java.lang.Short.TYPE, java.lang.Character.TYPE -> 2L; java.lang.Byte.TYPE, java.lang.Boolean.TYPE -> 1L; else -> 4L }
    private fun round(n: Long) = (n + 7) / 8 * 8

    private fun shape(c: Class<*>): Shape = shapes.getOrPut(c) {
        var size = 12L
        val refs = ArrayList<Long>()
        generateSequence<Class<*>>(c) { it.superclass }.forEach { k ->
            for (f in runCatching { k.declaredFields }.getOrDefault(emptyArray())) if (!Modifier.isStatic(f.modifiers)) {
                size += width(f.type)
                // What only waits to be cleared doesn't hold anything.
                if (!f.type.isPrimitive && !(k == java.lang.ref.Reference::class.java)) runCatching { refs += offset.invoke(unsafe, f) as Long }
            }
        }
        Shape(round(size), refs.toLongArray())
    }

    private fun foreign(o: Any): Boolean = o is Class<*> || o is ClassLoader || o is Thread || o is ThreadGroup || o is java.util.concurrent.Executor || o is android.content.Context ||
        o.javaClass.name.let { it.startsWith("org.robolectric.") || it.startsWith("android.") || it.startsWith("jdk.") || it.startsWith("sun.") || it.startsWith("java.lang.reflect") || it.startsWith("java.lang.invoke") }

    private fun walk(root: Any, seen: IdentityHashMap<Any, Boolean>): Long {
        val todo = ArrayDeque<Any>()
        var sum = 0L
        fun meet(o: Any?) { if (o != null && !foreign(o) && seen.put(o, true) == null) todo.addLast(o) }
        meet(root)
        while (todo.isNotEmpty()) {
            val o = todo.removeLast()
            val c = o.javaClass
            if (c.isArray) {
                val part = c.componentType!!
                sum += round(16 + width(part) * java.lang.reflect.Array.getLength(o))
                if (!part.isPrimitive) (o as Array<*>).forEach(::meet)
            } else {
                val s = shape(c)
                sum += s.size
                for (at in s.refs) meet(getObject.invoke(unsafe, o, at))
            }
        }
        return sum
    }

    /** Tandem's statics that are there already, never making one. */
    private fun loaded(): List<Class<*>> {
        val loader = HeapMap::class.java.classLoader!!
        val found = Class.forName("java.lang.ClassLoader").getDeclaredMethod("findLoadedClass", String::class.java)
        val open = runCatching { found.isAccessible = true }.isSuccess
        val at = loader.getResource("io/github/zahakj/tandem/Library.class")!!.toString()
        val home = File(java.net.URI(if (at.startsWith("jar:")) at.removePrefix("jar:").substringBefore("!/") else at.substringBefore("io/github/")))
        val names = if (home.isDirectory) home.walk().filter { it.extension == "class" }.map { it.relativeTo(home).path.removeSuffix(".class").replace('/', '.') }.toList()
        else java.util.zip.ZipFile(home).use { z -> z.entries().asSequence().map { it.name }.filter { it.endsWith(".class") }.map { it.removeSuffix(".class").replace('/', '.') }.toList() }
        return names.filter { it.startsWith("io.github.zahakj.tandem.") }.mapNotNull { n -> if (!open) runCatching { Class.forName(n, false, loader) }.getOrNull() else generateSequence(loader) { it.parent }.firstNotNullOfOrNull { found.invoke(it, n) as Class<*>? } }
    }

    /** What Tandem's statics hold, by "Object.field". */
    fun roots(): List<Pair<String, Any>> {
        val fields = loaded().flatMap { c -> runCatching { c.declaredFields.toList() }.getOrDefault(emptyList()).filter { Modifier.isStatic(it.modifiers) && !it.type.isPrimitive }.map { f -> "${c.name.removePrefix("io.github.zahakj.tandem.")}.${f.name}" to f } }
        val roots = ArrayList<Pair<String, Any>>()
        for ((name, f) in fields) {
            val o = runCatching { getObject.invoke(unsafe, staticBase.invoke(unsafe, f), staticOffset.invoke(unsafe, f)) }.getOrNull() ?: continue
            if (f.name != "INSTANCE") { roots += name to o; continue }
            // An object's own fields one by one.
            roots += name to o
        }
        return roots
    }

    /** What [o] holds, for a walk of one's own. */
    fun parts(o: Any): List<Any> {
        val c = o.javaClass
        if (c.isArray) return if (c.componentType!!.isPrimitive) emptyList() else (o as Array<*>).filterNotNull()
        return shape(c).refs.toList().mapNotNull { getObject.invoke(unsafe, o, it) }
    }

    /** Bytes by "Object.field", the biggest first; [first] are counted before the rest. */
    fun held(vararg first: String): List<Pair<String, Long>> {
        val seen = IdentityHashMap<Any, Boolean>()
        val roots = roots()
        val order = roots.sortedBy { (n, _) -> first.indexOfFirst { n.startsWith(it) }.let { if (it < 0) first.size else it } }
        return order.map { (n, o) -> n to walk(o, seen) }.groupBy { it.first }.map { (n, l) -> n to l.sumOf { it.second } }.sortedByDescending { it.second }
    }

    fun said(vararg first: String, most: Int = 25): String {
        val all = held(*first)
        return "all ${"%.1f".format(all.sumOf { it.second } / 1048576.0)} MB\n" + all.take(most).joinToString("\n") { (n, b) -> "  %7.2f MB  %s".format(b / 1048576.0, n) }
    }
}
