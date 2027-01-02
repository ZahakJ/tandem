package io.github.zahakj.tandem

import io.github.zahakj.tandem.remote.FakePc
import io.github.zahakj.tandem.ui.getFocus
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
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

    /** A server that is asked how big its file is sends nothing of it; one that knows no HEAD is asked once more, and one without the file is no answer. */
    @Test fun askingTheSizeFetchesNothing() {
        val b = ByteArray(700_000)
        for ((knows, asked) in listOf(true to listOf("HEAD"), false to listOf("HEAD", "GET"))) {
            val how = java.util.Collections.synchronizedList(ArrayList<String>())
            FakePc { a -> how += a.method; if (a.method == "HEAD" && !knows) FakePc.Say(405) else FakePc.Say(200, b) }.use { s ->
                assertEquals(700_000L, EmulatorHttp { val u = URL(it); URL("http://127.0.0.1:${s.port}${u.file}") }.size(url("one")))
            }
            assertEquals(asked, how)
        }
        FakePc { FakePc.Say(404) }.use { s -> assertTrue(runCatching { EmulatorHttp { URL("http://127.0.0.1:${s.port}/x") }.size(url("one")) }.exceptionOrNull() is java.io.IOException) }
    }

    @Test fun aPartPausedDaysAgoIsLetGo() {
        val b = apk("one")
        val q = queue(maker(mapOf("one" to b)))
        q.add(listOf(job("one", b))); q.pause()
        val part = File(tmp.root, "get/one.part").apply { parentFile!!.mkdirs(); writeBytes(ByteArray(9)) }
        q.forget(part.lastModified() + 2 * 86_400_000L)
        assertEquals(mapOf("one" to GetStage.Paused), stages(q)); assertTrue(part.isFile)
        q.forget(part.lastModified() + 4 * 86_400_000L)
        assertTrue(q.jobs.isEmpty()); assertFalse(part.exists())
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

    /** What each real maker answered on 25 December 2026 (GitLab on 1 January 2027), without the people in it: every file of the list is found in it. */
    @Test fun theRealAnswersAreUnderstood() {
        val picks = EmulatorPicks.parse(File("src/main/assets/emulators.json").readText())
        val answers = Json.parseToJsonElement(File("src/test/resources/emulators/releases.json").readText()).jsonObject
        val makers = picks.apps.filter { it.from.github != null || it.from.gitlab != null }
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

    private val lab = EmulatorSource(gitlab = "maker/one", assets = listOf(ApkAsset(Regex("one-[0-9.]+\\.apk"), file = "one-1.apk", size = 70, sha256 = "c".repeat(64))), checked = "1")
    private val labHome = "https://gitlab.com/maker/one/-/releases"
    private fun labFile(name: String, tag: String, at: String = "$labHome/$tag/downloads/$name", to: String = "https://gitlab.com/api/v4/projects/7/packages/generic/release-files/$tag/$name") = """{"name":"$name","url":"$to","direct_asset_url":"$at","link_type":"package"}"""
    private fun labSaid(tag: String, vararg files: String, upcoming: Boolean = false) = """{"tag_name":"$tag","upcoming_release":$upcoming,"assets":{"count":9,"sources":[{"format":"zip","url":"https://gitlab.com/maker/one/-/archive/$tag/one.zip"}],"links":[${files.joinToString()}]}}"""

    /** GitLab says neither size nor checksum: those of the release that was looked at hold for it alone. */
    @Test fun gitLabsNewestRelease() {
        assertEquals(listOf("https://gitlab.com/api/v4/projects/maker%2Fone/releases?per_page=15"), EmulatorFiles.questions(lab))
        val old = labSaid("1", labFile("one-1.apk", "1"))
        val next = EmulatorFiles.newest(lab, "[${labSaid("3", labFile("one-3.apk", "3"), upcoming = true)},${labSaid("2", labFile("SHA256SUMS.txt", "2"), labFile("one-2.apk", "2"))},$old]", phone)!!
        assertEquals(EmulatorFile("2", "one-2.apk", "$labHome/2/downloads/one-2.apk"), next)
        val first = EmulatorFiles.newest(lab, "[$old]", phone)!!
        assertEquals(EmulatorFile("1", "one-1.apk", "$labHome/1/downloads/one-1.apk", 70, "c".repeat(64)), first)
        assertEquals(EmulatorFiles.checked(lab, phone), first)
        for (no in listOf("[]", """{"message":"404 Project Not Found"}""", "<html>")) assertNull(no, EmulatorFiles.newest(lab, no, phone))
        assertEquals("gitlab.com", EmulatorFiles.site(lab)); assertEquals(labHome, EmulatorGets.pageOf(apps.getValue("one").copy(from = lab)))
    }

    /** DroidDeck's files for other apps' names are never taken, nor a file that lies, or leads, somewhere else. */
    @Test fun gitLabsOtherFilesAreRefused() {
        val deck = EmulatorPicks.parse(File("src/main/assets/emulators.json").readText()).app("droiddeck")!!.from
        fun deckFile(name: String) = labFile(name, "0.9.3").replace("maker/one", "droiddeck/DroidDeck")
        val others = listOf("ludashi", "antutu", "pubg").map { deckFile("DroidDeck-0.9.3-$it.apk") } + deckFile("DroidDeck-0.9.3.apk.zip") + deckFile("x-DroidDeck-0.9.3.apk")
        assertNull(EmulatorFiles.newest(deck, "[${labSaid("0.9.3", *others.toTypedArray())}]", phone))
        assertEquals("DroidDeck-0.9.3.apk", EmulatorFiles.newest(deck, "[${labSaid("0.9.3", *others.toTypedArray(), deckFile("DroidDeck-0.9.3.apk"))}]", phone)!!.name)
        for (at in listOf("https://example.org/2/downloads/one-2.apk", "https://gitlab.com/other/one/-/releases/2/downloads/one-2.apk", "http://gitlab.com/maker/one/-/releases/2/downloads/one-2.apk", "$labHome/../x/downloads/one-2.apk", "$labHome/1/downloads/one-2.apk"))
            assertNull(at, EmulatorFiles.newest(lab, "[${labSaid("2", labFile("one-2.apk", "2", at = at))}]", phone))
        for (to in listOf("https://example.org/one-2.apk", "http://gitlab.com/one-2.apk", "https://gitlab.com.example.org/one-2.apk", "https://me@gitlab.com/one-2.apk", "https://github.com/maker/one/one-2.apk", ""))
            assertNull(to, EmulatorFiles.newest(lab, "[${labSaid("2", labFile("one-2.apk", "2", to = to))}]", phone))
    }

    /** From GitLab by its turn to the file; another signature, a turn to somebody else and a project that is gone each end it. */
    @Test fun aFileFromGitLabIsCheckedLikeAnyOther() {
        val good = apk("one")
        val files = "https://gitlab.com/api/v4/projects/7/packages/generic/release-files/1/one-1.apk"
        for ((to, body, end) in listOf(
            Triple(files, good, GetStage.Ready), Triple(files, apk("one", cert = "cd".repeat(32)), GetTrouble.Key), Triple(files, apk("one", pkg = "made.up.one.pubg"), GetTrouble.Other),
            Triple("https://example.org/one-1.apk", good, GetTrouble.Away), Triple("https://gitlab.com/users/sign_in", good, GetTrouble.Gone),
        )) FakePc { a -> if ("/-/releases/" in a.path) FakePc.Say(302, headers = mapOf("Location" to to)) else FakePc.Say(200, body) }.use { s ->
            rests.clear()
            val q = queue(s)
            q.add(listOf(GetJob("one", listOf("windows"), EmulatorFile("1", "one-1.apk", "$labHome/1/downloads/one-1.apk"))))
            q.work()
            assertEquals(to, mapOf("one" to end), stages(q))
            assertEquals(to, end == GetStage.Ready, file("one").exists())
            assertTrue(s.asked.all { it.path.startsWith("/gitlab.com/") && "sign_in" !in it.path })
            if (end == GetTrouble.Gone) assertTrue("said at once", rests.isEmpty())
            q.remove("one")
        }
    }

    private fun http(s: FakePc) = EmulatorHttp { val u = URL(it); URL("http://127.0.0.1:${s.port}/${u.host}${u.file}") }
    private val labAsks = "/gitlab.com/api/v4/projects/maker%2Fone/releases?per_page=15"

    /** An old version mended today stands first in GitLab's list: the highest is taken all the same, number by number. */
    @Test fun gitLabsHighestVersionNotItsFirst() {
        fun of(vararg tags: String) = EmulatorFiles.newest(lab, tags.joinToString(",", "[", "]") { labSaid(it, labFile("one-${it.removePrefix("v")}.apk", it)) }, phone)?.version
        assertEquals("0.10.0", of("0.9.9", "0.10.0", "0.9.8")); assertEquals("2.0", of("1.9.1", "v2.0")); assertEquals("3", of("3", "2"))
        assertEquals("one without a file for this handheld doesn't count", "2",
            EmulatorFiles.newest(lab, "[${labSaid("1.5", labFile("one-1.5.apk", "1.5"))},${labSaid("9", labFile("tools.zip", "9"))},${labSaid("8", labFile("one-8.apk", "8"), upcoming = true)},${labSaid("2", labFile("one-2.apk", "2"))}]", phone)!!.version)
    }

    /** The question for the newest version goes only where a download may: a turn to anybody else ends it, and nobody else is asked. */
    @Test fun theQuestionGoesToNobodyElse() {
        val list = "[${labSaid("2", labFile("one-2.apk", "2"))}]".toByteArray()
        for (to in listOf("https://example.org/list", "http://gitlab.com/list", "https://gitlab.com.example.org/list", "https://me@gitlab.com/list", "//example.org/list", "file:///list"))
            FakePc { a -> if (a.path == labAsks) FakePc.Say(302, headers = mapOf("Location" to to)) else FakePc.Say(200, list) }.use { s ->
                val why = ArrayList<String?>()
                val n = http(s).newest(lab, phone) { why += it.message }
                assertNull(to, n.file); assertFalse(to, n.gone); assertEquals(to, listOf("not the maker's"), why)
                assertEquals(to, listOf(labAsks), s.asked.map { it.path })
            }
        FakePc { a -> when { a.path == labAsks -> FakePc.Say(302, headers = mapOf("Location" to "/moved")); a.path == "/gitlab.com/moved" -> FakePc.Say(200, list); else -> FakePc.Say(200, ByteArray(70)) } }.use { s ->
            assertEquals(EmulatorFile("2", "one-2.apk", "$labHome/2/downloads/one-2.apk", 70), http(s).newest(lab, phone).file)
        }
        FakePc { FakePc.Say(302, headers = mapOf("Location" to "http://[no address")) }.use { s -> val why = ArrayList<String?>(); assertNull(http(s).newest(lab, phone) { why += it.message }.file); assertEquals(listOf("no way on"), why) }
        FakePc { FakePc.Say(302, headers = mapOf("Location" to "https://gitlab.com/round")) }.use { s -> assertNull(http(s).newest(lab, phone).file); assertEquals(6, s.asked.size) }
    }

    /** An answer without an end is not read to it. */
    @Test fun aHugeAnswerIsNotRead() {
        val big = ByteArray((4 shl 20) + 1) { ' '.code.toByte() }
        for (say in listOf(FakePc.Say(200, big), FakePc.Say(200, raw = "HTTP/1.1 200 X\r\nConnection: close\r\n\r\n".toByteArray() + big))) FakePc { say }.use { s ->
            val why = ArrayList<String?>()
            assertNull(http(s).newest(lab, phone) { why += it.message }.file); assertEquals(listOf("too large"), why)
        }
    }

    /** A file that is gone is told from a maker that says nothing. */
    @Test fun goneIsNotTheSameAsNoAnswer() {
        val list = "[${labSaid("2", labFile("one-2.apk", "2"))}]".toByteArray()
        for ((code, gone) in listOf(404 to true, 410 to true, 451 to true, 500 to false, 503 to false, 429 to false)) {
            FakePc { a -> if (a.path == labAsks) FakePc.Say(200, list) else FakePc.Say(code) }.use { s -> http(s).newest(lab, phone).let { assertNull("$code", it.file); assertEquals("$code", gone, it.gone) } }
            FakePc { FakePc.Say(code) }.use { s -> assertEquals("the project, $code", gone, http(s).newest(lab, phone).gone) }
        }
        // GitLab's way of saying it: a sign-in.
        FakePc { a -> if (a.path == labAsks) FakePc.Say(200, list) else FakePc.Say(302, headers = mapOf("Location" to "https://gitlab.com/users/sign_in")) }.use { s -> assertTrue(http(s).newest(lab, phone).gone) }
        // No latest at GitHub is not the end: its list is asked, and that one says nothing.
        FakePc { a -> FakePc.Say(if (a.path.endsWith("/latest")) 404 else 503) }.use { s -> assertFalse(http(s).newest(apps.getValue("one").from, phone).gone); assertEquals(2, s.asked.size) }
    }

    /** More than 2 GB is no emulator, whether the list, an older Tandem's or the server says so: nothing of it is kept, and it isn't tried again. */
    @Test fun aStatedSizeHasTheSameLimit() {
        val b = apk("one")
        for (said in listOf(EmulatorQueue.MOST + 1, Long.MAX_VALUE)) {
            val s = maker(mapOf("one" to b))
            s.use {
                val q = queue(s)
                q.add(listOf(job("one", b).let { it.copy(file = it.file.copy(size = said)) })); q.work()
                assertEquals(mapOf("one" to GetTrouble.Damaged), stages(q)); assertTrue("not even asked for", s.asked.isEmpty())
            }
        }
        FakePc { FakePc.Say(200, b, mapOf("Content-Length" to "${EmulatorQueue.MOST + 1}"), cut = 300_000) }.use { s ->
            rests.clear()
            val q = queue(s)
            q.add(listOf(job("one", b).let { it.copy(file = it.file.copy(size = 0)) })); q.work()
            assertEquals(mapOf("one" to GetTrouble.Damaged), stages(q)); assertTrue(rests.isEmpty()); assertEquals(1, s.asked.size)
            assertFalse(File(tmp.root, "get/one.part").exists())
        }
        room = 0
        val q = queue(maker(mapOf("one" to b)))
        q.add(listOf(job("one", b).let { it.copy(file = it.file.copy(size = EmulatorQueue.MOST)) })); q.work()
        assertEquals("as large as may be is only a matter of room", mapOf("one" to GetTrouble.Room), stages(q))
    }

    @Test fun theHighlightGoesToWhatThereIsToDo() {
        for (at in listOf(null, "next", "azahar")) assertEquals("allow", getFocus("allow", false, emptyList(), at))
        assertEquals("place", getFocus("place", false, emptyList(), "next")); assertNull(getFocus("place", false, emptyList(), "azahar"))
        assertNull(getFocus("pause", false, emptyList(), "next"))
        assertEquals("cores", getFocus("cores", true, emptyList(), "pause")); assertEquals("next", getFocus(null, true, emptyList(), "pause"))
        assertEquals("again", getFocus("again", true, listOf("cemu", "azahar"), "next")); assertNull(getFocus(null, true, listOf("cemu", "azahar"), "azahar"))
        assertEquals("next", getFocus(null, true, emptyList(), "azahar"))
        assertEquals(setOf(GetTrouble.Key, GetTrouble.Other, GetTrouble.Android, GetTrouble.Elsewhere), GetTrouble.entries.filter { !it.again }.toSet())
    }

    /** What the makers' own pages answered on 27 December 2026, cut to the lines that name their files: each leads to the file that was looked at. */
    @Test fun theMakersOwnPagesAreUnderstood() {
        val picks = EmulatorPicks.parse(File("src/main/assets/emulators.json").readText())
        val pages = Json.parseToJsonElement(File("src/test/resources/emulators/sites.json").readText()).jsonObject.mapValues { it.value.jsonPrimitive.content }
        val makers = picks.apps.filter { it.from.site != null }
        assertEquals(setOf("dolphin", "ppsspp", "scummvm", "easyrpg"), makers.map { it.id }.toSet())
        for (a in makers) {
            val asked = ArrayList<String>()
            val f = EmulatorFiles.ask(a.from, EmulatorFiles.questions(a.from).single(), phone) { asked += it; pages.getValue(it) }
            assertEquals(a.id, EmulatorFiles.checked(a.from, phone), f)
            assertTrue(a.id, f!!.sha256 != null && EmulatorFiles.trusted(f.url) && asked.all(EmulatorFiles::trusted))
            assertEquals(a.id, if (a.id == "scummvm") 2 else 1, asked.size)
        }
        assertEquals(listOf("2612", "2.0.2", "2026.4.1", "0.8.2"), listOf("dolphin", "ppsspp", "scummvm", "easyrpg").map { EmulatorFiles.checked(picks.app(it)!!.from, phone)!!.version })
    }

    @Test fun aPageThatChangedOrLiesGivesNothing() {
        val from = EmulatorPicks.parse(File("src/main/assets/emulators.json").readText()).app("ppsspp")!!.from
        fun read(page: String) = EmulatorFiles.ask(from, from.site!!.page, phone) { page }
        for (page in listOf("", "<html>Hold tight</html>", """<a href="https://example.org/files/9_9/ppsspp.apk">""", """<a href="https://www.ppsspp.org/files/../x/ppsspp.apk">""", """<a href="http://www.ppsspp.org/files/9_9/ppsspp.apk">""", """<a href="ppsspp.apk">""")) assertNull(page, read(page))
        val next = read("""<a href="https://www.ppsspp.org/files/2_0_2/ppsspp.apk"><a href="https://www.ppsspp.org/files/2_10/ppsspp.apk"><a href="https://www.ppsspp.org/files/2_10/ppsspp_vr.apk">""")!!
        assertEquals("2.10", next.version); assertEquals("https://www.ppsspp.org/files/2_10/ppsspp.apk", next.url)
        assertNull("the checksum is of the release that was looked at", next.sha256); assertEquals(0L, next.size)
    }

    /** One from a shop has another signature: a file never goes over it, and nothing asks to try again. */
    @Test fun anInstalledOneOfAnotherOriginIsLeftAlone() {
        val one = apps.getValue("one")
        assertTrue(EmulatorGets.sameMaker(one, setOf(mine)))
        for (other in listOf(emptySet(), setOf("cd".repeat(32)), setOf(mine, "cd".repeat(32)))) assertFalse(EmulatorGets.sameMaker(one, other))
        assertFalse(EmulatorGets.sameMaker(one.copy(certs = emptySet()), emptySet())); assertFalse(GetTrouble.Elsewhere.again)
    }

    @Test fun whetherOneIsNewEnough() {
        for ((have, theirs) in listOf("v2.0.2" to "2.0.2", "2612" to "2612", "0.10" to "0.9.1", "2609a" to "2609a")) assertTrue(have, EmulatorGets.current(have, theirs))
        for ((have, theirs) in listOf("2609" to "2612", "0.9.1" to "0.10", null to "1", "0.2" to "", "nightly" to "2026-12-24", "2609a" to "2612")) assertFalse("$have", EmulatorGets.current(have, theirs))
    }

    /** Nobody is sent to a shop: nothing in Tandem names one's address, and no emulator of the list is without its maker's file. */
    @Test fun noWayLeadsToAShop() {
        val shop = Regex("market://|play\\.google\\.com|obtainium://|dev\\.imranr", RegexOption.IGNORE_CASE)
        val seen = File("src/main").walk().filter { it.extension in setOf("kt", "xml", "json") }.toList()
        assertTrue(seen.size > 300)
        assertEquals(emptyList<String>(), seen.filter { shop.containsMatchIn(it.readText()) }.map { it.name })
        // Every file that has to do with getting one doesn't name the Play Store's app either; a plain list of Android's own apps elsewhere may.
        val getting = seen.filter { it.extension == "kt" && Regex("Emulator(Gets|Picks|Queue|Files|sUi)|[oO](penO)?wnPlace").containsMatchIn(it.readText()) }
        assertTrue(getting.map { it.name }.containsAll(listOf("EmulatorGets.kt", "EmulatorQueue.kt", "Emulators.kt", "EmulatorsGet.kt", "SystemPage.kt", "LaunchOverlay.kt")))
        assertEquals(emptyList<String>(), getting.filter { "com.android.vending" in it.readText() }.map { it.name })
        for (a in EmulatorPicks.parse(File("src/main/assets/emulators.json").readText()).apps) {
            assertEquals(GetVia.Tandem, EmulatorGets.via(a, fetches = true)); assertEquals(GetVia.Page, EmulatorGets.via(a, fetches = false))
            assertTrue(a.id, EmulatorGets.pageOf(a)!!.startsWith("https://"))
        }
    }

    /** A maker's own server that says neither size nor checksum: those of the release that was looked at hold for it alone. */
    @Test fun aMakersOwnServer() {
        val picks = EmulatorPicks.parse(java.io.File("src/main/assets/emulators.json").readText())
        val eden = picks.app("eden")!!.from
        val h = Handheld(34, 16, snapdragon = true, twoScreens = true)
        fun said(tag: String, at: String = "https://stable.eden-emu.dev/$tag/Eden-Android-$tag-standard.apk", more: String = "") =
            """{"tag_name":"$tag","draft":false,"prerelease":false$more,"assets":[{"name":"Eden-Android-$tag-legacy.apk","size":0,"browser_download_url":"https://stable.eden-emu.dev/$tag/Eden-Android-$tag-legacy.apk"},{"name":"Eden-Android-$tag-standard.apk","size":0,"browser_download_url":"$at"}]}"""
        assertEquals("https://git.eden-emu.dev/api/v1/repos/eden-emu/eden/releases/latest", EmulatorFiles.questions(eden).first())
        val checked = EmulatorFiles.checked(eden, h)!!
        assertEquals("https://stable.eden-emu.dev/v0.2.1/Eden-Android-v0.2.1-standard.apk", checked.url)
        assertEquals(checked, EmulatorFiles.newest(eden, said("v0.2.1"), h))
        val next = EmulatorFiles.newest(eden, said("v0.3.0"), h)!!
        assertEquals("0.3.0", next.version); assertEquals(0L, next.size); assertNull(next.sha256)
        // Another address in the answer is not the maker's, whatever server gave it.
        assertNull(EmulatorFiles.newest(eden, said("v0.3.0", at = "https://example.org/Eden-Android-v0.3.0-standard.apk"), h))
        for (id in listOf("eden", "edenlegacy")) assertTrue(EmulatorFiles.trusted(EmulatorFiles.checked(picks.app(id)!!.from, h)!!.url))
    }
}
