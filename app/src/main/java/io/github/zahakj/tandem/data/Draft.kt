package io.github.zahakj.tandem.data

/**
 * A draft of how Tandem looks: while one is open, the stores that hold the look (the settings, the home's, the
 * extras', the icon grid, the widgets and the tools' layouts) change in memory only, and nothing of it reaches their files until
 * [commit]. [discard] puts back what was there when the draft began (or was last committed). A Tandem that stops
 * mid-draft starts again from its files: the saved state.
 *
 * The stores ask [on] where they write, so every row that changes one of them is covered, whoever wrote it. What is
 * not a setting is never held back: a game's details, play sessions, journal notes, saved setups, downloaded files.
 */
object Draft {
    @Volatile
    var on: Boolean = false
        private set

    private class Base(val settings: Settings, val home: HomeSettings, val extras: ExtrasSettings, val grid: IconGridConfig, val widgets: WidgetConfig, val undos: Int, val tools: ToolsState)

    private var base: Base? = null

    /** The layouts of the tools as they are saved while a draft is open; null without one. */
    val savedTools: ToolsState? get() = base?.takeIf { on }?.tools

    private fun take() = Base(Store.allSettings, HomeStore.settings, ExtrasStore.settings, IconGridStore.config, WidgetStore.config, IconGridStore.undoCount(), ToolsStore.state)

    /** Starts a draft; one already open stays as it is. */
    fun begin() {
        if (on) return
        base = take()
        on = true
    }

    /** Whether anything differs from what is saved. */
    val dirty: Boolean
        get() {
            val b = base ?: return false
            return on && (b.settings != Store.allSettings || b.home != HomeStore.settings || b.extras != ExtrasStore.settings ||
                b.grid != IconGridStore.config || b.widgets != WidgetStore.config || b.tools != ToolsStore.state)
        }

    /** Writes the draft as it stands; it stays open, and what was written is what [discard] goes back to. */
    fun commit() {
        val b = base ?: return
        if (!on) return
        on = false
        try {
            if (b.settings != Store.allSettings) Store.updateSettings { it }
            if (b.home != HomeStore.settings) HomeStore.updateSettings { it }
            if (b.extras != ExtrasStore.settings) ExtrasStore.update { it }
            if (b.grid != IconGridStore.config) IconGridStore.update { it }
            if (b.widgets != WidgetStore.config) WidgetStore.update { it }
            if (b.tools != ToolsStore.state) ToolsStore.write()
            IconGridStore.keepUndos()
        } finally {
            on = true
        }
        base = take()
    }

    /** Everything back as it was saved; the draft stays open. */
    fun discard() {
        val b = base ?: return
        if (!on) return
        if (b.settings != Store.allSettings) Store.updateSettings { b.settings }
        if (b.home != HomeStore.settings) HomeStore.updateSettings { b.home }
        if (b.extras != ExtrasStore.settings) ExtrasStore.update { b.extras }
        if (b.grid != IconGridStore.config) IconGridStore.put(b.grid)
        if (b.widgets != WidgetStore.config) WidgetStore.update { b.widgets }
        if (b.tools != ToolsStore.state) ToolsStore.update { b.tools }
        IconGridStore.trimUndos(b.undos)
    }

    /** Ends the draft: [discard] first to drop it, [commit] first to keep it. What is in memory is then written as it changes. */
    fun end() {
        on = false
        base = null
    }
}
