package io.github.zahakj.tandem

import io.github.zahakj.tandem.remote.FakePc
import io.github.zahakj.tandem.ui.getFocus
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.URL
import java.util.concurrent.CopyOnWriteArrayList

/** Getting emulators, from a made-up server: what is newest, the file, the checks, and what goes wrong (EmulatorFiles, EmulatorQueue, EmulatorHttp). */
class EmulatorGetsTest {
    @get:Rule val tmp = TemporaryFolder()
    private val mine = "ab".repeat(32)
    private val phone = Handheld(34, 8, true, true)

    private fun app(id: String, cert: String = mine) = EmulatorApp(id, id, "made.up.$id", EmulatorSource(github = "maker/$id", assets = listOf(ApkAsset(Regex("$id-.*\\.apk")))), certs = setOf(cert))
    private val apps = listOf("one", "two", "three").associateWith { app(it) }

    /** What stands for an APK: a line that says what it is, then bytes. */
    private fun apk(id: String, cert: String = mine, pkg: String = "made.up.$id", sdk: Int = 29, size: Int = 900_000) =
        "$pkg $cert $sdk\n".toByteArray().let { h -> h + ByteArray(size - h.size) { (it * 7 + id.length).toByte() } }

    private fun facts(f: File): ApkFacts? = f.bufferedReader().use { it.readLine() }.split(' ').takeIf { it.size == 3 }?.let { (p, c, s) -> ApkFacts(p, setOf(c), s.toInt()) }

    private fun url(id: String) = "https://github.com/maker/$id/releases/download/v1/$id-1.apk"
    private fun job(id: String, body: ByteArray, sum: String? = Releases.sha256(body)) = GetJob(id, listOf("snes"), EmulatorFile("1", "$id-1.apk", url(id), body.size.toLong(), sum))

    private var server: FakePc? = null
    private var hold: GetHold? = null
    private var room = 1L shl 40
    private val rests = CopyOnWriteArrayList<Long>()
    private fun file(id: String) = File(tmp.root, "get/$id.apk")

    private fun queue(server: FakePc, onChange: (List<GetJob>) -> Unit = {}): EmulatorQueue {
        this.server = server
        // Every address leads to the made-up server, its host the first part of the path.
        val http = EmulatorHttp { val u = URL(it); URL("http://127.0.0.1:${server.port}/${u.host}${u.file}") }
        return EmulatorQueue(File(tmp.root, "get"), File(tmp.root, "get.json"), apps::get, 34, http::open, { hold }, { room }, ::facts, { rests += it }, onChange)
    }

    /** Serves [files] through a turn to another host, as GitHub does, with parts and marks. */
    private fun maker(files: Map<String, ByteArray>, cut: (FakePc.Ask) -> Int = { -1 }) = FakePc { a ->
        val id = files.keys.firstOrNull { "/$it" in a.path }
        val body = files[id]
        when {
            body == null -> FakePc.Say(404)
            a.path.startsWith("/github.com/") -> FakePc.Say(302, headers = mapOf("Location" to "https://release-assets.githubusercontent.com/$id"))
            else -> {
                val from = a.headers["range"]?.removePrefix("bytes=")?.removeSuffix("-")?.toInt()?.takeIf { a.headers["if-range"] == "\"$id\"" }
                val mark = mapOf("ETag" to "\"$id\"")
                if (from == null) FakePc.Say(200, body, mark, cut(a)) else FakePc.Say(206, body.copyOfRange(from, body.size), mark + ("Content-Range" to "bytes $from-${body.size - 1}/${body.size}"))
            }
        }
    }

    @After fun close() { server?.close() }

    private fun stages(q: EmulatorQueue) = q.jobs.associate { it.id to (it.trouble ?: it.stage) }

    @Test fun oneAfterAnotherAndEachChecked() {
        val f = apps.keys.associateWith { apk(it) }
        val q = queue(maker(f))
        q.add(f.map { (id, b) -> job(id, b) })
        q.work()
        assertEquals(apps.keys.associateWith { GetStage.Ready }, stages(q))
        for ((id, b) in f) assertArrayEquals(b, file(id).readBytes())
        q.done("one"); assertFalse(file("one").exists())
        q.done("two"); q.done("three"); q.tidy()
        assertFalse("nothing is left", File(tmp.root, "get").exists() || File(tmp.root, "get.json").exists())
    }

    @Test fun oneThatFailsDoesNotStopTheOthers() {
        val f = mapOf("one" to apk("one"), "three" to apk("three"))
        val q = queue(maker(f))
        q.add(listOf(job("one", f.getValue("one")), job("two", apk("two")), job("three", f.getValue("three"))))
        q.work()
        assertEquals(mapOf("one" to GetStage.Ready, "two" to GetTrouble.Gone, "three" to GetStage.Ready), stages(q))
    }

    @Test fun anotherSignatureAppOrSumIsNeverOffered() {
        val f = mapOf("one" to apk("one", cert = "cd".repeat(32)), "two" to apk("two", pkg = "made.up.other"), "three" to apk("three"))
        val q = queue(maker(f))
        q.add(listOf(job("one", f.getValue("one")), job("two", f.getValue("two")), job("three", f.getValue("three"), "0".repeat(64))))
        q.work()
        assertEquals(mapOf("one" to GetTrouble.Key, "two" to GetTrouble.Other, "three" to GetTrouble.Damaged), stages(q))
        assertTrue(apps.keys.none { file(it).exists() })
        assertEquals(GetTrouble.Android, EmulatorQueue.verdict(apps.getValue("one"), ApkFacts("made.up.one", setOf(mine), 35), 34))
        assertEquals("one more signer is another signature", GetTrouble.Key, EmulatorQueue.verdict(apps.getValue("one"), ApkFacts("made.up.one", setOf(mine, "ef".repeat(32))), 34))
        assertEquals("none known is none right", GetTrouble.Key, EmulatorQueue.verdict(apps.getValue("one").copy(certs = emptySet()), ApkFacts("made.up.one", emptySet()), 34))
    }

    @Test fun cutOffItGoesOnFromWhereItWas() {
        val b = apk("one")
        var cuts = 1
        val s = maker(mapOf("one" to b)) { if (cuts-- > 0) 400_000 else -1 }
        val q = queue(s)
        q.add(listOf(job("one", b)))
        q.work()
        assertEquals(mapOf("one" to GetStage.Ready), stages(q))
        assertArrayEquals(b, file("one").readBytes())
        assertTrue(s.asked.any { (it.headers["range"] ?: "bytes=0-") != "bytes=0-" })
        assertEquals(1, rests.size)
    }

    @Test fun cutShortEveryTimeIsSaid() {
        val b = apk("one")
        val q = queue(FakePc { a -> if (a.path.startsWith("/github.com/")) FakePc.Say(302, headers = mapOf("Location" to "https://objects.githubusercontent.com/one")) else FakePc.Say(200, b, cut = 300_000) })
        q.add(listOf(job("one", b)))
        q.work()
        assertEquals(mapOf("one" to GetTrouble.Away), stages(q))
        assertFalse(File(tmp.root, "get/one.part").exists())
    }

    @Test fun aTurnToSomebodyElseIsNotFollowed() {
        for (to in listOf("http://release-assets.githubusercontent.com/one", "https://example.org/one", "https://github.com.example.org/one", "https://me@example.org/one")) {
            val s = FakePc { a -> if (a.path.startsWith("/github.com/")) FakePc.Say(302, headers = mapOf("Location" to to)) else FakePc.Say(200, apk("one")) }
            s.use {
                val q = queue(s)
                q.add(listOf(job("one", apk("one"))))
                q.work()
                assertEquals(to, mapOf("one" to GetTrouble.Away), stages(q))
                assertTrue(s.asked.all { it.path.startsWith("/github.com/") })
                q.remove("one")
            }
        }
    }

    @Test fun nothingIsAskedForWhileItMayNot() {
        val b = apk("one")
        val s = maker(mapOf("one" to b))
        val q = queue(s)
        q.add(listOf(job("one", b)))
        for (h in GetHold.entries) { hold = h; q.work(); assertEquals(h, q.held); assertTrue(q.pending); assertTrue(s.asked.isEmpty()) }
        hold = null; q.work()
        assertEquals(mapOf("one" to GetStage.Ready), stages(q)); assertNull(q.held)
    }

    @Test fun wifiGoneInTheMiddleWaitsAndGoesOn() {
        val b = apk("one", size = 12_000_000)
        val q = queue(maker(mapOf("one" to b)))
        q.add(listOf(job("one", b)))
        var asked = 0
        val real = hold
        // The second look, some megabytes in, finds another network.
        val again = EmulatorQueue(File(tmp.root, "get"), File(tmp.root, "get.json"), apps::get, 34, EmulatorHttp { val u = URL(it); URL("http://127.0.0.1:${server!!.port}/${u.host}${u.file}") }::open, { if (asked++ in 1..3) GetHold.Wifi else null }, { room }, ::facts, {})
        again.resume(); again.work()
        assertEquals(GetHold.Wifi, again.held)
        assertTrue(File(tmp.root, "get/one.part").length() in 1 until b.size.toLong())
        asked = 9; again.work()
        assertEquals(mapOf("one" to GetStage.Ready), stages(again))
        assertArrayEquals(b, file("one").readBytes())
    }

    @Test fun pausedInTheMiddleAndTakenUpByTheNextStart() {
        val b = apk("one", size = 3_000_000)
        val s = FakePc { a ->
            val from = a.headers["range"]?.removePrefix("bytes=")?.removeSuffix("-")?.toInt() ?: 0
            if (a.path.startsWith("/github.com/")) FakePc.Say(302, headers = mapOf("Location" to "https://objects.githubusercontent.com/one"))
            else FakePc.Say(if (from > 0) 206 else 200, b.copyOfRange(from, b.size), mapOf("ETag" to "\"x\"", "Content-Range" to "bytes $from-${b.size - 1}/${b.size}"), pace = 4)
        }
        val q = queue(s)
        q.add(listOf(job("one", b)))
        val t = Thread { q.work() }.apply { start() }
        while (q.got < 500_000) Thread.sleep(2)
        q.pause(); t.join(5_000)
        assertEquals(mapOf("one" to GetStage.Paused), stages(q))
        val had = File(tmp.root, "get/one.part").length()
        assertTrue(had in 500_000 until b.size.toLong())
        val next = queue(s)
        assertEquals("the next start finds it, paused", mapOf("one" to GetStage.Paused), stages(next))
        next.resume(); next.work()
        assertEquals(mapOf("one" to GetStage.Ready), stages(next))
        assertArrayEquals(b, file("one").readBytes())
        assertEquals("bytes=$had-", s.asked.last().headers["range"])
    }

    @Test fun roomIsLookedAtFirst() {
        val b = apk("one")
        val s = maker(mapOf("one" to b))
        room = EmulatorQueue.MARGIN + b.size
        val q = queue(s)
        q.add(listOf(job("one", b)))
        q.work()
        assertEquals(mapOf("one" to GetTrouble.Room), stages(q)); assertTrue(s.asked.isEmpty())
        room = 1L shl 40; q.again("one"); q.work()
        assertEquals(mapOf("one" to GetStage.Ready), stages(q))
        assertEquals(EmulatorQueue.MARGIN + 80, EmulatorQueue.need(listOf(10, 20))); assertEquals(0, EmulatorQueue.need(emptyList()))
    }

    @Test fun aNoToAndroidsQuestionKeepsTheFileUntilTheListIsOver() {
        val b = apk("one")
        val q = queue(maker(mapOf("one" to b)))
        q.add(listOf(job("one", b))); q.work()
        q.asking("one"); q.failed("one", GetTrouble.Declined)
        assertTrue(file("one").exists())
        q.again("one"); assertEquals(mapOf("one" to GetStage.Ready), stages(q))
        q.asking("one"); q.failed("one", GetTrouble.Declined); q.tidy()
        assertTrue(q.jobs.isEmpty()); assertFalse(file("one").exists())
    }

    // --- What is newest ---

    private fun release(tag: String, names: List<String>, more: String = "", repo: String = "maker/one") = """{"tag_name":"$tag","draft":false,"prerelease":false,"published_at":"2026-12-24T18:19:05Z"$more,"assets":[${names.joinToString { """{"name":"$it","size":70,"digest":"sha256:${"c".repeat(64)}","browser_download_url":"https://github.com/$repo/releases/download/$tag/$it"}""" }}]}"""

    @Test fun theNewestFinishedReleaseWithAFileForThisHandheld() {
        val from = apps.getValue("one").from
        val f = EmulatorFiles.newest(from, release("v2.1", listOf("one-2.1.zip", "one-2.1.apk")), phone)!!
        assertEquals("2.1", f.version); assertEquals("one-2.1.apk", f.name); assertEquals(70, f.size); assertEquals("c".repeat(64), f.sha256)
        assertNull("a test version is none", EmulatorFiles.newest(from, release("v3", listOf("one-3.apk")).replace("\"prerelease\":false", "\"prerelease\":true"), phone))
        assertNull("somebody else's address", EmulatorFiles.newest(from, release("v3", listOf("one-3.apk"), repo = "other/one"), phone))
        assertNull(EmulatorFiles.newest(from, """{"message":"API rate limit exceeded"}""", phone)); assertNull(EmulatorFiles.newest(from, "<html>", phone))
        val list = "[${release("tools-5", listOf("tools.zip"))},${release("v2", listOf("one-2.apk"))},${release("v1", listOf("one-1.apk"))}]"
        assertEquals("the last with a file for it", "2", EmulatorFiles.newest(from, list, phone)!!.version)
    }

    @Test fun theFileFitsTheProcessorAndAndroid() {
        val a = EmulatorPicks.parse(File("src/main/assets/emulators.json").readText()).app("armsx2")!!
        fun name(h: Handheld) = EmulatorFiles.checked(a.from, h)!!.name
        assertTrue(name(phone.copy(sdk = 35)).contains("sdk35")); assertTrue(name(phone).contains("sdk33")); assertTrue(name(phone.copy(sdk = 31)).contains("sdk30"))
        assertTrue(name(phone.copy(v82 = false)).contains("armv8.0"))
    }

    @Test fun libretrosNewestFolder() {
        val from = EmulatorSource(libretro = "RetroArch_aarch64.apk", checked = "1.22.2", size = 5)
        val f = EmulatorFiles.newest(from, """<a href="/stable/1.9.9/">x</a><a href="/stable/1.22.2/">x</a><a href="/stable/1.10.0/">x</a><a href="/stable/altstore.json">""", phone)!!
        assertEquals("1.22.2", f.version); assertEquals("https://buildbot.libretro.com/stable/1.22.2/android/RetroArch_aarch64.apk", f.url); assertEquals(5, f.size)
        assertEquals(f, EmulatorFiles.checked(from, phone))
    }

    /** What each real maker answered on 25 December 2026, without the people in it: every file of the list is found in it. */
    @Test fun theRealAnswersAreUnderstood() {
        val picks = EmulatorPicks.parse(File("src/main/assets/emulators.json").readText())
        val answers = Json.parseToJsonElement(File("src/test/resources/emulators/releases.json").readText()).jsonObject
        val makers = picks.apps.filter { it.from.github != null }
        assertEquals(makers.map { it.id }.toSet(), answers.keys)
        for (h in listOf(phone, phone.copy(sdk = 36), phone.copy(sdk = 30, v82 = false))) for (a in makers) {
            val known = EmulatorFiles.checked(a.from, h)!!
            val f = EmulatorFiles.newest(a.from, answers.getValue(a.id).toString(), h)
            assertEquals(a.id, known.name, f?.name); assertEquals(a.id, known.url, f!!.url)
            assertTrue(a.id, f.size > 1_000_000 && f.sha256 != null && EmulatorFiles.trusted(f.url))
            if (a.from.tag == null) assertEquals(a.id, known, f) else assertTrue(a.id, f.version.matches(Regex("""\d{4}-\d\d-\d\d""")))
        }
        val retro = picks.app(EmulatorPicks.RETROARCH)!!.from
        assertEquals(EmulatorFiles.checked(retro, phone), EmulatorFiles.newest(retro, File("src/test/resources/emulators/libretro-stable.html").readText(), phone))
    }

    @Test fun theHighlightGoesToWhatThereIsToDo() {
        for (at in listOf(null, "next", "azahar")) assertEquals("allow", getFocus("allow", false, emptyList(), at))
        assertEquals("place", getFocus("place", false, emptyList(), "next")); assertNull(getFocus("place", false, emptyList(), "azahar"))
        assertNull(getFocus("pause", false, emptyList(), "next"))
        assertEquals("cemu", getFocus(null, true, listOf("cemu", "azahar"), "next")); assertNull(getFocus(null, true, listOf("cemu", "azahar"), "azahar"))
        assertEquals("next", getFocus(null, true, emptyList(), "azahar"))
        assertEquals(setOf(GetTrouble.Key, GetTrouble.Other, GetTrouble.Android), GetTrouble.entries.filter { !it.again }.toSet())
    }
}
