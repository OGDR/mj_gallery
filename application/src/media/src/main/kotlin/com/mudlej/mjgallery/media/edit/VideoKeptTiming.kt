package com.mudlej.mjgallery.media.edit

internal data class VideoKeptTiming(
    val firstPictureUs: Long,
    val lastPictureUs: Long,
    val soundFromUs: Long?,
    val soundToUs: Long?,
)

internal object VideoKeptTimings {
    fun single(pictures: LongArray?, sounds: LongArray?, startUs: Long, endUs: Long?, speed: VideoSpeed, frameStep: Int): VideoKeptTiming? {
        val until = endUs ?: Long.MAX_VALUE
        val shown = pictures?.filter { it in startUs until until }?.takeIf { it.isNotEmpty() } ?: return null
        val last = shown[(shown.size - 1) / frameStep * frameStep]
        val heard = sounds?.filter { it in startUs until until }.orEmpty()
        return VideoKeptTiming(
            firstPictureUs = speed.outputUs(shown.first() - startUs),
            lastPictureUs = speed.outputUs(last - startUs),
            soundFromUs = heard.firstOrNull()?.let { speed.outputUs(it - startUs) },
            soundToUs = heard.lastOrNull()?.let { speed.outputUs(it - startUs) },
        )
    }

    fun parts(clips: List<VideoClip>, speed: VideoSpeed): VideoKeptTiming {
        fun at(clip: VideoClip, us: Long) = clip.outputOffsetUs + speed.outputUs(us - clip.startUs)
        return VideoKeptTiming(at(clips.first(), clips.first().firstUs), at(clips.last(), clips.last().lastUs), null, null)
    }

    fun silent(sounds: LongArray?, ranges: List<Pair<Long, Long?>>): Boolean =
        sounds != null && sounds.isNotEmpty() && ranges.none { (from, to) -> sounds.any { it >= from && it < (to ?: Long.MAX_VALUE) } }
}
