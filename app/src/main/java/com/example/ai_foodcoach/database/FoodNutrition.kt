package com.example.ai_foodcoach.data

import java.util.Locale

data class FoodNutrition(
    val foodId: Int,
    val name: String,
    val tfdaName: String?,
    val unit: String,
    val caloriesKcal: Double?,
    val proteinG: Double?,
    val fatG: Double?,
    val carbsG: Double?,
    val fiberG: Double?,
    val vitaminAUgRe: Double?,
    val vitaminDUg: Double?,
    val vitaminEMg: Double?,
    val vitaminK1Ug: Double?,
    val vitaminCMg: Double?,
    val vitaminB1Mg: Double?,
    val vitaminB2Mg: Double?,
    val niacinMg: Double?,
    val vitaminB6Mg: Double?,
    val vitaminB12Ug: Double?,
    val sodiumMg: Double?,
    val potassiumMg: Double?
) {

    val displayName: String
        get() = tfdaName
            ?.takeIf { it.isNotBlank() }
            ?: name

    fun toNutritionText(confidence: Double): String {
        val confidencePercent =
            if (confidence <= 1.0) confidence * 100.0 else confidence

        return buildString {
            appendLine(displayName)
            appendLine("信心值：${formatNumber(confidencePercent)}%")
            appendLine("單位：${unit.ifBlank { "100g" }}")
            appendLine("熱量：${formatNutrient(caloriesKcal, "kcal")}")
            appendLine("蛋白質：${formatNutrient(proteinG, "g")}")
            appendLine("脂肪：${formatNutrient(fatG, "g")}")
            appendLine("碳水：${formatNutrient(carbsG, "g")}")
            appendLine("膳食纖維：${formatNutrient(fiberG, "g")}")
            appendLine("維生素 A：${formatNutrient(vitaminAUgRe, "μg RE")}")
            appendLine("維生素 D：${formatNutrient(vitaminDUg, "μg")}")
            appendLine("維生素 E：${formatNutrient(vitaminEMg, "mg")}")
            appendLine("維生素 K1：${formatNutrient(vitaminK1Ug, "μg")}")
            appendLine("維生素 C：${formatNutrient(vitaminCMg, "mg")}")
            appendLine("維生素 B1：${formatNutrient(vitaminB1Mg, "mg")}")
            appendLine("維生素 B2：${formatNutrient(vitaminB2Mg, "mg")}")
            appendLine("菸鹼素：${formatNutrient(niacinMg, "mg NE")}")
            appendLine("維生素 B6：${formatNutrient(vitaminB6Mg, "mg")}")
            appendLine("維生素 B12：${formatNutrient(vitaminB12Ug, "μg")}")
            appendLine("鈉：${formatNutrient(sodiumMg, "mg")}")
            append("鉀：${formatNutrient(potassiumMg, "mg")}")
        }
    }

    private fun formatNutrient(value: Double?, unitText: String): String {
        return if (value == null) {
            "無資料"
        } else {
            "${formatNumber(value)} $unitText"
        }
    }

    private fun formatNumber(value: Double): String {
        return String.format(Locale.TAIWAN, "%.2f", value)
    }
}