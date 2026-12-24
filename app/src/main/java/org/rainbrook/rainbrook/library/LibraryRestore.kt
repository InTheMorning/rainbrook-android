package org.rainbrook.rainbrook.library

import uniffi.musicindex_ffi.*

internal data class LibraryBeforeRemoval(val releases: List<LibraryRelease>, val singleTracks: List<LibraryTrack>) {
    constructor(view: LibraryView) : this(view.releases, view.singleTracks)
}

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
    val presentReleaseTracks = now.releases.flatMap { it.tracks }.map { it.trackGuid }.toSet()
    return buildList {
        now.singleTracks.drop(trackStart).filter { it.trackGuid !in presentReleaseTracks }
            .forEach { add(LibraryEvent.RemoveTrack(it.trackGuid)) }
        now.releases.drop(releaseStart).forEach { add(LibraryEvent.RemoveRelease(it.feedGuid)) }
        releases.drop(releaseStart).forEach { add(LibraryEvent.AddRelease(it)) }
        tracks.drop(trackStart).forEach { add(LibraryEvent.AddTrack(it)) }
    }
}
