
package com.example.ai_foodcoach.ui

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import androidx.fragment.app.Fragment
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.lifecycleScope
import com.example.ai_foodcoach.R
import com.example.ai_foodcoach.data.UserPrefs
import com.example.ai_foodcoach.database.WorkoutDatabaseHelper
import com.example.ai_foodcoach.databinding.FragmentHomeBinding
import com.example.ai_foodcoach.health.HealthConnectManager
import com.google.android.material.card.MaterialCardView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

class HomeFragment : Fragment() {

    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!

    private lateinit var prefs: UserPrefs
    private lateinit var workoutDatabase: WorkoutDatabaseHelper
    private lateinit var healthConnectManager: HealthConnectManager
    private var healthConnectClient: HealthConnectClient? = null
    private lateinit var permissionLauncher: ActivityResultLauncher<Set<String>>

    private var permissionRequestedThisSession = false
    private var midnightRefreshJob: Job? = null

    // 新增：首頁四張健康圖表滑動卡片
    private var healthSwipeCards: HealthSwipeCards? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        permissionLauncher = registerForActivityResult(
            PermissionController.createRequestPermissionResultContract()
        ) { grantedPermissions ->
            if (grantedPermissions.containsAll(healthConnectManager.permissions)) {
                showToast("健康資料權限已允許")
                syncHealthData()
            } else {
                showToast("未允許完整健康資料權限")
                refreshHomeUi()
                loadTodayWorkoutSummary()
            }
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentHomeBinding.inflate(
            inflater,
            container,
            false
        )

        prefs = UserPrefs(requireContext())

        workoutDatabase = WorkoutDatabaseHelper(
            requireContext().applicationContext
        )

        healthConnectManager = HealthConnectManager(
            requireContext()
        )

        healthConnectClient = healthConnectManager.createClient()

        return binding.root
    }

    override fun onViewCreated(
        view: View,
        savedInstanceState: Bundle?
    ) {
        super.onViewCreated(view, savedInstanceState)

        binding.nutrientScrollView.isNestedScrollingEnabled = true

        prefs.saveFakeWeightHistoryIfEmpty()

        setupButtons()

        // 新增：初始化首頁四張可左右滑動的健康卡片
        setupHealthSwipeCards()

        setupWorkoutCardNavigation()
        refreshHomeUi()
        loadTodayWorkoutSummary()
        checkHealthConnectAndSync()
    }

    // ============================================
    // 原本首頁按鈕
    // ============================================

    private fun setupButtons() {

        binding.btnPhotoAnalyze.setOnClickListener {
            parentFragmentManager.beginTransaction()
                .replace(
                    R.id.fragmentContainer,
                    CameraFragment()
                )
                .addToBackStack(null)
                .commit()
        }

        binding.btnCoach.setOnClickListener {
            parentFragmentManager.beginTransaction()
                .replace(
                    R.id.fragmentContainer,
                    CoachFragment()
                )
                .addToBackStack(null)
                .commit()
        }

        binding.btnHistory.setOnClickListener {
            parentFragmentManager.beginTransaction()
                .replace(
                    R.id.fragmentContainer,
                    HistoryFragment()
                )
                .addToBackStack(null)
                .commit()
        }

        binding.cardWeight.setOnClickListener {
            openWeightPage()
        }
    }

    // ============================================
    // 新增：四張健康圖表滑動功能
    // ============================================

    private fun setupHealthSwipeCards() {

        healthSwipeCards = HealthSwipeCards(
            context = requireContext(),
            card = binding.cardWeight,

            onWeightClick = {
                openWeightPage()
            },

            onHealthClick = {
                openThreeHighsPage()
            }
        )
    }

    private fun openWeightPage() {

        parentFragmentManager.beginTransaction()
            .replace(
                R.id.fragmentContainer,
                AddWeightFragment()
            )
            .addToBackStack(null)
            .commit()
    }

    private fun openThreeHighsPage() {

        parentFragmentManager.beginTransaction()
            .replace(
                R.id.fragmentContainer,
                ThreeHighsFragment()
            )
            .addToBackStack(null)
            .commit()
    }

    // ============================================
    // 原本運動卡片跳轉
    // ============================================

    private fun setupWorkoutCardNavigation() {

        val openWorkoutHistory = View.OnClickListener {

            parentFragmentManager.beginTransaction()
                .replace(
                    R.id.fragmentContainer,
                    WorkoutHistoryFragment()
                )
                .addToBackStack(null)
                .commit()
        }

        binding.txtExerciseKcal.setOnClickListener(
            openWorkoutHistory
        )

        binding.txtExerciseTime.setOnClickListener(
            openWorkoutHistory
        )

        findNearestMaterialCard(
            binding.txtExerciseKcal
        )?.apply {
            isClickable = true
            isFocusable = true
            setOnClickListener(openWorkoutHistory)
        }
    }

    private fun findNearestMaterialCard(
        startView: View
    ): MaterialCardView? {

        var currentParent = startView.parent

        while (currentParent is View) {

            if (currentParent is MaterialCardView) {
                return currentParent
            }

            currentParent = currentParent.parent
        }

        return null
    }

    // ============================================
    // Health Connect
    // ============================================

    private fun checkHealthConnectAndSync() {

        when (healthConnectManager.getAvailabilityStatus()) {

            HealthConnectClient.SDK_AVAILABLE -> {

                healthConnectClient =
                    healthConnectManager.createClient()

                checkPermissionAndRead()
            }

            HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> {

                showToast("請先安裝或更新 Health Connect")
                openHealthConnectStore()
                refreshHomeUi()
                loadTodayWorkoutSummary()
            }

            HealthConnectClient.SDK_UNAVAILABLE -> {

                showToast("這台手機無法使用 Health Connect")
                refreshHomeUi()
                loadTodayWorkoutSummary()
            }
        }
    }

    private fun checkPermissionAndRead() {

        val client = healthConnectClient ?: return

        viewLifecycleOwner.lifecycleScope.launch {

            try {

                val hasPermissions =
                    healthConnectManager.hasAllPermissions(
                        client
                    )

                if (hasPermissions) {

                    syncHealthData()

                } else if (!permissionRequestedThisSession) {

                    permissionRequestedThisSession = true

                    permissionLauncher.launch(
                        healthConnectManager.permissions
                    )

                } else {

                    refreshHomeUi()
                    loadTodayWorkoutSummary()
                }

            } catch (e: Exception) {

                e.printStackTrace()

                showToast("檢查健康資料權限失敗")
                refreshHomeUi()
                loadTodayWorkoutSummary()
            }
        }
    }

    private fun syncHealthData() {

        val client = healthConnectClient ?: return

        viewLifecycleOwner.lifecycleScope.launch {

            try {

                val hasPermissions =
                    healthConnectManager.hasAllPermissions(
                        client
                    )

                if (!hasPermissions) {

                    if (!permissionRequestedThisSession) {

                        permissionRequestedThisSession = true

                        permissionLauncher.launch(
                            healthConnectManager.permissions
                        )
                    }

                    return@launch
                }

                val healthData =
                    healthConnectManager.readTodayHealthData(
                        client
                    )

                prefs.saveHealthData(
                    steps = healthData.steps,
                    exerciseKcal = healthData.activeCalories,
                    exerciseMinutes = healthData.exerciseMinutes,
                    currentWeight = prefs.getCurrentWeightCard(),
                    targetWeight = prefs.getTargetWeightValue()
                )

                refreshHomeUi()
                loadTodayWorkoutSummary()

            } catch (e: SecurityException) {

                e.printStackTrace()

                showToast("沒有健康資料存取權限")
                refreshHomeUi()
                loadTodayWorkoutSummary()

            } catch (e: Exception) {

                e.printStackTrace()

                showToast(
                    "健康資料同步失敗：${e.message}"
                )

                refreshHomeUi()
                loadTodayWorkoutSummary()
            }
        }
    }

    override fun onResume() {
        super.onResume()

        refreshHomeUi()
        loadTodayWorkoutSummary()
        startMidnightRefreshTimer()
    }

    override fun onPause() {

        midnightRefreshJob?.cancel()
        midnightRefreshJob = null

        super.onPause()
    }

    // ============================================
    // 每日運動紀錄
    // ============================================

    private fun loadTodayWorkoutSummary() {

        if (_binding == null) return

        viewLifecycleOwner.lifecycleScope.launch {

            val summary = withContext(Dispatchers.IO) {

                val (dayStart, nextDayStart) =
                    getTodayRangeMillis()

                val todayRecords =
                    workoutDatabase.getAll().filter { record ->

                        record.startTimeMillis >= dayStart &&
                                record.startTimeMillis < nextDayStart
                    }

                TodayWorkoutSummary(
                    caloriesKcal = todayRecords.sumOf {
                        it.caloriesKcal ?: 0.0
                    }.roundToInt(),

                    durationMinutes = todayRecords.sumOf {
                        it.durationMinutes
                    }
                )
            }

            if (_binding == null) return@launch

            binding.txtExerciseKcal.text =
                "${summary.caloriesKcal} 卡"

            binding.txtExerciseTime.text =
                formatMinutesToHourText(
                    summary.durationMinutes
                )
        }
    }

    private fun getTodayRangeMillis(): Pair<Long, Long> {

        val dayStart = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        val nextDayStart =
            (dayStart.clone() as Calendar).apply {
                add(Calendar.DAY_OF_MONTH, 1)
            }

        return dayStart.timeInMillis to
                nextDayStart.timeInMillis
    }

    private fun startMidnightRefreshTimer() {

        midnightRefreshJob?.cancel()

        midnightRefreshJob =
            viewLifecycleOwner.lifecycleScope.launch {

                while (true) {

                    val nextDayStart =
                        getTodayRangeMillis().second

                    val waitMillis =
                        (
                                nextDayStart -
                                        System.currentTimeMillis() +
                                        500L
                                ).coerceAtLeast(1_000L)

                    delay(waitMillis)

                    refreshHomeUi()
                    loadTodayWorkoutSummary()
                }
            }
    }

    // ============================================
    // 更新首頁資料
    // ============================================

    private fun refreshHomeUi() {

        if (_binding == null) return

        val currentKcal =
            prefs.getTodayTotalKcal()

        val kcalGoal =
            prefs.getGoalKcal()

        val userName =
            prefs.getUserName()

        val showTips =
            prefs.getShowTips()

        val steps =
            prefs.getSteps()

        val currentWeight =
            prefs.getCurrentWeightCard()

        val weightHistory =
            prefs.getWeightHistory()

        val todayNutrition =
            prefs.getTodayNutritionTotals()

        binding.txtHello.text =
            "歡迎使用，$userName"

        binding.txtKcal.text =
            String.format(
                Locale.TAIWAN,
                "%,d",
                currentKcal
            )

        binding.txtCalorieGoal.text =
            "目標 ${
                String.format(
                    Locale.TAIWAN,
                    "%,d",
                    kcalGoal
                )
            } kcal"

        val percent = if (kcalGoal <= 0) {
            0f
        } else {
            (
                    currentKcal.toFloat() /
                            kcalGoal.toFloat()
                    ) * 100f
        }

        val clampedPercent =
            percent.coerceIn(0f, 100f)

        binding.circleProgress.progress =
            clampedPercent.roundToInt()

        binding.txtPercent.text =
            "${clampedPercent.roundToInt()}%"

        binding.txtProteinValue.text =
            "${formatNutritionGrams(todayNutrition.proteinG)} g"

        binding.txtCarbsValue.text =
            "${formatNutritionGrams(todayNutrition.carbsG)} g"

        binding.txtFatValue.text =
            "${formatNutritionGrams(todayNutrition.fatG)} g"

        binding.txtFiberValue.text =
            "${formatNutritionGrams(todayNutrition.fiberG)} g"

        binding.txtSodiumValue.text =
            "${formatNutritionMilligrams(todayNutrition.sodiumMg)} mg"

        binding.txtPotassiumValue.text =
            "${formatNutritionMilligrams(todayNutrition.potassiumMg)} mg"

        val safeKcalGoal =
            kcalGoal.coerceAtLeast(1).toDouble()

        val proteinReferenceG =
            safeKcalGoal * 0.20 / 4.0

        val carbsReferenceG =
            safeKcalGoal * 0.50 / 4.0

        val fatReferenceG =
            safeKcalGoal * 0.30 / 9.0

        binding.progressProtein.progress =
            calculateNutrientProgress(
                todayNutrition.proteinG,
                proteinReferenceG
            )

        binding.progressCarbs.progress =
            calculateNutrientProgress(
                todayNutrition.carbsG,
                carbsReferenceG
            )

        binding.progressFat.progress =
            calculateNutrientProgress(
                todayNutrition.fatG,
                fatReferenceG
            )

        binding.progressFiber.progress =
            calculateNutrientProgress(
                todayNutrition.fiberG,
                25.0
            )

        binding.progressSodium.progress =
            calculateNutrientProgress(
                todayNutrition.sodiumMg,
                2000.0
            )

        binding.progressPotassium.progress =
            calculateNutrientProgress(
                todayNutrition.potassiumMg,
                3500.0
            )

        binding.txtTips.visibility =
            if (showTips) {
                View.VISIBLE
            } else {
                View.GONE
            }

        binding.txtStepsValue.text =
            "$steps 步"

        binding.txtStepsHint.text =
            if (steps > 0) {
                "今日步數紀錄"
            } else {
                "尚未同步步數"
            }

        // 原本體重卡片資料
        binding.txtCurrentWeight.text =
            String.format(
                Locale.TAIWAN,
                "%.1f kg",
                currentWeight
            )

        binding.weightChartView.setData(
            weightHistory
        )

        // 新增：同步更新目前顯示的三高圖表
        healthSwipeCards?.refresh()
    }

    // ============================================
    // 營養素格式
    // ============================================

    private fun formatNutritionGrams(
        value: Double
    ): String {

        val roundedToOneDecimal =
            (
                    value.coerceAtLeast(0.0) *
                            10.0
                    ).roundToInt() / 10.0

        val nearestInteger =
            roundedToOneDecimal.roundToInt()

        return if (
            abs(
                roundedToOneDecimal -
                        nearestInteger
            ) < 0.001
        ) {
            nearestInteger.toString()

        } else {
            String.format(
                Locale.TAIWAN,
                "%.1f",
                roundedToOneDecimal
            )
        }
    }

    private fun calculateNutrientProgress(
        consumed: Double,
        reference: Double
    ): Int {

        if (reference <= 0.0) {
            return 0
        }

        return (
                consumed.coerceAtLeast(0.0) /
                        reference * 100.0
                ).roundToInt().coerceIn(0, 100)
    }

    private fun formatNutritionMilligrams(
        value: Double
    ): String {

        return String.format(
            Locale.TAIWAN,
            "%,d",
            value.coerceAtLeast(0.0).roundToInt()
        )
    }

    private fun formatMinutesToHourText(
        minutes: Int
    ): String {

        val hours = minutes / 60
        val remainMinutes = minutes % 60

        return String.format(
            "%d:%02d 小時",
            hours,
            remainMinutes
        )
    }

    private fun openHealthConnectStore() {

        val packageName =
            HealthConnectManager.HEALTH_CONNECT_PACKAGE_NAME

        val marketUri =
            Uri.parse(
                "market://details?id=$packageName"
            )

        val marketIntent =
            Intent(
                Intent.ACTION_VIEW,
                marketUri
            ).apply {
                setPackage("com.android.vending")
            }

        try {
            startActivity(marketIntent)

        } catch (e: Exception) {
            showToast(
                "無法開啟 Health Connect 安裝頁面"
            )
        }
    }

    private fun showToast(message: String) {

        if (!isAdded) return

        Toast.makeText(
            requireContext(),
            message,
            Toast.LENGTH_SHORT
        ).show()
    }

    override fun onDestroyView() {

        midnightRefreshJob?.cancel()
        midnightRefreshJob = null

        healthSwipeCards = null

        super.onDestroyView()

        _binding = null
    }

    private data class TodayWorkoutSummary(
        val caloriesKcal: Int,
        val durationMinutes: Int
    )
}
