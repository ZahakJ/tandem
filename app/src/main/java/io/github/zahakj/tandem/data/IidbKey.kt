package io.github.zahakj.tandem.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import androidx.compose.runtime.getValue
import io.github.zahakj.tandem.data.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Kept outside shared scraping settings, Android backups and Tandem exports. */
internal object IidbKey {
    private const val alias = "tandem.iidb"
    private lateinit var file: AtomicFile
    var present by mutableStateOf(false)
        private set
    /** Goes up with every key saved or removed: tells a new key from the one before without reading either. */
    var changes by mutableStateOf(0)
        private set

    fun init(ctx: Context) {
        file = AtomicFile(File(ctx.noBackupFilesDir, "iidb-key"))
        present = file.baseFile.isFile
    }

    private fun existing(): SecretKey? = KeyStore.getInstance("AndroidKeyStore").run {
        load(null)
        getKey(alias, null) as? SecretKey
    }

    @Synchronized fun client(patient: Boolean = false): IidbClient? {
        if (!present) return null
        val key = existing() ?: return null
        val bytes = file.readFully()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, bytes, 0, 12))
        return IidbClient(cipher.doFinal(bytes, 12, bytes.size - 12).toString(Charsets.UTF_8), patient)
    }

    @Synchronized fun save(value: String) {
        if (value.isBlank()) {
            file.delete()
            present = false
            changes++
            return
        }
        val key = existing() ?: KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
            generateKey()
        }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val bytes = cipher.iv + cipher.doFinal(value.trim().toByteArray())
        val out = file.startWrite()
        try {
            out.write(bytes)
            file.finishWrite(out)
        } catch (e: Exception) {
            file.failWrite(out)
            throw e
        }
        present = true
        changes++
    }
}
