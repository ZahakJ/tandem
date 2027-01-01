package io.github.zahakj.tandem.ui

import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/*
 * Game search (X) also finds the places around the games: systems, Android apps and settings. They show as a row
 * of chips above the game results, so "snes" opens the SNES, "retroarch" opens the app, and "music" jumps to the
 * music settings, all from the same search. Hidden games' systems stay out unless hidden games are showing.
 */

class QuickFind(
    val key: String,
    val title: String,
    val kind: String,
    val color: Color,
    val icon: @Composable () -> Unit,
    val go: () -> Unit,
)

/** Systems, apps and settings matching the normalized query [q] (two letters or more). */
@Composable
fun rememberQuickFinds(q: String): List<QuickFind> {
    val ctx = LocalContext.current
    val apps by produceState<List<AppEntry>>(emptyList()) { value = withContext(Dispatchers.IO) { Dock.allApps(ctx) } }
    if (q.length < 2) return emptyList()
    val systems = Libraries.all.orEmpty().filter { lib ->
        // A system that matches, with a game it may show (any, rather than filtering the whole system on every key).
        (normalize(lib.platform.name).contains(q) || normalize(lib.platform.shortName).startsWith(q) || normalize(lib.platform.id) == q) &&
            lib.games.any { io.github.zahakj.tandem.Privacy.canShow(it) }
    }.take(3).map { lib ->
        QuickFind("qf:s:${lib.platform.id}", lib.platform.name, Tx.s(R.string.home_find_system), Palette.forName(lib.platform.id), { SystemIcon(lib.platform, 30.dp) }) {
            Nav.closeOverlays(); Nav.go(Route.System(lib.platform.id))
        }
    }
    val appHits = apps.filter { a -> normalize(a.label).split(" ").any { it.startsWith(q) } || normalize(a.label).startsWith(q) }.take(2).map { a ->
        QuickFind("qf:a:${a.pkg}", a.label, Tx.s(R.string.home_find_app), Palette.Sky, { AppIcon(a.pkg, Modifier.size(30.dp)) }) { Nav.closeOverlays(); Dock.open(ctx, a.pkg) }
    }
    // Tandem's own apps by name (in the language and in English), System also by what it is for ("ram", "storage").
    val builtIns = BuiltInApps.all.filter { a ->
        val words = listOf(a.title, a.titleEn) + if (a.id == SystemUi.ID) listOf(Tx.s(R.string.system_search_words), Tx.en(R.string.system_search_words)) else if (a.id == "upnext") listOf(Tx.s(R.string.playnext_list), Tx.en(R.string.playnext_list), "Up next") else emptyList() // tx-ok: its old name
        words.any { w -> normalize(w).split(" ").any { it.startsWith(q) } }
    }.take(2).map { a ->
        QuickFind("qf:t:${a.id}", a.title, Tx.s(R.string.home_find_app), a.color, { Box(Modifier.size(30.dp).clip(RoundedCornerShape(8.dp))) { TandemIconTile(a.icon, a.color) } }) {
            Nav.closeOverlays(); a.open(ctx)
        }
    }
    // Settings found by their names and synonyms only, not by a word in their help.
    val settings = matchHits(rememberSettingsHits(), q, 3, help = false).map { h ->
        QuickFind("qf:set:${h.key}|${h.where}", h.title, h.where.substringBefore(" › More").removeSuffix(" › ${h.title}"), h.color, { if (h.icon != null) GlyphChip(h.icon, h.color) else GlyphChip(Glyph.Info, h.color) }) {
            Nav.closeOverlays(); h.go()
        }
    }
    return systems + builtIns + appHits + settings
}

/** The chips above the game results. [target] is the results' focus target. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuickFindRow(finds: List<QuickFind>, routeKey: String, active: Boolean, target: String?) {
    Column(Modifier.fillMaxWidth()) {
        Text(Tx.s(R.string.home_find_also), style = MaterialTheme.typography.labelLarge, color = Palette.Muted, maxLines = 1)
        Spacer(Modifier.height(6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            finds.forEach { f ->
                FocusCard(
                    Modifier.height(48.dp * textRoom).widthIn(max = 260.dp).takesFocus(routeKey, f.key, active && target == f.key, resultsAsk),
                    glow = f.color, shape = RoundedCornerShape(16.dp),
                    onFocus = { Selection.current = Selected.Setting(f.title, f.kind, null, f.color, Tx.s(R.string.home_find_open)) },
                    onClick = f.go,
                ) {
                    Row(Modifier.padding(horizontal = 10.dp).fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(30.dp), contentAlignment = Alignment.Center) { f.icon() }
                        Spacer(Modifier.width(10.dp))
                        Column {
                            OneLine(f.title, MaterialTheme.typography.titleSmall.forNames())
                            val kind: @Composable (String) -> Unit = { Text(it, style = MaterialTheme.typography.labelMedium, color = f.color, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            // Where the way there has no room, where it begins.
                            FirstThatFits(Modifier, { kind(f.kind) }, { OneLine(f.kind.substringBefore(" › "), MaterialTheme.typography.labelMedium, color = f.color) })
                        }
                    }
                }
            }
        }
    }
}
