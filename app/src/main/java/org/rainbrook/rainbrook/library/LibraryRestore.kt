package org.rainbrook.rainbrook.library

import uniffi.musicindex_ffi.*

internal data class LibraryBeforeRemoval(
    val releases: List<LibraryRelease>,
    val singleTracks: List<LibraryTrack>,
    val removedEpisodes: Map<String, List<String>>,
) {
    constructor(before: LibraryView, after: LibraryView) : this(before.releases, before.singleTracks,
        before.releases.filter { it.isSavedShow() }.mapNotNull { show ->
            val current = after.releases.find { it.feedGuid == show.feedGuid } ?: return@mapNotNull null
            val remaining = current.tracks.map { it.trackGuid }.toSet()
            val removed = show.tracks.map { it.trackGuid }.filterNot { it in remaining }
            if (removed.isEmpty()) null else show.feedGuid to removed
        }.toMap())
}

internal fun LibraryRelease.isSavedShow(): Boolean =
    transportOnDemandSource(feedGuid, group, medium, null) == TransportSource.EPISODE

internal fun restoreEvents(before: LibraryBeforeRemoval, now: LibraryView): List<LibraryEvent> {
    val currentReleases = now.releases.associateBy { it.feedGuid }
    val earlierReleases = before.releases.map { it.feedGuid }.toSet()
    val releases = before.releases.map { currentReleases[it.feedGuid] ?: it } +
        now.releases.filter { it.feedGuid !in earlierReleases }
    val releaseTracks = releases.flatMap { it.tracks }.map { it.trackGuid }.toSet()
    val currentTracks = now.singleTracks.associateBy { it.trackGuid }
    val earlierTracks = before.singleTracks.map { it.trackGuid }.toSet()
    val tracks = (before.singleTracks.map { currentTracks[it.trackGuid] ?: it } +
        now.singleTracks.filter { it.trackGuid !in earlierTracks }).filter { it.trackGuid !in releaseTracks }
    val releaseStart = now.releases.zip(releases).takeWhile { (a, b) -> a == b }.size
    val trackStart = now.singleTracks.zip(tracks).takeWhile { (a, b) -> a == b }.size
    val keptShows = now.releases.filter { it.isSavedShow() }.map { it.feedGuid }.toSet()
    val presentReleaseTracks = now.releases.flatMap { it.tracks }.map { it.trackGuid }.toSet()
    return buildList {
        now.singleTracks.drop(trackStart).filter { it.trackGuid !in presentReleaseTracks }
            .forEach { add(LibraryEvent.RemoveTrack(it.trackGuid)) }
        now.releases.drop(releaseStart).filterNot { it.feedGuid in keptShows }.forEach { add(LibraryEvent.RemoveRelease(it.feedGuid)) }
        releases.drop(releaseStart).filterNot { it.feedGuid in keptShows }.forEach { add(LibraryEvent.AddRelease(it)) }
        releases.forEach { release ->
            val removed = before.removedEpisodes[release.feedGuid]
            if (release.feedGuid in keptShows && removed != null) {
                val earlier = before.releases.first { it.feedGuid == release.feedGuid }
                add(LibraryEvent.RestoreEpisodes(earlier, removed))
            }
        }
        tracks.drop(trackStart).forEach { add(LibraryEvent.AddTrack(it)) }
    }
}
