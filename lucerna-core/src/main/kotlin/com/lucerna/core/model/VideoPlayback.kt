package com.lucerna.core.model

import kotlin.math.abs

/**
 * 视频壁纸的播放速度。
 *
 * [PAUSED] 表示暂停；其余是相对原速的倍率。设置页沿用的就是这里的顺序。
 */
enum class VideoPlaybackSpeed(val speed: Float) {
    PAUSED(0f),
    X0_5(0.5f),
    X1(1f),
    X1_5(1.5f),
    X2(2f),
    X3(3f);

    /** 是否处于暂停状态。 */
    val paused: Boolean get() = speed <= 0f

    companion object {
        /** 把任意数值收拢到最接近的档位。 */
        fun fromSpeed(speed: Float): VideoPlaybackSpeed =
            entries.minByOrNull { abs(it.speed - speed) } ?: X1

        /** 持久化 / 传给播放器前统一成合法档位。 */
        fun normalize(speed: Float): Float = fromSpeed(speed).speed
    }
}
