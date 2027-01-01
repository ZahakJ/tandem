package io.github.zahakj.tandem

import android.content.Context
import android.content.Intent
import android.hardware.input.InputManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.InputDevice
import android.view.KeyEvent
import androidx.compose.runtime.getValue
import io.github.zahakj.tandem.data.mutableIntStateOf
import androidx.compose.runtime.setValue
import io.github.zahakj.tandem.data.ControllerStore
import io.github.zahakj.tandem.monitor.DeviceKind
import io.github.zahakj.tandem.ui.Host
import io.github.zahakj.tandem.ui.Panels

/**
 * Game controllers other than the handheld's own: which ones are connected, their per-controller button swap, and
 * their Home (guide) button. The handheld's own controller (the Thor's "Odin Controller", the Pocket DS's "AYANEO
 * Controller", a Retroid's "Retroid Pocket Controller") is only touched to keep a swap the player made for it when it
 * still counted as an external one (controller passthrough, which plays an external pad as the built-in one, is
 * PadLink.kt).
 */
object Gamepads {
    private val BUILT_IN_NAMES = listOf("odin", "ayaneo controller")

    /** Whether a Tandem window has input focus, so its own key handling gets the controller's buttons. */
    @Volatile
    var tandemFocused = false

    /**
     * Whether Tandem's library is the top resumed activity of the whole device. With two screens, its window keeps
     * focus on its own display while an app on the other display holds the controller, so [tandemFocused] alone
     * can't tell.
     */
    @Volatile
    var tandemTop = false

    /** Tandem really has the controller: its window is focused and it is the top activity. */
    val tandemHasController: Boolean get() = tandemFocused && tandemTop

    /** A controller as [remap] needs it; [own]: the handheld's. */
    private class Pad(val descriptor: String, val name: String?, val own: Boolean)
    private val descriptors = HashMap<Int, Pad?>()

    fun isPad(d: InputDevice?): Boolean {
        if (d == null || d.isVirtual) return false
        val s = d.sources
        return s and InputDevice.SOURCE_GAMEPAD == InputDevice.SOURCE_GAMEPAD || s and InputDevice.SOURCE_JOYSTICK == InputDevice.SOURCE_JOYSTICK
    }

    /**
     * The handheld's own controls: a controller named like a built-in one, or anything not plugged in or paired.
     * The names are needed because these handhelds' firmware flags their own controller as external.
     */
    fun isBuiltIn(d: InputDevice): Boolean = isBuiltInName(d.name, onRetroid) || !d.isExternal

    /**
     * The Odin Controller (AYN) and the AYANEO Controller (Pocket DS) are the handheld's own, whatever Android flags.
     * The Retroid Pocket Controller is on a Retroid only ([retroid]), and by its whole name.
     */
    internal fun isBuiltInName(name: String?, retroid: Boolean = false): Boolean {
        val given = name.orEmpty()
        return BUILT_IN_NAMES.any { given.contains(it, ignoreCase = true) } || retroid && given.equals(RETROID_NAME, ignoreCase = true)
    }

    private const val RETROID_NAME = "Retroid Pocket Controller"
    private val onRetroid by lazy { DeviceKind.of(Build.MANUFACTURER, Build.MODEL, aynAssistant = false) == DeviceKind.Retroid }

    /** A controller connected over Bluetooth or USB. */
    fun isExternal(d: InputDevice?): Boolean = isPad(d) && !isBuiltIn(d!!)

    fun isExternalId(deviceId: Int): Boolean = isExternal(InputDevice.getDevice(deviceId))

    /** The external controllers connected now, one entry each (a pad can show up as several input devices). */
    fun connected(): List<InputDevice> =
        InputDevice.getDeviceIds().toList().mapNotNull { InputDevice.getDevice(it) }.filter { isExternal(it) }.distinctBy { it.descriptor }

    /** The handheld's own, when a swap was ever saved for it ([io.github.zahakj.tandem.data.ControllerSettings.remembers]): Settings lists it too. */
    fun swappedOwn(): List<InputDevice> = InputDevice.getDeviceIds().toList().mapNotNull { InputDevice.getDevice(it) }
        .filter { isPad(it) && isBuiltIn(it) && ControllerStore.settings.remembers(it.descriptor, it.name) }.distinctBy { it.descriptor }

    /** The controller behind an event, or null (cached per device id; ids are never reused while running). */
    private fun padOf(deviceId: Int): Pad? = synchronized(descriptors) {
        descriptors.getOrPut(deviceId) { InputDevice.getDevice(deviceId)?.takeIf { isPad(it) }?.let { Pad(it.descriptor, it.name, isBuiltIn(it)) } }
    }

    /** Bumped when a controller connects, changes or goes away (Settings lists them live). */
    var version by mutableIntStateOf(0)
        private set
    private var watching = false

    /** Follows controllers coming and going while Tandem runs (the listener costs nothing at rest). */
    fun watch(ctx: Context) {
        if (watching) return
        watching = true
        val im = ctx.applicationContext.getSystemService(InputManager::class.java) ?: return
        PadLink.init(ctx)
        seen = seenNow()
        im.registerInputDeviceListener(object : InputManager.InputDeviceListener {
            override fun onInputDeviceAdded(deviceId: Int) = changed()
            override fun onInputDeviceRemoved(deviceId: Int) = changed()
            override fun onInputDeviceChanged(deviceId: Int) = changed()
        }, Handler(Looper.getMainLooper()))
    }

    /** What a controller is to anyone who lists them. */
    private data class Seen(val id: Int, val descriptor: String?, val name: String?, val sources: Int)
    private var seen: List<Seen> = emptyList()
    private fun seenNow() = connected().map { Seen(it.id, it.descriptor, it.name, it.sources) }

    /**
     * Android said that some input device came, changed or went. Some handhelds say so of their own keys every few seconds, for as
     * long as they lie there: only a controller that is another than before is news ([version]), or Settings is built again each time.
     */
    internal fun changed() {
        synchronized(descriptors) { descriptors.clear() }
        val now = seenNow()
        if (now != seen) { seen = now; version++ }
        PadLink.devicesChanged()
    }

    /**
     * The button as printed on the controller: the controller's own swap (Nintendo labels: the button printed A sends
     * BUTTON_B in X-input mode, so it is turned back into A). What that button does is the bindings' business
     * (Bindings.kt), Swap A and B included.
     */
    fun remap(event: KeyEvent): Int {
        var code = event.keyCode
        val swap = ControllerStore.nintendo
        if (swap.isNotEmpty() && code in SwapCodes) {
            val d = padOf(event.deviceId)
            // A linked controller's presses arrive as the handheld's own, already the right way round (PadMap).
            if (d != null && (if (d.own) PadLink.linked == null && ControllerStore.settings.swapsOwn(d.descriptor, d.name) else d.descriptor in swap)) code = when (code) {
                KeyEvent.KEYCODE_BUTTON_A -> KeyEvent.KEYCODE_BUTTON_B
                KeyEvent.KEYCODE_BUTTON_B -> KeyEvent.KEYCODE_BUTTON_A
                KeyEvent.KEYCODE_BUTTON_X -> KeyEvent.KEYCODE_BUTTON_Y
                else -> KeyEvent.KEYCODE_BUTTON_X
            }
        }
        return code
    }

    private val SwapCodes = setOf(KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BUTTON_X, KeyEvent.KEYCODE_BUTTON_Y)

    /** The intent extra that opens the game switcher when Tandem comes to the front (a held Home button). */
    const val EXTRA_OPEN = "io.github.zahakj.tandem.OPEN"

    /** Opens Tandem's game switcher, bringing Tandem to the front first. */
    fun openSwitcherFrom(ctx: Context) {
        val i = MainActivity.frontIntent(ctx)
            .addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            .putExtra(EXTRA_OPEN, "switcher")
        runCatching { ctx.startActivity(i) }
    }
}

/**
 * A controller's Home (guide) button inside Tandem. Many X-input pads send it as KEYCODE_BUTTON_MODE, which Android
 * ignores; here a tap does exactly what Home does and a hold does what "Hold the Home button" says. Which button
 * counts is the Controller Home command's binding (Bindings.kt; Chords hands its presses here). Outside Tandem the
 * optional [ControllerHomeService] does the same for the guide button itself.
 */
object HomeButton {
    const val HOLD_MS = 550L
    private val handler = Handler(Looper.getMainLooper())
    private var pressed = false
    private var held = false

    private val hold = Runnable {
        if (pressed && !held) { held = true; holdAction(null) }
    }

    /** The Controller Home button went [down], or came up. */
    fun press(down: Boolean) {
        handler.removeCallbacks(hold)
        if (down) {
            pressed = true; held = false
            handler.postDelayed(hold, HOLD_MS)
        } else {
            if (pressed && !held) home()
            pressed = false
        }
    }

    /** Tandem lost focus mid-press: the release may never come. */
    fun reset() { handler.removeCallbacks(hold); pressed = false; held = true }

    /** The same as Android's Home while Tandem is in front (see Host.onNewIntent). */
    fun home() {
        Host.onNewIntent(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), returning = false)
    }

    /** A held Home button: Android's recent apps (through the service, when it is on) or Tandem's game switcher. */
    fun holdAction(ctx: Context?) {
        val service = ControllerHomeService.instance
        if (ControllerStore.settings.holdHome == "recents" && service != null) {
            service.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_RECENTS)
        } else if (ctx != null) {
            Gamepads.openSwitcherFrom(ctx)
        } else if (!Panels.switcher) {
            Panels.openSwitcher()
        }
    }
}
