package io.github.zahakj.tandem.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/** Every system Tandem ships answers to the name ES-DE files its media under. */
class EsDeSystemsTest {
    /** ES-DE's names for a system that isn't the same word as Tandem's, from the table in its guide. */
    private val theirs = mapOf(
        "n3ds" to "n3ds", "megadrive" to "genesis", "genesis" to "genesis", "sfc" to "snes", "snesna" to "snes", "satellaview" to "snes",
        "famicom" to "nes", "gc" to "gc", "megacd" to "segacd", "segacd" to "segacd", "tg16" to "pcengine", "mame" to "arcade", "fbneo" to "arcade",
        "cps1" to "arcade", "cps2" to "arcade", "cps3" to "arcade", "videopac" to "odyssey2", "odyssey2" to "odyssey2", "msx1" to "msx", "msx2" to "msx",
        "psx" to "psx", "psvita" to "psvita", "steam" to "windows", "pc" to "windows", "windows" to "windows", "mastersystem" to "mastersystem", "atarijaguar" to "atarijaguar",
        "atarilynx" to "atarilynx", "cdimono1" to "cdimono1", "colecovision" to "colecovision", "wonderswan" to "wonderswan", "amstradcpc" to "amstradcpc",
    )

    @Test fun everyNameIsKnown() {
        val list = Json.parseToJsonElement(File("src/main/assets/platforms.json").readText()).jsonObject.getValue("platforms").jsonArray.map { it.jsonObject }
        fun JsonObject.all(key: String) = (this[key] as? JsonArray).orEmpty().map { it.jsonPrimitive.content }
        val names = HashMap<String, MutableList<String>>()
        for (o in list) {
            val id = o.getValue("id").jsonPrimitive.content
            for (n in (o.all("art") + id + o.all("folders") + o.all("aliases")).distinct()) names.getOrPut(n) { ArrayList() } += id
        }
        assertEquals(emptyList<String>(), theirs.filter { (es, ours) -> ours !in names[es].orEmpty() }.map { "${it.key} for ${it.value}" })
    }
}
