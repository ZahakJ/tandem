package io.github.zahakj.tandem.monitor

/*
 * Settings › Playing › Monitor panel (pure, tested in PanelChoiceTest): who answers the button for a panel. It is
 * one choice over the settings that were always there (MonitorSettings.shortcut, middle and the picked button), so
 * nobody's setup changes by itself, and each handheld offers only what it can do:
 *
 * - The Thor: Tandem's panel, AYN's, or both on its middle button (a press for Tandem, a hold for AYN).
 * - A Retroid whose maker's panel is there: Tandem's, Retroid's, or both, on its own monitor button (a press stays
 *   Retroid's, two are Tandem's). Its own button is a choice only once it has been seen to reach Tandem
 *   ([MonitorSettings.ownButton]), and while Tandem can close Retroid's panel again (RetroidPanel.kt). A picked button is
 *   Tandem's alone: no app can open the maker's panel, whose own button goes on opening it.
 * - Anything else: Tandem's panel on a picked button, or nothing.
 */

/** Whose panel the handheld came with. */
enum class Maker(val label: String) { Ayn("AYN"), Retroid("Retroid") }

enum class PanelChoice(val id: String) {
    Tandem("tandem"), Maker("maker"), Both("both"), Off("off");

    companion object {
        fun of(id: String?): PanelChoice? = entries.firstOrNull { it.id == id }
    }
}

object PanelChoices {
    /** Both only on the maker's own button: the Thor's, or a Retroid's that can be given to Tandem ([own]). */
    fun offered(maker: Maker?, own: Boolean): List<PanelChoice> = when {
        maker == null -> listOf(PanelChoice.Tandem, PanelChoice.Off)
        maker == Maker.Ayn || own -> listOf(PanelChoice.Tandem, PanelChoice.Maker, PanelChoice.Both)
        else -> listOf(PanelChoice.Tandem, PanelChoice.Maker)
    }

    /** What [s] amounts to now. */
    fun of(s: MonitorSettings, kind: DeviceKind, maker: Maker?): PanelChoice {
        val sc = Shortcuts.resolve(s, kind)
        val none = if (maker == null) PanelChoice.Off else PanelChoice.Maker
        return when {
            sc.source == ShortcutSource.Device -> when (s.middleMode) {
                MiddleMode.Monitor -> PanelChoice.Tandem
                MiddleMode.Ayn -> none
                MiddleMode.Split -> PanelChoice.Both
            }
            sc.keyActive -> PanelChoice.Tandem
            else -> none
        }
    }

    /**
     * Where [choice] would come from: the button in use, else the handheld's own where it can be given ([own]), else one
     * picked before. Null: pick one.
     */
    fun button(s: MonitorSettings, choice: PanelChoice, kind: DeviceKind, own: Boolean = Shortcuts.ownButton(s, kind)): ShortcutSource? {
        // The maker's panel can't be opened by another button, so both are always on its own.
        if (choice == PanelChoice.Both) return ShortcutSource.Device.takeIf { own }
        val sc = Shortcuts.resolve(s, kind)
        return when {
            sc.source == ShortcutSource.Device || sc.keyActive -> sc.source
            own -> ShortcutSource.Device
            s.shortcutKey != null -> ShortcutSource.Key
            else -> null
        }
    }

    /** [s] with [choice] made; null when a button has to be picked first ([picked]). */
    fun choose(s: MonitorSettings, choice: PanelChoice, kind: DeviceKind, own: Boolean = Shortcuts.ownButton(s, kind)): MonitorSettings? = when (choice) {
        PanelChoice.Off -> s.copy(shortcut = ShortcutSource.Off.id)
        PanelChoice.Maker ->
            if (kind == DeviceKind.Thor) s.copy(shortcut = ShortcutSource.Device.id, middle = MiddleMode.Ayn.id)
            else s.copy(shortcut = ShortcutSource.Off.id)
        else -> button(s, choice, kind, own)?.let { on(s, choice, it) }
    }

    /** [s] with [choice] on [source]: the handheld's own button, or the picked one (Tandem's panel only). */
    fun on(s: MonitorSettings, choice: PanelChoice, source: ShortcutSource): MonitorSettings =
        if (source == ShortcutSource.Device) s.copy(shortcut = source.id, middle = (if (choice == PanelChoice.Both) MiddleMode.Split else MiddleMode.Monitor).id)
        else s.copy(shortcut = source.id)

    /** [picked] on a handheld with one screen: the first button ever picked opens the menu; one that opened the Monitor goes on doing so. */
    fun pickedOnOne(s: MonitorSettings, choice: PanelChoice, key: Int?): MonitorSettings {
        val had = s.shortcutKey != null || s.shortcut != null && s.shortcut != ShortcutSource.Off.id
        return picked(s, choice, key).let { if (had || s.oneOpens != null) it else it.copy(oneOpens = MonitorSettings.OPENS_MENU) }
    }

    /** The panel took the button [key]: the menu over the game, if it was the menu's, has none any more. */
    fun menuGivesUp(s: MonitorSettings, key: Int?): MonitorSettings = if (key != null && s.menuKey == key) s.copy(menu = false, menuKey = null) else s

    /** A button was pressed for [choice]: [key], or the handheld's own when null. */
    fun picked(s: MonitorSettings, choice: PanelChoice, key: Int?): MonitorSettings =
        if (key == null) on(s.copy(ownButton = true), choice, ShortcutSource.Device) else on(s.copy(shortcutKey = key), choice, ShortcutSource.Key)
}
