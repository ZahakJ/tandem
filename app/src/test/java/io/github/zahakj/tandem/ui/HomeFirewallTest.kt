package io.github.zahakj.tandem.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** What the page tells the person to run is what the guide says, and lets in the home network alone. */
class HomeFirewallTest {
    private val lines = listOf(HomeFirewall.windows(8080)) + HomeFirewall.linux(8080, "192.168.1.0/24").flatMap { it.second }

    @Test fun sameAsTheGuide() {
        val guides = listOf(File("../docs/guide/pc-games.md")) + File("../docs/i18n").listFiles()!!.map { File(it, "guide/pc-games.md") }.filter { it.isFile }
        assertTrue(guides.size >= 7)
        for (g in guides) { val t = g.readText(); for (l in lines) assertTrue("$g: $l", l in t) }
    }

    @Test fun homeOnly() {
        assertTrue("-Profile Private -RemoteAddress LocalSubnet" in lines[0])
        for (l in lines.drop(1)) if (!l.endsWith("--reload")) assertTrue(l, "192.168.1.0/24" in l)
    }
}
