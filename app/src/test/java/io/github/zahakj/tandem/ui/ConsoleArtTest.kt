package io.github.zahakj.tandem.ui

import io.github.zahakj.tandem.data.FolderStyle
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Every system Tandem knows has drawings of its own (ConsoleArt.kt). */
class ConsoleArtTest {
    private val ids: List<String> by lazy {
        val list = Json.parseToJsonElement(File("src/main/assets/platforms.json").readText()).jsonObject.getValue("platforms").jsonArray
        list.map { it.jsonObject.getValue("id").jsonPrimitive.content }
    }

    @Test fun everySystemHasAMachineAndItsGames() {
        assertTrue(ids.size > 100)
        assertEquals(emptyList<String>(), ids.filterNot { ConsoleArt.has(it, ArtSubject.Machine) })
        assertEquals(emptyList<String>(), ids.filterNot { ConsoleArt.has(it, ArtSubject.Games) })
    }

    /** A hero shows each system in a place chosen for it. */
    @Test fun everySystemHasAPlace() {
        assertEquals(emptyList<String>(), ids.filterNot { it in SceneArt.where })
    }

    @Test fun noTwoSystemsShareADrawing() {
        for (subject in listOf(ArtSubject.Machine, ArtSubject.Games, ArtSubject.Controller)) {
            val twins = ConsoleArt.ids.filter { ConsoleArt.has(it, subject) }.groupBy { ConsoleArt.of(it, subject)!!.signature }.values.filter { it.size > 1 }
            assertEquals("$subject", emptyList<List<String>>(), twins)
        }
    }

    @Test fun aSystemWithoutThatDrawingShowsItsMachine() {
        val id = ConsoleArt.ids.first { !ConsoleArt.has(it, ArtSubject.Controller) }
        assertEquals(ConsoleArt.of(id)!!.signature, ConsoleArt.of(id, ArtSubject.Controller)!!.signature)
        assertNull(ConsoleArt.of("a system of my own"))
        assertNull(ConsoleArt.of("nes", ArtSubject.Simple))
        assertNotNull(ConsoleArt.of("NES"))
    }

    @Test fun aSystemsOwnChoiceComesFirst() {
        assertEquals(ArtSubject.Machine, ArtSubjects.of("nes", FolderStyle.DEFAULT, null))
        assertEquals(ArtSubject.Games, ArtSubjects.of("nes", FolderStyle.DEFAULT, "games"))
        assertEquals(ArtSubject.Controller, ArtSubjects.of("nes", FolderStyle(subject = "controller"), "games"))
        assertEquals(ArtSubject.Games, ArtSubjects.of("nes", FolderStyle(subject = "from the future"), "games"))
    }

    /** A setup from before the drawings keeps its letters; one system told what to show wears its drawing. */
    @Test fun lettersStayUntilChanged() {
        val c = SystemColors.of("nes")
        assertEquals(TileArt.Monogram("NES", c), plainSystemArt("nes", "NES", c, null, null, null, FolderStyle.DEFAULT))
        assertEquals(TileArt.Machine("NES", "nes", c), plainSystemArt("nes", "NES", c, null, "named", null, FolderStyle.DEFAULT))
        assertEquals(TileArt.Machine(null, "nes", c, ArtSubject.Games), plainSystemArt("nes", "NES", c, null, "machine", "games", FolderStyle.DEFAULT))
        assertEquals(TileArt.Machine("NES", "nes", c, ArtSubject.Controller), plainSystemArt("nes", "NES", c, null, null, null, FolderStyle(subject = "controller")))
        assertEquals(TileArt.Drawn("NES", "nes", ArtSubject.Machine), plainSystemArt("nes", "NES", c, "neon", "named", null, FolderStyle.DEFAULT))
    }
}
