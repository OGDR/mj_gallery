package com.mudlej.mjgallery.media.edit

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class VideoKeptTimingTest {
    private val pictures = longArrayOf(0, 33_000, 66_000, 900_000, 1_700_000)
    private val sounds = longArrayOf(148_000, 169_000, 190_000, 1_500_000)

    @Test fun `the kept pictures and sound come from the source, however uneven`() {
        assertEquals(VideoKeptTiming(0, 1_700_000, 148_000, 1_500_000),
            VideoKeptTimings.single(pictures, sounds, 0, null, VideoSpeed.NORMAL, 1))
        assertEquals(VideoKeptTiming(0, 834_000, 82_000, 124_000),
            VideoKeptTimings.single(pictures, sounds, 66_000, 1_000_000, VideoSpeed.NORMAL, 1))
    }

    @Test fun `speed and dropped pictures move the expected times`() {
        assertEquals(VideoKeptTiming(0, 850_000, 74_000, 750_000), VideoKeptTimings.single(pictures, sounds, 0, null, VideoSpeed(200), 2))
        assertEquals(33_000L, VideoKeptTimings.single(pictures, sounds, 0, 900_000, VideoSpeed(200), 2)?.lastPictureUs)
        assertEquals(33_000L, VideoKeptTimings.single(pictures, sounds, 0, 1_000_000, VideoSpeed(200), 2)?.lastPictureUs)
    }

    @Test fun `without the source's picture times nothing is expected`() {
        assertNull(VideoKeptTimings.single(null, null, 0, null, VideoSpeed.NORMAL, 1))
        assertNull(VideoKeptTimings.single(pictures, sounds, 2_000_000, null, VideoSpeed.NORMAL, 1))
    }

    @Test fun `a kept range before the sound starts is silent`() {
        assertTrue(VideoKeptTimings.silent(sounds, listOf(0L to 140_000L)))
        assertFalse(VideoKeptTimings.silent(sounds, listOf(0L to 140_000L, 1_000_000L to null)))
        assertFalse(VideoKeptTimings.silent(null, listOf(0L to 140_000L)))
        assertFalse(VideoKeptTimings.silent(longArrayOf(), listOf(0L to 140_000L)))
    }
}
