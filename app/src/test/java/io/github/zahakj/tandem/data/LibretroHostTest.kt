package io.github.zahakj.tandem.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibretroHostTest {
    @Test fun aRepositoryIsTheSystemNameWithUnderscores() {
        // Each of these repositories was read on GitHub.
        assertEquals("Sega_-_Master_System_-_Mark_III", LibretroHost.repository("Sega - Master System - Mark III"))
        assertEquals("Sega_-_Mega_Drive_-_Genesis", LibretroHost.repository("Sega - Mega Drive - Genesis"))
        assertEquals("Nintendo_-_Super_Nintendo_Entertainment_System", LibretroHost.repository("Nintendo - Super Nintendo Entertainment System"))
        assertEquals("Nintendo_-_Game_Boy", LibretroHost.repository("Nintendo - Game Boy"))
    }

    @Test fun theSameNameHasAnAddressOnEachHost() {
        val name = "Assault City (Europe, Brazil) (En) (Light Phaser)"
        assertEquals(
            "https://thumbnails.libretro.com/Sega%20-%20Master%20System%20-%20Mark%20III/Named_Boxarts/" +
                "Assault%20City%20%28Europe%2C%20Brazil%29%20%28En%29%20%28Light%20Phaser%29.png",
            LibretroHost.Server.url("Sega - Master System - Mark III", "Named_Boxarts", name),
        )
        assertEquals(
            "https://raw.githubusercontent.com/libretro-thumbnails/Sega_-_Master_System_-_Mark_III/master/Named_Boxarts/" +
                "Assault%20City%20%28Europe%2C%20Brazil%29%20%28En%29%20%28Light%20Phaser%29.png",
            LibretroHost.GitHub.url("Sega - Master System - Mark III", "Named_Boxarts", name),
        )
    }

    @Test fun theTreeAddressAsksForEveryFileOfTheRepository() {
        assertEquals(
            "https://api.github.com/repos/libretro-thumbnails/Nintendo_-_Game_Boy/git/trees/master?recursive=1",
            LibretroHost.treeUrl("Nintendo - Game Boy"),
        )
    }

    @Test fun aTreeAnswerGivesTheNamesOfOneFolderOnly() {
        val json = """{"sha":"x","tree":[
            {"path":"Named_Boxarts","mode":"040000","type":"tree","sha":"a"},
            {"path":"Named_Boxarts/Aerial Assault (USA, Brazil) (En).png","mode":"100644","type":"blob","sha":"b"},
            {"path":"Named_Boxarts/Assault City (Europe, Brazil) (En) (Light Phaser).png","mode":"100644","type":"blob","sha":"c"},
            {"path":"Named_Snaps/Assault City (Europe, Brazil) (En) (Light Phaser).png","mode":"100644","type":"blob","sha":"d"},
            {"path":"Named_Logos/Assault City (USA, Europe, Brazil) (En) (Light Phaser).png","mode":"100644","type":"blob","sha":"e"},
            {"path":"Named_Boxarts/notes.txt","mode":"100644","type":"blob","sha":"f"},
            {"path":"Named_Boxarts/Futebol (1991)(Milmar)(BR)[p].png","mode":"100644","type":"blob","sha":"g"}],"truncated":false}"""
        assertEquals(
            listOf("Aerial Assault (USA, Brazil) (En)", "Assault City (Europe, Brazil) (En) (Light Phaser)", "Futebol (1991)(Milmar)(BR)[p]"),
            LibretroListing.fromGitHubTree(json, "Named_Boxarts"),
        )
        assertEquals(listOf("Assault City (Europe, Brazil) (En) (Light Phaser)"), LibretroListing.fromGitHubTree(json, "Named_Snaps"))
        assertEquals(emptyList<String>(), LibretroListing.fromGitHubTree(json, "Named_Titles"))
    }

    @Test fun oneAnswerGivesEveryFolderInOnePass() {
        val n = 40_000
        val folders = listOf("Named_Boxarts", "Named_Titles", "Named_Snaps", "Named_Logos")
        val json = buildString {
            append("{\"tree\":[")
            for (i in 0 until n) append("{\"path\":\"${folders[i % 4]}/Game $i (USA).png\",\"mode\":\"100644\",\"type\":\"blob\",\"sha\":\"$i\"},")
            append("{\"path\":\"Named_Boxarts/Deep/Down.png\",\"mode\":\"100644\"},{\"path\":\"Named_Boxarts/.png\",\"mode\":\"100644\"},{\"path\":\"Named_Boxarts/Cut off")
        }
        val all = LibretroListing.fromGitHubTree(json, folders.take(3))
        assertEquals(setOf("Named_Boxarts", "Named_Titles", "Named_Snaps"), all.keys)
        for ((i, f) in folders.take(3).withIndex()) assertEquals((i until n step 4).map { "Game $it (USA)" }, all[f])
    }

    @Test fun theServersPageGivesItsNames() {
        val html = """<a href="../">up</a><a href="?C=N">N</a><a href="Alien%203%20%28USA%29.png">x</a><a href="A+B%20%26%20C.png">y</a>"""
        assertEquals(listOf("Alien 3 (USA)", "A+B & C"), LibretroListing.fromServerPage(html))
    }

    @Test fun aPictureMarkedAsAProgramIsListed() {
        val json = """{"tree":[{"path": "Named_Boxarts/Galaga (Midway set 1).png", "mode": "100755", "type": "blob"}]}"""
        assertEquals(listOf("Galaga (Midway set 1)"), LibretroListing.fromGitHubTree(json, "Named_Boxarts"))
    }

    @Test fun aSymbolicLinkIsNotListedBecauseItsAddressAnswersWithTextNotAPicture() {
        // "Pokemon Omega Ruby (USA) (En,Ja,Fr,De,Es,It,Ko) (Rev 2).png" is a link to the file without "(Rev 2)".
        val json = """{"tree":[
            {"path":"Named_Boxarts/Pokemon Omega Ruby (USA) (En,Ja,Fr,De,Es,It,Ko).png","mode":"100644","type":"blob","sha":"a"},
            {"path":"Named_Boxarts/Pokemon Omega Ruby (USA) (En,Ja,Fr,De,Es,It,Ko) (Rev 2).png","mode":"120000","type":"blob","sha":"b"}]}"""
        assertEquals(listOf("Pokemon Omega Ruby (USA) (En,Ja,Fr,De,Es,It,Ko)"), LibretroListing.fromGitHubTree(json, "Named_Boxarts"))
    }

    @Test fun onlyARefusalStopsAskingGitHub() {
        assertTrue(LibretroHost.refused(HttpError(403, "rate limit exceeded")))
        assertTrue(LibretroHost.refused(HttpError(429, "")))
        assertFalse(LibretroHost.refused(HttpError(404, "Not Found")))
        assertFalse(LibretroHost.refused(java.io.IOException("timeout")))
    }

    @Test fun aSavedListingRemembersItsHost() {
        for (host in LibretroHost.entries) {
            val back = LibretroListing.parse(LibretroListing(host, listOf("A (USA)", "B (Japan)")).serialize().lines())
            assertEquals(host, back.host)
            assertEquals(listOf("A (USA)", "B (Japan)"), back.names)
        }
    }

    @Test fun aListingSavedBeforeHostsWereKeptCameFromTheServer() {
        val back = LibretroListing.parse(listOf("A (USA)", "B (Japan)"))
        assertEquals(LibretroHost.Server, back.host)
        assertEquals(listOf("A (USA)", "B (Japan)"), back.names)
    }

    /** GitHub cuts a very long answer short: a folder missing from such a one isn't known to be empty. */
    @Test fun anAnswerCutShortIsKnownAsThat() {
        val f = java.io.File.createTempFile("tree", ".json")
        try {
            f.writeText("""{"tree":[{"path":"Named_Boxarts/A.png"}],"truncated":false}"""); assertTrue(LibretroListing.isWhole(f))
            f.writeText("""{"tree":[{"path":"Named_Boxarts/A.png"}],"truncated": true}"""); assertFalse(LibretroListing.isWhole(f))
            f.writeText(""); assertFalse(LibretroListing.isWhole(f))
        } finally { f.delete() }
    }
}
