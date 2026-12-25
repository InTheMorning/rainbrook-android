package org.rainbrook.rainbrook.wallet

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.rainbrook.rainbrook.R
import uniffi.musicindex_ffi.*

sealed interface WalletError {
    data object Storage : WalletError
    data object Scan : WalletError
    data class Connection(val error: NwcException) : WalletError

    fun text(language: String): String = when (this) {
        Storage -> nwcStorageFailureText(language)
        Scan -> nwcNotAWalletConnectionText(language)
        is Connection -> nwcErrorText(error, language)
    }
}

fun NwcTestResult.text(language: String): String = when (this) {
    is NwcTestResult.Success -> nwcConnectedText(alias, methods.size.toUInt(), language)
    is NwcTestResult.Failure -> nwcTestFailureText(failure, language)
}

data class WalletState(
    val summary: NwcWalletSummary? = null,
    val error: WalletError? = null,
    val busy: Boolean = true,
    val scanError: WalletError? = null,
    val testing: Boolean = false,
    val testResult: NwcTestResult? = null,
    val testedMethods: List<String>? = null,
) {
    val rowValue: Int get() = if (summary == null) R.string.wallet_not_connected else R.string.wallet_connected
}

// A ViewModel, so the state and a running test stay through a configuration change. The app gives no scope and uses
// viewModelScope. Tests give their own scope.
class WalletModel(
    private val secrets: WalletSecrets,
    scope: CoroutineScope? = null,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val driver: NwcSessionRunner = NwcSessionDriver(org.rainbrook.rainbrook.library.mediaHttpClient()),
) : ViewModel() {
    companion object {
        fun create(context: Context): WalletModel = WalletModel(WalletSecretStore(context.applicationContext))
    }

    private val scope: CoroutineScope = scope ?: viewModelScope
    private val mutableState = MutableStateFlow(WalletState())
    val state = mutableState.asStateFlow()
    private val mutableLink = MutableStateFlow<WalletLink?>(null)
    val link = mutableLink.asStateFlow()
    // The connection text of the open question. It holds the secret, so no state and no saved state has it.
    private var linkText: String? = null
    private val mutex = Mutex()
    private var testJob: Job? = null

    private fun clearTest() {
        testJob?.cancel()
        testJob = null
        mutableState.value = mutableState.value.copy(testing = false, testResult = null, testedMethods = null)
    }

    fun test() = scope.launch(dispatcher) {
        val job = currentCoroutineContext()[Job]!!
        val uri = mutex.withLock {
            if (mutableState.value.testing || mutableState.value.summary == null) return@launch
            val read = try { secrets.read() } catch (_: Exception) {
                mutableState.value = mutableState.value.copy(error = WalletError.Storage)
                return@launch
            }
            if (read.failed) {
                mutableState.value = WalletState(error = WalletError.Storage, busy = false)
                return@launch
            }
            if (read.uri == null) return@launch
            testJob = job
            mutableState.value = mutableState.value.copy(testing = true, testResult = null)
            read.uri
        }
        try {
            val result = NwcSession.test(uri).use { driver.run(uri, it) }
            mutex.withLock {
                currentCoroutineContext().ensureActive()
                if (result is NwcSessionEffect.TestFinished) {
                    mutableState.value = mutableState.value.copy(
                        testResult = result.result,
                        testedMethods = (result.result as? NwcTestResult.Success)?.methods
                            ?: mutableState.value.testedMethods,
                    )
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } finally {
            withContext(NonCancellable) {
                mutex.withLock {
                    if (testJob === job) {
                        testJob = null
                        mutableState.value = mutableState.value.copy(testing = false)
                    }
                }
            }
        }
    }

    fun load() = scope.launch(dispatcher) {
        mutex.withLock {
            clearTest()
            mutableState.value = WalletState(busy = true)
            mutableState.value = try {
                val read = secrets.read()
                when {
                    read.failed -> WalletState(error = WalletError.Storage, busy = false)
                    read.uri == null -> WalletState(busy = false)
                    else -> WalletState(summary = nwcWalletSummary(read.uri), busy = false)
                }
            } catch (_: Exception) {
                try { secrets.delete() } catch (_: Exception) {
                    // The screen must show the storage error if deletion fails.
                }
                WalletState(error = WalletError.Storage, busy = false)
            }
        }
    }

    fun connect(text: String) = scope.launch(dispatcher) {
        mutex.withLock { connectLocked(text, fromScanner = false) }
    }

    fun connectScanned(text: String, onAccepted: () -> Unit = {}) = scope.async(dispatcher) {
        mutex.withLock { connectLocked(text, fromScanner = true, onAccepted) }
    }

    fun clearScanError() {
        mutableState.value = mutableState.value.copy(scanError = null)
    }

    /** Asks about the wallet of a link. The stored wallet does not change. An open question stays. */
    fun openLink(text: String) = scope.launch(dispatcher) {
        mutex.withLock {
            if (mutableLink.value?.isQuestion == true) return@withLock
            mutableLink.value = try {
                val connection = parseNwcUri(text)
                val question = WalletLink.Connect(nwcWalletSummary(connection.uri))
                linkText = connection.uri
                question
            } catch (error: NwcException) {
                WalletLink.NotConnected(WalletError.Connection(error))
            }
        }
    }

    /** Accepts [question]. A second tap on the same button does not accept the subsequent question. */
    fun acceptLink(question: WalletLink) = scope.launch(dispatcher) {
        mutex.withLock {
            val text = linkText
            if (text == null || mutableLink.value !== question) return@withLock
            val stored = try {
                val read = secrets.read()
                check(!read.failed)
                read.uri?.takeIf { question is WalletLink.Connect && it != text }?.let(::nwcWalletSummary)
            } catch (_: Exception) {
                closeLinkLocked(WalletLink.NotConnected(WalletError.Storage))
                return@withLock
            }
            if (stored != null) {
                mutableLink.value = WalletLink.Replace(stored)
                return@withLock
            }
            connectLocked(text, fromScanner = false)
            closeLinkLocked(mutableState.value.error?.let(WalletLink::NotConnected) ?: WalletLink.Connected)
        }
    }

    fun closeLink() = scope.launch(dispatcher) {
        mutex.withLock { closeLinkLocked(null) }
    }

    private fun closeLinkLocked(result: WalletLink?) {
        linkText = null
        mutableLink.value = result
    }

    private fun connectLocked(text: String, fromScanner: Boolean, onAccepted: () -> Unit = {}): Boolean {
        clearTest()
        mutableState.value = mutableState.value.copy(busy = true, error = null, scanError = null)
        val connection = try {
            parseNwcUri(text)
        } catch (error: NwcException) {
            mutableState.value = if (fromScanner) {
                mutableState.value.copy(scanError = WalletError.Scan, busy = false)
            } else {
                mutableState.value.copy(error = WalletError.Connection(error), busy = false)
            }
            return false
        }
        onAccepted()
        try {
            val summary = nwcWalletSummary(connection.uri)
            secrets.write(connection.uri)
            mutableState.value = WalletState(summary = summary, busy = false)
        } catch (_: Exception) {
            mutableState.value = mutableState.value.copy(error = WalletError.Storage, busy = false)
        }
        return true
    }

    fun disconnect() = scope.launch(dispatcher) {
        mutex.withLock {
            clearTest()
            mutableState.value = mutableState.value.copy(busy = true)
            mutableState.value = try {
                secrets.delete()
                WalletState(busy = false)
            } catch (_: Exception) {
                mutableState.value.copy(error = WalletError.Storage, busy = false)
            }
        }
    }
}
