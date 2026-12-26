package io.github.zahakj.tandem

import android.content.Intent
import io.github.zahakj.tandem.EsDeCommands.Why
import io.github.zahakj.tandem.EsDeEmulators.Left
import io.github.zahakj.tandem.EsDeEmulators.Lists
import io.github.zahakj.tandem.data.EsDe
import io.github.zahakj.tandem.data.EsDeXml
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** The emulators in a person's ES-DE lists: files that aren't quite right, commands, and what they add. All made up. */
class EsDeEmulatorsTest {
    @get:Rule val tmp = TemporaryFolder()

    @Before @After fun fresh() = EsDeXml.forget()

    // --- The files ------------------------------------------------------------------------------------------------

    private val good = """<?xml version="1.0"?>
        <!-- <system><name>no</name></system> -->
        <systemList>
          <system>
            <name>kite</name><fullname>Kite &amp; Co</fullname><path>%ROMPATH%/kite</path>
            <extension>.kt .KT .k8.png,.</extension>
            <command label="Kiter (Standalone)">%EMULATOR_KITER%
                %DATA%=%ROMSAF%</command>
            <command>%EMULATOR_KITER% %EXTRA_a%=&#x31;&lt;</command>
            <platform>kite</platform><theme>kite</theme>
          </system>
        </systemList>"""

    private fun read(s: String) = EsDeXml.contents(s.toByteArray())

    @Test fun readsASystem() {
        val c = read(good)
        assertTrue(c.ok)
        val s = c.systems.single()
        assertEquals("kite", s.name); assertEquals("Kite & Co", s.fullName); assertEquals("%ROMPATH%/kite", s.path)
        assertEquals(listOf("kt", "k8.png", ""), s.extensions)
        assertEquals("Kiter (Standalone)", s.commands[0].label)
        assertEquals("%EMULATOR_KITER% %EXTRA_a%=1<", s.commands[1].text)
    }

    @Test fun readsRules() {
        val c = read("""<ruleList><emulator name="A"><rule type="androidpackage"><entry> a.b/.C </entry><entry>d.e</entry></rule>
            <rule type="systempath"><entry>nope</entry></rule></emulator><emulator name="A"><rule type="androidpackage"><entry>a.b/.C</entry><entry>f.g</entry></rule></emulator>
            <emulator name=""><rule type="androidpackage"><entry>x</entry></rule></emulator></ruleList>""")
        assertTrue(c.ok)
        assertEquals(mapOf("A" to listOf("a.b/.C", "d.e", "f.g")), c.rules)
    }

    /** Cut anywhere, it never throws, never makes up a system, and is only whole at its end. */
    @Test fun cutOffAnywhere() {
        for (i in good.indices) {
            val c = read(good.take(i))
            assertFalse("cut at $i", c.ok)
            c.systems.forEach { assertEquals(2, it.commands.size) }
        }
    }

    @Test fun notQuiteXml() {
        // A bare ampersand is only itself; an unclosed or crossed tag spoils its own system alone.
        assertEquals("Salt & Pepper", read("<systemList><system><name>a</name><fullname>Salt & Pepper</fullname></system></systemList>").systems.single().fullName)
        val c = read("<systemList><system><name>a</name><path>x</system><system><name>b</name></system></systemList>")
        assertFalse(c.ok); assertEquals(listOf("b"), c.systems.map { it.name })
        for (junk in listOf("", " ", "hello", "<", "<>", "</a>", "<a", "\u0000\u0001", "{\"a\":1}", "<systemList/>")) assertTrue(junk, read(junk).systems.isEmpty())
        assertFalse(read("<a>".repeat(5000)).ok)
    }

    @Test fun declaresNothingAndOpensNothing() {
        val secret = tmp.newFile("secret").apply { writeText("inside") }
        for (dtd in listOf(
            "<!DOCTYPE systemList [<!ENTITY x SYSTEM \"file://${secret.path}\">]>", "<!DOCTYPE systemList SYSTEM \"file://${secret.path}\">",
            "<!DOCTYPE l [<!ENTITY a \"aaaa\"><!ENTITY b \"&a;&a;&a;\">]>",
        )) {
            val c = read("<?xml version=\"1.0\"?>$dtd<systemList><system><name>&x;</name></system></systemList>")
            assertFalse(c.ok); assertTrue(c.systems.isEmpty())
        }
        // One that only names the root is harmless, and an entity nobody defined stays as it is written.
        val c = read("<!DOCTYPE systemList><systemList><system><name>n</name><fullname>&x;</fullname></system></systemList>")
        assertTrue(c.ok); assertEquals("&x;", c.systems.single().fullName)
    }

    @Test fun encodings() {
        val name = "طائرة «ورقية» 凧"
        val xml = "<systemList><system><name>k</name><fullname>$name</fullname></system></systemList>"
        fun full(b: ByteArray) = EsDeXml.contents(b).also { assertTrue(it.ok) }.systems.single().fullName
        assertEquals(name, full(xml.toByteArray()))
        assertEquals(name, full(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + xml.toByteArray()))
        assertEquals(name, full(byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + xml.toByteArray(Charsets.UTF_16LE)))
        assertEquals(name, full(byteArrayOf(0xFE.toByte(), 0xFF.toByte()) + xml.toByteArray(Charsets.UTF_16BE)))
        assertEquals(name, full(xml.toByteArray(Charsets.UTF_16LE)))
        assertEquals("é", full("<?xml version=\"1.0\" encoding=\"ISO-8859-1\"?><systemList><system><name>k</name><fullname>é</fullname></system></systemList>".toByteArray(Charsets.ISO_8859_1)))
        // A first line that is wrong about it, or names an encoding that doesn't exist.
        for (e in listOf("UTF-16", "no-such")) assertEquals(name, full("<?xml version=\"1.0\" encoding=\"$e\"?>$xml".toByteArray()))
    }

    @Test fun readAgainOnlyWhenChangedAndKeepsTheLastGoodOne() {
        val f = File(tmp.root, "es_systems.xml")
        assertNull(EsDeXml.read(f))
        f.writeText(good); f.setLastModified(1_000_000)
        val first = EsDeXml.read(f)!!
        assertSame(first, EsDeXml.read(f))
        // Half of the new one is there: what it said before stays, and it is said to be broken.
        f.writeText(good.replace("kite", "wind").take(300)); f.setLastModified(2_000_000)
        val half = EsDeXml.read(f)!!
        assertFalse(half.ok); assertEquals(listOf("kite"), half.systems.map { it.name })
        f.writeText(good.replace("kite", "wind")); f.setLastModified(3_000_000)
        assertEquals(listOf("wind"), EsDeXml.read(f)!!.systems.map { it.name })
        // Same size and time: only "Read again" looks.
        f.writeText(good.replace("kite", "sail")); f.setLastModified(3_000_000)
        assertEquals("wind", EsDeXml.read(f)!!.systems.single().name)
        EsDeXml.forget()
        assertEquals("sail", EsDeXml.read(f)!!.systems.single().name)
        f.delete()
        assertNull(EsDeXml.read(f))
    }

    @Test fun hugeFilesAreLeftAlone() {
        val f = File(tmp.root, "es_systems.xml")
        java.io.RandomAccessFile(f, "rw").use { it.setLength(EsDeXml.MAX_BYTES + 1) }
        val c = EsDeXml.read(f)!!
        assertFalse(c.ok); assertTrue(c.systems.isEmpty())
        // As big as may be, read in good time.
        val many = "<systemList>" + "<system><name>s</name><command label=\"a\">%EMULATOR_A% %DATA%=%ROMSAF%</command></system>".repeat(40_000) + "</systemList>"
        val at = System.nanoTime()
        assertEquals(40_000, read(many).systems.size)
        assertTrue((System.nanoTime() - at) / 1_000_000 < 5_000)
    }

    // --- Commands -------------------------------------------------------------------------------------------------

    private fun spec(text: String) = EsDeCommands.parse(text).spec
    private fun bad(text: String): Pair<Why, String> = try { EsDeCommands.parse(text); throw AssertionError("read: $text") } catch (b: EsDeCommands.Bad) { b.why to b.what }
    private fun one(s: LaunchSpec, k: String) = s.extras.getValue(k)

    @Test fun commandsBecomeLaunches() {
        val s = spec("%EMULATOR_A% %ACTIVITY_CLEAR_TASK% %ACTIVITY_CLEAR_TOP% %ACTIVITY_NO_HISTORY% %ACTION%=x.VIEW %CATEGORY%=c.ONE %MIMETYPE%=a/b %DATA%=%ROMSAF%")
        assertEquals(Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NO_HISTORY, s.flags)
        assertEquals("x.VIEW", s.action); assertEquals(listOf("c.ONE"), s.categories); assertEquals("a/b", s.type)
        assertEquals("data", s.game); assertNull(s.data)
        assertEquals("data", spec("%EMULATOR_A% %DATA%=%ROMPROVIDER%").game)
        assertEquals("{file.fileuri}", spec("%EMULATOR_A% %DATA%=%ROM%").data)
        assertEquals("go://{inject.file}", spec("%EMULATOR_A% %DATA%=go://%INJECT%=%ROM%").data)
    }

    @Test fun extras() {
        val s = spec("""%EMULATOR_A% %EXTRA_a.b%=%ROM% %EXTRA_u%=%ROMSAF% %EXTRA_t%="two words" %EXTRABOOL_y%=1 %EXTRABOOL_n%=false %EXTRAINTEGER_i%=-3
            %EXTRAINTEGER_id%=%INJECT%=%ROM% %EXTRAARRAY_l%=-r,x\,y,%INJECT%=%BASENAME%.vt %EXTRA_p%=%EXTERNALDATA%//Android/%ANDROIDPACKAGE%/%INJECT%=%BASENAME%.p3
            %EXTRA_d%=%GAMEDIRRAW%/%FILENAME% %EXTRA_w%=%ROMRAWWIN% %EXTRA_h%=a:\/\/b %EXTRA_e%= %EXTRA_q%=Bob's""")
        assertEquals(Extra("string", listOf("{file.path}")), one(s, "a.b"))
        assertEquals(Extra("string", listOf("{file.uri}")), one(s, "u"))
        assertEquals(Extra("string", listOf("two words")), one(s, "t"))
        assertEquals(Extra("bool", listOf("true")), one(s, "y")); assertEquals(Extra("bool", listOf("false")), one(s, "n"))
        assertEquals(Extra("int", listOf("-3")), one(s, "i")); assertEquals(Extra("int", listOf("{inject.file}")), one(s, "id"))
        assertEquals(Extra("strings", listOf("-r", "x,y", "{inject.stem.vt}")), one(s, "l"))
        assertEquals(listOf("{storage}/Android/{package}/{inject.stem.p3}"), one(s, "p").values)
        assertEquals(listOf("{file.dir}/{file.name}"), one(s, "d").values); assertEquals(listOf("{file.winpath}"), one(s, "w").values)
        assertEquals(listOf("a://b"), one(s, "h").values); assertEquals(listOf(""), one(s, "e").values); assertEquals(listOf("Bob's"), one(s, "q").values)
        assertEquals(listOf("/card/ROMs/kite"), EsDeCommands.parse("%EMULATOR_A% %EXTRA_r%=%ROMPATH%/kite", "/card/ROMs").spec.extras.getValue("r").values)
    }

    @Test fun whatIsNotUnderstoodGivesNothing() {
        assertEquals(Why.Unknown to "%NEWTHING%", bad("%EMULATOR_A% %NEWTHING%=1"))
        assertEquals(Why.Unknown to "%NEWTHING%", bad("%EMULATOR_A% %EXTRA_a%=x%NEWTHING%"))
        assertEquals(Why.Unknown to "%ROMPROVIDER%", bad("%EMULATOR_A% %EXTRA_a%=%ROMPROVIDER%"))
        assertEquals(Why.Unknown to "-L", bad("%EMULATOR_A% -L core.so %ROM%"))
        assertEquals(Why.Unknown to "maybe", bad("%EMULATOR_A% %EXTRABOOL_a%=maybe"))
        assertEquals(Why.Unknown to "ten", bad("%EMULATOR_A% %EXTRAINTEGER_a%=ten"))
        assertEquals(Why.Unknown to "%INJECT%", bad("%EMULATOR_A% %EXTRA_a%=%INJECT%=/data/secret"))
        assertEquals(Why.Unknown to "%INJECT%", bad("%EMULATOR_A% %EXTRA_a%=%INJECT%=%BASENAME%.../x"))
        assertEquals(Why.AndroidApp to "", bad("%ANDROIDAPP%=%FILEINJECT%"))
        for (t in listOf("", "%DATA%=%ROM%", "%EMULATOR_A% %EMULATOR_B%", "%EMULATOR_A% %EXTRA_a%=\"open", "%EMULATOR_A% %EXTRA_a%={file.path}", "%EMULATOR_A% %DATA%=a %DATA%=b"))
            assertEquals(t, Why.Unclear, bad(t).first)
    }

    // --- What they add --------------------------------------------------------------------------------------------

    private class Phone(val apps: Map<String, Map<String, Boolean>>, val inside: Map<String, List<String>> = emptyMap()) : EsDeEmulators.Apps {
        override fun installed(pkg: String) = pkg in apps
        override fun open(pkg: String, cls: String) = apps[pkg]?.get(cls)
        override fun main(pkg: String) = apps[pkg]?.keys?.firstOrNull()
        override fun label(pkg: String) = pkg.substringAfterLast('.')
        override fun rules() = inside
    }

    private val kiterOwn = LaunchSpec("Kiter", "org.kiter/org.kiter.Play", "v", "data", emptyMap())
    private val core = Platforms.retroArch("RetroArch · Kite", "kite")
    private val c64 = Platform("c64", "Commodore 64", "C64", listOf("c64", "commodore"), setOf("d64"), emptySet(), listOf("c64"), listOf(kiterOwn, core), setOf("breadbin"))

    private fun sys(name: String, vararg commands: Pair<String, String>, path: String = "%ROMPATH%/$name", ext: List<String> = listOf("d64"), full: String = name) =
        EsDeXml.SystemDef(name, full, path, ext, commands.map { EsDeXml.Command(it.first, it.second) })

    private val rules = mapOf("KITER" to listOf("org.kiter/.Play"), "LEMONADE" to listOf("org.lemonade/.Main", "org.lemonade.beta/org.lemonade.Main"))
    private val phone = Phone(mapOf(
        "org.kiter" to mapOf("org.kiter.Play" to true), "org.lemonade" to mapOf("org.lemonade.Main" to true),
        "com.retroarch.aarch64" to mapOf(Platforms.RETROARCH_ACTIVITY to true), "org.shy" to mapOf("org.shy.Main" to false),
    ))

    private fun merge(vararg systems: EsDeXml.SystemDef, rules: Map<String, List<String>> = this.rules, apps: EsDeEmulators.Apps = phone, base: List<Platform> = listOf(c64)) =
        EsDeEmulators.merge(base, listOf(Lists(rules, systems.toList())), apps)

    private val lemonade = "Lemonade (Standalone)" to "%EMULATOR_LEMONADE% %DATA%=%ROMSAF%"

    @Test fun addsAfterOursAndNeverTwice() {
        val m = merge(sys("breadbin",
            "Kiter (Standalone)" to "%EMULATOR_KITER% %ACTION%=other %DATA%=%ROMSAF%", lemonade, lemonade,
            "Kite" to "%EMULATOR_RETROARCH% %EXTRA_LIBRETRO%=%INTERNALDATA%/%ANDROIDPACKAGE%/cores/kite_libretro_android.so %EXTRA_ROM%=%ROM%",
            "Kite 2" to "%EMULATOR_RETROARCH% %EXTRA_LIBRETRO%=/data/user/0/%ANDROIDPACKAGE%/cores/kite2_libretro_android.so %EXTRA_ROM%=%ROM%",
        ))
        val p = m.platforms.single()
        assertEquals(listOf(kiterOwn, core), p.allPlayers.take(2))
        assertEquals(listOf("Lemonade", "RetroArch · Kite 2"), p.allPlayers.drop(2).map(PlayerChoices::label))
        assertEquals("org.lemonade/org.lemonade.Main", p.allPlayers[2].component)
        assertEquals(PlayerChoices.Source.EsDe, PlayerChoices.source(p.allPlayers[2]))
        assertEquals("/data/data/com.retroarch.aarch64/cores", RetroArchCores.core(p.allPlayers[3])!!.dir)
        assertTrue(LaunchGuard.fromFile(p.allPlayers[2]))
        assertEquals(c64.extensions, p.extensions); assertEquals(c64.folders, p.folders)
        assertEquals(2, m.report.emulators); assertTrue(m.report.left.isEmpty())
        // The same lists, and a system that adds nothing.
        assertSame(c64, merge(sys("c64", "K" to "%EMULATOR_KITER% %DATA%=%ROMSAF%")).platforms.single())
    }

    @Test fun onlyInstalledAndOpenOnes() {
        val r = rules + mapOf("SHY" to listOf("org.shy/.Main"), "OLD" to listOf("org.kiter/.Gone"), "MASK" to listOf("org.kiter/.Gone", "org.lemonade/.Gone"), "BARE" to listOf("org.lemonade"), "AWAY" to listOf("org.away/.Main"))
        val m = merge(sys("c64",
            "Shy" to "%EMULATOR_SHY% %DATA%=%ROMSAF%", "Old" to "%EMULATOR_OLD% %DATA%=%ROMSAF%", "Mask" to "%EMULATOR_MASK% %DATA%=%ROMSAF%",
            "Bare" to "%EMULATOR_BARE% %DATA%=%ROMSAF%", "Away" to "%EMULATOR_AWAY% %WHAT%", "Lost" to "%EMULATOR_LOST% %DATA%=%ROMSAF%", "New" to "%EMULATOR_KITER% %WHAT%",
        ), rules = r)
        assertEquals(listOf("Bare"), m.platforms.single().allPlayers.drop(2).map { it.title })
        assertEquals(listOf(Left("Shy", Why.Closed), Left("Old", Why.NoScreen), Left("Lost", Why.NoRule, "LOST"), Left("New", Why.Unknown, "%WHAT%")), m.report.left["c64"])
    }

    @Test fun aRuleFoundElsewhere() {
        val c = "X" to "%EMULATOR_LEMON-ADE% %DATA%=%ROMSAF%"
        // Inside the ES-DE that is installed.
        assertEquals("org.lemonade/org.lemonade.Main", merge(sys("c64", c), apps = Phone(phone.apps, mapOf("LEMON-ADE" to listOf("org.lemonade/.Main")))).platforms.single().allPlayers.last().component)
        // Tandem's own emulator of that very name, for a system it doesn't play here.
        val made = merge(sys("kites", "Kiter" to "%EMULATOR_KITER% %DATA%=%ROMSAF%"), rules = emptyMap()).platforms.last()
        assertEquals("org.kiter/org.kiter.Play", made.allPlayers.single().component)
    }

    @Test fun severalBuildsAreEachOffered() {
        val both = Phone(phone.apps + ("org.lemonade.beta" to mapOf("org.lemonade.Main" to true)))
        val p = merge(sys("c64", lemonade), apps = both).platforms.single()
        assertEquals(listOf("Lemonade · lemonade", "Lemonade · beta"), p.allPlayers.drop(2).map { it.title })
    }

    @Test fun newSystems() {
        val m = merge(
            sys("kites", lemonade, full = "Kites «ك» 凧", ext = listOf("kt", "k8.png", "")),
            sys("Kites", "Kiter" to "%EMULATOR_KITER% %DATA%=%ROMSAF%", ext = listOf("kz")),
            sys("../up", lemonade), sys(".hid", lemonade), sys("nowhere", lemonade, path = "%ROMPATH%"), sys("odd", lemonade, path = "%OTHER%/odd"), sys("up", lemonade, path = "%ROMPATH%/../x"),
            sys("breadbins", lemonade, path = "%ROMPATH%/commodore"),
        )
        assertEquals(listOf("c64", "kites"), m.platforms.map { it.id })
        val k = m.platforms[1]
        assertEquals("Kites «ك» 凧", k.title); assertEquals(listOf("kites"), k.folders); assertEquals(setOf("kt", "kz"), k.extensions)
        assertEquals(listOf("Lemonade", "Kiter"), k.allPlayers.map { it.title })
        for (n in listOf("a.kt", "a.KZ", "a.k8.png", "plain")) assertTrue(n, k.matches(n))
        for (n in listOf("a.png", "a.xml")) assertFalse(n, k.matches(n))
        // Its emulators take the files its list gives them.
        assertTrue(k.allPlayers[0].accepts("a.k8.png")); assertFalse(k.allPlayers[0].accepts("a.kz"))
        // One in a folder of Tandem's is that system's.
        assertEquals("Lemonade", m.platforms[0].allPlayers.last().title)
        // A stray file is still the system's it always was.
        assertEquals("c64", SystemNames.looseExtensions(merge(sys("c64hacks", lemonade)).platforms)["d64"]?.id)
    }

    @Test fun folders() {
        assertEquals("kite", EsDeEmulators.folderOf("%ROMPATH%/kite/")); assertEquals("a/b", EsDeEmulators.folderOf("%ROMPATH%//a/b"))
        val roms = { File("/storage/emulated/0/ROMs") }
        assertEquals("/storage/ABCD/Kites", EsDeEmulators.folderOf("/storage/ABCD/Kites", roms)); assertEquals("/storage/emulated/0/Kites", EsDeEmulators.folderOf("/sdcard/Kites", roms))
        for (p in listOf("", "/", "%ROMPATH%", "/storage/ABCD", "/data/data/x", "~/kite", "%ROMPATH%/.x", "/storage/ABCD/../../data", "/sdcard/ROMs", "/storage/emulated/0")) assertNull(p, EsDeEmulators.folderOf(p, roms))
    }

    @Test fun aChoiceNamesTheApp() {
        val was = merge(sys("c64", lemonade)).platforms.single().allPlayers
        val choice = was.last().name
        // The list calls it something else, or lists it elsewhere: still that app.
        val now = merge(sys("c64", "Pink Lemonade" to lemonade.second)).platforms.single().allPlayers
        assertEquals("Pink Lemonade", EsDeEmulators.match(now, choice)?.title); assertNull(EsDeEmulators.gone(now, choice))
        // Tandem knows it by itself now.
        val ours = LaunchSpec("Lemonade", "org.lemonade/org.lemonade.Main", "v", "data", emptyMap())
        assertSame(ours, EsDeEmulators.match(listOf(kiterOwn, ours), choice))
        // The same label on another app is not it.
        val other = merge(sys("c64", lemonade), rules = mapOf("LEMONADE" to listOf("org.shy/.Open")), apps = Phone(mapOf("org.shy" to mapOf("org.shy.Open" to true)))).platforms.single().allPlayers
        assertNull(EsDeEmulators.match(other, choice)); assertEquals("Lemonade", EsDeEmulators.gone(other, choice))
        // Two ways to start one app: the one chosen, or none when it can't be told.
        val two = merge(sys("c64", lemonade, lemonade.first to "%EMULATOR_LEMONADE% %EXTRA_p%=%ROM%")).platforms.single().allPlayers
        assertEquals(listOf("Lemonade", "Lemonade (2)"), two.drop(2).map { it.title }); assertEquals(2, two.drop(2).map { it.name }.distinct().size)
        assertSame(two[3], EsDeEmulators.match(two, two[3].name)); assertEquals("Lemonade", EsDeEmulators.labelOf(two[3].name))
        assertNull(EsDeEmulators.match(two, choice.replace("|Lemonade", "|Else")))
        assertNull(EsDeEmulators.gone(two, "Kiter")); assertNull(EsDeEmulators.match(two, null))
    }

    @Test fun twoFolders() {
        val card = Lists(mapOf("KITER" to listOf("org.shy/.Main")), listOf(sys("c64", lemonade), sys("kites", lemonade)))
        val m = EsDeEmulators.merge(listOf(c64), listOf(Lists(rules, listOf(sys("c64", lemonade)))) + card, phone)
        assertEquals(1, m.platforms[0].allPlayers.count(EsDeEmulators::isFrom)); assertEquals("kites", m.platforms[1].id)
    }

    @Test fun labels() {
        assertEquals("Lemon", EsDeEmulators.clean(" Lemon  (Standalone) ")); assertEquals("ab", EsDeEmulators.clean("a\u202Eb"))
        assertEquals("ليمون \"٢\" 凧's", EsDeEmulators.clean("ليمون \"٢\" 凧's"))
        assertNotNull(merge(sys("c64", "" to lemonade.second)).platforms.single().allPlayers.last().title)
    }

    // --- Starting a game ------------------------------------------------------------------------------------------

    @Test fun injectedText() {
        val f = File(tmp.root, "Kite.p3").apply { writeText("\uFEFFABC-1\r\n") }
        assertEquals("ABC-1", GameFiles.whole(f))
    }

    @Test fun esDesOwnRomsFolder() {
        val home = tmp.newFolder("ES-DE")
        assertNull(EsDe.romsOf(home))
        File(home, "settings").mkdirs()
        File(home, "settings/es_settings.xml").writeText("<string name=\"MediaDirectory\" value=\"/a\" />\n<string name=\"ROMDirectory\" value=\"/storage/ABCD/ROMs/\" />")
        assertEquals("/storage/ABCD/ROMs", EsDe.romsOf(home))
    }
}
