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
    val lyrics: String = "",
) {
    fun overrides() = Overrides(index.ifEmpty { null }, imageCache.ifEmpty { null }, lyrics.ifEmpty { null }, relay = null)
}

internal data class StoredNode(
    val fields: NodeFields,
    val services: Services? = null,
    val readAt: Long? = null,
)

interface NodeValues {
    fun read(key: String): String?
    fun write(values: Map<String, String?>)
}

class NodeStore(private val values: NodeValues) {
    internal fun read() = StoredNode(
        NodeFields(values.read("rainbrook.node.address") ?: defaultNode(),
            values.read("rainbrook.node.override.index").orEmpty(),
            values.read("rainbrook.node.override.imageCache").orEmpty(),
            values.read("rainbrook.node.override.lyrics").orEmpty()),
        values.read("rainbrook.node.services.index")?.let { index ->
            // A value from before the relay base has no relay. The lib then uses the index base (musicindex ADR 0157 R-NODE-8).
            val relay = values.read("rainbrook.node.services.relay") ?: index
            Services(index, values.read("rainbrook.node.services.imageCache"),
                values.read("rainbrook.node.services.lyrics"), relay)
        },
        values.read("rainbrook.node.readAt")?.toLongOrNull(),
    )

    internal fun write(node: StoredNode) = values.write(mapOf(
        "rainbrook.node.address" to node.fields.address,
        "rainbrook.node.override.index" to node.fields.index,
        "rainbrook.node.override.imageCache" to node.fields.imageCache,
        "rainbrook.node.override.lyrics" to node.fields.lyrics,
        "rainbrook.node.services.index" to node.services?.index,
        "rainbrook.node.services.imageCache" to node.services?.imageCache,
        "rainbrook.node.services.lyrics" to node.services?.lyrics,
        "rainbrook.node.services.relay" to node.services?.relay,
        "rainbrook.node.readAt" to node.readAt?.toString(),
    ))

    companion object {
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
