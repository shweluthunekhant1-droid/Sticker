package com.freepix.stickerstudio.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MotionPathEngineTest {
    @Test
    fun samplesBothEndsAndMiddleOfStraightPath() {
        val path = listOf(MotionPoint(0f, 0.5f), MotionPoint(1f, 0.5f))
        assertEquals(MotionPoint(0f, 0.5f), MotionPathEngine.sample(path, 0f))
        assertEquals(MotionPoint(0.5f, 0.5f), MotionPathEngine.sample(path, 0.5f))
        assertEquals(MotionPoint(1f, 0.5f), MotionPathEngine.sample(path, 1f))
    }

    @Test
    fun normalizesCoordinatesAndLimitsPointCount() {
        val points = (0..200).map { MotionPoint(it / 100f, -0.2f) }
        val result = MotionPathEngine.normalize(points, 20)
        assertEquals(20, result.size)
        assertTrue(result.all { it.x in 0f..1f && it.y == 0f })
    }

    @Test
    fun angleFollowsDirection() {
        val angle = MotionPathEngine.angleDegrees(
            listOf(MotionPoint(0f, 0f), MotionPoint(1f, 0f)), 0.5f
        )
        assertEquals(0f, angle, 0.01f)
    }
}
