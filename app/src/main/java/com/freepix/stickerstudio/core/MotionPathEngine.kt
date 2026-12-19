package com.freepix.stickerstudio.core

import kotlin.math.hypot

data class MotionPoint(val x: Float, val y: Float) {
    init {
        require(x.isFinite() && y.isFinite())
    }
}

object MotionPathEngine {
    fun normalize(points: List<MotionPoint>, maxPoints: Int = 100): List<MotionPoint> {
        require(maxPoints >= 2)
        if (points.isEmpty()) return emptyList()
        val sampled = if (points.size <= maxPoints) points else {
            val step = (points.size - 1).toDouble() / (maxPoints - 1)
            (0 until maxPoints).map { points[(it * step).toInt()] }
        }
        return sampled.map { MotionPoint(it.x.coerceIn(0f, 1f), it.y.coerceIn(0f, 1f)) }
            .fold(mutableListOf()) { acc, point ->
                if (acc.isEmpty() || distance(acc.last(), point) > 0.002f) acc.add(point)
                acc
            }
    }

    fun sample(points: List<MotionPoint>, progress: Float): MotionPoint {
        require(points.isNotEmpty())
        if (points.size == 1) return points.first()
        val path = normalize(points)
        if (path.size == 1) return path.first()
        val p = progress.coerceIn(0f, 1f)
        val lengths = path.zipWithNext { a, b -> distance(a, b) }
        val total = lengths.sum().coerceAtLeast(0.0001f)
        var remaining = total * p
        for (index in lengths.indices) {
            val length = lengths[index]
            if (remaining <= length || index == lengths.lastIndex) {
                val t = if (length <= 0f) 0f else (remaining / length).coerceIn(0f, 1f)
                val eased = t * t * (3f - 2f * t)
                val a = path[index]
                val b = path[index + 1]
                return MotionPoint(a.x + (b.x - a.x) * eased, a.y + (b.y - a.y) * eased)
            }
            remaining -= length
        }
        return path.last()
    }

    fun angleDegrees(points: List<MotionPoint>, progress: Float): Float {
        if (points.size < 2) return 0f
        val p = progress.coerceIn(0f, 1f)
        val delta = 0.01f
        val a = sample(points, (p - delta).coerceAtLeast(0f))
        val b = sample(points, (p + delta).coerceAtMost(1f))
        return Math.toDegrees(kotlin.math.atan2((b.y - a.y).toDouble(), (b.x - a.x).toDouble())).toFloat()
    }

    private fun distance(a: MotionPoint, b: MotionPoint): Float =
        hypot((b.x - a.x).toDouble(), (b.y - a.y).toDouble()).toFloat()
}
