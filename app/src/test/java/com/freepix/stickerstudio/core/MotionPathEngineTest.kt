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
    fun clampsProgressOutsideThePathRange() {
        val path = listOf(MotionPoint(0.2f, 0.3f), MotionPoint(0.8f, 0.7f))
        assertEquals(MotionPoint(0.2f, 0.3f), MotionPathEngine.sample(path, -1f))
        assertEquals(MotionPoint(0.8f, 0.7f), MotionPathEngine.sample(path, 2f))
    }

    @Test
    fun removesNearDuplicatePointsAndClampsCoordinates() {
        val path = MotionPathEngine.normalize(
            listOf(
                MotionPoint(-0.5f, 0.5f),
                MotionPoint(-0.5f, 0.5f),
                MotionPoint(1.5f, 0.5f)
            )
        )
        assertEquals(2, path.size)
        assertEquals(MotionPoint(0f, 0.5f), path.first())
        assertEquals(MotionPoint(1f, 0.5f), path.last())
    }

    @Test
    fun verticalPathAngleIsNinetyDegrees() {
        val angle = MotionPathEngine.angleDegrees(
            listOf(MotionPoint(0.5f, 0f), MotionPoint(0.5f, 1f)), 0.5f
        )
        assertEquals(90f, angle, 0.1f)
    }

    @Test
    fun angleFollowsDirection() {
        val angle = MotionPathEngine.angleDegrees(
            listOf(MotionPoint(0f, 0f), MotionPoint(1f, 0f)), 0.5f
        )
        assertEquals(0f, angle, 0.01f)
    }
}
