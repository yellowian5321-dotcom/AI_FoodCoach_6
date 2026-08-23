package com.example.ai_foodcoach.fitness

import java.util.Locale
import kotlin.math.round

object WorkoutCalorieEstimator {

    data class Estimate(
        val caloriesKcal: Double,
        val met: Double,
        val activityLabel: String,
        val weightKg: Double,
        val durationMinutes: Int
    )

    fun estimate(
        weightKg: Double,
        durationMinutes: Int,
        workoutName: String,
        category: String,
        sets: Int? = null,
        reps: Int? = null,
        liftedWeightKg: Double? = null,
        distanceKm: Double? = null
    ): Estimate? {

        if (
            weightKg !in 20.0..300.0 ||
            durationMinutes <= 0
        ) {
            return null
        }

        val result = resolveMet(
            bodyWeightKg = weightKg,
            workoutName = workoutName,
            category = category,
            durationMinutes = durationMinutes,
            sets = sets,
            reps = reps,
            liftedWeightKg = liftedWeightKg,
            distanceKm = distanceKm
        )

        val calories =
            result.met *
                    3.5 *
                    weightKg /
                    200.0 *
                    durationMinutes

        return Estimate(
            caloriesKcal =
                round(calories * 10.0) / 10.0,
            met = result.met,
            activityLabel = result.label,
            weightKg = weightKg,
            durationMinutes = durationMinutes
        )
    }

    fun suggestCategory(
        workoutName: String
    ): String? {

        val name = normalize(workoutName)

        return when {
            name.containsAny(
                "深蹲", "硬舉", "臥推", "肩推",
                "划船", "引體向上", "伏地挺身",
                "重量訓練", "重訓"
            ) -> "重量訓練"

            name.containsAny(
                "跑", "走", "健走", "單車",
                "自行車", "游泳", "跳繩",
                "樓梯", "有氧", "hiit",
                "高強度間歇", "登山", "舞蹈"
            ) -> "有氧運動"

            name.containsAny(
                "羽球", "籃球", "足球",
                "網球", "桌球", "排球", "棒球"
            ) -> "球類運動"

            name.containsAny(
                "瑜伽", "伸展", "皮拉提斯"
            ) -> "伸展／瑜伽"

            name.containsAny(
                "家事", "打掃", "園藝"
            ) -> "日常活動"

            else -> null
        }
    }

    fun suggestBodyPart(
        workoutName: String
    ): String? {

        val name = normalize(workoutName)

        return when {
            name.containsAny(
                "臥推", "伏地挺身", "胸推"
            ) -> "胸"

            name.containsAny(
                "硬舉", "划船", "引體向上", "下拉"
            ) -> "背"

            name.containsAny(
                "肩推", "側平舉", "肩"
            ) -> "肩"

            name.containsAny(
                "彎舉", "三頭", "二頭", "手臂"
            ) -> "手臂"

            name.containsAny(
                "捲腹", "棒式", "核心", "仰臥起坐"
            ) -> "核心"

            name.containsAny(
                "深蹲", "腿推", "弓箭步", "腿"
            ) -> "腿"

            name.containsAny(
                "臀推", "臀橋", "臀"
            ) -> "臀"

            suggestCategory(workoutName) ==
                    "有氧運動" -> "有氧／心肺"

            suggestCategory(workoutName) ==
                    "球類運動" -> "全身"

            suggestCategory(workoutName) ==
                    "伸展／瑜伽" -> "全身"

            else -> null
        }
    }

    private fun resolveMet(
        bodyWeightKg: Double,
        workoutName: String,
        category: String,
        durationMinutes: Int,
        sets: Int?,
        reps: Int?,
        liftedWeightKg: Double?,
        distanceKm: Double?
    ): MetResult {

        val name = normalize(workoutName)

        val speedKmh =
            distanceKm
                ?.takeIf { it > 0.0 }
                ?.let {
                    it / (durationMinutes / 60.0)
                }

        return when {
            name.containsAny(
                "hiit", "高強度間歇"
            ) -> {
                MetResult(
                    8.0,
                    "高強度間歇訓練"
                )
            }

            name.containsAny("跳繩") -> {
                MetResult(
                    11.0,
                    "跳繩"
                )
            }

            name.containsAny(
                "跑步", "慢跑", "jog", "running"
            ) -> {
                runningMet(speedKmh)
            }

            name.containsAny(
                "快走", "健走", "走路",
                "步行", "walking"
            ) -> {
                walkingMet(speedKmh)
            }

            name.containsAny(
                "自行車", "單車", "騎車", "cycling"
            ) -> {
                cyclingMet(speedKmh)
            }

            name.containsAny("游泳") -> {
                MetResult(8.0, "游泳")
            }

            name.containsAny(
                "爬樓梯", "樓梯"
            ) -> {
                MetResult(8.8, "爬樓梯")
            }

            name.containsAny(
                "登山", "爬山"
            ) -> {
                MetResult(6.0, "登山")
            }

            name.containsAny(
                "舞蹈", "跳舞"
            ) -> {
                MetResult(6.0, "舞蹈")
            }

            name.containsAny("籃球") -> {
                MetResult(8.0, "籃球")
            }

            name.containsAny("足球") -> {
                MetResult(7.0, "足球")
            }

            name.containsAny("網球") -> {
                MetResult(7.3, "網球")
            }

            name.containsAny("羽球") -> {
                MetResult(5.5, "羽球")
            }

            name.containsAny("桌球") -> {
                MetResult(4.0, "桌球")
            }

            name.containsAny("排球") -> {
                MetResult(4.0, "排球")
            }

            name.containsAny("棒球") -> {
                MetResult(5.0, "棒球")
            }

            name.containsAny("瑜伽") -> {
                MetResult(2.5, "瑜伽")
            }

            name.containsAny("皮拉提斯") -> {
                MetResult(3.0, "皮拉提斯")
            }

            name.containsAny("伸展") -> {
                MetResult(2.3, "伸展")
            }

            category == "重量訓練" ||
                    suggestCategory(workoutName) ==
                    "重量訓練" -> {
                strengthTrainingMet(
                    bodyWeightKg = bodyWeightKg,
                    sets = sets,
                    reps = reps,
                    liftedWeightKg =
                        liftedWeightKg
                )
            }

            category == "有氧運動" -> {
                MetResult(
                    6.0,
                    "一般有氧運動"
                )
            }

            category == "球類運動" -> {
                MetResult(
                    6.0,
                    "一般球類運動"
                )
            }

            category == "伸展／瑜伽" -> {
                MetResult(
                    2.5,
                    "伸展或瑜伽"
                )
            }

            category == "日常活動" -> {
                MetResult(
                    3.0,
                    "一般日常活動"
                )
            }

            else -> {
                MetResult(
                    4.0,
                    "一般運動"
                )
            }
        }
    }

    private fun runningMet(
        speedKmh: Double?
    ): MetResult {

        return when {
            speedKmh == null -> {
                MetResult(8.3, "慢跑")
            }

            speedKmh >= 12.0 -> {
                MetResult(
                    11.5,
                    "跑步（約 ${oneDecimal(speedKmh)} km/h）"
                )
            }

            speedKmh >= 10.0 -> {
                MetResult(
                    10.0,
                    "跑步（約 ${oneDecimal(speedKmh)} km/h）"
                )
            }

            speedKmh >= 8.0 -> {
                MetResult(
                    8.3,
                    "慢跑（約 ${oneDecimal(speedKmh)} km/h）"
                )
            }

            speedKmh >= 6.4 -> {
                MetResult(
                    6.0,
                    "輕鬆慢跑（約 ${oneDecimal(speedKmh)} km/h）"
                )
            }

            else -> {
                MetResult(
                    4.5,
                    "走跑交替（約 ${oneDecimal(speedKmh)} km/h）"
                )
            }
        }
    }

    private fun walkingMet(
        speedKmh: Double?
    ): MetResult {

        return when {
            speedKmh == null -> {
                MetResult(3.8, "快走")
            }

            speedKmh >= 6.4 -> {
                MetResult(
                    5.0,
                    "快速健走（約 ${oneDecimal(speedKmh)} km/h）"
                )
            }

            speedKmh >= 4.8 -> {
                MetResult(
                    3.8,
                    "快走（約 ${oneDecimal(speedKmh)} km/h）"
                )
            }

            else -> {
                MetResult(
                    3.0,
                    "步行（約 ${oneDecimal(speedKmh)} km/h）"
                )
            }
        }
    }

    private fun cyclingMet(
        speedKmh: Double?
    ): MetResult {

        return when {
            speedKmh == null -> {
                MetResult(
                    6.8,
                    "騎自行車"
                )
            }

            speedKmh >= 25.0 -> {
                MetResult(
                    10.0,
                    "快速騎自行車（約 ${oneDecimal(speedKmh)} km/h）"
                )
            }

            speedKmh >= 19.0 -> {
                MetResult(
                    8.0,
                    "中高強度騎自行車（約 ${oneDecimal(speedKmh)} km/h）"
                )
            }

            speedKmh >= 16.0 -> {
                MetResult(
                    6.8,
                    "騎自行車（約 ${oneDecimal(speedKmh)} km/h）"
                )
            }

            else -> {
                MetResult(
                    4.0,
                    "輕鬆騎自行車（約 ${oneDecimal(speedKmh)} km/h）"
                )
            }
        }
    }

    private fun strengthTrainingMet(
        bodyWeightKg: Double,
        sets: Int?,
        reps: Int?,
        liftedWeightKg: Double?
    ): MetResult {

        val totalRepetitions =
            if (
                sets != null &&
                reps != null
            ) {
                sets * reps
            } else {
                null
            }

        val relativeLoad =
            liftedWeightKg
                ?.takeIf {
                    it > 0.0
                }
                ?.div(bodyWeightKg)

        return when {
            sets != null &&
                    sets >= 5 ||
                    totalRepetitions != null &&
                    totalRepetitions >= 60 ||
                    relativeLoad != null &&
                    relativeLoad >= 0.75 -> {
                MetResult(
                    6.0,
                    "高強度重量訓練"
                )
            }

            relativeLoad != null &&
                    relativeLoad >= 0.25 ||
                    sets != null &&
                    sets >= 3 ||
                    totalRepetitions != null &&
                    totalRepetitions >= 24 -> {
                MetResult(
                    4.5,
                    "中等強度重量訓練"
                )
            }

            else -> {
                MetResult(
                    3.5,
                    "一般重量訓練"
                )
            }
        }
    }

    private fun normalize(
        value: String
    ): String {
        return value
            .lowercase(Locale.ROOT)
            .replace(" ", "")
    }

    private fun String.containsAny(
        vararg keywords: String
    ): Boolean {
        return keywords.any {
            contains(it)
        }
    }

    private fun oneDecimal(
        value: Double
    ): String {
        return String.format(
            Locale.TAIWAN,
            "%.1f",
            value
        )
    }

    private data class MetResult(
        val met: Double,
        val label: String
    )
}
