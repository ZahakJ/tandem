package io.github.zahakj.tandem.ui

import android.content.Context
import android.util.Base64
import io.github.zahakj.tandem.bottom.Background
import io.github.zahakj.tandem.bottom.BottomShare
import io.github.zahakj.tandem.bottom.BottomStore
import io.github.zahakj.tandem.bottom.Kinds
import io.github.zahakj.tandem.bottom.LookRef
import io.github.zahakj.tandem.bottom.Moves
import io.github.zahakj.tandem.bottom.OwnFace
import io.github.zahakj.tandem.bottom.OwnMake
import io.github.zahakj.tandem.bottom.OwnMove
import io.github.zahakj.tandem.bottom.OwnPiece
import io.github.zahakj.tandem.bottom.OwnTheme
import io.github.zahakj.tandem.bottom.Page
import io.github.zahakj.tandem.bottom.Piece
import io.github.zahakj.tandem.bottom.Setup
import io.github.zahakj.tandem.data.BackupCategory
import io.github.zahakj.tandem.data.Backups
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.File

/** Sharing a setup of the bottom screen on a handheld, by adb (StageReceiver, `do` "share"): made-up things only. */
internal object ShareStage {
    fun run(ctx: Context, what: String, gif: String?): String {
        when (what) {
            // A setup with a look, a piece of words, a bar, a picture and a GIF of one's own, put on.
            "shelf" -> {
                val m = OwnMake
                fun o(vararg p: Pair<String, String>) = JsonObject(p.associate { (k, v) -> k to JsonPrimitive(v) })
                BottomPictures.own(ctx, "pkite", false).apply { parentFile!!.mkdirs(); File(StandIn.info(ctx).hero!!).copyTo(this, true) }
                if (gif != null) BottomPictures.own(ctx, "pgif", true).writeBytes(Base64.decode(gif, Base64.DEFAULT))
                BottomStore.keep(m.tidy(m.words(OwnPiece(id = "plaps", name = "Lap counter"), listOf("Lap {trophies}", "{run}")))!!)
                BottomStore.keep(m.tidy(m.face(OwnPiece(id = "pbar"), OwnFace("battery", "bar", 8, "sky")))!!)
                if (gif != null) BottomStore.keep(m.tidy(m.picture(OwnPiece(id = "pfilm", name = "Kites"), "pgif", true))!!)
                BottomStore.keep(OwnTheme(id = "mysunset", name = "Sunset arcade", values = o("base" to "tandem/pastel-night", "background" to "#2B1055", "card" to "#1D1038", "accent" to "#FF5FA2", "corner" to "8"), background = Background("picture", "pkite", 0.4f)))
                BottomStore.keep(Moves.own(OwnMove(id = "hop", name = "Paper fold"), Moves.builtIn.getValue(Moves.CLAMSHELL)))
                val s = Setup(
                    id = "myrace", name = "Race night", look = LookRef("mysunset"), background = Background("gradient", colours = listOf("#2B1055", "#FF7F50"), angle = 90),
                    pages = listOf(Page("p1", "Race", pieces = listOf(
                        // A calm page: one large picture, three small things beside it, the game along the foot.
                        Piece("a", Kinds.PICTURE, 0, 0, 4, 4, dials = o("of" to "pkite")), Piece("b", m.kindId("plaps"), 4, 0, 2, 1), Piece("c", m.kindId("pbar"), 4, 1, 2, 1),
                        Piece("f", Kinds.CLOCK, 4, 2, 2, 2, "hands"), Piece("g", Kinds.TITLE, 0, 4, 6, 1, dials = o("close" to "off")),
                    ))),
                )
                if (!BottomStore.keep(s) || !BottomStore.choose(s.id)) error("not saved")
            }
            // The same setup with five pages, each with a name.
            "five" -> {
                val s = BottomStore.on()
                val first = s.pages!!.first()
                val more = listOf("Map", "Notes for Sunday", "Music", "Last").mapIndexed { i, n -> Page("five$i", n, pieces = listOf(Piece("a$i", Kinds.CLOCK, 0, 0, 3, 3, "hands"), Piece("b$i", Kinds.PLAYTIME, 3, 0, 3, 3, "week"))) }
                if (!BottomStore.keep(s.copy(pages = listOf(first) + more))) error("not saved")
            }
            "open" -> BottomSharing.open(BottomSharing.setup(BottomStore.on()))
            "piece" -> BottomSharing.open(BottomSharing.piece(BottomStore.piece("plaps")!!, BottomStore.on()))
            "move" -> BottomSharing.open(BottomSharing.move(BottomStore.move("hop")!!, BottomStore.on()))
            // A whole backup in the stage's own folder, everything of the player's for the bottom screen lost, and all of it back.
            "backup" -> return Backups.backUp(ctx, Backups.capture(ctx), BackupCategory.entries.toSet(), false).let { "${it.manifest.categories} ${it.manifest.files.size} files, ${it.manifest.pictures} pictures of its own: ${java.io.File(it.dir, io.github.zahakj.tandem.data.BackupFiles.BOTTOM_PICTURES).list()?.sorted()}" }
            "lose" -> { BottomStore.choose(io.github.zahakj.tandem.bottom.BuiltIn.classic.id); BottomStore.all().forEach { BottomStore.remove(it.id) }; BottomStore.pieces().forEach { BottomStore.removePiece(it.id) }; BottomStore.themes().forEach { BottomStore.removeTheme(it.id) }; BottomStore.moves().forEach { BottomStore.removeMove(it.id) }; BottomStore.changed()
                // The pictures too, as on another handheld.
                val gone = java.io.File(ctx.filesDir, io.github.zahakj.tandem.data.BackupFiles.BOTTOM_PICTURES_HOME).listFiles().orEmpty().count { it.delete() }
                return "lost, $gone pictures deleted"
            }
            // An automatic backup as before a big change, and what the store beside the backups holds then.
            "auto" -> return Backups.autoNow(ctx, Backups.capture(ctx), "Stage").let { b ->
                "pictures ${b?.manifest?.pictureNames}, left out ${b?.manifest?.picturesLeftOut}, own folder ${b?.let { java.io.File(it.dir, io.github.zahakj.tandem.data.BackupFiles.BOTTOM_PICTURES).exists() }}, store ${java.io.File(Backups.root, io.github.zahakj.tandem.data.BackupFiles.PICTURE_POOL).list()?.sorted()}, mark ${java.io.File(Backups.root, io.github.zahakj.tandem.data.BackupFiles.NO_MEDIA).isFile}"
            }
            "restore-auto" -> return Backups.list().first { it.manifest.automatic }.let { b ->
                Backups.restore(ctx, b, BackupCategory.entries.toSet()).message() + " | pictures there: " + java.io.File(ctx.filesDir, io.github.zahakj.tandem.data.BackupFiles.BOTTOM_PICTURES_HOME).list()?.sorted()
            }
            "delete-backups" -> return Backups.list().count { io.github.zahakj.tandem.data.BackupFiles.delete(it) }.let { n ->
                "deleted $n, store ${java.io.File(Backups.root, io.github.zahakj.tandem.data.BackupFiles.PICTURE_POOL).list()?.sorted()}"
            }
            "restore" -> return Backups.restore(ctx, Backups.list().first { !it.manifest.automatic }, BackupCategory.entries.toSet()).message() + " | pictures there: " + java.io.File(ctx.filesDir, io.github.zahakj.tandem.data.BackupFiles.BOTTOM_PICTURES_HOME).list()?.sorted()
            "undo" -> { val back = LookShare.undoable; LookShare.undo(ctx); return "undo offered: $back" }
            "count" -> return "setups ${BottomStore.all().count { it.id.startsWith("my") }} pieces ${BottomStore.pieces().size} looks ${BottomStore.themes().size} moves ${BottomStore.moves().size} on ${BottomStore.on().name} files ${File(ctx.filesDir, "bottom").walk().count { it.isFile }}"
            // The newest file cut in half, as a download that stopped; "mend" takes it away again.
            "break" -> {
                val dir = io.github.zahakj.tandem.Library.romsDir.resolve("tandem/looks")
                val f = dir.listFiles().orEmpty().filter { it.name.endsWith(".tandem") && it.name != "Broken.tandem" }.maxByOrNull { it.lastModified() } ?: error("no file")
                dir.resolve("Broken.tandem").apply { writeBytes(f.readBytes().let { it.copyOf(it.size / 2) }); setLastModified(System.currentTimeMillis() + 1000) }
            }
            // As a handheld with one screen has it, and back.
            "one", "two" -> { io.github.zahakj.tandem.data.SystemPrefs.update { it.copy(singleScreen = what == "one") }; io.github.zahakj.tandem.MainActivity.live?.get()?.showDetails() }
            "mend" -> io.github.zahakj.tandem.Library.romsDir.resolve("tandem/looks/Broken.tandem").delete()
            // The newest file Save as a file wrote, looked at as somebody else's.
            "arrive" -> {
                val f = io.github.zahakj.tandem.Library.romsDir.resolve("tandem/looks").listFiles().orEmpty().filter { it.name.endsWith(".tandem") }.maxByOrNull { it.lastModified() } ?: error("no file")
                Nav.go(Route.GetLook)
                // One that can't be opened says so, as it does after From a file.
                val s = runCatching { LookShare.fromUri(ctx, android.net.Uri.fromFile(f)) }.getOrElse {
                    android.os.Handler(ctx.mainLooper).post { Toasts.show(LookShare.message(it)); Sounds.error() }
                    return "refused ${f.name}: ${it.message}"
                }
                android.os.Handler(ctx.mainLooper).post { LookShare.show(s) }
                return "${f.name} ${f.length()} moving ${s.arrival?.content?.pictures?.count { it.value }} holds ${s.arrival?.content?.holds == BottomShare.HOLDS_SETUP}"
            }
            else -> error("share what?")
        }
        return "ok"
    }
}
