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
    }
}
