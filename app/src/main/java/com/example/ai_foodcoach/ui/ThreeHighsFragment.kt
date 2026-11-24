
package com.example.ai_foodcoach.ui

import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import com.example.ai_foodcoach.R
import com.example.ai_foodcoach.health.ThreeHighsRepository

class ThreeHighsFragment : Fragment() {

    private lateinit var repository: ThreeHighsRepository
    private lateinit var container: LinearLayout

    // ========================================
    // 顏色設定
    // ========================================

    private val bg = Color.rgb(12, 14, 24)
    private val cardBg = Color.rgb(28, 32, 46)
    private val inputBg = Color.rgb(18, 22, 34)

    private val white = Color.WHITE
    private val muted = Color.rgb(166, 176, 195)

    private val pink = Color.rgb(255, 135, 158)
    private val yellow = Color.rgb(255, 191, 95)
    private val blue = Color.rgb(130, 180, 255)

    override fun onCreateView(
        inflater: LayoutInflater,
        parent: ViewGroup?,
        state: Bundle?
    ): View {

        repository = ThreeHighsRepository(
            requireContext().applicationContext
        )

        val scroll = ScrollView(requireContext()).apply {
            setBackgroundColor(bg)
            isFillViewport = true
            clipToPadding = false
        }

        container = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL

            setPadding(
                dp(18),
                dp(24),
                dp(18),
                dp(36)
            )
        }

        scroll.addView(container)

        return scroll
    }

    override fun onViewCreated(
        view: View,
        savedInstanceState: Bundle?
    ) {
        super.onViewCreated(view, savedInstanceState)
        renderScreen()
    }

    // ========================================
    // 建立三高健康追蹤畫面
    // ========================================

    private fun renderScreen() {

        container.removeAllViews()

        val heading = horizontal().apply {
            gravity = Gravity.CENTER_VERTICAL
        }

        val textGroup = vertical().apply {

            addView(
                text(
                    "三高健康追蹤",
                    25f,
                    white,
                    true
                )
            )

            addView(
                text(
                    "記錄每一次測量，掌握健康變化",
                    13f,
                    muted
                ).apply {
                    setPadding(0, dp(7), 0, 0)
                }
            )
        }

        heading.addView(
            textGroup,
            LinearLayout.LayoutParams(
                0,
                -2,
                1f
            )
        )

        val heartIcon = text(
            "♥",
            29f,
            pink,
            true
        ).apply {
            gravity = Gravity.CENTER
            background = rounded(
                Color.rgb(52, 35, 58),
                18
            )
        }

        heading.addView(
            heartIcon,
            LinearLayout.LayoutParams(
                dp(56),
                dp(56)
            )
        )

        container.addView(heading)

        container.addView(
            text(
                "健康紀錄僅供個人追蹤，不能取代醫師診斷或治療。",
                12f,
                muted
            ),
            margin(top = 16, bottom = 14)
        )

        // 最新數值總覽
        buildOverview()

        // 返回設定
        addButton(
            parent = container,
            title = "← 返回設定",
            secondary = true
        ) {
            parentFragmentManager.popBackStack()
        }

        // 三高紀錄
        buildPressureCard()
        buildGlucoseCard()
        buildLipidCard()

        // 歷史紀錄
        buildHistoryCard()
    }

    // ========================================
    // 頂部三高健康數值總覽
    // ========================================

    private fun buildOverview() {

        val card = makeCard()

        card.addView(
            text(
                "最新健康數據",
                17f,
                white,
                true
            )
        )

        card.addView(
            text(
                "以下數值來自已儲存的測量紀錄",
                12f,
                muted
            ),
            margin(top = 5, bottom = 14)
        )

        val grid = horizontal()

        fun metric(
            title: String,
            value: String,
            color: Int,
            unit: String
        ): LinearLayout {

            return vertical().apply {

                gravity = Gravity.CENTER_VERTICAL

                setPadding(
                    dp(9),
                    dp(12),
                    dp(6),
                    dp(12)
                )

                background = rounded(
                    inputBg,
                    13
                )

                addView(
                    text(
                        title,
                        12f,
                        color,
                        true
                    )
                )

                addView(
                    text(
                        value,
                        15f,
                        white,
                        true
                    ).apply {
                        setPadding(
                            0,
                            dp(7),
                            0,
                            0
                        )
                        maxLines = 2
                    }
                )

                addView(
                    text(
                        unit,
                        10f,
                        muted
                    ).apply {
                        setPadding(
                            0,
                            dp(4),
                            0,
                            0
                        )
                    }
                )
            }
        }

        fun latestValue(type: String): String {

            return try {

                val record = when (type) {

                    "pressure" ->
                        repository.latestPressure()

                    "glucose" ->
                        repository.latestGlucose()

                    else ->
                        repository.latestLipids()
                }

                when (type) {

                    "pressure" ->
                        record?.value
                            ?.substringBefore(" mmHg")
                            ?: "尚無資料"

                    "glucose" ->
                        record?.value
                            ?.substringBefore(" mg/dL")
                            ?: "尚無資料"

                    else -> {

                        val raw = record?.value.orEmpty()

                        Regex("LDL\\s+([\\d.]+)")
                            .find(raw)
                            ?.groupValues
                            ?.getOrNull(1)
                            ?: "尚無資料"
                    }
                }

            } catch (e: Exception) {
                "讀取失敗"
            }
        }

        val metrics = listOf(
            listOf(
                "血壓",
                latestValue("pressure"),
                "mmHg"
            ),
            listOf(
                "血糖",
                latestValue("glucose"),
                "mg/dL"
            ),
            listOf(
                "LDL",
                latestValue("lipids"),
                "mg/dL"
            )
        )

        val colors = listOf(
            pink,
            yellow,
            blue
        )

        metrics.forEachIndexed { index, item ->

            grid.addView(
                metric(
                    item[0],
                    item[1],
                    colors[index],
                    item[2]
                ),
                LinearLayout.LayoutParams(
                    0,
                    -2,
                    1f
                ).apply {
                    if (index > 0) {
                        leftMargin = dp(8)
                    }
                }
            )
        }

        card.addView(grid)

        container.addView(
            card,
            margin(top = 12, bottom = 12)
        )
    }

    // ========================================
    // 血壓紀錄卡片
    // ========================================

    private fun buildPressureCard() {

        val card = makeCard()

        cardHeader(
            card,
            "♥",
            "血壓紀錄",
            "收縮壓、舒張壓與心跳",
            pink
        )

        val systolic = field(
            card,
            "收縮壓 (mmHg)",
            "例如 120",
            false
        )

        val diastolic = field(
            card,
            "舒張壓 (mmHg)",
            "例如 80",
            false
        )

        val pulse = field(
            card,
            "心跳 (選填)",
            "例如 72",
            false
        )

        addButton(card, "儲存血壓紀錄") {

            val s = systolic.text
                .toString()
                .toIntOrNull()

            val d = diastolic.text
                .toString()
                .toIntOrNull()

            val pulseText = pulse.text
                .toString()
                .trim()

            val p = if (pulseText.isBlank()) {
                null
            } else {
                pulseText.toIntOrNull()
            }

            if (s == null || d == null) {
                toast("請輸入正確的血壓數值")
                return@addButton
            }

            if (
                pulseText.isNotBlank() &&
                p == null
            ) {
                toast("心跳格式不正確")
                return@addButton
            }

            if (
                s !in 40..300 ||
                d !in 20..200 ||
                s <= d
            ) {
                toast("請確認收縮壓與舒張壓數值")
                return@addButton
            }

            if (p != null && p !in 20..250) {
                toast("請確認心跳數值")
                return@addButton
            }

            try {

                repository.saveBloodPressure(
                    s,
                    d,
                    p
                )

                toast("血壓儲存成功")

                renderScreen()

            } catch (e: Exception) {

                toast("儲存失敗：${e.message}")
            }
        }

        latestCard(
            card,
            "pressure",
            pink
        )

        container.addView(
            card,
            margin(top = 8, bottom = 10)
        )
    }

    // ========================================
    // 血糖紀錄卡片
    // ========================================

    private fun buildGlucoseCard() {

        val card = makeCard()

        cardHeader(
            card,
            "◆",
            "血糖紀錄",
            "記錄血糖值及測量情境",
            yellow
        )

        val glucose = field(
            card,
            "血糖 (mg/dL)",
            "例如 105",
            true
        )

        card.addView(
            text(
                "測量情境",
                13f,
                muted
            ),
            margin(top = 14, bottom = 6)
        )

        // 已修正：深色背景＋白色文字
        val types = listOf(
            "空腹",
            "飯前",
            "飯後",
            "睡前",
            "隨機測量",
            "未註明"
        )

        val codes = listOf(
            "fasting",
            "pre_meal",
            "post_meal",
            "bedtime",
            "random",
            "unspecified"
        )

        val typeSpinner = spinner(types)

        card.addView(typeSpinner)

        val afterMeal = field(
            card,
            "飯後幾分鐘 (選填)",
            "例如 120",
            false
        )

        addButton(card, "儲存血糖紀錄") {

            val value = glucose.text
                .toString()
                .toDoubleOrNull()

            if (
                value == null ||
                !value.isFinite() ||
                value <= 0.0 ||
                value >= 1500.0
            ) {
                toast("請輸入正確的血糖值")
                return@addButton
            }

            val index = typeSpinner
                .selectedItemPosition

            val minutesText = afterMeal.text
                .toString()
                .trim()

            val minutes = if (minutesText.isBlank()) {
                null
            } else {
                minutesText.toIntOrNull()
            }

            if (
                minutesText.isNotBlank() &&
                minutes == null
            ) {
                toast("飯後時間格式不正確")
                return@addButton
            }

            if (
                minutes != null &&
                minutes !in 0..480
            ) {
                toast("飯後時間請輸入 0～480 分鐘")
                return@addButton
            }

            try {

                repository.saveBloodGlucose(
                    value,
                    codes[index],
                    if (codes[index] == "post_meal") {
                        minutes
                    } else {
                        null
                    }
                )

                toast("血糖儲存成功")

                renderScreen()

            } catch (e: Exception) {

                toast("儲存失敗：${e.message}")
            }
        }

        latestCard(
            card,
            "glucose",
            yellow
        )

        container.addView(
            card,
            margin(top = 8, bottom = 10)
        )
    }

    // ========================================
    // 血脂紀錄卡片
    // ========================================

    private fun buildLipidCard() {

        val card = makeCard()

        cardHeader(
            card,
            "●",
            "血脂紀錄",
            "依照實際抽血檢驗報告填寫",
            blue
        )

        card.addView(
            text(
                "四項指標至少填寫一項，沒有數值的欄位可以留白。",
                12f,
                muted
            ),
            margin(top = 8, bottom = 8)
        )

        val total = field(
            card,
            "總膽固醇 TC (mg/dL)",
            "例如 180",
            true
        )

        val tg = field(
            card,
            "三酸甘油酯 TG (mg/dL)",
            "例如 120",
            true
        )

        val ldl = field(
            card,
            "低密度膽固醇 LDL (mg/dL)",
            "例如 90",
            true
        )

        val hdl = field(
            card,
            "高密度膽固醇 HDL (mg/dL)",
            "例如 55",
            true
        )

        card.addView(
            text(
                "抽血狀態",
                13f,
                muted
            ),
            margin(top = 14, bottom = 6)
        )

        // 已修正：深色背景＋白色文字
        val fasting = spinner(
            listOf(
                "空腹",
                "非空腹",
                "不確定"
            )
        )

        card.addView(fasting)

        addButton(card, "儲存血脂紀錄") {

            val fields = listOf(
                total,
                tg,
                ldl,
                hdl
            )

            if (
                fields.any {
                    it.text.isNotBlank() &&
                            it.text.toString()
                                .toDoubleOrNull() == null
                }
            ) {
                toast("請輸入正確的血脂數值")
                return@addButton
            }

            fun number(input: EditText): Double? {
                return input.text.toString()
                    .takeIf { it.isNotBlank() }
                    ?.toDoubleOrNull()
            }

            val values = fields.map {
                number(it)
            }

            if (values.all { it == null }) {
                toast("血脂至少要填寫一項")
                return@addButton
            }

            if (
                values.any {
                    it != null && (
                            !it.isFinite() ||
                                    it < 0.0
                            )
                }
            ) {
                toast("血脂數值不可為負數")
                return@addButton
            }

            val status = when (
                fasting.selectedItemPosition
            ) {
                0 -> "fasting"
                1 -> "non_fasting"
                else -> "unknown"
            }

            try {

                repository.saveBloodLipids(
                    number(total),
                    number(tg),
                    number(ldl),
                    number(hdl),
                    status
                )

                toast("血脂儲存成功")

                renderScreen()

            } catch (e: Exception) {

                toast("儲存失敗：${e.message}")
            }
        }

        latestCard(
            card,
            "lipids",
            blue
        )

        container.addView(
            card,
            margin(top = 8, bottom = 10)
        )
    }

    // ========================================
    // 歷史紀錄
    // ========================================

    private fun buildHistoryCard() {

        val card = makeCard()

        card.addView(
            text(
                "歷史測量紀錄",
                19f,
                white,
                true
            )
        )

        card.addView(
            text(
                "查看最近儲存的血壓、血糖與血脂數據",
                12f,
                muted
            ),
            margin(top = 5, bottom = 12)
        )

        addButton(
            card,
            "查看血壓歷史",
            secondary = true
        ) {
            showHistory(
                "pressure",
                "血壓歷史"
            )
        }

        addButton(
            card,
            "查看血糖歷史",
            secondary = true
        ) {
            showHistory(
                "glucose",
                "血糖歷史"
            )
        }

        addButton(
            card,
            "查看血脂歷史",
            secondary = true
        ) {
            showHistory(
                "lipids",
                "血脂歷史"
            )
        }

        container.addView(
            card,
            margin(top = 8)
        )
    }

    // ========================================
    // 最新紀錄顯示
    // ========================================

    private fun latestCard(
        parent: LinearLayout,
        type: String,
        accent: Int
    ) {

        val record = try {

            when (type) {
                "pressure" ->
                    repository.latestPressure()

                "glucose" ->
                    repository.latestGlucose()

                else ->
                    repository.latestLipids()
            }

        } catch (e: Exception) {
            null
        }

        val area = vertical().apply {

            setPadding(
                dp(14),
                dp(14),
                dp(14),
                dp(14)
            )

            background = rounded(
                inputBg,
                14
            )
        }

        area.addView(
            text(
                "最新紀錄",
                12f,
                accent,
                true
            )
        )

        area.addView(
            text(
                record?.value ?: "尚無測量紀錄",
                17f,
                white,
                true
            ).apply {
                setPadding(
                    0,
                    dp(8),
                    0,
                    dp(5)
                )
            }
        )

        if (record != null) {

            area.addView(
                text(
                    repository.formatTime(
                        record.time
                    ),
                    12f,
                    muted
                )
            )
        }

        parent.addView(
            area,
            margin(top = 15)
        )
    }

    // ========================================
    // 查看歷史紀錄
    // ========================================

    private fun showHistory(
        type: String,
        title: String
    ) {

        try {

            val records = repository.getHistory(
                type,
                20
            )

            val message = if (records.isEmpty()) {

                "目前沒有紀錄"

            } else {

                records.joinToString("\n\n") {
                    "${repository.formatTime(it.time)}\n${it.value}"
                }
            }

            AlertDialog.Builder(
                requireContext()
            )
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton("關閉", null)
                .show()

        } catch (e: Exception) {

            toast("讀取失敗：${e.message}")
        }
    }

    // ========================================
    // 共用卡片
    // ========================================

    private fun makeCard(): LinearLayout {

        return vertical().apply {

            setPadding(
                dp(17),
                dp(18),
                dp(17),
                dp(18)
            )

            background = rounded(
                cardBg,
                21
            )
        }
    }

    private fun cardHeader(
        parent: LinearLayout,
        symbol: String,
        title: String,
        subtitle: String,
        accent: Int
    ) {

        val row = horizontal().apply {
            gravity = Gravity.CENTER_VERTICAL
        }

        val icon = text(
            symbol,
            22f,
            accent,
            true
        ).apply {

            gravity = Gravity.CENTER

            background = rounded(
                inputBg,
                13
            )
        }

        row.addView(
            icon,
            LinearLayout.LayoutParams(
                dp(48),
                dp(48)
            )
        )

        val labels = vertical().apply {

            setPadding(
                dp(12),
                0,
                0,
                0
            )

            addView(
                text(
                    title,
                    19f,
                    white,
                    true
                )
            )

            addView(
                text(
                    subtitle,
                    12f,
                    muted
                ).apply {
                    setPadding(
                        0,
                        dp(5),
                        0,
                        0
                    )
                }
            )
        }

        row.addView(labels)

        parent.addView(
            row,
            margin(bottom = 12)
        )
    }

    // ========================================
    // 共用輸入框
    // ========================================

    private fun field(
        parent: LinearLayout,
        label: String,
        hint: String,
        decimal: Boolean
    ): EditText {

        parent.addView(
            text(
                label,
                13f,
                muted
            ),
            margin(top = 13, bottom = 7)
        )

        val input = EditText(
            requireContext()
        ).apply {

            this.hint = hint

            textSize = 16f

            setSingleLine(true)

            setTextColor(white)

            setHintTextColor(
                Color.rgb(112, 122, 143)
            )

            background = rounded(
                inputBg,
                12
            )

            setPadding(
                dp(15),
                0,
                dp(15),
                0
            )

            inputType = if (decimal) {

                InputType.TYPE_CLASS_NUMBER or
                        InputType.TYPE_NUMBER_FLAG_DECIMAL

            } else {

                InputType.TYPE_CLASS_NUMBER
            }
        }

        parent.addView(
            input,
            LinearLayout.LayoutParams(
                -1,
                dp(54)
            )
        )

        return input
    }

    // ========================================
    // 修正版深色下拉選單
    //
    // 同時套用在：
    // 1. 血糖測量情境
    // 2. 血脂空腹狀態
    // ========================================

    private fun spinner(
        options: List<String>
    ): Spinner {

        val spinner = Spinner(
            requireContext()
        ).apply {

            background = rounded(
                inputBg,
                12
            )

            setPadding(
                dp(12),
                0,
                dp(8),
                0
            )

            setPopupBackgroundResource(
                R.drawable.bg_spinner_popup_dark
            )

            dropDownVerticalOffset = dp(4)
        }

        val adapter = ArrayAdapter(
            requireContext(),
            R.layout.spinner_item_selected_dark,
            options
        )

        adapter.setDropDownViewResource(
            R.layout.spinner_item_dropdown_dark
        )

        spinner.adapter = adapter

        spinner.layoutParams =
            LinearLayout.LayoutParams(
                -1,
                dp(54)
            )

        return spinner
    }

    // ========================================
    // 共用圓角按鈕
    // ========================================

    private fun addButton(
        parent: LinearLayout,
        title: String,
        secondary: Boolean = false,
        action: () -> Unit
    ) {

        val buttonBackground = if (secondary) {

            rounded(
                Color.rgb(44, 49, 70),
                13
            )

        } else {

            GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(
                    Color.rgb(117, 81, 222),
                    Color.rgb(91, 66, 195)
                )
            ).apply {
                cornerRadius = dp(13).toFloat()
            }
        }

        val button = text(
            title,
            15f,
            white,
            true
        ).apply {

            gravity = Gravity.CENTER
            isClickable = true
            isFocusable = true

            background = RippleDrawable(
                ColorStateList.valueOf(
                    Color.argb(
                        55,
                        255,
                        255,
                        255
                    )
                ),
                buttonBackground,
                null
            )

            setOnClickListener {
                action()
            }
        }

        parent.addView(
            button,
            LinearLayout.LayoutParams(
                -1,
                dp(50)
            ).apply {
                topMargin = dp(12)
            }
        )
    }

    // ========================================
    // 文字元件
    // ========================================

    private fun text(
        value: String,
        size: Float,
        color: Int,
        bold: Boolean = false
    ): TextView {

        return TextView(
            requireContext()
        ).apply {

            text = value
            textSize = size

            setTextColor(color)

            if (bold) {
                setTypeface(
                    null,
                    Typeface.BOLD
                )
            }
        }
    }

    // ========================================
    // 共用圓角背景
    // ========================================

    private fun rounded(
        color: Int,
        radiusDp: Int
    ): GradientDrawable {

        return GradientDrawable().apply {
            setColor(color)
            setCornerRadius(
                dp(radiusDp).toFloat()
            )
        }
    }

    private fun vertical(): LinearLayout {

        return LinearLayout(
            requireContext()
        ).apply {
            orientation = LinearLayout.VERTICAL
        }
    }

    private fun horizontal(): LinearLayout {

        return LinearLayout(
            requireContext()
        ).apply {
            orientation = LinearLayout.HORIZONTAL
        }
    }

    private fun margin(
        top: Int = 0,
        bottom: Int = 0
    ): LinearLayout.LayoutParams {

        return LinearLayout.LayoutParams(
            -1,
            -2
        ).apply {
            topMargin = dp(top)
            bottomMargin = dp(bottom)
        }
    }

    private fun dp(value: Int): Int {

        return (
                value *
                        resources.displayMetrics.density
                ).toInt()
    }

    private fun toast(message: String) {

        if (!isAdded) return

        Toast.makeText(
            requireContext(),
            message,
            Toast.LENGTH_LONG
        ).show()
    }

    override fun onDestroyView() {

        if (::repository.isInitialized) {
            repository.close()
        }

        super.onDestroyView()
    }
}
