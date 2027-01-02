package io.github.zahakj.tandem.ui

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.LruCache
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.repeatOnLifecycle
import io.github.zahakj.tandem.Button
import io.github.zahakj.tandem.Buttons
import io.github.zahakj.tandem.Chords
import io.github.zahakj.tandem.Idle
import io.github.zahakj.tandem.MainActivity
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.RetroAchievements
import io.github.zahakj.tandem.RunningGames
import io.github.zahakj.tandem.SaverRule
import io.github.zahakj.tandem.Screensaver
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.HomeStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.lang.ref.WeakReference

/** The top-screen activity, for things on the bottom screen that start other apps (they must start from here). */
object Host {
    private var ref: WeakReference<Activity>? = null
    var activity: Activity?
        get() = ref?.get()
        set(value) { ref = value?.let(::WeakReference) }

    /** The home screen, with nothing open over it. */
    internal val bare: Boolean get() = Nav.route == Route.Home && !Nav.overlayOpen && Layers.top == null &&
        !Places.open && FolderPopup.route == null && IconGrid.openFolder == null && IconGrid.menu == null && !IconGrid.adding && IconGrid.moving == null

    /**
     * Home pressed while Tandem is the Home app (or Tandem's launcher icon tapped while it runs): back to the home
     * screen with every popup closed. [returning] is true when Tandem was in the background (a game was in front):
     * then it just comes back (landing on the Resume page when a game runs). Pressed again while already home with
     * nothing open, it goes back to the start of the home screen, like a launcher's second Home press.
     */
    fun onNewIntent(intent: Intent, returning: Boolean = false) {
        val home = intent.hasCategory(Intent.CATEGORY_HOME) || intent.hasCategory(Intent.CATEGORY_LAUNCHER)
        if (!home) return
        val alreadyHome = !returning && bare
        Screensaver.wake()
        TextEntry.request = null
        Confirm.request = null
        GameEditor.close()
        MusicPanel.close()
        Nav.menuFor = null; Nav.groupMenu = false; Nav.search = false
        Panels.switcher = false; Panels.quick = false; Panels.apps = false; Panels.appMenu = null; Panels.homeExplainer = false
        RadioPanel.close()
        AppActions.iconFor = null
        WidgetUi.close(); WidgetUi.moving = null
        IconGrid.menu = null; IconGrid.choosingFolder = false; IconGrid.openFolder = null; IconGrid.adding = false; IconGrid.moving = null; IconGrid.selecting = null
        FolderPopup.close()
        ActionMenu.dismiss()
        if (PadTest.active) PadTest.active = false
        // Play next, the Journal, Achievements and Stats aren't routes: each closes itself, with what it had open.
        ChoicePicker.close(); PlaySessions.close(); StatusSorter.close()
        StartMenu.forgetTool()
        Places.closeAll()
        while (Nav.back()) Unit
        Nav.replace(Route.Home)
        if (alreadyHome) {
            // Second Home: back to the start (the Resume page or the first tile), the strip folded away.
            HomeExtras.recentOpen = false
            ConsoleWorld.reset()
            FocusMemory.forget(Route.Home.key)
            ScrollMemory.put("home:icons:${io.github.zahakj.tandem.data.Store.settings.look.gridScroll}", 0, 0)
            Sounds.back()
        }
        Nav.focusTick++
    }
}

/**
 * Everything this feature area adds on top of the screens: popups, the screensaver, button handling and the
 * checks for running games. Polling only happens while Tandem is resumed; it stops completely while a game is in
 * front, so it never costs the game anything.
 */
@Composable
fun HomeHost() {
    val ctx = LocalContext.current
    val activity = ctx as ComponentActivity
    Host.activity = activity

    // Running games: checked when Tandem comes back, then gently while it stays in front.
    LaunchedEffect(activity) {
        activity.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            RunningGames.stirred()
            RetroAchievements.invalidate()
            // Not in the first frames back from a game: the answer changes what the home screen shows, and the
            // Shizuku call is better made once Tandem has drawn and settled.
            delay(450)
            var first = true
            val since = android.os.SystemClock.elapsedRealtime()
            while (true) {
                // With nothing open there is nothing to see end, and looking would keep the handheld's own helper from its rest.
                if (first || Panels.switcher || RunningGames.worthLooking()) {
                    withContext(Dispatchers.IO) { RunningGames.refresh(ctx, maxAgeMs = if (first) 0 else 4000) }
                    io.github.zahakj.tandem.music.GameMix.looked(ctx)
                }
                first = false
                val at = android.os.SystemClock.elapsedRealtime()
                // Nobody pressing anything, a game left open behind Tandem is not looked at again and again: that kept the
                // helper up for as long as Tandem was in front. The first press looks at once, and nothing wakes before it.
                while (true) {
                    val switcher = Panels.switcher
                    val now = android.os.SystemClock.elapsedRealtime()
                    val wait = RunningGames.nextLook(now, at, if (switcher) 3_000 else 12_000, io.github.zahakj.tandem.access.Access.rests(), since, Idle.last)
                    if (wait == 0L) break
                    if (wait != null) kotlinx.coroutines.withTimeoutOrNull(wait) { androidx.compose.runtime.snapshotFlow { Panels.switcher }.first { it != switcher } }
                    else {
                        Idle.press(at)
                        // What is likely next needs the helper: a game to go back to, or the one highlighted to start.
                        if (RunningGames.list.isNotEmpty() || io.github.zahakj.tandem.Selection.current is io.github.zahakj.tandem.Selected.GameItem) io.github.zahakj.tandem.access.Access.ahead()
                    }
                }
            }
        }
    }
    // A menu, a panel, Settings or a tool is open: what is chosen there may need device access, which the handheld's own
    // helper should have woken for by then. Kept so while somebody is pressing buttons, and left to rest otherwise.
    LaunchedEffect(activity) {
        activity.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            androidx.compose.runtime.snapshotFlow { (Nav.overlayOpen || Nav.inSettings || Nav.route is Route.Tool) to Nav.route }.collectLatest { (likely, _) ->
                var at = 0L
                while (likely && io.github.zahakj.tandem.access.Access.rests()) {
                    val now = android.os.SystemClock.elapsedRealtime()
                    if (at == 0L || Idle.last > at && now - at > 15_000) { at = now; io.github.zahakj.tandem.access.Access.ahead() }
                    delay(1_000)
                }
            }
        }
    }
    // A new Tandem on GitHub: looked for when Tandem comes to the front or the handheld wakes on it, and every few hours
    // while it stays. One long wait, and with nobody there nothing at all (UpdateWatch).
    LaunchedEffect(activity) {
        activity.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            io.github.zahakj.tandem.Updates.watch(
                ctx,
                // A game on the other screen, with Tandem still beside it, is a game in front too.
                free = { !ScreenRoles.gameOnOther() },
                clear = { anyway -> newsMayShow(anyway) },
            )
        }
    }
    // Screensaver timer: a cheap check every few seconds, only while resumed.
    LaunchedEffect(activity) {
        activity.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            Screensaver.wake()
            // The idle budget's timer runs from the first frame in front, before any input.
            Ambient.keepTime()
            var low = false
            var askedAt = 0L
            var ranAt = -1L
            while (true) {
                val s = HomeStore.settings
                val shown = Screensaver.shownMs
                val now = android.os.SystemClock.elapsedRealtime()
                var idle = now - Idle.last
                // The battery is only asked about while it matters: once a minute until the time is near.
                val near = shown != null || idle > (s.screensaverMinutes - 1) * 60_000L
                if (shown != null || s.screensaverMinutes > 0) {
                    if (askedAt == 0L || near || now - askedAt >= 60_000L) { askedAt = now; low = io.github.zahakj.tandem.DeviceInfo.battery(activity).let { SaverRule.low(it.level, it.plugged) } }
                } else askedAt = 0L
                // A game on a second screen Tandem has nothing on holds it off; whether it still runs is only known from a look.
                if (shown == null && SaverRule.looksFirst(SaverRule.step(s.screensaverMinutes, s.saverRun, s.saver, idle, null, saverWouldIntrude(game = false), low), ScreenRoles.gameOnOther(), now, ranAt, Idle.last)) {
                    ranAt = now
                    withContext(Dispatchers.IO) { RunningGames.refresh(ctx, maxAgeMs = 1_500) }
                    idle = android.os.SystemClock.elapsedRealtime() - Idle.last
                }
                val step = SaverRule.step(s.screensaverMinutes, s.saverRun, s.saver, idle, shown, saverWouldIntrude(), low)
                keepScreenOn(activity, SaverRule.holds(step))
                when (step) {
                    SaverRule.Step.Show -> if (shown == null) Screensaver.start()
                    SaverRule.Step.Dark -> if (shown == null) Screensaver.start(dark = true) else Screensaver.darken()
                    else -> Unit
                }
                // Started or ended by hand, or switched on or off: looked at again at once.
                val was = Screensaver.active to s.screensaverMinutes
                kotlinx.coroutines.withTimeoutOrNull(5_000) { androidx.compose.runtime.snapshotFlow { Screensaver.active to HomeStore.settings.screensaverMinutes }.first { it != was } }
            }
        }
    }
    DisposableEffect(activity) {
        // With a game or an app in front the screen is theirs again.
        val observer = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_PAUSE) keepScreenOn(activity, false) }
        activity.lifecycle.addObserver(observer)
        onDispose { activity.lifecycle.removeObserver(observer); keepScreenOn(activity, false) }
    }
    DisposableEffect(activity) {
        val observer = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_PAUSE) Chords.reset() }
        activity.lifecycle.addObserver(observer)
        onDispose { activity.lifecycle.removeObserver(observer) }
    }
    // This area's popups own the buttons while open, so the screen underneath never acts on the same press (Select
    // closing the switcher must not also start a surprise, Start closing the quick panel must not open Settings).
    InterceptButtons(Panels.switcher && TextEntry.request == null) { b ->
        when (b) {
            Button.X -> switcherCloseFocused(ctx)
            Button.Y -> switcherCloseAll(ctx)
            Button.Select -> Panels.close()
            else -> Unit
        }
        true
    }
    InterceptButtons(Panels.quick && TextEntry.request == null) { b ->
        if (b == Button.Start) Panels.close()
        true
    }
    // The drawer: Y opens the app menu over it, X searches.
    InterceptButtons(Panels.apps && Panels.appMenu == null && AppActions.iconFor == null && TextEntry.request == null) { b ->
        when (b) {
            Button.Y -> Panels.focusedApp?.takeIf { hasAppMenu(ctx, it) }?.let { Panels.openAppMenu(it) }
            Button.X -> AppsDrawerState.search()
            else -> Unit
        }
        true
    }
    InterceptButtons((Panels.appMenu != null || Panels.homeExplainer || AppActions.iconFor != null) && TextEntry.request == null) { true }
    LaunchedEffect(Unit) {
        Buttons.events.collect { b ->
            if (Nav.overlayOpen) return@collect
            when {
                Nav.route == Route.Home && b == Button.Y -> Panels.focusedApp?.takeIf { hasAppMenu(ctx, it) }?.let { Panels.openAppMenu(it) }
            }
        }
    }

    GameSwitcher()
    QuickPanel()
    SidePanelHost()
    // Over either of them: hold A on Wi-Fi or Bluetooth.
    RadioPopups()
    AppsPlace()
    AppActionMenu()
    AppIconChooser()
    HomeExplainer()
    WidgetHost()
    RaCommentsPopup()
    ScreensaverOverlay()
}

/** Something waits for an answer, a game is starting, or an app has the other screen: no screensaver comes over that. */
internal fun saverWouldIntrude(game: Boolean = ScreenRoles.gameOnOther()): Boolean =
    ScreenRoles.bottomTaken || io.github.zahakj.tandem.LibraryGuest.up || game ||
        TextEntry.request != null || Confirm.request != null || RowOffer.open || DeleteGame.request != null || ArchiveGame.open || LaunchFx.busy ||
        io.github.zahakj.tandem.ui.setup.Setup.open || io.github.zahakj.tandem.ui.setup.Opening.on || io.github.zahakj.tandem.ui.whatsnew.WhatsNew.open || somethingIsTyped()

/** A field or a keyboard is open: a search, a PIN, a note. [TextEntry] is asked above. */
internal fun somethingIsTyped(): Boolean =
    Nav.search || SettingsSearch.open || PinPad.ask != null || NoteInput.request != null ||
        CompanionNotes.typing != null && io.github.zahakj.tandem.GameCompanion.up()

/**
 * A message nobody asked for may come up now: nothing covers the screen, waits for an answer or is just starting. Unlike
 * the screensaver ([saverWouldIntrude]) it comes beside an app on the other screen, and keeps away only from a game there,
 * and not even from that with [anyway].
 */
internal fun newsMayShow(anyway: Boolean = false): Boolean =
    Toasts.message == null && !Screensaver.active && !UpdatePopup.open && (anyway || !ScreenRoles.gameOnOther()) && !LaunchFx.busy &&
        TextEntry.request == null && Confirm.request == null && !RowOffer.open && DeleteGame.request == null && !ArchiveGame.open &&
        !io.github.zahakj.tandem.ui.setup.Setup.open && !io.github.zahakj.tandem.ui.setup.Opening.on &&
        !io.github.zahakj.tandem.ui.whatsnew.WhatsNew.open && !somethingIsTyped()

/** Whether the screen stays on while Tandem shows, whatever the device's own timeout. */
private fun keepScreenOn(a: ComponentActivity, on: Boolean) {
    val flag = android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
    if (on == (a.window.attributes.flags and flag != 0)) return
    if (on) a.window.addFlags(flag) else a.window.clearFlags(flag)
}

/**
 * When Tandem is the Home app, Back on the home screen has nowhere to go and must not close the launcher. Composed
 * first so every other Back handler wins over it.
 */
@Composable
fun HomeBackGuard() {
    val ctx = LocalContext.current
    val resumes = (ctx as? MainActivity)?.resumeCount?.intValue ?: 0
    val isHome = androidx.compose.runtime.remember(resumes) { HomeMode.isDefault(ctx) }
    BackHandler(enabled = isHome) { }
}

/**
 * The rounded card popups are drawn on. Taps on it don't fall through and close the popup. With one screen the
 * popup's buttons are along its foot ([PopupWithHints], or [buttons]), never pushed off by a card as tall as the screen.
 * [fills]: the card is as tall as it may be, and so is what is on it.
 */
@Composable
fun PanelSurface(modifier: Modifier = Modifier, buttons: (@Composable RowScope.() -> Unit)? = null, fills: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val card = modifier.trapFocus().clip(RoundedCornerShape(26.dp)).background(Palette.Card).swallowTaps()
    val foot = buttons?.takeIf { KeyHints.here } ?: LocalCardFoot.current
    // With the details below, that screen says a popup's buttons: its own, the ones written on the card, or the two
    // every popup has.
    if (foot == null) return KeyHints.Scope(KeyHints.POPUP, fallback = buttons ?: { AskHints() }) { Column(card.padding(18.dp), content = content) }
    Column(card.padding(start = 18.dp, top = 18.dp, end = 18.dp, bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        CompositionLocalProvider(LocalCardFoot provides null) { Column(Modifier.weight(1f, fill = fills), content = content) }
        FitHints(Modifier.padding(top = 12.dp), foot)
    }
}

/** The buttons of a popup that asks something: its rows are chosen with A, and B goes back. */
@Composable
internal fun RowScope.AskHints() {
    ChooseHint()
    ButtonHint("B", Tx.s(R.string.common_back), Palette.Lavender)
}

/**
 * [PipNote] for a wait ("Looking…"): only once it has gone on for a moment. Most are over in a blink, and a note that
 * flashes by reads as a fault.
 */
@Composable
fun SlowNote(title: String, detail: String, mood: Int = 1, modifier: Modifier = Modifier) {
    val slow = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(Unit) { kotlinx.coroutines.delay(300); slow.value = true }
    if (slow.value) PipNote(title, detail, mood, modifier) else Box(modifier)
}

/** Pip with a short message, for loading and error notes inside popups and screens. Empty pages use [EmptyNote]. */
@Composable
fun PipNote(title: String, detail: String, mood: Int = 0, modifier: Modifier = Modifier) {
    // On its own card (Legible.kt): it reads on any wallpaper.
    PromptCard(title, modifier.padding(vertical = 12.dp, horizontal = 16.dp), detail = detail, mood = mood)
}

/**
 * An empty list, grid or page (UI-RULES.md): Pip, one line, and one button that does the obvious thing, so the
 * highlight always has somewhere to be. [focus] is the button's `takesFocus` on the screen's route. On its own card
 * ([PromptCard]), so it reads on any wallpaper.
 */
@Composable
fun EmptyNote(line: String, action: String, focus: Modifier, modifier: Modifier = Modifier, mood: Int = 2, color: Color = Palette.Mint, onAction: () -> Unit) {
    PromptCard(line, modifier.padding(vertical = 12.dp, horizontal = 16.dp), mood = mood) {
        PillButton(action, color, focus, onClick = onAction)
    }
}

/** Takes taps here, so they don't reach whatever is underneath; [onTap] runs for a tap. */
fun Modifier.swallowTaps(onTap: () -> Unit = {}): Modifier = pointerInput(onTap) { detectTapGestures { onTap() } }

/**
 * A translucent backing in the theme's deepest ground, so a chip stays readable over any artwork: dark on a dark theme,
 * light on a light one. What sits on it takes the theme's accents, or [Palette.OnChip] for plain words and glyphs.
 * [shape]: [MarkShape] for a mark, which isn't pressed.
 */
fun Modifier.darkChip(shape: androidx.compose.ui.graphics.Shape = MarkShape): Modifier = clip(shape).background(Palette.Chip)

/** App icons as bitmaps, cached. */
object AppIcons {
    private val cache = LruCache<String, ImageBitmap>(96)

    fun cached(pkg: String): ImageBitmap? = cache.get("$pkg#${AppIconPacks.stamp}")

    /** Blocking; call off the main thread. */
    fun load(ctx: android.content.Context, pkg: String): ImageBitmap? {
        val key = "$pkg#${AppIconPacks.stamp}"
        cache.get(key)?.let { return it }
        val drawable = AppIconPacks.icon(ctx, pkg) ?: return null
        val size = 144
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        drawable.setBounds(0, 0, size, size)
        drawable.draw(Canvas(bmp))
        return bmp.asImageBitmap().also { cache.put(key, it) }
    }
}

/** Runs blocking [work] (Shizuku, files) off the main thread, then [done] back on it. */
@OptIn(kotlinx.coroutines.DelicateCoroutinesApi::class)
fun inBackground(work: () -> Unit, done: () -> Unit = {}) {
    kotlinx.coroutines.GlobalScope.launch(Dispatchers.Main) {
        withContext(Dispatchers.IO) { work() }
        done()
    }
}

/**
 * An app's icon wherever one stands: the same tile as on the home (AppTileIcon), as rounded as the home's tiles. Smaller
 * than [BareIcon] there is no room for a tile, and it is the app's sign alone.
 */
@Composable
fun AppIcon(pkg: String, modifier: Modifier = Modifier) = androidx.compose.foundation.layout.BoxWithConstraints(modifier) {
    val size = minOf(maxWidth, maxHeight)
    val own = Dock.builtIn(pkg)
    if (own == null && size < BareIcon && io.github.zahakj.tandem.data.AppPrefs.art(pkg) == null) { DrawnAppIcon(pkg, Modifier.matchParentSize()); return@BoxWithConstraints }
    Box(Modifier.matchParentSize().clip(RoundedCornerShape(22))) {
        // One of Tandem's own apps pinned to the dock ("tandem:settings"): its drawn icon.
        if (own != null) TandemIconTile(own.icon, own.color) else AppTileIcon(pkg, size)
    }
}

/** The way into Apps, in the dock: a tile like the apps beside it, the same as on the home. */
@Composable
fun AllAppsIcon(modifier: Modifier = Modifier) = Box(modifier.clip(RoundedCornerShape(22))) { TandemIconTile(TIcon.AllApps, AllAppsColor) }

private val BareIcon = 30.dp

@Composable
private fun DrawnAppIcon(pkg: String, modifier: Modifier) {
    val ctx = LocalContext.current
    val stamp = AppIconPacks.stamp
    val icon by produceState(AppIcons.cached(pkg), pkg, stamp) { value = withContext(Dispatchers.IO) { AppIcons.load(ctx, pkg) } }
    Box(modifier) { icon?.let { Image(it, null, Modifier.matchParentSize()) } }
}
