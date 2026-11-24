
package com.example.ai_foodcoach.health

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import com.example.ai_foodcoach.database.ChatDatabaseHelper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ThreeHighsRepository(context: Context) {

    private val helper = ChatDatabaseHelper(
        context.applicationContext
    )

    private fun userId(): Long {
        return helper.getOrCreateLocalUserId()
    }

    data class HealthRecord(
        val title: String,
        val value: String,
        val time: Long
    )

    // 時間單位使用 Unix 秒
    private fun currentTime(): Long {
        return System.currentTimeMillis() / 1000L
    }

    private fun save(
        table: String,
        values: ContentValues
    ): Long {
        val db = helper.writableDatabase

        return db.insertOrThrow(
            table,
            null,
            values
        )
    }

    // ============================================
    // 1. 儲存血壓
    // ============================================

    fun saveBloodPressure(
        systolic: Int,
        diastolic: Int,
        pulse: Int? = null
    ): Long {

        require(systolic in 40..300) {
            "收縮壓超出可輸入範圍"
        }

        require(diastolic in 20..200) {
            "舒張壓超出可輸入範圍"
        }

        require(systolic > diastolic) {
            "收縮壓必須大於舒張壓"
        }

        require(pulse == null || pulse in 20..250) {
            "心跳超出可輸入範圍"
        }

        val values = ContentValues().apply {
            put("user_id", userId())
            put("measured_at", currentTime())
            put("systolic_mmhg", systolic)
            put("diastolic_mmhg", diastolic)

            if (pulse != null) {
                put("pulse_bpm", pulse)
            }

            put("source", "manual")
        }

        return save("blood_pressure_logs", values)
    }

    // ============================================
    // 2. 儲存血糖
    // ============================================

    fun saveBloodGlucose(
        glucose: Double,
        measurementContext: String,
        minutesAfterMeal: Int? = null
    ): Long {

        require(glucose > 0 && glucose < 1500) {
            "血糖數值超出可輸入範圍"
        }

        val contexts = setOf(
            "fasting",
            "pre_meal",
            "post_meal",
            "bedtime",
            "random",
            "unspecified"
        )

        require(measurementContext in contexts) {
            "血糖測量情境不正確"
        }

        require(
            minutesAfterMeal == null ||
                    minutesAfterMeal in 0..480
        ) {
            "飯後時間超出可輸入範圍"
        }

        val values = ContentValues().apply {
            put("user_id", userId())
            put("measured_at", currentTime())
            put("glucose_mg_dl", glucose)
            put(
                "measurement_context",
                measurementContext
            )

            if (
                measurementContext == "post_meal" &&
                minutesAfterMeal != null
            ) {
                put("minutes_after_meal", minutesAfterMeal)
            }

            put("source", "manual")
        }

        return save("blood_glucose_logs", values)
    }

    // ============================================
    // 3. 儲存血脂
    // ============================================

    fun saveBloodLipids(
        totalCholesterol: Double?,
        triglycerides: Double?,
        ldl: Double?,
        hdl: Double?,
        fastingStatus: String
    ): Long {

        require(
            listOf(
                totalCholesterol,
                triglycerides,
                ldl,
                hdl
            ).any { it != null }
        ) {
            "至少需要輸入一項血脂數值"
        }

        require(
            totalCholesterol == null ||
                    totalCholesterol in 0.0..1000.0
        )

        require(
            triglycerides == null ||
                    triglycerides in 0.0..3000.0
        )

        require(
            ldl == null ||
                    ldl in 0.0..1000.0
        )

        require(
            hdl == null ||
                    hdl in 0.0..300.0
        )

        require(
            fastingStatus in setOf(
                "fasting",
                "non_fasting",
                "unknown"
            )
        )

        val values = ContentValues().apply {
            put("user_id", userId())
            put("measured_at", currentTime())

            if (totalCholesterol != null) {
                put(
                    "total_cholesterol_mg_dl",
                    totalCholesterol
                )
            }

            if (triglycerides != null) {
                put(
                    "triglycerides_mg_dl",
                    triglycerides
                )
            }

            if (ldl != null) {
                put("ldl_cholesterol_mg_dl", ldl)
            }

            if (hdl != null) {
                put("hdl_cholesterol_mg_dl", hdl)
            }

            put("fasting_status", fastingStatus)
            put("source", "manual")
        }

        return save("blood_lipid_logs", values)
    }

    // ============================================
    // 4. 讀取最新測量紀錄
    // ============================================

    private fun getRecord(
        sql: String,
        format: (Cursor) -> HealthRecord
    ): HealthRecord? {

        helper.readableDatabase.rawQuery(
            sql,
            arrayOf(userId().toString())
        ).use { cursor ->

            if (!cursor.moveToFirst()) {
                return null
            }

            return format(cursor)
        }
    }

    fun latestPressure(): HealthRecord? {

        return getRecord(
            """
            SELECT
                systolic_mmhg,
                diastolic_mmhg,
                pulse_bpm,
                measured_at
            FROM blood_pressure_logs
            WHERE user_id = ?
            ORDER BY measured_at DESC, bp_id DESC
            LIMIT 1
            """.trimIndent()
        ) { cursor ->

            val systolic = cursor.getInt(0)
            val diastolic = cursor.getInt(1)

            val pulse = if (cursor.isNull(2)) {
                ""
            } else {
                "，心跳 ${cursor.getInt(2)} 下/分"
            }

            HealthRecord(
                title = "最新血壓",
                value = "$systolic/$diastolic mmHg$pulse",
                time = cursor.getLong(3)
            )
        }
    }

    fun latestGlucose(): HealthRecord? {

        return getRecord(
            """
            SELECT
                glucose_mg_dl,
                measurement_context,
                measured_at
            FROM blood_glucose_logs
            WHERE user_id = ?
            ORDER BY measured_at DESC, glucose_id DESC
            LIMIT 1
            """.trimIndent()
        ) { cursor ->

            val context = when (
                cursor.getString(1)
            ) {
                "fasting" -> "空腹"
                "pre_meal" -> "飯前"
                "post_meal" -> "飯後"
                "bedtime" -> "睡前"
                "random" -> "隨機"
                else -> "未註明"
            }

            HealthRecord(
                title = "最新血糖",
                value = "${cursor.getDouble(0)} mg/dL（$context）",
                time = cursor.getLong(2)
            )
        }
    }

    fun latestLipids(): HealthRecord? {

        return getRecord(
            """
            SELECT
                total_cholesterol_mg_dl,
                triglycerides_mg_dl,
                ldl_cholesterol_mg_dl,
                hdl_cholesterol_mg_dl,
                measured_at
            FROM blood_lipid_logs
            WHERE user_id = ?
            ORDER BY measured_at DESC, lipid_id DESC
            LIMIT 1
            """.trimIndent()
        ) { cursor ->

            val values = mutableListOf<String>()

            fun appendValue(index: Int, label: String) {
                if (!cursor.isNull(index)) {
                    values.add(
                        "$label ${cursor.getDouble(index)}"
                    )
                }
            }

            appendValue(0, "總膽固醇")
            appendValue(1, "三酸甘油酯")
            appendValue(2, "LDL")
            appendValue(3, "HDL")

            HealthRecord(
                title = "最新血脂",
                value = values.joinToString("、") + " mg/dL",
                time = cursor.getLong(4)
            )
        }
    }

    // ============================================
    // 5. 讀取最近歷史紀錄
    // ============================================

    fun getHistory(
        type: String,
        limit: Int = 20
    ): List<HealthRecord> {

        val sql = when (type) {
            "pressure" -> """
                SELECT systolic_mmhg, diastolic_mmhg,
                       pulse_bpm, measured_at
                FROM blood_pressure_logs
                WHERE user_id = ?
                ORDER BY measured_at DESC, bp_id DESC
                LIMIT ?
            """

            "glucose" -> """
                SELECT glucose_mg_dl,
                       measurement_context, measured_at
                FROM blood_glucose_logs
                WHERE user_id = ?
                ORDER BY measured_at DESC, glucose_id DESC
                LIMIT ?
            """

            "lipids" -> """
                SELECT total_cholesterol_mg_dl,
                       triglycerides_mg_dl,
                       ldl_cholesterol_mg_dl,
                       hdl_cholesterol_mg_dl,
                       measured_at
                FROM blood_lipid_logs
                WHERE user_id = ?
                ORDER BY measured_at DESC, lipid_id DESC
                LIMIT ?
            """

            else -> return emptyList()
        }

        val result = mutableListOf<HealthRecord>()

        helper.readableDatabase.rawQuery(
            sql.trimIndent(),
            arrayOf(
                userId().toString(),
                limit.coerceIn(1, 100).toString()
            )
        ).use { cursor ->

            while (cursor.moveToNext()) {

                val record = when (type) {

                    "pressure" -> {
                        val pulse = if (cursor.isNull(2)) {
                            ""
                        } else {
                            "，心跳 ${cursor.getInt(2)}"
                        }

                        HealthRecord(
                            "血壓",
                            "${cursor.getInt(0)}/${cursor.getInt(1)} mmHg$pulse",
                            cursor.getLong(3)
                        )
                    }

                    "glucose" -> {
                        val context = when (
                            cursor.getString(1)
                        ) {
                            "fasting" -> "空腹"
                            "pre_meal" -> "飯前"
                            "post_meal" -> "飯後"
                            "bedtime" -> "睡前"
                            "random" -> "隨機"
                            else -> "未註明"
                        }

                        HealthRecord(
                            "血糖",
                            "${cursor.getDouble(0)} mg/dL（$context）",
                            cursor.getLong(2)
                        )
                    }

                    else -> {
                        val parts = mutableListOf<String>()

                        listOf(
                            "總膽固醇",
                            "三酸甘油酯",
                            "LDL",
                            "HDL"
                        ).forEachIndexed { index, name ->
                            if (!cursor.isNull(index)) {
                                parts.add(
                                    "$name ${cursor.getDouble(index)}"
                                )
                            }
                        }

                        HealthRecord(
                            "血脂",
                            parts.joinToString("、") + " mg/dL",
                            cursor.getLong(4)
                        )
                    }
                }

                result.add(record)
            }
        }

        return result
    }

    fun formatTime(unixSeconds: Long): String {
        return SimpleDateFormat(
            "yyyy/MM/dd HH:mm",
            Locale.TAIWAN
        ).format(Date(unixSeconds * 1000L))
    }

    fun close() {
        helper.close()
    }
}
