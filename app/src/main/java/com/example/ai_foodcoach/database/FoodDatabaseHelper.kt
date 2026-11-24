
package com.example.ai_foodcoach.data

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.util.Log
import java.io.File
import java.security.MessageDigest
import java.util.Locale

/**
 * 食物營養資料庫管理
 *
 * 從 assets/test1.db 建立獨立的食物資料庫。
 * 不修改手機原本的 test1.db。
 *
 * FoodNutrition 已在 FoodNutrition.kt 定義，
 * 這裡不重複宣告。
 */
class FoodDatabaseHelper(context: Context) {

    private val appContext =
        context.applicationContext

    private val catalogFile: File by lazy(
        LazyThreadSafetyMode.SYNCHRONIZED
    ) {
        prepareFoodCatalog()
    }

    /**
     * 建立或更新獨立食物資料庫
     */
    private fun prepareFoodCatalog(): File =
        synchronized(CATALOG_LOCK) {

            val sourceBytes =
                appContext.assets
                    .open(ASSET_DATABASE)
                    .use { it.readBytes() }

            val digest =
                MessageDigest
                    .getInstance("SHA-256")
                    .digest(sourceBytes)
                    .joinToString("") {
                        "%02x".format(it)
                    }

            val preferences =
                appContext.getSharedPreferences(
                    "food_catalog_version",
                    Context.MODE_PRIVATE
                )

            val destination = File(
                appContext.filesDir,
                CATALOG_DATABASE
            )

            val sameVersion =
                preferences.getString(
                    "sha256",
                    null
                ) == digest

            if (
                sameVersion &&
                destination.isFile &&
                destination.length() > 0L
            ) {
                try {
                    val count =
                        verifyFoodCatalog(destination)

                    Log.i(
                        TAG,
                        "使用現有獨立食物庫：" +
                                "$count 筆；" +
                                "路徑=${destination.absolutePath}"
                    )

                    return@synchronized destination

                } catch (error: Exception) {

                    Log.w(
                        TAG,
                        "獨立食物庫檢查失敗，重新複製",
                        error
                    )
                }
            }

            val temporary = File(
                appContext.filesDir,
                "food_catalog_import_" +
                        "${System.nanoTime()}.db"
            )

            try {
                temporary.writeBytes(sourceBytes)

                val count =
                    verifyFoodCatalog(temporary)

                require(count > 0) {
                    "assets/test1.db 的 Food 表沒有資料"
                }

                // 只替換獨立食物庫
                // 不動使用者原本的 test1.db
                if (
                    destination.exists() &&
                    !destination.delete()
                ) {
                    error(
                        "無法替換獨立食物庫：" +
                                destination.absolutePath
                    )
                }

                if (!temporary.renameTo(destination)) {
                    error(
                        "無法建立獨立食物庫：" +
                                destination.absolutePath
                    )
                }

                preferences.edit()
                    .putString("sha256", digest)
                    .apply()

                Log.i(
                    TAG,
                    "獨立食物庫更新成功：" +
                            "$count 筆；" +
                            "路徑=${destination.absolutePath}"
                )

                destination

            } finally {
                if (temporary.exists()) {
                    temporary.delete()
                }
            }
        }

    /**
     * 檢查資料庫結構與 Food 筆數
     */
    private fun verifyFoodCatalog(
        file: File
    ): Int {

        SQLiteDatabase.openDatabase(
            file.absolutePath,
            null,
            SQLiteDatabase.OPEN_READONLY
        ).use { db ->

            val requiredColumns = setOf(
                "food_id",
                "name",
                "tfda_name",
                "calories_kcal",
                "protein_g",
                "fat_g",
                "carbs_g"
            )

            val actualColumns =
                db.rawQuery(
                    "PRAGMA table_info(Food)",
                    null
                ).use { cursor ->

                    val result =
                        mutableSetOf<String>()

                    val nameIndex =
                        cursor.getColumnIndexOrThrow(
                            "name"
                        )

                    while (cursor.moveToNext()) {
                        result.add(
                            cursor.getString(nameIndex)
                        )
                    }

                    result
                }

            require(
                actualColumns.containsAll(
                    requiredColumns
                )
            ) {
                "Food 表缺少欄位：" +
                        "${requiredColumns - actualColumns}"
            }

            db.rawQuery(
                "SELECT COUNT(*) FROM Food",
                null
            ).use { cursor ->

                if (!cursor.moveToFirst()) {
                    error("無法取得 Food 筆數")
                }

                return cursor.getInt(0)
            }
        }
    }

    /**
     * 透過英文或中文名稱搜尋營養
     */
    fun findFoodByName(
        foodName: String
    ): FoodNutrition? {

        val cleaned =
            foodName.trim()
                .replace(
                    Regex("^\\d+\\.\\s*"),
                    ""
                )
                .replace(
                    Regex(
                        "\\s*[（(][^）)]*%[^）)]*[）)]\\s*$"
                    ),
                    ""
                )
                .trim()

        if (cleaned.isEmpty()) {
            return null
        }

        val candidates =
            linkedSetOf(cleaned)

        ALIASES[
            cleaned.lowercase(Locale.ROOT)
        ]?.let {
            candidates.addAll(it)
        }

        return try {

            SQLiteDatabase.openDatabase(
                catalogFile.absolutePath,
                null,
                SQLiteDatabase.OPEN_READONLY
            ).use { db ->

                for (candidate in candidates) {

                    db.rawQuery(
                        """
                        SELECT *
                        FROM Food
                        WHERE LOWER(TRIM(name)) =
                            LOWER(TRIM(?))
                           OR LOWER(TRIM(tfda_name)) =
                            LOWER(TRIM(?))
                        LIMIT 1
                        """.trimIndent(),
                        arrayOf(
                            candidate,
                            candidate
                        )
                    ).use { cursor ->

                        if (cursor.moveToFirst()) {

                            val food =
                                cursor.toFoodNutrition()

                            Log.i(
                                TAG,
                                "查詢成功：" +
                                        "$foodName → " +
                                        food.displayName +
                                        "；每100克 " +
                                        food.caloriesKcal +
                                        " kcal"
                            )

                            return food
                        }
                    }
                }

                Log.w(
                    TAG,
                    "查無食物：" +
                            foodName +
                            "；嘗試=" +
                            candidates.joinToString()
                )

                null
            }

        } catch (error: Exception) {

            Log.e(
                TAG,
                "食物查詢失敗：$foodName",
                error
            )

            null
        }
    }

    /**
     * 將 SQL 查詢結果轉成 FoodNutrition
     */
    private fun Cursor.toFoodNutrition():
            FoodNutrition {

        fun readText(
            column: String
        ): String? {

            val index =
                getColumnIndex(column)

            return if (
                index < 0 ||
                isNull(index)
            ) {
                null
            } else {
                getString(index)
            }
        }

        fun readNumber(
            column: String
        ): Double? {

            val index =
                getColumnIndex(column)

            return if (
                index < 0 ||
                isNull(index)
            ) {
                null
            } else {
                getDouble(index)
            }
        }

        return FoodNutrition(

            foodId = getInt(
                getColumnIndexOrThrow("food_id")
            ),

            name = readText("name").orEmpty(),

            tfdaName = readText("tfda_name"),

            unit = readText("unit") ?: "100g",

            caloriesKcal = readNumber(
                "calories_kcal"
            ),

            proteinG = readNumber(
                "protein_g"
            ),

            fatG = readNumber(
                "fat_g"
            ),

            carbsG = readNumber(
                "carbs_g"
            ),

            fiberG = readNumber(
                "fiber_g"
            ),

            vitaminAUgRe = readNumber(
                "vit_a_ug_re"
            ),

            vitaminDUg = readNumber(
                "vit_d_ug"
            ),

            vitaminEMg = readNumber(
                "vit_e_mg"
            ),

            vitaminK1Ug = readNumber(
                "vit_k1_ug"
            ),

            vitaminCMg = readNumber(
                "vit_c_mg"
            ),

            vitaminB1Mg = readNumber(
                "vit_b1_mg"
            ),

            vitaminB2Mg = readNumber(
                "vit_b2_mg"
            ),

            niacinMg = readNumber(
                "niacin_mg"
            ),

            vitaminB6Mg = readNumber(
                "vit_b6_mg"
            ),

            vitaminB12Ug = readNumber(
                "vit_b12_ug"
            ),

            sodiumMg = readNumber(
                "sodium_mg"
            ),

            potassiumMg = readNumber(
                "potassium_mg"
            )
        )
    }

    companion object {

        private const val TAG =
            "FOOD_DATABASE"

        private const val ASSET_DATABASE =
            "test1.db"

        private const val CATALOG_DATABASE =
            "food_nutrition_catalog.db"

        private val CATALOG_LOCK = Any()

        private val ALIASES:
                Map<String, List<String>> = mapOf(

            "fried egg" to listOf(
                "荷包蛋"
            ),

            "dried tofu" to listOf(
                "豆干",
                "豆乾"
            ),

            "braised chicken legs" to listOf(
                "滷雞腿"
            ),

            "braised chicken leg" to listOf(
                "滷雞腿"
            ),

            "spinach" to listOf(
                "菠菜"
            ),

            "rice" to listOf(
                "白飯"
            ),

            "minced pork" to listOf(
                "豬絞肉"
            ),

            "荷包蛋" to listOf(
                "fried egg"
            ),

            "豆乾" to listOf(
                "dried tofu"
            ),

            "白米飯" to listOf(
                "rice"
            )
        )
    }
}
