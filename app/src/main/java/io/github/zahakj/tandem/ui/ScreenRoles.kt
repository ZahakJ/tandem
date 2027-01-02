package io.github.zahakj.tandem.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import android.view.Display
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import io.github.zahakj.tandem.data.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import io.github.zahakj.tandem.LaunchDisplay
import io.github.zahakj.tandem.MainActivity
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.SystemPrefs

/**
 * Which screen shows what. Normally the library is on the main (top) display and details are on the second
 * (bottom) display. Single-screen mode leaves the second display alone. Swapped mode puts the library on the
 * bottom screen and details on the top one.
 *
 * Swapping never moves the activity: the activity always lives on the top display (so games, Home and the
 * controller all keep working as usual) and the bottom display is always the [BottomScreen] presentation. What
 * swaps is the content: the presentation composes the library ([LibraryRoot]) and the activity composes the
 * details ([BottomContent]). Controller keys still arrive at the activity, which hands the D-pad and A on to the
 * presentation's view ([BottomScreen.forwardKey]); Back and the other buttons are handled where they always are.
 * It is instant, and if the bottom screen can't take the controls the screens swap back with a friendly note.
 */
object ScreenRoles {
    private const val TAG = "Tandem"

    /** True while the bottom-screen presentation is showing. */
    var bottomShowing by mutableStateOf(false)
        internal set

    /** When the screens last swapped (uptime ms), so the new content can fade in. */
    var swappedAt = 0L
        private set

    private fun secondary(ctx: Context): Display? = LaunchDisplay.presentation(ctx)

    /** There is a second screen Tandem's bottom screen can show on ([watch] keeps it so). */
    var hasBottom by mutableStateOf(true)
        internal set

    /** A second screen only games and apps can use (a display that takes no page of Tandem's). */
    internal var plainSecond by mutableStateOf(false)

    /** Games and apps can start on another screen: which one is a choice, whatever shows Tandem's own pages there. */
    val gamesHaveSecond: Boolean get() = hasBottom || plainSecond

    /**
     * Everything has to fit the one screen there is: the device has no other, or single screen mode is on. What the
     * bottom screen would hold shows on this one, and what is only for the bottom screen isn't offered.
     */
    val oneScreen: Boolean get() = SystemPrefs.data.singleScreen || !hasBottom

    /** The words for this handheld: [two] with a second screen in use, [one] with none ([oneScreen]). */
    fun words(@androidx.annotation.StringRes two: Int, @androidx.annotation.StringRes one: Int): Int = if (oneScreen) one else two

    /** An app has the bottom screen while Tandem is in front (one moved or opened down there): Tandem's own isn't up. */
    var bottomTaken by mutableStateOf(false)
        internal set

    /** What has the bottom screen while it is [bottomTaken]: a game, another app (false), or something Tandem didn't send there (null). */
    internal var gameBelow by mutableStateOf<Boolean?>(null)

    /** A game has the other screen while Tandem is in front on this one ([gameOnOther]). */
    fun gameOnOther(): Boolean = gameOnOther(
        bottomTaken, io.github.zahakj.tandem.SecondaryHome.inFront, gameBelow, io.github.zahakj.tandem.GameCompanion.gameMaybeBelow(),
        io.github.zahakj.tandem.RunningGames.list.isNotEmpty(), plain = !hasBottom && plainSecond,
        used = gamesHaveSecond && !SystemPrefs.data.singleScreen,
    )

    /** Tandem is back in front with no page of its own for the other screen: what was sent there before says nothing any more. */
    internal fun noPageBelow() {
        gameBelow = null
        // Only Tandem's own page shows that the screen is free again, and here none ever comes.
        if (!hasBottom) bottomTaken = false
    }

    /**
     * The same from what is known. A game merely left open behind Tandem ([open]) has no screen at all; it counts only
     * where something stands over the bottom screen ([taken], and not Tandem's own [home] there) and Tandem didn't send
     * it there itself ([below]), or on a second screen that is never Tandem's ([plain]). [started]: the game Tandem
     * started last went there, which is all there is to go on without device access. Without a second screen in use
     * ([used]) nothing is there. Plain, for tests.
     */
    internal fun gameOnOther(taken: Boolean, home: Boolean, below: Boolean?, started: Boolean, open: Boolean, plain: Boolean, used: Boolean): Boolean =
        used && (plain && open || taken && !home && (below ?: (started || open)))

    /**
     * The library has only this screen to show things on right now: there is no other ([oneScreen]), or an app has it,
     * the bottom one ([bottomTaken]) or the top one ([io.github.zahakj.tandem.LibraryGuest]). Unlike [oneScreen] it
     * passes, so what the other screen has to offer stays on offer.
     */
    val alone: Boolean get() = oneScreen || bottomTaken || io.github.zahakj.tandem.LibraryGuest.up

    private var watching = false

    /** Knows from now on whether there is a second screen: at once, and whenever one is plugged in or taken away. */
    fun watch(ctx: Context) {
        val app = ctx.applicationContext
        hasBottom = runCatching { secondary(app) != null }.getOrDefault(true)
        plainSecond = runCatching { LaunchDisplay.secondary(app) != null }.getOrDefault(false)
        if (watching) return
        watching = true
        runCatching {
            app.getSystemService(android.hardware.display.DisplayManager::class.java)?.registerDisplayListener(object : android.hardware.display.DisplayManager.DisplayListener {
                override fun onDisplayAdded(id: Int) = again()
                override fun onDisplayRemoved(id: Int) = again()
                override fun onDisplayChanged(id: Int) = Unit
                private fun again() {
                    hasBottom = runCatching { secondary(app) != null }.getOrDefault(hasBottom)
                    plainSecond = runCatching { LaunchDisplay.secondary(app) != null }.getOrDefault(plainSecond)
                }
            }, android.os.Handler(android.os.Looper.getMainLooper()))
        }
    }

    /** The library is on the bottom screen right now. */
    val libraryOnBottom: Boolean
        get() = bottomShowing && swapped && !SystemPrefs.data.singleScreen

    /** [swapFailed] put the screens back: until Tandem starts again, or the player swaps them. */
    private var putBack by mutableStateOf(false)

    /** The library belongs on the bottom screen: the player's choice, unless it had to be put back. */
    val swapped: Boolean get() = Store.settings.look.swapScreens && !putBack

    /** The player's own choice, from a setting or X: what was put back no longer counts. */
    fun choose(swap: Boolean) {
        putBack = false
        if (Store.settings.look.swapScreens != swap) Store.updateSettings { it.copy(look = it.look.copy(swapScreens = swap)) }
    }

    /** Whether X swaps the screens here (rather than opening search). Never while an app has the top screen (LibraryGuest), nor with one screen. */
    fun xSwaps(): Boolean = if (io.github.zahakj.tandem.LibraryGuest.up || oneScreen) false else when (Store.settings.look.xButton) {
        "swap" -> true
        "search" -> false
        // Stage keeps X for Find (its page's games, StageHome.kt), like search everywhere else.
        else -> (IconGrid.enabled || Orbit.enabled) && Nav.route == Route.Home
    }

    /** X: swaps the screens when that's what X does here. Returns false when X should search instead. */
    fun onX(ctx: Context): Boolean {
        if (!xSwaps()) return false
        toggle(ctx)
        return true
    }

    /** Swaps the screens (or swaps them back), remembering the choice. */
    fun toggle(ctx: Context) {
        when {
            SystemPrefs.data.singleScreen -> Toasts.show(Tx.s(R.string.screens_swap_single))
            !bottomShowing && secondary(ctx) == null -> Toasts.show(Tx.s(R.string.screens_swap_no_second))
            !bottomShowing -> Toasts.show(Tx.s(R.string.screens_swap_busy))
            SwapFx.busy -> Unit
            else -> {
                Sounds.swap()
                // The choreography (SwapFx.kt) takes both screens' pictures first, then swaps inside it.
                SwapFx.swap {
                    swappedAt = SystemClock.uptimeMillis()
                    choose(!swapped)
                }
            }
        }
    }

    /** The bottom screen couldn't take the controls: put everything back and say so. For now only: the choice itself stays, the next start may well do. */
    fun swapFailed() {
        if (!swapped) return
        swappedAt = SystemClock.uptimeMillis()
        putBack = true
        Toasts.show(Tx.s(R.string.screens_swap_failed))
    }

    /**
     * Older versions moved the whole activity to the bottom display for swapped mode. If Tandem was left there,
     * bring it back to the main display. Returns true when the activity is being relaunched there.
     */
    fun ensureLibraryDisplay(activity: Activity): Boolean {
        val current = activity.display?.displayId ?: Display.DEFAULT_DISPLAY
        if (current == Display.DEFAULT_DISPLAY) return false
        return try {
            val intent = MainActivity.frontIntent(activity)
            val options = android.app.ActivityOptions.makeBasic().setLaunchDisplayId(Display.DEFAULT_DISPLAY).toBundle()
            val app = activity.applicationContext
            activity.finishAndRemoveTask()
            app.startActivity(intent, options)
            true
        } catch (t: Throwable) {
            Log.w(TAG, "Couldn't move Tandem back to the main display", t)
            false
        }
    }

    /** Shows the bottom screen (details, or the library when swapped). Null in single-screen mode or with one display. */
    fun showDetails(activity: MainActivity): BottomScreen? {
        if (SystemPrefs.data.singleScreen) return null
        return BottomScreen.showOn(activity)
    }

    /**
     * Games open on the main display, said outright with two screens: without it Android starts a new task on the
     * screen keys last went to, which is the bottom one just after the companion opened there (or after a touch on it).
     */
    fun gameLaunchOptions(ctx: Context): Bundle? =
        if (io.github.zahakj.tandem.LaunchDisplay.dualScreen(ctx))
            android.app.ActivityOptions.makeBasic().setLaunchDisplayId(android.view.Display.DEFAULT_DISPLAY).toBundle()
        else null
}

/**
 * What to do when the library on the bottom screen can't take a key: nothing there holds the focus, and asking for it
 * found nothing to focus. Checked [GRACE_MS] after such a key (so it is put right within a second) and once after
 * the bottom screen shows the library.
 */
object ControlsGuard {
    const val GRACE_MS = 700L
    /** The longest a loaded home is waited for that shows nothing to focus yet; after it the controls come back whatever the reason. */
    const val LAID_OUT_MS = 15_000L

    enum class Fix {
        /** Fine now (the focus arrived, or the library isn't on the bottom screen any more). */
        None,
        /** No library and nothing loading it: load it (its splash has nothing to focus). */
        Load,
        /** Still loading, or loaded with nothing drawn yet: the library takes the focus by itself once it shows. */
        Wait,
        /** The library's home screen is there but the bottom screen can't hold the controls: swap back. */
        SwapBack,
    }

    /**
     * [onHome]: the library shows its home screen, which always has something to focus. Another screen may have
     * nothing to focus (B, which never goes through the bottom screen, still leads home), so it isn't swapped away.
     * [laidOut]: something has been there for [GRACE_MS]. The games are loaded before the first tile is there, on a slow
     * start by a good while, and a swap is kept: it must not come from looking too early.
     */
    fun decide(libraryOnBottom: Boolean, focused: Boolean, libraryLoaded: Boolean, scanning: Boolean, onHome: Boolean, laidOut: Boolean): Fix = when {
        !libraryOnBottom || focused -> Fix.None
        !libraryLoaded -> if (scanning) Fix.Wait else Fix.Load
        onHome -> if (laidOut) Fix.SwapBack else Fix.Wait
        else -> Fix.None
    }
}

