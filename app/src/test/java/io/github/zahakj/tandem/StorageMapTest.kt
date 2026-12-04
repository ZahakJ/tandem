package io.github.zahakj.tandem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** System › Storage's pure half (StorageMap.kt): categories, adding up, sorting, reading the shell, delete rules. */
class StorageMapTest {
    private val rules = StorageRules.build(
        roots = listOf("ROMs", "Games/More"),
        systemFolders = mapOf("ROMs/snes" to "snes", "ROMs/windows" to "windows", "Games/More/ps2" to "ps2"),
        media = listOf("ROMs/downloaded_media"),
        tandem = listOf("ROMs/tandem", "Android/data/io.github.zahakj.tandem"),
        topFolders = listOf("ROMs", "RetroArch", "DCIM", "PSP", "Download"),
    )

    @Test fun foldersFallInTheirCategory() {
        assertEquals(StorageKind.Games, rules.kindOf("ROMs/snes/Mario.sfc"))
        assertEquals(StorageKind.Games, rules.kindOf("roms/SNES/sub/x.sfc"))
        assertEquals(StorageKind.Games, rules.kindOf("ROMs/loose.iso"))
        assertEquals(StorageKind.Games, rules.kindOf("Games/More/ps2/game.iso"))
        assertEquals(StorageKind.Pc, rules.kindOf("ROMs/windows/Hades/Hades.exe"))
        assertEquals(StorageKind.Media, rules.kindOf("ROMs/downloaded_media/snes/covers/a.png"))
        assertEquals(StorageKind.Tandem, rules.kindOf("ROMs/tandem/backup/x.json"))
        assertEquals(StorageKind.Emulators, rules.kindOf("RetroArch/saves/a.srm"))
        assertEquals(StorageKind.Emulators, rules.kindOf("PSP/SAVEDATA/x"))
        assertEquals(StorageKind.Apps, rules.kindOf("Android/data/com.foo/files/x"))
        assertEquals(StorageKind.Other, rules.kindOf("DCIM/Camera/a.jpg"))
        assertEquals(StorageKind.Other, rules.kindOf("Games/notes.txt"))
        assertNull(rules.ruleAt("ROMs/snes/sub"))
        assertEquals(StorageKind.Pc, rules.ruleAt("ROMs/windows"))
    }

    @Test fun tallyAndSplitNeverClaimMoreThanUsed() {
        val t = SizeTally()
        t.add(StorageKind.Games, 600); t.add(StorageKind.Media, 100); t.add(StorageKind.Games, -5)
        assertEquals(700, t.total)
        val split = SizeTally.split(t.toMap(), used = 1000)
        assertEquals(600L, split[StorageKind.Games])
        assertEquals(300L, split[StorageKind.Other])
        assertEquals(1000L, split.values.sum())
        // Measured more than is used (sizes from different moments): scaled down, Other none.
        val over = SizeTally.split(mapOf(StorageKind.Games to 1500L, StorageKind.Apps to 500L), used = 1000)
        assertEquals(750L, over[StorageKind.Games])
        assertEquals(250L, over[StorageKind.Apps])
        assertEquals(0L, over[StorageKind.Other])
        assertEquals(0L, SizeTally.split(emptyMap(), 0).values.sum())
    }

    @Test fun largestFilesKeepsTheTop() {
        val l = LargestFiles(3)
        for ((i, n) in listOf(5L, 50L, 1L, 30L, 40L, 2L).withIndex()) l.offer("f$i", n, 0)
        assertEquals(listOf(50L, 40L, 30L), l.result().map { it.bytes })
        assertEquals(30L, l.floor)
    }

    private fun e(name: String, dir: Boolean, bytes: Long?, modified: Long = 0) = FileEntry(name, name, dir, bytes, modified)

    @Test fun sortsFoldersFirst() {
        val list = listOf(e("b.iso", false, 10, 3), e("Zelda", true, 5, 1), e("a.iso", false, 30, 2), e("Alpha", true, null, 9), e("mid", true, 50, 5))
        assertEquals(listOf("mid", "Zelda", "Alpha", "a.iso", "b.iso"), FileOrder.sort(list, FileSort.Size).map { it.name })
        assertEquals(listOf("Alpha", "mid", "Zelda", "a.iso", "b.iso"), FileOrder.sort(list, FileSort.Name).map { it.name })
        assertEquals(listOf("Alpha", "mid", "Zelda", "b.iso", "a.iso"), FileOrder.sort(list, FileSort.Date).map { it.name })
        assertEquals(FileSort.Name, FileOrder.next(FileSort.Size))
        assertEquals(FileSort.Size, FileOrder.next(FileSort.Date))
    }

    @Test fun readsShellOutput() {
        val du = StorageText.parseDu("1024\tdata\n20\tobb\nbad line\n")
        assertEquals(1024L * 1024, du["data"])
        assertEquals(20L * 1024, du["obb"])
        val caches = StorageText.parseCaches(
            "2048 1700000000 /storage/emulated/0/Android/data/dev.eden.eden_emulator/files/shader\n" +
                "0 1700000000 /storage/emulated/0/Android/data/x/cache\n" +
                "4096 1600000000 /storage/emulated/0/Android/data/org.dolphinemu.dolphinemu/files/Cache\n",
        )
        assertEquals(2, caches.size)
        assertEquals("org.dolphinemu.dolphinemu", caches.first().pkg)
        assertEquals(1_600_000_000_000L, caches.first().modified)
        val disk = StorageText.parseDiskStats(
            "App Size: 100\nPackage Names: [\"com.a\",\"com.b\"]\nApp Sizes: [10,20]\nApp Data Sizes: [1,2]\nCache Sizes: [5,0]\nOther: x\n",
        )
        assertEquals(mapOf("com.a" to 16L, "com.b" to 22L), disk)
        assertTrue(StorageText.parseDiskStats("Data-Free: 1K").isEmpty())
    }

    @Test fun cachesByName() {
        assertTrue(StorageText.isCacheDir("dev.eden.eden_emulator", "shader"))
        assertTrue(StorageText.isCacheDir("org.dolphinemu.dolphinemu", "Cache"))
        assertTrue(StorageText.isCacheDir("x", "pipeline_cache"))
        assertTrue(StorageText.isCacheDir("x", "caches"))
        // RetroArch's shaders are presets, not a cache.
        assertFalse(StorageText.isCacheDir("com.retroarch.aarch64", "shaders"))
        assertTrue(StorageText.isCacheDir("com.retroarch.aarch64", "cache"))
        assertFalse(StorageText.isCacheDir("x", "saves"))
        val now = 100L * 86_400_000L
        assertTrue(CacheDir("p", 1, now - 31L * 86_400_000L).old(now))
        assertFalse(CacheDir("p", 1, now - 2L * 86_400_000L).old(now))
        assertFalse(CacheDir("p", 1, 0).old(now))
    }

    private val del = DeleteRules(libraryRoots = listOf("ROMs", "Games/More"), tandem = listOf("ROMs/tandem", "Android/data/io.github.zahakj.tandem"))

    @Test fun deleteRulesProtectWhatMatters() {
        fun refused(rel: String?, dir: Boolean = true) = (del.check(rel, dir) as? DeleteVerdict.Refuse)?.why
        assertEquals(DeleteVerdict.Why.Outside, refused(null))
        assertEquals(DeleteVerdict.Why.Outside, refused("../data/x"))
        assertEquals(DeleteVerdict.Why.Outside, refused("ROMs/../../etc"))
        assertEquals(DeleteVerdict.Why.StorageRoot, refused(""))
        assertEquals(DeleteVerdict.Why.LibraryRoot, refused("ROMs"))
        assertEquals(DeleteVerdict.Why.LibraryRoot, refused("roms/"))
        assertEquals(DeleteVerdict.Why.LibraryRoot, refused("Games/More"))
        assertEquals(DeleteVerdict.Why.HoldsLibrary, refused("Games"))
        assertEquals(DeleteVerdict.Why.Tandem, refused("ROMs/tandem"))
        assertEquals(DeleteVerdict.Why.Tandem, refused("ROMs/tandem/backup/2026", dir = true))
        assertEquals(DeleteVerdict.Why.Tandem, refused("Android/data/io.github.zahakj.tandem/cache"))
        assertEquals(DeleteVerdict.Why.SystemFolder, refused("DCIM"))
        assertEquals(DeleteVerdict.Why.SystemFolder, refused("Download"))
        assertEquals(DeleteVerdict.Why.AndroidFolder, refused("Android"))
        assertEquals(DeleteVerdict.Why.AndroidFolder, refused("Android/data/com.foo"))
        assertEquals(DeleteVerdict.Why.AndroidFolder, refused("Android/data/com.foo/files/saves"))
        assertEquals(DeleteVerdict.Why.AndroidFolder, refused("Android/obb/com.foo/cache"))
    }

    @Test fun deleteRulesAllowWithWarnings() {
        assertEquals(DeleteVerdict.Ok, del.check("ROMs/snes/Mario.sfc", false))
        assertEquals(DeleteVerdict.Ok, del.check("DCIM/Camera", true))
        assertEquals(DeleteVerdict.Ok, del.check("Download/big.zip", false))
        assertEquals(DeleteVerdict.Warn(DeleteVerdict.Why.HoldsGames), del.check("ROMs/snes", true, holdsGames = true))
        assertEquals(DeleteVerdict.Warn(DeleteVerdict.Why.AppCache), del.check("Android/data/dev.eden.eden_emulator/files/shader", true))
        assertEquals(DeleteVerdict.Warn(DeleteVerdict.Why.AppCache), del.check("Android/data/org.dolphinemu.dolphinemu/files/Cache", true))
        assertEquals(DeleteVerdict.Refuse(DeleteVerdict.Why.AndroidFolder), del.check("Android/data/com.retroarch/files/shaders", true))
    }

    @Test fun everyRowHasActions() {
        val a = StorageActions.Act.entries
        val (open, folder, files, delete, sort, rescan) = listOf(a[0], a[1], a[2], a[3], a[4], a[5])
        // A Vita installer in Download, listed in its folder: delete it, sort, measure again.
        assertEquals(listOf(delete, sort, rescan), StorageActions.of(false, "Download/Persona 4 Golden.pkg", false, false, true, "ROMs"))
        // The same file among the largest: show where it is too.
        assertEquals(listOf(folder, delete, rescan), StorageActions.of(false, "Download/Persona 4 Golden.pkg", false, false, false, "ROMs"))
        // A big file inside ROMs: Files can show it as well.
        assertEquals(listOf(folder, files, delete, rescan), StorageActions.of(false, "ROMs/psvita/Gravity Rush.vpk", false, false, false, "ROMs"))
        // A folder in a listing.
        assertEquals(listOf(open, files, delete, sort, rescan), StorageActions.of(true, "ROMs/psvita", true, false, true, "roms"))
        // A shader cache: delete (with its warning) and measure again; Files can't reach app data.
        assertEquals(listOf(delete, rescan), StorageActions.of(false, "Android/data/x/files/shader", true, true, false, "ROMs"))
        // Places that aren't one folder (Largest files, Tandem's cache) and the ROMs place itself.
        assertEquals(listOf(open, rescan), StorageActions.of(true, null, false, false, false, "ROMs"))
        assertEquals(listOf(open, delete, rescan), StorageActions.of(true, "ROMs", true, false, false, "ROMs"))
        // Never empty: Y always has something to highlight.
        for (opens in listOf(true, false)) for (rel in listOf(null, "", "a", "a/b")) for (dir in listOf(true, false)) for (cache in listOf(true, false)) for (inFolder in listOf(true, false)) {
            assertTrue(StorageActions.of(opens, rel, dir, cache, inFolder, null).isNotEmpty())
        }
    }

    private operator fun <T> List<T>.component6() = this[5]
}
