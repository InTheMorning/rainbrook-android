package org.rainbrook.rainbrook.cover

import uniffi.musicindex_ffi.EntityArtwork
import uniffi.musicindex_ffi.LibraryArtistRow
import uniffi.musicindex_ffi.LibraryRelease
import uniffi.musicindex_ffi.PageWorks
import uniffi.musicindex_ffi.PersonalPlaylist
import uniffi.musicindex_ffi.entityArtwork

sealed interface EntityCoverArt {
    data class Image(val cover: Cover, val next: EntityCoverArt = Placeholder) : EntityCoverArt
    data class Mosaic(val cells: List<Cover?>) : EntityCoverArt
    data object Placeholder : EntityCoverArt
}

internal class EntityArtworkInput private constructor(
    private val ownImage: String?,
    private val candidates: List<Cover>,
) {
    fun resolve(): EntityCoverArt {
        val next = resolveCovers()
        return if (ownImage != null && entityArtwork(ownImage, emptyList()) is EntityArtwork.Image) {
            EntityCoverArt.Image(Cover(ownImage, CoverSource.Index), next)
        } else {
            next
        }
    }

    private fun resolveCovers(): EntityCoverArt = when (val artwork = entityArtwork(null, candidates.map { it.url })) {
        is EntityArtwork.Image -> {
            val cover = matchingCovers(setOf(artwork.url))[artwork.url]
            cover?.let { EntityCoverArt.Image(it) } ?: EntityCoverArt.Placeholder
        }
        is EntityArtwork.Mosaic -> {
            val matches = matchingCovers(artwork.cells.toSet())
            EntityCoverArt.Mosaic(artwork.cells.map { matches[it] })
        }
        EntityArtwork.Placeholder -> EntityCoverArt.Placeholder
    }

    private fun matchingCovers(urls: Set<String>): Map<String, Cover> = buildMap {
        for (candidate in candidates) {
            val parsed = entityArtwork(null, listOf(candidate.url)) as? EntityArtwork.Image ?: continue
            if (parsed.url !in urls || parsed.url in this) continue
            put(parsed.url, candidate)
            if (size == urls.size) break
        }
    }

    companion object {
        fun publisherArtist(ownImage: String?, works: PageWorks?) = EntityArtworkInput(
            ownImage, (works?.listed.orEmpty() + works?.claims.orEmpty()).mapNotNull { work ->
                work.imageUrl?.let { Cover(it, CoverSource.Index) }
            },
        )

        fun namedArtist(images: List<String?>) = EntityArtworkInput(
            null, images.mapNotNull { url -> url?.let { Cover(it, CoverSource.Index) } },
        )

        fun libraryArtist(row: LibraryArtistRow, releasesById: Map<String, LibraryRelease>) = EntityArtworkInput(
            row.artworkUrl, row.releaseIds.mapNotNull { id ->
                val release = releasesById[id]
                release?.artworkUrl?.let { Cover(it, keyCoverSource(release.feedGuid)) }
            },
        )

        fun personalPlaylist(playlist: PersonalPlaylist) = EntityArtworkInput(
            null, playlist.entries.mapNotNull { (_, track) ->
                track.artworkUrl?.let { Cover(it, keyCoverSource(track.feedGuid)) }
            },
        )
    }
}
