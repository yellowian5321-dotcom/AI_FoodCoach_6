
package com.example.ai_foodcoach.health

import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import com.example.ai_foodcoach.database.ChatDatabaseHelper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 從 APP 的 test1.db 讀取三高健康資料，
 * 整理成可以加入 Gemini 提示詞的文字。
 *
 * 不會修改或刪除資料。
 */
class ThreeHighsAiContextReader(
    private val databaseHelper: ChatDatabaseHelper
) {

    private val dateFormat = SimpleDateFormat(
        "yyyy/MM/dd HH:mm",
        Locale.TAIWAN
    )

    fun buildContext(userId: Long): String {
        require(userId > 0L) {
            "使用者編號無效"
        }

        val db = databaseHelper.readableDatabase

        return buildString {
            appendLine("【APP 本機三高健康資料】")
            appendLine(
                "以下內容來自 SQLite 實際紀錄，" +
                        "不是 AI 推測的數據。"
            )
            appendLine()

            appendLine(readHealthConditions(db, userId))
            appendLine()

            appendLine(readBloodPressure(db, userId))
            appendLine()

            appendLine(readBloodGlucose(db, userId))
            appendLine()

            appendLine(readBloodLipids(db, userId))
            appendLine()

            appendLine("【三高資料使用注意事項】")
            appendLine("1. 不可虛構未記錄的血壓、血糖或血脂數值。")
            appendLine("2. 未填寫疾病設定，不代表已確認沒有疾病。")
            appendLine("3. 測量紀錄不等於醫師的正式診斷。")
            appendLine("4. 血糖必須考慮空腹、飯前或飯後等測量情境。")
            appendLine("5. 血脂的不同指標必須分開分析。")
            appendLine("6. 依據實際資料提供安全的飲食與運動建議。")
            appendLine("7. 不可自行要求使用者停藥、改藥或調整劑量。")
            appendLine("8. 資料不足時直接說明，避免做出診斷。")
            appendLine("9. 若數值或症狀可能需要緊急醫療評估，提醒及時就醫。")
        }.trim()
    }

    // ============================================
    // 檢查資料表是否存在
    // ============================================

    private fun tableExists(
        db: SQLiteDatabase,
        tableName: String
    ): Boolean {

        db.rawQuery(
            """
            SELECT name
            FROM sqlite_master
            WHERE type = 'table'
              AND name = ?
            LIMIT 1
            """.trimIndent(),
            arrayOf(tableName)
        ).use { cursor ->

            return cursor.moveToFirst()
        }
    }

    // ============================================
    // 讀取三高疾病設定
    // ============================================

    private fun readHealthConditions(
        db: SQLiteDatabase,
        userId: Long
    ): String {

        if (!tableExists(db, "user_health_conditions")) {
            return "【三高疾病設定】資料表尚未建立"
        }

        val conditions = mutableListOf<String>()

        db.rawQuery(
            """
            SELECT
                condition_code,
                condition_name,
                status
            FROM user_health_conditions
            WHERE user_id = ?
            ORDER BY condition_id ASC
            """.trimIndent(),
            arrayOf(userId.toString())
        ).use { cursor ->

            while (cursor.moveToNext()) {

                val code = cursor.getString(0).orEmpty()
                val savedName = cursor.getString(1).orEmpty()
                val status = cursor.getString(2).orEmpty()

                val name = when (code) {
                    "hypertension" -> "高血壓"
                    "diabetes" -> "高血糖／糖尿病"
                    "dyslipidemia" -> "高血脂"
                    else -> savedName.ifBlank { code }
                }

                val statusName = when (status) {
                    "diagnosed" -> "使用者填寫：已確診"
                    "suspected" -> "使用者填寫：疑似"
                    "self_reported" -> "使用者自行填報"
                    else -> "狀態未註明"
                }

                conditions.add("$name（$statusName）")
            }
        }

        val onboarding = if (
            tableExists(db, "user_health_profiles")
        ) {

            db.rawQuery(
                """
                SELECT onboarding_completed
                FROM user_health_profiles
                WHERE user_id = ?
                LIMIT 1
                """.trimIndent(),
                arrayOf(userId.toString())
            ).use { cursor ->

                if (cursor.moveToFirst()) {
                    cursor.getInt(0) == 1
                } else {
                    false
                }
            }

        } else {
            false
        }

        return buildString {
            appendLine("【三高疾病設定】")

            if (!onboarding) {
                appendLine("健康問卷：尚未確認完成")
            }

            if (conditions.isEmpty()) {
                appendLine(
                    "目前沒有三高疾病設定紀錄，" +
                            "不能據此判斷使用者沒有三高。"
                )
            } else {
                conditions.forEach {
                    appendLine("- $it")
                }
            }
        }.trimEnd()
    }

    // ============================================
    // 讀取血壓
    // ============================================

    private fun readBloodPressure(
        db: SQLiteDatabase,
        userId: Long
    ): String {

        if (!tableExists(db, "blood_pressure_logs")) {
            return "【血壓紀錄】資料表尚未建立"
        }

        val records = mutableListOf<String>()

        db.rawQuery(
            """
            SELECT
                measured_at,
                systolic_mmhg,
                diastolic_mmhg,
                pulse_bpm
            FROM blood_pressure_logs
            WHERE user_id = ?
            ORDER BY measured_at DESC, bp_id DESC
            LIMIT 15
            """.trimIndent(),
            arrayOf(userId.toString())
        ).use { cursor ->

            while (cursor.moveToNext()) {

                val time = formatTime(cursor.getLong(0))
                val systolic = cursor.getInt(1)
                val diastolic = cursor.getInt(2)

                val pulse = if (cursor.isNull(3)) {
                    "心跳未記錄"
                } else {
                    "心跳 ${cursor.getInt(3)} 次/分鐘"
                }

                records.add(
                    "$time｜血壓 $systolic/$diastolic mmHg｜$pulse"
                )
            }
        }

        return formatRecords(
            title = "血壓紀錄",
            unitDescription = "收縮壓／舒張壓，單位 mmHg",
            records = records
        )
    }

    // ============================================
    // 讀取血糖
    // ============================================

    private fun readBloodGlucose(
        db: SQLiteDatabase,
        userId: Long
    ): String {

        if (!tableExists(db, "blood_glucose_logs")) {
            return "【血糖紀錄】資料表尚未建立"
        }

        val records = mutableListOf<String>()

        db.rawQuery(
            """
            SELECT
                measured_at,
                glucose_mg_dl,
                measurement_context,
                minutes_after_meal
            FROM blood_glucose_logs
            WHERE user_id = ?
            ORDER BY measured_at DESC, glucose_id DESC
            LIMIT 15
            """.trimIndent(),
            arrayOf(userId.toString())
        ).use { cursor ->

            while (cursor.moveToNext()) {

                val time = formatTime(cursor.getLong(0))
                val glucose = formatNumber(
                    cursor.getDouble(1)
                )

                val context = when (
                    cursor.getString(2).orEmpty()
                ) {
                    "fasting" -> "空腹"
                    "pre_meal" -> "飯前"
                    "post_meal" -> "飯後"
                    "bedtime" -> "睡前"
                    "random" -> "隨機測量"
                    else -> "測量情境未註明"
                }

                val afterMeal = if (
                    !cursor.isNull(3) &&
                    cursor.getString(2) == "post_meal"
                ) {
                    "｜飯後 ${cursor.getInt(3)} 分鐘"
                } else {
                    ""
                }

                records.add(
                    "$time｜血糖 $glucose mg/dL｜$context$afterMeal"
                )
            }
        }

        return formatRecords(
            title = "血糖紀錄",
            unitDescription = "單位 mg/dL，分析時應考慮測量情境",
            records = records
        )
    }

    // ============================================
    // 讀取血脂
    // ============================================

    private fun readBloodLipids(
        db: SQLiteDatabase,
        userId: Long
    ): String {

        if (!tableExists(db, "blood_lipid_logs")) {
            return "【血脂紀錄】資料表尚未建立"
        }

        val records = mutableListOf<String>()

        db.rawQuery(
            """
            SELECT
                measured_at,
                total_cholesterol_mg_dl,
                triglycerides_mg_dl,
                ldl_cholesterol_mg_dl,
                hdl_cholesterol_mg_dl,
                fasting_status
            FROM blood_lipid_logs
            WHERE user_id = ?
            ORDER BY measured_at DESC, lipid_id DESC
            LIMIT 15
            """.trimIndent(),
            arrayOf(userId.toString())
        ).use { cursor ->

            while (cursor.moveToNext()) {

                val details = mutableListOf<String>()

                fun addValue(
                    index: Int,
                    label: String
                ) {
                    if (!cursor.isNull(index)) {
                        details.add(
                            "$label ${formatNumber(cursor.getDouble(index))} mg/dL"
                        )
                    }
                }

                addValue(1, "總膽固醇")
                addValue(2, "三酸甘油酯")
                addValue(3, "LDL")
                addValue(4, "HDL")

                val fasting = when (
                    cursor.getString(5).orEmpty()
                ) {
                    "fasting" -> "空腹抽血"
                    "non_fasting" -> "非空腹抽血"
                    else -> "空腹狀態不明"
                }

                records.add(
                    "${formatTime(cursor.getLong(0))}｜" +
                            details.joinToString("｜") +
                            "｜$fasting"
                )
            }
        }

        return formatRecords(
            title = "血脂紀錄",
            unitDescription = "總膽固醇、三酸甘油酯、LDL、HDL",
            records = records
        )
    }

    // ============================================
    // 共用格式
    // ============================================

    private fun formatRecords(
        title: String,
        unitDescription: String,
        records: List<String>
    ): String {

        return buildString {
            appendLine("【$title】")
            appendLine(unitDescription)

            if (records.isEmpty()) {
                appendLine(
                    "目前沒有實際測量紀錄，" +
                            "不得假設數值正常或異常。"
                )
            } else {
                appendLine(
                    "以下為最近 ${records.size} 筆紀錄，依時間由新到舊："
                )

                records.forEach { record ->
                    appendLine("- $record")
                }
            }
        }.trimEnd()
    }

    private fun formatTime(
        unixSeconds: Long
    ): String {

        return dateFormat.format(
            Date(unixSeconds * 1000L)
        )
    }

    private fun formatNumber(value: Double): String {

        return if (value % 1.0 == 0.0) {
            value.toInt().toString()
        } else {
            String.format(
                Locale.TAIWAN,
                "%.1f",
                value
            )
        }
    }
}
