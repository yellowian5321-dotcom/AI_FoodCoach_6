
package com.example.ai_foodcoach.ui

import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.example.ai_foodcoach.R
import com.example.ai_foodcoach.data.UserPrefs
import com.example.ai_foodcoach.databinding.FragmentSettingsBinding
import com.example.ai_foodcoach.health.HealthOnboardingDialog
import com.example.ai_foodcoach.health.HealthRepository

class SettingsFragment : Fragment() {

    private var _binding: FragmentSettingsBinding? = null
    private val binding get() = _binding!!

    private lateinit var prefs: UserPrefs
    private lateinit var healthRepository: HealthRepository

    private var healthStatusText: TextView? = null

    private val cardColor = Color.rgb(28, 32, 48)
    private val borderColor = Color.rgb(48, 53, 75)
    private val inputColor = Color.rgb(18, 22, 34)

    private val white = Color.WHITE
    private val muted = Color.rgb(166, 176, 195)
    private val lightPurple = Color.rgb(196, 181, 253)

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {

        _binding = FragmentSettingsBinding.inflate(
            inflater,
            container,
            false
        )

        prefs = UserPrefs(requireContext())

        healthRepository = HealthRepository(
            requireContext().applicationContext
        )

        return binding.root
    }

    override fun onViewCreated(
        view: View,
        savedInstanceState: Bundle?
    ) {
        super.onViewCreated(view, savedInstanceState)

        setupOriginalSettings()
        setupHealthManagement()
        setupHealthResultListener()
        refreshHealthStatus()
    }

    // ========================================
    // 原本個人設定
    // ========================================

    private fun setupOriginalSettings() {

        val genderOptions = listOf(
            "男", "女", "其他"
        )

        val adapter = object : ArrayAdapter<String>(
            requireContext(),
            android.R.layout.simple_spinner_item,
            genderOptions
        ) {

            override fun getView(
                position: Int,
                convertView: View?,
                parent: ViewGroup
            ): View {

                return TextView(requireContext()).apply {
                    text = getItem(position).orEmpty()
                    textSize = 16f
                    setTextColor(Color.WHITE)

                    setPadding(
                        dp(14),
                        dp(12),
                        dp(14),
                        dp(12)
                    )
                }
            }
        }

        adapter.setDropDownViewResource(
            android.R.layout.simple_spinner_dropdown_item
        )

        binding.spinnerGender.adapter = adapter

        // 載入個人資料
        binding.etName.setText(
            prefs.getUserName()
        )

        binding.etAge.setText(
            prefs.getUserAge().toString()
        )

        binding.etHeight.setText(
            prefs.getUserHeight().toString()
        )

        binding.etWeight.setText(
            prefs.getUserWeight().toString()
        )

        binding.etGoal.setText(
            prefs.getGoalKcal().toString()
        )

        binding.swTips.isChecked =
            prefs.getShowTips()

        val genderIndex = genderOptions.indexOf(
            prefs.getUserGender()
        )

        binding.spinnerGender.setSelection(
            if (genderIndex >= 0) genderIndex else 0
        )

        // 儲存設定
        binding.btnSave.setOnClickListener {

            val name = binding.etName.text
                .toString()
                .trim()
                .ifBlank { "使用者" }

            val age = binding.etAge.text
                .toString()
                .toIntOrNull()

            val height = binding.etHeight.text
                .toString()
                .toIntOrNull()

            val weight = binding.etWeight.text
                .toString()
                .toFloatOrNull()

            val goalKcal = binding.etGoal.text
                .toString()
                .toIntOrNull()

            if (age == null || age !in 1..120) {
                showToast("請輸入正確的年齡")
                return@setOnClickListener
            }

            if (height == null || height !in 50..250) {
                showToast("請輸入正確的身高")
                return@setOnClickListener
            }

            if (
                weight == null ||
                !weight.isFinite() ||
                weight <= 0f ||
                weight > 500f
            ) {
                showToast("請輸入正確的體重")
                return@setOnClickListener
            }

            if (
                goalKcal == null ||
                goalKcal <= 0
            ) {
                showToast("請輸入正確的熱量目標")
                return@setOnClickListener
            }

            prefs.saveSettings(
                name = name,
                age = age,
                height = height,
                weight = weight,
                gender = binding.spinnerGender
                    .selectedItem.toString(),
                goalKcal = goalKcal,
                showTips = binding.swTips.isChecked
            )

            showToast("個人設定已儲存")
        }

        // 返回首頁
        binding.btnBack.setOnClickListener {

            val popped = parentFragmentManager
                .popBackStackImmediate()

            if (!popped) {
                parentFragmentManager
                    .beginTransaction()
                    .replace(
                        R.id.fragmentContainer,
                        HomeFragment()
                    )
                    .commit()
            }
        }
    }

    // ========================================
    // 健康管理卡片
    // ========================================

    private fun setupHealthManagement() {

        val scrollView = binding.root as ScrollView

        val rootContainer =
            scrollView.getChildAt(0) as LinearLayout

        val healthCard = LinearLayout(
            requireContext()
        ).apply {

            orientation = LinearLayout.VERTICAL

            setPadding(
                dp(18),
                dp(20),
                dp(18),
                dp(20)
            )

            background = roundedBackground(
                cardColor,
                20,
                borderColor
            )
        }

        healthCard.addView(
            makeText(
                "健康管理",
                21f,
                white,
                true
            )
        )

        healthCard.addView(
            makeText(
                "管理三高疾病設定與健康測量紀錄",
                13f,
                muted
            ),
            layoutMargin(top = 6)
        )

        // 健康狀況顯示
        val statusCard = LinearLayout(
            requireContext()
        ).apply {

            orientation = LinearLayout.VERTICAL

            setPadding(
                dp(14),
                dp(14),
                dp(14),
                dp(14)
            )

            background = roundedBackground(
                inputColor,
                14
            )
        }

        statusCard.addView(
            makeText(
                "目前健康狀況",
                13f,
                lightPurple,
                true
            )
        )

        healthStatusText = makeText(
            "正在讀取健康資料...",
            16f,
            white,
            true
        ).apply {
            setPadding(0, dp(8), 0, 0)
        }

        statusCard.addView(healthStatusText)

        healthCard.addView(
            statusCard,
            layoutMargin(top = 18)
        )

        // 修改三高疾病設定
        val editHealthButton = createButton(
            "修改三高疾病設定"
        ) {

            if (
                !parentFragmentManager.isStateSaved &&
                parentFragmentManager.findFragmentByTag(
                    HealthOnboardingDialog.TAG
                ) == null
            ) {
                HealthOnboardingDialog().show(
                    parentFragmentManager,
                    HealthOnboardingDialog.TAG
                )
            }
        }

        healthCard.addView(
            editHealthButton,
            LinearLayout.LayoutParams(
                -1,
                dp(52)
            ).apply {
                topMargin = dp(18)
            }
        )

        // 進入三高健康紀錄
        val threeHighsButton = createButton(
            "三高健康紀錄（血壓／血糖／血脂）"
        ) {

            if (!parentFragmentManager.isStateSaved) {
                parentFragmentManager
                    .beginTransaction()
                    .replace(
                        R.id.fragmentContainer,
                        ThreeHighsFragment()
                    )
                    .addToBackStack("three_highs")
                    .commit()
            }
        }

        healthCard.addView(
            threeHighsButton,
            LinearLayout.LayoutParams(
                -1,
                dp(52)
            ).apply {
                topMargin = dp(12)
            }
        )

        healthCard.addView(
            makeText(
                "健康紀錄僅供自我追蹤，AI 建議不能取代醫師診斷。",
                12f,
                muted
            ),
            layoutMargin(top = 16)
        )

        // 放在儲存設定按鈕前面
        val saveIndex = rootContainer.indexOfChild(
            binding.btnSave
        )

        val insertIndex =
            if (saveIndex >= 0) {
                saveIndex
            } else {
                rootContainer.childCount
            }

        rootContainer.addView(
            healthCard,
            insertIndex,
            layoutMargin(top = 24)
        )
    }

    // ========================================
    // 健康問卷完成後重新整理
    // ========================================

    private fun setupHealthResultListener() {

        parentFragmentManager.setFragmentResultListener(
            HealthOnboardingDialog.RESULT_KEY,
            viewLifecycleOwner
        ) { _, result ->

            if (result.getBoolean("saved", false)) {
                refreshHealthStatus()
            }
        }
    }

    private fun refreshHealthStatus() {

        if (
            !::healthRepository.isInitialized ||
            _binding == null
        ) {
            return
        }

        try {

            val profile =
                healthRepository.getHealthProfile()

            val status = when {

                !profile.completed ->
                    "尚未填寫健康狀況"

                profile.uncertain ->
                    "健康狀況：不確定"

                profile.conditions.isEmpty() ->
                    "健康狀況：以上皆無"

                else ->
                    "健康狀況：" +
                            healthRepository.getConditionNames()
            }

            healthStatusText?.text = status

        } catch (e: Exception) {

            healthStatusText?.text =
                "無法讀取健康設定"
        }
    }

    // ========================================
    // 紫色漸層圓角按鈕
    // ========================================

    private fun createButton(
        label: String,
        action: () -> Unit
    ): Button {

        return Button(requireContext()).apply {

            text = label
            isAllCaps = false
            textSize = 15f

            setTextColor(white)

            // 清除預設背景染色
            backgroundTintList = null

            // 使用自訂紫色漸層圓角
            background = ContextCompat.getDrawable(
                requireContext(),
                R.drawable.bg_button_purple
            )?.mutate()

            minHeight = dp(52)

            setPadding(
                dp(12),
                dp(8),
                dp(12),
                dp(8)
            )

            elevation = dp(2).toFloat()

            setOnClickListener {
                action()
            }
        }
    }

    // ========================================
    // 文字元件
    // ========================================

    private fun makeText(
        value: String,
        sizeSp: Float,
        color: Int,
        bold: Boolean = false
    ): TextView {

        return TextView(requireContext()).apply {

            text = value
            textSize = sizeSp

            setTextColor(color)

            if (bold) {
                setTypeface(null, Typeface.BOLD)
            }
        }
    }

    // ========================================
    // 圓角背景
    // ========================================

    private fun roundedBackground(
        backgroundColor: Int,
        radiusDp: Int,
        strokeColor: Int? = null
    ): GradientDrawable {

        return GradientDrawable().apply {

            setColor(backgroundColor)

            // 避免與參數名稱發生衝突
            setCornerRadius(
                dp(radiusDp).toFloat()
            )

            if (strokeColor != null) {
                setStroke(
                    dp(1),
                    strokeColor
                )
            }
        }
    }

    private fun layoutMargin(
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

    private fun showToast(message: String) {

        if (!isAdded) return

        Toast.makeText(
            requireContext(),
            message,
            Toast.LENGTH_SHORT
        ).show()
    }

    override fun onResume() {
        super.onResume()

        if (_binding != null) {
            refreshHealthStatus()
        }
    }

    override fun onDestroyView() {

        healthStatusText = null
        _binding = null

        super.onDestroyView()
    }

    override fun onDestroy() {

        if (::healthRepository.isInitialized) {
            healthRepository.close()
        }

        super.onDestroy()
    }
}
