package io.github.zahakj.tandem.ui

import android.content.Context
import android.content.Intent
import io.github.zahakj.tandem.bottom.BottomStore
import io.github.zahakj.tandem.bottom.Kinds
import io.github.zahakj.tandem.bottom.Page
import io.github.zahakj.tandem.bottom.Piece
import io.github.zahakj.tandem.bottom.Setup
import io.github.zahakj.tandem.data.MusicStore
import io.github.zahakj.tandem.music.Album
import io.github.zahakj.tandem.music.Deck
import io.github.zahakj.tandem.music.From
import io.github.zahakj.tandem.music.GameMix
import io.github.zahakj.tandem.music.MusicLib
import java.io.File

/** The music app asked over adb: puts on made-up songs from this app's own folder and says what the player does. */
object AlbumTrial {
    private val asked = ArrayList<Float>()
    private var level = 1f

    /** The real player with its own volume at nothing: it works as ever, and nobody hears it. */
    private class Mute(private val real: Deck) : Deck by real { override fun volume(v: Float) = real.volume(0f) }
    private val real = Album.deckOf
    private val really = GameMix.playing

    private fun made(ctx: Context) = ctx.getSystemService(android.app.ActivityManager::class.java).appTasks.any { t -> runCatching { t.taskInfo.topActivity?.className?.endsWith(".MadeUpGame") }.getOrNull() == true }

    fun act(ctx: Context, intent: Intent): String {
        Album.deckOf = { c, own -> Mute(real(c, own)) }
        when (val what = intent.getStringExtra("what")) {
            "read" -> { MusicStore.update { it.copy(folders = listOf(File(ctx.getExternalFilesDir(null), "songs").path)) }; MusicLib.open(ctx) }
            "play" -> { val f = From.Album(MusicLib.shelf.records.first().key); Album.play(ctx, f, From.pieces(f, MusicLib.shelf, emptyList()), intent.getIntExtra("at", 0)) }
            "own" -> Album.play(ctx, From.Own, From.pieces(From.Own, MusicLib.shelf, emptyList()))
            "open" -> MusicUi.open(ctx)
            "next" -> Album.next()
            "toggle" -> Album.playPause()
            "seek" -> Album.seek(intent.getIntExtra("ms", 0).toLong())
            "ingames" -> { MusicStore.update { it.copy(inGames = intent.getBooleanExtra("on", true)) }; Album.settings() }
            "screenoff" -> { MusicStore.update { it.copy(screenOff = intent.getBooleanExtra("on", true)) }; Album.settings() }
            "game" -> Music.gameLaunched()
            "gameover" -> Music.gameClosed()
            "stop" -> Album.stop()
            // What is really held, with everything nobody needs swept out first.
            "held" -> {
                repeat(2) { Runtime.getRuntime().gc(); System.runFinalization(); Thread.sleep(150) }
                val r = Runtime.getRuntime()
                return "route=${Nav.route.key} covers=${WallCovers.held / 1024} home=${(coil.Coil.imageLoader(ctx).memoryCache?.size ?: 0) / 1024} java=${(r.totalMemory() - r.freeMemory()) / 1024} native=${android.os.Debug.getNativeHeapAllocatedSize() / 1024} of=${android.os.Debug.getNativeHeapSize() / 1024} shelf=${MusicLib.shelf.tunes.size}"
            }
            "kinds" -> return kinds()
            // A handheld turned all the way down rests the album; here it plays on, still at nothing ([Mute]).
            "aloud" -> { Album.unheardOf = { false }; Album.listen() }
            "unplug" -> Album.unplugged()
            // The made-up game beside it as one whose sound can be set: this app has no device access, so what would be asked is
            // only written down ([asked]) and nothing on the handheld changes. "refuse": it keeps its own sound.
            "mix" -> {
                GameMix.possible = { true }; GameMix.ask = { _, _, l -> asked += l; level = l }; GameMix.isAt = { level }
                GameMix.playing = { GameMix.Beside("made-up", "org.example.game") }
                GameMix.look(ctx)
            }
            // From here on Tandem itself finds out whether a game runs. Android's own list of tasks answers for the made-up one,
            // which Tandem's list of open games doesn't know: it is there until it really ends.
            "honest" -> {
                GameMix.playing = really; GameMix.open = { made(ctx) }
                GameMix.look(ctx)
                return "made-up game open=${made(ctx)}, asked ${asked.joinToString()} now $level only=${GameMix.only}"
            }
            "there" -> return "made-up game open=${made(ctx)} offered=${GameMix.offered} now $level"
            "mixed" -> return "asked ${asked.joinToString()} now $level only=${GameMix.only} level=${GameMix.level}"
            // A setup with a page for each size of the music piece.
            "pieces" -> {
                fun p(n: Int, x: Int, y: Int, w: Int, h: Int, style: String) = Piece("m$n", Kinds.MUSIC, x, y, w, h, style)
                val pages = listOf(
                    listOf(p(1, 0, 0, 6, 4, "card")), listOf(p(2, 0, 0, 6, 4, "cover")), listOf(p(3, 0, 0, 6, 1, "card"), p(4, 0, 1, 4, 2, "cover"), p(5, 4, 1, 2, 1, "card"), p(6, 0, 3, 3, 1, "open")),
                ).mapIndexed { i, l -> Page("musicpage$i", pieces = l) }
                val s = Setup(id = "musicsizes", name = "Music", pages = pages)
                return "kept ${BottomStore.keep(s)} chosen ${BottomStore.choose(s.id)}"
            }
            // A press on the notification itself: "at" is the place of its button.
            "note" -> {
                val n = ctx.getSystemService(android.app.NotificationManager::class.java).activeNotifications.firstOrNull { it.id == 7312 } ?: return "no notification"
                val i = intent.getIntExtra("at", -1)
                if (i >= 0) n.notification.actions[i].actionIntent.send()
                return "notification '${n.notification.extras.getCharSequence("android.title")}' buttons ${n.notification.actions.joinToString { it.title }} ongoing=${n.isOngoing}"
            }
            "stats" -> Nav.go(Route.Tool("stats"))
            "say", null -> Unit
            else -> error("no such: $what")
        }
        return "album on=${Album.on} playing=${Album.now?.playing} song=${Album.index}:${Album.now?.title} at=${Album.position()} of=${Album.length()} held=${Album.holds()} focus=${Album.focus} shelf=${MusicLib.shelf.tunes.size} menu=${Music.playing}"
    }

    /** This app's largest kinds of memory, in KB. */
    private fun kinds(): String {
        val sum = HashMap<String, Int>(); var name = ""
        File("/proc/self/smaps").forEachLine { l ->
            if (l.startsWith("Pss:")) sum.merge(name, l.filter(Char::isDigit).toInt(), Int::plus)
            else if (l[0].isDigit() || l[0] in 'a'..'f') name = l.split(Regex(" +"), 6).getOrElse(5) { "none" }
        }
        return sum.entries.sortedByDescending { it.value }.take(10).joinToString { "${it.key.substringAfterLast('/')}=${it.value}" }
    }
}
