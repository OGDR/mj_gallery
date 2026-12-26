package com.mudlej.mjgallery.media.edit

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class VideoStallLimitTest {
    @Test fun `the wait grows with what is read before the last kept part`() {
        assertEquals(10_000L, VideoSources.stallLimitMs(10_000, listOf(0)))
        assertEquals(1_805_000L, VideoSources.stallLimitMs(10_000, listOf(1_795_000_000)))
        assertEquals(610_000L, VideoSources.stallLimitMs(10_000, listOf(0, 600_000_000, 0)))
        assertEquals(10_000L, VideoSources.stallLimitMs(10_000, emptyList()))
    }
}
