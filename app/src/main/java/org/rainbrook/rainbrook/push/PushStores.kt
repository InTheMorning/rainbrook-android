package org.rainbrook.rainbrook.push

import android.content.Context
import androidx.core.content.edit
import java.io.File
import org.rainbrook.rainbrook.secret.EncryptedTextFile

internal interface PushTextStore {
    fun read(): String?
    fun write(text: String?)
}

internal class PushRegistrationReadUnavailable : Exception()

internal class PushChoicesStore(context: Context) : PushTextStore {
    private val preferences = context.getSharedPreferences("rainbrook", Context.MODE_PRIVATE)

    override fun read(): String? = try {
        preferences.getString(KEY, null)
    } catch (_: ClassCastException) {
        null
    }

    override fun write(text: String?) = preferences.edit { putString(KEY, text) }

    private companion object {
        const val KEY = "rainbrook.push.choices"
    }
}

internal class PushRegistrationStore(context: Context) : PushTextStore {
    private val secret = EncryptedTextFile(
        File(context.noBackupFilesDir, "push/registration.bin"),
        "rainbrook.push",
        keepOnTemporaryFailure = true,
    )

    override fun read(): String? {
        val result = secret.read()
        if (result.temporaryFailure) throw PushRegistrationReadUnavailable()
        return result.text
    }
    override fun write(text: String?) {
        if (text == null) secret.delete() else secret.write(text)
    }
}
