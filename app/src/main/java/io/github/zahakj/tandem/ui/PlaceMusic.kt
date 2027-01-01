package io.github.zahakj.tandem.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.data.Store
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/**
 * A tune for each place (Look.placeMusic): the home keeps the soundtrack that was chosen, and Settings, the shop, the
 * Plaza, the play stats and the Gallery each have one of Tandem's others. Only the built-in music: a theme's or the player's own
 * songs play on everywhere.
 */
internal object PlaceMusic {
    /** How long somebody has to stay before the tune changes: a look in and out leaves the music alone. */
    const val STAY_MS = 900L

    /** The soundtrack of [route]; null where the chosen one plays. */
    fun of(route: Route): String? = when (route) {
        // Where the soundtrack is chosen, the chosen one is heard.
        is Route.SettingsPage -> if (route.id.substringBefore('/') == "sound") null else "lamp"
        Route.Settings, Route.Systems, Route.Appearance, Route.ThemePacks, Route.ShareLook, Route.GetLook, Route.GameFolders, Route.Scrape, Route.Widgets, Route.Rebind, Route.InGame -> "lamp"
        is Route.Tool -> when (route.id) {
            ShopUi.ID, EmulatorsUi.ID -> "shore"
            PlazaUi.ID -> "plaza"
            "stats", "achievements", "journal", "upnext", "me" -> "cloud"
            GalleryUi.ID -> "terrace"
            else -> null
        }
        else -> null
    }

    /** Where the music is now; follows the screen a little behind ([STAY_MS]). */
    @Volatile var here: String? = null
        private set

    /** Keeps [here] in step while the setting is on. Composed once, with the sounds (SoundCues). */
    @Composable
    fun Follow() {
        LaunchedEffect(Unit) {
            snapshotFlow { if (Store.settings.look.placeMusic) of(Nav.route) else null }.collectLatest { place ->
                if (place == here) return@collectLatest
                delay(STAY_MS)
                here = place
                Music.refresh()
            }
        }
    }
}

/** Three places side by side: each with a soundtrack of its own, or the same one in all. */
@Composable
internal fun PlaceMusicScene(on: Boolean) = Row(
    Modifier.fillMaxSize().padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
) {
    val same = Store.settings.look.soundtrackId
    for ((tune, mark) in listOf(same to Glyph.Home, "lamp" to Glyph.Gear, "shore" to Glyph.Shop))
        Box(Modifier.weight(1f).fillMaxHeight(0.78f).clip(RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
            MoodArt(if (on) tune else same, Modifier.fillMaxSize())
            Box(Modifier.clip(CircleShape).background(Palette.NightDeep.copy(alpha = 0.6f)).padding(7.dp)) { GlyphIcon(mark, Palette.Text, Modifier.size(20.dp)) }
        }
}
