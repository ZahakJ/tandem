package io.github.zahakj.tandem.remote

import android.content.Context
import androidx.compose.runtime.getValue
import io.github.zahakj.tandem.data.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.zahakj.tandem.data.SafeJson
import io.github.zahakj.tandem.data.SealedFields
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.Executors

/** The PC games are on and how to reach it. Nothing is connected while [kind] is empty. */
@Serializable
data class PcConfig(
    /** "folder" (WebDAV) or "romm". */
    val kind: String = "",
    val address: String = "",
    val user: String = "",
    val password: String = "",
    val token: String = "",
    /** The one certificate to accept ([Wire.pin]); empty for the usual checks. */
    val pin: String = "",
    /** What the server calls itself, and its version. */
    val name: String = "",
    val version: String = "",
    /** The game folder downloads go to; empty for Tandem's own ROMs folder. */
    val saveTo: String = "",
    /** The library shows games on this device only; the Shop always shows all. */
    val shopOnly: Boolean = false,
    /** How it answered a stranger when it was connected ([Greeting]); empty when not known yet. */
    val greeting: String = "",
    /** Whether the player's artwork sources are asked for covers of games the PC has no picture of: null until they said. */
    val lookUp: Boolean? = null,
    /** The day (since 1970) they put that question off; null while they haven't. */
    val lookUpLater: Long? = null,
    /** RomM's own id for this device, for its saves. */
    val device: String = "",
    /** Saves are kept there too ([io.github.zahakj.tandem.saves.SaveLink]): a folder shared for writing, on its own port with its own password. */
    val savesOn: Boolean = false,
    val savesPort: Int = 0,
    val savesPassword: String = "",
    /** The id in the saves folder's marker. */
    val savesId: String = "",
    val savesGreeting: String = "",
    /** This device among those that keep saves there. */
    val savesDevice: String = "",
) {
    val on: Boolean get() = kind.isNotEmpty() && address.isNotEmpty()
    val romm: Boolean get() = kind == ROMM
    /** Tells one PC's list from another's, without anything secret. */
    val id: String get() = "$kind|$address|$user"

    /** Whether to ask about [lookUp] on [today]: until there is an answer, and not again on the day it was put off. */
    fun asksLookUp(today: Long): Boolean = lookUp == null && lookUpLater != today
    /** "Not now" on [today]: it is asked once more another day, and a second one is a no. */
    fun putOff(today: Long): PcConfig = if (lookUpLater == null) copy(lookUpLater = today) else copy(lookUp = false)

    companion object { const val FOLDER = "folder"; const val ROMM = "romm" }
}

/**
 * `pc-games.json` in the no-backup folder: it never leaves the device, neither in Android's backups nor in Tandem's.
 * The password and the key are sealed besides ([io.github.zahakj.tandem.data.SecretSeal]).
 */
object PcStore {
    const val FILE = "pc-games.json"
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    private val writer = Executors.newSingleThreadExecutor { r -> Thread(r, "tandem-pc-store").apply { isDaemon = true } }
    private val seal = SealedFields(FILE, setOf("password", "token", "savesPassword"))
    private var dir: File? = null

    /** What was connected or changed since the start; null while [kept] still says it all. */
    private var changed by mutableStateOf<PcConfig?>(null)
    /** Whether there is a file: all a start needs to know, without reading it or asking the keystore. */
    private var there by mutableStateOf(false)
    @Volatile private var kept: PcConfig? = null

    val config: PcConfig get() = changed ?: kept ?: read()
    val on: Boolean get() = (changed ?: kept)?.on ?: there
    /** [config] if something has read it already: never reads the file or asks the keystore, so it may be asked while drawing. */
    val known: PcConfig? get() = changed ?: kept

    @Synchronized fun init(ctx: Context) { if (dir == null) initIn(ctx.applicationContext.noBackupFilesDir) }

    internal fun initIn(d: File) {
        dir = d
        changed = null
        kept = null
        there = File(d, FILE).isFile
    }

    /** The file, read and unsealed when something first asks for more than [on]. */
    @Synchronized private fun read(): PcConfig {
        kept?.let { return it }
        val f = File(dir ?: return PcConfig(), FILE)
        return ((if (!f.isFile) null else runCatching { SafeJson.decode<PcConfig>(seal.open(f.readText()).text, json) }.getOrNull()) ?: PcConfig()).also { kept = it }
    }

    fun update(change: (PcConfig) -> PcConfig) {
        io.github.zahakj.tandem.data.Stores.app?.let(::init)
        val next = synchronized(this) { change(config).also { changed = it } }
        val d = dir ?: return
        writer.execute {
            runCatching {
                val f = File(d, FILE)
                if (next == PcConfig()) { f.delete(); return@runCatching }
                val tmp = File(d, "$FILE.tmp")
                tmp.writeText(seal.seal(json.encodeToString(next)))
                tmp.renameTo(f)
            }
        }
    }

    /** Waits until what was handed to the writer is on disk, for tests. */
    internal fun flush() { writer.submit {}.get() }

    /** What a bug report must never carry ([io.github.zahakj.tandem.data.Redactor]). */
    fun secrets(c: PcConfig = config): List<String> {
        val a = runCatching { Address.parse(c.address) }.getOrNull()
        return listOfNotNull(
            // The name Tandem suggests is no secret, and its own name is all over a log.
            c.password, c.token, c.savesPassword, c.savesId, c.savesDevice, c.user.takeIf { !it.equals("tandem", true) }, c.address, a?.host, c.pin, c.name.takeIf { it.isNotEmpty() && !it.equals("RomM", true) }, c.device,
            // As the header carries them.
            if (c.password.isEmpty()) null else Wire.basic(c.user, c.password).removePrefix("Basic "),
            if (c.savesPassword.isEmpty()) null else Wire.basic(io.github.zahakj.tandem.saves.SaveLink.USER, c.savesPassword).removePrefix("Basic "),
        ).filter { it.isNotEmpty() }
    }
}
