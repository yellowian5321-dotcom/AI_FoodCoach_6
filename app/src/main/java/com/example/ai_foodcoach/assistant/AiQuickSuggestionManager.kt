package com.example.ai_foodcoach.assistant

import android.content.Context
import com.example.ai_foodcoach.data.UserPrefs
import com.example.ai_foodcoach.database.WorkoutDatabaseHelper
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToInt

class AiQuickSuggestionManager(
    context: Context
) {

    private val prefs =
        UserPrefs(
            context.applicationContext
        )

    private val workoutDatabase =
        WorkoutDatabaseHelper(
            context.applicationContext
        )

    private val model by lazy {
        Firebase.ai(
            backend =
                GenerativeBackend.googleAI()
        ).generativeModel(
            modelName =
                "gemini-3.5-flash-lite"
        )
    }

    /**
     * App 開啟時產生一般小貓建議。
     */
    suspend fun generateSuggestion(): String {
        val todayWorkout =
            loadTodayWorkoutSummary()

        if (
            !prefs.isCoachSetupCompleted()
        ) {
            return buildFallbackSuggestion(
                todayWorkout
            )
        }

        val prompt =
            buildPrompt(
                todayWorkout
            )

        repeat(MAX_ATTEMPTS) { attempt ->
            try {
                val answer =
                    model.generateContent(
                        prompt
                    )
                        .text
                        .orEmpty()
                        .toShortSuggestion()

                if (answer.isNotBlank()) {
                    return answer
                }
            } catch (_: Exception) {
                if (
                    attempt <
                    MAX_ATTEMPTS - 1
                ) {
                    delay(
                        RETRY_DELAY_MILLIS
                    )
                }
            }
        }

        return buildFallbackSuggestion(
            todayWorkout
        )
    }

    /**
     * 食物辨識完成後，將今天先前已經儲存的飲食
     * 與本次尚未儲存的餐點合併，產生小貓建議。
     */
    suspend fun generateMealSuggestion(
        currentMeal: MealSuggestionInput
    ): String {
        val todayWorkout =
            loadTodayWorkoutSummary()

        val prompt =
            buildMealSuggestionPrompt(
                currentMeal = currentMeal,
                todayWorkout = todayWorkout
            )

        repeat(MAX_ATTEMPTS) { attempt ->
            try {
                val answer =
                    model.generateContent(
                        prompt
                    )
                        .text
                        .orEmpty()
                        .toShortSuggestion(
                            maxChars =
                                MAX_MEAL_SUGGESTION_CHARS
                        )

                if (answer.isNotBlank()) {
                    return answer
                }
            } catch (_: Exception) {
                if (
                    attempt <
                    MAX_ATTEMPTS - 1
                ) {
                    delay(
                        RETRY_DELAY_MILLIS
                    )
                }
            }
        }

        return buildMealFallbackSuggestion(
            currentMeal
        )
    }

    /**
     * 取得今天 00:00 到明天 00:00 前的運動紀錄。
     */
    private suspend fun loadTodayWorkoutSummary():
            TodayWorkoutSummary {

        return withContext(
            Dispatchers.IO
        ) {
            try {
                val dayStart =
                    Calendar.getInstance()
                        .apply {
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

                val nextDayStart =
                    (
                            dayStart.clone()
                                    as Calendar
                            ).apply {
                            add(
                                Calendar.DAY_OF_YEAR,
                                1
                            )
                        }

                val todayRecords =
                    workoutDatabase
                        .getAll()
                        .filter { record ->
                            record.startTimeMillis >=
                                    dayStart.timeInMillis &&
                                    record.startTimeMillis <
                                    nextDayStart.timeInMillis
                        }

                TodayWorkoutSummary(
                    caloriesKcal =
                        todayRecords
                            .sumOf {
                                it.caloriesKcal
                                    ?: 0.0
                            }
                            .roundToInt(),

                    durationMinutes =
                        todayRecords
                            .sumOf {
                                it.durationMinutes
                            }
                )
            } catch (_: Exception) {
                TodayWorkoutSummary(
                    caloriesKcal = 0,
                    durationMinutes = 0
                )
            }
        }
    }

    /**
     * App 開啟時的一般建議 Prompt。
     */
    private fun buildPrompt(
        todayWorkout: TodayWorkoutSummary
    ): String {
        val foodSummary =
            prefs.getTodayFoodSummary()
                .take(
                    MAX_FOOD_SUMMARY_CHARS
                )

        return """
你是 AI FoodCoach 的健康助理。

請根據下列真實資料，提供一句今天最值得注意、容易執行的建議：

- 健身目標：${prefs.getFitnessGoal()}
- 今日熱量：${prefs.getTodayTotalKcal()} / ${prefs.getGoalKcal()} kcal
- 今日步數：${prefs.getSteps()} 步
- 今日運動時間：${todayWorkout.durationMinutes} 分鐘
- 今日運動消耗：${todayWorkout.caloriesKcal} kcal
- 今天飲食：
$foodSummary

輸出規則：
1. 只輸出一句繁體中文，不要標題、問候、引號、條列或換行。
2. 控制在 18～32 個中文字左右。
3. 語氣友善、自然，不責備使用者。
4. 不診斷疾病，不提供危險或極端方式。
5. 資料不足時，只提醒使用者記錄飲食或活動，不可自行捏造。
6. 如果今日運動消耗為 0 kcal，不得說運動很多、運動消耗高或需要補充運動後營養。
7. 如果今日運動消耗為 0 kcal，應視為今天尚無運動紀錄。
        """.trimIndent()
    }

    /**
     * 食物辨識完成後的小貓建議 Prompt。
     */
    private fun buildMealSuggestionPrompt(
        currentMeal: MealSuggestionInput,
        todayWorkout: TodayWorkoutSummary
    ): String {
        /*
         * getTodayTotalKcal() 目前只包含今天先前已經儲存的餐點。
         * 本次剛辨識的餐點還沒有儲存，因此另外加上即可。
         */
        val previousCalories =
            prefs.getTodayTotalKcal()

        val combinedCalories =
            previousCalories +
                    currentMeal.caloriesKcal

        val foodSummary =
            prefs.getTodayFoodSummary()
                .take(
                    MAX_FOOD_SUMMARY_CHARS
                )

        val profileStatus =
            if (
                prefs.isCoachSetupCompleted()
            ) {
                "已完成"
            } else {
                "尚未完成，個人資料只能作一般參考"
            }

        /*
         * 先將營養數值轉成文字，再放進 Prompt。
         * 可以避免字串中的括號貼錯造成編譯錯誤。
         */
        val currentFoodText =
            currentMeal.displayFoodNames()

        val currentCalories =
            currentMeal.caloriesKcal

        val currentCarbs =
            formatDecimal(
                currentMeal.carbsG
            )

        val currentProtein =
            formatDecimal(
                currentMeal.proteinG
            )

        val currentFat =
            formatDecimal(
                currentMeal.fatG
            )

        val currentFiber =
            formatDecimal(
                currentMeal.fiberG
            )

        val currentSodium =
            formatDecimal(
                currentMeal.sodiumMg
            )

        val goalCalories =
            prefs.getGoalKcal()

        return """
你是 AI FoodCoach 裡的小貓健康助理。使用者剛完成一次食物辨識，這餐尚未存入歷史紀錄。

請把「今天先前已存的飲食」和「本次剛辨識、尚未存檔的餐點」一起評估，再給一則簡短、具體而友善的建議。

【個人資料】
- AI 教練設定：$profileStatus
- 健身目標：${prefs.getFitnessGoal()}
- 每日熱量目標：$goalCalories kcal
- 今日步數：${prefs.getSteps()} 步
- 今日運動時間：${todayWorkout.durationMinutes} 分鐘
- 今日運動消耗：${todayWorkout.caloriesKcal} kcal

【今天先前已存的飲食】
- 已存熱量：$previousCalories kcal
$foodSummary

【本次剛辨識的餐點，尚未存入歷史】
- 食材：$currentFoodText
- 熱量：$currentCalories kcal
- 碳水：$currentCarbs g
- 蛋白質：$currentProtein g
- 脂肪：$currentFat g
- 膳食纖維：$currentFiber g
- 鈉：$currentSodium mg

【合併後】
- 今日已存熱量＋本次餐點：$combinedCalories / $goalCalories kcal

輸出規則：
1. 只輸出一至兩句繁體中文，不要標題、問候、引號、條列或換行。
2. 控制在 35～65 個中文字左右，先點出合併後最重要的狀況，再給下一餐或份量的具體建議。
3. 必須確實把先前飲食和本次餐點分開後再合併，不可把本次熱量算兩次。
4. 語氣像貼心的小貓助理，不責備、不恐嚇，也不要使用「喵」過度裝可愛。
5. 若營養數值為 0，視為可能缺少資料，不可直接斷定使用者完全沒攝取該營養素。
6. 不診斷疾病，不建議極端節食，也不要捏造未提供的食物或營養數值。
        """.trimIndent()
    }

    /**
     * 一般建議在 Gemini 暫時失敗時使用。
     */
    private fun buildFallbackSuggestion(
        todayWorkout: TodayWorkoutSummary
    ): String {
        if (
            !prefs.isCoachSetupCompleted()
        ) {
            return "先完成 AI 教練設定，我就能提供更個人化的建議。"
        }

        val currentKcal =
            prefs.getTodayTotalKcal()

        val goalKcal =
            prefs.getGoalKcal()
                .coerceAtLeast(1)

        val kcalRatio =
            currentKcal.toFloat() /
                    goalKcal.toFloat()

        return when {
            currentKcal <= 0 -> {
                "記得記錄今天的第一餐，讓我幫你掌握飲食狀況。"
            }

            kcalRatio >= 1f -> {
                "今日熱量已接近目標，下一餐可以選擇清淡一些。"
            }

            todayWorkout.caloriesKcal <= 0 &&
                    todayWorkout.durationMinutes <= 0 -> {

                "今天還沒有運動紀錄，可以安排簡單伸展或走路。"
            }

            prefs.getSteps() < 3_000 -> {
                "今天步數稍少，晚餐後可以安排一段輕鬆散步。"
            }

            else -> {
                "今天的節奏維持得不錯，繼續留意飲食與活動量。"
            }
        }
    }

    /**
     * 餐點建議在 Gemini 暫時失敗時使用。
     */
    private fun buildMealFallbackSuggestion(
        currentMeal: MealSuggestionInput
    ): String {
        val previousCalories =
            prefs.getTodayTotalKcal()

        val combinedCalories =
            previousCalories +
                    currentMeal.caloriesKcal

        val goalCalories =
            prefs.getGoalKcal()
                .coerceAtLeast(1)

        val combinedRatio =
            combinedCalories.toFloat() /
                    goalCalories.toFloat()

        return when {
            currentMeal.caloriesKcal <= 0 -> {
                "這餐的熱量資料還不完整，確認辨識內容與份量後再存入紀錄會更準確。"
            }

            combinedRatio >= 1.1f -> {
                "加上這餐今天約 $combinedCalories 大卡，已超過目標，下一餐可減少油脂與精緻澱粉。"
            }

            combinedRatio >= 0.85f -> {
                "加上這餐今天約 $combinedCalories 大卡，已接近目標，下一餐以蔬菜和清淡蛋白質為主。"
            }

            currentMeal.proteinG in 0.1..19.9 &&
                    currentMeal.caloriesKcal >= 350 -> {

                "加上這餐今天約 $combinedCalories 大卡，這餐蛋白質較少，下一餐可補豆、蛋或瘦肉。"
            }

            currentMeal.fiberG in 0.1..4.9 -> {
                "加上這餐今天約 $combinedCalories 大卡，這餐纖維較少，下一餐記得增加一份蔬菜。"
            }

            previousCalories <= 0 -> {
                "這是今天第一筆餐點，約 ${currentMeal.caloriesKcal} 大卡，下一餐繼續補足蔬菜與優質蛋白質。"
            }

            else -> {
                "加上這餐今天約 $combinedCalories 大卡，目前仍在目標內，下一餐維持均衡份量即可。"
            }
        }
    }

    /**
     * 清除 Gemini 可能產生的標題、符號與多餘換行。
     */
    private fun String.toShortSuggestion(
        maxChars: Int =
            MAX_SUGGESTION_CHARS
    ): String {
        val cleaned =
            this.replace(
                "\n",
                " "
            )
                .replace(
                    Regex("\\s+"),
                    " "
                )
                .trim()
                .removePrefix("-")
                .removePrefix("•")
                .trim()
                .trim(
                    '"',
                    '「',
                    '」'
                )

        if (
            cleaned.length <=
            maxChars
        ) {
            return cleaned
        }

        return cleaned
            .take(
                maxChars - 1
            )
            .trimEnd(
                '，',
                '、',
                '；',
                '。',
                ' '
            )
            .plus("…")
    }

    private fun formatDecimal(
        value: Double
    ): String {
        return String.format(
            Locale.TAIWAN,
            "%.1f",
            value
        )
    }

    private data class TodayWorkoutSummary(
        val caloriesKcal: Int,
        val durationMinutes: Int
    )

    companion object {
        private const val MAX_ATTEMPTS =
            2

        private const val RETRY_DELAY_MILLIS =
            1_200L

        private const val MAX_FOOD_SUMMARY_CHARS =
            600

        private const val MAX_SUGGESTION_CHARS =
            42

        private const val MAX_MEAL_SUGGESTION_CHARS =
            78
    }
}