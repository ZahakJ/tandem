package io.github.zahakj.tandem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PeanutsNativeTest {
    @Test fun readsTheLibraryByGameFile() {
        val text = """{"library":[
            {"title_id":"0100A6301214E000","name":"Fire Emblem Engage","state":"ready","game":"/sdcard/ROMs/switch/FE.nsp","has_companion":true},
            {"title_id":"0100300012F2A000","name":"Advance Wars","state":"not_in_app","game":"/sdcard/ROMs/switch/AW.nsp","has_companion":false},
            {"title_id":"x","name":"No file","state":"build","game":""}]}"""
        val lib = PeanutsNative.parseLibrary(text)
        assertEquals(2, lib.size)
        assertEquals("ready", lib.getValue("/sdcard/ROMs/switch/FE.nsp").state)
        assertEquals(true, lib.getValue("/sdcard/ROMs/switch/FE.nsp").companion)
    }

    /** Which app plays a game is only certain once every installed Peanuts app's library is read, an empty one too. */
    @Test fun knowsWhichLibrariesAreNotRead() {
        val (one, plus) = PeanutsNative.PACKAGES
        try {
            PeanutsNative.forget()
            assertEquals(listOf(one, plus), PeanutsNative.unread(emptySet(), emptySet()))
            assertEquals(listOf(plus), PeanutsNative.unread(setOf(plus, "com.retroarch"), emptySet()))
            assertEquals(emptyList<String>(), PeanutsNative.unread(setOf("com.retroarch"), emptySet()))
            assertEquals(listOf(one), PeanutsNative.unread(setOf(one, plus), setOf(plus)))
            for (bad in listOf(null, "", "not json", "{}")) assertEquals(false, PeanutsNative.take(one, bad))
            assertEquals(listOf(one, plus), PeanutsNative.unread())
            assertEquals(true, PeanutsNative.take(one, """{"library":[]}"""))
            assertEquals(listOf(plus), PeanutsNative.unread())
        } finally { PeanutsNative.forget() }
    }

    @Test fun aRunningBuildShowsItsStep() {
        assertEquals("Fire Emblem Engage" to "Import · 31 %", PeanutsNative.parseBuild("""{"build":{"running":true,"name":"Fire Emblem Engage","step":"import","percent":31}}"""))
        assertNull(PeanutsNative.parseBuild("""{"build":null}"""))
        assertNull(PeanutsNative.parseBuild("not json"))
    }

    @Test fun findsAnImportedGameByItsFolderOrName() {
        val e = PeanutsNative.Entry("id", "Fire Emblem: Three Houses", "ready", true)
        val lib = mapOf("/s/switch/FE3H dump/FE3H dump.nup" to e)
        assertEquals(e, PeanutsNative.match(lib, "/s/switch/FE3H dump.nsp", "Something else"))
        assertEquals(e, PeanutsNative.match(lib, "/s/switch/other.nsp", "Fire Emblem Three Houses"))
        assertNull(PeanutsNative.match(lib, "/s/switch/other.nsp", "Celeste"))
    }

    @Test fun findsAnUnpackedGameByItsFolder() {
        val e = PeanutsNative.Entry("0100C1F0051B6000", "Splatoon Raiders", "ready", false)
        val folder = "/storage/emulated/0/ROMs/switch/Splatoon Raiders"
        // Peanuts lists the dump folder; the same folder spelled through /sdcard, or a folder in it, is the game too.
        assertEquals(e, PeanutsNative.match(mapOf(folder to e), folder, "Other name"))
        assertEquals(e, PeanutsNative.match(mapOf("/sdcard/ROMs/switch/Splatoon Raiders" to e), folder, "Other name"))
        assertEquals(e, PeanutsNative.match(mapOf("$folder/base" to e), folder, "Other name"))
        assertEquals(e, PeanutsNative.match(mapOf("$folder/" to e), folder, "Other name"))
        assertNull(PeanutsNative.match(mapOf("$folder 2" to e), folder, "Other name"))
        assertNull(PeanutsNative.match(mapOf("/sdcardX/ROMs/switch/Splatoon Raiders" to e), "/sdcard/ROMs/switch/Splatoon Raiders", "Other name"))
    }

    @Test fun aGameGoesToTheAppThatHasBuiltIt() {
        val path = "/storage/emulated/0/ROMs/switch/Splatoon Raiders"
        fun row(state: String) = mapOf(path to PeanutsNative.Entry("0100C1F0051B6000", "Splatoon Raiders", state, false))
        // Only Peanuts Native+ has built it: never the official app, whatever it says of the game.
        for (official in listOf("not_in_app", "build", "building")) {
            val libs = mapOf(PeanutsNative.PKG to row(official), PeanutsNative.PLUS to row("ready"))
            assertEquals(official, PeanutsNative.PLUS, PeanutsNative.appFor(libs, path, "Splatoon Raiders"))
        }
        assertEquals(PeanutsNative.PLUS, PeanutsNative.appFor(mapOf(PeanutsNative.PLUS to row("ready")), path, "Splatoon Raiders"))
        // Built in both: the official app. Built in neither: the one that can build it.
        assertEquals(PeanutsNative.PKG, PeanutsNative.appFor(mapOf(PeanutsNative.PKG to row("ready"), PeanutsNative.PLUS to row("ready")), path, "x"))
        assertEquals(PeanutsNative.PLUS, PeanutsNative.appFor(mapOf(PeanutsNative.PKG to row("not_in_app"), PeanutsNative.PLUS to row("build")), path, "x"))
        assertNull(PeanutsNative.appFor(emptyMap(), path, "Splatoon Raiders"))
    }

    @Test fun aPackageOnlyGameGoesToTheAppForItsTitleId() {
        val path = "/storage/emulated/0/ROMs/switch/Comet Racers/Comet Racers.nup"
        // No row for it: a Switch 2 game goes to Peanuts Native+, any other to the official app.
        assertEquals(PeanutsNative.PLUS, PeanutsNative.appFor(emptyMap(), path, "Comet Racers", "04001234ABCD0000"))
        assertEquals(PeanutsNative.PKG, PeanutsNative.appFor(emptyMap(), path, "Comet Racers", "0100EEEE44440000"))
        // A Switch 2 game listed by the official app still goes to Peanuts Native+.
        val row = mapOf(path to PeanutsNative.Entry("04001234ABCD0000", "Comet Racers", "ready", false))
        assertEquals(PeanutsNative.PLUS, PeanutsNative.appFor(mapOf(PeanutsNative.PKG to row), path, "Comet Racers"))
    }

    @Test fun readsTheTitleIdFromAPackageHeader() {
        // A superblock (TOC at 0x80, two packages), the TOC's header, then an update and the base.
        val bytes = java.nio.ByteBuffer.allocate(0x80 + 0x30 + 0x80).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        bytes.put("NUP".toByteArray()).put(1).putShort(0x80).putShort(1).putLong(0x80)
        bytes.putInt(72, 2)
        bytes.putLong(0xB0, 0x04001234ABCD0800).put(0xB0 + 0x18, 1)
        bytes.putLong(0xF0, 0x04001234ABCD0000).put(0xF0 + 0x18, 0)
        val all = bytes.array()
        fun at(off: Long, n: Int) = all.copyOfRange(off.toInt(), off.toInt() + n)
        assertEquals("04001234ABCD0000", NupFiles.titleId(::at))
        all[3] = 2
        assertNull(NupFiles.titleId(::at))
        assertEquals("04001234ABCD0000", NupFiles.workId("04001234abcd0000-work"))
        assertNull(NupFiles.workId("04001234ABCD0000"))
    }

    @Test fun readsTheAnswerToItsOwnCommand() {
        val text = """{"last_result":{"id":"t1","ok":false,"pending":false,"message":"This version is not one of this app's versions"}}"""
        assertEquals(false to "This version is not one of this app's versions", PeanutsNative.parseAnswer(text, "t1"))
        assertNull(PeanutsNative.parseAnswer(text, "t2"))
    }
}
