package io.github.zahakj.tandem

import io.github.zahakj.tandem.ui.crashName
import org.junit.Assert.assertEquals
import org.junit.Test
import org.kxml2.io.KXmlParser
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * How long ago (Ago.kt, Dates.relative) and the dates beside it, in Tandem's own words for each language: Arabic's
 * six plural forms with Western digits, and French. The words come from the real strings_common.xml; the plural form
 * is picked with CLDR's rules, as Android's ICU picks it on the device.
 */
class AgoTest {
    private val res: File = listOf("src/main/res", "app/src/main/res").map(::File).first { it.isDirectory }
    private val now = 100L * 86_400_000L

    /** strings_common.xml of [folder]: strings by name, plurals as "name/quantity". */
    private fun words(folder: String): Map<String, String> {
        val p = KXmlParser()
        val out = HashMap<String, String>()
        File(res, "$folder/strings_common.xml").reader().use { r ->
            p.setInput(r)
            var plural: String? = null
            while (p.next() != XmlPullParser.END_DOCUMENT) {
                if (p.eventType == XmlPullParser.END_TAG && p.name == "plurals") plural = null
                if (p.eventType != XmlPullParser.START_TAG) continue
                when (p.name) {
                    "string" -> out[p.getAttributeValue(null, "name")] = p.nextText()
                    "plurals" -> plural = p.getAttributeValue(null, "name")
                    "item" -> out["$plural/${p.getAttributeValue(null, "quantity")}"] = p.nextText()
                }
            }
        }
        return out
    }

    /** CLDR's cardinal plural categories for whole numbers. */
    private fun quantity(language: String, n: Int): String = when (language) {
        "ar" -> when {
            n == 0 -> "zero"; n == 1 -> "one"; n == 2 -> "two"
            n % 100 in 3..10 -> "few"; n % 100 in 11..99 -> "many"; else -> "other"
        }
        "fr" -> if (n == 0 || n == 1) "one" else "other"
        else -> if (n == 1) "one" else "other"
    }

    /** What Dates.relative says, with [folder]'s words. */
    private fun said(folder: String, language: String, minutesAgo: Long): String {
        val w = words(folder)
        val a = Ago.of(now - minutesAgo * 60_000, now)
        fun plural(name: String) = w.getValue("$name/${quantity(language, a.n)}").replace("%1\$d", "%d".format(Lang.westernDigits(Locale.forLanguageTag(language)), a.n))
        return when (a.unit) {
            Ago.Unit.JustNow -> w.getValue("common_just_now")
            Ago.Unit.Minutes -> if (a.n == 1) w.getValue("common_minute_ago") else plural("common_minutes_ago")
            Ago.Unit.Hours -> if (a.n == 1) w.getValue("common_hour_ago") else plural("common_hours_ago")
            Ago.Unit.Yesterday -> w.getValue("common_yesterday")
            Ago.Unit.Days -> plural("common_days_ago")
            Ago.Unit.Date -> "date"
        }
    }

    @Test fun unitsByElapsedTime() {
        assertEquals(Ago(Ago.Unit.JustNow), Ago.of(now - 30_000, now))
        assertEquals(Ago(Ago.Unit.JustNow), Ago.of(now + 3_600_000, now)) // a clock put back
        assertEquals(Ago(Ago.Unit.Minutes, 23), Ago.of(now - 23 * 60_000, now))
        assertEquals(Ago(Ago.Unit.Hours, 5), Ago.of(now - 5 * 3_600_000 - 59 * 60_000, now))
        assertEquals(Ago(Ago.Unit.Yesterday, 1), Ago.of(now - 30 * 3_600_000L, now))
        assertEquals(Ago(Ago.Unit.Days, 3), Ago.of(now - 3 * 86_400_000L, now))
        assertEquals(Ago(Ago.Unit.Date), Ago.of(now - 7 * 86_400_000L, now))
        assertEquals(Ago(Ago.Unit.Days, 20), Ago.of(now - 20 * 86_400_000L, now, days = 30))
    }

    @Test fun arabicHasEveryPluralForm() {
        assertEquals("للتو", said("values-ar", "ar", 0))
        assertEquals("قبل دقيقة", said("values-ar", "ar", 1))
        assertEquals("قبل دقيقتين", said("values-ar", "ar", 2))
        assertEquals("قبل 3 دقائق", said("values-ar", "ar", 3))
        assertEquals("قبل 10 دقائق", said("values-ar", "ar", 10))
        assertEquals("قبل 23 دقيقة", said("values-ar", "ar", 23))
        assertEquals("قبل ساعة", said("values-ar", "ar", 60))
        assertEquals("قبل ساعتين", said("values-ar", "ar", 120))
        assertEquals("قبل 5 ساعات", said("values-ar", "ar", 300))
        assertEquals("قبل 11 ساعة", said("values-ar", "ar", 660))
        assertEquals("أمس", said("values-ar", "ar", 26 * 60))
        assertEquals("قبل يومين", said("values-ar", "ar", 2 * 24 * 60))
        assertEquals("قبل 3 أيام", said("values-ar", "ar", 3 * 24 * 60))
    }

    @Test fun french() {
        assertEquals("à l’instant", said("values-fr", "fr", 0))
        assertEquals("il y a une minute", said("values-fr", "fr", 1))
        assertEquals("il y a 23 minutes", said("values-fr", "fr", 23))
        assertEquals("il y a 2 heures", said("values-fr", "fr", 120))
        assertEquals("hier", said("values-fr", "fr", 30 * 60))
        assertEquals("il y a 3 jours", said("values-fr", "fr", 3 * 24 * 60))
    }

    /** DateKind.Added and Installed: Tandem's own patterns (stats_date_day_month, stats_date_earned) in Lang.locale. */
    @Test fun datesInTheLanguageWithWesternDigits() {
        val day = LocalDate.of(2026, 11, 28)
        fun fmt(pattern: String, tag: String) = day.format(DateTimeFormatter.ofPattern(pattern, Lang.westernDigits(Locale.forLanguageTag(tag))))
        assertEquals("28 نوفمبر", fmt("d MMM", "ar"))
        assertEquals("28 نوفمبر 2026", fmt("d MMM yyyy", "ar"))
        assertEquals("28 nov. 2026", fmt("d MMM yyyy", "fr"))
        assertEquals("11月28日", fmt("M月d日", "ja"))
    }

    @Test fun crashNameIsTheExceptionsClass() {
        assertEquals("IllegalStateException", crashName("java.lang.IllegalStateException: Rect(0.0, 0.0 - 0.0, 0.0) is empty"))
        assertEquals("NullPointerException", crashName("java.lang.NullPointerException"))
        assertEquals("Boom\$Inner", crashName("a.b.Boom\$Inner: x.y"))
    }
}
