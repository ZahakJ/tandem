package io.github.zahakj.tandem.ui

import androidx.compose.runtime.MutableState
import io.github.zahakj.tandem.Button
import io.github.zahakj.tandem.Buttons
import io.github.zahakj.tandem.data.PlazaStore
import io.github.zahakj.tandem.pass.AvatarSpec
import io.github.zahakj.tandem.pass.TandemPass
import io.github.zahakj.tandem.pass.Visitor
import kotlin.random.Random
import org.junit.Test
import org.robolectric.annotation.Config

/** A dozen made-up people, as FakePlazaShot has them. */
internal fun crowd(): List<Visitor> {
    val r = Random(21); val now = WallClock.now()
    val games = listOf("Star Courier", "Moss Garden", "Tiny Racers", null, "Cloud Kitchen", "Puzzle Pier", null, "Neon Valley", "Ghost Lanterns", "Paper Wings", null, "Sky Arcade")
    return listOf("Mika", "Juno", "Rafi", "Lumi", "Tomo", "Zara", "Bo", "Nell", "Kit", "Ode", "Pia", "Sol").mapIndexed { i, n ->
        Visitor(
            key = "f%063x".format(i + 1), name = n, greeting = 1 + r.nextInt(16), avatar = AvatarSpec.random(r), favorite = games[i],
            theirPasses = 4 + i * 7, firstMet = now - (i + 1) * 86_400_000L, lastMet = now - i * 3_600_000L, times = listOf(2, 1, 3, 5, 1, 2, 1, 4, 1, 2, 7, 1)[i], fresh = i < 3,
        )
    }
}

/** The Plaza for the guide, on both screens. */
class PlazaGuideShot : OneScreenPages() {
    /** The guide's pictures of the Plaza, both screens at a handheld's own pixels, and the other pages with a view of their own below. */
    @Test @Config(qualifiers = "w3170dp-h1090dp-land-mdpi") fun plazaForTheGuide() {
        dot = 1080f / 468f; size = Size(832, 468); other = Size(538, 468)
        open()
        val was = PlazaStore.data
        @Suppress("UNCHECKED_CAST")
        val status = TandemPass::class.java.getDeclaredField("status\$delegate").apply { isAccessible = true }.get(null) as MutableState<TandemPass.Status>
        val clock = WallClock.now
        // One evening on every clock of the picture, and in the sky.
        val evening = java.util.Calendar.getInstance().apply { set(java.util.Calendar.HOUR_OF_DAY, 19); set(java.util.Calendar.MINUTE, 41) }.timeInMillis
        WallClock.now = { evening }
        org.robolectric.shadows.ShadowSystemProperties.override("debug.tandem.plaza_hour", "19.5")
        try {
            for (lang in listOf("en", "ar")) {
                go("grid", lang) {
                    PlazaStore.update { it.copy(on = true, made = true, passes = 30, visitors = crowd()) }
                    status.value = TandemPass.Status.Passing
                    Nav.goNow(Route.Tool(PlazaUi.ID))
                }
                rule.runOnUiThread { Buttons.press(Button.R1) }; settle(2000)
                shoot("plaza $lang") { all ->
                    val both = android.graphics.Bitmap.createBitmap(all, 0, 0, Math.round((size.w + other!!.w) * dot), Math.round(size.h * dot))
                    java.io.File(System.getProperty("tandem.shots") ?: "build/shots", "onescreen/guide-plaza-$lang.png").apply { parentFile?.mkdirs() }.outputStream().use { both.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
                }
            }
            // Made smaller while it is open, and opened again at another size soon after: the kept town fits.
            size = Size(700, 394); settle(1500); shoot("plaza made smaller")
            rule.runOnUiThread { Nav.back() }; settle(1500)
            size = Size(832, 468); settle(500)
            rule.runOnUiThread { Nav.goNow(Route.Tool(PlazaUi.ID)) }; settle(2500); shoot("plaza opened again")
            for ((name, layout, open) in pages().filter { it.first in setOf("handbook page", "app gallery", "app system", "system storage", "system memory", "me") }) { go(layout, "en", open = open); shoot(name) }
        } finally { WallClock.now = clock; PlazaStore.update { was }; status.value = TandemPass.Status.Off }
        sheetOut("guide")
    }
}
