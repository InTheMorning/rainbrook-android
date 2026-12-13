package org.rainbrook.rainbrook.wallet

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.nio.file.Files
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import org.rainbrook.rainbrook.library.AtomicFiles

interface WalletKeyProvider {
    fun read(): SecretKey?
    fun create(): SecretKey
    fun delete()
}

class AndroidWalletKeyProvider : WalletKeyProvider {
    private val alias = "rainbrook.wallet"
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

data class WalletRead(val uri: String? = null, val failed: Boolean = false)

interface WalletSecrets {
    fun read(): WalletRead
    fun write(uri: String)
    fun delete()
}

// ADR 0011: only the IV and the encrypted URI go into this file.
class WalletSecretStore(noBackupFilesDir: File, private val keys: WalletKeyProvider) : WalletSecrets {
    constructor(context: Context) : this(context.noBackupFilesDir, AndroidWalletKeyProvider())

    val file = File(noBackupFilesDir, "wallet/connection.bin")
    override fun write(uri: String) {
        check(file.parentFile!!.isDirectory || file.parentFile!!.mkdirs())
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, keys.read() ?: keys.create())
        check(cipher.iv.size == 12)
        AtomicFiles(file.parentFile!!).write(file.name, cipher.iv + cipher.doFinal(uri.toByteArray(Charsets.UTF_8)))
    }

    override fun read(): WalletRead = try {
        if (!file.exists()) WalletRead() else {
            val bytes = file.readBytes()
            require(bytes.size >= 28)
            val key = checkNotNull(keys.read())
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, bytes.copyOfRange(0, 12)))
            WalletRead(String(cipher.doFinal(bytes.copyOfRange(12, bytes.size)), Charsets.UTF_8))
        }
    } catch (_: Exception) {
        try { delete() } catch (_: Exception) {
            // Report the failed read if deletion also fails.
        }
        WalletRead(failed = true)
    }

    override fun delete() {
        try {
            Files.deleteIfExists(file.toPath())
        } finally {
            keys.delete()
        }
    }
}
