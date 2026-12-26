package io.github.zahakj.tandem.savecheck

import android.app.Activity
import android.app.Instrumentation
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import io.github.zahakj.tandem.AcnhSave
import io.github.zahakj.tandem.ArtIndex
import io.github.zahakj.tandem.Emulators
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.LaunchSpec
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.PeanutsNative
import io.github.zahakj.tandem.Platform
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.Platforms
import io.github.zahakj.tandem.Shell
import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.monitor.RootShell
import io.github.zahakj.tandem.remote.Address
import io.github.zahakj.tandem.remote.DavSaves
import io.github.zahakj.tandem.remote.Greeting
import io.github.zahakj.tandem.remote.PcConfig
import io.github.zahakj.tandem.remote.PcStore
import io.github.zahakj.tandem.remote.Wire
import io.github.zahakj.tandem.saves.AccountMap
import io.github.zahakj.tandem.saves.AcnhPortable
import io.github.zahakj.tandem.saves.Device
import io.github.zahakj.tandem.saves.GameSave
import io.github.zahakj.tandem.saves.Outcome
import io.github.zahakj.tandem.saves.PlainStore
import io.github.zahakj.tandem.saves.SaveCard
import io.github.zahakj.tandem.saves.SaveEngine
import io.github.zahakj.tandem.saves.SaveHold
import io.github.zahakj.tandem.saves.SaveLink
import io.github.zahakj.tandem.saves.SavePart
import io.github.zahakj.tandem.saves.SaveState
import io.github.zahakj.tandem.saves.SaveStatus
import io.github.zahakj.tandem.saves.SwitchSaves
import io.github.zahakj.tandem.saves.TurnedOn
import io.github.zahakj.tandem.ui.ConfirmOverlay
import io.github.zahakj.tandem.ui.FocusMemory
import io.github.zahakj.tandem.ui.Nav
import io.github.zahakj.tandem.ui.Palette
import io.github.zahakj.tandem.ui.SaveOverlay
import io.github.zahakj.tandem.ui.SaveUi
import io.github.zahakj.tandem.ui.TandemTheme
import io.github.zahakj.tandem.ui.Themes
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * One step of the save check, started by adb and over when it is done, in a process of its own:
 *
 *   am instrument -w -e step on -e device a -e port 47311 -e pass word <package>/io.github.zahakj.tandem.savecheck.SaveCheck
 *
 * Root is never asked for ([RootShell] says there is none), except with `-e system switch`: a made-up Switch game, whose
 * save is reached as Tandem does it, through the root shell Shizuku starts. That needs Shizuku's own permission for
 * this app (step "allow" asks for it), and [SaveLink.only] lets no path outside this app's folder through to it.
 */
class SaveCheck : Instrumentation() {
    private var args = Bundle()

    override fun onCreate(arguments: Bundle?) {
        super.onCreate(arguments)
        // Before Tandem's own process starts up.
        RootShell.there = { false }; RootShell.ask = { false }
        args = arguments ?: Bundle()
        start()
    }

    override fun onStart() {
        super.onStart()
        val said = try { SaveCheckSteps(targetContext).run(args.keySet().associateWith { args.getString(it).orEmpty() }) } catch (e: Throwable) { "error=${e.javaClass.simpleName}:${e.message}".replace(' ', '_') }
        finish(Activity.RESULT_OK, Bundle().apply { putString("result", said) })
    }
}

/**
 * What can be asked of Tandem's real save sync, about one made-up game on two made-up handhelds ("a" and "b"), each a
 * folder in this app's own storage. Every answer is one line of `key=value`.
 */
class SaveCheckSteps(private val ctx: Context) {
    private val main = Handler(Looper.getMainLooper())
    private fun onMain(f: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) { f(); return }
        val done = CountDownLatch(1); var bad: Throwable? = null
        main.post { try { f() } catch (e: Throwable) { bad = e }; done.countDown() }
        check(done.await(60, TimeUnit.SECONDS)) { "the main thread is stuck" }
        bad?.let { throw it }
    }

    private lateinit var game: Game
    private lateinit var spec: LaunchSpec
    private lateinit var save: File

    fun run(a: Map<String, String>): String {
        val device = a["device"].orEmpty().ifEmpty { "a" }.also { require(it == "a" || it == "b") }
        val storage = File(ctx.getExternalFilesDir(null) ?: error("no storage"), "save-check/$device")
        val switch = a["system"] == "switch"
        val at = if (switch) SWITCH_SAVE else SAVE
        if (a["step"] == "allow") return allow()
        if (a["step"] == "make") return make(File(storage, at), a.getValue("seed").toLong(), a["bytes"]?.toInt() ?: 32_768)
        if (a["step"] == "copy") return copy(storage, a.getValue("at"), a.getValue("title"), a.getValue("account"))
        if (a["step"] == "put") return put(File(storage, "incoming"), File(storage, at), a["at"]?.toLong())
        if (switch && !shizuku()) return "no-shizuku"
        begin(storage, device, a.getValue("port").toInt(), a.getValue("pass"), switch)
        val wait = (a["wait"]?.toLong() ?: 40) * 1000
        val from = System.nanoTime()
        fun ms() = (System.nanoTime() - from) / 1_000_000
        val said = when (a["step"]) {
            "on" -> { val t = on(a["join"] == "yes"); if (t == TurnedOn.Ready) settled(wait); "turned=$t" }
            // The game has just closed.
            "send" -> { onMain { SaveLink.ended(game.key) }; settled(wait); "sent" }
            // The game is about to start, as Launcher does it.
            "play" -> play(a["answer"].orEmpty(), a["times"]?.toInt() ?: 1)
            "ask" -> { ask(wait); "asked" }
            "choose" -> { val s = ask(wait); if (s.status != SaveStatus.NeedsChoice) "nothing-to-choose" else { onMain { SaveLink.choose(game.key, if (a["keep"] == "other") s.others.first().id else null) }; settled(wait, SaveStatus.NeedsChoice); "chose=${a["keep"]}" } }
            "show" -> { ask(wait); show((a["seconds"]?.toLong() ?: 8) * 1000); "shown" }
            "earlier" -> "earlier=${earlier().size}"
            // The player picks an earlier save: "which" is its place in the list, 0 the newest.
            "restore" -> { ask(wait); val id = earlier()[a["which"]?.toInt() ?: 0].id; onMain { SaveLink.restore(game.key, id) }; settled(wait, SaveStatus.UpToDate); "restored" }
            else -> error("no such step")
        }
        val took = ms()
        // What it wrote down is on the storage before the process ends.
        onMain { }; Thread.sleep(400); PcStore.flush()
        val s = SaveLink.state(game.key)
        return "$said status=${s.status} ms=$took save=${sha(save)} at=${save.lastModified() / 1000} now=${System.currentTimeMillis() / 1000} mine=${if (s.mine == null) 0 else 1} others=${s.others.size}"
    }

    /**
     * [answer]: what the player does once asked whether to wait for a newer save ("play", "back"; nobody answers
     * otherwise), a second after the question comes. asked= is when it came, after= how long the game took to start
     * once answered. More [times]: started again at once, first= and again= being how long each took.
     */
    private fun play(answer: String, times: Int): String {
        val from = System.nanoTime(); fun ms(t: Long) = (System.nanoTime() - t) / 1_000_000
        var asked = -1L; var after = -1L; var over = false
        SaveLink.asks = { true }
        val player = Thread {
            while (!over) {
                val h = SaveLink.hold
                if (h != null && asked < 0) {
                    asked = ms(from)
                    if (answer.isNotEmpty()) { Thread.sleep(1_000); after = System.nanoTime(); h.answer(if (answer == "back") SaveHold.Answer.Back else SaveHold.Answer.Play) }
                }
                Thread.sleep(5)
            }
        }.apply { start() }
        val took = ArrayList<Long>(); var starts = true
        for (i in 0 until times) {
            val t = System.nanoTime()
            starts = SaveLink.beforeLaunch(game, spec) == null && SaveLink.fetch(game, spec)
            took += ms(t)
            if (i == 0 && after >= 0) after = ms(after)
        }
        over = true; player.join()
        return "starts=$starts asked=${if (asked < 0) "no" else "$asked"} after=$after first=${took.first()} again=${took.last()}"
    }

    /** Shizuku hands itself to an app that has just started a moment later. */
    private fun shizuku(): Boolean {
        val end = System.nanoTime() + 8_000_000_000
        while (!Shell.ready()) { if (System.nanoTime() > end) return false; Thread.sleep(100) }
        return true
    }

    /** Has Shizuku ask the owner of the handheld whether this app may use it. */
    private fun allow(): String {
        val end = System.nanoTime() + 8_000_000_000
        while (!rikka.shizuku.Shizuku.pingBinder()) { if (System.nanoTime() > end) return "no-shizuku"; Thread.sleep(100) }
        if (Shell.ready()) return "allowed"
        onMain { rikka.shizuku.Shizuku.requestPermission(1) }
        val until = System.nanoTime() + 60_000_000_000
        while (!Shell.ready()) { if (System.nanoTime() > until) return "not-allowed"; Thread.sleep(200) }
        return "allowed"
    }

    private fun begin(storage: File, device: String, port: Int, pass: String, switch: Boolean) {
        // Root has another way to the same folder.
        SaveLink.only = if (switch) File(storage.path.replaceFirst("/storage/emulated/0/", "/data/media/0/")) else storage
        SaveLink.switchSaves = switch
        // Each step is a process of its own; where one process does them all, it starts as fresh.
        SaveLink.pace.forget()
        onMain {
            Store.init(ctx); HomeStore.init(ctx); PcStore.init(ctx); Emulators.refresh(ctx)
            if (switch) {
                val nx = Platforms.all(ctx).first { it.id == "switch" }
                save = File(storage, SWITCH_SAVE)
                val rom = File(storage, "ROMs/switch/$TITLE.nup").apply { parentFile!!.mkdirs(); if (!isFile) writeText("not a game") }
                game = Game(nx, rom, TITLE, null)
                // The real apps' libraries aren't read: this one stands for both.
                PeanutsNative.take(PeanutsNative.PLUS, """{"library":[{"title_id":"$SWITCH_TITLE","name":"$TITLE","state":"ready","game":"${rom.path}"}]}""")
                PeanutsNative.take(PeanutsNative.PKG, """{"library":[]}""")
                spec = nx.playerFor(game)?.takeIf { it.packageName == PeanutsNative.PLUS } ?: error("no Peanuts")
                library(nx, port, pass, device, "switch")
                return@onMain
            }
            val gba = Platforms.all(ctx).first { it.id == "gba" }
            spec = gba.allPlayers.firstOrNull { it.packageName.startsWith("com.retroarch") && "mgba" in it.extras["LIBRETRO"]?.values?.firstOrNull().orEmpty() && Emulators.isInstalled(it.packageName) } ?: error("no RetroArch")
            val only = gba.copy(allPlayers = listOf(spec))
            save = File(storage, SAVE)
            val rom = File(storage, "ROMs/gba/$TITLE.gba").apply { parentFile!!.mkdirs(); if (!isFile) writeText("not a game") }
            game = Game(only, rom, TITLE, null)
            library(only, port, pass, device, "gba")
        }
    }

    private fun library(on: Platform, port: Int, pass: String, device: String, id: String) {
        Libraries.all = listOf(PlatformLibrary(on, listOf(game), ArtIndex(listOf(id), true, emptyList())))
        val at = "127.0.0.1:$port"
        PcStore.update { c -> (if (c.on && c.address == at) c else PcConfig(PcConfig.FOLDER, at, "tandem", "games", name = "Check PC")).copy(savesPort = port, savesPassword = pass, savesDevice = device.repeat(16)) }
        SaveLink.init(ctx)
    }

    private fun on(join: Boolean): TurnedOn {
        var said: TurnedOn? = null; val done = CountDownLatch(1)
        onMain { SaveLink.turnOn(join) { said = it; done.countDown() } }
        done.await(60, TimeUnit.SECONDS)
        return said ?: error("no answer to turning on")
    }

    /** Waits for the run under way: over when it stands still at anything but waiting, or at waiting once it was sent. */
    private fun settled(ms: Long, not: SaveStatus? = null): SaveState {
        val end = System.nanoTime() + ms * 1_000_000; var sent = false
        while (true) {
            val s = SaveLink.state(game.key)
            if (s.status == SaveStatus.Sending) sent = true
            else if (s.status == SaveStatus.Waiting) { if (sent) return s }
            else if (s.status != SaveStatus.NoSave && s.status != SaveStatus.Off && (sent || s.status != not)) return s
            if (System.nanoTime() > end) return s
            Thread.sleep(5)
        }
    }

    /** The question's two sides, read again: a process that has just started knows only that there is one. */
    private fun ask(ms: Long): SaveState {
        onMain { SaveLink.syncNow(game.key) }
        val end = System.nanoTime() + ms * 1_000_000; var sent = false
        while (System.nanoTime() < end) {
            val s = SaveLink.state(game.key)
            if (s.status == SaveStatus.Sending) sent = true
            else if (s.mine != null || s.others.isNotEmpty() || sent) return s
            Thread.sleep(5)
        }
        return SaveLink.state(game.key)
    }

    private fun earlier(): List<SaveCard> {
        var all: List<SaveCard> = emptyList(); val done = CountDownLatch(1)
        onMain { SaveLink.versions(game.key) { all = it; done.countDown() } }
        done.await(30, TimeUnit.SECONDS)
        return all
    }

    /** The question as the player sees it, on the first display. Nothing is pressed. */
    private fun show(ms: Long) {
        onMain {
            SaveUi.desk = SaveLink; SaveUi.open(game)
            ctx.startActivity(Intent(ctx, SaveCheckActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        // As in Tandem, the highlight starts on neither save (here Android gives the first card the focus as the window opens).
        for (i in 0 until 3) { Thread.sleep(500); onMain { FocusMemory.forget(SaveUi.ROUTE); Nav.focusTick++ } }
        Thread.sleep(ms)
        onMain { SaveUi.close(); SaveCheckActivity.shown?.finishAndRemoveTask() }
    }

    private fun make(f: File, seed: Long, bytes: Int): String {
        f.parentFile!!.mkdirs()
        f.writeBytes(ByteArray(bytes).also { java.util.Random(seed).nextBytes(it) })
        return "made save=${sha(f)}"
    }

    /** The file pushed to [from] becomes the save, as if it was last written [at] (seconds; a handheld whose clock is wrong). */
    private fun put(from: File, to: File, at: Long?): String {
        to.parentFile!!.mkdirs()
        from.copyTo(to, overwrite = true); from.delete()
        if (at != null) check(to.setLastModified(at * 1000)) { "the time can't be set" }
        return "put save=${sha(to)} at=${to.lastModified() / 1000}"
    }

    /**
     * Brings the PC's save of a Switch game ([title]) into a folder of this app's own, as a handheld whose emulator has
     * [account] would. Only ever down: with anything else to do, it does nothing and says what it was. The password is
     * read from the file "word", which is gone afterwards.
     */
    private fun copy(storage: File, at: String, title: String, account: String): String {
        val word = File(storage, "word"); val pass = word.readText().trim(); word.delete()
        val wire = Wire(Address.parse(at), Wire.basic(SaveLink.USER, pass), gate = {}, known = Greeting.SHARE)
        try {
            val pc = DavSaves(wire, File(ctx.cacheDir, "copy")); val t = title.lowercase()
            val to = File(storage, "switch/$account/$title").apply { parentFile!!.mkdirs() }
            val parts = listOf(SavePart("save", to.path, true)); val home = File(storage, "switch/$account/home/$t").path
            val game = if (title == AcnhSave.TITLE) GameSave("switch-$t", SwitchSaves.ACNH, parts, home, AcnhPortable.PORTABLE, AccountMap(mapOf("account" to account))) else GameSave("switch-$t", "switch", parts, home)
            val e = SaveEngine(pc, PlainStore(), Device("c".repeat(16), "Check"), SaveEngine.marker(pc) ?: error("no saves folder there"), SwitchSaves.converters())
            val look = e.look(game)
            if (look !is Outcome.Downloaded || to.exists()) return "nothing done, it would be ${look.javaClass.simpleName}".replace(' ', '_')
            val done = e.sync(game)
            return "did=${done.javaClass.simpleName} files=${to.walk().count { it.isFile }}"
        } finally { wire.close() }
    }

    private fun sha(f: File): String {
        if (!f.isFile) return "none"
        val d = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { s -> val b = ByteArray(65_536); while (true) { val n = s.read(b); if (n < 0) break; d.update(b, 0, n) } }
        return d.digest().joinToString("") { "%02x".format(it) }.take(16)
    }

    companion object {
        const val TITLE = "Coral Quest"
        const val SAVE = "RetroArch/saves/mGBA/$TITLE.srm"
        /** No game's. */
        const val SWITCH_TITLE = "0100ABCD12340000"
        const val SWITCH_SAVE = "data/media/0/Android/data/${PeanutsNative.PLUS}/files/saves/$SWITCH_TITLE/main.dat"
    }
}

/** The save pages alone, over nothing. */
class SaveCheckActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        shown = this
        Themes.init(this)
        setContent { TandemTheme { Box(Modifier.fillMaxSize().background(Palette.NightDeep)) { SaveOverlay(); ConfirmOverlay() } } }
    }
    override fun onDestroy() { super.onDestroy(); if (shown === this) shown = null }

    companion object { var shown: SaveCheckActivity? = null; private set }
}
