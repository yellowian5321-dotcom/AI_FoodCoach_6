package com.example.ai_foodcoach.health

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.TotalCaloriesBurnedRecord
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import com.example.ai_foodcoach.data.HealthData
import com.example.ai_foodcoach.data.WorkoutRecord
import java.lang.reflect.Modifier
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class HealthConnectManager(
    private val context: Context
) {

    val exerciseReadPermission: String =
        HealthPermission.getReadPermission(
            ExerciseSessionRecord::class
        )

    val totalCaloriesReadPermission: String =
        HealthPermission.getReadPermission(
            TotalCaloriesBurnedRecord::class
        )

    /**
     * 從 Health Connect 匯入運動紀錄時需要的權限。
     */
    val workoutImportPermissions: Set<String> = setOf(
        exerciseReadPermission,
        totalCaloriesReadPermission
    )

    /**
     * 首頁同步健康資料時需要的全部權限。
     */
    val permissions: Set<String> = setOf(
        HealthPermission.getReadPermission(
            StepsRecord::class
        ),
        totalCaloriesReadPermission,
        exerciseReadPermission
    )

    fun getAvailabilityStatus(): Int {
        return HealthConnectClient.getSdkStatus(
            context,
            HEALTH_CONNECT_PACKAGE_NAME
        )
    }

    fun createClient(): HealthConnectClient? {
        return if (
            getAvailabilityStatus() ==
            HealthConnectClient.SDK_AVAILABLE
        ) {
            HealthConnectClient.getOrCreate(
                context
            )
        } else {
            null
        }
    }

    suspend fun hasAllPermissions(
        client: HealthConnectClient
    ): Boolean {
        val grantedPermissions =
            client.permissionController
                .getGrantedPermissions()

        return grantedPermissions.containsAll(
            permissions
        )
    }

    /**
     * 同步運動紀錄前，同時檢查：
     *
     * 1. 運動紀錄權限。
     * 2. 燃燒總卡路里權限。
     */
    suspend fun hasExercisePermission(
        client: HealthConnectClient
    ): Boolean {
        val grantedPermissions =
            client.permissionController
                .getGrantedPermissions()

        return grantedPermissions.containsAll(
            workoutImportPermissions
        )
    }

    /**
     * 讀取今天的步數、總燃燒卡路里與運動時間。
     */
    suspend fun readTodayHealthData(
        client: HealthConnectClient
    ): HealthData {
        val zoneId = ZoneId.systemDefault()

        val startTime =
            LocalDate.now(zoneId)
                .atStartOfDay(zoneId)
                .toInstant()

        val endTime = Instant.now()

        val steps = readTodaySteps(
            client = client,
            startTime = startTime,
            endTime = endTime
        )

        val totalCalories =
            readTodayTotalCalories(
                client = client,
                startTime = startTime,
                endTime = endTime
            )

        val exerciseMinutes =
            readExerciseMinutes(
                client = client,
                startTime = startTime,
                endTime = endTime
            )

        return HealthData(
            steps = steps
                .coerceAtMost(
                    Int.MAX_VALUE.toLong()
                )
                .toInt(),
            activeCalories = totalCalories,
            exerciseMinutes = exerciseMinutes
        )
    }

    /**
     * 讀取最近指定天數的 Health Connect 運動紀錄。
     *
     * ExerciseSessionRecord 本身沒有卡路里，
     * 所以每讀到一筆運動後，再依該筆運動的
     * 開始時間與結束時間查詢總燃燒卡路里。
     */
    suspend fun readWorkoutSessions(
        client: HealthConnectClient,
        days: Long = 30L
    ): List<WorkoutRecord> {
        val endTime = Instant.now()

        val startTime = endTime.minus(
            Duration.ofDays(days)
        )

        val response = client.readRecords(
            ReadRecordsRequest(
                recordType =
                    ExerciseSessionRecord::class,
                timeRangeFilter =
                    TimeRangeFilter.between(
                        startTime,
                        endTime
                    )
            )
        )

        return response.records.map { record ->
            val constantName =
                getExerciseTypeConstantName(
                    record.exerciseType
                )

            val durationMinutes =
                Duration.between(
                    record.startTime,
                    record.endTime
                )
                    .toMinutes()
                    .coerceAtLeast(1L)
                    .coerceAtMost(
                        Int.MAX_VALUE.toLong()
                    )
                    .toInt()

            val displayName =
                record.title
                    ?.trim()
                    ?.takeIf {
                        it.isNotBlank()
                    }
                    ?: exerciseTypeToChinese(
                        constantName = constantName,
                        exerciseType =
                            record.exerciseType
                    )

            val sessionCalories =
                readCaloriesForWorkoutSession(
                    client = client,
                    startTime = record.startTime,
                    endTime = record.endTime
                )

            WorkoutRecord(
                recordKey = buildString {
                    append("hc:")
                    append(
                        record.startTime
                            .toEpochMilli()
                    )
                    append(":")
                    append(
                        record.endTime
                            .toEpochMilli()
                    )
                    append(":")
                    append(
                        record.exerciseType
                    )
                },
                startTimeMillis =
                    record.startTime.toEpochMilli(),
                endTimeMillis =
                    record.endTime.toEpochMilli(),
                name = displayName,
                category = inferCategory(
                    constantName
                ),
                bodyPart = "全身",
                durationMinutes =
                    durationMinutes,
                caloriesKcal =
                    sessionCalories.takeIf {
                        it > 0.0
                    },
                source =
                    WorkoutRecord
                        .SOURCE_HEALTH_CONNECT,
                healthConnectType =
                    record.exerciseType
            )
        }
    }

    /**
     * 依照一筆運動的時間範圍，
     * 讀取該時段的總燃燒卡路里。
     */
    private suspend fun readCaloriesForWorkoutSession(
        client: HealthConnectClient,
        startTime: Instant,
        endTime: Instant
    ): Double {
        if (!endTime.isAfter(startTime)) {
            return 0.0
        }

        val response = client.aggregate(
            AggregateRequest(
                metrics = setOf(
                    TotalCaloriesBurnedRecord
                        .ENERGY_TOTAL
                ),
                timeRangeFilter =
                    TimeRangeFilter.between(
                        startTime,
                        endTime
                    )
            )
        )

        return response[
            TotalCaloriesBurnedRecord
                .ENERGY_TOTAL
        ]?.inKilocalories ?: 0.0
    }

    private suspend fun readTodaySteps(
        client: HealthConnectClient,
        startTime: Instant,
        endTime: Instant
    ): Long {
        val response = client.aggregate(
            AggregateRequest(
                metrics = setOf(
                    StepsRecord.COUNT_TOTAL
                ),
                timeRangeFilter =
                    TimeRangeFilter.between(
                        startTime,
                        endTime
                    )
            )
        )

        return response[
            StepsRecord.COUNT_TOTAL
        ] ?: 0L
    }

    private suspend fun readTodayTotalCalories(
        client: HealthConnectClient,
        startTime: Instant,
        endTime: Instant
    ): Int {
        val response = client.aggregate(
            AggregateRequest(
                metrics = setOf(
                    TotalCaloriesBurnedRecord
                        .ENERGY_TOTAL
                ),
                timeRangeFilter =
                    TimeRangeFilter.between(
                        startTime,
                        endTime
                    )
            )
        )

        return response[
            TotalCaloriesBurnedRecord
                .ENERGY_TOTAL
        ]
            ?.inKilocalories
            ?.toInt()
            ?: 0
    }

    private suspend fun readExerciseMinutes(
        client: HealthConnectClient,
        startTime: Instant,
        endTime: Instant
    ): Int {
        val response = client.readRecords(
            ReadRecordsRequest(
                recordType =
                    ExerciseSessionRecord::class,
                timeRangeFilter =
                    TimeRangeFilter.between(
                        startTime,
                        endTime
                    )
            )
        )

        var totalSeconds = 0L

        response.records.forEach { record ->
            val actualStart =
                if (record.startTime.isBefore(startTime)) {
                    startTime
                } else {
                    record.startTime
                }

            val actualEnd =
                if (record.endTime.isAfter(endTime)) {
                    endTime
                } else {
                    record.endTime
                }

            if (actualEnd.isAfter(actualStart)) {
                totalSeconds +=
                    Duration.between(
                        actualStart,
                        actualEnd
                    ).seconds
            }
        }

        return (totalSeconds / 60L)
            .coerceAtMost(
                Int.MAX_VALUE.toLong()
            )
            .toInt()
    }

    private fun getExerciseTypeConstantName(
        exerciseType: Int
    ): String? {
        return ExerciseSessionRecord::class
            .java
            .fields
            .firstOrNull { field ->
                field.name.startsWith(
                    "EXERCISE_TYPE_"
                ) &&
                        Modifier.isStatic(
                            field.modifiers
                        ) &&
                        runCatching {
                            field.getInt(null) ==
                                    exerciseType
                        }.getOrDefault(false)
            }
            ?.name
    }

    private fun exerciseTypeToChinese(
        constantName: String?,
        exerciseType: Int
    ): String {
        return when (constantName) {
            "EXERCISE_TYPE_WALKING" ->
                "健走"

            "EXERCISE_TYPE_RUNNING" ->
                "跑步"

            "EXERCISE_TYPE_RUNNING_TREADMILL" ->
                "跑步機"

            "EXERCISE_TYPE_BIKING" ->
                "自行車"

            "EXERCISE_TYPE_BIKING_STATIONARY" ->
                "室內自行車"

            "EXERCISE_TYPE_SWIMMING_POOL" ->
                "游泳"

            "EXERCISE_TYPE_SWIMMING_OPEN_WATER" ->
                "開放水域游泳"

            "EXERCISE_TYPE_STRENGTH_TRAINING" ->
                "重量訓練"

            "EXERCISE_TYPE_WEIGHTLIFTING" ->
                "舉重"

            "EXERCISE_TYPE_CALISTHENICS" ->
                "徒手訓練"

            "EXERCISE_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING" ->
                "高強度間歇訓練"

            "EXERCISE_TYPE_YOGA" ->
                "瑜伽"

            "EXERCISE_TYPE_PILATES" ->
                "皮拉提斯"

            "EXERCISE_TYPE_STRETCHING" ->
                "伸展"

            "EXERCISE_TYPE_HIKING" ->
                "健行"

            "EXERCISE_TYPE_BASKETBALL" ->
                "籃球"

            "EXERCISE_TYPE_BADMINTON" ->
                "羽球"

            "EXERCISE_TYPE_BASEBALL" ->
                "棒球"

            "EXERCISE_TYPE_SOCCER" ->
                "足球"

            "EXERCISE_TYPE_TENNIS" ->
                "網球"

            "EXERCISE_TYPE_TABLE_TENNIS" ->
                "桌球"

            "EXERCISE_TYPE_VOLLEYBALL" ->
                "排球"

            else ->
                "Health Connect 運動（類型 $exerciseType）"
        }
    }

    private fun inferCategory(
        constantName: String?
    ): String {
        val name = constantName.orEmpty()

        return when {
            name.contains("STRENGTH") ||
                    name.contains("WEIGHT") ||
                    name.contains("CALISTHENICS") ->
                "重量訓練"

            name.contains("YOGA") ||
                    name.contains("PILATES") ||
                    name.contains("STRETCH") ->
                "伸展／瑜伽"

            name.contains("BASKETBALL") ||
                    name.contains("BADMINTON") ||
                    name.contains("BASEBALL") ||
                    name.contains("SOCCER") ||
                    name.contains("TENNIS") ||
                    name.contains("VOLLEYBALL") ->
                "球類運動"

            name.contains("WALK") ||
                    name.contains("RUN") ||
                    name.contains("BIKING") ||
                    name.contains("SWIMMING") ||
                    name.contains("HIKING") ||
                    name.contains("ROWING") ->
                "有氧運動"

            else ->
                "其他"
        }
    }

    companion object {
        const val HEALTH_CONNECT_PACKAGE_NAME =
            "com.google.android.apps.healthdata"
    }
}