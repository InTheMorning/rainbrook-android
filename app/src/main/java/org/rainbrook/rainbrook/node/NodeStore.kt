package org.rainbrook.rainbrook.node

import android.content.Context
import androidx.core.content.edit
import uniffi.musicindex_ffi.Overrides
import uniffi.musicindex_ffi.Services
import uniffi.musicindex_ffi.defaultNode

data class NodeFields(
    val address: String = defaultNode(),
    val index: String = "",
    val imageCache: String = "",
) {
    fun overrides() = Overrides(index.ifEmpty { null }, imageCache.ifEmpty { null }, lyrics = null, relay = null)
}

internal data class StoredNode(
    val fields: NodeFields,
    val services: Services? = null,
    val readAt: Long? = null,
    val pushKnown: Boolean = services != null,
) {
    val knowsPush get() = services != null && pushKnown
}

interface NodeValues {
    fun read(key: String): String?
    fun write(values: Map<String, String?>)
}

class NodeStore(private val values: NodeValues) {
    internal fun read(): StoredNode {
        val push = values.read(PUSH_KEY)
        return StoredNode(
            NodeFields(values.read("rainbrook.node.address") ?: defaultNode(),
                values.read("rainbrook.node.override.index").orEmpty(),
                values.read("rainbrook.node.override.imageCache").orEmpty()),
            values.read("rainbrook.node.services.index")?.let { index ->
                // A value from before the relay base has no relay. The lib then uses the index base (musicindex ADR 0157 R-NODE-8).
                val relay = values.read("rainbrook.node.services.relay") ?: index
                Services(index, values.read("rainbrook.node.services.imageCache"), lyrics = null, relay,
                    push = push?.ifEmpty { null })
            },
            values.read("rainbrook.node.readAt")?.toLongOrNull(),
            pushKnown = push != null,
        )
    }

    internal fun write(node: StoredNode) = values.write(mapOf(
        "rainbrook.node.address" to node.fields.address,
        "rainbrook.node.override.index" to node.fields.index,
        "rainbrook.node.override.imageCache" to node.fields.imageCache,
        "rainbrook.node.services.index" to node.services?.index,
        "rainbrook.node.services.imageCache" to node.services?.imageCache,
        "rainbrook.node.services.relay" to node.services?.relay,
        PUSH_KEY to node.services?.let { it.push.orEmpty().takeIf { node.pushKnown } },
        "rainbrook.node.readAt" to node.readAt?.toString(),
        // An earlier build stored these two. A write removes them (musicindex ADR 0157 R-NODE-4 item 5).
        "rainbrook.node.override.lyrics" to null,
        "rainbrook.node.services.lyrics" to null,
    ))

    companion object {
        private const val PUSH_KEY = "rainbrook.node.services.push"

        fun create(context: Context): NodeStore {
            val preferences = context.getSharedPreferences("rainbrook", Context.MODE_PRIVATE)
            return NodeStore(object : NodeValues {
                override fun read(key: String) = preferences.getString(key, null)
                override fun write(values: Map<String, String?>) {
                    preferences.edit { values.forEach { (key, value) -> putString(key, value) } }
                }
            })
        }
    }
}
