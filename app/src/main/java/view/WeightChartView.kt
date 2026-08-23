package com.example.ai_foodcoach.ui.view

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import com.example.ai_foodcoach.data.WeightEntry
import kotlin.math.max

class WeightChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private var entries: List<WeightEntry> = emptyList()

    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#35D07F")
        strokeWidth = 6f
        style = Paint.Style.STROKE
    }

    private val pointPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#35D07F")
        style = Paint.Style.FILL
    }

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#B9B9C9")
        textSize = 30f
    }

    fun setData(data: List<WeightEntry>) {
        entries = data
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        if (entries.isEmpty()) return

        val padding = 60f
        val chartWidth = width - padding * 2
        val chartHeight = height - padding * 2

        val minWeight = entries.minOf { it.weight } - 1f
        val maxWeight = entries.maxOf { it.weight } + 1f
        val range = max(1f, maxWeight - minWeight)

        val points = mutableListOf<Pair<Float, Float>>()

        entries.forEachIndexed { index, entry ->
            val x = padding + chartWidth * index / (entries.size - 1).toFloat()
            val ratio = (entry.weight - minWeight) / range
            val y = padding + chartHeight * (1 - ratio)
            points.add(x to y)
        }

        for (i in 0 until points.size - 1) {
            val p1 = points[i]
            val p2 = points[i + 1]
            canvas.drawLine(p1.first, p1.second, p2.first, p2.second, linePaint)
        }

        points.forEachIndexed { index, p ->
            canvas.drawCircle(p.first, p.second, 10f, pointPaint)
            canvas.drawText(entries[index].dateLabel, p.first - 30f, height - 10f, textPaint)
        }
    }
}