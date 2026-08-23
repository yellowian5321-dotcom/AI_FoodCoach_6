package com.example.ai_foodcoach.database

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.example.ai_foodcoach.data.WorkoutRecord

class WorkoutDatabaseHelper(
    context: Context
) : SQLiteOpenHelper(
    context,
    DATABASE_NAME,
    null,
    DATABASE_VERSION
) {

    override fun onCreate(
        db: SQLiteDatabase
    ) {
        db.execSQL(
            """
            CREATE TABLE $TABLE_WORKOUT (
                $COL_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_RECORD_KEY TEXT NOT NULL UNIQUE,
                $COL_START_TIME INTEGER NOT NULL,
                $COL_END_TIME INTEGER NOT NULL,
                $COL_NAME TEXT NOT NULL,
                $COL_CATEGORY TEXT NOT NULL,
                $COL_BODY_PART TEXT NOT NULL,
                $COL_DURATION INTEGER NOT NULL,
                $COL_SETS INTEGER,
                $COL_REPS INTEGER,
                $COL_WEIGHT REAL,
                $COL_DISTANCE REAL,
                $COL_CALORIES REAL,
                $COL_CALORIES_ESTIMATED INTEGER NOT NULL DEFAULT 0,
                $COL_SOURCE TEXT NOT NULL,
                $COL_HEALTH_TYPE INTEGER,
                $COL_IS_DELETED INTEGER NOT NULL DEFAULT 0,
                $COL_CREATED_AT INTEGER NOT NULL,
                $COL_UPDATED_AT INTEGER NOT NULL
            )
            """.trimIndent()
        )

        db.execSQL(
            "CREATE INDEX idx_workout_start_time " +
                    "ON $TABLE_WORKOUT" +
                    "($COL_START_TIME DESC)"
        )
    }

    override fun onUpgrade(
        db: SQLiteDatabase,
        oldVersion: Int,
        newVersion: Int
    ) {
        if (oldVersion < 2) {
            db.execSQL(
                "ALTER TABLE $TABLE_WORKOUT " +
                        "ADD COLUMN $COL_CALORIES_ESTIMATED " +
                        "INTEGER NOT NULL DEFAULT 0"
            )
        }
    }

    fun insert(
        record: WorkoutRecord
    ): Long {
        return writableDatabase
            .insertWithOnConflict(
                TABLE_WORKOUT,
                null,
                record.toContentValues(
                    includeCreatedAt = true
                ),
                SQLiteDatabase.CONFLICT_IGNORE
            )
    }

    /**
     * 新增或更新 Health Connect 運動紀錄。
     *
     * recordKey 已存在時更新原本紀錄，
     * 不存在時才新增一筆。
     */
    fun insertHealthConnectRecords(
        records: List<WorkoutRecord>
    ): Int {
        if (records.isEmpty()) {
            return 0
        }

        val db = writableDatabase
        var syncedCount = 0

        db.beginTransaction()

        try {
            records.forEach { record ->

                val updateValues =
                    record.toContentValues(
                        includeCreatedAt = false
                    ).apply {
                        /*
                         * 保留使用者刪除或隱藏
                         * Health Connect 紀錄的狀態。
                         */
                        remove(COL_IS_DELETED)
                    }

                val updatedRows =
                    db.update(
                        TABLE_WORKOUT,
                        updateValues,
                        "$COL_RECORD_KEY = ?",
                        arrayOf(
                            record.recordKey
                        )
                    )

                if (updatedRows > 0) {
                    syncedCount += updatedRows
                } else {
                    val insertResult =
                        db.insertWithOnConflict(
                            TABLE_WORKOUT,
                            null,
                            record.toContentValues(
                                includeCreatedAt = true
                            ),
                            SQLiteDatabase
                                .CONFLICT_IGNORE
                        )

                    if (insertResult != -1L) {
                        syncedCount++
                    }
                }
            }

            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }

        return syncedCount
    }

    fun update(
        record: WorkoutRecord
    ): Boolean {
        if (record.id <= 0L) {
            return false
        }

        val values =
            record.toContentValues(
                includeCreatedAt = false
            )

        return writableDatabase.update(
            TABLE_WORKOUT,
            values,
            "$COL_ID = ?",
            arrayOf(
                record.id.toString()
            )
        ) > 0
    }

    fun delete(
        record: WorkoutRecord
    ): Boolean {
        return if (
            record.source ==
            WorkoutRecord.SOURCE_HEALTH_CONNECT
        ) {
            /*
             * Health Connect 的紀錄只從 App 中隱藏，
             * 不會刪除 Health Connect 的原始資料。
             */
            val values =
                ContentValues().apply {
                    put(
                        COL_IS_DELETED,
                        1
                    )

                    put(
                        COL_UPDATED_AT,
                        System.currentTimeMillis()
                    )
                }

            writableDatabase.update(
                TABLE_WORKOUT,
                values,
                "$COL_ID = ?",
                arrayOf(
                    record.id.toString()
                )
            ) > 0
        } else {
            writableDatabase.delete(
                TABLE_WORKOUT,
                "$COL_ID = ?",
                arrayOf(
                    record.id.toString()
                )
            ) > 0
        }
    }

    fun getById(
        id: Long
    ): WorkoutRecord? {
        readableDatabase.query(
            TABLE_WORKOUT,
            null,
            "$COL_ID = ? AND " +
                    "$COL_IS_DELETED = 0",
            arrayOf(
                id.toString()
            ),
            null,
            null,
            null,
            "1"
        ).use { cursor ->

            return if (
                cursor.moveToFirst()
            ) {
                cursor.toWorkoutRecord()
            } else {
                null
            }
        }
    }

    fun getAll(): List<WorkoutRecord> {
        val result =
            mutableListOf<WorkoutRecord>()

        readableDatabase.query(
            TABLE_WORKOUT,
            null,
            "$COL_IS_DELETED = 0",
            null,
            null,
            null,
            "$COL_START_TIME DESC"
        ).use { cursor ->

            while (cursor.moveToNext()) {
                result.add(
                    cursor.toWorkoutRecord()
                )
            }
        }

        return result
    }

    private fun WorkoutRecord.toContentValues(
        includeCreatedAt: Boolean
    ): ContentValues {
        val now =
            System.currentTimeMillis()

        return ContentValues().apply {

            put(
                COL_RECORD_KEY,
                recordKey
            )

            put(
                COL_START_TIME,
                startTimeMillis
            )

            put(
                COL_END_TIME,
                endTimeMillis
            )

            put(
                COL_NAME,
                name
            )

            put(
                COL_CATEGORY,
                category
            )

            put(
                COL_BODY_PART,
                bodyPart
            )

            put(
                COL_DURATION,
                durationMinutes
            )

            putNullableInt(
                COL_SETS,
                sets
            )

            putNullableInt(
                COL_REPS,
                reps
            )

            putNullableDouble(
                COL_WEIGHT,
                weightKg
            )

            putNullableDouble(
                COL_DISTANCE,
                distanceKm
            )

            putNullableDouble(
                COL_CALORIES,
                caloriesKcal
            )

            put(
                COL_CALORIES_ESTIMATED,
                if (caloriesEstimated) {
                    1
                } else {
                    0
                }
            )

            put(
                COL_SOURCE,
                source
            )

            putNullableInt(
                COL_HEALTH_TYPE,
                healthConnectType
            )

            put(
                COL_IS_DELETED,
                if (isDeleted) {
                    1
                } else {
                    0
                }
            )

            if (includeCreatedAt) {
                put(
                    COL_CREATED_AT,
                    now
                )
            }

            put(
                COL_UPDATED_AT,
                now
            )
        }
    }

    private fun ContentValues.putNullableInt(
        key: String,
        value: Int?
    ) {
        if (value == null) {
            putNull(key)
        } else {
            put(
                key,
                value
            )
        }
    }

    private fun ContentValues.putNullableDouble(
        key: String,
        value: Double?
    ) {
        if (value == null) {
            putNull(key)
        } else {
            put(
                key,
                value
            )
        }
    }

    private fun Cursor.toWorkoutRecord():
            WorkoutRecord {
        return WorkoutRecord(
            id = getLong(
                getColumnIndexOrThrow(
                    COL_ID
                )
            ),

            recordKey = getString(
                getColumnIndexOrThrow(
                    COL_RECORD_KEY
                )
            ),

            startTimeMillis = getLong(
                getColumnIndexOrThrow(
                    COL_START_TIME
                )
            ),

            endTimeMillis = getLong(
                getColumnIndexOrThrow(
                    COL_END_TIME
                )
            ),

            name = getString(
                getColumnIndexOrThrow(
                    COL_NAME
                )
            ),

            category = getString(
                getColumnIndexOrThrow(
                    COL_CATEGORY
                )
            ),

            bodyPart = getString(
                getColumnIndexOrThrow(
                    COL_BODY_PART
                )
            ),

            durationMinutes = getInt(
                getColumnIndexOrThrow(
                    COL_DURATION
                )
            ),

            sets =
                getNullableInt(
                    COL_SETS
                ),

            reps =
                getNullableInt(
                    COL_REPS
                ),

            weightKg =
                getNullableDouble(
                    COL_WEIGHT
                ),

            distanceKm =
                getNullableDouble(
                    COL_DISTANCE
                ),

            caloriesKcal =
                getNullableDouble(
                    COL_CALORIES
                ),

            caloriesEstimated =
                getInt(
                    getColumnIndexOrThrow(
                        COL_CALORIES_ESTIMATED
                    )
                ) == 1,

            source = getString(
                getColumnIndexOrThrow(
                    COL_SOURCE
                )
            ),

            healthConnectType =
                getNullableInt(
                    COL_HEALTH_TYPE
                ),

            isDeleted =
                getInt(
                    getColumnIndexOrThrow(
                        COL_IS_DELETED
                    )
                ) == 1
        )
    }

    private fun Cursor.getNullableInt(
        columnName: String
    ): Int? {
        val index =
            getColumnIndexOrThrow(
                columnName
            )

        return if (isNull(index)) {
            null
        } else {
            getInt(index)
        }
    }

    private fun Cursor.getNullableDouble(
        columnName: String
    ): Double? {
        val index =
            getColumnIndexOrThrow(
                columnName
            )

        return if (isNull(index)) {
            null
        } else {
            getDouble(index)
        }
    }

    companion object {

        private const val DATABASE_NAME =
            "workout_records.db"

        /*
         * 第 2 版新增 calories_estimated 欄位。
         */
        private const val DATABASE_VERSION =
            2

        private const val TABLE_WORKOUT =
            "workout_record"

        private const val COL_ID =
            "id"

        private const val COL_RECORD_KEY =
            "record_key"

        private const val COL_START_TIME =
            "start_time"

        private const val COL_END_TIME =
            "end_time"

        private const val COL_NAME =
            "name"

        private const val COL_CATEGORY =
            "category"

        private const val COL_BODY_PART =
            "body_part"

        private const val COL_DURATION =
            "duration_minutes"

        private const val COL_SETS =
            "sets_count"

        private const val COL_REPS =
            "reps_count"

        private const val COL_WEIGHT =
            "weight_kg"

        private const val COL_DISTANCE =
            "distance_km"

        private const val COL_CALORIES =
            "calories_kcal"

        private const val COL_CALORIES_ESTIMATED =
            "calories_estimated"

        private const val COL_SOURCE =
            "source"

        private const val COL_HEALTH_TYPE =
            "health_connect_type"

        private const val COL_IS_DELETED =
            "is_deleted"

        private const val COL_CREATED_AT =
            "created_at"

        private const val COL_UPDATED_AT =
            "updated_at"
    }
}