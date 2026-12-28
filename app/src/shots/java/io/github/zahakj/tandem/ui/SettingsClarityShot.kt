package io.github.zahakj.tandem.ui

import io.github.zahakj.tandem.data.Settings
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.monitor.DeviceKind
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.TimeZone

/**
 * What the panel beside Settings shows for every value of every row, a PNG each, at 9:41 in the morning and at 9:41
 * in the evening, on the icon grid and on another home layout: `clarity/<layout>-<time>/<page>__<row>__<value>.png`,
 * and `clarity/rows.txt` with the kind of each row's panel. Two values with (nearly) the same picture are a setting
 * nobody can tell apart; docs/SETTINGS.md says how to compare them. Only with `-Ptandem.shots[=folder]`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class SettingsClarityShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val dir get() = File(System.getProperty("tandem.shots") ?: "build/shots", "clarity")

    private fun name(s: String) = s.replace(Regex("[^A-Za-z0-9.]+"), "-").trim('-')

    /** Local time becomes [hour]:41 now, by moving the time zone. */
    private fun setHour(hour: Int) {
        val minutes = (System.currentTimeMillis() / 60_000 % 1440).toInt()
        var off = hour * 60 + 41 - minutes
        if (off > 720) off -= 1440
        if (off < -720) off += 1440
        TimeZone.setDefault(TimeZone.getTimeZone("GMT%s%02d:%02d".format(if (off < 0) "-" else "+", Math.abs(off) / 60, Math.abs(off) % 60)))
    }

    @Test fun everyValue() {
        start(rule.activity)
        twoScreens()
        var rows by mutableStateOf<List<Pair<String, SettingRow>>>(emptyList())
        var shown by mutableStateOf("")
        var take by mutableIntStateOf(0)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 160f, 1f)) {
                TandemTheme {
                    val all = settingsCatalog().flatMap { c -> c.sections.flatMap { s -> s.rows.map { "${c.id}__${it.en}" to it } } }
                    androidx.compose.runtime.SideEffect { rows = all }
                    // The outer box takes the window's size, so the inner one keeps the panel's.
                    Box(Modifier.fillMaxSize()) {
                        Box(Modifier.width(300.dp).height(330.dp).background(Palette.Card)) {
                            val r = all.firstOrNull { it.first == shown }?.second
                            if (r != null) key(take, shown) { Column { PanelBody(r) } }
                        }
                    }
                }
            }
        }
        fun now(id: String) = rows.firstOrNull { it.first == id }?.second
        for ((layout, hour) in listOf("grid" to 9, "grid" to 21, "shelves" to 21)) {
            setHour(hour)
            rule.runOnUiThread { twoScreens(); Store.updateSettings { it.copy(look = it.look.copy(homeLayout = layout)) } }
            Snapshot.sendApplyNotifications()
            rule.mainClock.advanceTimeBy(2000)
            val out = File(dir, "$layout-$hour").apply { deleteRecursively(); mkdirs() }
            val log = StringBuilder()
            fun shoot(id: String, value: String) {
                rule.runOnUiThread { take++ }
                Snapshot.sendApplyNotifications()
                rule.mainClock.advanceTimeBy(1000)
                // As the screen draws it: a picture can be a hardware bitmap (the light behind What's new), which a plain canvas refuses.
                val whole = picture(rule.activity)
                val bmp = Bitmap.createBitmap(whole, 0, 0, 692, 761)
                whole.recycle()
                File(out, "${name(id.substringBefore("__"))}__${name(id.substringAfter("__"))}__${name(value)}.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
            fun change(what: () -> Unit) {
                rule.runOnUiThread { runCatching(what).onFailure { log.append("  ! $it\n") } }
                Snapshot.sendApplyNotifications()
                rule.mainClock.advanceTimeBy(200)
            }
            for ((id, first) in rows.toList()) {
                rule.runOnUiThread { shown = id }
                Snapshot.sendApplyNotifications()
                rule.mainClock.advanceTimeBy(50)
                log.append("$id\t${first.kind}\t${panelKind(first)}\t${first.label}\t${first.shownValue}\t${first.help}\n")
                val options = first.options
                when {
                    // A new language redraws the whole app: its pictures are a greeting in each.
                    id.endsWith("__Language") -> shoot(id, "row")
                    options != null -> {
                        for ((v, words) in options) {
                            change { now(id)?.pick?.invoke(v) }
                            log.append("  = $v: $words\n")
                            if (now(id)?.selected != v) log.append("  ! $id cannot be set to $v here\n")
                            shoot(id, v)
                        }
                        change { first.selected?.let { now(id)?.pick?.invoke(it) } }
                    }
                    first.toggle != null -> {
                        shoot(id, if (first.toggle) "on" else "off")
                        change { now(id)?.onClick?.invoke() }
                        if (now(id)?.toggle == first.toggle) log.append("  ! $id does not switch here\n")
                        else { shoot(id, if (first.toggle) "off" else "on"); change { now(id)?.onClick?.invoke() } }
                    }
                    first.slider != null -> {
                        for (i in 0 until 60) { if ((now(id)?.slider ?: 0f) > 0f) change { now(id)?.onLeft?.invoke() } else break }
                        var last: String? = null
                        var steps = 0
                        while (steps < 60) {
                            val r = now(id) ?: break
                            if (r.value == last) break
                            last = r.value
                            shoot(id, "%02d-%s".format(steps++, r.value))
                            change { now(id)?.onRight?.invoke() }
                        }
                        log.append("  $steps steps\n")
                    }
                    else -> shoot(id, "row")
                }
            }
            File(out, "rows.txt").writeText(log.toString())
        }
    }

    /** Pictures the walk above can't bring up: each screensaver, art on a card or in a chosen folder, and My music with a song in it. */
    @Test fun stills() {
        start(rule.activity)
        twoScreens()
        File(Music.dir, "Evening Walk.mp3").apply { parentFile?.mkdirs() }.writeBytes(ByteArray(8))
        Store.updateSettings { it.copy(look = it.look.copy(music = true, myMusic = true)) }
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(2f, 1f)) {
                TandemTheme {
                    val all = Saver.entries.map { it.id } + Saver.SHUFFLE + io.github.zahakj.tandem.SaverRule.DARK
                    Column(Modifier.fillMaxSize().background(Palette.Card)) {
                        for (row in (all.map<String, @androidx.compose.runtime.Composable () -> Unit> { { SaverStill(it) } } +
                            listOf({ ArtPlaceScene("", false) }, { ArtPlaceScene(io.github.zahakj.tandem.data.ArtHome.WITH_GAMES, false) }, { ArtPlaceScene("/storage/1234-ABCD/Tandem", true) }, { NowPlayingCard() })).chunked(4))
                            androidx.compose.foundation.layout.Row { for (p in row) Box(Modifier.width(230.dp).height(170.dp)) { Box(Modifier.width(220.dp).height(if (p === row.last()) 165.dp else 137.dp)) { p() } } }
                    }
                }
            }
        }
        rule.mainClock.advanceTimeBy(1000)
        val bmp = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { rule.activity.window.decorView.draw(android.graphics.Canvas(bmp)) }
        File(dir, "stills.png").apply { parentFile?.mkdirs() }.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** What people type for a setting, in each language: `search.txt` lists what search finds first. */
    @Test fun everydayWords() {
        start(rule.activity)
        twoScreens()
        val words = mapOf(
            "en" to "volume,mute,vibration,rumble,language,update,backup,save,fps,fan,60 hz,120,sleep,screensaver,rotate,swap,nintendo,xbox,remap,controller,bluetooth,keyboard,trackpad,trophies,achievements,cheevos,steam,discord,rom,sd card,emulator,artwork,covers,key,login,password,hidden,private,pin,video,battery,theme,wallpaper,clock,font,brightness,black screen,turn off screen,single screen,bottom screen,while playing,home app,launcher,bug,help,manual,sort,favorites,cocoon,calendar,date,music,quiet,loading,close game,microphone,screenshot",
            "ar" to "الصوت,اهتزاز,اللغة,تحديث,نسخة احتياطية,الشاشة,الأزرار,جوائز,محاكي,فيديو",
            "es" to "volumen,vibración,idioma,actualizar,respaldo,pantalla,botones,logros,emulador,video,música",
            "fr" to "volume,vibration,langue,mise à jour,sauvegarde,écran,boutons,succès,émulateur,vidéo,musique",
            "ja" to "音量,振動,言語,アップデート,バックアップ,画面,ボタン,実績,エミュレーター,動画,音楽",
            "pt-BR" to "volume,vibração,idioma,atualizar,backup,tela,botões,conquistas,emulador,vídeo,música",
            "zh-CN" to "音量,震动,语言,更新,备份,屏幕,按键,成就,模拟器,视频,音乐",
        )
        var hits by mutableStateOf<List<Hit>>(emptyList())
        rule.mainClock.autoAdvance = false
        rule.setContent {
            TandemTheme {
                val h = rememberSettingsHits()
                androidx.compose.runtime.SideEffect { hits = h }
            }
        }
        val log = StringBuilder()
        for ((tag, list) in words) {
            rule.runOnUiThread { twoScreens(); Lang.choose(tag) }
            Snapshot.sendApplyNotifications()
            rule.mainClock.advanceTimeBy(2000)
            for (w in list.split(",")) log.append("$tag\t$w\t${matchHits(hits, normalize(w), 4).joinToString { it.title }}\n")
        }
        rule.runOnUiThread { Lang.choose("en") }
        dir.mkdirs()
        File(dir, "search.txt").writeText(log.toString())
    }

    companion object {
        /** The stores a real start reads (MainActivity.onCreate), so every row can change what it keeps. */
        fun start(ctx: android.content.Context) {
            fresh()
            Store.init(ctx)
            Store.updateSettings { Settings() }
            io.github.zahakj.tandem.data.HomeStore.init(ctx)
            io.github.zahakj.tandem.data.SystemPrefs.init(ctx)
            io.github.zahakj.tandem.data.AppPrefs.init(ctx)
            io.github.zahakj.tandem.data.WidgetStore.init(ctx)
            io.github.zahakj.tandem.data.IconGridStore.init(ctx)
            io.github.zahakj.tandem.data.ExtrasStore.init(ctx)
            io.github.zahakj.tandem.data.WeekStore.init(ctx)
            io.github.zahakj.tandem.data.PlayNextStore.init(ctx)
            io.github.zahakj.tandem.data.OwnStore.init(ctx)
            io.github.zahakj.tandem.data.PlazaStore.init(ctx)
            io.github.zahakj.tandem.data.ControllerStore.init(ctx)
            io.github.zahakj.tandem.data.SteamStore.init(ctx)
            io.github.zahakj.tandem.data.ScrapeConfig.init(ctx)
            io.github.zahakj.tandem.monitor.MonitorLink.init(ctx)
            io.github.zahakj.tandem.Dates.init(ctx)
            Lang.choose("en")
            MonitorKeyPick.kind = DeviceKind.Thor
            MonitorKeyPick.access = true
            twoScreens()
        }

        /**
         * What another shot may have left behind in the same run, back as a start has it: Tandem's objects outlive a
         * test class, and Store reads its files only once.
         */
        fun fresh() {
            io.github.zahakj.tandem.Libraries.all = null
            WallClock.now = { System.currentTimeMillis() }
            Themes.preview = null
            // The theme on screen follows the settings only where its driver runs.
            val live = Themes::class.java.declaredFields.first { it.name == "live\$delegate" }.apply { isAccessible = true }
            @Suppress("UNCHECKED_CAST")
            (live.get(Themes) as androidx.compose.runtime.MutableState<ThemeSpec>).value = BuiltInThemes.PastelNight
        }

        /** The window as the device draws it: a software Canvas has no shadow layers and turns soft edges white. */
        fun picture(activity: android.app.Activity): Bitmap {
            val view = activity.window.decorView
            val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            android.view.PixelCopy.request(activity.window, bmp, {}, android.os.Handler(android.os.Looper.getMainLooper()))
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            return bmp
        }

        /** Robolectric has one display; the rows for two screens need the other one. */
        fun twoScreens() {
            ScreenRoles.plainSecond = true
        }
    }
}
