package com.example.ai_foodcoach.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.Spinner
import android.widget.Toast
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.ai_foodcoach.R
import com.example.ai_foodcoach.data.UserPrefs
import com.example.ai_foodcoach.data.WorkoutRecord
import com.example.ai_foodcoach.database.WorkoutDatabaseHelper
import com.example.ai_foodcoach.databinding.FragmentAddWorkoutBinding
import com.example.ai_foodcoach.fitness.WorkoutCalorieEstimator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

class AddWorkoutFragment : Fragment() {

    private var _binding:
            FragmentAddWorkoutBinding? = null

    private val binding
        get() = _binding!!

    private lateinit var database:
            WorkoutDatabaseHelper

    private lateinit var prefs:
            UserPrefs

    private var workoutId: Long = 0L

    private var editingRecord:
            WorkoutRecord? = null

    private var autoEstimateCalories =
        true

    private var isUpdatingCalorieField =
        false

    private var isLoadingRecord =
        false

    private var selectedStartTimeMillis: Long =
        System.currentTimeMillis()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding =
            FragmentAddWorkoutBinding.inflate(
                inflater,
                container,
                false
            )

        database =
            WorkoutDatabaseHelper(
                requireContext()
                    .applicationContext
            )

        prefs =
            UserPrefs(
                requireContext()
                    .applicationContext
            )

        workoutId =
            arguments?.getLong(
                ARG_WORKOUT_ID
            ) ?: 0L

        return binding.root
    }

    override fun onViewCreated(
        view: View,
        savedInstanceState: Bundle?
    ) {
        super.onViewCreated(
            view,
            savedInstanceState
        )

        setupSpinners()
        setupCalorieEstimation()
        setupDateAndTimeButtons()
        setupActionButtons()

        val calendar =
            Calendar.getInstance().apply {
                set(
                    Calendar.SECOND,
                    0
                )

                set(
                    Calendar.MILLISECOND,
                    0
                )
            }

        selectedStartTimeMillis =
            calendar.timeInMillis

        refreshDateTimeText()

        if (workoutId > 0L) {
            isLoadingRecord = true

            binding.txtPageTitle.text =
                "編輯運動紀錄"

            binding.btnSave.text =
                "儲存修改"

            loadRecord()
        }
    }

    private fun setupSpinners() {
        binding.spinnerCategory.adapter =
            ArrayAdapter(
                requireContext(),
                android.R.layout
                    .simple_spinner_dropdown_item,
                CATEGORIES
            )

        binding.spinnerBodyPart.adapter =
            ArrayAdapter(
                requireContext(),
                android.R.layout
                    .simple_spinner_dropdown_item,
                BODY_PARTS
            )

        binding.etWorkoutName.setAdapter(
            ArrayAdapter(
                requireContext(),
                android.R.layout
                    .simple_dropdown_item_1line,
                EXERCISE_SUGGESTIONS
            )
        )

        binding.etWorkoutName
            .setOnItemClickListener {
                    _, _, _, _ ->

                applyExerciseSuggestions()
            }

        binding.etWorkoutName
            .setOnClickListener {
                binding.etWorkoutName
                    .showDropDown()
            }
    }

    private fun setupCalorieEstimation() {
        val estimateInputChanged = {
            if (!isLoadingRecord) {
                if (autoEstimateCalories) {
                    estimateAndApply(
                        showValidationMessage =
                            false
                    )
                } else {
                    showManualCalorieMessage()
                }
            }
        }

        binding.etWorkoutName
            .doAfterTextChanged {
                estimateInputChanged()
            }

        binding.etDuration
            .doAfterTextChanged {
                estimateInputChanged()
            }

        binding.etSets
            .doAfterTextChanged {
                estimateInputChanged()
            }

        binding.etReps
            .doAfterTextChanged {
                estimateInputChanged()
            }

        binding.etWeight
            .doAfterTextChanged {
                estimateInputChanged()
            }

        binding.etDistance
            .doAfterTextChanged {
                estimateInputChanged()
            }

        binding.etCalories
            .doAfterTextChanged {
                if (
                    !isUpdatingCalorieField &&
                    !isLoadingRecord
                ) {
                    autoEstimateCalories =
                        false

                    showManualCalorieMessage()
                }
            }

        binding.spinnerCategory
            .onItemSelectedListener =
            object :
                AdapterView.OnItemSelectedListener {

                override fun onItemSelected(
                    parent: AdapterView<*>?,
                    view: View?,
                    position: Int,
                    id: Long
                ) {
                    updateStrengthFieldsVisibility()
                    estimateInputChanged()
                }

                override fun onNothingSelected(
                    parent: AdapterView<*>?
                ) = Unit
            }

        binding.btnEstimateCalories
            .setOnClickListener {
                autoEstimateCalories = true

                estimateAndApply(
                    showValidationMessage =
                        true
                )
            }

        updateStrengthFieldsVisibility()
        showWaitingForEstimateMessage()
    }

    private fun applyExerciseSuggestions() {
        val workoutName =
            binding.etWorkoutName.text
                .toString()
                .trim()

        WorkoutCalorieEstimator
            .suggestCategory(
                workoutName
            )
            ?.let { suggestedCategory ->
                setSpinnerSelection(
                    spinner =
                        binding.spinnerCategory,
                    values =
                        CATEGORIES,
                    value =
                        suggestedCategory
                )
            }

        WorkoutCalorieEstimator
            .suggestBodyPart(
                workoutName
            )
            ?.let { suggestedBodyPart ->
                setSpinnerSelection(
                    spinner =
                        binding.spinnerBodyPart,
                    values =
                        BODY_PARTS,
                    value =
                        suggestedBodyPart
                )
            }

        autoEstimateCalories = true

        estimateAndApply(
            showValidationMessage =
                false
        )
    }

    private fun updateStrengthFieldsVisibility() {
        val isStrengthTraining =
            binding.spinnerCategory
                .selectedItem
                ?.toString() ==
                    "重量訓練"

        val visibility =
            if (isStrengthTraining) {
                View.VISIBLE
            } else {
                View.GONE
            }

        binding.txtStrengthSection
            .visibility = visibility

        binding.layoutStrengthInputs
            .visibility = visibility
    }

    private fun estimateAndApply(
        showValidationMessage: Boolean
    ) {
        val workoutName =
            binding.etWorkoutName.text
                .toString()
                .trim()

        if (workoutName.isBlank()) {
            showWaitingForEstimateMessage()

            if (showValidationMessage) {
                binding.etWorkoutName.error =
                    "請先輸入或選擇運動名稱"

                binding.etWorkoutName
                    .requestFocus()
            }

            return
        }

        val durationMinutes =
            binding.etDuration.text
                .toString()
                .trim()
                .toIntOrNull()

        if (
            durationMinutes == null ||
            durationMinutes <= 0
        ) {
            showWaitingForEstimateMessage()

            if (showValidationMessage) {
                binding.etDuration.error =
                    "請先輸入運動時間"

                binding.etDuration
                    .requestFocus()
            }

            return
        }

        val estimate =
            WorkoutCalorieEstimator.estimate(
                weightKg =
                    currentUserWeightKg(),

                durationMinutes =
                    durationMinutes,

                workoutName =
                    workoutName,

                category =
                    binding.spinnerCategory
                        .selectedItem
                        .toString(),

                sets =
                    binding.etSets
                        .positiveIntOrNull(),

                reps =
                    binding.etReps
                        .positiveIntOrNull(),

                liftedWeightKg =
                    binding.etWeight
                        .positiveDoubleOrNull(),

                distanceKm =
                    binding.etDistance
                        .positiveDoubleOrNull()
            )

        if (estimate == null) {
            binding.txtEstimateInfo.text =
                "目前無法估算，請先確認體重與運動時間。"

            return
        }

        setEstimatedCaloriesText(
            estimate.caloriesKcal
        )

        binding.txtEstimateInfo.text =
            buildString {
                append("預估約 ")

                append(
                    estimate.caloriesKcal
                        .toPlainText()
                )

                append(
                    " kcal\n依據："
                )

                append(
                    estimate.activityLabel
                )

                append("・")

                append(
                    estimate.met
                        .toPlainText()
                )

                append(
                    " MET・體重 "
                )

                append(
                    estimate.weightKg
                        .toPlainText()
                )

                append(" kg・")

                append(
                    estimate.durationMinutes
                )

                append(
                    " 分鐘\n僅為參考值，實際消耗會因強度與休息時間不同。"
                )
            }
    }

    private fun setEstimatedCaloriesText(
        caloriesKcal: Double
    ) {
        isUpdatingCalorieField = true

        binding.etCalories.setText(
            caloriesKcal.toPlainText()
        )

        binding.etCalories.setSelection(
            binding.etCalories.text.length
        )

        isUpdatingCalorieField = false
    }

    private fun showWaitingForEstimateMessage() {
        binding.txtEstimateInfo.text =
            "輸入運動名稱與時間後，系統會依目前體重 " +
                    currentUserWeightKg()
                        .toPlainText() +
                    " kg 自動估算。"
    }

    private fun showManualCalorieMessage() {
        binding.txtEstimateInfo.text =
            "目前使用手動輸入的熱量；按「重新估算」可改用 MET 與目前體重計算。"
    }

    private fun showStoredEstimateMessage() {
        binding.txtEstimateInfo.text =
            "這筆熱量是先前的系統估算值；若運動資料或體重有變更，請按「重新估算」。"
    }

    private fun currentUserWeightKg():
            Double {
        return prefs
            .getCurrentWeightCard()
            .toDouble()
            .takeIf {
                it in 20.0..300.0
            }
            ?: prefs
                .getUserWeight()
                .toDouble()
                .takeIf {
                    it in 20.0..300.0
                }
            ?: 60.0
    }

    private fun setupDateAndTimeButtons() {
        binding.btnDate
            .setOnClickListener {
                val calendar =
                    Calendar
                        .getInstance()
                        .apply {
                            timeInMillis =
                                selectedStartTimeMillis
                        }

                DatePickerDialog(
                    requireContext(),
                    {
                            _,
                            year,
                            month,
                            dayOfMonth ->

                        calendar.set(
                            Calendar.YEAR,
                            year
                        )

                        calendar.set(
                            Calendar.MONTH,
                            month
                        )

                        calendar.set(
                            Calendar.DAY_OF_MONTH,
                            dayOfMonth
                        )

                        selectedStartTimeMillis =
                            calendar.timeInMillis

                        refreshDateTimeText()
                    },
                    calendar.get(
                        Calendar.YEAR
                    ),
                    calendar.get(
                        Calendar.MONTH
                    ),
                    calendar.get(
                        Calendar.DAY_OF_MONTH
                    )
                ).show()
            }

        binding.btnTime
            .setOnClickListener {
                val calendar =
                    Calendar
                        .getInstance()
                        .apply {
                            timeInMillis =
                                selectedStartTimeMillis
                        }

                TimePickerDialog(
                    requireContext(),
                    {
                            _,
                            hourOfDay,
                            minute ->

                        calendar.set(
                            Calendar.HOUR_OF_DAY,
                            hourOfDay
                        )

                        calendar.set(
                            Calendar.MINUTE,
                            minute
                        )

                        calendar.set(
                            Calendar.SECOND,
                            0
                        )

                        calendar.set(
                            Calendar.MILLISECOND,
                            0
                        )

                        selectedStartTimeMillis =
                            calendar.timeInMillis

                        refreshDateTimeText()
                    },
                    calendar.get(
                        Calendar.HOUR_OF_DAY
                    ),
                    calendar.get(
                        Calendar.MINUTE
                    ),
                    true
                ).show()
            }
    }

    private fun setupActionButtons() {
        binding.btnSave
            .setOnClickListener {
                saveRecord()
            }

        binding.btnCancel
            .setOnClickListener {
                goBackToWorkoutHistory()
            }
    }

    private fun loadRecord() {
        viewLifecycleOwner
            .lifecycleScope
            .launch {
                val record =
                    withContext(
                        Dispatchers.IO
                    ) {
                        database.getById(
                            workoutId
                        )
                    }

                if (record == null) {
                    showToast(
                        "找不到這筆運動紀錄"
                    )

                    goBackToWorkoutHistory()
                    return@launch
                }

                editingRecord = record

                selectedStartTimeMillis =
                    record.startTimeMillis

                binding.etWorkoutName
                    .setText(
                        record.name
                    )

                binding.etDuration
                    .setText(
                        record
                            .durationMinutes
                            .toString()
                    )

                binding.etSets
                    .setText(
                        record.sets
                            ?.toString()
                            .orEmpty()
                    )

                binding.etReps
                    .setText(
                        record.reps
                            ?.toString()
                            .orEmpty()
                    )

                binding.etWeight
                    .setText(
                        record.weightKg
                            ?.toPlainText()
                            .orEmpty()
                    )

                binding.etDistance
                    .setText(
                        record.distanceKm
                            ?.toPlainText()
                            .orEmpty()
                    )

                binding.etCalories
                    .setText(
                        record.caloriesKcal
                            ?.toPlainText()
                            .orEmpty()
                    )

                setSpinnerSelection(
                    spinner =
                        binding.spinnerCategory,
                    values =
                        CATEGORIES,
                    value =
                        record.category
                )

                setSpinnerSelection(
                    spinner =
                        binding.spinnerBodyPart,
                    values =
                        BODY_PARTS,
                    value =
                        record.bodyPart
                )

                binding.txtSource.text =
                    "資料來源：${record.source}"

                refreshDateTimeText()

                autoEstimateCalories =
                    record.caloriesEstimated ||
                            record.caloriesKcal ==
                            null

                isLoadingRecord = false

                updateStrengthFieldsVisibility()

                when {
                    record.caloriesEstimated -> {
                        showStoredEstimateMessage()
                    }

                    record.caloriesKcal != null -> {
                        showManualCalorieMessage()
                    }

                    else -> {
                        showWaitingForEstimateMessage()
                    }
                }
            }
    }

    private fun saveRecord() {
        val workoutName =
            binding.etWorkoutName.text
                .toString()
                .trim()

        if (workoutName.isBlank()) {
            binding.etWorkoutName.error =
                "請輸入運動名稱"

            binding.etWorkoutName
                .requestFocus()

            return
        }

        val durationMinutes =
            binding.etDuration.text
                .toString()
                .trim()
                .toIntOrNull()

        if (
            durationMinutes == null ||
            durationMinutes <= 0
        ) {
            binding.etDuration.error =
                "運動時間必須大於 0 分鐘"

            binding.etDuration
                .requestFocus()

            return
        }

        val previous =
            editingRecord

        val enteredCalories =
            binding.etCalories
                .positiveDoubleOrNull()

        val fallbackEstimate =
            if (enteredCalories == null) {
                WorkoutCalorieEstimator
                    .estimate(
                        weightKg =
                            currentUserWeightKg(),

                        durationMinutes =
                            durationMinutes,

                        workoutName =
                            workoutName,

                        category =
                            binding.spinnerCategory
                                .selectedItem
                                .toString(),

                        sets =
                            binding.etSets
                                .positiveIntOrNull(),

                        reps =
                            binding.etReps
                                .positiveIntOrNull(),

                        liftedWeightKg =
                            binding.etWeight
                                .positiveDoubleOrNull(),

                        distanceKm =
                            binding.etDistance
                                .positiveDoubleOrNull()
                    )
            } else {
                null
            }

        val savedCalories =
            enteredCalories
                ?: fallbackEstimate
                    ?.caloriesKcal

        val savedCaloriesAreEstimated =
            if (enteredCalories == null) {
                fallbackEstimate != null
            } else {
                autoEstimateCalories
            }

        val endTimeMillis =
            selectedStartTimeMillis +
                    durationMinutes *
                    60_000L

        val record =
            WorkoutRecord(
                id =
                    previous?.id
                        ?: 0L,

                recordKey =
                    previous?.recordKey
                        ?: "manual:${UUID.randomUUID()}",

                startTimeMillis =
                    selectedStartTimeMillis,

                endTimeMillis =
                    endTimeMillis,

                name =
                    workoutName,

                category =
                    binding.spinnerCategory
                        .selectedItem
                        .toString(),

                bodyPart =
                    binding.spinnerBodyPart
                        .selectedItem
                        .toString(),

                durationMinutes =
                    durationMinutes,

                sets =
                    binding.etSets
                        .positiveIntOrNull(),

                reps =
                    binding.etReps
                        .positiveIntOrNull(),

                weightKg =
                    binding.etWeight
                        .positiveDoubleOrNull(),

                distanceKm =
                    binding.etDistance
                        .positiveDoubleOrNull(),

                caloriesKcal =
                    savedCalories,

                caloriesEstimated =
                    savedCaloriesAreEstimated,

                source =
                    previous?.source
                        ?: WorkoutRecord
                            .SOURCE_MANUAL,

                healthConnectType =
                    previous
                        ?.healthConnectType,

                isDeleted =
                    false
            )

        viewLifecycleOwner
            .lifecycleScope
            .launch {
                val success =
                    withContext(
                        Dispatchers.IO
                    ) {
                        if (record.id > 0L) {
                            database.update(
                                record
                            )
                        } else {
                            database.insert(
                                record
                            ) != -1L
                        }
                    }

                if (success) {
                    val message =
                        if (record.id > 0L) {
                            "運動紀錄已更新"
                        } else {
                            "運動紀錄已新增"
                        }

                    showToast(
                        if (
                            savedCaloriesAreEstimated
                        ) {
                            "$message（熱量為估算值）"
                        } else {
                            message
                        }
                    )

                    goBackToWorkoutHistory()
                } else {
                    showToast(
                        "儲存失敗，請稍後再試"
                    )
                }
            }
    }

    private fun refreshDateTimeText() {
        val date =
            Date(
                selectedStartTimeMillis
            )

        binding.btnDate.text =
            DATE_FORMAT.format(
                date
            )

        binding.btnTime.text =
            TIME_FORMAT.format(
                date
            )
    }

    private fun setSpinnerSelection(
        spinner: Spinner,
        values: List<String>,
        value: String
    ) {
        val index =
            values.indexOf(
                value
            )

        spinner.setSelection(
            if (index >= 0) {
                index
            } else {
                0
            }
        )
    }

    private fun EditText
            .positiveIntOrNull(): Int? {
        return text.toString()
            .trim()
            .toIntOrNull()
            ?.takeIf { value ->
                value > 0
            }
    }

    private fun EditText
            .positiveDoubleOrNull(): Double? {
        return text.toString()
            .trim()
            .toDoubleOrNull()
            ?.takeIf { value ->
                value > 0.0
            }
    }

    private fun Double.toPlainText():
            String {
        return if (
            this % 1.0 == 0.0
        ) {
            toInt().toString()
        } else {
            toString()
        }
    }

    private fun goBackToWorkoutHistory() {
        val popped =
            parentFragmentManager
                .popBackStackImmediate()

        if (!popped) {
            parentFragmentManager
                .beginTransaction()
                .replace(
                    R.id.fragmentContainer,
                    WorkoutHistoryFragment()
                )
                .commit()
        }
    }

    private fun showToast(
        message: String
    ) {
        if (!isAdded) {
            return
        }

        Toast.makeText(
            requireContext(),
            message,
            Toast.LENGTH_SHORT
        ).show()
    }

    override fun onDestroyView() {
        super.onDestroyView()

        _binding = null
    }

    companion object {
        private const val ARG_WORKOUT_ID =
            "workoutId"

        private val DATE_FORMAT =
            SimpleDateFormat(
                "yyyy/MM/dd",
                Locale.TAIWAN
            )

        private val TIME_FORMAT =
            SimpleDateFormat(
                "HH:mm",
                Locale.TAIWAN
            )

        private val CATEGORIES =
            listOf(
                "重量訓練",
                "有氧運動",
                "球類運動",
                "伸展／瑜伽",
                "日常活動",
                "其他"
            )

        private val BODY_PARTS =
            listOf(
                "全身",
                "胸",
                "背",
                "肩",
                "手臂",
                "核心",
                "腿",
                "臀",
                "有氧／心肺",
                "其他"
            )

        private val EXERCISE_SUGGESTIONS =
            listOf(
                "快走",
                "慢跑",
                "跑步",
                "騎自行車",
                "游泳",
                "跳繩",
                "爬樓梯",
                "登山",
                "HIIT 高強度間歇",
                "羽球",
                "籃球",
                "足球",
                "網球",
                "桌球",
                "排球",
                "深蹲",
                "硬舉",
                "臥推",
                "肩推",
                "重量訓練",
                "瑜伽",
                "伸展",
                "皮拉提斯"
            )

        fun newInstance(
            workoutId: Long
        ): AddWorkoutFragment {
            return AddWorkoutFragment()
                .apply {
                    arguments =
                        Bundle().apply {
                            putLong(
                                ARG_WORKOUT_ID,
                                workoutId
                            )
                        }
                }
        }
    }
}