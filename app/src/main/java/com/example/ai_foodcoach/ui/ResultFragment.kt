package com.example.ai_foodcoach.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.ai_foodcoach.MainActivity
import com.example.ai_foodcoach.R
import com.example.ai_foodcoach.assistant.MealSuggestionInput
import com.example.ai_foodcoach.data.FoodDatabaseHelper
import com.example.ai_foodcoach.data.FoodNutrition
import com.example.ai_foodcoach.data.UserPrefs
import com.example.ai_foodcoach.databinding.FragmentResultBinding
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.content
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

class ResultFragment : Fragment() {

    private var _binding: FragmentResultBinding? = null

    private val binding: FragmentResultBinding
        get() = _binding!!

    private lateinit var prefs: UserPrefs

    private val foodDatabaseHelper by lazy {
        FoodDatabaseHelper(requireContext().applicationContext)
    }

    private var photoPath = ""
    private var foodName = ""
    private var kcal = 0
    private var nutritionText = ""
    private var aiAdvice = ""

    private var parsedFoodItems: MutableList<ResultFoodItem> =
        mutableListOf()

    private var hasManualEdits = false

    private val model by lazy {
        Firebase.ai(
            backend = GenerativeBackend.googleAI()
        ).generativeModel(
            modelName = "gemini-3.1-flash-lite"
        )
    }

    override fun onCreate(
        savedInstanceState: Bundle?
    ) {
        super.onCreate(savedInstanceState)

        prefs = UserPrefs(requireContext())

        photoPath =
            arguments
                ?.getString(ARG_PHOTO_PATH)
                .orEmpty()

        foodName =
            arguments
                ?.getString(ARG_FOOD_NAME)
                .orEmpty()

        kcal =
            arguments
                ?.getInt(ARG_KCAL)
                ?: 0

        nutritionText =
            arguments
                ?.getString(ARG_ADVICE)
                .orEmpty()
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding =
            FragmentResultBinding.inflate(
                inflater,
                container,
                false
            )

        return binding.root
    }

    override fun onViewCreated(
        view: View,
        savedInstanceState: Bundle?
    ) {
        super.onViewCreated(
            view,
            savedInstanceState
        )

        showPhoto()

        parsedFoodItems =
            mergeDuplicateFoodItems(
                parseFoodItems(
                    nutritionText
                )
            ).toMutableList()

        if (parsedFoodItems.isEmpty()) {
            parsedFoodItems.addAll(
                foodName
                    .split("、")
                    .map { removeConfidenceText(it.trim()) }
                    .filter { it.isNotBlank() }
                    .map { emptyFoodItem(it) }
            )
        }

        refreshResult()

        // 辨識完成後，保留所有食材並嘗試補齊本機營養資料。
        // 查不到份量時不會憑空產生重量或熱量。
        hydrateFoodsFromDatabase()

        setupButtons()
    }

    /**
     * 原本只有使用者手動編輯時才呼叫 findFoodByName()。
     * 此處在初次顯示辨識結果時補查一次，並保留沒有營養資料的食材。
     */
    private fun hydrateFoodsFromDatabase() {
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val originalItems = parsedFoodItems.toList()
                val allItems = originalItems.toMutableList()
                val known = originalItems.map { normalizeFoodName(it.name) }.toMutableSet()
                foodName.split("、")
                    .map { removeConfidenceText(it.trim()) }
                    .filter { it.isNotBlank() }
                    .forEach { name ->
                        if (known.add(normalizeFoodName(name))) {
                            allItems.add(emptyFoodItem(name))
                        }
                    }

                val enriched = withContext(Dispatchers.IO) {
                    allItems.map { item ->
                        val matched = foodLookupCandidates(item.name)
                            .firstNotNullOfOrNull { candidate ->
                                foodDatabaseHelper.findFoodByName(candidate)
                            }
                        val grams = item.estimatedGrams
                        when {
                            matched != null && grams != null && grams > 0.0 -> {
                                // 不論原本是否有部分數值，都以 Food 資料庫重算與轉中文。
                                matched.toResultFoodItem(grams, item.confidence)
                            }
                            matched != null -> {
                                // 沒重量仍轉中文；不虛構營養數據。
                                item.copy(name = matched.displayName)
                            }
                            else -> {
                                android.util.Log.w("FOOD_NUTRITION", "食物對應失敗：${item.name}")
                                item
                            }
                        }
                    }
                }
                if (!isAdded || _binding == null) return@launch
                parsedFoodItems = mergeDuplicateFoodItems(enriched).toMutableList()
                refreshResult()
                requestCatMealSuggestion()
            } catch (error: Exception) {
                android.util.Log.e("FOOD_NUTRITION", "查詢或換算營養資料失敗", error)
                if (!isAdded || _binding == null) return@launch
                refreshResult()
            }
        }
    }

    private fun normalizeFoodName(name: String): String = name
        .trim()
        .replace(Regex("\\s+"), "")
        .lowercase(Locale.TAIWAN)

    /** 常見 Roboflow 英文類別名稱；不確定的名稱仍保留原文。 */
    private fun foodLookupCandidates(name: String): List<String> {
        val clean = name.trim()
        val translations = when (clean.lowercase(Locale.US)) {
            "fried egg" -> listOf("荷包蛋", "煎蛋", "雞蛋")
            "dried tofu" -> listOf("豆干", "豆乾", "五香豆干")
            "braised chicken legs", "braised chicken leg" -> listOf("滷雞腿", "雞腿", "滷雞腿肉")
            "spinach" -> listOf("菠菜", "熟菠菜")
            "rice" -> listOf("白飯", "白米飯", "米飯")
            "minced pork" -> listOf("絞肉", "豬絞肉", "滷肉")
            else -> emptyList()
        }
        return (listOf(clean) + translations).distinct()
    }

    /**
     * 辨識完成後自動讓小貓整合今日先前飲食與本次餐點。
     * 此時本餐還沒存入歷史，因此交由建議管理器另外相加。
     */
    private fun requestCatMealSuggestion() {
        val calculatedCalories =
            parsedFoodItems.sumOf {
                it.calories ?: 0.0
            }

        val currentMealCalories =
            if (calculatedCalories > 0.0) {
                calculatedCalories
                    .roundToInt()
            } else if (hasManualEdits) {
                0
            } else {
                kcal
            }

        val namesFromParsedItems =
            parsedFoodItems
                .map {
                    it.name
                }
                .filter {
                    it.isNotBlank()
                }

        val currentFoodNames =
            if (namesFromParsedItems.isNotEmpty()) {
                namesFromParsedItems
            } else {
                foodName
                    .split("、")
                    .map {
                        removeConfidenceText(
                            it.trim()
                        )
                    }
                    .filter {
                        it.isNotBlank()
                    }
            }

        if (
            currentFoodNames.isEmpty() &&
            currentMealCalories <= 0
        ) {
            return
        }

        val currentMeal =
            MealSuggestionInput(
                foodNames = currentFoodNames,
                caloriesKcal =
                    currentMealCalories,
                carbsG =
                    parsedFoodItems.sumOf {
                        it.carbs ?: 0.0
                    },
                proteinG =
                    parsedFoodItems.sumOf {
                        it.protein ?: 0.0
                    },
                fatG =
                    parsedFoodItems.sumOf {
                        it.fat ?: 0.0
                    },
                fiberG =
                    parsedFoodItems.sumOf {
                        it.fiber ?: 0.0
                    },
                sodiumMg =
                    parsedFoodItems.sumOf {
                        it.sodium ?: 0.0
                    }
            )

        (activity as? MainActivity)
            ?.showRecognizedMealSuggestion(
                currentMeal
            )
    }

    private fun showPhoto() {
        if (photoPath.isBlank()) {
            return
        }

        decodeSampledBitmap(
            filePath = photoPath,
            requestedWidth = 1080,
            requestedHeight = 1080
        )?.let { bitmap ->
            binding.imgPreview
                .setImageBitmap(bitmap)
        }
    }

    private fun refreshResult() {
        showNutritionSummary(parsedFoodItems)
        showFoodList(parsedFoodItems)
        showMicronutrients(parsedFoodItems)
        showAdvice(parsedFoodItems)
    }

    private fun showEditFoodDialog(index: Int?) {
        val currentItem = index?.let { parsedFoodItems.getOrNull(it) }
        val content = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpToPx(24), dpToPx(8), dpToPx(24), 0)
        }

        val nameInput = EditText(requireContext()).apply {
            hint = "食物名稱（須與資料庫相符）"
            setText(currentItem?.name.orEmpty())
            setSelectAllOnFocus(true)
            inputType = InputType.TYPE_CLASS_TEXT
        }

        val gramsInput = EditText(requireContext()).apply {
            hint = "份量（克）"
            setText(
                currentItem?.estimatedGrams
                    ?.let { formatSmartNumber(it) }
                    ?: "100"
            )
            setSelectAllOnFocus(true)
            inputType =
                InputType.TYPE_CLASS_NUMBER or
                        InputType.TYPE_NUMBER_FLAG_DECIMAL
        }

        content.addView(nameInput)
        content.addView(gramsInput)

        val builder = AlertDialog.Builder(requireContext())
            .setTitle(if (index == null) "新增食物" else "修改辨識結果")
            .setMessage("修改份量後會依資料庫每 100 克營養資料自動重新計算。")
            .setView(content)
            .setNegativeButton("取消", null)
            .setPositiveButton("套用", null)

        if (index != null) {
            builder.setNeutralButton("刪除") { _, _ ->
                if (index in parsedFoodItems.indices) {
                    parsedFoodItems.removeAt(index)
                    onFoodItemsEdited()
                }
            }
        }

        val dialog = builder.create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener {
                    val enteredName = nameInput.text.toString().trim()
                    val enteredGrams = gramsInput.text.toString()
                        .replace(',', '.')
                        .toDoubleOrNull()

                    when {
                        enteredName.isBlank() -> {
                            nameInput.error = "請輸入食物名稱"
                        }

                        enteredGrams == null ||
                                enteredGrams <= 0.0 ||
                                enteredGrams > 5000.0 -> {
                            gramsInput.error = "請輸入 0～5000 克之間的正確份量"
                        }

                        else -> {
                            val positiveButton =
                                dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                            positiveButton.isEnabled = false

                            viewLifecycleOwner.lifecycleScope.launch {
                                val food = withContext(Dispatchers.IO) {
                                    runCatching {
                                        foodLookupCandidates(enteredName)
                                            .firstNotNullOfOrNull { candidate ->
                                                foodDatabaseHelper.findFoodByName(candidate)
                                            }
                                    }.getOrNull()
                                }

                                if (!isAdded || _binding == null) {
                                    dialog.dismiss()
                                    return@launch
                                }

                                val updatedItem = when {
                                    food != null -> {
                                        food.toResultFoodItem(
                                            grams = enteredGrams,
                                            confidence = currentItem?.confidence ?: 0.0
                                        )
                                    }

                                    currentItem != null &&
                                            enteredName.equals(currentItem.name, ignoreCase = true) &&
                                            currentItem.estimatedGrams != null &&
                                            currentItem.estimatedGrams > 0.0 -> {
                                        currentItem.scaleToGrams(enteredGrams)
                                    }

                                    else -> null
                                }

                                if (updatedItem == null) {
                                    nameInput.error = "資料庫找不到這項食物，請確認名稱"
                                    positiveButton.isEnabled = true
                                    return@launch
                                }

                                if (index == null) {
                                    parsedFoodItems.add(updatedItem)
                                } else if (index in parsedFoodItems.indices) {
                                    parsedFoodItems[index] = updatedItem
                                }

                                onFoodItemsEdited()
                                dialog.dismiss()
                            }
                        }
                    }
                }
        }
        dialog.show()
    }

    private fun onFoodItemsEdited() {
        hasManualEdits = true
        foodName = parsedFoodItems.joinToString("、") { it.name }
        nutritionText = buildNutritionTextFromItems(parsedFoodItems)

        aiAdvice = ""
        binding.cardAiAdvice.visibility = View.GONE
        binding.txtAiAdvice.text = "AI 建議會顯示在這裡。"

        refreshResult()
        requestCatMealSuggestion()
        showToast("已重新計算熱量與營養素")
    }

    private fun FoodNutrition.toResultFoodItem(
        grams: Double,
        confidence: Double
    ): ResultFoodItem {
        val ratio = grams / 100.0
        fun scaled(value: Double?): Double? = value?.times(ratio)

        return ResultFoodItem(
            name = displayName,
            confidence = confidence,
            estimatedGrams = grams,
            calories = scaled(caloriesKcal),
            protein = scaled(proteinG),
            fat = scaled(fatG),
            carbs = scaled(carbsG),
            fiber = scaled(fiberG),
            vitaminA = scaled(vitaminAUgRe),
            vitaminD = scaled(vitaminDUg),
            vitaminE = scaled(vitaminEMg),
            vitaminK1 = scaled(vitaminK1Ug),
            vitaminC = scaled(vitaminCMg),
            vitaminB1 = scaled(vitaminB1Mg),
            vitaminB2 = scaled(vitaminB2Mg),
            niacin = scaled(niacinMg),
            vitaminB6 = scaled(vitaminB6Mg),
            vitaminB12 = scaled(vitaminB12Ug),
            sodium = scaled(sodiumMg),
            potassium = scaled(potassiumMg)
        )
    }

    private fun ResultFoodItem.scaleToGrams(grams: Double): ResultFoodItem {
        val oldGrams = estimatedGrams ?: return copy(estimatedGrams = grams)
        val ratio = grams / oldGrams
        fun scaled(value: Double?): Double? = value?.times(ratio)

        return copy(
            estimatedGrams = grams,
            calories = scaled(calories),
            protein = scaled(protein),
            fat = scaled(fat),
            carbs = scaled(carbs),
            fiber = scaled(fiber),
            vitaminA = scaled(vitaminA),
            vitaminD = scaled(vitaminD),
            vitaminE = scaled(vitaminE),
            vitaminK1 = scaled(vitaminK1),
            vitaminC = scaled(vitaminC),
            vitaminB1 = scaled(vitaminB1),
            vitaminB2 = scaled(vitaminB2),
            niacin = scaled(niacin),
            vitaminB6 = scaled(vitaminB6),
            vitaminB12 = scaled(vitaminB12),
            sodium = scaled(sodium),
            potassium = scaled(potassium)
        )
    }

    private fun emptyFoodItem(name: String) =
        ResultFoodItem(
            name = name,
            confidence = 0.0,
            estimatedGrams = null,
            calories = null,
            protein = null,
            fat = null,
            carbs = null,
            fiber = null,
            vitaminA = null,
            vitaminD = null,
            vitaminE = null,
            vitaminK1 = null,
            vitaminC = null,
            vitaminB1 = null,
            vitaminB2 = null,
            niacin = null,
            vitaminB6 = null,
            vitaminB12 = null,
            sodium = null,
            potassium = null
        )

    private fun buildNutritionTextFromItems(
        foodItems: List<ResultFoodItem>
    ): String {
        if (foodItems.isEmpty()) return "沒有辨識到食材"

        fun nutrientLine(label: String, value: Double?, unit: String): String =
            "$label：${value?.let { "${formatSmartNumber(it)} $unit" } ?: "無資料"}"

        return buildString {
            appendLine("各食材營養資料：")
            foodItems.forEachIndexed { index, item ->
                appendLine()
                appendLine("${index + 1}. ${item.name}")
                appendLine("推估份量：${item.estimatedGrams?.let { "${formatSmartNumber(it)}克" } ?: "未估算"}")
                appendLine(nutrientLine("熱量", item.calories, "kcal"))
                appendLine(nutrientLine("蛋白質", item.protein, "g"))
                appendLine(nutrientLine("脂肪", item.fat, "g"))
                appendLine(nutrientLine("碳水", item.carbs, "g"))
                appendLine(nutrientLine("膳食纖維", item.fiber, "g"))
                appendLine(nutrientLine("維生素 A", item.vitaminA, "μg RE"))
                appendLine(nutrientLine("維生素 D", item.vitaminD, "μg"))
                appendLine(nutrientLine("維生素 E", item.vitaminE, "mg"))
                appendLine(nutrientLine("維生素 K1", item.vitaminK1, "μg"))
                appendLine(nutrientLine("維生素 C", item.vitaminC, "mg"))
                appendLine(nutrientLine("維生素 B1", item.vitaminB1, "mg"))
                appendLine(nutrientLine("維生素 B2", item.vitaminB2, "mg"))
                appendLine(nutrientLine("菸鹼素", item.niacin, "mg NE"))
                appendLine(nutrientLine("維生素 B6", item.vitaminB6, "mg"))
                appendLine(nutrientLine("維生素 B12", item.vitaminB12, "μg"))
                appendLine(nutrientLine("鈉", item.sodium, "mg"))
                appendLine(nutrientLine("鉀", item.potassium, "mg"))
            }
        }.trim()
    }

    private fun showNutritionSummary(
        foodItems: List<ResultFoodItem>
    ) {
        val calculatedCalories =
            foodItems.sumOf {
                it.calories ?: 0.0
            }

        val totalCalories =
            if (calculatedCalories > 0.0) {
                calculatedCalories
            } else if (hasManualEdits) {
                0.0
            } else {
                kcal.toDouble()
            }

        val hasCalorieData = foodItems.isNotEmpty() &&
                foodItems.all { it.calories != null }
        binding.txtTotalCalories.text = if (hasCalorieData) {
            "${formatWholeNumber(totalCalories)} kcal"
        } else {
            "待確認"
        }

        binding.txtTotalCarbs.text = if (foodItems.isNotEmpty() && foodItems.all { it.carbs != null }) {
            "${formatNumber(foodItems.sumOf { it.carbs ?: 0.0 })} g"
        } else {
            "待確認"
        }

        binding.txtTotalProtein.text = if (foodItems.isNotEmpty() && foodItems.all { it.protein != null }) {
            "${formatNumber(foodItems.sumOf { it.protein ?: 0.0 })} g"
        } else {
            "待確認"
        }

        binding.txtTotalFat.text = if (foodItems.isNotEmpty() && foodItems.all { it.fat != null }) {
            "${formatNumber(foodItems.sumOf { it.fat ?: 0.0 })} g"
        } else {
            "待確認"
        }
    }

    private fun showFoodList(
        foodItems: List<ResultFoodItem>
    ) {
        binding.foodListContainer
            .removeAllViews()

        if (foodItems.isNotEmpty()) {
            foodItems.forEachIndexed { index, item ->
                addFoodRow(
                    index = index,
                    name = item.name,
                    calories = item.calories,
                    estimatedGrams =
                        item.estimatedGrams
                )
            }

            return
        }

        addEmptyFoodMessage()
    }

    private fun addFoodRow(
        index: Int,
        name: String,
        calories: Double?,
        estimatedGrams: Double?
    ) {
        val row =
            LinearLayout(requireContext()).apply {
                layoutParams =
                    LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply {
                        topMargin = dpToPx(14)
                        bottomMargin = dpToPx(8)
                    }

                orientation =
                    LinearLayout.HORIZONTAL

                gravity =
                    Gravity.CENTER_VERTICAL

                setPadding(
                    0,
                    dpToPx(4),
                    0,
                    dpToPx(4)
                )
            }

        val nameText =
            TextView(requireContext()).apply {
                layoutParams =
                    LinearLayout.LayoutParams(
                        0,
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        1f
                    )

                text = name
                textSize = 16f

                setTextColor(
                    Color.WHITE
                )

                setTypeface(
                    typeface,
                    Typeface.BOLD
                )
            }

        val calorieText =
            TextView(requireContext()).apply {
                layoutParams =
                    LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    )

                val portionText =
                    formatPortion(
                        estimatedGrams
                    )

                text = if (calories == null) {
                    "熱量待確認 / $portionText"
                } else {
                    "${formatWholeNumber(calories)} kcal / $portionText"
                }

                textSize = 14f
                gravity = Gravity.END

                setTextColor(
                    Color.parseColor("#C9CFDA")
                )
            }

        row.addView(nameText)
        row.addView(calorieText)

        row.isClickable = true
        row.isFocusable = true
        row.setBackgroundResource(
            android.R.drawable.list_selector_background
        )
        row.setOnClickListener {
            showEditFoodDialog(index)
        }

        binding.foodListContainer
            .addView(row)
    }

    private fun addEmptyFoodMessage() {
        val emptyText =
            TextView(requireContext()).apply {
                layoutParams =
                    LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply {
                        topMargin = dpToPx(16)
                    }

                text = "沒有辨識到食材"
                textSize = 15f

                setTextColor(
                    Color.parseColor("#ADB4C2")
                )
            }

        binding.foodListContainer
            .addView(emptyText)
    }

    private fun showMicronutrients(
        foodItems: List<ResultFoodItem>
    ) {
        binding.txtMicronutrients.text =
            buildMicronutrientDisplay(
                foodItems
            )
    }

    private fun buildMicronutrientDisplay(
        foodItems: List<ResultFoodItem>
    ): String {
        if (foodItems.isEmpty()) {
            return "尚未取得維生素與礦物質資料。"
        }

        val hasAnyData =
            foodItems.any { item ->
                MICRO_NUTRIENTS.any { spec ->
                    spec.valueOf(item) != null
                }
            }

        if (!hasAnyData) {
            return "資料庫已找到食物，但這些食物的維生素與礦物質欄位目前沒有資料。"
        }

        return buildString {
            appendLine("【各食材】")

            foodItems.forEach { item ->
                val availableSpecs =
                    MICRO_NUTRIENTS.filter { spec ->
                        spec.valueOf(item) != null
                    }

                if (availableSpecs.isNotEmpty()) {
                    appendLine()

                    appendLine(
                        "${item.name}（${
                            formatPortion(
                                item.estimatedGrams
                            )
                        }）"
                    )

                    availableSpecs.forEach { spec ->
                        spec.valueOf(item)
                            ?.let { value ->
                                appendLine(
                                    "${spec.label}：" +
                                            "${formatSmartNumber(value)} " +
                                            spec.unit
                                )
                            }
                    }
                }
            }

            appendLine()
            appendLine(
                "【本餐合計／一般每日參考值】"
            )

            ALL_NUTRIENTS.forEach { spec ->
                val values =
                    foodItems.mapNotNull { item ->
                        spec.valueOf(item)
                    }

                if (values.isEmpty()) {
                    return@forEach
                }

                val total =
                    values.sum()

                val dailyReference =
                    spec.dailyReference

                if (dailyReference == null) {
                    appendLine(
                        "${spec.label}：" +
                                "${formatSmartNumber(total)} " +
                                "${spec.unit}" +
                                "（每日參考值未訂定）"
                    )
                } else {
                    val percent =
                        total /
                                dailyReference *
                                100.0

                    appendLine(
                        "${spec.label}：" +
                                "${formatSmartNumber(total)} " +
                                "${spec.unit} / " +
                                "每日 ${formatSmartNumber(dailyReference)} " +
                                "${spec.unit} " +
                                "（${formatNumber(percent)}%）"
                    )
                }
            }

            appendLine()

            append(
                "每日參考值採台灣四歲以上一般標示基準；" +
                        "實際需求會因年齡、性別與身體狀況不同。"
            )
        }
    }

    private fun showAdvice(
        foodItems: List<ResultFoodItem>
    ) {
        val hasMicronutrients =
            foodItems.any { item ->
                MICRO_NUTRIENTS.any { spec ->
                    spec.valueOf(item) != null
                }
            }

        binding.txtAdvice.text =
            when {
                foodItems.isEmpty() -> {
                    "建議：已完成辨識，但部分食材尚未取得營養資料。"
                }

                foodItems.none { it.calories != null || it.protein != null || it.carbs != null || it.fat != null } -> {
                    "建議：辨識成功，但目前沒有可計算的份量與營養資料。請點選食材填寫重量與確認名稱。"
                }

                !hasMicronutrients -> {
                    "建議：部分營養資料已取得，維生素與礦物質可能仍缺少數值。"
                }

                else -> {
                    "建議：本次共辨識到 ${foodItems.size} 種食材，" +
                            "完整營養素請查看下方區塊。"
                }
            }
    }

    private fun setupButtons() {
        binding.btnAddFood
            .setOnClickListener {
                showEditFoodDialog(null)
            }

        binding.btnAnalyzeMeal
            .setOnClickListener {
                analyzeMealWithAi()
            }

        binding.btnSave
            .setOnClickListener {
                saveToHistory()
            }

        binding.btnRetake
            .setOnClickListener {
                if (photoPath.isNotBlank()) {
                    runCatching {
                        File(photoPath).delete()
                    }
                }

                parentFragmentManager
                    .beginTransaction()
                    .replace(
                        R.id.fragmentContainer,
                        CameraFragment()
                    )
                    .commit()
            }

        binding.btnBack
            .setOnClickListener {
                val popped =
                    parentFragmentManager
                        .popBackStackImmediate()

                if (!popped) {
                    parentFragmentManager
                        .beginTransaction()
                        .replace(
                            R.id.fragmentContainer,
                            HomeFragment()
                        )
                        .commit()
                }
            }
    }

    private fun analyzeMealWithAi() {
        if (photoPath.isBlank()) {
            showToast(
                "找不到餐點照片"
            )
            return
        }

        val bitmap =
            decodeSampledBitmap(
                photoPath,
                1024,
                1024
            )

        if (bitmap == null) {
            showToast(
                "照片讀取失敗"
            )
            return
        }

        setAiLoading(true)

        binding.cardAiAdvice.visibility =
            View.VISIBLE

        binding.txtAiAdvice.text =
            "AI 正在分析照片、營養資料與今日飲食紀錄，請稍候……"

        viewLifecycleOwner.lifecycleScope
            .launch {
                try {
                    aiAdvice =
                        generateMealAdviceWithRetry(
                            bitmap = bitmap,
                            promptText =
                                buildMealPrompt()
                        )

                    binding.txtAiAdvice.text =
                        aiAdvice

                } catch (exception: Exception) {
                    binding.txtAiAdvice.text =
                        "AI 本餐分析失敗。\n\n" +
                                "錯誤內容：\n" +
                                (exception.message
                                    ?: "未知錯誤") +
                                "\n\n辨識結果與營養資料仍可正常儲存。"

                    showToast(
                        "AI 本餐分析失敗"
                    )

                } finally {
                    setAiLoading(false)
                }
            }
    }

    private fun buildMealPrompt(): String {
        val calculatedCalories =
            parsedFoodItems.sumOf {
                it.calories ?: 0.0
            }

        val currentMealCalories =
            if (calculatedCalories > 0.0) {
                calculatedCalories
            } else {
                kcal.toDouble()
            }

        val completeNutrition =
            nutritionText.ifBlank {
                foodName.ifBlank {
                    "沒有明確辨識結果"
                }
            }

        return """
你是 AI FoodCoach 的專業健身與營養教練。

請同時分析使用者剛拍攝的餐點、影像辨識結果、SQLite 營養資料、今天先前的飲食歷史、健身目標，以及 Health Connect 資料。

【使用者資料】
- 性別：${prefs.getUserGender()}
- 年齡：${prefs.getUserAge()} 歲
- 身高：${prefs.getUserHeight()} 公分
- 目前體重：${prefs.getCurrentWeightCard()} 公斤
- 目前體脂：${prefs.getBodyFat()}%
- 健身目標：${prefs.getFitnessGoal()}
- 最終目標體重：${prefs.getTargetWeightValue()} 公斤
- 最終目標體脂：${prefs.getTargetBodyFat()}%
- 每日熱量參考：${prefs.getTdee()} 大卡
- 今日已存入歷史的熱量：${prefs.getTodayTotalKcal()} 大卡
- 今日步數：${prefs.getSteps()} 步
- 今日運動時間：${prefs.getExerciseMinutes()} 分鐘
- 今日運動消耗：${prefs.getExerciseKcal()} 大卡

【今天先前的飲食紀錄】
${prefs.getTodayFoodSummary()}

【本次完整營養資料】
$completeNutrition

【本次餐點總熱量】
${formatWholeNumber(currentMealCalories)} 大卡

請使用繁體中文、清楚條列並控制在 500 字內，說明：
1. 照片與辨識結果是否大致相符。
2. 本餐營養優點。
3. 可能不足或過量的營養素。
4. 是否符合目前健身目標。
5. 結合今日飲食提供下一餐具體建議。
6. 若份量無法準確判斷，說明數值只是估算。

不要進行疾病診斷，也不要建議極端節食。
        """.trimIndent()
    }

    private suspend fun generateMealAdviceWithRetry(
        bitmap: Bitmap,
        promptText: String,
        maxAttempts: Int = 3
    ): String {
        var lastException: Exception? =
            null

        repeat(maxAttempts) { attempt ->
            try {
                val prompt =
                    content {
                        image(bitmap)
                        text(promptText)
                    }

                val answer =
                    model.generateContent(prompt).text

                if (answer.isNullOrBlank()) {
                    throw IllegalStateException(
                        "AI 沒有回傳本餐分析內容"
                    )
                }

                return answer

            } catch (exception: Exception) {
                lastException =
                    exception

                val message =
                    exception
                        .message
                        .orEmpty()
                        .lowercase()

                val retryable =
                    message.contains("high demand") ||
                            message.contains("temporarily") ||
                            message.contains("unavailable") ||
                            message.contains("resource exhausted") ||
                            message.contains("too many requests") ||
                            message.contains("429") ||
                            message.contains("503")

                if (!retryable ||
                    attempt == maxAttempts - 1
                ) {
                    throw exception
                }

                delay(
                    (attempt + 1) *
                            2000L
                )
            }
        }

        throw lastException
            ?: IllegalStateException(
                "AI 本餐分析失敗"
            )
    }

    private fun saveToHistory() {
        if (parsedFoodItems.isEmpty() || parsedFoodItems.any { it.calories == null }) {
            showToast("有食材尚未計算熱量，請點選該食材確認名稱及重量後再儲存")
            return
        }
        viewLifecycleOwner.lifecycleScope
            .launch {
                try {
                    val calculatedCalories =
                        parsedFoodItems.sumOf {
                            it.calories ?: 0.0
                        }

                    val savedKcal =
                        if (calculatedCalories > 0.0) {
                            calculatedCalories.roundToInt()
                        } else if (hasManualEdits) {
                            0
                        } else {
                            kcal
                        }

                    val savedAdvice =
                        buildString {
                            append(nutritionText)

                            if (aiAdvice.isNotBlank()) {
                                if (isNotEmpty()) {
                                    append("\n\n")
                                }

                                append(
                                    "【AI 個人化飲食建議】\n"
                                )

                                append(aiAdvice)
                            }
                        }

                    val savedProteinG =
                        parsedFoodItems.sumOf {
                            it.protein ?: 0.0
                        }

                    val savedCarbsG =
                        parsedFoodItems.sumOf {
                            it.carbs ?: 0.0
                        }

                    val savedFatG =
                        parsedFoodItems.sumOf {
                            it.fat ?: 0.0
                        }

                    val savedFiberG =
                        parsedFoodItems.sumOf {
                            it.fiber ?: 0.0
                        }

                    val savedSodiumMg =
                        parsedFoodItems.sumOf {
                            it.sodium ?: 0.0
                        }

                    val savedPotassiumMg =
                        parsedFoodItems.sumOf {
                            it.potassium ?: 0.0
                        }

                    prefs.appendHistory(
                        photoPath = photoPath,
                        kcal = savedKcal,
                        foodName = foodName,
                        advice = savedAdvice,
                        timestamp =
                            System.currentTimeMillis(),
                        proteinG = savedProteinG,
                        carbsG = savedCarbsG,
                        fatG = savedFatG,
                        fiberG = savedFiberG,
                        sodiumMg = savedSodiumMg,
                        potassiumMg = savedPotassiumMg,
                        nutritionRecorded =
                            parsedFoodItems.any { it.calories != null || it.carbs != null || it.protein != null || it.fat != null }
                    )

                    showToast(
                        "已存入歷史紀錄"
                    )

                    parentFragmentManager
                        .popBackStack(
                            null,
                            androidx.fragment.app.FragmentManager
                                .POP_BACK_STACK_INCLUSIVE
                        )

                    parentFragmentManager
                        .beginTransaction()
                        .replace(
                            R.id.fragmentContainer,
                            HomeFragment()
                        )
                        .commit()

                } catch (exception: Exception) {
                    showToast(
                        "儲存失敗：${exception.message}"
                    )
                }
            }
    }

    private fun setAiLoading(
        loading: Boolean
    ) {
        binding.progressAi.visibility =
            if (loading) {
                View.VISIBLE
            } else {
                View.GONE
            }

        binding.btnAnalyzeMeal.isEnabled =
            !loading

        binding.btnAddFood.isEnabled =
            !loading

        binding.btnSave.isEnabled =
            !loading

        binding.btnRetake.isEnabled =
            !loading

        binding.btnBack.isEnabled =
            !loading
    }

    private fun parseFoodItems(
        text: String
    ): List<ResultFoodItem> {
        if (text.isBlank()) {
            return emptyList()
        }

        val blocks =
            text
                .trim()
                .split(
                    Regex("\\n\\s*\\n")
                )
                .map {
                    it.trim()
                }
                .filter {
                    it.isNotBlank()
                }

        val results =
            mutableListOf<ResultFoodItem>()

        blocks.forEach { block ->
            val lines =
                block
                    .lines()
                    .map {
                        it.trim()
                    }
                    .filter {
                        it.isNotBlank()
                    }

            if (lines.isEmpty()) {
                return@forEach
            }

            val firstLine =
                lines.first()

            if (isSummaryHeading(firstLine)) {
                return@forEach
            }

            val looksLikeFood =
                lines.any {
                    normalizedLabel(it) in setOf(
                        "熱量",
                        "蛋白質",
                        "脂肪",
                        "碳水",
                        "碳水化合物",
                        "膳食纖維",
                        "維生素a",
                        "維生素d",
                        "鈉",
                        "鉀"
                    )
                }

            if (!looksLikeFood) {
                return@forEach
            }

            val cleanFirstLine =
                firstLine
                    .replace(
                        Regex("^\\d+\\.\\s*"),
                        ""
                    )
                    .trim()

            val bracketMatch =
                Regex(
                    "[（(]([^）)]+)[）)]$"
                ).find(cleanFirstLine)

            val bracketText =
                bracketMatch
                    ?.groupValues
                    ?.getOrNull(1)
                    .orEmpty()

            val bracketGramValue =
                extractGramValue(
                    bracketText
                )

            /*
             * 只有括號中為重量才移除。
             * 「去皮清肉（土雞）」會完整保留。
             */
            val parsedName =
                if (bracketMatch != null &&
                    bracketGramValue != null
                ) {
                    cleanFirstLine
                        .removeRange(
                            bracketMatch.range
                        )
                        .trim()
                } else {
                    cleanFirstLine
                }

            val explicitUnitText =
                findTextAfterLabels(
                    lines,
                    "單位"
                )

            val estimatedGrams =
                findNullableNumberAfterLabels(
                    lines,
                    "推估份量",
                    "估算份量",
                    "份量"
                )
                    ?: extractGramValue(
                        explicitUnitText
                    )
                    ?: bracketGramValue

            results.add(
                ResultFoodItem(
                    name =
                        parsedName,

                    confidence =
                        findNullableNumberAfterLabels(
                            lines,
                            "辨識信心度",
                            "信心值",
                            "信心度"
                        ) ?: 0.0,

                    estimatedGrams =
                        estimatedGrams,

                    calories =
                        findNullableNumberAfterLabels(
                            lines,
                            "熱量"
                        ),

                    protein =
                        findNullableNumberAfterLabels(
                            lines,
                            "蛋白質"
                        ),

                    fat =
                        findNullableNumberAfterLabels(
                            lines,
                            "脂肪"
                        ),

                    carbs =
                        findNullableNumberAfterLabels(
                            lines,
                            "碳水",
                            "碳水化合物"
                        ),

                    fiber =
                        findNullableNumberAfterLabels(
                            lines,
                            "膳食纖維"
                        ),

                    vitaminA =
                        findNullableNumberAfterLabels(
                            lines,
                            "維生素 A",
                            "維生素A"
                        ),

                    vitaminD =
                        findNullableNumberAfterLabels(
                            lines,
                            "維生素 D",
                            "維生素D"
                        ),

                    vitaminE =
                        findNullableNumberAfterLabels(
                            lines,
                            "維生素 E",
                            "維生素E"
                        ),

                    vitaminK1 =
                        findNullableNumberAfterLabels(
                            lines,
                            "維生素 K1",
                            "維生素K1"
                        ),

                    vitaminC =
                        findNullableNumberAfterLabels(
                            lines,
                            "維生素 C",
                            "維生素C"
                        ),

                    vitaminB1 =
                        findNullableNumberAfterLabels(
                            lines,
                            "維生素 B1",
                            "維生素B1"
                        ),

                    vitaminB2 =
                        findNullableNumberAfterLabels(
                            lines,
                            "維生素 B2",
                            "維生素B2"
                        ),

                    niacin =
                        findNullableNumberAfterLabels(
                            lines,
                            "菸鹼素"
                        ),

                    vitaminB6 =
                        findNullableNumberAfterLabels(
                            lines,
                            "維生素 B6",
                            "維生素B6"
                        ),

                    vitaminB12 =
                        findNullableNumberAfterLabels(
                            lines,
                            "維生素 B12",
                            "維生素B12"
                        ),

                    sodium =
                        findNullableNumberAfterLabels(
                            lines,
                            "鈉"
                        ),

                    potassium =
                        findNullableNumberAfterLabels(
                            lines,
                            "鉀"
                        )
                )
            )
        }

        return results
    }

    /**
     * Roboflow 有時會針對同一種食物回傳兩筆辨識結果。
     * 結果頁以食物名稱合併，讓畫面只顯示一列；克數與營養素加總，
     * 辨識信心度則保留同組中最高的一筆。
     */
    private fun mergeDuplicateFoodItems(
        foodItems: List<ResultFoodItem>
    ): List<ResultFoodItem> {
        return foodItems
            .groupBy { item ->
                item.name
                    .replace(
                        Regex("\\s+"),
                        ""
                    )
                    .lowercase(
                        Locale.TAIWAN
                    )
            }
            .values
            .map { sameNameItems ->
                if (sameNameItems.size == 1) {
                    return@map sameNameItems.first()
                }

                val firstItem =
                    sameNameItems.first()

                ResultFoodItem(
                    name = firstItem.name,
                    confidence =
                        sameNameItems.maxOf {
                            it.confidence
                        },
                    estimatedGrams =
                        sameNameItems
                            .map {
                                it.estimatedGrams
                            }
                            .sumOrNull(),
                    calories =
                        sameNameItems
                            .map {
                                it.calories
                            }
                            .sumOrNull(),
                    protein =
                        sameNameItems
                            .map {
                                it.protein
                            }
                            .sumOrNull(),
                    fat =
                        sameNameItems
                            .map {
                                it.fat
                            }
                            .sumOrNull(),
                    carbs =
                        sameNameItems
                            .map {
                                it.carbs
                            }
                            .sumOrNull(),
                    fiber =
                        sameNameItems
                            .map {
                                it.fiber
                            }
                            .sumOrNull(),
                    vitaminA =
                        sameNameItems
                            .map {
                                it.vitaminA
                            }
                            .sumOrNull(),
                    vitaminD =
                        sameNameItems
                            .map {
                                it.vitaminD
                            }
                            .sumOrNull(),
                    vitaminE =
                        sameNameItems
                            .map {
                                it.vitaminE
                            }
                            .sumOrNull(),
                    vitaminK1 =
                        sameNameItems
                            .map {
                                it.vitaminK1
                            }
                            .sumOrNull(),
                    vitaminC =
                        sameNameItems
                            .map {
                                it.vitaminC
                            }
                            .sumOrNull(),
                    vitaminB1 =
                        sameNameItems
                            .map {
                                it.vitaminB1
                            }
                            .sumOrNull(),
                    vitaminB2 =
                        sameNameItems
                            .map {
                                it.vitaminB2
                            }
                            .sumOrNull(),
                    niacin =
                        sameNameItems
                            .map {
                                it.niacin
                            }
                            .sumOrNull(),
                    vitaminB6 =
                        sameNameItems
                            .map {
                                it.vitaminB6
                            }
                            .sumOrNull(),
                    vitaminB12 =
                        sameNameItems
                            .map {
                                it.vitaminB12
                            }
                            .sumOrNull(),
                    sodium =
                        sameNameItems
                            .map {
                                it.sodium
                            }
                            .sumOrNull(),
                    potassium =
                        sameNameItems
                            .map {
                                it.potassium
                            }
                            .sumOrNull()
                )
            }
    }

    /**
     * 全部都是 null 時維持 null，避免把「沒有資料」誤顯示成 0。
     */
    private fun List<Double?>.sumOrNull(): Double? {
        val availableValues =
            mapNotNull {
                it
            }

        return if (availableValues.isEmpty()) {
            null
        } else {
            availableValues.sum()
        }
    }

    private fun isSummaryHeading(
        value: String
    ): Boolean {
        val clean =
            value
                .replace(" ", "")
                .lowercase()

        return clean.startsWith(
            "份量估算方式"
        ) ||
                clean.startsWith(
                    "各食材推估營養"
                ) ||
                clean.startsWith(
                    "各食材營養資料"
                ) ||
                clean.startsWith(
                    "本餐推估總營養"
                ) ||
                clean.startsWith(
                    "本餐總營養"
                ) ||
                clean.startsWith(
                    "本餐合計"
                ) ||
                clean.startsWith(
                    "資料庫未找到"
                ) ||
                clean.startsWith(
                    "已辨識"
                ) ||
                clean.startsWith(
                    "建議"
                ) ||
                clean.startsWith(
                    "【ai"
                )
    }

    private fun normalizedLabel(
        line: String
    ): String {
        return line
            .substringBefore("：")
            .substringBefore(":")
            .replace(" ", "")
            .lowercase()
    }

    private fun findNullableNumberAfterLabels(
        lines: List<String>,
        vararg labels: String
    ): Double? {
        val normalizedLabels =
            labels
                .map {
                    it
                        .replace(" ", "")
                        .lowercase()
                }
                .toSet()

        val line =
            lines.firstOrNull {
                normalizedLabel(it) in
                        normalizedLabels
            } ?: return null

        val valueText =
            if (line.contains("：")) {
                line.substringAfter("：")
            } else {
                line.substringAfter(
                    ":",
                    ""
                )
            }

        if (valueText.contains("無資料")) {
            return null
        }

        return Regex(
            "-?\\d+(\\.\\d+)?"
        )
            .find(valueText)
            ?.value
            ?.toDoubleOrNull()
    }

    private fun findTextAfterLabels(
        lines: List<String>,
        vararg labels: String
    ): String {
        val normalizedLabels =
            labels
                .map {
                    it
                        .replace(" ", "")
                        .lowercase()
                }
                .toSet()

        val line =
            lines.firstOrNull {
                normalizedLabel(it) in
                        normalizedLabels
            } ?: return ""

        return if (line.contains("：")) {
            line
                .substringAfter("：")
                .trim()
        } else {
            line
                .substringAfter(
                    ":",
                    ""
                )
                .trim()
        }
    }

    private fun extractGramValue(
        value: String
    ): Double? {
        if (value.isBlank()) {
            return null
        }

        val match =
            Regex(
                "(\\d+(?:\\.\\d+)?)\\s*(?:公克|克|g)",
                RegexOption.IGNORE_CASE
            ).find(value)

        return match
            ?.groupValues
            ?.getOrNull(1)
            ?.toDoubleOrNull()
    }

    private fun removeConfidenceText(
        value: String
    ): String {
        return value
            .replace(
                Regex(
                    "\\s+\\d+(\\.\\d+)?%$"
                ),
                ""
            )
            .trim()
    }

    private fun formatNumber(
        value: Double
    ): String {
        return String.format(
            Locale.TAIWAN,
            "%.1f",
            value
        )
    }

    private fun formatWholeNumber(
        value: Double
    ): String {
        return String.format(
            Locale.TAIWAN,
            "%.0f",
            value
        )
    }

    private fun formatSmartNumber(
        value: Double
    ): String {
        return when {
            value ==
                    value.toLong().toDouble() -> {
                String.format(
                    Locale.TAIWAN,
                    "%.0f",
                    value
                )
            }

            kotlin.math.abs(value) < 0.1 -> {
                String.format(
                    Locale.TAIWAN,
                    "%.2f",
                    value
                )
            }

            else -> {
                String.format(
                    Locale.TAIWAN,
                    "%.1f",
                    value
                )
            }
        }
    }

    private fun formatPortion(
        estimatedGrams: Double?
    ): String {
        return if (estimatedGrams != null &&
            estimatedGrams > 0.0
        ) {
            "約 ${formatNumber(estimatedGrams)} g"
        } else {
            "份量未估算"
        }
    }

    private fun dpToPx(
        dp: Int
    ): Int {
        return (
                dp *
                        resources
                            .displayMetrics
                            .density
                ).toInt()
    }

    private fun decodeSampledBitmap(
        filePath: String,
        requestedWidth: Int,
        requestedHeight: Int
    ): Bitmap? {
        val options =
            BitmapFactory.Options().apply {
                inJustDecodeBounds =
                    true
            }

        BitmapFactory.decodeFile(
            filePath,
            options
        )

        options.inSampleSize =
            calculateInSampleSize(
                options,
                requestedWidth,
                requestedHeight
            )

        options.inJustDecodeBounds =
            false

        return BitmapFactory.decodeFile(
            filePath,
            options
        )
    }

    private fun calculateInSampleSize(
        options: BitmapFactory.Options,
        requestedWidth: Int,
        requestedHeight: Int
    ): Int {
        val originalHeight =
            options.outHeight

        val originalWidth =
            options.outWidth

        var sampleSize = 1

        if (originalHeight > requestedHeight ||
            originalWidth > requestedWidth
        ) {
            val halfHeight =
                originalHeight / 2

            val halfWidth =
                originalWidth / 2

            while (
                halfHeight / sampleSize >=
                requestedHeight &&
                halfWidth / sampleSize >=
                requestedWidth
            ) {
                sampleSize *= 2
            }
        }

        return sampleSize.coerceAtLeast(1)
    }

    private fun showToast(
        message: String
    ) {
        if (!isAdded) {
            return
        }

        Toast.makeText(
            requireContext(),
            message,
            Toast.LENGTH_SHORT
        ).show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private data class ResultFoodItem(
        val name: String,
        val confidence: Double,
        val estimatedGrams: Double?,
        val calories: Double?,
        val protein: Double?,
        val fat: Double?,
        val carbs: Double?,
        val fiber: Double?,
        val vitaminA: Double?,
        val vitaminD: Double?,
        val vitaminE: Double?,
        val vitaminK1: Double?,
        val vitaminC: Double?,
        val vitaminB1: Double?,
        val vitaminB2: Double?,
        val niacin: Double?,
        val vitaminB6: Double?,
        val vitaminB12: Double?,
        val sodium: Double?,
        val potassium: Double?
    )

    private data class NutrientDisplaySpec(
        val label: String,
        val unit: String,
        val dailyReference: Double?,
        val valueOf:
            (ResultFoodItem) -> Double?
    )

    companion object {

        private const val ARG_PHOTO_PATH =
            "photo_path"

        private const val ARG_FOOD_NAME =
            "food_name"

        private const val ARG_KCAL =
            "kcal"

        private const val ARG_ADVICE =
            "advice"

        private val MICRO_NUTRIENTS =
            listOf(
                NutrientDisplaySpec(
                    "膳食纖維",
                    "g",
                    25.0
                ) {
                    it.fiber
                },
                NutrientDisplaySpec(
                    "維生素 A",
                    "μg RE",
                    700.0
                ) {
                    it.vitaminA
                },
                NutrientDisplaySpec(
                    "維生素 D",
                    "μg",
                    10.0
                ) {
                    it.vitaminD
                },
                NutrientDisplaySpec(
                    "維生素 E",
                    "mg",
                    13.0
                ) {
                    it.vitaminE
                },
                NutrientDisplaySpec(
                    "維生素 K1",
                    "μg",
                    120.0
                ) {
                    it.vitaminK1
                },
                NutrientDisplaySpec(
                    "維生素 C",
                    "mg",
                    100.0
                ) {
                    it.vitaminC
                },
                NutrientDisplaySpec(
                    "維生素 B1",
                    "mg",
                    1.4
                ) {
                    it.vitaminB1
                },
                NutrientDisplaySpec(
                    "維生素 B2",
                    "mg",
                    1.6
                ) {
                    it.vitaminB2
                },
                NutrientDisplaySpec(
                    "菸鹼素",
                    "mg NE",
                    18.0
                ) {
                    it.niacin
                },
                NutrientDisplaySpec(
                    "維生素 B6",
                    "mg",
                    1.6
                ) {
                    it.vitaminB6
                },
                NutrientDisplaySpec(
                    "維生素 B12",
                    "μg",
                    2.4
                ) {
                    it.vitaminB12
                },
                NutrientDisplaySpec(
                    "鈉",
                    "mg",
                    2000.0
                ) {
                    it.sodium
                },
                NutrientDisplaySpec(
                    "鉀",
                    "mg",
                    null
                ) {
                    it.potassium
                }
            )

        private val ALL_NUTRIENTS =
            listOf(
                NutrientDisplaySpec(
                    "熱量",
                    "kcal",
                    2000.0
                ) {
                    it.calories
                },
                NutrientDisplaySpec(
                    "蛋白質",
                    "g",9.0
                ) {
                    it.protein
                },
                NutrientDisplaySpec(
                    "脂肪",
                    "g",
                    60.0
                ) {
                    it.fat
                },
                NutrientDisplaySpec(
                    "碳水化合物",
                    "g",
                    300.0
                ) {
                    it.carbs
                }
            ) + MICRO_NUTRIENTS

        fun newInstance(
            photoPath: String,
            foodName: String,
            kcal: Int,
            advice: String
        ): ResultFragment {
            return ResultFragment().apply {
                arguments =
                    Bundle().apply {
                        putString(
                            ARG_PHOTO_PATH,
                            photoPath
                        )

                        putString(
                            ARG_FOOD_NAME,
                            foodName
                        )

                        putInt(
                            ARG_KCAL,
                            kcal
                        )

                        putString(
                            ARG_ADVICE,
                            advice
                        )
                    }
            }
        }
    }
}
