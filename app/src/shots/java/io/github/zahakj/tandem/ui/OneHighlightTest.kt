package io.github.zahakj.tandem.ui

import android.content.Context
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.MainActivity
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.SystemPrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDisplayManager
import org.robolectric.util.ReflectionHelpers
import java.io.File
import java.time.Duration

/** Whatever happens to the two screens, the one without the library never shows a highlight. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w1920dp-h1080dp-land-mdpi", shadows = [FilesAllowed::class])
class OneHighlightTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    /** The places where it went wrong, with the highlights on the top and the bottom screen. */
    private val wrong = ArrayList<String>()
    /** Every place, with who had the focus in each window. */
    private val report by lazy { File(File(System.getProperty("tandem.shots") ?: "build/shots").apply { mkdirs() }, "one-highlight.txt") }

    /** A test that ended while Compose waited for a frame leaves its dispatcher waiting for good: nothing after it is composed. */
    @Before fun freshFrames() {
        val d = androidx.compose.ui.platform.AndroidUiDispatcher.CurrentThread[kotlin.coroutines.ContinuationInterceptor]!!
        for (f in listOf("scheduledTrampolineDispatch", "scheduledFrameDispatch")) ReflectionHelpers.setField(d, f, false)
        forgetScan()
    }

    internal fun frames(n: Int) = repeat(n) {
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16))
        if (it % 6 == 0) Thread.sleep(4)
    }

    /** A second screen that takes Tandem's pages, as [who] sees it. */
    private fun plugIn(vararg who: Context): Int {
        val id = ShadowDisplayManager.addDisplay("w1280dp-h1080dp-land-mdpi", 2)
        for (at in who) Shadows.shadowOf(at.getSystemService(android.hardware.display.DisplayManager::class.java).getDisplay(id)).setFlags(android.view.Display.FLAG_PRESENTATION)
        return id
    }

    private fun below(a: MainActivity): BottomScreen? = ReflectionHelpers.getField(a, "bottomScreen")

    /** What is lit in [root]'s window: its highlighted cards, or 1 when something else in it has the focus. */
    private fun lit(root: View?): Int {
        root ?: return 0
        val cards = ReflectionHelpers.getField<Map<Any, View>>(FocusCards, "holders").values.count { it === root }
        return if (cards == 0 && root.hasFocus()) 1 else cards
    }

    private fun check(a: MainActivity, after: String, onBottom: Boolean = false) {
        val top = lit(a.window.decorView)
        val low = lit(below(a)?.window?.decorView)
        // The library's own highlight comes and goes here without a real window's focus: it is written down, not judged.
        val fine = if (onBottom) top == 0 && low <= 1 else top <= 1 && low == 0
        report.appendText("$after: $top on top, $low below${if (fine) "" else ", WRONG"}\n${who(a)}\n")
        if (!fine) wrong += "$after $top/$low"
    }

    /** Who has the focus in each window, and what each lets have it. */
    private fun who(a: MainActivity): String = listOf("top" to a.window.decorView, "bottom" to below(a)?.window?.decorView).joinToString("\n") { (name, root) ->
        if (root == null) return@joinToString "  $name: no window"
        val cards = ReflectionHelpers.getField<Map<Any, View>>(FocusCards, "holders").filterValues { it === root }.keys
        val v = root.findFocus()
        val at = composed(root)
        val own = (at?.parent as? android.view.ViewGroup)?.descendantFocusability
        "  $name: focus on ${v?.javaClass?.simpleName}, cards lit $cards, touch mode ${root.isInTouchMode}, may have it ${own != android.view.ViewGroup.FOCUS_BLOCK_DESCENDANTS}, " +
            "something to focus ${at?.hasFocusable()}, page ${Nav.route.key}, selected ${Selection.current}"
    }

    /** There is something on the bottom screen to light up: allowed to, it does. Without that the rest would say nothing. */
    private fun canLight(a: MainActivity, at: String) {
        Selection.current = Selected.Home
        frames(120)
        val content = below(a)!!.window!!.findViewById<android.view.ViewGroup>(android.R.id.content).getChildAt(0) as android.view.ViewGroup
        val was = content.descendantFocusability
        content.descendantFocusability = android.view.ViewGroup.FOCUS_BEFORE_DESCENDANTS
        content.requestFocus(); frames(12)
        report.appendText("$at: a card below may light up: ${lit(content.rootView)}\n${who(a)}\n")
        assertEquals("$at: a card on the bottom screen can light up", 1, lit(content.rootView))
        // Blocked first, as Tandem does it: Android gives a window that may have the focus its first card again at once.
        content.descendantFocusability = was
        content.clearFocus()
        frames(12)
    }

    internal fun press(a: MainActivity, code: Int) {
        for (act in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) a.dispatchKeyEvent(KeyEvent(android.os.SystemClock.uptimeMillis(), android.os.SystemClock.uptimeMillis(), act, code, 0))
        frames(12)
    }

    /** Nothing in particular is highlighted: the bottom screen has its widgets. */
    private fun widgets() { Selection.current = Selected.Home; frames(60) }

    private fun away(c: ActivityController<MainActivity>, ms: Long, during: () -> Unit = {}) {
        Selection.current = Selected.Home
        c.windowFocusChanged(false); c.pause().stop()
        during()
        repeat((ms / 1000).toInt()) { Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1)) }
        c.start().resume(); c.windowFocusChanged(true)
        frames(200)
    }

    /** Tandem open on its home with games, on two screens. */
    internal lateinit var c: ActivityController<MainActivity>
    private var display = 0

    internal fun open(): MainActivity {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        val roms = File(android.os.Environment.getExternalStorageDirectory(), "ROMs")
        for ((sys, ext) in listOf("gba" to "gba", "snes" to "sfc")) for (i in 1..3) File(roms, "$sys/Game $i.$ext").apply { parentFile!!.mkdirs(); writeBytes(ByteArray(64)) }
        SettingsClarityShot.start(ctx)
        HomeLayoutsShot().apply { library(); loader() }
        Store.updateSettings {
            it.copy(welcomeDone = true, whatsNew = false, rowOffered = true, autoImportDone = true, look = it.look.copy(homeLayout = "grid", gridRows = 2, gridRowsBelow = 3, swapScreens = false))
        }
        SystemPrefs.update { it.copy(singleScreen = false, roots = listOf(File(roms.parentFile, "Games").path)) }
        while (Nav.back()) Unit
        Nav.route = Route.Home
        Libraries.all = null

        c = Robolectric.buildActivity(MainActivity::class.java)
        val a = c.get()
        var base: Context = a
        while (base is android.content.ContextWrapper) base = base.baseContext
        ReflectionHelpers.setField(base, "mContextType", 2)
        ReflectionHelpers.setField(base, "mDisplay", ctx.getSystemService(android.hardware.display.DisplayManager::class.java).getDisplay(0))
        display = plugIn(ctx, a)
        // The clock here starts at nothing, which is just after everything.
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMinutes(2))
        c.create().start().resume().visible(); c.windowFocusChanged(true)
        frames(500)
        assertTrue("two screens", ScreenRoles.bottomShowing)
        return a
    }

    internal fun swap(on: Boolean) { Store.updateSettings { it.copy(look = it.look.copy(swapScreens = on)) }; frames(300) }

    /** The Compose view of [root]'s window. */
    private fun composed(root: View): View? = when {
        root.javaClass.name == "androidx.compose.ui.platform.AndroidComposeView" -> root
        root is android.view.ViewGroup -> (0 until root.childCount).firstNotNullOfOrNull { composed(root.getChildAt(it)) }
        else -> null
    }

    /** What a screen reader finds in [v], by its number there, and whether it can be pressed. */
    private fun readable(v: View): List<Pair<Int, Boolean>> {
        fun all(n: androidx.compose.ui.semantics.SemanticsNode): List<androidx.compose.ui.semantics.SemanticsNode> = listOf(n) + n.children.flatMap(::all)
        return all((v as androidx.compose.ui.node.RootForTest).semanticsOwner.rootSemanticsNode)
            .filter { !it.isRoot && v.accessibilityNodeProvider.createAccessibilityNodeInfo(it.id) != null }
            .map { it.id to (androidx.compose.ui.semantics.SemanticsActions.OnClick in it.config) }
    }

    /** Where the controls are needed, they are: keyboards, the PIN, Make it yours, the companion and a screen reader. */
    @Test fun whereItIsNeeded() {
        val a = open()
        for (low in listOf(false, true)) {
            val at = if (low) "the library below" else "the library on top"
            if (low) swap(true)
            check(a, at, low)

            var typed = ""
            TextEntry.ask({ "Find" }) { typed = it }
            frames(90)
            check(a, "$at: the keyboard", low)
            press(a, KeyEvent.KEYCODE_DPAD_RIGHT)
            check(a, "$at: a press on the keyboard", low)
            // R2 is a space. A popup's first key never gets the highlight in this rig, with the rule or without it: A on a
            // key is for a real device.
            press(a, KeyEvent.KEYCODE_BUTTON_R2); press(a, KeyEvent.KEYCODE_BUTTON_START)
            frames(60)
            if (typed != " ") wrong += "$at: the keyboard typed '$typed'"
            check(a, "$at: the keyboard gone", low)

            PinPad.create("A PIN") { }
            frames(90)
            check(a, "$at: the PIN", low)
            press(a, KeyEvent.KEYCODE_DPAD_DOWN)
            check(a, "$at: a press on the PIN", low)
            PinPad.close(); frames(90)
            check(a, "$at: the PIN gone", low)

            // Make it yours has the buttons without any highlight of the window's; it stands on the other screen.
            for (tab in listOf(Studio.Tab.Parts, Studio.Tab.Setups)) {
                Studio.show(tab = tab); frames(120)
                val was = Studio.spot to Studio.setupAt
                press(a, KeyEvent.KEYCODE_DPAD_RIGHT)
                if (was == Studio.spot to Studio.setupAt) wrong += "$at: Make it yours, $tab: a press did nothing"
                if (lit(if (low) a.window.decorView else below(a)?.window?.decorView) != 0) wrong += "$at: Make it yours, $tab: a highlight on its screen too"
                Studio.close(); if (Studio.leaving) Studio.leaveWith(1)
                frames(120)
                check(a, "$at: Make it yours gone, $tab", low)
            }
        }
        swap(false)

        // A screen reader has a place of its own on each screen, and presses what is there.
        val am = ctx.getSystemService(android.view.accessibility.AccessibilityManager::class.java)
        val reader = android.accessibilityservice.AccessibilityServiceInfo().apply { feedbackType = android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_SPOKEN }
        Shadows.shadowOf(am).apply { setEnabledAccessibilityServiceList(listOf(reader)); setEnabled(true); setTouchExplorationEnabled(true) }
        Nav.go(Route.GetLook); frames(300)
        widgets()
        val low = composed(below(a)!!.window!!.decorView)!!
        val there = readable(low)
        report.appendText("a screen reader finds $there\n")
        assertTrue("a screen reader finds something on the bottom screen", there.isNotEmpty())
        val on = (there.firstOrNull { it.second } ?: there.first()).first
        assertTrue("it can stand on it", low.accessibilityNodeProvider.performAction(on, android.view.accessibility.AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null))
        frames(12)
        assertTrue("it stands on it", low.accessibilityNodeProvider.createAccessibilityNodeInfo(on)!!.isAccessibilityFocused)
        there.firstOrNull { it.second }?.let { assertTrue("it can press it", low.accessibilityNodeProvider.performAction(it.first, android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK, null)) }
        Shadows.shadowOf(am).apply { setTouchExplorationEnabled(false); setEnabled(false); setEnabledAccessibilityServiceList(emptyList()) }
        while (Nav.back()) Unit
        frames(120)

        // The companion beside a game is a window of its own: it can have the controls while Tandem's bottom screen waits.
        c.pause().stop(); frames(30)
        val info = io.github.zahakj.tandem.CompanionInfo(
            key = "gba:game-1", title = "Game 1", system = "GBA", systemId = "gba", hero = null, box = null, logo = null,
            mode = io.github.zahakj.tandem.GameCompanion.TANDEM, pkg = "org.example.game", start = System.currentTimeMillis(),
        )
        val beside = Robolectric.buildActivity(io.github.zahakj.tandem.CompanionActivity::class.java, info.putInto(android.content.Intent(ctx, io.github.zahakj.tandem.CompanionActivity::class.java)))
        beside.create().start().resume().visible(); frames(120)
        CompanionNotes.show(info.key); frames(60)
        CompanionNotes.type("A note", multiLine = false) { }
        frames(120)
        assertTrue("typing a note in the companion has the focus", beside.get().window.decorView.findFocus()?.onCheckIsTextEditor() == true)
        CompanionNotes.hide(); frames(30)
        beside.pause().stop().destroy()
        c.start().resume(); c.windowFocusChanged(true); frames(200)
        check(a, "the companion gone")

        assertTrue(wrong.joinToString("; "), wrong.isEmpty())
        c.pause().stop().destroy()
    }

    @Test fun oneOnly() {
        val a = open()

        // A page whose other screen shows the widgets, which light up when they get the focus.
        for (page in listOf(Route.Home, Route.GetLook)) {
            val at = page.key
            if (Nav.route != page) Nav.go(page)
            frames(300)
            // The home says something of whatever is highlighted: only its details stand below, with nothing to light.
            if (page == Route.GetLook) canLight(a, at)
            press(a, KeyEvent.KEYCODE_DPAD_RIGHT)
            check(a, "$at: a press")

            SystemPrefs.update { it.copy(singleScreen = true) }; a.showDetails(); frames(60)
            assertEquals("one screen", false, ScreenRoles.bottomShowing)
            widgets(); SystemPrefs.update { it.copy(singleScreen = false) }; a.showDetails(); frames(120)
            check(a, "$at: one screen and back to two")

            away(c, 20_000)
            check(a, "$at: a short game")
            away(c, 5 * 60_000L + 20_000)
            check(a, "$at: a long game")
            away(c, 20_000) { a.onTrimMemory(android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL) }
            check(a, "$at: a game that needed the memory")

            widgets()
            below(a)!!.afterDream(); frames(60)
            check(a, "$at: the screensaver")

            ShadowDisplayManager.removeDisplay(display); frames(60)
            display = plugIn(ctx, a)
            widgets()
            a.showDetails(); frames(120)
            check(a, "$at: the second screen taken away and plugged in again")

            // Whoever asks for it there (a tap on a card, Android itself).
            widgets()
            below(a)!!.window!!.decorView.requestFocus(); frames(30)
            check(a, "$at: the focus asked for on the bottom screen")
        }

        while (Nav.back()) Unit
        Nav.route = Route.Home
        frames(120)
        swap(true)
        check(a, "the library going below", onBottom = true)
        repeat(8) { press(a, KeyEvent.KEYCODE_DPAD_UP) }
        check(a, "Up to the end, the library below", onBottom = true)
        a.window.decorView.requestFocus(); frames(30)
        check(a, "the focus asked for on the top screen", onBottom = true)
        away(c, 5 * 60_000L + 20_000)
        check(a, "a long game, the library below", onBottom = true)
        swap(false)
        check(a, "the library back on top")

        assertTrue(wrong.joinToString("; "), wrong.isEmpty())
        c.pause().stop().destroy()
    }
}
