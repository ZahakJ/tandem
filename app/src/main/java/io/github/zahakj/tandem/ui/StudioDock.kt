package io.github.zahakj.tandem.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.RunningGames
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.data.Store

/**
 * Choose dock apps, in the Studio: the dock's apps in their order, then every other app. A puts the one under the
 * highlight on the dock or takes it off, L1 and R1 move it along. Each press changes the dock on the home at once and
 * is part of the draft like any other option. Nothing here ever opens an app.
 */
internal object DockPicker {
    /** The row this is, by its English label. */
    const val ROW = "Choose dock apps"

    /** Every app that can sit on the dock: Tandem's own, then the handheld's by name. Read as the picker opens. */
    var apps by mutableStateOf<List<AppEntry>>(emptyList())
        private set

    /** The app under the highlight. */
    var at by mutableStateOf<String?>(null)
        private set

    fun start(ctx: Context) {
        val own = BuiltInApps.all.map { AppEntry(it.key, it.title) }
        if (apps.isEmpty()) apps = own
        at = list(ctx).firstOrNull()
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        Thread({
            val all = own + runCatching { Dock.allApps(ctx) }.getOrDefault(emptyList())
            main.post { apps = all; if (at == null) at = list(ctx).firstOrNull() }
        }, "tandem-dock-apps").apply { priority = Thread.MIN_PRIORITY + 1 }.start()
    }

    /** The dock's apps in their order, then the rest. */
    fun list(ctx: Context): List<String> = order(Dock.pinned(ctx), apps.map { it.pkg })

    fun order(dock: List<String>, all: List<String>): List<String> = dock + all.filter { it !in dock }

    fun label(ctx: Context, key: String): String =
        apps.firstOrNull { it.pkg == key }?.label ?: Dock.builtIn(key)?.title ?: RunningGames.appLabel(ctx, key)

    fun onDock(ctx: Context, key: String? = at): Boolean = key != null && key in Dock.pinned(ctx)

    fun index(ctx: Context): Int = list(ctx).indexOf(at).coerceAtLeast(0)

    fun go(key: String) { at = key }

    /** Left or right along the strip; false at its ends. */
    fun step(ctx: Context, by: Int): Boolean {
        val all = list(ctx)
        if (all.isEmpty()) return false
        val next = all[(index(ctx) + by).coerceIn(0, all.lastIndex)]
        if (next == at) return false
        at = next
        return true
    }

    /** On the dock, at its end, or off it. The highlight stays on the app. */
    fun toggle(ctx: Context) {
        val key = at ?: return
        val now = Dock.pinned(ctx)
        HomeStore.updateSettings { it.copy(dock = toggled(now, key)) }
    }

    fun toggled(dock: List<String>, key: String): List<String> = if (key in dock) dock - key else dock + key

    /** One place along the dock; false when it is not on the dock or already at that end. */
    fun move(ctx: Context, by: Int): Boolean {
        val key = at ?: return false
        val before = Dock.pinned(ctx)
        if (key !in before) return false
        Dock.move(ctx, key, by)
        return Dock.pinned(ctx) != before
    }
}

/**
 * Bar icons, in the Studio: the system bar's buttons as they stand in the bar. A puts the one under the highlight
 * away or brings it back, and the bar on the home follows at once. Their order stays Tandem's own.
 */
internal object BarPicker {
    /** The row this is, by its English label. */
    const val ROW = "Bar icons"

    /** The button under the highlight. */
    var at by mutableStateOf<String?>(null)
        private set

    fun list(): List<String> = SystemBar.there()

    /** It stands in the dock, so not in the bar too: A moves it to the bar. */
    fun docked(id: String): Boolean = Dock.shownNow() && "tandem:$id" in HomeStore.settings.dock.orEmpty()

    fun start() { at = list().firstOrNull() }

    fun shown(id: String? = at): Boolean = id != null && id !in Store.settings.look.barHidden && !docked(id)

    fun go(id: String) { at = id }

    /** Left or right along the strip; false at its ends. */
    fun step(by: Int): Boolean {
        val all = list()
        if (all.isEmpty()) return false
        val next = all[(all.indexOf(at).coerceAtLeast(0) + by).coerceIn(0, all.lastIndex)]
        if (next == at) return false
        at = next
        return true
    }

    fun toggle() {
        val id = at ?: return
        if (docked(id)) {
            HomeStore.updateSettings { it.copy(dock = it.dock.orEmpty() - "tandem:$id") }
            Store.updateSettings { it.copy(look = it.look.copy(barHidden = it.look.barHidden - id)) }
        } else Store.updateSettings { it.copy(look = it.look.copy(barHidden = toggled(it.look.barHidden, id))) }
    }

    /** Kept in the bar's order, so the same buttons put away are the same list, whichever went first. */
    fun toggled(hidden: List<String>, id: String): List<String> = SystemBar.ids.filter { (it in hidden) != (it == id) }
}

/**
 * Dock style as one choice: the bar's shape and whether anything lies behind it, which the look keeps as two values
 * (dockStyle, dockBackground). Icons only never has a ground, whatever the second one says.
 */
internal object DockLooks {
    const val PLAIN = "plain"
    const val SHELF_PLAIN = "shelf-plain"

    /** The choice a look comes to. */
    fun of(look: io.github.zahakj.tandem.data.Look): String = of(look.dockStyle, look.dockBackground, named(look.homeLayout))

    /** The homes whose dock names its apps. The grid's never does: with nothing behind it, it is its icons only. */
    fun named(layout: String): Boolean = layout != "grid"

    fun of(style: String, ground: Boolean, named: Boolean = true): String = when {
        style == "minimal" || (!named && !ground) -> "minimal"
        style == "shelf" -> if (ground) "shelf" else SHELF_PLAIN
        else -> if (ground) "bar" else PLAIN
    }

    fun style(id: String): String = when (id) { "minimal" -> "minimal"; "shelf", SHELF_PLAIN -> "shelf"; else -> "bar" }

    fun ground(id: String): Boolean = id == "bar" || id == "shelf"

    fun put(look: io.github.zahakj.tandem.data.Look, id: String): io.github.zahakj.tandem.data.Look =
        look.copy(dockStyle = style(id), dockBackground = if (id == "minimal") look.dockBackground else ground(id))

    /** Every choice, each with its name; the shelf with nothing behind it only while it is the one in use. */
    fun all(look: io.github.zahakj.tandem.data.Look): List<Pair<String, String>> = listOfNotNull(
        "bar" to Tx.s(R.string.home_dock_style_bar),
        "shelf" to Tx.s(R.string.home_dock_style_shelf),
        (PLAIN to Tx.s(R.string.studio_dock_style_plain)).takeIf { named(look.homeLayout) },
        (SHELF_PLAIN to Tx.s(R.string.studio_dock_style_shelf_plain)).takeIf { of(look) == SHELF_PLAIN },
        "minimal" to Tx.s(R.string.home_dock_style_minimal),
    )
}
