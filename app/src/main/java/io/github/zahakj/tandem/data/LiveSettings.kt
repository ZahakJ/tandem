package io.github.zahakj.tandem.data

import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.structuralEqualityPolicy

/*
 * The settings read field by field. [Store.allSettings] is one state: everything that read a setting (nearly four
 * hundred places) was recomposed whenever any setting changed, a layout tried from Start or a slider moved in Settings.
 * Each field here is its own derived state, so a reader is told only when what it read changed. The fields are those
 * of [Settings] and [Look]; LiveSettingsTest checks none is missing.
 */

/** One field of the settings, as its own state: readers hear of it only when its value changes. */
private fun <T> field(read: () -> T): State<T> = derivedStateOf(structuralEqualityPolicy(), read)

/** [Settings], field by field ([Store.settings]). */
class LiveSettings internal constructor(private val s: () -> Settings) {
    val sort: SortOrder by field { s().sort }
    val ignoreArticles: Boolean by field { s().ignoreArticles }
    val favoritesFirst: Boolean by field { s().favoritesFirst }
    val showHidden: Boolean by field { s().showHidden }
    val showTitles: Boolean by field { s().showTitles }
    val keepCoverRatio: Boolean by field { s().keepCoverRatio }
    val autoImportDone: Boolean by field { s().autoImportDone }
    val bottomMode: String by field { s().bottomMode }
    val reduceMotion: Boolean by field { s().reduceMotion }
    val welcomeDone: Boolean by field { s().welcomeDone }
    val setupAt: String? by field { s().setupAt }
    val setupPicks: Map<String, String> by field { s().setupPicks }
    val cocoonSetupDone: Boolean by field { s().cocoonSetupDone }
    val hiddenFolders: List<HiddenFolder> by field { s().hiddenFolders }
    val batterySaver: BatteryBefore? by field { s().batterySaver }
    val watchFolders: Boolean by field { s().watchFolders }
    val gamePictures: Boolean by field { s().gamePictures }
    val checkUpdates: Boolean by field { s().checkUpdates }
    val whatsNewSeen: String? by field { s().whatsNewSeen }
    val whatsNew: Boolean by field { s().whatsNew }
    val rowOffered: Boolean by field { s().rowOffered }
    val accessTold: Boolean by field { s().accessTold }
    val wifiList: io.github.zahakj.tandem.RadioListPrefs by field { s().wifiList }
    val btList: io.github.zahakj.tandem.RadioListPrefs by field { s().btList }

    val calmDefault: Boolean by field { s().calmDefault }
    /** [Settings.look], field by field. */
    val look = LiveLook { s().look }
}

/** [Look], field by field. */
class LiveLook internal constructor(private val look: () -> Look) {
    val theme: String by field { look().theme }
    val accent: String? by field { look().accent }
    val highlightColor: String by field { look().highlightColor }
    val highlight: String? by field { look().highlight }
    val highlightThickness: Float? by field { look().highlightThickness }
    val highlightTravel: Boolean by field { look().highlightTravel }
    val focusScale: Float? by field { look().focusScale }
    val corner: Float? by field { look().corner }
    val material: String? by field { look().material }
    val motion: String? by field { look().motion }
    val cardShape: String by field { look().cardShape }
    val shelfLook: String by field { look().shelfLook }
    val gridSize: String by field { look().gridSize }
    val systemTiles: String by field { look().systemTiles }
    val wallTop: String by field { look().wallTop }
    val wallBottom: String by field { look().wallBottom }
    val wallDim: Float by field { look().wallDim }
    val wallFrames: Map<String, ArtFrame> by field { look().wallFrames }
    val homeLayout: String by field { look().homeLayout }
    val spotlightRail: String by field { look().spotlightRail }
    val spotlightBackdrop: String by field { look().spotlightBackdrop }
    val spotlightMotion: Boolean by field { look().spotlightMotion }
    val orbitGroups: String by field { look().orbitGroups }
    val orbitContinue: Boolean by field { look().orbitContinue }
    val stageGroups: String by field { look().stageGroups }
    val stageCovers: String by field { look().stageCovers }
    val stageBackdrop: String by field { look().stageBackdrop }
    val gameView: String by field { look().gameView }
    val gameViews: Map<String, String> by field { look().gameViews }
    val folderPopup: Boolean by field { look().folderPopup }
    val gridHeroSplit: Float by field { look().gridHeroSplit }
    val gridAcross: Int by field { look().gridAcross }
    val gridRows: Int by field { look().gridRows }
    val gridRowsBelow: Int by field { look().gridRowsBelow }
    val oneRow: OneRow? by field { look().oneRow }
    val gridHighlight: Boolean by field { look().gridHighlight }
    val gridScroll: String by field { look().gridScroll }
    val gridRoundness: Float by field { look().gridRoundness }
    val tileFrame: String by field { look().tileFrame }
    val gridGap: Float by field { look().gridGap }
    val gridLabels: Boolean by field { look().gridLabels }
    val gridDetails: String by field { look().gridDetails }
    val gridFolders: String by field { look().gridFolders }
    val worldStart: String by field { look().worldStart }
    val consoleRecent: Int by field { look().consoleRecent }
    val xButton: String by field { look().xButton }
    val swapStyle: String by field { look().swapStyle }
    val iconPack: String by field { look().iconPack }
    val artSet: String? by field { look().artSet }
    val systemArt: String? by field { look().systemArt }
    val nowPlaying: Boolean by field { look().nowPlaying }
    val videoDelayMs: Int by field { look().videoDelayMs }
    val systemBar: Boolean by field { look().systemBar }
    val barStyle: String by field { look().barStyle }
    val barButtons: String by field { look().barButtons }
    val barColors: Map<String, String> by field { look().barColors }
    val barHidden: List<String> by field { look().barHidden }
    val barIcons: List<String>? by field { look().barIcons }
    val barLine: List<String> by field { look().barLine }
    val zoomHint: Boolean by field { look().zoomHint }
    val zoomHintAt: String? by field { look().zoomHintAt }
    val hintsAt: String? by field { look().hintsAt }
    val cornerHints: Boolean by field { look().cornerHints }
    val gameCounts: String by field { look().gameCounts }
    val cornerButtons: Boolean by field { look().cornerButtons }
    val dockStyle: String by field { look().dockStyle }
    val dockTop: Boolean by field { look().dockTop }
    val dockAutoHide: Boolean by field { look().dockAutoHide }
    val dockBackground: Boolean by field { look().dockBackground }
    val dockCount: Int by field { look().dockCount }
    val dockIconShape: String by field { look().dockIconShape }
    val appIconPack: String? by field { look().appIconPack }
    val appIconMask: Boolean by field { look().appIconMask }
    val homeSections: List<String> by field { look().homeSections }
    val homeRows: List<RowSpec> by field { look().homeRows }
    val fullscreenFolders: Boolean by field { look().fullscreenFolders }
    val heroSplit: Float by field { look().heroSplit }
    val heroLogoScale: Float by field { look().heroLogoScale }
    val heroFolderLogoScale: Float by field { look().heroFolderLogoScale }
    val capturePile: Boolean by field { look().capturePile }
    val wrapNew: Boolean by field { look().wrapNew }
    val nameCard: Boolean by field { look().nameCard }
    val heroGradient: String by field { look().heroGradient }
    val videoSnaps: Boolean by field { look().videoSnaps }
    val kenBurns: Boolean by field { look().kenBurns }
    val battery: Boolean by field { look().battery }
    val batteryStyle: String? by field { look().batteryStyle }
    val topShortcuts: Boolean by field { look().topShortcuts }
    val clock: String by field { look().clock }
    val prompts: String by field { look().prompts }
    val overGame: OverGame by field { look().overGame }
    val hintStyle: String by field { look().hintStyle }
    val swapAB: Boolean by field { look().swapAB }
    val swapXY: Boolean by field { look().swapXY }
    val singleScreen: Boolean by field { look().singleScreen }
    val swapScreens: Boolean by field { look().swapScreens }
    val sounds: Boolean by field { look().sounds }
    val soundVolume: Float by field { look().soundVolume }
    val soundPack: String by field { look().soundPack }
    val soundFiles: String by field { look().soundFiles }
    val music: Boolean by field { look().music }
    val musicVolume: Float by field { look().musicVolume }
    val gameSoundbites: Boolean by field { look().gameSoundbites }
    val gameSoundbiteVolume: Float by field { look().gameSoundbiteVolume }
    val gameSoundbiteDelayMs: Int by field { look().gameSoundbiteDelayMs }
    val myMusic: Boolean by field { look().myMusic }
    val soundtrack: String? by field { look().soundtrack }
    val soundtrackPicked: Boolean by field { look().soundtrackPicked }
    val musicShuffle: Boolean by field { look().musicShuffle }
    val placeMusic: Boolean by field { look().placeMusic }
    val pipVoice: Boolean by field { look().pipVoice }
    val splash: Boolean by field { look().splash }
    val packParts: Map<String, PackParts> by field { look().packParts }
    val iconStyle: String? by field { look().iconStyle }
    val tileArt: String? by field { look().tileArt }
    val artSubject: String? by field { look().artSubject }
    val font: String? by field { look().font }

    /** [Look.openView]. */
    val openView: String by field { look().openView }
    /** [Look.soundtrackId]. */
    val soundtrackId: String by field { look().soundtrackId }
    /** [Look.batteryShow]. */
    val batteryShow: String by field { look().batteryShow }
}
