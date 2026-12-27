package org.rainbrook.rainbrook.push

import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import uniffi.musicindex_ffi.*

class PushRegistrationCasesTest {
    private val cases = readPushCases("musicindex.pushRegistrationCases")

    @Test fun registrationCases() {
        for (case in cases.getJSONArray("cases").objects()) {
            val name = case.getString("name")
            val platform = case.getJSONObject("platform").let {
                when (it.getString("type")) {
                    "android" -> PushPlatform.Android
                    "apple" -> PushPlatform.Apple(it.getString("bundle_id"))
                    else -> error("Unknown push platform.")
                }
            }
            val model = try {
                case.nullableText("stored")?.let { PushRegistration.read(platform, it) } ?: PushRegistration(platform)
            } catch (_: PushReadException.Invalid) {
                assertTrue(name, case.optBoolean("read_error"))
                continue
            }
            model.use {
                assertFalse(name, case.optBoolean("read_error"))
                for ((index, step) in case.getJSONArray("steps").objects().withIndex()) {
                    val label = "$name, step $index"
                    val expected = step.getJSONArray("effects").objects()
                    val actual = model.update(event(step.getJSONObject("event")))
                    assertEquals(label, expected.size, actual.size)
                    expected.zip(actual).forEach { (value, effect) -> assertEffect(label, value, effect) }
                    if (step.has("view")) assertEquals(label, view(step.getJSONObject("view")), model.view())
                }
            }
        }
    }

    @Test fun messageCases() {
        for (case in cases.getJSONArray("messages").objects()) {
            val message = case.optJSONObject("message")
            val expected = when (message?.getString("type")) {
                null -> null.also { check(case.isNull("message")) }
                "code" -> PushMessage.Code(message.getString("id"), message.getString("code"))
                "live" -> PushMessage.Live(message.getString("feed_guid"), message.nullableText("live_item_guid"),
                    message.getString("feed_title"), message.getString("live_item_title"))
                else -> error("Unknown push message.")
            }
            assertEquals(case.getString("name"), expected, pushMessage(case.getString("text").toByteArray()))
        }
    }

    private fun event(value: JSONObject): PushRegistrationEvent {
        val now = value.getLong("now_ms").toULong()
        val seconds = value.getLong("unix_secs")
        fun request() = value.getLong("request").toULong()
        return when (value.getString("type")) {
            "start" -> PushRegistrationEvent.Start(value.optJSONObject("target")?.let(::target), now, seconds)
            "clock" -> PushRegistrationEvent.Clock(now, seconds)
            "target" -> PushRegistrationEvent.Target(target(value.getJSONObject("target")), now, seconds)
            "code" -> PushRegistrationEvent.Code(value.getString("id"), value.getString("code"), now, seconds)
            "response" -> PushRegistrationEvent.Response(request(), value.getInt("status").toUShort(),
                value.nullableText("retry_after"), value.nullableText("body").orEmpty().toByteArray(), now, seconds)
            "network_failed" -> PushRegistrationEvent.NetworkFailed(request(), now, seconds)
            else -> error("Unknown registration event.")
        }
    }

    private fun target(value: JSONObject): PushTarget {
        val address = value.optJSONObject("address")
        val device = when (address?.getString("type")) {
            null -> null.also { check(value.isNull("address")) }
            "apns" -> DeviceAddress.Apns(address.getString("token"), address.getString("environment") == "sandbox")
            "webpush" -> DeviceAddress.WebPush(address.getString("endpoint"), address.getString("p256dh"),
                address.getString("auth"))
            else -> error("Unknown device address.")
        }
        val guids = value.getJSONArray("feed_guids")
        return PushTarget(value.nullableText("base"), device, (0 until guids.length()).map(guids::getString),
            value.getBoolean("feeds_known"))
    }

    private fun view(value: JSONObject) = PushRegistrationView(
        value.getBoolean("node_has_push"),
        value.nullableText("vapid_key"),
        PushRegistrationState.valueOf(value.getString("state").uppercase(Locale.ROOT)),
        value.nullableText("max_feeds")?.toUInt(),
        value.getLong("left_out").toUInt(),
    )

    private fun assertEffect(label: String, value: JSONObject, effect: PushRegistrationEffect) {
        when (value.getString("type")) {
            "send" -> {
                assertTrue(label, effect is PushRegistrationEffect.Send)
                effect as PushRegistrationEffect.Send
                assertEquals(label, value.getLong("request").toULong(), effect.request)
                assertEquals(label, PushMethod.valueOf(value.getString("method")), effect.method)
                assertEquals(label, value.getString("url"), effect.url)
                assertEquals(label, value.nullableText("bearer"), effect.bearer)
                assertJson(label, value.opt("body"), effect.body)
            }
            "wake_at" -> assertEquals(label, PushRegistrationEffect.WakeAt(value.getLong("at_ms").toULong()), effect)
            "save" -> {
                assertTrue(label, effect is PushRegistrationEffect.Save)
                assertJson(label, value.opt("json"), (effect as PushRegistrationEffect.Save).json)
            }
            else -> error("Unknown registration effect.")
        }
    }

    private fun assertJson(label: String, expected: Any?, actual: String?) {
        assertEquals(label, jsonValue(expected), jsonValue(actual?.let { JSONTokener(it).nextValue() }))
    }

    private fun jsonValue(value: Any?): Any? = when (value) {
        JSONObject.NULL -> null
        is JSONObject -> value.keys().asSequence().associateWith { jsonValue(value.get(it)) }
        is JSONArray -> (0 until value.length()).map { jsonValue(value.get(it)) }
        else -> value
    }

    private fun JSONObject.nullableText(key: String): String? = if (isNull(key)) null else get(key).toString()
}
