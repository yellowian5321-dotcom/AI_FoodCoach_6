
package com.example.ai_foodcoach.health

/**
 * 使用者自行填寫的健康狀況。
 * 這些設定不代表 APP 已經診斷疾病。
 */
enum class HealthCondition(
    val code: String,
    val displayName: String,
    val advice: String
) {
    HYPERTENSION(
        code = "hypertension",
        displayName = "高血壓",
        advice = "注意鈉攝取，優先建議少鹽及少加工食品。"
    ),

    DIABETES(
        code = "diabetes",
        displayName = "高血糖／糖尿病",
        advice = "注意碳水化合物份量、含糖飲料及用餐規律。"
    ),

    HYPERLIPIDEMIA(
        code = "hyperlipidemia",
        displayName = "高血脂",
        advice = "減少飽和脂肪與反式脂肪，注意油炸食品。"
    );

    companion object {

        fun fromCode(code: String): HealthCondition? {
            return entries.find { it.code == code }
        }

        fun getAdvice(
            selectedConditions: Set<HealthCondition>
        ): String {
            if (selectedConditions.isEmpty()) {
                return "依照一般健康飲食原則提供建議。"
            }

            return selectedConditions.joinToString("\n") {
                "${it.displayName}：${it.advice}"
            }
        }
    }
}
