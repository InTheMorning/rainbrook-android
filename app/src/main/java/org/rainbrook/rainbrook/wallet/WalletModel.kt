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

// The screen state contains only the summary and the texts of the binding.
data class WalletState(
    val summary: NwcWalletSummary? = null,
    val error: String? = null,
    val busy: Boolean = true,
    val scanError: String? = null,
    val testing: Boolean = false,
    val testText: String? = null,
    val keysendWarning: String? = null,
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
    private val mutex = Mutex()
    private var testJob: Job? = null

    private fun clearTest() {
        testJob?.cancel()
        testJob = null
        mutableState.value = mutableState.value.copy(testing = false, testText = null, keysendWarning = null)
    }

    fun test() = scope.launch(dispatcher) {
        val job = currentCoroutineContext()[Job]!!
        val uri = mutex.withLock {
            if (mutableState.value.testing || mutableState.value.summary == null) return@launch
            val read = try { secrets.read() } catch (_: Exception) {
                mutableState.value = mutableState.value.copy(error = nwcStorageFailureText())
                return@launch
            }
            if (read.failed) {
                mutableState.value = WalletState(error = nwcStorageFailureText(), busy = false)
                return@launch
            }
            if (read.uri == null) return@launch
            testJob = job
            mutableState.value = mutableState.value.copy(testing = true, testText = null)
            read.uri
        }
        try {
            val result = NwcSession.test(uri).use { driver.run(uri, it) }
            mutex.withLock {
                currentCoroutineContext().ensureActive()
                if (result is NwcSessionEffect.TestFinished) {
                    mutableState.value = when (val outcome = result.result) {
                        is NwcTestResult.Success -> mutableState.value.copy(
                            testText = nwcConnectedText(outcome.alias, outcome.methods.size.toUInt()),
                            keysendWarning = nwcKeysendWarning(outcome.methods),
                        )
                        is NwcTestResult.Failure -> mutableState.value.copy(testText = nwcTestFailureText(outcome.failure))
                    }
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
                    read.failed -> WalletState(error = nwcStorageFailureText(), busy = false)
                    read.uri == null -> WalletState(busy = false)
                    else -> WalletState(summary = nwcWalletSummary(read.uri), busy = false)
                }
            } catch (_: Exception) {
                try { secrets.delete() } catch (_: Exception) {
                    // The screen must show the storage error if deletion fails.
                }
                WalletState(error = nwcStorageFailureText(), busy = false)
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

    private fun connectLocked(text: String, fromScanner: Boolean, onAccepted: () -> Unit = {}): Boolean {
        clearTest()
        mutableState.value = mutableState.value.copy(busy = true, error = null, scanError = null)
        val connection = try {
            parseNwcUri(text)
        } catch (error: NwcException) {
            mutableState.value = if (fromScanner) {
                mutableState.value.copy(scanError = nwcNotAWalletConnectionText(), busy = false)
            } else {
                mutableState.value.copy(error = nwcErrorText(error), busy = false)
            }
            return false
        }
        onAccepted()
        try {
            val summary = nwcWalletSummary(connection.uri)
            secrets.write(connection.uri)
            mutableState.value = WalletState(summary = summary, busy = false)
        } catch (_: Exception) {
            mutableState.value = mutableState.value.copy(error = nwcStorageFailureText(), busy = false)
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
                mutableState.value.copy(error = nwcStorageFailureText(), busy = false)
            }
        }
    }
}
