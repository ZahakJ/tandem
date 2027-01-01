package io.github.zahakj.tandem.ui

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.zahakj.tandem.BuildConfig
import io.github.zahakj.tandem.NetGate
import io.github.zahakj.tandem.PrivateMode
import io.github.zahakj.tandem.PrivateOffline
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.remote.Address
import io.github.zahakj.tandem.remote.HomeWifi
import io.github.zahakj.tandem.remote.PcConfig
import io.github.zahakj.tandem.remote.PcFinder
import io.github.zahakj.tandem.remote.PcGames
import io.github.zahakj.tandem.remote.PcStore
import io.github.zahakj.tandem.remote.RommSource
import io.github.zahakj.tandem.remote.SourceError
import io.github.zahakj.tandem.remote.Wire
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.security.SecureRandom

/**
 * Connecting a PC, one thing at a time, as a console sets itself up (its pages: ShopConnectPages.kt). A folder: the
 * program that shares it, a folder for each system, the one command with a password Tandem made for this alone, and then
 * Tandem finds the PC ([PcFinder]) or takes its address. RomM: its address, then a code to approve on its own page, or
 * a code or key from it. Nothing is sent to the PC before the person picked it or typed it, no password or key goes out
 * unencrypted before the one warning, and nothing is stored before the PC has answered. What goes wrong says what
 * happened, with a button for what helps.
 */
object ShopConnect {
    const val ROUTE = "shopconnect"
    const val PORT = 8080
    /** Where the keyboard opens for an address: what follows "192.168.1." is most often a number that begins with it. */
    private const val FIRST_DIGIT = "1"
    /** An answer quicker than this turns no page while it is asked for. */
    private const val SLOW_MS = 450L

    enum class Page(/** Its place among the steps of its way, from 1; 0 for a page beside them. */ val step: Int = 0) {
        Kind, Program(1), Folders(2), Command(3), Names, Find(4), Romm(1), Other, Code(2), Asking, Blocked, Trouble, Done,
    }

    /** What went wrong, and the button that helps: its words and what it does. */
    class Problem(val title: String, val detail: String, val fix: String, val run: () -> Unit)

    enum class Looking { No, Yes, Over, NoWifi, Private }

    /** The page on show; null while the popup is closed. */
    var page by mutableStateOf<Page?>(null)
        private set
    /** The way the last page turned: 1 on, -1 back. */
    var side = 1
        private set
    /** "folder" or "romm" ([PcConfig.kind]). */
    var kind by mutableStateOf(PcConfig.FOLDER)
        private set
    var address by mutableStateOf("")
        private set
    var user by mutableStateOf("")
        private set
    var password by mutableStateOf("")
        private set
    /** The port the command shares on, and the only one the search asks. */
    var port by mutableStateOf(PORT)
        private set
    var problem by mutableStateOf<Problem?>(null)
        private set
    /** The page to open, the same with the code filled in, and the code. */
    var code by mutableStateOf<Triple<String, String, String>?>(null)
        private set
    var looking by mutableStateOf(Looking.No)
        private set
    /** The PCs that share a folder, by their address. */
    var found by mutableStateOf<List<String>>(emptyList())
        private set

    private var pin = ""
    private var agreed: Address? = null
    /** Where a failure or a wait goes back to. */
    private var from = Page.Kind
    private var last: (suspend () -> Unit)? = null
    /** Asked on the way out of an empty list of games: the folders are explained once more, and then looked at again. */
    val again: Boolean get() = page == Page.Folders && PcGames.on
    /** Steps made obsolete by closing the popup or starting again stop at their next look at it. */
    @Volatile private var round = 0
    @Volatile private var busy = false
    private var kept: Selection.Kept? = null

    /** The two ways, to choose from. */
    fun open() { reset(); password = made(); show(Page.Kind) }

    /** Connecting the PC once more, with the command it had: it moved, or it refuses the password it is given. */
    fun reopen() {
        val c = PcStore.config
        if (!c.on) { open(); return }
        reset()
        kind = c.kind; address = c.address; pin = c.pin
        user = c.user.ifEmpty { user }; password = c.password.ifEmpty(::made)
        runCatching { Address.parse(c.address) }.getOrNull()?.let { if (it.port != 80 && it.port != 443) port = it.port }
        show(if (c.romm) Page.Romm else Page.Command)
    }

    private fun reset() {
        round++; busy = false
        if (page == null) kept = Selection.keep()
        kind = PcConfig.FOLDER; address = ""; user = "tandem"; password = ""; port = PORT; problem = null; code = null; pin = ""; agreed = null; last = null; from = Page.Kind; found = emptyList()
    }

    fun close() {
        if (page == null) return
        stop(); round++; busy = false
        page = null; password = ""; code = null; last = null
        kept?.let(Selection::restore); kept = null
        Nav.focusTick++
    }

    private fun show(p: Page, back: Boolean = false) {
        if (p != Page.Find) stop()
        side = if (back) -1 else 1
        // Each page opens on its own button, and going back finds the one left.
        if (!back) FocusMemory.forget(route(p))
        page = p
        Nav.focusTick++
    }

    fun route(p: Page): String = "$ROUTE:${p.name}"

    fun choose(k: String) { kind = k; show(if (k == PcConfig.ROMM) Page.Romm else Page.Program) }

    fun next() {
        when (page) {
            Page.Program -> show(Page.Folders)
            Page.Folders -> if (again) { PcGames.look(force = true); show(Page.Done) } else show(Page.Command)
            Page.Command -> show(Page.Find)
            else -> Unit
        }
    }
    fun names() = show(Page.Names)
    fun folders() = show(Page.Folders)
    fun other() = show(Page.Other)
    fun command() = show(Page.Command, back = true)
    /** The PC isn't among those found: its firewall is the likely reason. */
    fun missing() { from = Page.Find; last = null; show(Page.Blocked) }

    /** The step before; the first one closes. */
    fun back() {
        round++; busy = false
        when (page) {
            null -> Unit
            Page.Kind, Page.Done -> close()
            Page.Program, Page.Romm -> if (PcGames.on) close() else show(Page.Kind, back = true)
            Page.Folders -> show(if (again) Page.Done else Page.Program, back = true)
            Page.Command -> show(Page.Folders.takeIf { !PcGames.on } ?: run { close(); return }, back = true)
            Page.Names, Page.Find -> show(Page.Command, back = true)
            Page.Other, Page.Code -> { code = null; show(Page.Romm, back = true) }
            Page.Asking, Page.Blocked, Page.Trouble -> show(from, back = true)
        }
    }

    // --- The command --------------------------------------------------------------------------------------------------

    /** Easy to copy by eye: no letter that looks like another. 12 of 31 signs is 59 bits. */
    internal fun made(): String { val r = SecureRandom(); val a = "abcdefghjkmnpqrstuvwxyz23456789"; return (1..12).map { a[r.nextInt(a.length)] }.chunked(4).joinToString("-") { it.joinToString("") } }

    /** The one command that shares a folder: what comes before the folder's place, and after. What the person typed is quoted, so a shell takes it as it is. */
    fun words(): Pair<String, String> = "rclone serve webdav" to "--read-only --dir-cache-time 10s --addr :$port --user ${quoted(user)} --pass ${quoted(password)}"

    private fun quoted(s: String): String = if (s.isNotEmpty() && s.all { it.isLetterOrDigit() || it in "-_." }) s else "'" + s.replace("'", "'\\''") + "'"

    fun typeUser() = TextEntry.ask({ Tx.s(R.string.shop_connect_name) }, user) { t -> t.trim().let { if (it.isNotEmpty() && ':' !in it) user = it }; Nav.focusTick++ }
    fun typePassword() = TextEntry.ask({ Tx.s(R.string.shop_connect_password) }, password) { if (it.isNotEmpty()) password = it; Nav.focusTick++ }
    fun typePort() = TextEntry.ask({ Tx.s(R.string.shop_guide_port) }, port.toString(), start = FIRST_DIGIT) { t -> t.trim().toIntOrNull()?.takeIf { it in 1024..65535 }?.let { port = it } ?: Sounds.error(); Nav.focusTick++ }

    // --- Finding the PC -----------------------------------------------------------------------------------------------

    private var finder: PcFinder? = null
    private val main by lazy { Handler(Looper.getMainLooper()) }
    /** The Wi-Fi to look on; a test has one of its own. */
    internal var wifi: (Context) -> HomeWifi? = HomeWifi::of

    /** Looks for the PC for as long as the page is open and Tandem in front ([stop]). */
    fun look(ctx: Context) {
        stop()
        if (page != Page.Find) return
        if (NetGate.closed) { looking = Looking.Private; return }
        val w = wifi(ctx) ?: run { 
            // Turning Wi-Fi on is the way on, unless the highlight was moved meanwhile.
            if (looking != Looking.NoWifi) {
                val at = route(Page.Find)
                if (FocusMemory.get(at).let { it == null || it == "type" }) FocusMemory.remember(at, "wifi")
                looking = Looking.NoWifi; Nav.focusTick++
            }
            return
        }
        looking = Looking.Yes
        found = emptyList()
        lateinit var mine: PcFinder
        mine = PcFinder(
            w, port,
            found = { host -> main.post { if (finder === mine && host !in found) met(host) } },
            over = { main.post { if (finder === mine) { finder = null; looking = Looking.Over; if (found.isEmpty()) Nav.focusTick++ } } },
        )
        finder = mine
        mine.start()
    }

    fun stop() { finder?.close(); finder = null; if (looking == Looking.Yes) looking = Looking.No }

    private fun met(host: String) {
        found = found + host
        // The highlight waits on the first PC, unless it was moved meanwhile.
        val at = route(Page.Find)
        if (found.size == 1 && FocusMemory.get(at).let { it == null || it == "type" }) FocusMemory.remember(at, "pc:$host")
        Sounds.found()
        Nav.focusTick++
    }

    fun pick(host: String) { address = "$host:$port"; pin = ""; begin { finish("") } }

    /** The start of this device's own address at home ("192.168.1."), which is the PC's too: only its last number is left to type. */
    private fun homeStart(): String = runCatching {
        java.net.NetworkInterface.getNetworkInterfaces().asSequence().filter { it.isUp && !it.isLoopback && it.name.startsWith("wlan") }
            .flatMap { it.interfaceAddresses.asSequence() }.firstOrNull { it.address is java.net.Inet4Address && it.address.isSiteLocalAddress && it.networkPrefixLength == 24.toShort() }
            ?.address?.hostAddress?.substringBeforeLast('.')?.plus(".")
    }.getOrNull().orEmpty()

    /** This home's network as a firewall wants it. */
    fun network(): String = homeStart().ifEmpty { "192.168.1." } + "0/24"

    /** The port a firewall has to let in. */
    fun blockedPort(): Int = if (address.isEmpty()) port else runCatching { Address.parse(address).port }.getOrDefault(port)

    /** A folder's address without a port has the command's own. */
    private fun withPort(t: String): String = if (kind == PcConfig.FOLDER && t.isNotEmpty() && "//" !in t && t.none { it == ':' || it == '/' }) "$t:$port" else t

    fun typeAddress() = TextEntry.ask(
        { Tx.s(R.string.shop_connect_address) }, address.ifEmpty(::homeStart), note = { Tx.s(R.string.shop_connect_address_note) }, start = FIRST_DIGIT,
    ) { t ->
        val typed = withPort(t.trim().takeIf { it != homeStart() }.orEmpty())
        if (typed != address) pin = ""
        address = typed
        if (typed.isNotEmpty()) connect() else Nav.focusTick++
    }

    // --- Asking the PC ------------------------------------------------------------------------------------------------

    fun connect() { if (address.isEmpty()) typeAddress() else begin { if (kind == PcConfig.ROMM) pair() else finish("") } }

    fun typeCode() = needsAddress { TextEntry.ask({ Tx.s(R.string.shop_connect_type_code) }, note = { Tx.s(R.string.shop_connect_type_code_note) }) { t -> if (t.isNotBlank()) begin { finish(RommSource.exchange(wire(null), t)) } } }
    fun typeKey() = needsAddress { TextEntry.ask({ Tx.s(R.string.shop_connect_paste_key) }, secret = true, note = { Tx.s(R.string.shop_connect_type_code_note) }) { t ->
        t.trim().let { k -> if (k.isEmpty()) return@let; if (RommSource.keyLike(k)) begin { finish(k) } else { from = page ?: Page.Other; fail(SourceError(SourceError.Kind.Denied)) } }
    } }
    /** A code or key is for a RomM Tandem knows the address of. */
    private fun needsAddress(then: () -> Unit) {
        if (address.isNotEmpty()) { then(); return }
        TextEntry.ask({ Tx.s(R.string.shop_connect_address) }, homeStart(), note = { Tx.s(R.string.shop_connect_address_note) }, start = FIRST_DIGIT) { t -> address = t.trim().takeIf { it != homeStart() }.orEmpty(); if (address.isNotEmpty()) then() }
    }

    /** Once more, what failed; when nothing had been tried yet, looking for the PC. */
    fun retry() { last?.let(::begin) ?: show(from, back = true) }

    private fun wire(auth: String?): Wire = Wire(Address.parse(address), auth, pin.ifEmpty { null })

    /** Checks the address, gives the one warning when it isn't encrypted, then runs [work] off the main thread. */
    private fun begin(work: suspend () -> Unit) {
        if (busy) return
        last = work
        page?.let { if (it != Page.Asking && it != Page.Blocked && it != Page.Trouble) from = it }
        val a = try { Address.parse(address) } catch (e: SourceError) { fail(e); return }
        if (!a.secure && agreed != a) {
            val romm = kind == PcConfig.ROMM
            Confirm.ask(
                { Tx.s(if (romm) R.string.shop_connect_http_key_title else R.string.shop_connect_http_title) }, { Tx.s(if (romm) R.string.shop_connect_http_key else R.string.shop_connect_http) },
                { Tx.s(R.string.shop_connect_anyway) },
            ) { agreed = a; begin(work) }
            return
        }
        stop()
        val mine = ++round
        busy = true
        GlobalScope.launch(Dispatchers.Main) { delay(SLOW_MS); if (mine == round && busy) show(Page.Asking) }
        GlobalScope.launch(Dispatchers.Main) {
            var why: Throwable? = null
            withContext(Dispatchers.IO) { try { work() } catch (e: Exception) { why = e } }
            if (mine != round) return@launch
            busy = false
            when (val e = why) {
                null -> Unit
                is PrivateOffline -> fail(Problem(Tx.s(R.string.shop_private_title), Tx.s(R.string.shop_private_detail), Tx.s(R.string.shop_fix_private)) { PrivateMode.turnOff() })
                is RommSource.Companion.PairingOver -> fail(Problem(Tx.s(if (e.refused) R.string.shop_guide_refused_title else R.string.shop_guide_expired_title), Tx.s(R.string.shop_guide_code_again), Tx.s(R.string.shop_guide_new_code), ::connect))
                is SourceError -> if (e.kind == SourceError.Kind.NewCertificate && e.detail != null) trust(e.detail, work) else fail(e)
                else -> fail(SourceError(SourceError.Kind.Server))
            }
        }
    }

    /** A certificate no authority vouches for: accepted only by its code, and from then on only this one. */
    private fun trust(print: String, work: suspend () -> Unit) {
        if (page == Page.Asking) show(from, back = true)
        val groups = print.filter { it.isLetterOrDigit() }.uppercase().chunked(4).chunked(8).joinToString("\n") { it.joinToString(" ") }
        Confirm.ask({ Tx.s(R.string.shop_connect_cert_title) }, { Tx.s(R.string.shop_connect_cert, groups) }, { Tx.s(R.string.shop_connect_accept) }) { pin = print; begin(work) }
    }

    private fun fail(e: SourceError) {
        val romm = kind == PcConfig.ROMM
        // Only here is the firewall worth naming: one that let Tandem connect once isn't why the PC is away later.
        if (e.silent && runCatching { !Address.parse(address).secure }.getOrDefault(false)) { Sounds.error(); show(Page.Blocked); return }
        val said = ShopWords.error(e, kind)
        val again = Tx.s(R.string.shop_try_again) to ::retry
        val type = Tx.s(R.string.shop_guide_type_again) to ::typeAddress
        val see = Tx.s(R.string.shop_guide_see_command) to ::command
        val anew = Tx.s(R.string.shop_guide_new_code) to ::connect
        val (title, detail, fix) = when (e.kind) {
            SourceError.Kind.Unreachable -> if (romm) Triple(R.string.shop_guide_away_title, Tx.s(R.string.shop_guide_away_romm), type) else Triple(R.string.shop_guide_away_title, Tx.s(R.string.shop_guide_away), see)
            SourceError.Kind.BadAddress -> Triple(R.string.shop_guide_address_title, Tx.s(R.string.shop_guide_address), type)
            SourceError.Kind.NotPrivate, SourceError.Kind.Moved -> Triple(R.string.shop_guide_other_title, said, type)
            SourceError.Kind.Denied -> if (romm) Triple(R.string.shop_guide_refused_title, said, anew) else Triple(R.string.shop_guide_denied_title, Tx.s(R.string.shop_guide_denied), see)
            SourceError.Kind.Scope -> if (romm) Triple(R.string.shop_guide_refused_title, said, anew) else Triple(R.string.shop_guide_denied_title, Tx.s(R.string.shop_guide_denied), see)
            SourceError.Kind.NotIt, SourceError.Kind.Gone -> if (romm) Triple(R.string.shop_guide_not_romm_title, Tx.s(R.string.shop_guide_not_romm), type) else Triple(R.string.shop_guide_not_folder_title, Tx.s(R.string.shop_guide_not_folder), see)
            else -> Triple(R.string.shop_guide_other_title, said, again)
        }
        fail(Problem(Tx.s(title), detail, fix.first) { fix.second() })
    }
    private fun fail(p: Problem) { Sounds.error(); code = null; problem = p; show(Page.Trouble) }

    /** Asks RomM for a code and waits for it to be approved there; one too old for that is given a code or key instead. */
    private suspend fun pair() {
        val mine = round
        val w = wire(null)
        try {
            RommSource.version(w)
            val id = java.util.UUID.randomUUID().toString()
            val p = RommSource.startPairing(w, id, "Tandem " + android.os.Build.MODEL.take(40), BuildConfig.VERSION_NAME)
            if (p == null) { withContext(Dispatchers.Main) { if (mine == round) { busy = false; show(Page.Other); typeCode() } }; return }
            withContext(Dispatchers.Main) { if (mine == round) { busy = false; code = Triple(w.address.text + p.path, w.address.text + p.full, p.code); from = Page.Romm; show(Page.Code) } }
            while (mine == round) {
                if (System.currentTimeMillis() > p.untilMs) throw RommSource.Companion.PairingOver(refused = false)
                delay(p.everyMs)
                if (mine != round) return
                val got = try { RommSource.askPairing(w, p) } catch (e: SourceError) { if (e.passing) null else throw e } ?: continue
                finish(got.token, got.device)
                return
            }
        } finally { w.close() }
    }

    /** Asks the PC for its games once with what was given, and keeps the connection when it answers. */
    private suspend fun finish(token: String, device: String = "") {
        val mine = round
        val folder = kind == PcConfig.FOLDER
        val c = PcConfig(kind, address, if (folder) user else "", if (folder) password else "", token, pin, device = device)
        val s = PcGames.source(c)
        val info = try { s.check() } finally { s.close() }
        val greeting = if (folder) PcGames.greeting(c).orEmpty() else ""
        withContext(Dispatchers.Main) {
            if (mine != round) return@withContext
            busy = false
            PcGames.connect(c.copy(name = info.name.take(60), version = info.version.orEmpty(), greeting = greeting))
            ShopUi.fresh()
            code = null; last = null
            show(Page.Done)
            Sounds.achievement()
        }
    }

    /** From the end, into the Shop: on the first game that isn't on this device yet. */
    fun shop() { close(); ShopUi.fresh(); ShopUi.toGet = true; ShopUi.open() }
}
