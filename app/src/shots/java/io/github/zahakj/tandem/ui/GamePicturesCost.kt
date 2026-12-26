package io.github.zahakj.tandem.ui

import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Platforms
import io.github.zahakj.tandem.inside.DreamcastTracks
import io.github.zahakj.tandem.inside.GamePictures
import io.github.zahakj.tandem.inside.MadeUp
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * What the pictures in the games' own files cost (inside/GamePictures.kt): a made-up library of 400 games with no art,
 * read twice, the second time measured. For each system: the time, the most Java memory any one game asked for in all
 * (what is in use at once is less), and how far the whole process grew. Written to <shots>/inside/cost.txt.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class GamePicturesCost {
    private fun proc(name: String): Long = File("/proc/self/status").readLines().first { it.startsWith(name) }.filter { it.isDigit() }.toLong() / 1024

    @Test fun fourHundredGames() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        SettingsClarityShot.start(ctx)
        val roms = File(ctx.cacheDir, "cost").apply { deleteRecursively(); mkdirs() }
        fun plain(w: Int, h: Int, k: Int): (Int, Int) -> Int = { x, y -> 0xFF000000.toInt() or ((x * 255 / w) shl 16) or ((y * 255 / h) shl 8) or (k * 37 and 255) xor (if ((x / 5 + y / 7) % 3 == 0) 0x303030 else 0) }
        // As heavy as a photo: a little noise in every pixel.
        val random = java.util.Random(5)
        val photo = MadeUp.png(1920, 1080) { x, y -> plain(1920, 1080, 3)(x, y) xor (random.nextInt() and 0x0F0F0F) }
        val stage = MadeUp.png(480, 272) { x, y -> plain(480, 272, 9)(x, y) xor (random.nextInt() and 0x070707) }
        val icon = MadeUp.png(144, 80, plain(144, 80, 1))
        val sfo = MadeUp.sfo(mapOf("CATEGORY" to "UG", "TITLE" to "Tide Run"))
        fun put(name: String, d: ByteArray) = File(roms, name).apply { parentFile!!.mkdirs(); writeBytes(d) }
        val palette = List(16) { 0xFF000000.toInt() or it * 0x0F0D11 }
        val sets = linkedMapOf(
            "nds" to List(100) { k -> put("nds/$k.nds", MadeUp.nds(listOf("Moon $k", "Moon $k"), palette) { x, y -> (x / 3 + y / 4 + k) % 16 }) },
            "n3ds" to List(100) { k -> val s = MadeUp.smdh(mapOf(1 to "Star $k"), plain(48, 48, k)); put("n3ds/$k.cia", MadeUp.cia(MadeUp.ncch(s, scrambled = true), s)) },
            "psp" to List(80) { k -> put("psp/$k.iso", MadeUp.iso(mapOf("PSP_GAME/PARAM.SFO" to sfo, "PSP_GAME/ICON0.PNG" to icon, "PSP_GAME/PIC1.PNG" to stage))) },
            "gc" to List(60) { k -> put("gc/$k.rvz", MadeUp.rvz(MadeUp.gameCube(MadeUp.banner(listOf("Lantern $k"), plain(96, 32, k))))) },
            "dreamcast" to List(20) { k ->
                put("dreamcast/t$k.bin", MadeUp.iso(mapOf("0GDTEX.PVR" to MadeUp.pvr(256, 1, plain(256, 256, k))), DreamcastTracks.START, MadeUp.Out(256).put(0, "SEGA SEGAKATANA ").put(0x80, "KITE").b))
                put("dreamcast/$k.gdi", "1\n3 45000 4 2048 t$k.bin 0\n".toByteArray())
            },
            "wiiu" to List(20) { k ->
                put("wiiu/$k/meta/iconTex.tga", MadeUp.tga(128, 128, 4, plain(128, 128, k))); put("wiiu/$k/meta/bootTvTex.tga", MadeUp.tga(1280, 720, 3, plain(1280, 720, k)))
                put("wiiu/$k/code/g.rpx", ByteArray(64))
            },
            "ps3" to List(20) { k ->
                put("ps3/$k.ps3/PS3_GAME/PARAM.SFO", sfo); put("ps3/$k.ps3/PS3_GAME/ICON0.PNG", icon); put("ps3/$k.ps3/PS3_GAME/PIC1.PNG", photo)
                File(roms, "ps3/$k.ps3")
            },
        )
        val games = sets.map { (id, files) -> val p = Platforms.all(ctx).first { it.id == id }; id to files.map { Game(p, it, it.path, null) } }
        // The JVM's own count of what a thread has asked for: not in Android's classes, so by name.
        val threads = Class.forName("java.lang.management.ManagementFactory").getMethod("getThreadMXBean").invoke(null)
        val asked = Class.forName("com.sun.management.ThreadMXBean").getMethod("getThreadAllocatedBytes", Long::class.javaPrimitiveType)
        val me = Thread.currentThread().id
        val out = StringBuilder("a PS3 background here: ${photo.size / 1024} KB\n")
        for (round in 1..2) {
            GamePictures.loadIn(File(roms, "kept$round"))
            var all = 0L
            // The heavy ones first, so that a light one is not charged for the first growth.
            for ((id, list) in games.asReversed()) {
                System.gc(); System.runFinalization()
                File("/proc/self/clear_refs").writeText("5")
                val before = proc("VmRSS")
                val t = System.nanoTime()
                var most = 0L
                for (g in list) {
                    val a = (asked.invoke(threads, me) as Long)
                    assertTrue(id, GamePictures.look(g))
                    most = maxOf(most, (asked.invoke(threads, me) as Long) - a)
                }
                val ms = (System.nanoTime() - t) / 1_000_000
                all += ms
                if (round == 2) out.append("%-10s %3d games %5d ms   %6.1f MB of Java memory at most for one   process +%d MB\n".format(java.util.Locale.ROOT, id, list.size, ms, most / 1048576.0, proc("VmHWM") - before))
            }
            if (round == 2) out.append("all ${games.sumOf { it.second.size }} games: $all ms; kept ${File(roms, "kept2").listFiles()!!.sumOf { it.length() } / 1048576} MB\n")
        }
        File(System.getProperty("tandem.shots") ?: "build/shots", "inside").apply { mkdirs() }.resolve("cost.txt").writeText(out.toString())
        roms.deleteRecursively()
    }
}
