package org.rainbrook.rainbrook.secret

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import java.io.File
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.security.KeyStore
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import org.rainbrook.rainbrook.library.AtomicFiles

interface SecretKeyProvider {
    fun read(): SecretKey?
    fun create(): SecretKey
    fun delete()
}

class AndroidSecretKeyProvider(private val alias: String) : SecretKeyProvider {
    private fun store() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    override fun read() = store().getKey(alias, null) as? SecretKey
    override fun create(): SecretKey = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
        init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setKeySize(256)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setUserAuthenticationRequired(false)
            .build())
        generateKey()
    }
    override fun delete() = store().deleteEntry(alias)
}

data class SecretRead(
    val text: String? = null,
    val failed: Boolean = false,
    val temporaryFailure: Boolean = false,
)

/** Only the IV and the encrypted text go into the file (ADR 0011). */
class EncryptedTextFile(
    val file: File,
    private val keys: SecretKeyProvider,
    private val keepOnTemporaryFailure: Boolean = false,
) {
    constructor(file: File, alias: String, keepOnTemporaryFailure: Boolean = false) :
        this(file, AndroidSecretKeyProvider(alias), keepOnTemporaryFailure)

    fun write(text: String) {
        check(file.parentFile!!.isDirectory || file.parentFile!!.mkdirs())
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, keys.read() ?: keys.create())
        check(cipher.iv.size == 12)
        AtomicFiles(file.parentFile!!).write(file.name, cipher.iv + cipher.doFinal(text.toByteArray(Charsets.UTF_8)))
    }

    fun read(): SecretRead {
        return try {
            val bytes = readBytes() ?: return SecretRead()
            if (bytes.size < 28) return discard()
            val key = keys.read() ?: return discard()
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, bytes.copyOfRange(0, 12)))
            SecretRead(String(cipher.doFinal(bytes.copyOfRange(12, bytes.size)), Charsets.UTF_8))
        } catch (_: AEADBadTagException) {
            discard()
        } catch (_: KeyPermanentlyInvalidatedException) {
            discard()
        } catch (_: Exception) {
            if (keepOnTemporaryFailure) SecretRead(failed = true, temporaryFailure = true) else discard()
        }
    }

    private fun readBytes(): ByteArray? {
        if (!keepOnTemporaryFailure) return if (file.exists()) file.readBytes() else null
        return try {
            Files.readAllBytes(file.toPath())
        } catch (_: NoSuchFileException) {
            null
        }
    }

    private fun discard(): SecretRead {
        try { delete() } catch (_: Exception) {
            // Report the failed read if deletion also fails.
        }
        return SecretRead(failed = true)
    }

    fun delete() {
        try {
            Files.deleteIfExists(file.toPath())
        } finally {
            keys.delete()
        }
    }
}
