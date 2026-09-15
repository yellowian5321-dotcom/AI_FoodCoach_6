package com.example.ai_foodcoach.data

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.util.Calendar
import kotlin.math.abs

class UserPrefs(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(
            "aifoodcoach_prefs",
            Context.MODE_PRIVATE
        )

    private val gson = Gson()

    data class TodayNutritionTotals(
        val proteinG: Double,
        val carbsG: Double,
        val fatG: Double,
        val fiberG: Double,
        val sodiumMg: Double,
        val potassiumMg: Double
    )

    companion object {

        private const val KEY_HISTORY = "history"

        private const val KEY_USER_NAME = "user_name"
        private const val KEY_USER_AGE = "user_age"
        private const val KEY_USER_HEIGHT = "user_height"
        private const val KEY_USER_WEIGHT = "user_weight"
        private const val KEY_USER_GENDER = "user_gender"
        private const val KEY_GOAL_KCAL = "goal_kcal"
        private const val KEY_SHOW_TIPS = "show_tips"

        private const val KEY_STEPS = "steps"
        private const val KEY_EXERCISE_KCAL = "exercise_kcal"
        private const val KEY_EXERCISE_MINUTES = "exercise_minutes"
        private const val KEY_CURRENT_WEIGHT = "current_weight"
        private const val KEY_TARGET_WEIGHT = "target_weight"

        private const val KEY_WEIGHT_HISTORY = "weight_history"

        private const val KEY_COACH_SETUP_COMPLETED =
            "coach_setup_completed"

        private const val KEY_BODY_FAT =
            "body_fat"

        private const val KEY_TARGET_BODY_FAT =
            "target_body_fat"

        private const val KEY_FITNESS_GOAL =
            "fitness_goal"

        private const val KEY_TOTAL_WEEKS =
            "total_weeks"

        private const val KEY_CURRENT_WEEK =
            "current_week"

        private const val KEY_PLAN_START_TIME =
            "plan_start_time"

        private const val KEY_PLAN_START_WEIGHT =
            "plan_start_weight"

        private const val KEY_WEEKLY_TARGET_WEIGHT =
            "weekly_target_weight"

        private const val KEY_BMR =
            "bmr"

        private const val KEY_TDEE =
            "tdee"

        private const val KEY_COACH_XP =
            "coach_xp"

        private const val KEY_FIRST_WEEK_PLAN =
            "first_week_plan"
    }

    fun saveSettings(
        name: String,
        age: Int,
        height: Int,
        weight: Float,
        gender: String,
        goalKcal: Int,
        showTips: Boolean
    ) {
        prefs.edit()
            .putString(KEY_USER_NAME, name)
            .putInt(KEY_USER_AGE, age)
            .putInt(KEY_USER_HEIGHT, height)
            .putFloat(KEY_USER_WEIGHT, weight)
            .putString(KEY_USER_GENDER, gender)
            .putInt(KEY_GOAL_KCAL, goalKcal)
            .putBoolean(KEY_SHOW_TIPS, showTips)
            .apply()
    }

    fun getUserName(): String {
        return prefs.getString(
            KEY_USER_NAME,
            "使用者"
        ) ?: "使用者"
    }

    fun getUserAge(): Int {
        return prefs.getInt(
            KEY_USER_AGE,
            20
        )
    }

    fun getUserHeight(): Int {
        return prefs.getInt(
            KEY_USER_HEIGHT,
            170
        )
    }

    fun getUserWeight(): Float {
        return prefs.getFloat(
            KEY_USER_WEIGHT,
            60f
        )
    }

    fun getUserGender(): String {
        return prefs.getString(
            KEY_USER_GENDER,
            "男"
        ) ?: "男"
    }

    fun getGoalKcal(): Int {
        return prefs.getInt(
            KEY_GOAL_KCAL,
            2100
        )
    }

    fun getShowTips(): Boolean {
        return prefs.getBoolean(
            KEY_SHOW_TIPS,
            true
        )
    }

    fun saveHealthData(
        steps: Int,
        exerciseKcal: Int,
        exerciseMinutes: Int,
        currentWeight: Float,
        targetWeight: Float
    ) {
        prefs.edit()
            .putInt(
                KEY_STEPS,
                steps
            )
            .putInt(
                KEY_EXERCISE_KCAL,
                exerciseKcal
            )
            .putInt(
                KEY_EXERCISE_MINUTES,
                exerciseMinutes
            )
            .putFloat(
                KEY_CURRENT_WEIGHT,
                currentWeight
            )
            .putFloat(
                KEY_TARGET_WEIGHT,
                targetWeight
            )
            .apply()
    }

    fun getSteps(): Int {
        return prefs.getInt(
            KEY_STEPS,
            0
        )
    }

    fun getExerciseKcal(): Int {
        return prefs.getInt(
            KEY_EXERCISE_KCAL,
            0
        )
    }

    fun getExerciseMinutes(): Int {
        return prefs.getInt(
            KEY_EXERCISE_MINUTES,
            0
        )
    }

    fun getCurrentWeightValue(): Float {
        return prefs.getFloat(
            KEY_CURRENT_WEIGHT,
            70f
        )
    }

    fun getTargetWeightValue(): Float {
        return prefs.getFloat(
            KEY_TARGET_WEIGHT,
            60f
        )
    }

    fun saveCurrentWeight(
        weight: Float
    ) {
        prefs.edit()
            .putFloat(
                KEY_CURRENT_WEIGHT,
                weight
            )
            .putFloat(
                KEY_USER_WEIGHT,
                weight
            )
            .apply()
    }

    fun getCurrentWeightCard(): Float {
        return prefs.getFloat(
            KEY_CURRENT_WEIGHT,
            getUserWeight()
        )
    }

    fun saveCoachProfile(
        gender: String,
        age: Int,
        height: Int,
        weight: Float,
        bodyFat: Float,
        fitnessGoal: String,
        targetWeight: Float,
        targetBodyFat: Float,
        totalWeeks: Int
    ) {
        val bmr =
            calculateBmr(
                gender = gender,
                age = age,
                height = height,
                weight = weight
            )

        val tdee =
            calculateTdee(
                bmr
            )

        val weeklyTargetWeight =
            calculateWeeklyTargetWeight(
                currentWeight = weight,
                targetWeight = targetWeight,
                fitnessGoal = fitnessGoal,
                totalWeeks = totalWeeks
            )

        prefs.edit()
            .putString(
                KEY_USER_GENDER,
                gender
            )
            .putInt(
                KEY_USER_AGE,
                age
            )
            .putInt(
                KEY_USER_HEIGHT,
                height
            )
            .putFloat(
                KEY_USER_WEIGHT,
                weight
            )
            .putFloat(
                KEY_CURRENT_WEIGHT,
                weight
            )
            .putFloat(
                KEY_BODY_FAT,
                bodyFat
            )
            .putString(
                KEY_FITNESS_GOAL,
                fitnessGoal
            )
            .putFloat(
                KEY_TARGET_WEIGHT,
                targetWeight
            )
            .putFloat(
                KEY_TARGET_BODY_FAT,
                targetBodyFat
            )
            .putInt(
                KEY_TOTAL_WEEKS,
                totalWeeks
            )
            .putInt(
                KEY_CURRENT_WEEK,
                1
            )
            .putLong(
                KEY_PLAN_START_TIME,
                System.currentTimeMillis()
            )
            .putFloat(
                KEY_PLAN_START_WEIGHT,
                weight
            )
            .putFloat(
                KEY_WEEKLY_TARGET_WEIGHT,
                weeklyTargetWeight
            )
            .putInt(
                KEY_BMR,
                bmr
            )
            .putInt(
                KEY_TDEE,
                tdee
            )
            .putInt(
                KEY_GOAL_KCAL,
                tdee
            )
            .putBoolean(
                KEY_COACH_SETUP_COMPLETED,
                true
            )
            .apply()
    }

    fun isCoachSetupCompleted(): Boolean {
        return prefs.getBoolean(
            KEY_COACH_SETUP_COMPLETED,
            false
        )
    }

    fun getBodyFat(): Float {
        return prefs.getFloat(
            KEY_BODY_FAT,
            20f
        )
    }

    fun getTargetBodyFat(): Float {
        return prefs.getFloat(
            KEY_TARGET_BODY_FAT,
            15f
        )
    }

    fun getFitnessGoal(): String {
        return prefs.getString(
            KEY_FITNESS_GOAL,
            "減脂"
        ) ?: "減脂"
    }

    fun getTotalWeeks(): Int {
        return prefs.getInt(
            KEY_TOTAL_WEEKS,
            8
        )
    }

    fun getCurrentWeek(): Int {
        val totalWeeks =
            getTotalWeeks().coerceAtLeast(1)

        val oneWeekMillis =
            7L * 24L * 60L * 60L * 1000L

        var startTime =
            prefs.getLong(
                KEY_PLAN_START_TIME,
                0L
            )

        if (startTime <= 0L) {
            val savedWeek =
                prefs.getInt(
                    KEY_CURRENT_WEEK,
                    1
                ).coerceIn(
                    1,
                    totalWeeks
                )

            startTime =
                System.currentTimeMillis() -
                        (savedWeek - 1L) *
                        oneWeekMillis

            prefs.edit()
                .putLong(
                    KEY_PLAN_START_TIME,
                    startTime
                )
                .putFloat(
                    KEY_PLAN_START_WEIGHT,
                    getCurrentWeightCard()
                )
                .apply()
        }

        val elapsedTime =
            (
                    System.currentTimeMillis() -
                            startTime
                    ).coerceAtLeast(0L)

        val calculatedWeek =
            (
                    elapsedTime /
                            oneWeekMillis
                    ).toInt() + 1

        return calculatedWeek.coerceIn(
            1,
            totalWeeks
        )
    }

    fun getWeeklyTargetWeight(): Float {
        val totalWeeks =
            getTotalWeeks().coerceAtLeast(1)

        val currentWeek =
            getCurrentWeek().coerceIn(
                1,
                totalWeeks
            )

        val startWeight =
            prefs.getFloat(
                KEY_PLAN_START_WEIGHT,
                getCurrentWeightCard()
            )

        val finalTargetWeight =
            getTargetWeightValue()

        val progress =
            currentWeek.toFloat() /
                    totalWeeks.toFloat()

        return startWeight +
                (
                        finalTargetWeight -
                                startWeight
                        ) * progress
    }

    fun getPlanStartTime(): Long {
        return prefs.getLong(
            KEY_PLAN_START_TIME,
            0L
        )
    }

    fun getBmr(): Int {
        return prefs.getInt(
            KEY_BMR,
            calculateBmr(
                gender = getUserGender(),
                age = getUserAge(),
                height = getUserHeight(),
                weight = getCurrentWeightCard()
            )
        )
    }

    fun getTdee(): Int {
        return prefs.getInt(
            KEY_TDEE,
            calculateTdee(
                getBmr()
            )
        )
    }

    fun calculateBmr(
        gender: String,
        age: Int,
        height: Int,
        weight: Float
    ): Int {
        val genderValue =
            if (gender == "男") {
                5
            } else {
                -161
            }

        return (
                10 * weight +
                        6.25 * height -
                        5 * age +
                        genderValue
                ).toInt()
    }

    fun calculateTdee(
        bmr: Int
    ): Int {
        return (
                bmr * 1.375
                ).toInt()
    }

    fun calculateWeeklyTargetWeight(
        currentWeight: Float,
        targetWeight: Float,
        fitnessGoal: String,
        totalWeeks: Int
    ): Float {
        if (totalWeeks <= 0) {
            return currentWeight
        }

        val weeklyChange =
            abs(
                currentWeight -
                        targetWeight
            ) / totalWeeks

        return when (
            fitnessGoal
        ) {
            "減脂" -> {
                currentWeight -
                        weeklyChange
            }

            "增肌" -> {
                currentWeight +
                        weeklyChange
            }

            else -> {
                currentWeight
            }
        }
    }

    fun saveCurrentWeek(
        week: Int
    ) {
        prefs.edit()
            .putInt(
                KEY_CURRENT_WEEK,
                week
            )
            .apply()
    }

    fun saveWeeklyTargetWeight(
        weight: Float
    ) {
        prefs.edit()
            .putFloat(
                KEY_WEEKLY_TARGET_WEIGHT,
                weight
            )
            .apply()
    }

    fun updateWeeklyProgress(
        newWeight: Float,
        newBodyFat: Float
    ): Boolean {
        val goal =
            getFitnessGoal()

        val targetWeight =
            getWeeklyTargetWeight()

        val success =
            when (
                goal
            ) {
                "減脂" -> {
                    newWeight <=
                            targetWeight
                }

                "增肌" -> {
                    newWeight >=
                            targetWeight
                }

                else -> {
                    abs(
                        newWeight -
                                targetWeight
                    ) <= 0.3f
                }
            }

        prefs.edit()
            .putFloat(
                KEY_CURRENT_WEIGHT,
                newWeight
            )
            .putFloat(
                KEY_USER_WEIGHT,
                newWeight
            )
            .putFloat(
                KEY_BODY_FAT,
                newBodyFat
            )
            .apply()

        addCoachXp(
            if (success) {
                150
            } else {
                30
            }
        )

        return success
    }

    fun getCoachXp(): Int {
        return prefs.getInt(
            KEY_COACH_XP,
            0
        )
    }

    fun addCoachXp(
        amount: Int
    ) {
        prefs.edit()
            .putInt(
                KEY_COACH_XP,
                getCoachXp() +
                        amount
            )
            .apply()
    }

    fun getCoachLevel(): Int {
        return (
                getCoachXp() /
                        100
                ) + 1
    }

    fun saveFirstWeekPlan(
        plan: String
    ) {
        prefs.edit()
            .putString(
                KEY_FIRST_WEEK_PLAN,
                plan
            )
            .apply()
    }

    fun getFirstWeekPlan(): String {
        return prefs.getString(
            KEY_FIRST_WEEK_PLAN,
            ""
        ) ?: ""
    }

    fun resetCoachSetup() {
        prefs.edit()
            .remove(
                KEY_COACH_SETUP_COMPLETED
            )
            .remove(
                KEY_BODY_FAT
            )
            .remove(
                KEY_TARGET_BODY_FAT
            )
            .remove(
                KEY_FITNESS_GOAL
            )
            .remove(
                KEY_TOTAL_WEEKS
            )
            .remove(
                KEY_CURRENT_WEEK
            )
            .remove(
                KEY_PLAN_START_TIME
            )
            .remove(
                KEY_PLAN_START_WEIGHT
            )
            .remove(
                KEY_WEEKLY_TARGET_WEIGHT
            )
            .remove(
                KEY_BMR
            )
            .remove(
                KEY_TDEE
            )
            .remove(
                KEY_COACH_XP
            )
            .remove(
                KEY_FIRST_WEEK_PLAN
            )
            .apply()
    }

    fun saveWeightHistory(
        list: List<WeightEntry>
    ) {
        prefs.edit()
            .putString(
                KEY_WEIGHT_HISTORY,
                gson.toJson(list)
            )
            .apply()
    }

    fun getWeightHistory(): List<WeightEntry> {
        val json =
            prefs.getString(
                KEY_WEIGHT_HISTORY,
                null
            ) ?: return emptyList()

        val type =
            object :
                TypeToken<
                        List<WeightEntry>
                        >() {
            }.type

        val result:
                List<WeightEntry> =
            gson.fromJson(
                json,
                type
            ) ?: emptyList()

        return result.sortedBy {
            it.timestamp
        }
    }

    fun saveFakeWeightHistoryIfEmpty() {
        if (
            getWeightHistory()
                .isNotEmpty()
        ) {
            return
        }

        val list =
            listOf(
                createWeightEntry(
                    2026,
                    3,
                    18,
                    71.2f
                ),
                createWeightEntry(
                    2026,
                    3,
                    19,
                    71.0f
                ),
                createWeightEntry(
                    2026,
                    3,
                    20,
                    70.8f
                ),
                createWeightEntry(
                    2026,
                    3,
                    21,
                    70.7f
                ),
                createWeightEntry(
                    2026,
                    3,
                    22,
                    70.5f
                ),
                createWeightEntry(
                    2026,
                    3,
                    23,
                    70.3f
                ),
                createWeightEntry(
                    2026,
                    3,
                    24,
                    70.2f
                )
            )

        saveWeightHistory(
            list
        )

        saveCurrentWeight(
            70.2f
        )
    }

    fun addOrUpdateWeightRecord(
        timestamp: Long,
        weight: Float
    ) {
        val list =
            getWeightHistory()
                .toMutableList()

        val targetCal =
            Calendar
                .getInstance()
                .apply {
                    timeInMillis =
                        timestamp

                    set(
                        Calendar.HOUR_OF_DAY,
                        0
                    )

                    set(
                        Calendar.MINUTE,
                        0
                    )

                    set(
                        Calendar.SECOND,
                        0
                    )

                    set(
                        Calendar.MILLISECOND,
                        0
                    )
                }

        val targetTime =
            targetCal.timeInMillis

        val index =
            list.indexOfFirst {
                isSameDay(
                    it.timestamp,
                    targetTime
                )
            }

        val newEntry =
            WeightEntry(
                dateLabel =
                    formatDateLabel(
                        targetCal
                    ),
                weight =
                    weight,
                timestamp =
                    targetTime
            )

        if (index >= 0) {
            list[index] =
                newEntry
        } else {
            list.add(
                newEntry
            )
        }

        val sorted =
            list.sortedBy {
                it.timestamp
            }

        saveWeightHistory(
            sorted
        )

        val latest =
            sorted.maxByOrNull {
                it.timestamp
            }

        if (latest != null) {
            saveCurrentWeight(
                latest.weight
            )
        }
    }

    private fun createWeightEntry(
        year: Int,
        month: Int,
        day: Int,
        weight: Float
    ): WeightEntry {
        val cal =
            Calendar
                .getInstance()
                .apply {
                    set(
                        Calendar.YEAR,
                        year
                    )

                    set(
                        Calendar.MONTH,
                        month - 1
                    )

                    set(
                        Calendar.DAY_OF_MONTH,
                        day
                    )

                    set(
                        Calendar.HOUR_OF_DAY,
                        0
                    )

                    set(
                        Calendar.MINUTE,
                        0
                    )

                    set(
                        Calendar.SECOND,
                        0
                    )

                    set(
                        Calendar.MILLISECOND,
                        0
                    )
                }

        return WeightEntry(
            dateLabel =
                formatDateLabel(
                    cal
                ),
            weight =
                weight,
            timestamp =
                cal.timeInMillis
        )
    }

    private fun formatDateLabel(
        calendar: Calendar
    ): String {
        val month =
            calendar.get(
                Calendar.MONTH
            ) + 1

        val day =
            calendar.get(
                Calendar.DAY_OF_MONTH
            )

        return String.format(
            "%02d/%02d",
            month,
            day
        )
    }

    private fun isSameDay(
        t1: Long,
        t2: Long
    ): Boolean {
        val c1 =
            Calendar
                .getInstance()
                .apply {
                    timeInMillis =
                        t1
                }

        val c2 =
            Calendar
                .getInstance()
                .apply {
                    timeInMillis =
                        t2
                }

        return (
                c1.get(
                    Calendar.YEAR
                ) ==
                        c2.get(
                            Calendar.YEAR
                        )
                ) &&
                (
                        c1.get(
                            Calendar.DAY_OF_YEAR
                        ) ==
                                c2.get(
                                    Calendar.DAY_OF_YEAR
                                )
                        )
    }

    fun appendHistory(
        photoPath: String,
        kcal: Int,
        advice: String,
        foodName: String,
        timestamp: Long,
        proteinG: Double = 0.0,
        carbsG: Double = 0.0,
        fatG: Double = 0.0,
        fiberG: Double = 0.0,
        sodiumMg: Double = 0.0,
        potassiumMg: Double = 0.0,
        nutritionRecorded: Boolean = false
    ) {
        val list =
            getHistory()
                .toMutableList()

        list.add(
            0,
            HistoryRecord(
                photoPath =
                    photoPath,
                kcal =
                    kcal,
                advice =
                    advice,
                foodName =
                    foodName,
                timestamp =
                    timestamp,
                proteinG =
                    proteinG,
                carbsG =
                    carbsG,
                fatG =
                    fatG,
                fiberG =
                    fiberG,
                sodiumMg =
                    sodiumMg,
                potassiumMg =
                    potassiumMg,
                nutritionRecorded =
                    nutritionRecorded
            )
        )

        prefs.edit()
            .putString(
                KEY_HISTORY,
                gson.toJson(list)
            )
            .apply()
    }

    fun getHistory(): List<HistoryRecord> {
        val json =
            prefs.getString(
                KEY_HISTORY,
                null
            ) ?: return emptyList()

        val type =
            object :
                TypeToken<
                        List<HistoryRecord>
                        >() {
            }.type

        return gson.fromJson(
            json,
            type
        ) ?: emptyList()
    }

    fun deleteHistoryAt(
        position: Int
    ) {
        val list =
            getHistory()
                .toMutableList()

        if (
            position in
            list.indices
        ) {
            list.removeAt(
                position
            )

            prefs.edit()
                .putString(
                    KEY_HISTORY,
                    gson.toJson(list)
                )
                .apply()
        }
    }

    fun clearHistory() {
        prefs.edit()
            .remove(
                KEY_HISTORY
            )
            .apply()
    }

    fun getTotalKcal(): Int {
        return getHistory()
            .sumOf {
                it.kcal
            }
    }

    fun getTodayTotalKcal(): Int {
        val today =
            Calendar.getInstance()

        return getHistory()
            .filter {
                isSameDay(
                    it.timestamp,
                    today.timeInMillis
                )
            }
            .sumOf {
                it.kcal
            }
    }

    /**
     * 只累計今天已經存入飲食歷史的營養素。
     * 新紀錄直接使用 ResultFragment 儲存的數值；舊紀錄尚未有獨立欄位時，
     * 會從原本已保存的「本餐推估總營養」文字讀取，避免更新 App 後歸零。
     */
    fun getTodayNutritionTotals(): TodayNutritionTotals {
        val today =
            Calendar.getInstance()

        return getHistory()
            .filter {
                isSameDay(
                    it.timestamp,
                    today.timeInMillis
                )
            }
            .fold(
                TodayNutritionTotals(
                    proteinG = 0.0,
                    carbsG = 0.0,
                    fatG = 0.0,
                    fiberG = 0.0,
                    sodiumMg = 0.0,
                    potassiumMg = 0.0
                )
            ) { total, record ->
                val parsedNutrition =
                    parseNutritionFromSavedAdvice(
                        record.advice
                    )

                val recordNutrition =
                    if (record.nutritionRecorded) {
                        TodayNutritionTotals(
                            proteinG = record.proteinG,
                            carbsG = record.carbsG,
                            fatG = record.fatG,
                            fiberG = record.fiberG,
                            sodiumMg =
                                record.sodiumMg
                                    .takeIf { it > 0.0 }
                                    ?: parsedNutrition.sodiumMg,
                            potassiumMg =
                                record.potassiumMg
                                    .takeIf { it > 0.0 }
                                    ?: parsedNutrition.potassiumMg
                        )
                    } else {
                        parsedNutrition
                    }

                TodayNutritionTotals(
                    proteinG =
                        total.proteinG +
                                recordNutrition.proteinG,
                    carbsG =
                        total.carbsG +
                                recordNutrition.carbsG,
                    fatG =
                        total.fatG +
                                recordNutrition.fatG,
                    fiberG =
                        total.fiberG +
                                recordNutrition.fiberG,
                    sodiumMg =
                        total.sodiumMg +
                                recordNutrition.sodiumMg,
                    potassiumMg =
                        total.potassiumMg +
                                recordNutrition.potassiumMg
                )
            }
    }

    private fun parseNutritionFromSavedAdvice(
        advice: String
    ): TodayNutritionTotals {
        val totalSection =
            advice.substringAfter(
                delimiter = "本餐推估總營養：",
                missingDelimiterValue = ""
            )
                .substringBefore(
                    "【AI 個人化飲食建議】"
                )

        if (totalSection.isBlank()) {
            return TodayNutritionTotals(
                proteinG = 0.0,
                carbsG = 0.0,
                fatG = 0.0,
                fiberG = 0.0,
                sodiumMg = 0.0,
                potassiumMg = 0.0
            )
        }

        return TodayNutritionTotals(
            proteinG =
                findSavedNutrient(
                    totalSection,
                    "蛋白質"
                ),
            carbsG =
                findSavedNutrient(
                    totalSection,
                    "碳水化合物",
                    "碳水"
                ),
            fatG =
                findSavedNutrient(
                    totalSection,
                    "脂肪"
                ),
            fiberG =
                findSavedNutrient(
                    totalSection,
                    "膳食纖維"
                ),
            sodiumMg =
                findSavedNutrientByUnit(
                    totalSection,
                    "mg",
                    "鈉"
                ),
            potassiumMg =
                findSavedNutrientByUnit(
                    totalSection,
                    "mg",
                    "鉀"
                )
        )
    }

    private fun findSavedNutrient(
        text: String,
        vararg labels: String
    ): Double {
        return findSavedNutrientByUnit(
            text,
            "g",
            *labels
        )
    }

    private fun findSavedNutrientByUnit(
        text: String,
        expectedUnit: String,
        vararg labels: String
    ): Double {
        labels.forEach { label ->
            val match =
                Regex(
                    pattern =
                        "(?m)^${Regex.escape(label)}[：:]\\s*" +
                                "([0-9]+(?:\\.[0-9]+)?)\\s*" +
                                Regex.escape(expectedUnit) +
                                "\\b",
                    option = RegexOption.IGNORE_CASE
                )
                    .find(text)

            val value =
                match
                    ?.groupValues
                    ?.getOrNull(1)
                    ?.toDoubleOrNull()

            if (value != null) {
                return value
            }
        }

        return 0.0
    }

    fun getTotalKcalForDate(
        target: Calendar
    ): Int {
        return getHistory()
            .filter {
                isSameDay(
                    it.timestamp,
                    target.timeInMillis
                )
            }
            .sumOf {
                it.kcal
            }
    }

    fun getTodayFoodSummary(): String {
        val today =
            Calendar.getInstance()

        val todayRecords =
            getHistory()
                .filter {
                    isSameDay(
                        it.timestamp,
                        today.timeInMillis
                    )
                }

        if (
            todayRecords.isEmpty()
        ) {
            return "今天尚未建立飲食紀錄。"
        }

        return todayRecords
            .joinToString(
                separator = "\n"
            ) { record ->
                val name =
                    record.foodName
                        .ifBlank {
                            "未命名餐點"
                        }

                "- $name：${record.kcal} 大卡"
            }
    }
}