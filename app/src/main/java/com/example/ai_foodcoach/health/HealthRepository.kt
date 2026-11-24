
package com.example.ai_foodcoach.health

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.example.ai_foodcoach.database.ChatDatabaseHelper

class HealthRepository(context: Context) {

    private val databaseHelper =
        ChatDatabaseHelper(context.applicationContext)

    data class HealthProfile(
        val completed: Boolean,
        val conditions: Set<HealthCondition>,
        val uncertain: Boolean
    )

    init {
        createHealthTables()
    }

    private fun createHealthTables() {
        val db = databaseHelper.writableDatabase

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS user_health_profiles (
                user_id INTEGER PRIMARY KEY,
                onboarding_completed INTEGER NOT NULL DEFAULT 0,
                diagnosis_confirmed INTEGER NOT NULL DEFAULT 0,
                health_status_note TEXT,
                data_consent_at INTEGER,
                updated_at INTEGER NOT NULL
                    DEFAULT (strftime('%s','now')),
                FOREIGN KEY(user_id)
                    REFERENCES user_accounts(user_id)
                    ON DELETE CASCADE
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS user_health_conditions (
                condition_id INTEGER PRIMARY KEY AUTOINCREMENT,
                user_id INTEGER NOT NULL,
                condition_code TEXT NOT NULL,
                condition_name TEXT NOT NULL,
                status TEXT NOT NULL DEFAULT 'self_reported',
                diagnosed_at INTEGER,
                note TEXT,
                created_at INTEGER NOT NULL
                    DEFAULT (strftime('%s','now')),
                UNIQUE(user_id, condition_code, condition_name),
                FOREIGN KEY(user_id)
                    REFERENCES user_accounts(user_id)
                    ON DELETE CASCADE
            )
            """.trimIndent()
        )
    }

    /*
     * 對應原本擴充版 SQLite 的疾病代碼
     */
    private fun databaseCode(
        condition: HealthCondition
    ): String {
        return when (condition) {
            HealthCondition.HYPERTENSION ->
                "hypertension"

            HealthCondition.DIABETES ->
                "diabetes"

            HealthCondition.HYPERLIPIDEMIA ->
                "dyslipidemia"
        }
    }

    private fun conditionFromDatabase(
        code: String
    ): HealthCondition? {
        return when (code) {
            "hypertension" ->
                HealthCondition.HYPERTENSION

            "diabetes", "hyperglycemia" ->
                HealthCondition.DIABETES

            "dyslipidemia", "hyperlipidemia" ->
                HealthCondition.HYPERLIPIDEMIA

            else -> null
        }
    }

    /*
     * 儲存使用者的疾病設定
     */
    fun saveHealthProfile(
        selectedConditions: Set<HealthCondition>,
        uncertain: Boolean = false
    ) {
        require(!uncertain || selectedConditions.isEmpty()) {
            "不確定時不可同時選擇已知疾病"
        }

        val db = databaseHelper.writableDatabase
        val userId = databaseHelper.getOrCreateLocalUserId()

        db.beginTransaction()

        try {
            val profileValues = ContentValues().apply {
                put("user_id", userId)
                put("onboarding_completed", 1)
                put("diagnosis_confirmed", 0)
                put(
                    "health_status_note",
                    if (uncertain) "unsure" else "self_reported"
                )
                put(
                    "updated_at",
                    System.currentTimeMillis() / 1000L
                )
            }

            db.insertWithOnConflict(
                "user_health_profiles",
                null,
                profileValues,
                SQLiteDatabase.CONFLICT_REPLACE
            )

            db.delete(
                "user_health_conditions",
                "user_id = ?",
                arrayOf(userId.toString())
            )

            selectedConditions.forEach { condition ->
                val values = ContentValues().apply {
                    put("user_id", userId)
                    put(
                        "condition_code",
                        databaseCode(condition)
                    )
                    put(
                        "condition_name",
                        condition.displayName
                    )
                    put("status", "self_reported")
                }

                db.insertOrThrow(
                    "user_health_conditions",
                    null,
                    values
                )
            }

            db.setTransactionSuccessful()

        } finally {
            db.endTransaction()
        }
    }

    /*
     * 讀取使用者的疾病設定
     */
    fun getHealthProfile(): HealthProfile {
        val db = databaseHelper.readableDatabase
        val userId = databaseHelper.getOrCreateLocalUserId()

        var completed = false
        var uncertain = false

        db.rawQuery(
            """
            SELECT onboarding_completed, health_status_note
            FROM user_health_profiles
            WHERE user_id = ?
            """.trimIndent(),
            arrayOf(userId.toString())
        ).use { cursor ->
            if (cursor.moveToFirst()) {
                completed = cursor.getInt(0) == 1
                uncertain = cursor.getString(1) == "unsure"
            }
        }

        val conditions = mutableSetOf<HealthCondition>()

        db.rawQuery(
            """
            SELECT condition_code
            FROM user_health_conditions
            WHERE user_id = ?
            """.trimIndent(),
            arrayOf(userId.toString())
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val condition =
                    conditionFromDatabase(cursor.getString(0))

                if (condition != null) {
                    conditions.add(condition)
                }
            }
        }

        return HealthProfile(
            completed = completed,
            conditions = conditions,
            uncertain = uncertain
        )
    }

    /*
     * 判斷使用者是否完成初次健康問卷
     */
    fun isOnboardingCompleted(): Boolean {
        return getHealthProfile().completed
    }

    /*
     * 取得疾病名稱
     */
    fun getConditionNames(): String {
        val profile = getHealthProfile()

        if (!profile.completed) {
            return "尚未填寫健康狀況"
        }

        if (profile.uncertain) {
            return "不確定健康狀況"
        }

        if (profile.conditions.isEmpty()) {
            return "使用者自述沒有上述三高疾病"
        }

        return profile.conditions.joinToString("、") {
            it.displayName
        }
    }

    /*
     * 將疾病設定轉換成 AI 可以使用的文字
     */
    fun getHealthPrompt(): String {
        val profile = getHealthProfile()

        if (!profile.completed) {
            return """
                使用者尚未填寫健康問卷。
                不可假設使用者沒有疾病。
                請先詢問健康狀況。
            """.trimIndent()
        }

        if (profile.uncertain) {
            return """
                使用者表示不確定自己的健康狀況。
                不可假設使用者已確診或完全健康。
                提供一般健康建議，必要時提醒諮詢醫療人員。
            """.trimIndent()
        }

        if (profile.conditions.isEmpty()) {
            return """
                使用者自述沒有高血壓、高血糖／糖尿病或高血脂。
                目前沒有上述三高疾病的自行回報紀錄。
                這不代表已經排除所有健康問題。
                請依一般健康飲食原則提供建議。
            """.trimIndent()
        }

        val advice = HealthCondition.getAdvice(
            profile.conditions
        )

        return """
            【使用者自行回報的健康狀況】
            ${getConditionNames()}

            【飲食與運動建議方向】
            $advice

            【安全規則】
            1. 使用者自述不等於醫師確診。
            2. 必須依上述健康狀況調整飲食建議。
            3. 不可自行診斷疾病。
            4. 不可擅自要求停止用藥。
            5. 不可建議極端節食或危險運動。
            6. 不可將單次食物辨識結果視為精確數據。
            7. 個人醫囑優先於一般 AI 建議。
        """.trimIndent()
    }

    fun close() {
        databaseHelper.close()
    }
}
