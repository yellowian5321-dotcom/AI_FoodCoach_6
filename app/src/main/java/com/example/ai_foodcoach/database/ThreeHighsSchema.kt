
package com.example.ai_foodcoach.database

import android.database.sqlite.SQLiteDatabase

/**
 * 三高健康資料庫結構
 *
 * 功能：
 * 1. 自動建立血壓紀錄表
 * 2. 自動建立血糖紀錄表
 * 3. 自動建立血脂紀錄表
 * 4. 建立三高疾病設定
 * 5. 建立健康問卷資料
 * 6. 建立飲食及運動限制資料
 * 7. 建立健康提醒紀錄
 * 8. 建立 AI 健康摘要
 *
 * 使用 CREATE TABLE IF NOT EXISTS，
 * 不會刪除已存在的資料。
 */
object ThreeHighsSchema {

    fun ensureTables(db: SQLiteDatabase) {

        // ========================================
        // 1. 高血壓紀錄
        // ========================================

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS blood_pressure_logs (
                bp_id INTEGER PRIMARY KEY AUTOINCREMENT,

                user_id INTEGER NOT NULL
                    REFERENCES user_accounts(user_id)
                    ON DELETE CASCADE,

                measured_at INTEGER NOT NULL
                    DEFAULT (strftime('%s','now')),

                systolic_mmhg INTEGER NOT NULL
                    CHECK(systolic_mmhg BETWEEN 40 AND 300),

                diastolic_mmhg INTEGER NOT NULL
                    CHECK(diastolic_mmhg BETWEEN 20 AND 200),

                pulse_bpm INTEGER
                    CHECK(
                        pulse_bpm IS NULL OR
                        pulse_bpm BETWEEN 20 AND 250
                    ),

                source TEXT NOT NULL DEFAULT 'manual',

                note TEXT,

                created_at INTEGER NOT NULL
                    DEFAULT (strftime('%s','now')),

                CHECK(systolic_mmhg > diastolic_mmhg)
            )
            """.trimIndent()
        )

        // ========================================
        // 2. 高血糖／糖尿病紀錄
        // ========================================

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS blood_glucose_logs (
                glucose_id INTEGER PRIMARY KEY AUTOINCREMENT,

                user_id INTEGER NOT NULL
                    REFERENCES user_accounts(user_id)
                    ON DELETE CASCADE,

                measured_at INTEGER NOT NULL
                    DEFAULT (strftime('%s','now')),

                glucose_mg_dl REAL NOT NULL
                    CHECK(
                        glucose_mg_dl > 0 AND
                        glucose_mg_dl < 1500
                    ),

                measurement_context TEXT NOT NULL
                    DEFAULT 'unspecified'
                    CHECK(
                        measurement_context IN (
                            'fasting',
                            'pre_meal',
                            'post_meal',
                            'bedtime',
                            'random',
                            'unspecified'
                        )
                    ),

                minutes_after_meal INTEGER
                    CHECK(
                        minutes_after_meal IS NULL OR
                        minutes_after_meal BETWEEN 0 AND 480
                    ),

                source TEXT NOT NULL DEFAULT 'manual',

                note TEXT,

                created_at INTEGER NOT NULL
                    DEFAULT (strftime('%s','now'))
            )
            """.trimIndent()
        )

        // ========================================
        // 3. 高血脂紀錄
        // ========================================

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS blood_lipid_logs (
                lipid_id INTEGER PRIMARY KEY AUTOINCREMENT,

                user_id INTEGER NOT NULL
                    REFERENCES user_accounts(user_id)
                    ON DELETE CASCADE,

                measured_at INTEGER NOT NULL
                    DEFAULT (strftime('%s','now')),

                total_cholesterol_mg_dl REAL
                    CHECK(
                        total_cholesterol_mg_dl IS NULL OR
                        total_cholesterol_mg_dl BETWEEN 0 AND 1000
                    ),

                triglycerides_mg_dl REAL
                    CHECK(
                        triglycerides_mg_dl IS NULL OR
                        triglycerides_mg_dl BETWEEN 0 AND 3000
                    ),

                ldl_cholesterol_mg_dl REAL
                    CHECK(
                        ldl_cholesterol_mg_dl IS NULL OR
                        ldl_cholesterol_mg_dl BETWEEN 0 AND 1000
                    ),

                hdl_cholesterol_mg_dl REAL
                    CHECK(
                        hdl_cholesterol_mg_dl IS NULL OR
                        hdl_cholesterol_mg_dl BETWEEN 0 AND 300
                    ),

                fasting_status TEXT NOT NULL
                    DEFAULT 'unknown'
                    CHECK(
                        fasting_status IN (
                            'fasting',
                            'non_fasting',
                            'unknown'
                        )
                    ),

                source TEXT NOT NULL DEFAULT 'manual',

                note TEXT,

                created_at INTEGER NOT NULL
                    DEFAULT (strftime('%s','now')),

                CHECK(
                    total_cholesterol_mg_dl IS NOT NULL OR
                    triglycerides_mg_dl IS NOT NULL OR
                    ldl_cholesterol_mg_dl IS NOT NULL OR
                    hdl_cholesterol_mg_dl IS NOT NULL
                )
            )
            """.trimIndent()
        )

        // ========================================
        // 4. 使用者三高疾病設定
        // ========================================

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS user_health_conditions (
                condition_id INTEGER PRIMARY KEY AUTOINCREMENT,

                user_id INTEGER NOT NULL
                    REFERENCES user_accounts(user_id)
                    ON DELETE CASCADE,

                condition_code TEXT NOT NULL
                    CHECK(
                        condition_code IN (
                            'hypertension',
                            'diabetes',
                            'dyslipidemia'
                        )
                    ),

                condition_name TEXT NOT NULL,

                status TEXT NOT NULL DEFAULT 'self_reported'
                    CHECK(
                        status IN (
                            'self_reported',
                            'diagnosed',
                            'suspected'
                        )
                    ),

                diagnosed_at INTEGER,

                note TEXT,

                created_at INTEGER NOT NULL
                    DEFAULT (strftime('%s','now')),

                UNIQUE(
                    user_id,
                    condition_code,
                    condition_name
                )
            )
            """.trimIndent()
        )

        // ========================================
        // 5. 健康問卷設定
        // ========================================

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS user_health_profiles (
                user_id INTEGER PRIMARY KEY
                    REFERENCES user_accounts(user_id)
                    ON DELETE CASCADE,

                onboarding_completed INTEGER NOT NULL
                    DEFAULT 0
                    CHECK(onboarding_completed IN (0,1)),

                diagnosis_confirmed INTEGER NOT NULL
                    DEFAULT 0
                    CHECK(diagnosis_confirmed IN (0,1)),

                health_status_note TEXT,

                data_consent_at INTEGER,

                updated_at INTEGER NOT NULL
                    DEFAULT (strftime('%s','now'))
            )
            """.trimIndent()
        )

        // ========================================
        // 6. 飲食與運動限制
        // ========================================

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS user_health_preferences (
                user_id INTEGER PRIMARY KEY
                    REFERENCES user_accounts(user_id)
                    ON DELETE CASCADE,

                allergies_json TEXT NOT NULL DEFAULT '[]',

                avoid_foods_json TEXT NOT NULL DEFAULT '[]',

                diet_preferences_json TEXT NOT NULL DEFAULT '[]',

                exercise_limitations_json TEXT NOT NULL DEFAULT '[]',

                additional_notes TEXT,

                updated_at INTEGER NOT NULL
                    DEFAULT (strftime('%s','now'))
            )
            """.trimIndent()
        )

        // ========================================
        // 7. 健康異常提醒紀錄
        // ========================================

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS health_alerts (
                alert_id INTEGER PRIMARY KEY AUTOINCREMENT,

                user_id INTEGER NOT NULL
                    REFERENCES user_accounts(user_id)
                    ON DELETE CASCADE,

                alert_type TEXT NOT NULL,

                severity TEXT NOT NULL DEFAULT 'info'
                    CHECK(
                        severity IN (
                            'info',
                            'warning',
                            'urgent'
                        )
                    ),

                title TEXT NOT NULL,

                message TEXT NOT NULL,

                source_table TEXT,

                source_record_id INTEGER,

                triggered_at INTEGER NOT NULL
                    DEFAULT (strftime('%s','now')),

                is_read INTEGER NOT NULL DEFAULT 0
                    CHECK(is_read IN (0,1)),

                read_at INTEGER,

                rule_version TEXT
            )
            """.trimIndent()
        )

        // ========================================
        // 8. AI 健康分析摘要
        // ========================================

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS ai_health_summaries (
                summary_id INTEGER PRIMARY KEY AUTOINCREMENT,

                user_id INTEGER NOT NULL
                    REFERENCES user_accounts(user_id)
                    ON DELETE CASCADE,

                period_start INTEGER NOT NULL,

                period_end INTEGER NOT NULL,

                summary_text TEXT NOT NULL,

                model_name TEXT,

                generated_at INTEGER NOT NULL
                    DEFAULT (strftime('%s','now'))
            )
            """.trimIndent()
        )

        // ========================================
        // 9. 查詢加速索引
        // ========================================

        db.execSQL(
            """
            CREATE INDEX IF NOT EXISTS
                idx_bp_user_time
            ON blood_pressure_logs (
                user_id,
                measured_at DESC
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE INDEX IF NOT EXISTS
                idx_glucose_user_time
            ON blood_glucose_logs (
                user_id,
                measured_at DESC
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE INDEX IF NOT EXISTS
                idx_lipid_user_time
            ON blood_lipid_logs (
                user_id,
                measured_at DESC
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE INDEX IF NOT EXISTS
                idx_health_conditions_user
            ON user_health_conditions (
                user_id
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE INDEX IF NOT EXISTS
                idx_health_alerts_user_time
            ON health_alerts (
                user_id,
                triggered_at DESC
            )
            """.trimIndent()
        )
    }
}
