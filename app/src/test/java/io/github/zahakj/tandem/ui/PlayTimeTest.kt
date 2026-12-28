package io.github.zahakj.tandem.ui

import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Lang
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Play time in every language, from the real strings: a whole number of hours never says its zero minutes. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class PlayTimeTest {
    private val minutes = listOf(0L, 59L, 60L, 61L, 16 * 60L, 100 * 60L)

    /** The text without the marks that only steer its direction, and with plain spaces. */
    private fun plain(s: String) = s.replace(Regex("[\u2066-\u2069\u200E\u200F]"), "").replace('\u00A0', ' ').replace('\u202F', ' ')

    private fun check(tag: String, said: List<String>, none: String) {
        Lang.init(ApplicationProvider.getApplicationContext())
        Lang.choose(tag)
        assertEquals(tag, said, minutes.map { plain(formatPlayLong(it * 60)) })
        // Widgets say the same, but for a plain zero.
        assertEquals(tag, listOf(none) + said.drop(1), minutes.map { plain(hm(it)) })
    }

    @Test fun english() = check("en", listOf("under a minute", "59 min", "1 h", "1 h 1 min", "16 h", "100 h"), "0 min")
    @Test fun arabic() = check("ar", listOf("أقل من دقيقة", "59 دقيقة", "ساعة", "ساعة و1 د", "16 ساعة", "100 ساعة"), "0 دقيقة")
    @Test fun spanish() = check("es", listOf("menos de un minuto", "59 min", "1 h", "1 h 1 min", "16 h", "100 h"), "0 min")
    @Test fun french() = check("fr", listOf("moins d’une minute", "59 min", "1 h", "1 h 1 min", "16 h", "100 h"), "0 min")
    @Test fun japanese() = check("ja", listOf("1分未満", "59分", "1時間", "1時間1分", "16時間", "100時間"), "0分")
    @Test fun portuguese() = check("pt-BR", listOf("menos de um minuto", "59 min", "1 h", "1 h 1 min", "16 h", "100 h"), "0 min")
    @Test fun chinese() = check("zh-CN", listOf("不到一分钟", "59 分钟", "1 小时", "1 小时 1 分钟", "16 小时", "100 小时"), "0 分钟")
}
