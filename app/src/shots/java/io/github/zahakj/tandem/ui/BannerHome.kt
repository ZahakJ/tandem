package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.graphics.Paint
import android.os.Looper
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.BatteryState
import io.github.zahakj.tandem.DeviceInfo
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.data.GridSpan
import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.data.IconGridConfig
import io.github.zahakj.tandem.data.IconGridStore
import io.github.zahakj.tandem.data.OneRow
import io.github.zahakj.tandem.data.PlaySession
import io.github.zahakj.tandem.data.PlayNextStore
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.UpNextEntry
import io.github.zahakj.tandem.data.Widget
import io.github.zahakj.tandem.data.WidgetPlace
import io.github.zahakj.tandem.data.WidgetStore
import org.junit.Rule
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File
import java.time.Duration

/** One row with every kind of widget, tool and app on it, for the tests of its banner. */
abstract class BannerHome {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    protected val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "bannerown").apply { mkdirs() } }
    protected val home = Route.Home.key
    protected val app = "org.example.tidepool"

    protected val plain = listOf("clock", "battery", "storage", "stats", "sysmon", "pip", "apps", "sticker", "music", "greeting")
    protected val played = listOf("continue", "favorites", "recent", "random", "upnext", "nowplaying")
    protected val tools = BuiltInApps.all.map { it.key }.filter { it != "tandem:upnext" }
    protected fun widget(type: String) = GridWidgets.key("$type-a")

    protected fun settle(ms: Int = 1500) {
        Snapshot.sendApplyNotifications()
        repeat(ms / 100) { rule.mainClock.advanceTimeBy(100); Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100)); rule.waitForIdle(); io.github.zahakj.tandem.rest(8) }
    }

    protected fun shot(): Bitmap = SettingsClarityShot.picture(rule.activity)
    protected fun save(name: String, b: Bitmap) { File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }; b.recycle() }

    protected val shown = mutableStateOf<(@Composable () -> Unit)?>(null)
    protected var font by mutableFloatStateOf(1f)
    protected var swap by mutableStateOf(false)
    protected var one by mutableStateOf(false)

    private fun install(ctx: android.content.Context) {
        val pm = Shadows.shadowOf(ctx.packageManager)
        pm.installPackage(android.content.pm.PackageInfo().apply {
            packageName = app
            applicationInfo = android.content.pm.ApplicationInfo().apply { packageName = app; name = app; nonLocalizedLabel = "Tidepool" }
        })
        val main = android.content.ComponentName(app, "$app.Main")
        pm.addActivityIfNotPresent(main)
        pm.addIntentFilterForActivity(main, android.content.IntentFilter(android.content.Intent.ACTION_MAIN).apply { addCategory(android.content.Intent.CATEGORY_LAUNCHER) })
        val b = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(b).apply {
            drawColor(0xFF1FA97C.toInt())
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE }
            drawCircle(96f, 84f, 34f, p); drawRoundRect(38f, 128f, 154f, 146f, 9f, 9f, p)
        }
        pm.setApplicationIcon(app, android.graphics.drawable.BitmapDrawable(ctx.resources, b))
    }

    protected fun open(row: OneRow = OneRow.MARQUEE) {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        SettingsClarityShot.start(ctx)
        HomeLayoutsShot().apply { library(); loader() }
        install(ctx)
        DeviceInfo.pretend = BatteryState(82, charging = false, full = false, plugged = false, tempC = 31f, minutesLeft = 312)
        val games = Libraries.all.orEmpty().flatMap { it.games }
        val day = 86_400_000L
        HomeStore.editSessions { (0L..5L).map { PlaySession(games[it.toInt()].key, System.currentTimeMillis() - it * day - 7_200_000L, 1200L + it % 3 * 1500L) }.reversed() }
        HomeStore.updateSettings { it.copy(dock = listOf(app, "tandem:settings", "tandem:gallery")) }
        PlayNextStore.updateList { listOf(UpNextEntry(key = games[2].key, added = System.currentTimeMillis())) }
        Store.updateSettings { it.copy(welcomeDone = true, whatsNew = false, rowOffered = true, autoImportDone = true, look = it.look.copy(homeLayout = "grid", gridRows = 1, oneRow = row, swapScreens = false)) }
        Toasts.message = null
        if (RowOffer.open) RowOffer.close(take = false)
        val types = plain + played
        WidgetStore.updateWidgets { types.map { Widget("$it-a", it, place = WidgetPlace.Grid) } }
        val wide = played.filter { it != "random" && it != "nowplaying" }.map(::widget)
        // The wide ones take their own cell and the next.
        val order = types.map(::widget).flatMap { if (it in wide) listOf(it, "") else listOf(it) } + tools + "tandem:upnext" + "app:$app"
        IconGridStore.update { IconGridConfig(order = order, lanes = 1, added = order.filter { it.isNotEmpty() }, spans = wide.associateWith { GridSpan(2, 1) }) }
        StartMenu.close(); FolderPopup.close(); IconGrid.openFolder = null
        while (Nav.back()) Unit
        Nav.route = Route.Home
        FocusMemory.remember(home, widget("clock"))
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 160f, font), LocalLibraryGuest provides true) {
                shown.value?.let { TandemTheme { it() } } ?: Row(Modifier.fillMaxSize().background(Color.Black)) {
                    val d = LocalDensity.current
                    Box(Modifier.width(with(d) { (if (one) 1440 else 1920).toDp() }).fillMaxHeight().clipToBounds()) {
                        Themes.Driver()
                        SwapStage(ScreenSlot.Top) { TandemTheme { Box(Modifier.fillMaxSize()) { if (swap) BottomContent() else Main(1) } } }
                    }
                    if (!one) Box(Modifier.width(with(d) { 1240.toDp() }).fillMaxHeight().clipToBounds()) {
                        SwapStage(ScreenSlot.Bottom) { TandemTheme { if (swap) Main(1) else BottomContent() } }
                    }
                }
            }
        }
        settle(5000)
    }

    protected fun go(key: String) { rule.runOnUiThread { FocusMemory.remember(home, key); Nav.focusTick++ }; settle(1300) }

    protected fun press(code: Int) {
        val on = rule.activity
        rule.runOnUiThread {
            val now = android.os.SystemClock.uptimeMillis()
            for (a in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) on.dispatchKeyEvent(KeyEvent(now, now, a, code, 0, 0, -1, 0, KeyEvent.FLAG_FROM_SYSTEM, android.view.InputDevice.SOURCE_KEYBOARD))
        }
    }
}
