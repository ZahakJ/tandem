package io.github.zahakj.tandem

import org.junit.Assert.assertEquals
import org.junit.Test

class TxNumbersTest {
    @Test fun arabicGetsWesternDigitsAndWholePercentages() {
        // Arabic-Indic digits from the formatter become Western ones.
        assertEquals("المروحة \u206648%\u2069", Tx.rtlNumbers("المروحة ٤٨%"))
        // A percentage is kept whole (never "%48"), once.
        assertEquals("\u206687%\u2069 · \u20661%\u2069", Tx.rtlNumbers("87% · 1%"))
        assertEquals("\u206612.5 %\u2069", Tx.rtlNumbers("12.5 %"))
        // No percent: only the digits change.
        assertEquals("36 ي 0 س", Tx.rtlNumbers("٣٦ ي ٠ س"))
        // A file size as Android's Formatter writes it for Arabic (Tx.size), Arabic-Indic digits and the decimal sign.
        assertEquals("106 غيغابايت", Tx.rtlNumbers("١٠٦ غيغابايت"))
        assertEquals("12.5 غيغابايت", Tx.rtlNumbers("١٢٫٥ غيغابايت"))
        // An argument Tx.s isolated (a value, or "…" while there is none yet) keeps its sign: "…%", never "%…".
        assertEquals("كلفة \u2066…%\u2069، \u20661.2%\u2069", Tx.rtlNumbers("كلفة \u2068…\u2069%، \u20681.2\u2069%"))
        // A figure and its Latin unit alone: whole, or the unit is read first ("Hz 60").
        assertEquals("\u206660 Hz\u2069", Tx.rtlNumbers("60 Hz"))
        assertEquals("\u2066\u20683.2\u2069 ms\u2069", Tx.rtlNumbers("\u20683.2\u2069 ms"))
        assertEquals("60 إطار/ث", Tx.rtlNumbers("60 إطار/ث"))
        // In a line too, with each figure at its own unit; a degree sign as well.
        assertEquals("الأسوأ \u2066\u2068117\u2069 ms\u2069", Tx.rtlNumbers("الأسوأ \u2068117\u2069 ms"))
        assertEquals("680 من \u2066719 MHz\u2069", Tx.rtlNumbers("680 من 719 MHz"))
        assertEquals("تذبذب \u20665.4 ms\u2069 · \u206612%\u2069 خارج الإيقاع", Tx.rtlNumbers("تذبذب 5.4 ms · 12% خارج الإيقاع"))
        assertEquals("\u206677°\u2069", Tx.rtlNumbers("77°"))
        assertEquals("الرسوم \u2066\u206877\u2069°\u2069", Tx.rtlNumbers("الرسوم \u206877\u2069°"))
        // A number before a name isn't a measure.
        assertEquals("أضف 3 Wario", Tx.rtlNumbers("أضف 3 Wario"))
        // A name isolated beside a percentage is left as it is.
        assertEquals("\u2068Zelda\u2069 \u206650%\u2069", Tx.rtlNumbers("\u2068Zelda\u2069 50%"))
    }

    @Test fun textThatStartsInArabicIsNotIsolated() {
        // A Latin title, a path, a number: a first-strong isolate.
        assertEquals("\u2068Nintendo 3DS\u2069", Tx.isolate("Nintendo 3DS"))
        assertEquals("\u2068/ROMs/snes\u2069", Tx.isolate("/ROMs/snes"))
        assertEquals("\u20681.2\u2069", Tx.isolate("1.2"))
        // Text that starts in Arabic reads right to left already; a list has its names isolated one by one.
        assertEquals("مصغّرات libretro", Tx.isolate("مصغّرات libretro"))
        assertEquals("\u2068Zelda\u2069، \u2068Metroid\u2069", Tx.isolate("\u2068Zelda\u2069، \u2068Metroid\u2069"))
        // An Arabic count or size stays as it is ("لعبة129" otherwise).
        assertEquals("129 لعبة", Tx.isolate("129 لعبة"))
        assertEquals("16 غيغابايت", Tx.isolate("16 غيغابايت"))
    }
}
