package com.lucerna.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class VideoPlaybackSpeedTest {
    @Test
    fun `非法倍率会收拢到最接近的档位`() {
        assertEquals(0f, VideoPlaybackSpeed.normalize(-1f))
        assertEquals(0.5f, VideoPlaybackSpeed.normalize(0.3f))
        assertEquals(1f, VideoPlaybackSpeed.normalize(1.2f))
        assertEquals(2f, VideoPlaybackSpeed.normalize(2.2f))
        assertEquals(3f, VideoPlaybackSpeed.normalize(10f))
    }

    @Test
    fun `零倍率表示暂停`() {
        assertTrue(VideoPlaybackSpeed.fromSpeed(0f).paused)
        assertFalse(VideoPlaybackSpeed.fromSpeed(1f).paused)
    }
}
