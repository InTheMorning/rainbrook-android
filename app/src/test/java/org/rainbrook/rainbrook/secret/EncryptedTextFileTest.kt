package org.rainbrook.rainbrook.secret

import android.security.keystore.KeyPermanentlyInvalidatedException
import java.io.File
import java.security.ProviderException
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class EncryptedTextFileTest {
    @get:Rule val folder = TemporaryFolder(File("build"))

    private class Keys : SecretKeyProvider {
        var key: SecretKey? = null
        var nextFailure: Exception? = null
        var deletes = 0

        override fun read(): SecretKey? {
            val failure = nextFailure
            nextFailure = null
            if (failure != null) throw failure
            return key
        }

        override fun create(): SecretKey = KeyGenerator.getInstance("AES").generateKey().also { key = it }

        override fun delete() {
            deletes++
            key = null
        }
    }

    @Test fun keepsTheTextAndKeyAfterATemporaryFailure() {
        val keys = Keys()
        val file = EncryptedTextFile(folder.newFile(), keys, keepOnTemporaryFailure = true)
        file.write("registration")
        val ciphertext = file.file.readBytes()
        val key = keys.key
        keys.nextFailure = ProviderException()

        assertEquals(SecretRead(failed = true, temporaryFailure = true), file.read())
        assertEquals(0, keys.deletes)
        assertSame(key, keys.key)
        assertArrayEquals(ciphertext, file.file.readBytes())
        assertEquals(SecretRead("registration"), file.read())
    }

    @Test fun permanentFailuresDeleteTheTextAndKey() {
        val keys = Keys()
        val file = EncryptedTextFile(folder.newFile(), keys, keepOnTemporaryFailure = true)
        val damages: List<() -> Unit> = listOf(
            { file.file.writeBytes(byteArrayOf(0)) },
            { keys.key = null },
            {
                val bytes = file.file.readBytes()
                bytes[bytes.lastIndex] = (bytes.last().toInt() xor 1).toByte()
                file.file.writeBytes(bytes)
            },
            { keys.nextFailure = KeyPermanentlyInvalidatedException() },
        )
        for ((index, damage) in damages.withIndex()) {
            file.write("registration")
            damage()
            assertEquals(SecretRead(failed = true), file.read())
            assertFalse(file.file.exists())
            assertNull(keys.key)
            assertEquals(index + 1, keys.deletes)
        }
    }
}
