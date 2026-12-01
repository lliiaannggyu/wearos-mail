package com.tengwear.tengemail.ui

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.wear.compose.foundation.rotary.RotaryScrollableBehavior
import androidx.wear.compose.foundation.rotary.RotaryScrollableDefaults
import kotlinx.coroutines.CoroutineScope

/**
 * 表冠灵敏度：在系统给出的滚动量上再乘这个系数。
 *
 * 部分手表（OPPO Watch 等）把一次表冠刻度上报成非常大的滚动像素，
 * 导致「转一下列表直接到底」。这里统一把输入调温和。
 */
private const val ROTARY_SENSITIVITY = 0.55f

/**
 * 单次旋转事件允许的最大滚动距离（px）。
 *
 * 即使设备上报了上千像素的异常 delta，一次也只走不到一个列表项的距离，
 * 从根本上避免「一格到底」。约等于圆屏上 1~1.5 个 item。
 */
private const val ROTARY_MAX_STEP_PX = 64f

/**
 * 温和表冠滚动行为：包装 Wear 官方 behavior，对 delta 先缩放再限幅。
 *
 * 只用官方 [RotaryScrollableDefaults.behavior] 做真正的滚动与惯性，
 * 我们只改输入幅度，因此三星 / Pixel 等正常设备上的手感、触觉反馈、
 * fling 惯性全部保留，只是整体略慢一点。
 */
@Composable
fun rememberGentleRotaryBehavior(state: ScrollableState): RotaryScrollableBehavior {
    val base = RotaryScrollableDefaults.behavior(state)
    return remember(state, base) { GentleRotaryBehavior(base) }
}

/**
 * 把一次表冠事件的原始滚动量收敛成温和的一步。
 *
 * 单独抽成纯函数便于单元测试：无论设备上报多大的 delta（0.55 倍后仍超限），
 * 结果都不会超过 [ROTARY_MAX_STEP_PX]，从而保证「转一格最多走一个列表项」。
 */
internal fun scaleRotaryDelta(delta: Float): Float =
    (delta * ROTARY_SENSITIVITY).coerceIn(-ROTARY_MAX_STEP_PX, ROTARY_MAX_STEP_PX)

private class GentleRotaryBehavior(
    private val base: RotaryScrollableBehavior,
) : RotaryScrollableBehavior {

    override suspend fun CoroutineScope.performScroll(
        timestampMillis: Long,
        delta: Float,
        inputDeviceId: Int,
        orientation: Orientation,
    ) {
        val scaled = scaleRotaryDelta(delta)
        if (scaled == 0f) return
        with(base) {
            this@performScroll.performScroll(
                timestampMillis = timestampMillis,
                delta = scaled,
                inputDeviceId = inputDeviceId,
                orientation = orientation,
            )
        }
    }
}
