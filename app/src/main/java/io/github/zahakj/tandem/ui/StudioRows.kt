package io.github.zahakj.tandem.ui

import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.Store

/**
 * The rows that only the Studio has (StudioPlan.kt places them): the home's layout as a choice of sketches (the
 * layout gallery Home & layout opened on), the type, and the doors of its Share tab.
 */
@Composable
fun studioSettings(): SettingSection {
    val look = Store.settings.look
    return SettingSection(Tx.s(R.string.studio_title), en = "Make it yours", rows = listOfNotNull(
        choice(
            Tx.s(R.string.look_gallery_layouts), Glyph.Home, Palette.Butter, Tx.s(R.string.studio_layout_help),
            HomeLayouts.map { it.first to it.second.substringBefore(" (") }, look.homeLayout,
            look = { id -> LayoutPreview(id, Modifier.fillMaxSize(), rounded = false) },
            details = HomeLayouts.mapNotNull { (id, _) -> LayoutBlurbs[id]?.let { id to Tx.s(it) } }.toMap(),
            en = "Home layout",
        ) { id -> updateLook { it.copy(homeLayout = id) } }.copy(keywords = "home layout shelves grid carousel list console orbit spotlight stage prism"),
        choice(
            Tx.s(R.string.studio_font), Glyph.Text, Palette.Sky, Tx.s(R.string.studio_font_help),
            Fonts.options(Themes.live.font), Fonts.picked(look.font, Themes.live.font),
            look = { id -> FontSpecimen(id) },
            en = "Font",
        ) { id -> updateLook { it.copy(font = id.takeIf { f -> f.isNotEmpty() && (f != io.github.zahakj.tandem.data.FontIds.TANDEM || Themes.live.font != null) }) } }.copy(keywords = "font type typeface letters text serif mono rounded handwriting pixel easy"),
        inGameRow().takeIf { !ScreenRoles.oneScreen },
        discoverRow(),
        SettingRow(
            Tx.s(R.string.look_gallery_packs),
            if (ThemePacks.packs.isEmpty()) Tx.s(R.string.look_packs_none) else Tx.p(R.plurals.look_packs_installed, ThemePacks.packs.size),
            Palette.Accent, Glyph.Download, Tx.s(R.string.look_packs_manage_help),
            opens = true, keywords = "theme pack import remove cocoon parts manage", en = "Manage theme packs",
        ) { Nav.go(Route.ThemePacks) },
    ))
}

/** A face shown in itself: two big letters and its name on the theme's card, and with room for it a game as a page shows one. */
@Composable
private fun FontSpecimen(id: String) {
    val font = id.ifEmpty { Themes.live.font }
    val family = Fonts.family(font)
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().background(Palette.Card), contentAlignment = Alignment.Center) {
        if (maxHeight >= 170.dp && maxWidth >= 300.dp) return@BoxWithConstraints FontPage(family)
        // A board's tile is half as tall as an option's card: the letters alone there, smaller, so nothing is cut.
        val small = maxHeight < 100.dp
        Column(Modifier.padding(if (small) 2.dp else 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(
                Tx.s(R.string.studio_font_specimen),
                style = MaterialTheme.typography.displaySmall.copy(fontFamily = family, fontSize = if (small) 26.sp else 34.sp, lineHeight = if (small) 30.sp else 40.sp),
                color = Palette.Accent, maxLines = 1,
            )
            if (!small) {
                ShrinkText(Fonts.name(font), MaterialTheme.typography.titleLarge.copy(fontFamily = family), maxLines = 1, minScale = 0.5f, color = Palette.Text)
                // tx-ok: figures and marks, the same in every language
                Text("0123456789 &!?", style = MaterialTheme.typography.bodyMedium.copy(fontFamily = family), color = Palette.Muted, maxLines = 1, overflow = TextOverflow.Clip)
            }
        }
    }
}

/** The game played last as its page has it, in [family]: its name, how long and when, and what the buttons do. */
@Composable
private fun FontPage(family: androidx.compose.ui.text.font.FontFamily) {
    val game = remember(io.github.zahakj.tandem.Libraries.all, io.github.zahakj.tandem.Privacy.view) {
        NewWrap.told(io.github.zahakj.tandem.Libraries.games).filter { io.github.zahakj.tandem.Privacy.canShow(it) }.maxByOrNull { it.meta.lastPlayed }
    }
    val type = remember(family, Lang.revision.intValue) {
        tandemTypography(androidx.compose.ui.text.intl.LocaleList(Lang.locale.toLanguageTag()), Lang.layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl, family)
    }
    MaterialTheme(colorScheme = MaterialTheme.colorScheme, typography = type) {
        Column(Modifier.fillMaxSize().padding(horizontal = 26.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterVertically)) {
            ShrinkText(game?.title ?: Tx.s(R.string.app_name), type.displaySmall, maxLines = 2, minScale = 0.6f, color = Palette.Text)
            Text(game?.platform?.name ?: Tx.s(R.string.grid_type_game), style = type.titleMedium, color = Palette.Accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
            // A time of its own when nothing was played yet: figures are part of a face.
            val time = game?.meta?.playSeconds?.takeIf { it >= 60 } ?: (12 * 3600L + 45 * 60)
            Text(Tx.s(R.string.grid_played_for, formatPlayLong(time)), style = type.bodyLarge, color = Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            androidx.compose.foundation.layout.Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                ButtonHint("A", Tx.s(R.string.home_spot_hint_play), Palette.Mint, tappable = false)
                ButtonHint("Y", Tx.s(R.string.home_spot_hint_options), Palette.Butter, tappable = false, glyph = Glyph.Menu)
            }
        }
    }
}

/**
 * The clock, the battery and the bar's buttons as this home shows them, over a sketch of the home itself: in the top
 * bar on a home that has one, else in the status pill on the other screen (the icon grid, Prism). The time and the
 * battery level are fixed samples, so every pick reads apart at any hour.
 */
@Composable
internal fun BarScene(clock: String, battery: Boolean, chips: Boolean) {
    val now = SampleTime.date
    val time = when (clock) {
        "off" -> null
        "12" -> java.text.SimpleDateFormat(Clock.twelve(Lang.locale), Lang.locale).format(now)
        "24" -> java.text.SimpleDateFormat("HH:mm", Lang.locale).format(now)
        else -> java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT, Lang.locale).format(now)
    }
    // A level that is plainly a level: full, it would read like a label.
    val level = 87
    val layout = Store.settings.look.homeLayout
    val bar = StudioPlan.hasBar(layout)
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().background(Palette.Night.copy(alpha = 1f))) {
        val small = maxHeight < 100.dp
        val words = if (small) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelLarge
        // The home, quiet behind what is being changed. A home without the top bar has neither there: they are on the
        // other screen, in the pill in its corner, so that screen is what is drawn.
        if (bar) LayoutPreview(layout, Modifier.fillMaxSize().graphicsLayer { alpha = 0.4f }, rounded = false)
        @Composable
        fun Readouts() {
            if (battery) Text(Tx.s(R.string.common_percent, level), style = words, color = Palette.Muted, maxLines = 1)
            if (clock == "system") SystemMark(small)
            if (time != null) Text(time, style = words.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), color = Palette.Text, maxLines = 1)
            if (!battery && time == null) Text("—", style = words, color = Palette.Muted, maxLines = 1) // tx-ok: a dash for "nothing shown"
        }
        if (bar) androidx.compose.foundation.layout.Row(
            Modifier.fillMaxWidth().background(Palette.Card.copy(alpha = 0.94f)).padding(horizontal = if (small) 8.dp else 12.dp, vertical = if (small) 4.dp else 7.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (small) 6.dp else 9.dp),
        ) {
            Box(Modifier.size(if (small) 7.dp else 9.dp).clip(androidx.compose.foundation.shape.CircleShape).background(Palette.Accent))
            androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
            if (chips) for (c in listOf(Palette.Butter, Palette.Lavender)) {
                Box(Modifier.size(if (small) 18.dp else 26.dp, if (small) 9.dp else 13.dp).clip(MarkShape).background(c))
            }
            Readouts()
        } else Box(
            // A small picture is the corner of that screen with the pill in it, as wide as the picture.
            (if (small) Modifier.fillMaxSize() else Modifier.align(Alignment.Center).fillMaxHeight().padding(vertical = 8.dp).aspectRatio(1.15f).clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp)))
                .background(Palette.NightDeep),
        ) {
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = 0.45f }) { SceneArt(SceneGames.list().firstOrNull()) }
            // The other screen's status pill, in its top corner: Pip, then what is switched on.
            androidx.compose.foundation.layout.Row(
                Modifier.align(Alignment.TopEnd).padding(if (small) 4.dp else 7.dp).clip(BarShape).background(Palette.Card.copy(alpha = 0.94f))
                    .padding(horizontal = if (small) 6.dp else 10.dp, vertical = if (small) 3.dp else 5.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (small) 5.dp else 8.dp),
            ) {
                Box(Modifier.size(if (small) 7.dp else 9.dp).clip(androidx.compose.foundation.shape.CircleShape).background(Palette.Accent))
                if (battery) Text(Tx.s(R.string.common_percent, level), style = words, color = Palette.Muted, maxLines = 1)
                if (clock == "system") SystemMark(small)
                if (time != null) ShrinkText(time, words.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), maxLines = 1, minScale = 0.6f, color = Palette.Text)
            }
        }
    }
}

/** Beside a time written the way the handheld's own settings say: the handheld, small. */
@Composable
private fun SystemMark(small: Boolean) {
    Box(Modifier.size(if (small) 10.dp else 13.dp)) { GlyphIcon(Glyph.Gamepad, Palette.Muted) }
}

/** The system bar's buttons as Bar buttons has them: each in its own colour, all in one quiet tone with light marks, or the marks alone. */
@Composable
internal fun BarButtonsScene(kind: String, most: Int = 4) {
    // Four fit the smallest picture whole.
    val ids = SystemBar.shownIds().ifEmpty { SystemBar.ids }.take(most)
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().background(Palette.Night.copy(alpha = 1f)), contentAlignment = Alignment.Center) {
    // As large as the bar itself has them, or as many as there are fit.
    val gap = if (ids.size > 4) 4.dp else 6.dp
    val size = ((maxWidth - 12.dp - gap * (ids.size - 1)) / ids.size).coerceIn(8.dp, 22.dp)
    androidx.compose.foundation.layout.Row(
        horizontalArrangement = Arrangement.spacedBy(gap, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
    ) {
        ids.forEach { id ->
            val muted = kind == "muted"
            if (kind == "line") { Box(Modifier.size(size), contentAlignment = Alignment.Center) { GlyphIcon(SystemBar.glyph(id), Palette.Text.copy(alpha = BarLineInk), Modifier.size(size * BarLineGlyph)) }; return@forEach }
            val tone = if (muted) androidx.compose.ui.graphics.lerp(Palette.Card, Palette.Text, 0.16f) else SystemBar.tone(id)
            Box(Modifier.size(size).clip(androidx.compose.foundation.shape.CircleShape).background(tone), contentAlignment = Alignment.Center) {
                GlyphIcon(SystemBar.glyph(id), if (muted) Palette.Text.copy(alpha = 0.9f) else SystemBar.ink(id), Modifier.size(size * 0.6f))
            }
        }
    }
    }
}

/** A system, a smart folder and a folder as Game counts has them: with their numbers or without. */
@Composable
internal fun GameCountsScene(mode: String) {
    Row(
        Modifier.fillMaxSize().background(Palette.Night.copy(alpha = 1f)),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
    ) {
        for ((kind, glyph, games) in listOf(
            Triple(TileKind.System, Glyph.Gamepad to Palette.Peach, 24), Triple(TileKind.Folder, Glyph.Sparkle to Palette.Lavender, 8),
            Triple(TileKind.Folder, Glyph.Folder to Palette.Sky, 12),
        )) Box(Modifier.size(34.dp).clip(RoundedCornerShape(8.dp))) {
            SymbolTile(glyph.first, glyph.second, 34.dp)
            if (GameCounts.counts(kind, glyph.first == Glyph.Sparkle, games, mode)) CountChip(games, 34.dp, 0.2f, Modifier.align(Alignment.BottomEnd))
        }
    }
}

/** A button as hints draw it in prompt [style]: its own colours where the style has them, Tandem's [tint] where not; the letter is sized from the key, whatever the text size. */
@Composable
private fun HintKey(button: String, style: String, tint: Color, size: Dp) {
    val p = Prompts.physical(button, style)
    Box(
        Modifier.height(size).widthIn(min = size).clip(RoundedCornerShape(if (p.square) 25 else 50)).background(p.color ?: tint).padding(horizontal = size / 5),
        contentAlignment = Alignment.Center,
    ) {
        val letter = with(LocalDensity.current) { (size * 0.62f).toSp() }
        Text(p.glyph, style = MaterialTheme.typography.titleSmall.copy(fontSize = letter, lineHeight = letter), color = p.onColor ?: Palette.OnAccent, maxLines = 1)
    }
}

/** The everyday hints as [style] draws them: a small picture after the button, or the word. */
@Composable
internal fun HintStyleScene(style: String) {
    val prompts = Store.settings.look.prompts
    Box(Modifier.fillMaxSize().background(Palette.Night), contentAlignment = Alignment.Center) {
        Row(
            Modifier.clip(BarShape).background(Palette.Card).padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            listOf(
                Triple("X", Glyph.Search to R.string.look_hints_search, Palette.Sky), Triple("Y", Glyph.Menu to R.string.look_hints_options, Palette.Butter),
            ).forEach { (b, what, tint) ->
                HintKey(b, prompts, tint, 22.dp)
                if (style == "words") Text(Tx.s(what.second), style = MaterialTheme.typography.labelLarge, color = Palette.Text, maxLines = 1)
                else GlyphIcon(what.first, Palette.Text, Modifier.size(18.dp))
            }
        }
    }
}
