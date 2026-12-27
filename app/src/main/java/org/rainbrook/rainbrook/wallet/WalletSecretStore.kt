package org.rainbrook.rainbrook.wallet

import android.content.Context
import java.io.File
import org.rainbrook.rainbrook.secret.AndroidSecretKeyProvider
import org.rainbrook.rainbrook.secret.EncryptedTextFile
import org.rainbrook.rainbrook.secret.SecretKeyProvider

interface WalletKeyProvider : SecretKeyProvider

class AndroidWalletKeyProvider : WalletKeyProvider, SecretKeyProvider by AndroidSecretKeyProvider("rainbrook.wallet")

data class WalletRead(val uri: String? = null, val failed: Boolean = false)

interface WalletSecrets {
    fun read(): WalletRead
    fun write(uri: String)
    fun delete()
}

class WalletSecretStore(noBackupFilesDir: File, keys: WalletKeyProvider) : WalletSecrets {
    constructor(context: Context) : this(context.noBackupFilesDir, AndroidWalletKeyProvider())

    private val secret = EncryptedTextFile(File(noBackupFilesDir, "wallet/connection.bin"), keys)
    val file: File get() = secret.file

    override fun read(): WalletRead = secret.read().let { WalletRead(it.text, it.failed) }
    override fun write(uri: String) = secret.write(uri)
    override fun delete() = secret.delete()
}
