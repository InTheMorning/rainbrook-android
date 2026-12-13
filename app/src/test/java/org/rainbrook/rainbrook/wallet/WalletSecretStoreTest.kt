package org.rainbrook.rainbrook.wallet

import java.io.File
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

class TestWalletKeys : WalletKeyProvider {
    var key: SecretKey? = null
    var deletes = 0
    override fun read() = key
    override fun create(): SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey().also { key = it }
    override fun delete() { key = null; deletes++ }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class WalletSecretStoreTest {
    @get:Rule val temporary = TemporaryFolder()
    private val secret = "0123456789abcdef".repeat(4)
    private val uri = "nostr+walletconnect://${"a".repeat(64)}?relay=wss%3A%2F%2Frelay.example&secret=$secret"
    private val keys = TestWalletKeys()
    private fun store() = WalletSecretStore(temporary.root, keys)

    @Test fun writeReadAndDelete() {
        val store = store()
        store.write(uri)
        assertEquals("ADR 0011 check 1: the URI must survive a read.", uri, store.read().uri)
        store.delete()
        assertEquals("ADR 0011 check 1: delete must remove the URI.", WalletRead(), store.read())
        assertNull("ADR 0011 R-WALLET-2: delete must remove the key.", keys.key)
    }

    @Test fun fileContainsNoSecretText() {
        val store = store()
        store.write(uri)
        assertFalse("ADR 0011 check 2: the file must contain no secret text.",
            store.file.readBytes().toString(Charsets.ISO_8859_1).contains(secret))
        assertEquals("ADR 0011 R-WALLET-2: remove each temporary file.",
            listOf("connection.bin"), store.file.parentFile!!.list()!!.toList())
    }

    @Test fun fileIsBelowNoBackupFilesDir() {
        val context = RuntimeEnvironment.getApplication()
        val store = WalletSecretStore(context.noBackupFilesDir, keys)
        assertEquals("ADR 0011 check 3: use noBackupFilesDir/wallet/connection.bin.",
            File(context.noBackupFilesDir, "wallet/connection.bin"), store.file)
    }

    @Test fun changedCiphertextRemovesTheFileAndKey() {
        val store = store()
        store.write(uri)
        val bytes = store.file.readBytes()
        bytes[bytes.lastIndex] = (bytes.last().toInt() xor 1).toByte()
        store.file.writeBytes(bytes)
        assertEquals("ADR 0011 check 4: report a failed read without an exception.", WalletRead(failed = true), store.read())
        assertFalse("ADR 0011 check 4: remove the unreadable file.", store.file.exists())
        assertNull("ADR 0011 R-WALLET-4: remove the key after a failed read.", keys.key)
        assertEquals(WalletRead(), store.read())
    }

    @Test fun missingKeyRemovesTheFile() {
        val store = store()
        store.write(uri)
        keys.key = null
        assertEquals("ADR 0011 R-WALLET-4: a missing key must give a failed read.", WalletRead(failed = true), store.read())
        assertFalse("ADR 0011 R-WALLET-4: remove the unreadable file.", store.file.exists())
    }

    @Test fun truncatedFileRemovesTheFile() {
        val store = store()
        store.write(uri)
        store.file.writeBytes(byteArrayOf(1, 2))
        assertEquals("ADR 0011 check 4: a short file must give a failed read.", WalletRead(failed = true), store.read())
        assertFalse("ADR 0011 check 4: remove the short file.", store.file.exists())
    }

    @Test fun eachWriteUsesANewIv() {
        val store = store()
        store.write(uri)
        val first = store.file.readBytes()
        store.write(uri)
        assertFalse("ADR 0011 R-WALLET-1: do not reuse the GCM IV.", first.contentEquals(store.file.readBytes()))
        assertEquals(uri, store.read().uri)
    }
}
