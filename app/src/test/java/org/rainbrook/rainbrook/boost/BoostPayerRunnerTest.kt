package org.rainbrook.rainbrook.boost

import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.util.concurrent.CountDownLatch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.rainbrook.rainbrook.wallet.NwcSessionRunner
import uniffi.musicindex_ffi.*

class BoostPayerRunnerTest {
    private val uri = "nostr+walletconnect://" + "11".repeat(32) + "?relay=wss://relay.example&secret=" + "22".repeat(32)
    private fun payer(address: Boolean = false): BoostPayer {
        val destination = if (address) """{"type":"lnaddress","address":"artist@pay.io","split":100}"""
            else """{"type":"node","address":"${"02" + "11".repeat(32)}","split":100}"""
        val payload = requireNotNull(decodeLiveValue("""{"title":"Song","eventGuid":"event","blockGuid":"block","value":{"destinations":[$destination]}}""".toByteArray()))
        return BoostPayer.pay(listOf(BoostPart(payload.destinations.single(), 100_000)), payload, 100,
            BoostSender(null, null, "Rainbrook", null),
            BoostContext(BoostAction.AUTO, "id", BoostShow("Station", BoostShowSource.STATION), null, null, null))
    }
    private val paid = NwcSessionRunner { _, _ ->
        NwcSessionEffect.PaymentsFinished(NwcPaymentsResult.Success(listOf(NwcPaymentOutcome.Paid)))
    }

    @Test fun keysendPartIsPaid() = runBlocking {
        val parts = BoostPayerRunner({ error("Unexpected fetch.") }, paid).run(payer(), uri)
        assertEquals(1L, boostResultSummary(parts).paidParts)
        assertEquals(BoostPaymentPath.KEYSEND, parts.single().path)
    }

    @Test fun lightningAddressUsesInvoicePath() = runBlocking {
        val urls = mutableListOf<String>()
        val runner = BoostPayerRunner({ url ->
            urls += url
            when {
                url.contains("keysend") -> BoostPayerInput.FetchFailed
                url.contains("lnurlp") -> BoostPayerInput.Fetched(200u, """{"callback":"https://pay.io/cb","maxSendable":1000000000,"minSendable":1000,"tag":"payRequest"}""".toByteArray())
                else -> BoostPayerInput.Fetched(200u, """{"pr":"lnbc1u1pvjluezpp5qqqsyqcyq5rqwzqfqqqsyqcyq5rqwzqfqqqsyqcyq5rqwzqfqypqdq5xysxxatsyp3k7enxv4js"}""".toByteArray())
            }
        }, paid)
        val parts = runner.run(payer(true), uri)
        assertEquals(1L, boostResultSummary(parts).paidParts)
        assertEquals(BoostPaymentPath.INVOICE, parts.single().path)
        assertEquals(3, urls.size)
    }

    @Test fun fetchFailureAndWalletFailureGiveFailedParts() = runBlocking {
        val fetchParts = BoostPayerRunner({ BoostPayerInput.FetchFailed }, paid).run(payer(true), uri)
        assertTrue(boostResultFailed(boostResultSummary(fetchParts)))
        val failed = NwcSessionRunner { _, _ -> throw java.io.IOException() }
        val walletParts = BoostPayerRunner({ BoostPayerInput.FetchFailed }, failed).run(payer(), uri)
        assertTrue(boostResultFailed(boostResultSummary(walletParts)))
    }

    // A sub-wallet of Alby Hub refuses a payment that is more than its own balance.
    @Test fun aRefusalOfTheWalletGivesItsCodeAndText() = runBlocking {
        val refusal = NwcSessionRunner { _, _ -> NwcSessionEffect.PaymentsFinished(NwcPaymentsResult.Success(
            listOf(NwcPaymentOutcome.WalletError("INSUFFICIENT_BALANCE", "Not enough sats")))) }
        val part = BoostPayerRunner({ error("Unexpected fetch.") }, refusal).run(payer(), uri).single()
        assertEquals(BoostFailure.WalletError("INSUFFICIENT_BALANCE", "Not enough sats"), part.failure)
    }

    @Test fun noWalletStartsNoSessionAndInvalidWalletGivesFailure() = runBlocking {
        var sessions = 0
        val runner = BoostPayerRunner({ BoostPayerInput.FetchFailed }, NwcSessionRunner { _, _ ->
            sessions++; error("Unexpected session.")
        })
        assertTrue(boostResultFailed(boostResultSummary(runner.run(payer(), null))))
        assertTrue(boostResultFailed(boostResultSummary(runner.run(payer(), "invalid"))))
        assertEquals(0, sessions)
    }

    @Test fun httpAddressAndSlowServerGiveFetchFailed() = runBlocking {
        val release = CountDownLatch(1)
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange -> release.await(); exchange.close() }
        server.start()
        val url = "http://127.0.0.1:${server.address.port}/"
        try {
            assertEquals(BoostPayerInput.FetchFailed, BoostHttp(timeoutMs = 100).fetch(url))
            assertEquals(BoostPayerInput.FetchFailed, BoostHttp(timeoutMs = 100, httpsOnly = false).fetch(url))
        } finally { release.countDown(); server.stop(0) }
    }
}
