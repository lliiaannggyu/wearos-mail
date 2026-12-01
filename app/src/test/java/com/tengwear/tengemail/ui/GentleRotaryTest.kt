package com.tengwear.tengemail.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 表冠输入收敛：OPPO Watch 等设备会把一格表冠上报成很大的滚动像素，
 * 这里锁定「缩放 + 单次限幅」的边界行为。
 */
class GentleRotaryTest {

    @Test
    fun `normal small delta is scaled down`() {
        // 100px * 0.55 = 55px
        assertEquals(55f, scaleRotaryDelta(100f), 0.001f)
        assertEquals(-55f, scaleRotaryDelta(-100f), 0.001f)
    }

    @Test
    fun `huge delta is clamped to one step`() {
        // 正常设备不会出现，但 OPPO 这类设备会；必须压到 64px 以内
        assertEquals(64f, scaleRotaryDelta(2000f), 0.001f)
        assertEquals(-64f, scaleRotaryDelta(-2000f), 0.001f)
        assertEquals(64f, scaleRotaryDelta(1_000_000f), 0.001f)
    }

    @Test
    fun `zero delta stays zero`() {
        assertEquals(0f, scaleRotaryDelta(0f), 0.001f)
    }

    @Test
    fun `output never exceeds the step limit`() {
        val samples = listOf(-5000f, -500f, -64f, -1f, 0f, 1f, 64f, 500f, 5000f)
        samples.forEach { d ->
            val out = scaleRotaryDelta(d)
            assert(out <= 64f && out >= -64f) { "delta=$d -> $out 超出限幅" }
        }
    }
}
