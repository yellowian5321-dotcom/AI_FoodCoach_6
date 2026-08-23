package com.example.ai_foodcoach

import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class PermissionsRationaleActivity :
    AppCompatActivity() {

    override fun onCreate(
        savedInstanceState: Bundle?
    ) {
        super.onCreate(savedInstanceState)

        val scrollView = ScrollView(this).apply {
            setBackgroundColor(
                Color.parseColor("#0F1016")
            )
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL

            val padding = dpToPx(24)

            setPadding(
                padding,
                padding,
                padding,
                padding
            )
        }

        val title = TextView(this).apply {
            text = "健康資料使用說明"
            textSize = 26f
            setTextColor(Color.WHITE)
        }

        val description = TextView(this).apply {
            text = """
                AI FoodCoach 在取得你的允許後，會從 Health Connect 讀取以下健康資料：
                
                1. 今日步數
                2. 今日活動消耗熱量
                3. 今日運動時間
                
                這些資料會顯示在 AI FoodCoach 首頁，並與飲食紀錄結合，協助計算每日活動狀況及提供健康建議。
                
                AI FoodCoach 不會在未取得權限的情況下讀取健康資料，也不會出售你的健康資料。
                
                你可以隨時前往手機的 Health Connect 設定，取消 AI FoodCoach 的健康資料權限。
            """.trimIndent()

            textSize = 17f

            setTextColor(
                Color.parseColor("#D0D0DF")
            )

            setPadding(
                0,
                dpToPx(24),
                0,
                dpToPx(24)
            )
        }

        val closeButton = Button(this).apply {
            text = "我知道了"

            setOnClickListener {
                finish()
            }
        }

        container.addView(title)
        container.addView(description)
        container.addView(closeButton)

        scrollView.addView(container)

        setContentView(scrollView)
    }

    private fun dpToPx(dp: Int): Int {
        return (
                dp * resources.displayMetrics.density
                ).toInt()
    }
}