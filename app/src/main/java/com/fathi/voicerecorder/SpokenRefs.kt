package com.fathi.voicerecorder

/** Names for the things inside a project that are said out loud. A clip is named by where it is, not by its
 * internal id: "clip 2 on track 1". The order is the order he meets them on the timeline, left to right, and
 * ties are broken by the id so the same project always gives the same numbers. */
internal object SpokenRefs {
    fun clip(project: MultitrackProject, clipId: String): String {
        val trackIndex = project.tracks.indexOfFirst { t -> t.clips.any { it.id == clipId } }
        if (trackIndex < 0) return "a clip that is no longer in the project"
        val track = project.tracks[trackIndex]
        return clipOn(track, clipId) + " on track " + (trackIndex + 1)
    }

    /** The clip inside one track, when the track is already being talked about. */
    fun clipOn(track: MultitrackProject.Track, clipId: String): String {
        val ordered = track.clips.sortedWith(compareBy({ it.position }, { it.id }))
        val index = ordered.indexOfFirst { it.id == clipId }
        return "clip " + (if (index < 0) ordered.size + 1 else index + 1)
    }

    /** A frequency region by its place in the list. */
    fun region(index: Int): String = "region " + (index + 1)
}
