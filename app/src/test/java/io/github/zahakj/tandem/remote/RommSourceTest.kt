package io.github.zahakj.tandem.remote

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** RomM as a source (RommSource.kt), against answers shaped like its API's. */
class RommSourceTest {
    private fun rom(id: Int, slug: String, name: String, size: Int = 10, extra: String = "", dir: String = "roms/$slug") =
        """{"id":$id,"platform_fs_slug":"$slug","platform_slug":"$slug","fs_path":"roms/$slug","fs_name":"$name","name":"Title $id","summary":"About $id","created_at":"2026-12-01T10:00:00+00:00",
        "metadatum":{"genres":["Puzzle"],"companies":["Maker"],"first_release_date":1483228800000,"average_rating":80.0},"path_cover_large":"/assets/romm/resources/$id.png?ts=2026-12-01 10:00:00",
        "files":[{"id":${id * 10},"file_name":"$name","file_path":"$dir","file_size_bytes":$size,"md5_hash":"0123456789abcdef0123456789abcdef"}]$extra}"""

    private fun server(version: String = "5.5.2", ids: () -> List<Int>, page: (FakePc.Ask) -> String): (FakePc.Ask) -> FakePc.Say = { a ->
        when {
            a.path == "/api/heartbeat" -> FakePc.Say(200, """{"SYSTEM":{"VERSION":"$version"}}""".toByteArray())
            a.headers["authorization"] != "Bearer rmm_0123456789abcdef" -> FakePc.Say(401)
            a.path.startsWith("/api/roms/identifiers") -> FakePc.Say(200, ids().toString().toByteArray())
            a.path.startsWith("/api/roms?") -> FakePc.Say(200, page(a).toByteArray())
            a.path.contains("/content/") -> FakePc.Say(200, "romdata".toByteArray(), mapOf("ETag" to "\"1\""))
            else -> FakePc.Say(404)
        }
    }
    private fun items(vararg r: String) = """{"items":[${r.joinToString(",")}],"total":${r.size}}"""
    private fun FakePc.source(key: String = "rmm_0123456789abcdef") = RommSource(wire(Wire.bearer(key)))

    @Test fun versionsAreChecked() {
        for ((v, ok) in listOf("5.5.2" to true, "4.8.0" to true, "4.7.9" to false, "3.10.0" to false, "development" to true)) FakePc(answer = server(v, { emptyList() }) { items() }).use { pc ->
            if (ok) assertEquals(v, pc.source().check().version)
            else assertEquals(v, SourceError.Kind.TooOld, assertThrows(SourceError::class.java) { pc.source().check() }.kind)
        }
        FakePc { FakePc.Say(200, "<html>".toByteArray()) }.use { pc -> assertEquals(SourceError.Kind.NotIt, assertThrows(SourceError::class.java) { pc.source().check() }.kind) }
        FakePc(answer = server(ids = { emptyList() }) { items() }).use { pc -> assertEquals(SourceError.Kind.Denied, assertThrows(SourceError::class.java) { pc.source("rmm_wrong_wrong_wrong").check() }.kind) }
    }

    @Test fun gamesComeAsFilesWithWhatIsSaidAboutThem() {
        FakePc(answer = server(ids = { listOf(1, 2, 3) }) { items(rom(1, "gb", "A.gb"), rom(2, "gb", "../../evil.gb"), rom(3, "snes", "B.sfc", dir = "etc"), rom(4, "nes", "C.zip")) }).use { pc ->
            val l = pc.source().list(null) {}
            assertEquals(listOf("gb/A.gb", "nes/C.zip"), l.files.map { it.path })
            assertEquals(2, l.skipped)
            val d = l.details.getValue("gb/A.gb")
            assertEquals(listOf("Title 1", "About 1", "Maker", "Puzzle"), listOf(d.title, d.summary, d.developer, d.genres.single()))
            assertEquals(2017, d.year)
            assertEquals("0123456789abcdef0123456789abcdef", l.files[0].md5)
            assertNull("an archive's hash is of what is in it", l.files[1].md5)
            pc.source().open(l.files[0]).use { assertArrayEquals("romdata".toByteArray(), it.stream.readBytes()) }
            assertTrue(pc.asked.none { "rmm_" in it.path })
        }
    }

    @Test fun theNextLookAsksOnlyForWhatChanged() {
        var ids = listOf(1, 2)
        FakePc(answer = server(ids = { ids }) { a -> if ("updated_after" in a.path) items(rom(3, "gb", "C.gb")) else items(rom(1, "gb", "A.gb"), rom(2, "gb", "B.gb")) }).use { pc ->
            val first = pc.source().list(null) {}
            ids = listOf(2, 3)
            assertEquals(setOf("gb/B.gb", "gb/C.gb"), pc.source().list(first) {}.files.map { it.path }.toSet())
        }
    }

    @Test fun picturesComeFromTheServerOnly() {
        FakePc(answer = server(ids = { listOf(1) }) { items(rom(1, "gb", "A.gb").replace("/assets/romm", "https://elsewhere.example/assets/romm")) }).use { pc -> assertNull(pc.source().list(null) {}.details.values.single().art) }
    }

    @Test fun pairing() {
        var state = "authorization_pending"
        FakePc { a ->
            when (a.path) {
                "/api/auth/device/init" -> FakePc.Say(201, """{"device_code":"dev","user_code":"ABCD1234","verification_path":"//evil.example/x","expires_in":600,"interval":5}""".toByteArray())
                "/api/auth/device/token" -> if (state == "ok") FakePc.Say(200, """{"access_token":"rmm_0123456789abcdef","device_id":"d1"}""".toByteArray()) else FakePc.Say(400, """{"detail":"$state"}""".toByteArray())
                "/api/client-tokens/exchange" -> if ("AB12CD34" in a.body) FakePc.Say(200, """{"raw_token":"rmm_0123456789abcdef"}""".toByteArray()) else FakePc.Say(404)
                else -> FakePc.Say(404)
            }
        }.use { pc ->
            val p = RommSource.startPairing(pc.wire(), "id", "Tandem", "1")!!
            assertEquals("ABCD1234", p.code)
            assertEquals("/pair/device", p.path)
            assertTrue("only reading is asked for", "write" !in pc.asked[0].body)
            assertNull(RommSource.askPairing(pc.wire(), p))
            state = "slow_down"; assertNull(RommSource.askPairing(pc.wire(), p))
            state = "ok"; assertEquals("rmm_0123456789abcdef", RommSource.askPairing(pc.wire(), p)!!.token)
            state = "access_denied"; assertTrue(assertThrows(RommSource.Companion.PairingOver::class.java) { RommSource.askPairing(pc.wire(), p) }.refused)
            state = "expired_token"; assertThrows(RommSource.Companion.PairingOver::class.java) { RommSource.askPairing(pc.wire(), p) }
            assertEquals("rmm_0123456789abcdef", RommSource.exchange(pc.wire(), "ab12-cd34"))
            assertEquals(SourceError.Kind.Denied, assertThrows(SourceError::class.java) { RommSource.exchange(pc.wire(), "nope") }.kind)
        }
        FakePc { FakePc.Say(404) }.use { pc -> assertNull("before 5.4", RommSource.startPairing(pc.wire(), "id", "Tandem", "1")) }
    }
}
