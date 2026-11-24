
package com.example.ai_foodcoach.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateInterpolator
import android.view.animation.AlphaAnimation
import android.view.animation.Animation
import android.view.animation.AnimationSet
import android.view.animation.DecelerateInterpolator
import android.view.animation.ScaleAnimation
import android.view.animation.TranslateAnimation
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.ViewFlipper
import com.example.ai_foodcoach.database.ChatDatabaseHelper
import com.google.android.material.card.MaterialCardView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

class HealthSwipeCards(
    private val context: Context,
    card: MaterialCardView,
    onWeightClick: () -> Unit,
    private val onHealthClick: () -> Unit
) {

    private val flipper = ViewFlipper(context)
    private val pages = mutableListOf<HealthPage>()

    private var currentIndex = 0

    companion object {
        private const val ANIMATION_DURATION = 320L
        private const val PAGE_COUNT = 4
    }

    init {
        val originalWeight = card.getChildAt(0)
            ?: error("找不到原本體重卡片")

        card.removeView(originalWeight)
        card.setOnClickListener(null)
        card.isClickable = false

        val swipeLayout = SwipeLayout(context) { direction ->
            switchPage(direction)
        }

        swipeLayout.addView(
            flipper,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )

        card.addView(
            swipeLayout,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )

        // 第一張：保留原本體重卡片
        val weightPage = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL

            addView(
                originalWeight,
                LinearLayout.LayoutParams(
                    -1,
                    -2
                )
            )

            addView(
                pageIndicator(0),
                LinearLayout.LayoutParams(
                    -1,
                    dp(38)
                )
            )
        }

        originalWeight.setOnClickListener {
            onWeightClick()
        }

        flipper.addView(weightPage)

        // 第二至四張：三高卡片
        listOf("血壓", "血糖", "血脂")
            .forEachIndexed { index, name ->

                val page = createPage(
                    index = index + 1,
                    name = name
                )

                pages.add(page)
                flipper.addView(page.root)
            }
    }

    // ============================================
    // 四張卡片切換
    // ============================================

    private fun switchPage(direction: Int) {

        val nextIndex = currentIndex + direction

        if (nextIndex !in 0 until PAGE_COUNT) {
            return
        }

        // 防止連續快速滑動造成動畫重疊
        if (flipper.inAnimation?.hasStarted() == true &&
            flipper.inAnimation?.hasEnded() == false
        ) {
            return
        }

        if (direction > 0) {
            // 往左滑：下一張由右進入
            flipper.inAnimation = createEnterAnimation(
                fromRight = true
            )

            flipper.outAnimation = createExitAnimation(
                toLeft = true
            )

        } else {
            // 往右滑：上一張由左進入
            flipper.inAnimation = createEnterAnimation(
                fromRight = false
            )

            flipper.outAnimation = createExitAnimation(
                toLeft = false
            )
        }

        currentIndex = nextIndex

        flipper.displayedChild = nextIndex

        if (nextIndex > 0) {
            refresh()
        }
    }

    // ============================================
    // 新卡片進入動畫
    // 平移 + 淡入 + 輕微放大
    // ============================================

    private fun createEnterAnimation(
        fromRight: Boolean
    ): Animation {

        val set = AnimationSet(true)

        val translate = TranslateAnimation(
            Animation.RELATIVE_TO_SELF,
            if (fromRight) 0.85f else -0.85f,
            Animation.RELATIVE_TO_SELF,
            0f,
            Animation.RELATIVE_TO_SELF,
            0f,
            Animation.RELATIVE_TO_SELF,
            0f
        )

        val fade = AlphaAnimation(
            0.45f,
            1f
        )

        val scale = ScaleAnimation(
            0.96f,
            1f,
            0.96f,
            1f,
            Animation.RELATIVE_TO_SELF,
            0.5f,
            Animation.RELATIVE_TO_SELF,
            0.5f
        )

        set.addAnimation(translate)
        set.addAnimation(fade)
        set.addAnimation(scale)

        set.duration = ANIMATION_DURATION
        set.interpolator = DecelerateInterpolator(1.6f)
        set.fillAfter = false

        return set
    }

    // ============================================
    // 舊卡片離開動畫
    // 平移 + 淡出 + 輕微縮小
    // ============================================

    private fun createExitAnimation(
        toLeft: Boolean
    ): Animation {

        val set = AnimationSet(true)

        val translate = TranslateAnimation(
            Animation.RELATIVE_TO_SELF,
            0f,
            Animation.RELATIVE_TO_SELF,
            if (toLeft) -0.65f else 0.65f,
            Animation.RELATIVE_TO_SELF,
            0f,
            Animation.RELATIVE_TO_SELF,
            0f
        )

        val fade = AlphaAnimation(
            1f,
            0.25f
        )

        val scale = ScaleAnimation(
            1f,
            0.97f,
            1f,
            0.97f,
            Animation.RELATIVE_TO_SELF,
            0.5f,
            Animation.RELATIVE_TO_SELF,
            0.5f
        )

        set.addAnimation(translate)
        set.addAnimation(fade)
        set.addAnimation(scale)

        set.duration = ANIMATION_DURATION
        set.interpolator = AccelerateInterpolator(1.1f)
        set.fillAfter = false

        return set
    }

    // ============================================
    // 讀取三高 SQLite 紀錄
    // ============================================

    fun refresh() {

        val current = currentIndex

        if (current == 0) return

        val page = pages[current - 1]

        val names = when (current) {
            1 -> listOf("收縮壓", "舒張壓")
            2 -> listOf("血糖")
            else -> listOf("LDL")
        }

        val colors = when (current) {
            1 -> listOf(
                Color.rgb(255, 107, 132),
                Color.rgb(255, 190, 104)
            )

            2 -> listOf(
                Color.rgb(255, 179, 78)
            )

            else -> listOf(
                Color.rgb(99, 173, 255)
            )
        }

        try {
            ChatDatabaseHelper(
                context.applicationContext
            ).use { helper ->

                val userId =
                    helper.getOrCreateLocalUserId()

                val sql = when (current) {

                    1 -> """
                        SELECT measured_at,
                               systolic_mmhg,
                               diastolic_mmhg
                        FROM blood_pressure_logs
                        WHERE user_id = ?
                          AND measured_at >= ?
                        ORDER BY measured_at ASC, bp_id ASC
                    """.trimIndent()

                    2 -> """
                        SELECT measured_at,
                               glucose_mg_dl
                        FROM blood_glucose_logs
                        WHERE user_id = ?
                          AND measured_at >= ?
                        ORDER BY measured_at ASC, glucose_id ASC
                    """.trimIndent()

                    else -> """
                        SELECT measured_at,
                               ldl_cholesterol_mg_dl
                        FROM blood_lipid_logs
                        WHERE user_id = ?
                          AND measured_at >= ?
                          AND ldl_cholesterol_mg_dl IS NOT NULL
                        ORDER BY measured_at ASC, lipid_id ASC
                    """.trimIndent()
                }

                val startTime =
                    System.currentTimeMillis() / 1000L -
                            page.days * 86400L

                val points = mutableListOf<PlotPoint>()

                helper.readableDatabase.rawQuery(
                    sql,
                    arrayOf(
                        userId.toString(),
                        startTime.toString()
                    )
                ).use { cursor ->

                    while (cursor.moveToNext()) {

                        val values =
                            (1 until cursor.columnCount).map { i ->

                                if (cursor.isNull(i)) {
                                    Double.NaN
                                } else {
                                    cursor.getDouble(i)
                                }
                            }

                        points.add(
                            PlotPoint(
                                cursor.getLong(0),
                                values
                            )
                        )
                    }
                }

                page.chart.setSeries(
                    points,
                    names,
                    colors
                )

                val last = points.lastOrNull()

                page.value.text = when {

                    last == null ->
                        "尚無測量紀錄"

                    current == 1 ->
                        "${last.values[0].toInt()}/${last.values[1].toInt()} mmHg"

                    current == 2 ->
                        String.format(
                            Locale.TAIWAN,
                            "%.1f mg/dL",
                            last.values[0]
                        )

                    else ->
                        String.format(
                            Locale.TAIWAN,
                            "LDL %.1f mg/dL",
                            last.values[0]
                        )
                }

                page.tip.text =
                    if (points.isEmpty()) {
                        "這段期間沒有資料，請先新增測量紀錄"
                    } else {
                        "共 ${points.size} 筆紀錄 · 點擊查看或新增"
                    }
            }

        } catch (e: Exception) {

            page.value.text = "無法讀取三高資料"

            page.tip.text =
                "請檢查三高資料庫：${e.message ?: "讀取失敗"}"

            page.chart.setSeries(
                emptyList(),
                names,
                colors
            )
        }
    }

    // ============================================
    // 建立三高卡片
    // ============================================

    private fun createPage(
        index: Int,
        name: String
    ): HealthPage {

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL

            setPadding(
                dp(16),
                dp(16),
                dp(16),
                dp(4)
            )
        }

        val header = TextView(context).apply {
            text = name
            textSize = 22f
            setTextColor(Color.WHITE)
            paint.isFakeBoldText = true

            setOnClickListener {
                onHealthClick()
            }
        }

        val value = TextView(context).apply {
            text = "尚無測量紀錄"
            textSize = 26f

            setTextColor(
                when (index) {
                    1 -> Color.rgb(255, 107, 132)
                    2 -> Color.rgb(255, 179, 78)
                    else -> Color.rgb(99, 173, 255)
                }
            )

            setPadding(0, dp(12), 0, dp(6))

            setOnClickListener {
                onHealthClick()
            }
        }

        val dayRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
        }

        val chart = HealthLineChart(context)

        val tip = TextView(context).apply {
            text = "點擊查看或新增測量紀錄"
            textSize = 12f
            setTextColor(Color.LTGRAY)

            setPadding(0, dp(4), 0, dp(4))

            setOnClickListener {
                onHealthClick()
            }
        }

        val page = HealthPage(
            root = root,
            value = value,
            tip = tip,
            chart = chart
        )

        root.addView(header)
        root.addView(value)

        val dayOptions = listOf(7, 30, 90)

        dayOptions.forEach { days ->

            val option = TextView(context).apply {
                text = "${days}天"
                textSize = 14f
                gravity = Gravity.CENTER

                setTextColor(
                    if (days == 7) Color.WHITE
                    else Color.LTGRAY
                )

                setPadding(
                    dp(8),
                    dp(12),
                    dp(8),
                    dp(12)
                )

                setOnClickListener {

                    page.days = days

                    for (i in 0 until dayRow.childCount) {

                        val item =
                            dayRow.getChildAt(i) as TextView

                        item.setTextColor(
                            if (i == dayOptions.indexOf(days)) {
                                Color.WHITE
                            } else {
                                Color.LTGRAY
                            }
                        )
                    }

                    refresh()
                }
            }

            dayRow.addView(
                option,
                LinearLayout.LayoutParams(
                    0,
                    -2,
                    1f
                )
            )
        }

        root.addView(dayRow)

        root.addView(
            chart,
            LinearLayout.LayoutParams(
                -1,
                dp(260)
            )
        )

        root.addView(tip)

        root.addView(
            pageIndicator(index),
            LinearLayout.LayoutParams(
                -1,
                dp(34)
            )
        )

        return page
    }

    private fun pageIndicator(index: Int): TextView {

        val indicators = listOf(
            "● ○ ○ ○",
            "○ ● ○ ○",
            "○ ○ ● ○",
            "○ ○ ○ ●"
        )

        return TextView(context).apply {
            text = "${indicators[index]}    ${index + 1}/4"
            gravity = Gravity.CENTER
            textSize = 14f
            setTextColor(Color.LTGRAY)
        }
    }

    private fun dp(value: Int): Int {
        return (
                value *
                        context.resources.displayMetrics.density
                ).toInt()
    }

    private data class HealthPage(
        val root: LinearLayout,
        val value: TextView,
        val tip: TextView,
        val chart: HealthLineChart,
        var days: Int = 7
    )

    private data class PlotPoint(
        val timeSeconds: Long,
        val values: List<Double>
    )

    // ============================================
    // 偵測水平滑動
    // ============================================

    private class SwipeLayout(
        context: Context,
        private val onSwipe: (Int) -> Unit
    ) : FrameLayout(context) {

        private var startX = 0f
        private var startY = 0f
        private var swiping = false

        private val touchSlop =
            14f * resources.displayMetrics.density

        private val threshold =
            45f * resources.displayMetrics.density

        override fun onInterceptTouchEvent(
            event: MotionEvent
        ): Boolean {

            when (event.actionMasked) {

                MotionEvent.ACTION_DOWN -> {
                    startX = event.x
                    startY = event.y
                    swiping = false
                }

                MotionEvent.ACTION_MOVE -> {

                    val dx = event.x - startX
                    val dy = event.y - startY

                    if (
                        abs(dx) > touchSlop &&
                        abs(dx) > abs(dy) * 1.3f
                    ) {
                        swiping = true

                        parent?.requestDisallowInterceptTouchEvent(
                            true
                        )

                        return true
                    }
                }
            }

            return super.onInterceptTouchEvent(event)
        }

        override fun onTouchEvent(
            event: MotionEvent
        ): Boolean {

            when (event.actionMasked) {

                MotionEvent.ACTION_DOWN -> {
                    startX = event.x
                    startY = event.y
                    return true
                }

                MotionEvent.ACTION_MOVE -> {
                    return true
                }

                MotionEvent.ACTION_UP -> {

                    if (swiping) {

                        val dx = event.x - startX

                        if (abs(dx) > threshold) {

                            onSwipe(
                                if (dx < 0) 1 else -1
                            )
                        }

                        swiping = false
                        return true
                    }
                }

                MotionEvent.ACTION_CANCEL -> {
                    swiping = false
                    return true
                }
            }

            return super.onTouchEvent(event)
        }
    }

    // ============================================
    // 自訂三高折線圖
    // ============================================

    private class HealthLineChart(
        context: Context
    ) : View(context) {

        private var points: List<PlotPoint> =
            emptyList()

        private var labels: List<String> =
            emptyList()

        private var colors: List<Int> =
            emptyList()

        private val paint =
            Paint(Paint.ANTI_ALIAS_FLAG)

        private val dateFormat =
            SimpleDateFormat(
                "MM/dd",
                Locale.TAIWAN
            )

        fun setSeries(
            data: List<PlotPoint>,
            names: List<String>,
            lineColors: List<Int>
        ) {
            points = data
            labels = names
            colors = lineColors
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)

            val density =
                resources.displayMetrics.density

            val left = 40f * density
            val right = width - 12f * density
            val top = 30f * density
            val bottom = height - 35f * density

            if (right <= left || bottom <= top) {
                return
            }

            // 水平參考線
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1f * density
            paint.color = Color.rgb(65, 69, 83)

            for (i in 0..3) {
                val y =
                    top + i * (bottom - top) / 3f

                canvas.drawLine(
                    left,
                    y,
                    right,
                    y,
                    paint
                )
            }

            val values =
                points.flatMap { it.values }
                    .filter { it.isFinite() }

            if (values.isEmpty()) {

                paint.style = Paint.Style.FILL
                paint.color = Color.LTGRAY
                paint.textSize =
                    14f *
                            resources.displayMetrics.scaledDensity

                canvas.drawText(
                    "尚無圖表資料",
                    left + 10f,
                    (top + bottom) / 2f,
                    paint
                )

                return
            }

            val minValue = values.minOrNull()!!
            val maxValue = values.maxOrNull()!!

            val spread =
                (maxValue - minValue).coerceAtLeast(10.0)

            val low = minValue - spread * 0.15
            val high = maxValue + spread * 0.15

            val firstTime =
                points.first().timeSeconds

            val lastTime =
                points.last().timeSeconds

            fun getX(time: Long): Float {

                if (firstTime == lastTime) {
                    return (left + right) / 2f
                }

                return left +
                        (time - firstTime).toFloat() /
                        (lastTime - firstTime).toFloat() *
                        (right - left)
            }

            fun getY(value: Double): Float {

                return bottom -
                        ((value - low) / (high - low)).toFloat() *
                        (bottom - top)
            }

            paint.style = Paint.Style.FILL
            paint.color = Color.LTGRAY
            paint.textSize =
                11f *
                        resources.displayMetrics.scaledDensity

            canvas.drawText(
                maxValue.toInt().toString(),
                2f,
                top + 8f,
                paint
            )

            canvas.drawText(
                minValue.toInt().toString(),
                2f,
                bottom,
                paint
            )

            val startDate =
                dateFormat.format(
                    Date(firstTime * 1000L)
                )

            val endDate =
                dateFormat.format(
                    Date(lastTime * 1000L)
                )

            canvas.drawText(
                startDate,
                left,
                height - 8f,
                paint
            )

            canvas.drawText(
                endDate,
                right - paint.measureText(endDate),
                height - 8f,
                paint
            )

            // 多條折線
            for (series in labels.indices) {

                val path = Path()
                var started = false

                for (point in points) {

                    val value =
                        point.values.getOrNull(series)
                            ?: continue

                    if (!value.isFinite()) continue

                    val x = getX(point.timeSeconds)
                    val y = getY(value)

                    if (!started) {
                        path.moveTo(x, y)
                        started = true
                    } else {
                        path.lineTo(x, y)
                    }
                }

                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 2.5f * density
                paint.color =
                    colors.getOrElse(series) {
                        Color.WHITE
                    }

                canvas.drawPath(path, paint)

                paint.style = Paint.Style.FILL

                for (point in points) {

                    val value =
                        point.values.getOrNull(series)
                            ?: continue

                    if (value.isFinite()) {
                        canvas.drawCircle(
                            getX(point.timeSeconds),
                            getY(value),
                            3f * density,
                            paint
                        )
                    }
                }

                paint.textSize =
                    12f *
                            resources.displayMetrics.scaledDensity

                canvas.drawText(
                    labels[series],
                    left + series * 85f * density,
                    18f * density,
                    paint
                )
            }
        }
    }
}
