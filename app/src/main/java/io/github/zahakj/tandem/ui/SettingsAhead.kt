package io.github.zahakj.tandem.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

private const val SEARCH_TILE = "search"

/** The parts of the first Settings screen [SettingsAhead] draws: its tiles a few at a time, then its panel. */
private val AheadParts = listOf(listOf(STUDIO_KEY, SEARCH_TILE), listOf("screens", "sound", "controls"), listOf("library", "play", "tandem"), emptyList())

/** How many steps [SettingsAhead] takes: every part fading in, as the page arrives, then every part whole. */
internal const val SETTINGS_AHEAD_STEPS = 8

/**
 * Whether [SettingsAhead] is still to be drawn: once per install or update, for Android empties the app's shader cache
 * then and keeps what is compiled after. [last] is the install it was drawn for, [now] this one.
 */
internal fun aheadDue(last: Long, now: Long): Boolean = now != 0L && last != now

/** This install, and the one the pages were last drawn ahead for. Reads the disk: never on the main thread. */
internal class AheadMark(ctx: Context) {
    private val prefs = ctx.getSharedPreferences("drawn_ahead", Context.MODE_PRIVATE)
    private val install = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).lastUpdateTime }.getOrDefault(0L)
    val due = aheadDue(prefs.getLong("install", 0L), install)
    fun done() = prefs.edit().putLong("install", install).apply()
}

/**
 * The first Settings screen drawn ahead under the Start panel's cover (StartMenu.prime), a part each [step]. Its first
 * opening after an install or update had the GPU compile the shaders of every tile in one frame, 75 to 100 ms; spread
 * over idle frames nobody sees it. Drawn through a fading layer and then straight onto the screen, for the page does
 * both and the shaders differ. Nothing here can take the focus or be chosen.
 */
@Composable
internal fun SettingsAhead(step: Int) {
    val part = AheadParts[step % AheadParts.size]
    val fading = step < AheadParts.size
    val cats = SharedCatalog.latest.orEmpty()
    Column(
        // Within the strip the cover hides.
        Modifier.width(312.dp).padding(16.dp).then(if (fading) Modifier.graphicsLayer { alpha = 0.5f } else Modifier),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        val shape = RoundedCornerShape(Themes.live.corner.coerceIn(8f, 26f).dp + 4.dp)
        part.forEach { id ->
            val cat = cats.firstOrNull { it.id == id }
            val glyph = cat?.icon ?: if (id == SEARCH_TILE) Glyph.Search else Glyph.Sparkle
            // The first tile as the page opens on it: highlighted.
            CompositionLocalProvider(LocalDrawnLit provides (id == STUDIO_KEY)) { SettingsHomeTile(
                cat?.title.orEmpty(), MaterialTheme.typography.titleMedium, glyph, Modifier.size(170.dp, 130.dp).focusProperties { canFocus = false }, shape,
                onFocus = {}, onClick = {},
            ) { SettingsTileHint(id) } }
        }
        if (part.isEmpty()) Box(
            Modifier.fillMaxWidth().height(400.dp).clip(SettingsGrid.PanelShape).background(Palette.Card.copy(alpha = 0.72f)).padding(SettingsGrid.PanelPadding),
        ) { StudioAbout() }
    }
}
