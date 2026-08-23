package com.example.ai_foodcoach.data

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import java.io.File
import java.io.FileOutputStream

class FoodDatabaseHelper(context: Context) {

    private val appContext = context.applicationContext
    private val databaseFile: File =
        appContext.getDatabasePath(DATABASE_NAME)

    init {
        copyDatabaseIfNeeded()
    }

    fun findFoodByName(detectedName: String): FoodNutrition? {
        val cleanName = cleanDetectedName(detectedName)
        if (cleanName.isBlank()) return null

        val aliasName = FOOD_ALIASES[cleanName.lowercase()]
        val candidates = linkedSetOf<String>().apply {
            add(cleanName)
            if (!aliasName.isNullOrBlank()) add(aliasName)
        }

        val database = openReadOnlyDatabase()
        try {
            candidates.forEach { candidate ->
                queryFood(database, candidate)?.let { return it }
            }
        } finally {
            database.close()
        }
        return null
    }

    fun getFoodByName(foodName: String): FoodNutrition? =
        findFoodByName(foodName)

    fun getFoodNutrition(foodName: String): FoodNutrition? =
        findFoodByName(foodName)

    fun getAllFoods(): List<FoodNutrition> {
        val result = mutableListOf<FoodNutrition>()
        val database = openReadOnlyDatabase()

        try {
            database.rawQuery(
                """
                SELECT $FOOD_COLUMNS
                FROM Food
                ORDER BY food_id
                """.trimIndent(),
                null
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    result.add(cursorToFoodNutrition(cursor))
                }
            }
        } finally {
            database.close()
        }
        return result
    }

    private fun queryFood(
        database: SQLiteDatabase,
        foodName: String
    ): FoodNutrition? {
        val sql =
            """
            SELECT $FOOD_COLUMNS
            FROM Food
            WHERE LOWER(TRIM(name)) = LOWER(TRIM(?))
               OR LOWER(TRIM(tfda_name)) = LOWER(TRIM(?))
            LIMIT 1
            """.trimIndent()

        database.rawQuery(sql, arrayOf(foodName, foodName)).use { cursor ->
            if (!cursor.moveToFirst()) return null
            return cursorToFoodNutrition(cursor)
        }
    }

    private fun cursorToFoodNutrition(cursor: Cursor): FoodNutrition {
        return FoodNutrition(
            foodId = cursor.getIntValue("food_id"),
            name = cursor.getStringValue("name").orEmpty(),
            tfdaName = cursor.getStringValue("tfda_name"),
            unit = cursor.getStringValue("unit") ?: "100g",
            caloriesKcal = cursor.getNullableDouble("calories_kcal"),
            proteinG = cursor.getNullableDouble("protein_g"),
            fatG = cursor.getNullableDouble("fat_g"),
            carbsG = cursor.getNullableDouble("carbs_g"),
            fiberG = cursor.getNullableDouble("fiber_g"),
            vitaminAUgRe = cursor.getNullableDouble("vit_a_ug_re"),
            vitaminDUg = cursor.getNullableDouble("vit_d_ug"),
            vitaminEMg = cursor.getNullableDouble("vit_e_mg"),
            vitaminK1Ug = cursor.getNullableDouble("vit_k1_ug"),
            vitaminCMg = cursor.getNullableDouble("vit_c_mg"),
            vitaminB1Mg = cursor.getNullableDouble("vit_b1_mg"),
            vitaminB2Mg = cursor.getNullableDouble("vit_b2_mg"),
            niacinMg = cursor.getNullableDouble("niacin_mg"),
            vitaminB6Mg = cursor.getNullableDouble("vit_b6_mg"),
            vitaminB12Ug = cursor.getNullableDouble("vit_b12_ug"),
            sodiumMg = cursor.getNullableDouble("sodium_mg"),
            potassiumMg = cursor.getNullableDouble("potassium_mg")
        )
    }

    private fun Cursor.getIntValue(columnName: String): Int {
        val index = getColumnIndex(columnName)
        return if (index < 0 || isNull(index)) 0 else getInt(index)
    }

    private fun Cursor.getStringValue(columnName: String): String? {
        val index = getColumnIndex(columnName)
        return if (index < 0 || isNull(index)) null else getString(index)
    }

    private fun Cursor.getNullableDouble(columnName: String): Double? {
        val index = getColumnIndex(columnName)
        return if (index < 0 || isNull(index)) null else getDouble(index)
    }

    private fun cleanDetectedName(value: String): String {
        return value
            .replace(Regex("\\s+\\d+(\\.\\d+)?%$"), "")
            .trim()
    }

    private fun openReadOnlyDatabase(): SQLiteDatabase {
        copyDatabaseIfNeeded()
        return SQLiteDatabase.openDatabase(
            databaseFile.absolutePath,
            null,
            SQLiteDatabase.OPEN_READONLY
        )
    }

    @Synchronized
    private fun copyDatabaseIfNeeded() {
        if (databaseHasRequiredColumns()) return

        databaseFile.parentFile?.mkdirs()
        val temporaryFile = File("${databaseFile.absolutePath}.tmp")

        try {
            appContext.assets.open(DATABASE_NAME).use { input ->
                FileOutputStream(temporaryFile).use { output ->
                    input.copyTo(output)
                }
            }

            temporaryFile.copyTo(databaseFile, overwrite = true)
            temporaryFile.delete()

            if (!databaseHasRequiredColumns()) {
                throw IllegalStateException(
                    "assets/test1.db 缺少維生素或礦物質欄位"
                )
            }
        } catch (exception: Exception) {
            temporaryFile.delete()
            throw IllegalStateException(
                "無法載入食物資料庫：${exception.message}",
                exception
            )
        }
    }

    private fun databaseHasRequiredColumns(): Boolean {
        if (!databaseFile.exists() || databaseFile.length() <= 0L) {
            return false
        }

        return runCatching {
            val database = SQLiteDatabase.openDatabase(
                databaseFile.absolutePath,
                null,
                SQLiteDatabase.OPEN_READONLY
            )

            database.use {
                val columns = mutableSetOf<String>()
                it.rawQuery("PRAGMA table_info(Food)", null).use { cursor ->
                    val nameIndex = cursor.getColumnIndex("name")
                    while (cursor.moveToNext()) {
                        if (nameIndex >= 0) columns.add(cursor.getString(nameIndex))
                    }
                }
                columns.containsAll(REQUIRED_COLUMNS)
            }
        }.getOrDefault(false)
    }

    companion object {
        private const val DATABASE_NAME = "test1.db"

        private const val FOOD_COLUMNS =
            "food_id, name, tfda_name, unit, " +
                    "calories_kcal, protein_g, fat_g, carbs_g, fiber_g, " +
                    "vit_a_ug_re, vit_d_ug, vit_e_mg, vit_k1_ug, " +
                    "vit_c_mg, vit_b1_mg, vit_b2_mg, niacin_mg, " +
                    "vit_b6_mg, vit_b12_ug, sodium_mg, potassium_mg"

        private val REQUIRED_COLUMNS = setOf(
            "food_id", "name", "tfda_name", "unit",
            "calories_kcal", "protein_g", "fat_g", "carbs_g", "fiber_g",
            "vit_a_ug_re", "vit_d_ug", "vit_e_mg", "vit_k1_ug",
            "vit_c_mg", "vit_b1_mg", "vit_b2_mg", "niacin_mg",
            "vit_b6_mg", "vit_b12_ug", "sodium_mg", "potassium_mg"
        )

        private val FOOD_ALIASES = mapOf(
            "broccoli" to "brocoli",
            "brocoli" to "broccoli",
            "braised chicken leg" to "Braised chicken legs",
            "chicken leg" to "chicken legs",
            "winter noodle" to "Winter noodles",
            "riuce" to "rice"
        )
    }
}