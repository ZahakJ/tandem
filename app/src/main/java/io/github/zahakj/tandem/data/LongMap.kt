package io.github.zahakj.tandem.data

/** Numbers by number, 16 bytes each and no objects: for what is known of every picture of a library. Safe from any thread. 0 is no key. */
internal class LongMap {
    private var keys = LongArray(256)
    private var values = LongArray(256)
    private var count = 0

    private fun slot(key: Long, all: LongArray): Int {
        var i = (key xor (key ushr 32)).toInt() * -0x61c88647 ushr 7 and all.size - 1
        while (all[i] != 0L && all[i] != key) i = i + 1 and all.size - 1
        return i
    }

    val size: Int @Synchronized get() = count

    /** What is kept for [key], or [none]. */
    @Synchronized fun get(key: Long, none: Long): Long { val i = slot(key, keys); return if (keys[i] == key && key != 0L) values[i] else none }

    @Synchronized operator fun set(key: Long, value: Long) {
        if (key == 0L) return
        val i = slot(key, keys)
        if (keys[i] == 0L && ++count > keys.size / 3 * 2) {
            val k = LongArray(keys.size * 2)
            val v = LongArray(keys.size * 2)
            for (j in keys.indices) if (keys[j] != 0L) slot(keys[j], k).let { k[it] = keys[j]; v[it] = values[j] }
            keys = k; values = v
            slot(key, k).let { k[it] = key; v[it] = value }
        } else { keys[i] = key; values[i] = value }
    }

    companion object {
        /** A number for [text]: two texts of a library never share one, but for a chance of one in thousands of millions. */
        fun of(text: String): Long {
            var h = -0x340d631b7bdddcdbL
            for (c in text) h = (h xor c.code.toLong()) * 0x100000001b3L
            return mix(h)
        }

        fun mix(n: Long): Long {
            var h = n
            h = (h xor (h ushr 33)) * -0xae502812aa7333L
            h = (h xor (h ushr 33)) * -0x3b314601e57a13adL
            return h xor (h ushr 33)
        }
    }
}
