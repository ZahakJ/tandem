package io.github.zahakj.tandem.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.remember
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusEvent
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zahakj.tandem.Button
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.NetGate
import io.github.zahakj.tandem.Platform
import io.github.zahakj.tandem.Platforms
import io.github.zahakj.tandem.PrivateMode
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.remote.PcConfig
import io.github.zahakj.tandem.remote.PcGames
import io.github.zahakj.tandem.ui.ShopConnect.Page
import kotlinx.coroutines.Dispatchers
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** What lets the PC's own network in, and nobody else: the same lines as docs/guide/pc-games.md (HomeFirewallTest). */
object HomeFirewall {
    enum class Os(val title: String) { Windows("Windows"), Mac("macOS"), Linux("Linux") }

    var os by mutableStateOf(Os.Windows)
    /** Which of [linux]'s firewalls is shown. */
    var distro by mutableStateOf(0)
    val distros = listOf("Ubuntu, Mint", "Fedora", "NixOS")
    fun turn(by: Int) { distro = (distro + by + distros.size) % distros.size; Sounds.move() }

    fun step(by: Int) { os = Os.entries[(os.ordinal + by + Os.entries.size) % Os.entries.size]; Sounds.move() }

    fun windows(port: Int) = "New-NetFirewallRule -DisplayName \"Tandem games\" -Direction Inbound -Action Allow -Protocol TCP -LocalPort $port -Profile Private -RemoteAddress LocalSubnet"

    /** Each firewall by its name, with its lines. */
    fun linux(port: Int, network: String): List<Pair<String, List<String>>> = listOf(
        "Ubuntu, Mint (ufw)" to listOf("sudo ufw allow from $network to any port $port proto tcp"),
        "Fedora (firewalld)" to listOf("sudo firewall-cmd --permanent --add-rich-rule='rule family=\"ipv4\" source address=\"$network\" port port=\"$port\" protocol=\"tcp\" accept'", "sudo firewall-cmd --reload"),
        "NixOS" to listOf("networking.firewall.extraCommands = \"iptables -A nixos-fw -p tcp -s $network --dport $port -j nixos-fw-accept\";"),
    )
}

/** One of the page's buttons at its foot, the last of them the one to go on with. */
private class Foot(val id: String, val label: String, val color: Color, val filled: Boolean = false, val run: () -> Unit)

private fun feet(p: Page): List<Foot> = when (p) {
    Page.Program -> listOf(Foot("next", Tx.s(R.string.shop_guide_next), Palette.Mint, true) { ShopConnect.next() })
    Page.Folders -> listOf(Foot("next", Tx.s(if (ShopConnect.again) R.string.shop_guide_look_again else R.string.shop_guide_next), Palette.Mint, true) { ShopConnect.next() })
    Page.Command -> listOf(
        Foot("names", Tx.s(R.string.shop_guide_names), Palette.Lavender) { ShopConnect.names() },
        Foot("next", Tx.s(R.string.shop_guide_next), Palette.Mint, true) { ShopConnect.next() },
    )
    Page.Names -> listOf(Foot("see", Tx.s(R.string.shop_guide_see_command), Palette.Mint, true) { ShopConnect.command() })
    Page.Romm -> if (ShopConnect.address.isEmpty()) emptyList() else listOf(Foot("next", Tx.s(R.string.shop_guide_next), Palette.Mint, true) { ShopConnect.connect() })
    Page.Asking, Page.Code -> listOf(Foot("no", Tx.s(R.string.menus_confirm_cancel), Palette.Lavender) { ShopConnect.back() })
    Page.Blocked -> listOf(Foot("again", Tx.s(R.string.shop_try_again), Palette.Mint, true) { ShopConnect.retry() })
    Page.Trouble -> ShopConnect.problem?.let { listOf(Foot("fix", it.fix, Palette.Mint, true, it.run)) }.orEmpty()
    Page.Done -> if (noGames()) listOf(
        Foot("folders", Tx.s(R.string.shop_guide_see_folders), Palette.Mint, true) { ShopConnect.folders() },
    ) else listOf(Foot("shop", Tx.s(R.string.shop_guide_to_shop), Palette.Mint, true) { ShopConnect.shop() })
    else -> emptyList()
}

/** The PC answered and was looked through, and nothing on it is a game. */
private fun noGames(): Boolean = !PcGames.looking && PcGames.syncedAt > 0 && PcGames.games.values.all { it.isEmpty() }

/** What takes the highlight on each page, the one it opens on first. */
private fun keys(p: Page): List<String> {
    val feet = feet(p).map { it.id }.asReversed()
    return when (p) {
        Page.Kind -> listOf("folder", "romm")
        Page.Names -> feet + listOf("user", "password", "port")
        Page.Find -> ShopConnect.found.map { "pc:$it" } + when (ShopConnect.looking) {
            ShopConnect.Looking.Private -> listOf("private")
            ShopConnect.Looking.NoWifi -> listOf("wifi", "type")
            ShopConnect.Looking.Over -> (if (ShopConnect.found.isEmpty()) listOf("again", "type") else listOf("type", "again")) + "missing"
            else -> listOf("type", "missing")
        }
        Page.Romm -> feet + listOf("address", "other")
        Page.Other -> listOf("code", "key")
        Page.Blocked -> feet + listOfNotNull("os", "distro".takeIf { HomeFirewall.os == HomeFirewall.Os.Linux })
        else -> feet
    }
}

/** A page's title and its one sentence. */
private fun words(p: Page): Pair<String, String> {
    val romm = ShopConnect.kind == PcConfig.ROMM
    return when (p) {
        Page.Kind -> Tx.s(R.string.shop_guide_kind_title) to Tx.s(R.string.shop_guide_kind)
        Page.Program -> Tx.s(R.string.shop_guide_program_title) to Tx.s(R.string.shop_guide_program)
        Page.Folders -> Tx.s(R.string.shop_guide_folders_title) to Tx.s(R.string.shop_guide_folders)
        Page.Command -> Tx.s(R.string.shop_guide_command_title) to Tx.s(R.string.shop_guide_command)
        Page.Names -> Tx.s(R.string.shop_guide_names) to Tx.s(R.string.shop_guide_names_detail)
        Page.Find -> Tx.s(R.string.shop_guide_find_title) to Tx.s(R.string.shop_guide_find)
        Page.Romm -> Tx.s(R.string.shop_guide_romm_title) to Tx.s(R.string.shop_guide_romm)
        Page.Other -> Tx.s(R.string.shop_guide_other_way) to Tx.s(R.string.shop_guide_other_way_detail)
        Page.Code -> Tx.s(R.string.shop_guide_approve_title) to Tx.s(R.string.shop_guide_approve)
        Page.Asking -> Tx.s(R.string.shop_connect_checking) to ""
        Page.Blocked -> Tx.s(R.string.shop_guide_blocked_title) to Tx.s(R.string.shop_guide_blocked, if (romm) "RomM" else "rclone")
        Page.Trouble -> ShopConnect.problem.let { it?.title.orEmpty() to it?.detail.orEmpty() }
        Page.Done -> if (noGames()) Tx.s(R.string.shop_guide_none_title) to Tx.s(R.string.shop_empty_detail) else Tx.s(R.string.shop_guide_done_title) to count()
    }
}

private fun count(): String {
    val games = PcGames.games.values.sumOf { it.size }
    return when {
        games > 0 -> Tx.s(R.string.shop_connect_count, Tx.p(R.plurals.shop_games, games), Tx.p(R.plurals.shop_systems, PcGames.games.count { it.value.isNotEmpty() }))
        PcGames.found > 0 -> Tx.p(R.plurals.shop_found, PcGames.found)
        else -> Tx.s(R.string.shop_looking)
    }
}

/** What A does on [id], for the other screen. */
private fun press(p: Page, id: String?): String = feet(p).firstOrNull { it.id == id }?.label ?: when (id) {
    "folder", "romm", "os", "distro" -> Tx.s(R.string.common_choose)
    "again" -> Tx.s(R.string.shop_guide_look_again)
    "type" -> Tx.s(R.string.shop_guide_type)
    "missing" -> Tx.s(R.string.shop_guide_missing)
    "wifi" -> Tx.s(R.string.shop_guide_wifi)
    "private" -> Tx.s(R.string.shop_fix_private)
    "other" -> Tx.s(R.string.shop_guide_other_way)
    "code" -> Tx.s(R.string.shop_connect_type_code)
    "key" -> Tx.s(R.string.shop_connect_paste_key)
    else -> if (id?.startsWith("pc:") == true) Tx.s(R.string.shop_connect) else Tx.s(R.string.menus_selected_change)
}

private fun stepText(p: Page): String = if (p.step == 0) "" else Tx.s(R.string.shop_guide_step, p.step, if (ShopConnect.kind == PcConfig.ROMM) 2 else 4)

@Composable
fun ShopConnectOverlay() {
    val open = ShopConnect.page
    val shown = rememberLatest(open)
    InterceptButtons(open != null) { b ->
        if (open == Page.Blocked && (b == Button.L1 || b == Button.R1)) HomeFirewall.step(if (b == Button.L1) -1 else 1)
        true
    }
    OverlayPanel(open != null, onClose = { ShopConnect.back() }) {
        val p = shown ?: return@OverlayPanel
        if (open == Page.Find) Looks()
        val route = ShopConnect.route(p)
        val target = rememberFocusTarget(route, keys(p))
        val rtl = isRtl
        // The other screen says the same as the page, with what A does right now.
        // Read again a frame after the highlight moves, once the row it moved to is noted.
        val moved = remember { androidx.compose.runtime.mutableIntStateOf(0) }
        var lit by remember(route) { mutableStateOf(FocusMemory.get(route)) }
        LaunchedEffect(route, moved.intValue) { androidx.compose.runtime.withFrameNanos { }; lit = FocusMemory.get(route) }
        val (title, detail) = words(p)
        val step = stepText(p)
        val action = press(p, lit ?: target)
        if (open != null) LaunchedEffect(p, title, detail, step, action, Lang.revision.intValue) { Selection.current = Selected.Setting(title, step, detail.ifEmpty { null }, Palette.Mint, action) }
        Box(contentAlignment = Alignment.Center) {
            PanelSurface(Modifier.width(720.dp).height(412.dp).onFocusEvent { moved.intValue++ }) {
                AnimatedContent(p, Modifier.weight(1f).fillMaxWidth(), transitionSpec = { Motion.turn(if (rtl) -ShopConnect.side else ShopConnect.side) }, label = "shopconnect") { id ->
                    // The page going away keeps its place but not the highlight.
                    Page(id, target.takeIf { id == p })
                }
                Spacer(Modifier.height(12.dp))
                Footer(p, step, route, target)
            }
            if (p == Page.Done && !noGames() && !Motion.still) Box(Modifier.size(720.dp, 412.dp)) { Burst(Page.Done, seed = 7, big = true) }
        }
    }
}

/** Looks for the PC while its page is open and Tandem is in front, and never otherwise. */
@Composable
private fun Looks() {
    val ctx = LocalContext.current
    val front = rememberResumed()
    val private = NetGate.closed
    WhileShown(private) {
        ShopConnect.look(ctx);
        { ShopConnect.stop() }
    }
    val off = ShopConnect.looking == ShopConnect.Looking.NoWifi
    // Wi-Fi turned on meanwhile: it goes on by itself.
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(off, front) { if (off && front) owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { while (true) { delay(2_000); ShopConnect.look(ctx) } } }
}

@Composable
private fun Footer(p: Page, step: String, route: String, target: String?) {
    Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
        if (p.step > 0) {
            val n = if (ShopConnect.kind == PcConfig.ROMM) 2 else 4
            for (i in 1..n) Box(Modifier.padding(end = 6.dp).size(if (i == p.step) 18.dp else 7.dp, 7.dp).clip(CircleShape).background(if (i <= p.step) Palette.Accent else Palette.Muted.copy(alpha = 0.35f)))
            Spacer(Modifier.width(6.dp))
            Text(step, style = MaterialTheme.typography.labelLarge, color = Palette.Muted, maxLines = 1)
        }
        Spacer(Modifier.weight(1f))
        ButtonHint("B", Tx.s(if (p == Page.Kind || p == Page.Done) R.string.common_close else R.string.common_back), Palette.Lavender)
        for (f in feet(p)) {
            Spacer(Modifier.width(14.dp))
            PillButton(f.label, f.color, Modifier.takesFocus(route, f.id, target == f.id), filled = f.filled, onClick = f.run)
        }
    }
}

@Composable
private fun Page(p: Page, target: String?) {
    val (title, detail) = words(p)
    if (p == Page.Asking || p == Page.Trouble || p == Page.Done) { Said(p, title, detail); return }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = MaterialTheme.typography.headlineSmall, color = Palette.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(detail, style = MaterialTheme.typography.bodyLarge, color = Palette.Muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(14.dp))
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            when (p) {
                Page.Kind -> Kinds(target)
                Page.Program -> Big("rclone.org/install")
                Page.Folders -> FolderPicture()
                Page.Command -> Fitted { Command() }
                Page.Names -> Rows {
                    MenuRow(Tx.s(R.string.shop_connect_name), ShopConnect.user, "user", ShopConnect.route(p), target, Palette.Sky) { ShopConnect.typeUser() }
                    MenuRow(Tx.s(R.string.shop_connect_password), ShopConnect.password, "password", ShopConnect.route(p), target, Palette.Lavender) { ShopConnect.typePassword() }
                    MenuRow(Tx.s(R.string.shop_guide_port), ShopConnect.port.toString(), "port", ShopConnect.route(p), target, Palette.Butter) { ShopConnect.typePort() }
                }
                Page.Find -> Find(target)
                Page.Romm -> Rows {
                    MenuRow(Tx.s(R.string.shop_connect_address), ShopConnect.address.ifEmpty { Tx.s(R.string.shop_connect_missing) }, "address", ShopConnect.route(p), target, Palette.Mint, Glyph.Globe) { ShopConnect.typeAddress() }
                    MenuRow(Tx.s(R.string.shop_guide_other_way), null, "other", ShopConnect.route(p), target, Palette.Lavender, Glyph.Key) { ShopConnect.other() }
                }
                Page.Other -> Rows {
                    MenuRow(Tx.s(R.string.shop_connect_type_code), null, "code", ShopConnect.route(p), target, Palette.Sky, Glyph.Pencil) { ShopConnect.typeCode() }
                    MenuRow(Tx.s(R.string.shop_connect_paste_key), null, "key", ShopConnect.route(p), target, Palette.Lavender, Glyph.Key) { ShopConnect.typeKey() }
                }
                Page.Code -> Approve()
                Page.Blocked -> Blocked(target)
                else -> Unit
            }
        }
    }
}

/** Rows from the top of the page, scrolling when they are many. */
@Composable
private fun Rows(content: @Composable ColumnScope.() -> Unit) {
    val scroll = rememberScrollState()
    Column(Modifier.fillMaxSize().fadingEdges(scroll).verticalScroll(scroll).padding(horizontal = 5.dp, vertical = 5.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
}

/** A page's picture or lines, whole at any text size. */
@Composable
private fun Fitted(content: @Composable () -> Unit) = ShrinkToFit(Modifier.fillMaxSize(), Alignment.Center, wrap = true) { content() }

/** Pip with the news of the page. */
@Composable
private fun Said(p: Page, title: String, detail: String) {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Pip(if (p == Page.Done) 120.dp else 92.dp, mood = when { p == Page.Trouble || (p == Page.Done && noGames()) -> 2; p == Page.Done -> 1; else -> 0 })
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.headlineSmall, color = Palette.Text, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (detail.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(detail, Modifier.width(520.dp), style = MaterialTheme.typography.titleMedium, color = if (p == Page.Done && !noGames()) Palette.Mint else Palette.Muted, textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun Kinds(target: String?) {
    Row(Modifier.fillMaxSize().padding(6.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        for ((id, kind) in listOf("folder" to PcConfig.FOLDER, "romm" to PcConfig.ROMM)) {
            val folder = kind == PcConfig.FOLDER
            val color = if (folder) Palette.Mint else Palette.Sky
            FocusCard(Modifier.weight(1f).fillMaxHeight().takesFocus(ShopConnect.route(Page.Kind), id, target == id), glow = color, shape = RoundedCornerShape(22.dp), lifts = false, onClick = { ShopConnect.choose(kind) }) {
                Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    GlyphChip(if (folder) Glyph.Folder else Glyph.Drive, color, 76.dp)
                    Spacer(Modifier.height(14.dp))
                    Text(Tx.s(if (folder) R.string.shop_guide_folder else R.string.shop_guide_server), style = MaterialTheme.typography.titleLarge, color = Palette.Text, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(5.dp))
                    Text(Tx.s(if (folder) R.string.shop_guide_folder_detail else R.string.shop_guide_server_detail), style = MaterialTheme.typography.bodyMedium, color = Palette.Muted, textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

private val mono @Composable get() = TextStyle(fontFamily = FontFamily.Monospace, textDirection = TextDirection.Ltr, color = Palette.Text)

/** An address to type on the PC, as large as it goes. */
@Composable
private fun Big(text: String) = Typed { ShrinkToFit { Text(text, style = mono.copy(fontSize = 40.sp, fontWeight = FontWeight.Bold, color = Palette.Accent), maxLines = 1) } }

/** What is typed on the PC, on the dark of a terminal. */
@Composable
private fun Typed(content: @Composable () -> Unit) =
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Palette.NightDeep.copy(alpha = 0.6f)).padding(horizontal = 18.dp, vertical = 16.dp), contentAlignment = Alignment.Center) { content() }

/** [line] word by word, left to right in every language: a line only ever ends between words, never at a hyphen inside one. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Line(line: String, style: TextStyle, slot: String? = null) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(with(androidx.compose.ui.platform.LocalDensity.current) { (style.fontSize * 0.6f).toDp() }), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            for (w in line.split(' ')) {
                if (w == slot) Text(w, Modifier.clip(RoundedCornerShape(8.dp)).background(Palette.Mint).padding(horizontal = 8.dp), style = style.copy(color = Palette.OnAccent, fontWeight = FontWeight.Bold))
                else Text(w, style = style)
            }
        }
    }
}

/** The games' folder as the picture on the step before names it; the person puts their own in its place. */
private const val GAMES = "Games"

@Composable
private fun Command() {
    val (before, after) = ShopConnect.words()
    val slot = "\"$GAMES\""
    Typed { Line("$before $slot $after", mono.copy(fontSize = 24.sp, lineHeight = 36.sp), slot) }
}

/** The PC's folders as they should be: one for each system, with the system each name means. */
@Composable
private fun FolderPicture() {
    val ctx = LocalContext.current
    val systems by produceState(emptyList<Platform>()) { value = withContext(Dispatchers.Default) { Platforms.all(ctx).let { all -> listOf("snes", "psx", "gba", "n64").mapNotNull { id -> all.firstOrNull { it.id == id } } } } }
    Fitted {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    GlyphChip(Glyph.FolderOpen, Palette.Mint, 92.dp)
                    Spacer(Modifier.height(8.dp))
                    Text(GAMES, style = mono.copy(fontSize = 20.sp, fontWeight = FontWeight.Bold))
                }
                Spacer(Modifier.width(26.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (s in systems) Row(
                        Modifier.width(420.dp).height(46.dp).clip(RoundedCornerShape(14.dp)).background(Palette.NightDeep.copy(alpha = 0.45f)).padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(24.dp)) { GlyphIcon(Glyph.Folder, Palette.Mint) }
                        Spacer(Modifier.width(10.dp))
                        Text(s.folders.first(), Modifier.width(72.dp), style = mono.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold), maxLines = 1)
                        SystemIcon(s, 30.dp)
                        Spacer(Modifier.width(10.dp))
                        Text(s.name, Modifier.weight(1f), textAlign = TextAlign.Left, style = MaterialTheme.typography.bodyMedium, color = Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun Find(target: String?) {
    val ctx = LocalContext.current
    val route = ShopConnect.route(Page.Find)
    val looking = ShopConnect.looking
    val some = ShopConnect.found
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            Pip(44.dp, mood = if (some.isNotEmpty()) 1 else if (looking == ShopConnect.Looking.Yes || looking == ShopConnect.Looking.No) 0 else 2)
            Spacer(Modifier.width(12.dp))
            val text = when {
                looking == ShopConnect.Looking.Private -> Tx.s(R.string.shop_private_title)
                looking == ShopConnect.Looking.NoWifi -> Tx.s(R.string.shop_guide_no_wifi)
                some.isNotEmpty() -> Tx.s(R.string.shop_guide_found)
                looking == ShopConnect.Looking.Over -> Tx.s(R.string.shop_guide_not_found)
                else -> Tx.s(R.string.shop_guide_looking)
            }
            Text(text, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = if (some.isNotEmpty()) Palette.Mint else Palette.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            // Something moves for as long as it looks.
            if (looking == ShopConnect.Looking.Yes) Ripples()
        }
        Spacer(Modifier.height(8.dp))
        Rows {
            for (host in some) MenuRow(Tx.s(R.string.shop_guide_pc, host), null, "pc:$host", route, target, Palette.Mint, Glyph.Monitor) { ShopConnect.pick(host) }
            if (looking == ShopConnect.Looking.Private) MenuRow(Tx.s(R.string.shop_fix_private), null, "private", route, target, Palette.Mint, Glyph.Shield) { PrivateMode.turnOff() }
            else {
                if (looking == ShopConnect.Looking.NoWifi) MenuRow(Tx.s(R.string.shop_guide_wifi), null, "wifi", route, target, Palette.Mint, Glyph.Globe) { RadioPanel.show(RadioPanel.Kind.Wifi) }
                if (looking == ShopConnect.Looking.Over && some.isEmpty()) MenuRow(Tx.s(R.string.shop_guide_look_again), null, "again", route, target, Palette.Mint, Glyph.Refresh) { ShopConnect.look(ctx) }
                MenuRow(Tx.s(R.string.shop_guide_type), null, "type", route, target, Palette.Sky, Glyph.Pencil) { ShopConnect.typeAddress() }
                if (looking == ShopConnect.Looking.Over && some.isNotEmpty()) MenuRow(Tx.s(R.string.shop_guide_look_again), null, "again", route, target, Palette.Butter, Glyph.Refresh) { ShopConnect.look(ctx) }
                if (looking != ShopConnect.Looking.NoWifi) MenuRow(Tx.s(R.string.shop_guide_missing), null, "missing", route, target, Palette.Lavender, Glyph.Info) { ShopConnect.missing() }
            }
        }
    }
}

/** Three dots that take turns. */
@Composable
private fun Ripples() {
    val t = rememberIdleLoop(1200, Motion.still, 0.4f)
    androidx.compose.foundation.Canvas(Modifier.size(44.dp, 12.dp)) {
        for (i in 0 until 3) {
            val near = 1f - (kotlin.math.abs(((t.value * 3f - i + 4.5f) % 3f) - 1.5f) / 1.5f)
            drawCircle(Palette.Accent.copy(alpha = 0.3f + 0.7f * near), size.height * (0.3f + 0.2f * near), androidx.compose.ui.geometry.Offset(size.width * (i + 0.5f) / 3f, size.height / 2))
        }
    }
}

@Composable
private fun Approve() {
    val (shown, full, code) = ShopConnect.code ?: return
    Fitted {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            QrCode(full, Modifier.size(206.dp))
            Spacer(Modifier.width(26.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(shown, Modifier.fillMaxWidth(), style = mono.copy(fontSize = 17.sp, textAlign = if (isRtl) TextAlign.Right else TextAlign.Left))
                ShrinkToFit(alignment = Alignment.CenterStart) {
                    Text(
                        code.let { if (it.length == 8 && '-' !in it) it.chunked(4).joinToString("-") else it },
                        style = mono.copy(fontSize = 44.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp, color = Palette.Accent), maxLines = 1,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(Tx.s(R.string.shop_connect_code_waiting), style = MaterialTheme.typography.titleMedium, color = Palette.Muted, maxLines = 1)
                    Spacer(Modifier.width(10.dp))
                    Ripples()
                }
            }
        }
    }
}

@Composable
private fun Blocked(target: String?) {
    val port = ShopConnect.blockedPort()
    val os = HomeFirewall.os
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.padding(horizontal = 5.dp)) {
            MenuRow(Tx.s(R.string.shop_guide_my_pc), os.title, "os", ShopConnect.route(Page.Blocked), target, Palette.Sky, Glyph.Monitor, onSide = { HomeFirewall.step(it) }, choices = HomeFirewall.Os.entries.map { it.title }) { HomeFirewall.step(1) }
        }
        if (os == HomeFirewall.Os.Linux) {
            Spacer(Modifier.height(8.dp))
            Box(Modifier.padding(horizontal = 5.dp)) {
                MenuRow(os.title, HomeFirewall.distros[HomeFirewall.distro], "distro", ShopConnect.route(Page.Blocked), target, Palette.Sky, Glyph.Gear, onSide = { HomeFirewall.turn(it) }, choices = HomeFirewall.distros) { HomeFirewall.turn(1) }
            }
        }
        Spacer(Modifier.height(12.dp))
        Box(Modifier.weight(1f)) {
            Fitted {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        Tx.s(when (os) { HomeFirewall.Os.Windows -> R.string.shop_guide_windows; HomeFirewall.Os.Mac -> R.string.shop_guide_mac; HomeFirewall.Os.Linux -> if (HomeFirewall.distro == 2) R.string.shop_guide_nixos else R.string.shop_guide_linux }, if (ShopConnect.kind == PcConfig.ROMM) "RomM" else "rclone"),
                        style = MaterialTheme.typography.titleMedium, color = Palette.Text,
                    )
                    when (os) {
                        HomeFirewall.Os.Windows -> Typed { Line(HomeFirewall.windows(port), mono.copy(fontSize = 18.sp, lineHeight = 25.sp)) }
                        HomeFirewall.Os.Mac -> Unit
                        HomeFirewall.Os.Linux -> Typed { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { for (l in HomeFirewall.linux(port, ShopConnect.network())[HomeFirewall.distro].second) Line(l, mono.copy(fontSize = 18.sp, lineHeight = 25.sp)) } }
                    }
                }
            }
        }
    }
}
