package org.rainbrook.rainbrook.cover

import org.junit.Assert.assertEquals
import org.junit.Test
import uniffi.musicindex_ffi.LibraryArtistKind
import uniffi.musicindex_ffi.LibraryArtistRow
import uniffi.musicindex_ffi.LibraryRelease
import uniffi.musicindex_ffi.MediumGroup

class EntityArtworkInputTest {
    private val a = "https://img.example/a"
    private val b = "https://img.example/b"
    private val privateKey = "private:00000000-0000-0000-0000-000000000003"
    private val artist = LibraryArtistRow(id = "name:artist", title = "Artist", artworkUrl = null, kind = LibraryArtistKind.NAMES,
        route = null, sortDate = null, feedGuids = listOf("a", privateKey),
        releaseIds = listOf("a", privateKey), singleTrackIds = emptyList(), isExplicit = false)
    private val releases = mapOf("a" to release("a", a), privateKey to release(privateKey, b))

    @Test fun ownImagePrecedesReleaseCovers() {
        val own = "https://img.example/artist"
        val index = Cover(a, CoverSource.Index)
        val privateFeed = Cover(b, CoverSource.PrivateFeed)
        val mosaic = EntityCoverArt.Mosaic(listOf(index, privateFeed, privateFeed, index))
        assertEquals(EntityCoverArt.Image(Cover(own, CoverSource.Index), next = mosaic),
            EntityArtworkInput.libraryArtist(artist.copy(artworkUrl = own), releases).resolve())
    }

    @Test fun twoReleasesKeepTheCrateSequenceAndCoverSources() {
        val index = Cover(a, CoverSource.Index)
        val privateFeed = Cover(b, CoverSource.PrivateFeed)
        assertEquals(EntityCoverArt.Mosaic(listOf(index, privateFeed, privateFeed, index)),
            EntityArtworkInput.libraryArtist(artist, releases).resolve())
    }

    @Test fun cleanedUrlKeepsTheSourceOfTheFirstMatchingCover() {
        val original = "https://IMG.EXAMPLE:443/b"
        val input = artist.copy(releaseIds = listOf(privateKey, "a", "duplicate"))
        val covers = releases + (privateKey to release(privateKey, "  $original  ")) +
            ("duplicate" to release("duplicate", b))
        val privateFeed = Cover("  $original  ", CoverSource.PrivateFeed)
        val index = Cover(a, CoverSource.Index)
        assertEquals(EntityCoverArt.Mosaic(listOf(privateFeed, index, index, privateFeed)),
            EntityArtworkInput.libraryArtist(input, covers).resolve())
    }

    @Test fun onePrivateCoverKeepsItsSource() {
        assertEquals(EntityCoverArt.Image(Cover(b, CoverSource.PrivateFeed)),
            EntityArtworkInput.libraryArtist(artist, releases - "a").resolve())
    }

    @Test fun noUsableCoverGivesThePlaceholder() {
        assertEquals(EntityCoverArt.Placeholder,
            EntityArtworkInput.namedArtist(listOf(null, "", "file:///cover.jpg")).resolve())
    }

    private fun release(key: String, url: String) = LibraryRelease(
        group = MediumGroup.MUSIC, feedGuid = key, title = key, artist = "Artist", artistInputs = null,
        typeWord = "Album", releaseKind = null, trackCount = null, source = null, medium = null,
        podcastGuid = null, valueBlocks = null, releaseDate = null, artworkUrl = url, tracks = emptyList(),
        isExplicit = false,
    )
}
