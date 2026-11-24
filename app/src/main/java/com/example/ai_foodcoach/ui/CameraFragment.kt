
package com.example.ai_foodcoach.ui

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.ai_foodcoach.BuildConfig
import com.example.ai_foodcoach.R
import com.example.ai_foodcoach.data.FoodDatabaseHelper
import com.example.ai_foodcoach.data.FoodNutrition
import com.example.ai_foodcoach.databinding.FragmentCameraBinding
import com.example.ai_foodcoach.network.ImageBase64Utils
import com.example.ai_foodcoach.network.RoboflowClient
import com.example.ai_foodcoach.network.RoboflowImageInput
import com.example.ai_foodcoach.network.RoboflowInputs
import com.example.ai_foodcoach.network.RoboflowRequest
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

class CameraFragment : Fragment() {

    private var _binding: FragmentCameraBinding? = null

    private val binding: FragmentCameraBinding
        get() = _binding!!

    private var imageCapture: ImageCapture? = null

    private val foodDatabaseHelper by lazy {
        FoodDatabaseHelper(
            requireContext().applicationContext
        )
    }

    // 從 local.properties 經 BuildConfig 取得金鑰
    private val roboflowApiKey: String
        get() = BuildConfig.ROBOFLOW_API_KEY.trim()

    // ========================================
    // 權限與相簿
    // ========================================

    private val requestCameraPermission =
        registerForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { granted ->

            if (granted) {
                startCamera()
            } else {
                showToast("未允許相機權限")
            }
        }

    private val selectPhotoLauncher =
        registerForActivityResult(
            ActivityResultContracts.GetContent()
        ) { uri ->

            if (uri != null) {
                importPhotoFromGallery(uri)
            }
        }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {

        _binding = FragmentCameraBinding.inflate(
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
        super.onViewCreated(view, savedInstanceState)

        binding.btnBack.setOnClickListener {
            parentFragmentManager.popBackStack()
        }

        binding.btnCapture.setOnClickListener {
            takePhoto()
        }

        binding.btnImportPhoto.setOnClickListener {
            selectPhotoLauncher.launch("image/*")
        }

        checkCameraPermission()
    }

    // ========================================
    // 檢查相機權限
    // ========================================

    private fun checkCameraPermission() {

        val granted = ContextCompat.checkSelfPermission(
            requireContext(),
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED

        if (granted) {
            startCamera()
        } else {
            requestCameraPermission.launch(
                Manifest.permission.CAMERA
            )
        }
    }

    // ========================================
    // CameraX 相機預覽
    // ========================================

    private fun startCamera() {

        val cameraProviderFuture =
            ProcessCameraProvider.getInstance(
                requireContext()
            )

        cameraProviderFuture.addListener({

            try {

                val provider =
                    cameraProviderFuture.get()

                val preview = Preview.Builder()
                    .build()
                    .also {
                        val currentBinding =
                            _binding ?: return@addListener

                        it.setSurfaceProvider(
                            currentBinding.previewView.surfaceProvider
                        )
                    }

                imageCapture = ImageCapture.Builder()
                    .setCaptureMode(
                        ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY
                    )
                    .build()

                provider.unbindAll()

                val camera = provider.bindToLifecycle(
                    viewLifecycleOwner,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    imageCapture
                )

                val exposureState =
                    camera.cameraInfo.exposureState

                if (
                    exposureState.isExposureCompensationSupported
                ) {

                    val range =
                        exposureState.exposureCompensationRange

                    val exposure =
                        DEFAULT_EXPOSURE_COMPENSATION.coerceIn(
                            range.lower,
                            range.upper
                        )

                    camera.cameraControl
                        .setExposureCompensationIndex(exposure)

                    Log.d(
                        LOG_TAG,
                        "相機曝光補償：$exposure"
                    )
                }

            } catch (e: Exception) {

                Log.e(
                    LOG_TAG,
                    "CameraX 啟動失敗",
                    e
                )

                showToast(
                    "相機啟動失敗：${e.message}"
                )
            }

        }, ContextCompat.getMainExecutor(requireContext()))
    }

    // ========================================
    // 拍照
    // ========================================

    private fun takePhoto() {

        val capture = imageCapture ?: run {
            showToast("相機尚未準備完成")
            return
        }

        setAnalysisButtonsEnabled(false)

        val photoDirectory = File(
            requireContext().getExternalFilesDir(null),
            "photos"
        ).apply {
            mkdirs()
        }

        val time = SimpleDateFormat(
            "yyyyMMdd_HHmmss_SSS",
            Locale.TAIWAN
        ).format(Date())

        val photoFile = File(
            photoDirectory,
            "IMG_$time.jpg"
        )

        val options = ImageCapture.OutputFileOptions
            .Builder(photoFile)
            .build()

        capture.takePicture(
            options,
            ContextCompat.getMainExecutor(requireContext()),
            object : ImageCapture.OnImageSavedCallback {

                override fun onImageSaved(
                    outputFileResults:
                    ImageCapture.OutputFileResults
                ) {

                    Log.d(
                        LOG_TAG,
                        "拍照成功：${photoFile.absolutePath}"
                    )

                    sendPhotoToRoboflow(photoFile)
                }

                override fun onError(
                    exception: ImageCaptureException
                ) {

                    Log.e(
                        LOG_TAG,
                        "拍照失敗",
                        exception
                    )

                    setAnalysisButtonsEnabled(true)

                    showToast(
                        "拍照失敗：${exception.message}"
                    )
                }
            }
        )
    }

    // ========================================
    // 從相簿匯入照片
    // ========================================

    private fun importPhotoFromGallery(
        photoUri: Uri
    ) {

        setAnalysisButtonsEnabled(false)

        viewLifecycleOwner.lifecycleScope.launch {

            try {

                val photoFile = withContext(
                    Dispatchers.IO
                ) {
                    copyGalleryPhotoToApp(photoUri)
                }

                sendPhotoToRoboflow(photoFile)

            } catch (e: CancellationException) {
                throw e

            } catch (e: Exception) {

                Log.e(
                    LOG_TAG,
                    "匯入相簿照片失敗",
                    e
                )

                showToast(
                    "匯入失敗：${e.message}"
                )

                setAnalysisButtonsEnabled(true)
            }
        }
    }

    private fun copyGalleryPhotoToApp(
        uri: Uri
    ): File {

        val directory = File(
            requireContext().getExternalFilesDir(null),
            "photos"
        ).apply {
            mkdirs()
        }

        val time = SimpleDateFormat(
            "yyyyMMdd_HHmmss_SSS",
            Locale.TAIWAN
        ).format(Date())

        val outputFile = File(
            directory,
            "IMPORT_$time.jpg"
        )

        val input = requireContext()
            .contentResolver
            .openInputStream(uri)
            ?: throw IllegalStateException(
                "無法開啟選取的照片"
            )

        input.use { stream ->
            FileOutputStream(outputFile).use { output ->
                stream.copyTo(output)
            }
        }

        if (
            !outputFile.exists() ||
            outputFile.length() == 0L
        ) {
            throw IllegalStateException(
                "照片內容為空"
            )
        }

        return outputFile
    }

    // ========================================
    // 呼叫 Roboflow Workflow
    // ========================================

    private fun sendPhotoToRoboflow(
        photoFile: File
    ) {

        val apiKey = roboflowApiKey

        if (
            apiKey.isBlank() ||
            apiKey.contains("請填入") ||
            apiKey.contains("請貼上")
        ) {

            showToast("請先設定 Roboflow API Key")

            setAnalysisButtonsEnabled(true)
            return
        }

        viewLifecycleOwner.lifecycleScope.launch {

            try {

                showToast("正在辨識食物")

                val base64Image = withContext(
                    Dispatchers.IO
                ) {
                    ImageBase64Utils.fileToBase64(
                        file = photoFile,
                        maxWidth = 1920,
                        quality = 95
                    )
                }

                val request = RoboflowRequest(
                    apiKey = apiKey,
                    inputs = RoboflowInputs(
                        image = RoboflowImageInput(
                            type = "base64",
                            value = base64Image
                        )
                    )
                )

                val response = RoboflowClient.api
                    .detectFood(request)

                if (!response.isSuccessful) {

                    val errorMessage =
                        response.errorBody()
                            ?.string()
                            .orEmpty()

                    Log.e(
                        LOG_TAG,
                        "Roboflow HTTP ${response.code()}：" +
                                errorMessage
                    )

                    val message = when (response.code()) {
                        400 -> "傳送格式錯誤"
                        401 -> "API Key 無效"
                        403 -> "API Key 沒有 Workflow 權限"
                        404 -> "找不到 Roboflow Workflow"
                        429 -> "Roboflow 請求次數受限"
                        else -> "HTTP ${response.code()}"
                    }

                    showToast("辨識失敗：$message")
                    setAnalysisButtonsEnabled(true)

                    return@launch
                }

                val body = response.body()

                if (body == null) {
                    showToast("辨識失敗：沒有回傳資料")
                    setAnalysisButtonsEnabled(true)
                    return@launch
                }

                val rawDetections = parseDetections(
                    body.outputs
                )

                if (rawDetections.isEmpty()) {

                    showToast("未辨識到食物，請重新拍攝")
                    setAnalysisButtonsEnabled(true)

                    return@launch
                }

                // 每個偵測框都保留各自估算重量
                val detections = estimateFoodPortions(
                    rawDetections
                )

                detections.forEach { detection ->

                    Log.d(
                        "FOOD_PORTION",
                        "${detection.className} " +
                                "重量=${formatNumber(detection.estimatedGrams)}g " +
                                "占比=${formatNumber(detection.areaRatio * 100)}%"
                    )
                }

                // 對每一種食物查詢 SQLite
                val nutritionRecords = withContext(
                    Dispatchers.IO
                ) {

                    detections.mapNotNull { detection ->

                        try {

                            val food =
                                foodDatabaseHelper.findFoodByName(
                                    detection.className
                                )

                            if (food == null) {

                                Log.w(
                                    "FOOD_DATABASE",
                                    "查不到食物：" +
                                            detection.className
                                )

                                null

                            } else {

                                NutritionRecord(
                                    detection = detection,
                                    food = food
                                )
                            }

                        } catch (e: Exception) {

                            Log.e(
                                "FOOD_DATABASE",
                                "查詢失敗：" +
                                        detection.className,
                                e
                            )

                            null
                        }
                    }
                }

                Log.d(
                    LOG_TAG,
                    "辨識 ${detections.size} 項，" +
                            "資料庫匹配 ${nutritionRecords.size} 項"
                )

                // 將完整食材、重量與營養資料傳給結果頁
                val foodName = buildFoodName(
                    detections,
                    nutritionRecords
                )

                val nutritionText = buildNutritionText(
                    detections,
                    nutritionRecords
                )

                val totalCalories = sumNutrient(
                    nutritionRecords
                ) {
                    it.caloriesKcal
                }?.roundToInt() ?: 0

                if (!isAdded || _binding == null) {
                    return@launch
                }

                parentFragmentManager.beginTransaction()
                    .replace(
                        R.id.fragmentContainer,
                        ResultFragment.newInstance(
                            photoPath = photoFile.absolutePath,
                            foodName = foodName,
                            kcal = totalCalories,
                            advice = nutritionText
                        )
                    )
                    .addToBackStack(null)
                    .commit()

            } catch (e: CancellationException) {
                throw e

            } catch (e: Exception) {

                Log.e(
                    LOG_TAG,
                    "Roboflow 辨識失敗",
                    e
                )

                showToast(
                    "辨識失敗：${e.message}"
                )

                setAnalysisButtonsEnabled(true)
            }
        }
    }

    // ========================================
    // 解析 Roboflow 的 JSON
    // ========================================

    private fun parseDetections(
        outputs: List<JsonElement>
    ): List<DetectedFood> {

        val result = mutableListOf<DetectedFood>()

        outputs.forEach { output ->
            collectDetections(output, result)
        }

        return result.filter {
            it.className.isNotBlank()
        }
    }

    private fun collectDetections(
        element: JsonElement,
        result: MutableList<DetectedFood>
    ) {

        when {

            element.isJsonArray -> {

                element.asJsonArray.forEach { child ->
                    collectDetections(child, result)
                }
            }

            element.isJsonObject -> {

                val obj = element.asJsonObject

                val name = jsonString(
                    obj,
                    "class",
                    "class_name",
                    "label"
                )

                if (!name.isNullOrBlank()) {

                    val confidence = jsonDouble(
                        obj,
                        "confidence",
                        "score"
                    ) ?: 0.0

                    val x = jsonDouble(obj, "x") ?: 0.0
                    val y = jsonDouble(obj, "y") ?: 0.0

                    val width =
                        jsonDouble(obj, "width") ?: 0.0

                    val height =
                        jsonDouble(obj, "height") ?: 0.0

                    result.add(
                        DetectedFood(
                            className = name.trim(),
                            confidence = confidence,
                            x = x,
                            y = y,
                            width = width,
                            height = height,
                            boxArea = width * height
                        )
                    )
                }

                obj.entrySet().forEach { entry ->
                    collectDetections(
                        entry.value,
                        result
                    )
                }
            }
        }
    }

    // ========================================
    // 根據辨識框估算食物重量
    //
    // 重要：
    // 500 克是示範用整份便當假設重量，
    // 並非相機測量結果。
    // ========================================

    private fun estimateFoodPortions(
        detections: List<DetectedFood>
    ): List<DetectedFood> {

        if (detections.isEmpty()) {
            return emptyList()
        }

        val weightedAreas = detections.map {

            val safeArea =
                it.boxArea.coerceAtLeast(0.0)

            safeArea * getFoodDensityFactor(
                it.className
            )
        }

        val totalArea = weightedAreas.sum()

        if (totalArea <= 0.0) {

            val grams =
                TOTAL_BENTO_WEIGHT_GRAMS /
                        detections.size

            val ratio =
                1.0 / detections.size

            return detections.map {
                it.copy(
                    areaRatio = ratio,
                    estimatedGrams = grams
                )
            }
        }

        return detections.mapIndexed { index, food ->

            val ratio =
                weightedAreas[index] / totalArea

            food.copy(
                areaRatio = ratio,
                estimatedGrams =
                    TOTAL_BENTO_WEIGHT_GRAMS * ratio
            )
        }
    }

    // ========================================
    // 食物密度權重
    // 只用於粗略重量分配
    // ========================================

    private fun getFoodDensityFactor(
        foodName: String
    ): Double {

        val name = foodName
            .trim()
            .lowercase(Locale.ROOT)

        return when {

            "rice" in name -> 1.20

            "chicken" in name -> 1.10

            "pork" in name -> 1.10

            "beef" in name -> 1.10

            "fish" in name -> 1.05

            "egg" in name -> 1.00

            "noodle" in name -> 0.90

            "tofu" in name -> 0.90

            "spinach" in name -> 0.55

            "cabbage" in name -> 0.55

            "broccoli" in name ||
                    "brocoli" in name -> 0.55

            "vegetable" in name -> 0.55

            else -> 0.85
        }
    }

    // ========================================
    // 建立食物名稱
    // ========================================

    private fun buildFoodName(
        detections: List<DetectedFood>,
        records: List<NutritionRecord>
    ): String {

        val remaining = records.toMutableList()

        return detections.joinToString("、") { detection ->

            val index = remaining.indexOfFirst {
                it.detection == detection
            }

            val record = if (index >= 0) {
                remaining.removeAt(index)
            } else {
                null
            }

            record?.food?.displayName
                ?.takeIf { it.isNotBlank() }
                ?: detection.className
        }
    }

    // ========================================
    // 最重要的修正：
    // 每一項食物都產生完整紀錄
    // 查不到資料庫也保留重量
    // ========================================

    private fun buildNutritionText(
        detections: List<DetectedFood>,
        records: List<NutritionRecord>
    ): String {

        if (detections.isEmpty()) {
            return "沒有辨識到食材"
        }

        val builder = StringBuilder()

        builder.appendLine(
            "份量估算方式：以整份便當約 " +
                    "${formatNumber(TOTAL_BENTO_WEIGHT_GRAMS)} 克估算"
        )

        builder.appendLine()
        builder.appendLine("各食材推估營養：")

        val remaining = records.toMutableList()

        detections.forEachIndexed { index, detection ->

            val recordIndex = remaining.indexOfFirst {
                it.detection == detection
            }

            val record = if (recordIndex >= 0) {
                remaining.removeAt(recordIndex)
            } else {
                null
            }

            val name =
                record?.food?.displayName
                    ?.takeIf { it.isNotBlank() }
                    ?: detection.className

            val grams =
                detection.estimatedGrams

            builder.appendLine()
            builder.appendLine("${index + 1}. $name")

            builder.appendLine(
                "辨識信心度：" +
                        "${formatNumber(detection.confidence * 100)}%"
            )

            builder.appendLine(
                "便當占比：" +
                        "${formatNumber(detection.areaRatio * 100)}%"
            )

            if (grams.isFinite() && grams > 0.0) {

                builder.appendLine(
                    "推估份量：" +
                            "${formatNumber(grams)}克"
                )

            } else {

                builder.appendLine(
                    "推估份量：未估算"
                )
            }

            // 不論查到或沒查到食物，都輸出所有營養欄位
            NUTRIENT_SPECS.forEach { spec ->

                val valuePer100g =
                    record?.food?.let {
                        spec.valueOf(it)
                    }

                val value = if (
                    valuePer100g != null &&
                    grams.isFinite() &&
                    grams > 0.0
                ) {

                    valuePer100g * grams / 100.0

                } else {
                    null
                }

                if (value != null) {

                    builder.appendLine(
                        "${spec.label}：" +
                                "${formatNumber(value)} ${spec.unit}"
                    )

                } else {

                    builder.appendLine(
                        "${spec.label}：無資料"
                    )
                }
            }

            if (record == null) {

                Log.w(
                    "FOOD_PORTION",
                    "沒有營養匹配，但保留重量：" +
                            "${detection.className} " +
                            "${formatNumber(grams)}g"
                )
            }
        }

        builder.appendLine()
        builder.appendLine("本餐推估總營養：")

        NUTRIENT_SPECS.forEach { spec ->

            // 只要有任何一項無資料，就不把部分合計當作完整合計
            val complete =
                records.size == detections.size &&
                        records.all {
                            spec.valueOf(it.food) != null
                        }

            if (complete) {

                val total = sumNutrient(
                    records,
                    spec.valueOf
                )

                builder.appendLine(
                    "${spec.label}：" +
                            "${total?.let { formatNumber(it) } ?: "無資料"} " +
                            spec.unit
                )

            } else {

                builder.appendLine(
                    "${spec.label}：無資料"
                )
            }
        }

        if (records.size < detections.size) {

            builder.appendLine()
            builder.appendLine(
                "注意：部分食物查不到營養資料，" +
                        "請確認食材名稱及重量。"
            )
        }

        return builder.toString().trim()
    }

    // ========================================
    // 營養總量計算
    // ========================================

    private fun sumNutrient(
        records: List<NutritionRecord>,
        valueOf: (FoodNutrition) -> Double?
    ): Double? {

        if (records.isEmpty()) return null

        val values = records.mapNotNull { record ->

            val per100g = valueOf(record.food)

            val grams =
                record.detection.estimatedGrams

            if (
                per100g == null ||
                !grams.isFinite() ||
                grams <= 0.0
            ) {
                null
            } else {
                per100g * grams / 100.0
            }
        }

        return if (
            values.size == records.size
        ) {
            values.sum()
        } else {
            null
        }
    }

    // ========================================
    // JSON 讀取工具
    // ========================================

    private fun jsonString(
        obj: JsonObject,
        vararg names: String
    ): String? {

        for (name in names) {

            val value = obj.get(name)

            if (
                value != null &&
                !value.isJsonNull &&
                value.isJsonPrimitive
            ) {

                val result = runCatching {
                    value.asString
                }.getOrNull()

                if (!result.isNullOrBlank()) {
                    return result
                }
            }
        }

        return null
    }

    private fun jsonDouble(
        obj: JsonObject,
        vararg names: String
    ): Double? {

        for (name in names) {

            val value = obj.get(name)

            if (
                value != null &&
                !value.isJsonNull &&
                value.isJsonPrimitive
            ) {

                val result = runCatching {
                    value.asDouble
                }.getOrNull()

                if (
                    result != null &&
                    result.isFinite()
                ) {
                    return result
                }
            }
        }

        return null
    }

    // ========================================
    // 畫面與格式工具
    // ========================================

    private fun formatNumber(
        number: Double
    ): String {

        return DecimalFormat(
            "0.##"
        ).format(number)
    }

    private fun setAnalysisButtonsEnabled(
        enabled: Boolean
    ) {

        _binding?.btnCapture?.isEnabled = enabled

        _binding?.btnImportPhoto?.isEnabled = enabled
    }

    private fun showToast(
        message: String
    ) {

        if (!isAdded) return

        Toast.makeText(
            requireContext(),
            message,
            Toast.LENGTH_LONG
        ).show()
    }

    override fun onDestroyView() {

        imageCapture = null
        _binding = null

        super.onDestroyView()
    }

    // ========================================
    // 資料類別
    // ========================================

    private data class DetectedFood(
        val className: String,
        val confidence: Double,
        val x: Double,
        val y: Double,
        val width: Double,
        val height: Double,
        val boxArea: Double,
        val areaRatio: Double = 0.0,
        val estimatedGrams: Double = 0.0
    )

    private data class NutritionRecord(
        val detection: DetectedFood,
        val food: FoodNutrition
    )

    private data class NutrientSpec(
        val label: String,
        val unit: String,
        val valueOf: (FoodNutrition) -> Double?
    )

    // ========================================
    // 常數與全部營養項目
    // ========================================

    companion object {

        private const val LOG_TAG = "ROBOFLOW"

        // 假設一份便當為 500 克，僅供估算
        private const val TOTAL_BENTO_WEIGHT_GRAMS = 500.0

        private const val DEFAULT_EXPOSURE_COMPENSATION = -8

        private val NUTRIENT_SPECS = listOf(

            NutrientSpec(
                "熱量",
                "kcal"
            ) {
                it.caloriesKcal
            },

            NutrientSpec(
                "蛋白質",
                "g"
            ) {
                it.proteinG
            },

            NutrientSpec(
                "脂肪",
                "g"
            ) {
                it.fatG
            },

            NutrientSpec(
                "碳水",
                "g"
            ) {
                it.carbsG
            },

            NutrientSpec(
                "膳食纖維",
                "g"
            ) {
                it.fiberG
            },

            NutrientSpec(
                "維生素 A",
                "μg RE"
            ) {
                it.vitaminAUgRe
            },

            NutrientSpec(
                "維生素 D",
                "μg"
            ) {
                it.vitaminDUg
            },

            NutrientSpec(
                "維生素 E",
                "mg"
            ) {
                it.vitaminEMg
            },

            NutrientSpec(
                "維生素 K1",
                "μg"
            ) {
                it.vitaminK1Ug
            },

            NutrientSpec(
                "維生素 C",
                "mg"
            ) {
                it.vitaminCMg
            },

            NutrientSpec(
                "維生素 B1",
                "mg"
            ) {
                it.vitaminB1Mg
            },

            NutrientSpec(
                "維生素 B2",
                "mg"
            ) {
                it.vitaminB2Mg
            },

            NutrientSpec(
                "菸鹼素",
                "mg NE"
            ) {
                it.niacinMg
            },

            NutrientSpec(
                "維生素 B6",
                "mg"
            ) {
                it.vitaminB6Mg
            },

            NutrientSpec(
                "維生素 B12",
                "μg"
            ) {
                it.vitaminB12Ug
            },

            NutrientSpec(
                "鈉",
                "mg"
            ) {
                it.sodiumMg
            },

            NutrientSpec(
                "鉀",
                "mg"
            ) {
                it.potassiumMg
            }
        )
    }
}
