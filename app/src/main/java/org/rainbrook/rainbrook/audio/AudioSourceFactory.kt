@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package org.rainbrook.rainbrook.audio

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.util.Util
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.extractor.text.SubtitleParser
import org.rainbrook.rainbrook.player.storedCandidates
import org.rainbrook.rainbrook.player.storedVersions

internal class AudioSourceFactory(private val context: Context, private val cache: AudioCache) : MediaSource.Factory {
    private val regular = DefaultMediaSourceFactory(context)
    private var drmProvider: DrmSessionManagerProvider? = null
    private var loadPolicy: LoadErrorHandlingPolicy? = null
    private var subtitleFactory: SubtitleParser.Factory? = null

    fun cacheUrl(item: MediaItem?): String? {
        if (item?.mediaId?.startsWith("queue:") != true) return null
        val config = item.localConfiguration ?: return null
        val url = config.uri.toString()
        if (config.uri.scheme !in listOf("https", "http")) return null
        val candidate = (storedCandidates(item) + storedVersions(item)).firstOrNull { url in it.sources }
        val types = listOfNotNull(config.mimeType, candidate?.mimeType)
        if (types.any { it.startsWith("video/", ignoreCase = true) }) return null
        if (Util.inferContentTypeForUriAndMimeType(config.uri, types.firstOrNull()) != C.CONTENT_TYPE_OTHER) return null
        return url
    }

    fun usesAudioCache(item: MediaItem): Boolean = cacheUrl(item)?.let { !cache.isRefused(it) } == true

    override fun createMediaSource(mediaItem: MediaItem): MediaSource {
        val play = cacheUrl(mediaItem)?.let(cache::cachePlay) ?: return regular.createMediaSource(mediaItem)
        val identity = AudioSourceIdentity()
        val cached = DefaultMediaSourceFactory(context)
            .setDataSourceFactory { CachedAudioDataSource(cache, identity, play) }
        drmProvider?.let(cached::setDrmSessionManagerProvider)
        loadPolicy?.let(cached::setLoadErrorHandlingPolicy)
        subtitleFactory?.let(cached::setSubtitleParserFactory)
        return cached.createMediaSource(mediaItem)
    }

    override fun getSupportedTypes(): IntArray = regular.supportedTypes

    override fun setDrmSessionManagerProvider(provider: DrmSessionManagerProvider): AudioSourceFactory = apply {
        regular.setDrmSessionManagerProvider(provider)
        drmProvider = provider
    }

    override fun setLoadErrorHandlingPolicy(policy: LoadErrorHandlingPolicy): AudioSourceFactory = apply {
        regular.setLoadErrorHandlingPolicy(policy)
        loadPolicy = policy
    }

    override fun setSubtitleParserFactory(factory: SubtitleParser.Factory): AudioSourceFactory = apply {
        regular.setSubtitleParserFactory(factory)
        subtitleFactory = factory
    }
}
