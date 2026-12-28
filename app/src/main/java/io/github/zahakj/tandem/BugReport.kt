package io.github.zahakj.tandem

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.data.Redactor
import io.github.zahakj.tandem.data.ReportLog
import io.github.zahakj.tandem.data.ScrapeConfig
import io.github.zahakj.tandem.data.SteamStore
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.SystemPrefs
import io.github.zahakj.tandem.ui.Confirm
import io.github.zahakj.tandem.ui.SizeWatch
import io.github.zahakj.tandem.ui.Toasts
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Settings › Play & system › Updates › Send a bug report: a zip with what helps find a problem, so nobody needs adb.
 * It is kept in Tandem's private storage (`files/reports/`, the last few only), never on shared storage where other
 * apps could read it, and leaves only when the user shares it, through Tandem's FileProvider with a one-off grant.
 * It holds report.txt (Tandem's version, the device, Android, the settings that change
 * how things behave), crashes.txt (why Tandem closed lately, Crashes.kt), sizes.txt (what on the home was drawn at another size than it has, SizeWatch.kt) and logcat.txt (Tandem's own log lines, also
 * from before it closed: an app may read its own without any permission, and no other's). All are redacted first ([Redactor]): account keys, passwords and user names Tandem keeps, hidden
 * games' names, every game's key and file name, e-mails, IP addresses, tokens, file:// and content:// links, and every
 * folder or file name in a path that isn't Tandem's or a system's. Nothing is sent: Tandem offers Android's share sheet.
 */
object BugReport {
    private const val TAG = "Tandem"
    /** Reports kept: older ones are deleted when a new one is made. */
    private const val KEEP = 3

    /** Tandem's private reports folder, shared only through the FileProvider (res/xml/shot_paths.xml). */
    fun dir(ctx: Context): File = File(ctx.filesDir, "reports")

    /** A asks for it: made in the background, then Share or just where it is. */
    fun make(ctx: Context) {
        Toasts.show(Tx.s(R.string.settings_report_making))
        val sizes = runCatching { SizeWatch.now() }.getOrDefault("")
        Thread({
            val zip = runCatching { write(ctx, sizes) }.onFailure { Log.w(TAG, "Couldn't save a bug report", it) }.getOrNull()
            Handler(Looper.getMainLooper()).post {
                if (zip == null) { Toasts.show(Tx.s(R.string.settings_report_failed)); return@post }
                Confirm.ask({ Tx.s(R.string.settings_report_saved) }, { Tx.s(R.string.settings_report_saved_detail) }, { Tx.s(R.string.settings_report_share) }) {
                    share(ctx, zip)
                }
            }
        }, "tandem-report").start()
    }

    /** Writes the zip, with what [SizeWatch.now] said; blocking. */
    fun write(ctx: Context, sizes: String = ""): File {
        // Right after a crash the library may still be read: which games are hidden, and what they are called, is in it.
        for (i in 1..100) if (Libraries.all == null) Thread.sleep(100)
        val redactor = redactor()
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(Date())
        val dir = dir(ctx).apply { mkdirs() }
        dir.listFiles { f -> f.name.startsWith("tandem-report-") }.orEmpty().sortedByDescending { it.name }.drop(KEEP - 1).forEach { it.delete() }
        val zip = File(dir, "tandem-report-$stamp.zip")
        val report = redactor.text(summary(ctx))
        val log = ReportLog.ours(readLog()).joinToString("\n") { if (ReportLog.tagOf(it) == "AndroidRuntime") redactor.crash(it) else redactor.line(it) }
        val crashes = Crashes.report(ctx, redactor)
        ZipOutputStream(zip.outputStream().buffered()).use { z ->
            z.putNextEntry(ZipEntry("report.txt")); z.write(report.toByteArray()); z.closeEntry()
            z.putNextEntry(ZipEntry("crashes.txt")); z.write(crashes.toByteArray()); z.closeEntry()
            z.putNextEntry(ZipEntry("sizes.txt")); z.write(redactor.text(SizeWatch.report(sizes)).toByteArray()); z.closeEntry()
            z.putNextEntry(ZipEntry("logcat.txt")); z.write(log.toByteArray()); z.closeEntry()
        }
        return zip
    }

    /** What must never leave: the secrets Tandem keeps, hidden games' names, and the names safe to keep in paths. */
    internal fun redactor(): Redactor {
        val ra = HomeStore.ra
        val steam = SteamStore.account
        val ss = ScrapeConfig.settings
        val secrets = listOf(ra.user, ra.key, steam.key, steam.id, steam.name, ss.ssUser, ss.ssPassword, ss.ssDevId, ss.ssDevPassword, ss.sgdbKey, ss.igdbClientId, ss.igdbSecret, ss.ssVerifiedUser) + io.github.zahakj.tandem.remote.PcStore.secrets()
        val hidden = Libraries.games.filter { it.meta.hidden || Privacy.isHidden(it) }.flatMap { listOf(it.title, it.fileTitle, it.stem, it.file.name) } +
            Redactor.names(Store.meta.filterKeys(Privacy::isHiddenKey)) + Store.settings.hiddenFolders.mapNotNull { it.folder }
        val safe = Libraries.all.orEmpty().flatMap { lib -> listOf(lib.platform.id) + lib.platform.folders.filter { !it.startsWith("/") } + lib.platform.artIds }
        // Every game's key and file name: a log line naming one says which game (Launcher logs only LogSafe tags now).
        // Those Tandem keeps details of too: the library may not be read yet after a crash, or the game be gone since.
        val games = Libraries.games.filter { it.remote == null }.flatMap { listOf(it.key, it.file.name) } + Store.meta.keys.flatMap { listOf(it, it.substringAfter('/')) }
        // A crash may say a name alone.
        val titles = Libraries.games.flatMap { listOf(it.title, it.fileTitle, it.stem) } + Redactor.names(Store.meta)
        return Redactor(secrets, hidden, safe, games, titles)
    }

    /** Tandem's log, newest last (at most the last few thousand lines), with what it said before it was started again. Android gives an app no other's. */
    private fun readLog(): List<String> = runCatching {
        val p = ProcessBuilder("logcat", "-d", "-v", "threadtime", "-t", "6000").redirectErrorStream(true).start()
        val lines = p.inputStream.bufferedReader().readLines()
        p.waitFor()
        lines
    }.getOrDefault(emptyList())

    /** The facts and settings worth knowing, one per line, in English (a report is read by whoever fixes it). */
    private fun summary(ctx: Context): String = buildString {
        val s = Store.settings
        val look = s.look
        val home = HomeStore.settings
        fun line(k: String, v: Any?) = appendLine("$k: $v")
        appendLine("Tandem bug report") // tx-ok: a file for developers, always English
        line("Tandem", "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}, ${BuildConfig.BUILD_TYPE})")
        line("Device", "${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE})")
        line("Android", "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        line("Memory", "${Runtime.getRuntime().maxMemory() shr 20} MB for Tandem")
        line("Made", SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.ROOT).format(Date()))
        line("Language", Lang.locale.toLanguageTag())
        line("Second screen", LaunchDisplay.secondary(ctx) != null)
        line("Single screen", SystemPrefs.data.singleScreen)
        line("Home layout", look.homeLayout)
        line("Theme", look.theme)
        line("Reduce motion", s.reduceMotion)
        line("Sort", "${s.sort} (ignore articles ${s.ignoreArticles}, favorites first ${s.favoritesFirst})")
        line("Private mode", home.privateMode)
        line("Show hidden", s.showHidden)
        line("Close previous game", home.closePrevious)
        line("Companion screen", home.companion)
        line("Device access", "${io.github.zahakj.tandem.access.Access.way(ctx)?.id ?: "not chosen"}, ${if (runCatching { Shell.ready() }.getOrDefault(false)) "works" else "doesn't work"}" +
            " (the handheld's own: ${if (io.github.zahakj.tandem.access.Handheld.offered == true) "there" else "not there"}, ${io.github.zahakj.tandem.access.Handheld.state})")
        line("Own platforms.json", File(Library.romsDir, "tandem/platforms.json").isFile)
        line("Extra game folders", SystemPrefs.data.roots.size)
        line("Watch folders", s.watchFolders)
        line("Pictures from games", s.gamePictures)
        line("RetroAchievements", if (HomeStore.ra.user.isNotBlank()) "signed in, ${if (HomeStore.ra.enabled) "on" else "off"}" else "no")
        line("Steam", if (SteamStore.account.signedIn) "signed in" else "no")
        line("Scraping sources", ScrapeConfig.settings.order.filter { it !in ScrapeConfig.settings.off }.joinToString())
        appendLine()
        appendLine("Systems (games, emulator):")
        for (lib in Libraries.all.orEmpty().sortedBy { it.platform.id }) {
            val visible = lib.games.count { !Privacy.isHidden(it) }
            val player = runCatching { lib.platform.players.firstOrNull()?.let { it.title ?: it.name } }.getOrNull() ?: "none installed"
            appendLine("  ${lib.platform.id}: $visible, $player")
        }
    }

    private fun share(ctx: Context, zip: File) {
        val uri = runCatching { androidx.core.content.FileProvider.getUriForFile(ctx, "${ctx.packageName}.shots", zip) }.getOrNull()
        if (uri == null) { Toasts.show(Tx.s(R.string.settings_report_share_failed)); return }
        val send = Intent(Intent.ACTION_SEND).setType("application/zip")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_SUBJECT, "Tandem bug report") // tx-ok: the file's subject, for the developer
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = android.content.ClipData.newRawUri(zip.name, uri)
        runCatching { ctx.startActivity(Intent.createChooser(send, Tx.s(R.string.settings_report_share)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { Toasts.show(Tx.s(R.string.settings_report_share_failed)) }
    }
}
