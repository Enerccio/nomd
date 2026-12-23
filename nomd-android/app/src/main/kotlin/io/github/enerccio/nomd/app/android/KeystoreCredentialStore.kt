package io.github.enerccio.nomd.app.android

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import io.github.enerccio.nomd.client.CredentialStore
import io.github.enerccio.nomd.client.Credentials
import io.github.enerccio.nomd.protocol.NomdJson
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * The credentials as JSON in a file of the app's no-backup folder, encrypted (AES-GCM) by a key of the Android Keystore that never leaves
 * it and is of this device only. A file that cannot be read (the key is gone, the app was restored on another device) is no credentials:
 * the user logs in again.
 */
class KeystoreCredentialStore(context: Context) : CredentialStore {
    private val file = File(context.noBackupFilesDir, "credentials.bin")
    private var kept: Credentials? = null
    @Volatile private var failure: String? = null

    override val saveFailure: String? get() = failure

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build(),
        )
        return generator.generateKey()
    }

    /** Read once: every call of the server asks for them. */
    @Synchronized override fun load(): Credentials = kept ?: read().also { kept = it }

    private fun read(): Credentials = try {
        if (!file.isFile) {
            Credentials()
        } else {
            val bytes = file.readBytes()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, IV))
            NomdJson.decodeFromString(Credentials.serializer(), cipher.doFinal(bytes, IV, bytes.size - IV).decodeToString())
        }
    } catch (_: Exception) {
        Credentials()
    }

    @Synchronized override fun save(credentials: Credentials) {
        kept = credentials
        failure = try {
            if (credentials == Credentials()) {
                file.delete()
            } else {
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.ENCRYPT_MODE, key())
                val sealed = cipher.iv + cipher.doFinal(NomdJson.encodeToString(Credentials.serializer(), credentials).encodeToByteArray())
                val temp = File(file.parentFile, file.name + ".tmp")
                temp.writeBytes(sealed)
                check(temp.renameTo(file)) { "the file could not be written" }
            }
            null
        } catch (e: Exception) {
            "the Keystore refused the credentials (${e.message})"
        }
    }

    private companion object {
        const val ALIAS = "nomd-credentials"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV = 12
    }
}
