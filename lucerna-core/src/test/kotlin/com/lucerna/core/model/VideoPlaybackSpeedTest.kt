package com.lucerna.core.model

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe


class VideoPlaybackSpeedTest : FunSpec({
    test("非法倍率会收拢到最接近的档位") {
        (VideoPlaybackSpeed.normalize(-1f)) shouldBe (0f)
        (VideoPlaybackSpeed.normalize(0.3f)) shouldBe (0.5f)
        (VideoPlaybackSpeed.normalize(1.2f)) shouldBe (1f)
        (VideoPlaybackSpeed.normalize(2.2f)) shouldBe (2f)
        (VideoPlaybackSpeed.normalize(10f)) shouldBe (3f)
    }

    test("零倍率表示暂停") {
        (VideoPlaybackSpeed.fromSpeed(0f).paused).shouldBe(true)
        (VideoPlaybackSpeed.fromSpeed(1f).paused).shouldBe(false)
    }
})
