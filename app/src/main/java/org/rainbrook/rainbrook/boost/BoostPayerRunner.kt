package org.rainbrook.rainbrook.boost

import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.rainbrook.rainbrook.library.mediaHttpClient
import org.rainbrook.rainbrook.wallet.NwcSessionRunner
import uniffi.musicindex_ffi.*

/** Runs the lib effects off the main thread. */
class BoostPayerRunner(
    private val fetch: suspend (String) -> BoostPayerInput,
    private val sessions: NwcSessionRunner,
) {
    suspend fun run(payer: BoostPayer, walletText: String?): List<BoostPartResult> = withContext(Dispatchers.IO) {
        var effect = payer.start()
        while (true) {
            val input = when (val next = effect) {
                is BoostPayerEffect.Finished -> return@withContext next.parts
                is BoostPayerEffect.Fetch -> try {
                    fetch(next.url)
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    BoostPayerInput.FetchFailed
                }
                is BoostPayerEffect.Pay -> if (walletText == null) BoostPayerInput.WalletFailed else try {
                    when (val result = sessions.run(walletText, NwcSession.pay(walletText, next.payments))) {
                        is NwcSessionEffect.PaymentsFinished -> when (val answer = result.result) {
                            is NwcPaymentsResult.Success -> BoostPayerInput.WalletAnswered(answer.outcomes)
                            is NwcPaymentsResult.Failure -> BoostPayerInput.WalletFailed
                        }
                        else -> BoostPayerInput.WalletFailed
                    }
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    BoostPayerInput.WalletFailed
                }
            }
            effect = payer.step(input)
        }
        @Suppress("UNREACHABLE_CODE")
        emptyList()
    }
}

class BoostHttp(client: OkHttpClient = OkHttpClient(), timeoutMs: Long = 15_000, httpsOnly: Boolean = true) {
    private val client = mediaHttpClient(client, httpsOnly).newBuilder()
        .callTimeout(timeoutMs, TimeUnit.MILLISECONDS).build()

    suspend fun fetch(url: String): BoostPayerInput = withContext(Dispatchers.IO) {
        coroutineScope {
            val call = try {
                client.newCall(Request.Builder().url(url).get().build())
            } catch (_: IllegalArgumentException) {
                return@coroutineScope BoostPayerInput.FetchFailed
            }
            val cancel = launch(Dispatchers.Unconfined, CoroutineStart.UNDISPATCHED) {
                try { awaitCancellation() } finally { call.cancel() }
            }
            try {
                call.execute().use { response ->
                    BoostPayerInput.Fetched(response.code.toUShort(), response.body?.bytes() ?: byteArrayOf())
                }
            } catch (_: java.io.IOException) {
                BoostPayerInput.FetchFailed
            } finally { cancel.cancel() }
        }
    }
}
