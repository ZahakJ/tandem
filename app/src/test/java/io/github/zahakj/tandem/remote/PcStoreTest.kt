package io.github.zahakj.tandem.remote

import io.github.zahakj.tandem.data.Redactor
import io.github.zahakj.tandem.data.SecretSeal
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import javax.crypto.spec.SecretKeySpec

/** The PC's password and key: sealed on disk, and in no bug report (PcConfig.kt). */
class PcStoreTest {
    @get:Rule val tmp = TemporaryFolder()
    private val default = SecretSeal.keySource
    private val c = PcConfig(PcConfig.ROMM, "http://192.168.1.20:8080", "sam", "open sesame", "rmm_0123456789abcdef", "ab".repeat(32), "attic-pc", "5.5.2", device = "device-77", savesOn = true, savesPassword = "quiet-harbor-lantern", savesId = "00112233445566778899aabbccddeeff")

    @Before fun key() { SecretSeal.keySource = { SecretKeySpec(ByteArray(32) { 7 }, "AES") } }
    @After fun restore() { PcStore.initIn(tmp.root); PcStore.update { PcConfig() }; PcStore.flush(); SecretSeal.keySource = default }

    @Test fun sealedOnDiskAndBackAgain() {
        PcStore.initIn(tmp.root)
        PcStore.update { c }
        PcStore.flush()
        val text = File(tmp.root, PcStore.FILE).readText()
        assertFalse(c.password in text); assertFalse(c.token in text); assertFalse(c.savesPassword in text)
        PcStore.initIn(tmp.root)
        assertEquals(c, PcStore.config)
        PcStore.update { PcConfig() }
        PcStore.flush()
        assertFalse("disconnected leaves nothing", File(tmp.root, PcStore.FILE).exists())
    }

    @Test fun nothingOfItInABugReport() {
        val r = Redactor(PcStore.secrets(c), emptyList(), emptyList())
        val basic = Wire.basic(c.user, c.password)
        val out = r.line("GET ${c.address}/api with ${c.token} and $basic as ${c.user}/${c.password} pin ${c.pin} on ${c.name} ${c.device} saves ${c.savesPassword} ${Wire.basic("tandem", c.savesPassword)} ${c.savesId}")
        for (s in listOf("192.168.1.20", c.token, basic.removePrefix("Basic "), c.password, c.pin, c.name, c.device, c.savesPassword, Wire.basic("tandem", c.savesPassword).removePrefix("Basic "), c.savesId)) assertFalse(s, s in out)
        // The name Tandem suggests is its own: taking it out would blank the whole report.
        assertTrue("tandem" !in PcStore.secrets(c.copy(user = "tandem")))
    }

    @Test fun theCoversQuestionIsAskedUntilAnswered() {
        PcStore.initIn(tmp.root)
        fun again(): PcConfig { PcStore.flush(); PcStore.initIn(tmp.root); return PcStore.config }
        PcStore.update { c }
        assertTrue("closed without an answer", again().asksLookUp(100))
        PcStore.update { it.putOff(100) }
        assertFalse(again().asksLookUp(100))
        assertTrue("once more another day", again().asksLookUp(101))
        PcStore.update { it.putOff(101) }
        assertEquals(false, again().lookUp)
        assertFalse(again().asksLookUp(500))
        for (said in listOf(true, false)) assertFalse(c.copy(lookUp = said).asksLookUp(100))
    }

    @Test fun theListsNameHoldsNoSecret() { assertFalse(c.password in c.id || c.token in c.id) }
}
