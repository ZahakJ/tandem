package io.github.zahakj.tandem.ui

import android.content.Context
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Library
import io.github.zahakj.tandem.Privacy
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.byOnceDescending
import io.github.zahakj.tandem.data.HomeStore
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/*
 * The play history as two CSV files, for a spreadsheet. The page that shows play is the Journal (JournalUi.kt); the sessions and
 * their editing are the Journal's (JournalUi.kt), whose Y menu writes these files.
 */

private fun titleFor(key: String, game: Game?): String = sessionTitle(key, game)

private fun csv(vararg fields: Any?): String = fields.joinToString(",") { f ->
    val s = f?.toString().orEmpty()
    if (s.any { it == ',' || it == '"' || it == '\n' }) "\"" + s.replace("\"", "\"\"") + "\"" else s
}

/**
 * Writes play-stats.csv and play-sessions.csv to ROMs/tandem. Hidden games are always left out, whatever is shown
 * on screen.
 */
fun exportStats(ctx: Context) {
    val games = Libraries.games.filter { !Privacy.isHidden(it) && (it.meta.playSeconds > 0 || it.meta.playCount > 0) }
    val sessions = HomeStore.sessions.filter { !Privacy.isHiddenKey(it.k) }
    val byKey = Libraries.games.associateBy { it.key }
    val fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault())
    var ok = false
    inBackground({
        ok = runCatching {
            val dir = File(Library.romsDir, "tandem").apply { mkdirs() }
            File(dir, "play-stats.csv").writeText(
                buildString {
                    // The files' column names stay English: other tools read them.
                    appendLine(csv("Title", "System", "File", "Minutes played", "Times played", "Last played")) // tx-ok: file headers
                    for (g in games.byOnceDescending { it.meta.playSeconds }) {
                        appendLine(csv(g.title, g.platform.name, g.file.name, g.meta.playSeconds / 60, g.meta.playCount, PlayFacts.lastPlayed(g).takeIf { it > 0 }?.let { fmt.format(Instant.ofEpochMilli(it)) }))
                    }
                },
            )
            File(dir, "play-sessions.csv").writeText(
                buildString {
                    appendLine(csv("Title", "System", "Started", "Minutes")) // tx-ok: file headers
                    for (s in sessions) {
                        val g = byKey[s.k]
                        appendLine(csv(titleFor(s.k, g), g?.platform?.name ?: s.k.substringBefore('/'), fmt.format(Instant.ofEpochMilli(s.s)), s.d / 60))
                    }
                },
            )
        }.isSuccess
    }) {
        Toasts.show(if (ok) Tx.s(R.string.stats_export_saved) else Tx.s(R.string.stats_export_failed))
    }
}
