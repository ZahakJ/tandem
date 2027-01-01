package io.github.zahakj.tandem.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.SystemPrefs
import io.github.zahakj.tandem.data.SystemsData
import io.github.zahakj.tandem.data.Taking

/** What Tandem takes from ES-DE and from Cocoon (data/Taking.kt). Each row's picture is in SettingsPanels.kt. */
@Composable
fun takingSettings(): SettingSection {
    val ctx = LocalContext.current
    val d = SystemPrefs.data
    fun change(c: (SystemsData) -> SystemsData) = Taking.change(ctx, c)
    return SettingSection(Tx.s(R.string.settings_sub_esde), en = "From other apps", rows = listOf(
        SettingRow(
            Tx.s(R.string.library_take_esde_pictures), onOff(d.esDePictures), Palette.Sky, Glyph.Image, Tx.s(R.string.library_take_esde_pictures_help),
            toggle = d.esDePictures, keywords = "es-de emulationstation art covers manuals stop import off", en = "Pictures from ES-DE",
        ) { change { it.copy(esDePictures = !it.esDePictures) } },
        SettingRow(
            Tx.s(R.string.library_take_esde_videos), onOff(d.esDeVideos), Palette.Sky, Glyph.Film, Tx.s(R.string.library_take_esde_videos_help),
            toggle = d.esDeVideos, keywords = "es-de emulationstation video snaps clips playback stop off", en = "Videos from ES-DE",
        ) { change { it.copy(esDeVideos = !it.esDeVideos) } },
        SettingRow(
            Tx.s(R.string.library_take_esde_details), onOff(d.esDeDetails), Palette.Sky, Glyph.Text, Tx.s(R.string.library_take_esde_details_help),
            toggle = d.esDeDetails, keywords = "es-de emulationstation gamelist metadata description stop import off", en = "Details from ES-DE",
        ) { change { it.copy(esDeDetails = !it.esDeDetails) } },
        SettingRow(
            Tx.s(R.string.library_take_cocoon_art), onOff(d.cocoonArt), Palette.Lavender, Glyph.Layers, Tx.s(R.string.library_take_cocoon_art_help),
            toggle = d.cocoonArt, keywords = "cocoon art pictures videos covers video other apps downloaded_media stop import off", en = "Art from Cocoon",
        ) { change { it.copy(cocoonArt = !it.cocoonArt) } },
        SettingRow(
            Tx.s(R.string.library_take_cocoon_details), onOff(d.cocoonDetails), Palette.Lavender, Glyph.Info, Tx.s(R.string.library_take_cocoon_details_help),
            toggle = d.cocoonDetails, keywords = "cocoon gamelist backup metadata description stop import off", en = "Details from Cocoon",
        ) { change { it.copy(cocoonDetails = !it.cocoonDetails) } },
    ))
}
