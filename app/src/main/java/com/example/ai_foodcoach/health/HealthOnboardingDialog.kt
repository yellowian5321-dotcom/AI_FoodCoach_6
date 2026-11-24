
package com.example.ai_foodcoach.health

import android.app.Dialog
import android.os.Bundle
import android.view.View
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.DialogFragment

class HealthOnboardingDialog : DialogFragment() {

    private lateinit var repository: HealthRepository

    private lateinit var hypertensionCheck: CheckBox
    private lateinit var diabetesCheck: CheckBox
    private lateinit var lipidCheck: CheckBox

    private lateinit var noneRadio: RadioButton
    private lateinit var unsureRadio: RadioButton

    override fun onCreateDialog(
        savedInstanceState: Bundle?
    ): Dialog {

        repository = HealthRepository(requireContext())

        val context = requireContext()

        val profile = repository.getHealthProfile()

        // 最外層垂直排列
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL

            val padding = dp(22)

            setPadding(
                padding,
                dp(10),
                padding,
                dp(12)
            )
        }

        // AI 開場說明
        val introduction = TextView(context).apply {
            text = """
                你好！我是你的 AI 健康教練。

                為了提供更適合你的飲食和運動建議，
                我想先了解你的健康狀況。

                請問你目前有以下疾病嗎？

                可以複選。
            """.trimIndent()

            textSize = 16f

            setPadding(
                0,
                0,
                0,
                dp(16)
            )
        }

        container.addView(introduction)

        // 三高選項
        hypertensionCheck = CheckBox(context).apply {
            text = "高血壓"
            textSize = 16f

            isChecked = profile.conditions.contains(
                HealthCondition.HYPERTENSION
            )
        }

        diabetesCheck = CheckBox(context).apply {
            text = "高血糖／糖尿病"
            textSize = 16f

            isChecked = profile.conditions.contains(
                HealthCondition.DIABETES
            )
        }

        lipidCheck = CheckBox(context).apply {
            text = "高血脂"
            textSize = 16f

            isChecked = profile.conditions.contains(
                HealthCondition.HYPERLIPIDEMIA
            )
        }

        container.addView(hypertensionCheck)
        container.addView(diabetesCheck)
        container.addView(lipidCheck)

        // 分隔說明
        val separator = TextView(context).apply {
            text = "如果沒有上述疾病，也可以選擇："
            textSize = 14f

            setPadding(
                0,
                dp(14),
                0,
                dp(6)
            )
        }

        container.addView(separator)

        // 以上皆無
        noneRadio = RadioButton(context).apply {
            text = "以上皆無"
            textSize = 16f

            isChecked =
                profile.completed &&
                        !profile.uncertain &&
                        profile.conditions.isEmpty()
        }

        // 不確定
        unsureRadio = RadioButton(context).apply {
            text = "不確定"
            textSize = 16f

            isChecked = profile.uncertain
        }

        container.addView(noneRadio)
        container.addView(unsureRadio)

        // 三高選項與「以上皆無」「不確定」互斥
        val healthChecks = listOf(
            hypertensionCheck,
            diabetesCheck,
            lipidCheck
        )

        healthChecks.forEach { checkBox ->
            checkBox.setOnCheckedChangeListener { _, checked ->
                if (checked) {
                    noneRadio.isChecked = false
                    unsureRadio.isChecked = false
                }
            }
        }

        noneRadio.setOnCheckedChangeListener { _, checked ->
            if (checked) {
                unsureRadio.isChecked = false

                healthChecks.forEach {
                    it.isChecked = false
                }
            }
        }

        unsureRadio.setOnCheckedChangeListener { _, checked ->
            if (checked) {
                noneRadio.isChecked = false

                healthChecks.forEach {
                    it.isChecked = false
                }
            }
        }

        // 隱私與健康提醒
        val privacyText = TextView(context).apply {
            text = """
                提醒：
                這些資料只用來協助 AI 調整健康建議。

                請依照自己已知的健康狀況填寫，
                不確定時可以選擇「不確定」。

                AI 建議不能取代醫師診斷。
                你可以之後再修改健康設定。
            """.trimIndent()

            textSize = 12f

            setPadding(
                0,
                dp(18),
                0,
                0
            )
        }

        container.addView(privacyText)

        // 建立對話框
        val dialog = AlertDialog.Builder(context)
            .setTitle("AI 健康狀況詢問")
            .setView(container)
            .setPositiveButton("儲存並繼續", null)
            .setNegativeButton("稍後再填寫") { _, _ ->
                dismiss()
            }
            .create()

        // 避免使用者沒有選擇就儲存
        dialog.setOnShowListener {
            val saveButton = dialog.getButton(
                AlertDialog.BUTTON_POSITIVE
            )

            saveButton.setOnClickListener {

                val selectedConditions =
                    mutableSetOf<HealthCondition>()

                if (hypertensionCheck.isChecked) {
                    selectedConditions.add(
                        HealthCondition.HYPERTENSION
                    )
                }

                if (diabetesCheck.isChecked) {
                    selectedConditions.add(
                        HealthCondition.DIABETES
                    )
                }

                if (lipidCheck.isChecked) {
                    selectedConditions.add(
                        HealthCondition.HYPERLIPIDEMIA
                    )
                }

                // 至少選擇一個選項
                if (
                    selectedConditions.isEmpty() &&
                    !noneRadio.isChecked &&
                    !unsureRadio.isChecked
                ) {
                    Toast.makeText(
                        context,
                        "請先選擇健康狀況",
                        Toast.LENGTH_SHORT
                    ).show()

                    return@setOnClickListener
                }

                try {
                    repository.saveHealthProfile(
                        selectedConditions = selectedConditions,
                        uncertain = unsureRadio.isChecked
                    )

                    Toast.makeText(
                        context,
                        "健康狀況已儲存",
                        Toast.LENGTH_SHORT
                    ).show()

                    parentFragmentManager.setFragmentResult(
                        RESULT_KEY,
                        Bundle().apply {
                            putBoolean("saved", true)
                        }
                    )

                    dismiss()

                } catch (e: Exception) {
                    Toast.makeText(
                        context,
                        "儲存失敗：${e.localizedMessage}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }

        return dialog
    }

    private fun dp(value: Int): Int {
        return (
                value * resources.displayMetrics.density
                ).toInt()
    }

    override fun onDestroy() {
        if (::repository.isInitialized) {
            repository.close()
        }

        super.onDestroy()
    }

    companion object {
        const val TAG = "HealthOnboardingDialog"
        const val RESULT_KEY = "health_onboarding_result"
    }
}
