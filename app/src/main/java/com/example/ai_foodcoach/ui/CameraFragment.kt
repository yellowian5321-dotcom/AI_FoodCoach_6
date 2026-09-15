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
import com.example.ai_foodcoach.R
import com.example.ai_foodcoach.data.FoodDatabaseHelper
import com.example.ai_foodcoach.databinding.FragmentCameraBinding
import com.example.ai_foodcoach.network.ImageBase64Utils
import com.example.ai_foodcoach.network.RoboflowClient
import com.example.ai_foodcoach.network.RoboflowImageInput
import com.example.ai_foodcoach.network.RoboflowInputs
import com.example.ai_foodcoach.network.RoboflowRequest
import com.google.gson.Gson
import com.google.gson.JsonElement
import com.google.gson.JsonObject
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

    private val gson = Gson()

    private val requestCameraPermission =
        registerForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { granted ->

            if (granted) {
                startCamera()
            } else {
                showToast(
                    "未允許相機權限，無法使用相機"
                )
            }
        }

    private val selectPhotoLauncher =
        registerForActivityResult(
            ActivityResultContracts.GetContent()
        ) { photoUri ->

            if (photoUri != null) {
                importPhotoFromGallery(photoUri)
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
        super.onViewCreated(
            view,
            savedInstanceState
        )

        binding.btnBack.setOnClickListener {
            parentFragmentManager.popBackStack()
        }

        binding.btnCapture.setOnClickListener {
            takePhoto()
        }

        binding.btnImportPhoto.setOnClickListener {
            selectPhotoLauncher.launch(
                "image/*"
            )
        }

        checkCameraPermission()
    }

    private fun checkCameraPermission() {

        val permissionGranted =
            ContextCompat.checkSelfPermission(
                requireContext(),
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED

        if (permissionGranted) {
            startCamera()
        } else {
            requestCameraPermission.launch(
                Manifest.permission.CAMERA
            )
        }
    }

    private fun startCamera() {

        val cameraProviderFuture =
            ProcessCameraProvider.getInstance(
                requireContext()
            )

        cameraProviderFuture.addListener({

            try {
                val cameraProvider =
                    cameraProviderFuture.get()

                val preview =
                    Preview.Builder()
                        .build()
                        .also { cameraPreview ->

                            val currentBinding =
                                _binding
                                    ?: return@addListener

                            cameraPreview.setSurfaceProvider(
                                currentBinding
                                    .previewView
                                    .surfaceProvider
                            )
                        }

                imageCapture =
                    ImageCapture.Builder()
                        .setCaptureMode(
                            ImageCapture
                                .CAPTURE_MODE_MAXIMIZE_QUALITY
                        )
                        .build()

                cameraProvider.unbindAll()

                val camera =
                    cameraProvider.bindToLifecycle(
                        viewLifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        preview,
                        imageCapture
                    )

                val exposureState =
                    camera.cameraInfo.exposureState

                if (
                    exposureState
                        .isExposureCompensationSupported
                ) {
                    val exposureRange =
                        exposureState
                            .exposureCompensationRange

                    val targetExposure =
                        DEFAULT_EXPOSURE_COMPENSATION
                            .coerceIn(
                                exposureRange.lower,
                                exposureRange.upper
                            )

                    camera.cameraControl
                        .setExposureCompensationIndex(
                            targetExposure
                        )

                    Log.d(
                        LOG_TAG,
                        "相機曝光補償：$targetExposure，" +
                                "支援範圍：" +
                                "${exposureRange.lower}～" +
                                "${exposureRange.upper}"
                    )

                } else {
                    Log.d(
                        LOG_TAG,
                        "此裝置不支援曝光補償，" +
                                "維持自動曝光"
                    )
                }

            } catch (exception: Exception) {

                Log.e(
                    LOG_TAG,
                    "CameraX 啟動失敗",
                    exception
                )

                showToast(
                    "相機啟動失敗：" +
                            "${exception.message}"
                )
            }

        }, ContextCompat.getMainExecutor(requireContext()))
    }

    private fun takePhoto() {

        val capture =
            imageCapture
                ?: run {
                    showToast(
                        "相機尚未準備完成"
                    )

                    return
                }

        setAnalysisButtonsEnabled(false)

        val photoDirectory =
            File(
                requireContext()
                    .getExternalFilesDir(null),
                "photos"
            ).apply {
                mkdirs()
            }

        val currentTime =
            SimpleDateFormat(
                "yyyyMMdd_HHmmss",
                Locale.TAIWAN
            ).format(
                Date()
            )

        val photoFile =
            File(
                photoDirectory,
                "IMG_$currentTime.jpg"
            )

        val outputOptions =
            ImageCapture
                .OutputFileOptions
                .Builder(photoFile)
                .build()

        capture.takePicture(
            outputOptions,
            ContextCompat.getMainExecutor(
                requireContext()
            ),
            object :
                ImageCapture.OnImageSavedCallback {

                override fun onImageSaved(
                    outputFileResults:
                    ImageCapture.OutputFileResults
                ) {
                    Log.d(
                        LOG_TAG,
                        "照片儲存成功：" +
                                photoFile.absolutePath
                    )

                    sendPhotoToRoboflow(
                        photoFile
                    )
                }

                override fun onError(
                    exception:
                    ImageCaptureException
                ) {
                    enableCaptureButton()

                    Log.e(
                        LOG_TAG,
                        "拍照失敗",
                        exception
                    )

                    showToast(
                        "拍照失敗：" +
                                "${exception.message}"
                    )
                }
            }
        )
    }

    private fun importPhotoFromGallery(
        photoUri: Uri
    ) {
        setAnalysisButtonsEnabled(false)

        viewLifecycleOwner
            .lifecycleScope
            .launch {

                try {
                    val photoFile =
                        withContext(
                            Dispatchers.IO
                        ) {
                            copyGalleryPhotoToApp(
                                photoUri
                            )
                        }

                    Log.d(
                        LOG_TAG,
                        "相簿照片匯入成功：" +
                                photoFile.absolutePath
                    )

                    sendPhotoToRoboflow(
                        photoFile
                    )

                } catch (
                    exception: Exception
                ) {
                    Log.e(
                        LOG_TAG,
                        "匯入相簿照片失敗",
                        exception
                    )

                    showToast(
                        "無法讀取這張照片：" +
                                (
                                        exception.message
                                            ?: "未知錯誤"
                                        )
                    )

                    setAnalysisButtonsEnabled(
                        true
                    )
                }
            }
    }

    private fun copyGalleryPhotoToApp(
        photoUri: Uri
    ): File {

        val photoDirectory =
            File(
                requireContext()
                    .getExternalFilesDir(null),
                "photos"
            ).apply {
                mkdirs()
            }

        val currentTime =
            SimpleDateFormat(
                "yyyyMMdd_HHmmss_SSS",
                Locale.TAIWAN
            ).format(
                Date()
            )

        val photoFile =
            File(
                photoDirectory,
                "IMPORT_$currentTime.jpg"
            )

        val inputStream =
            requireContext()
                .contentResolver
                .openInputStream(photoUri)
                ?: throw IllegalStateException(
                    "無法開啟選取的照片"
                )

        inputStream.use { input ->

            FileOutputStream(
                photoFile
            ).use { output ->

                input.copyTo(
                    output
                )
            }
        }

        if (
            !photoFile.exists() ||
            photoFile.length() <= 0L
        ) {
            photoFile.delete()

            throw IllegalStateException(
                "選取的照片沒有內容"
            )
        }

        return photoFile
    }

    private fun sendPhotoToRoboflow(
        photoFile: File
    ) {
        if (
            ROBOFLOW_API_KEY.isBlank() ||
            ROBOFLOW_API_KEY.startsWith(
                "請貼上"
            )
        ) {
            showToast(
                "Roboflow API Key 尚未設定"
            )

            enableCaptureButton()
            return
        }

        viewLifecycleOwner
            .lifecycleScope
            .launch {

                try {
                    showToast(
                        "正在辨識食物，請稍候"
                    )

                    val base64Image =
                        withContext(
                            Dispatchers.IO
                        ) {
                            Log.d(
                                LOG_TAG,
                                "開始將照片轉成 Base64"
                            )

                            ImageBase64Utils
                                .fileToBase64(
                                    file = photoFile,
                                    maxWidth = 1920,
                                    quality = 95
                                )
                        }

                    val request =
                        RoboflowRequest(
                            apiKey =
                                ROBOFLOW_API_KEY,
                            inputs =
                                RoboflowInputs(
                                    image =
                                        RoboflowImageInput(
                                            type =
                                                "base64",
                                            value =
                                                base64Image
                                        )
                                )
                        )

                    Log.d(
                        LOG_TAG,
                        "開始呼叫新的 RF-DETR " +
                                "Workflow API"
                    )

                    val response =
                        RoboflowClient
                            .api
                            .detectFood(
                                request
                            )

                    if (
                        !response.isSuccessful
                    ) {
                        val errorContent =
                            response
                                .errorBody()
                                ?.string()
                                ?: "沒有詳細錯誤內容"

                        Log.e(
                            LOG_TAG,
                            "HTTP ${response.code()}：" +
                                    errorContent
                        )

                        when (
                            response.code()
                        ) {
                            400 -> {
                                showToast(
                                    "辨識失敗：" +
                                            "傳送格式錯誤"
                                )
                            }

                            401 -> {
                                showToast(
                                    "辨識失敗：" +
                                            "API Key 無效"
                                )
                            }

                            403 -> {
                                showToast(
                                    "辨識失敗：" +
                                            "沒有 Workflow 權限"
                                )
                            }

                            404 -> {
                                showToast(
                                    "辨識失敗：" +
                                            "找不到 Workflow"
                                )
                            }

                            else -> {
                                showToast(
                                    "辨識失敗：" +
                                            "HTTP " +
                                            "${response.code()}"
                                )
                            }
                        }

                        enableCaptureButton()
                        return@launch
                    }

                    val responseBody =
                        response.body()

                    if (
                        responseBody == null
                    ) {
                        showToast(
                            "辨識失敗：" +
                                    "回傳內容為空"
                        )

                        enableCaptureButton()
                        return@launch
                    }

                    Log.d(
                        LOG_TAG,
                        "Roboflow 辨識成功"
                    )

                    Log.d(
                        LOG_TAG,
                        "完整結果：$responseBody"
                    )

                    val rawDetections =
                        parseDetections(
                            responseBody.outputs
                        )

                    if (
                        rawDetections.isEmpty()
                    ) {
                        showToast(
                            "未辨識到食物，" +
                                    "請重新拍攝"
                        )

                        enableCaptureButton()
                        return@launch
                    }

                    val detections =
                        estimateFoodPortions(
                            rawDetections
                        )

                    detections.forEach {
                            detection ->

                        Log.d(
                            "FOOD_PORTION",
                            """
                            食物：${detection.className}
                            信心度：${formatNumber(detection.confidence * 100)}%
                            中心座標：(${detection.x}, ${detection.y})
                            辨識框：${detection.width} × ${detection.height}
                            框面積：${detection.boxArea}
                            便當占比：${formatNumber(detection.areaRatio * 100)}%
                            推估重量：${formatNumber(detection.estimatedGrams)}克
                            """.trimIndent()
                        )
                    }

                    val nutritionRecords =
                        withContext(
                            Dispatchers.IO
                        ) {
                            detections
                                .mapNotNull {
                                        detection ->

                                    try {
                                        foodDatabaseHelper
                                            .findFoodByName(
                                                detection
                                                    .className
                                            )
                                            ?.let {
                                                    food ->

                                                NutritionRecord(
                                                    detection =
                                                        detection,
                                                    nutrition =
                                                        gson
                                                            .toJsonTree(
                                                                food
                                                            )
                                                            .asJsonObject
                                                )
                                            }

                                    } catch (
                                        exception:
                                        Exception
                                    ) {
                                        Log.e(
                                            LOG_TAG,
                                            "查詢資料庫失敗：" +
                                                    detection
                                                        .className,
                                            exception
                                        )

                                        null
                                    }
                                }
                        }

                    val foodName =
                        buildFoodName(
                            detections,
                            nutritionRecords
                        )

                    val totalCalories =
                        sumNutrient(
                            nutritionRecords,
                            listOf(
                                "caloriesKcal",
                                "calories_kcal",
                                "calories"
                            )
                        )?.roundToInt()
                            ?: 0

                    val nutritionText =
                        buildNutritionText(
                            detections,
                            nutritionRecords
                        )

                    if (
                        !isAdded ||
                        _binding == null
                    ) {
                        return@launch
                    }

                    parentFragmentManager
                        .beginTransaction()
                        .replace(
                            R.id.fragmentContainer,
                            ResultFragment
                                .newInstance(
                                    photoPath =
                                        photoFile
                                            .absolutePath,
                                    foodName =
                                        foodName,
                                    kcal =
                                        totalCalories,
                                    advice =
                                        nutritionText
                                )
                        )
                        .addToBackStack(null)
                        .commit()

                } catch (
                    exception: Exception
                ) {
                    Log.e(
                        LOG_TAG,
                        "Roboflow 呼叫失敗",
                        exception
                    )

                    showToast(
                        "連線失敗：" +
                                "${exception.message}"
                    )

                    enableCaptureButton()
                }
            }
    }

    private fun parseDetections(
        outputs: List<JsonElement>
    ): List<DetectedFood> {

        val result =
            mutableListOf<DetectedFood>()

        outputs.forEach { output ->

            collectDetections(
                output,
                result
            )
        }

        return result
            .filter {
                it.className.isNotBlank()
            }
    }

    private fun collectDetections(
        element: JsonElement,
        result: MutableList<DetectedFood>
    ) {
        when {
            element.isJsonArray -> {

                element
                    .asJsonArray
                    .forEach { child ->

                        collectDetections(
                            child,
                            result
                        )
                    }
            }

            element.isJsonObject -> {

                val jsonObject =
                    element.asJsonObject

                val className =
                    jsonString(
                        jsonObject,
                        "class",
                        "class_name",
                        "label"
                    )

                if (
                    !className.isNullOrBlank()
                ) {
                    val confidence =
                        jsonDouble(
                            jsonObject,
                            "confidence",
                            "score"
                        ) ?: 0.0

                    val x =
                        jsonDouble(
                            jsonObject,
                            "x"
                        ) ?: 0.0

                    val y =
                        jsonDouble(
                            jsonObject,
                            "y"
                        ) ?: 0.0

                    val width =
                        jsonDouble(
                            jsonObject,
                            "width"
                        ) ?: 0.0

                    val height =
                        jsonDouble(
                            jsonObject,
                            "height"
                        ) ?: 0.0

                    val boxArea =
                        width * height

                    result.add(
                        DetectedFood(
                            className =
                                className.trim(),
                            confidence =
                                confidence,
                            x =
                                x,
                            y =
                                y,
                            width =
                                width,
                            height =
                                height,
                            boxArea =
                                boxArea
                        )
                    )
                }

                jsonObject
                    .entrySet()
                    .forEach { entry ->

                        collectDetections(
                            entry.value,
                            result
                        )
                    }
            }
        }
    }

    private fun estimateFoodPortions(
        detections: List<DetectedFood>
    ): List<DetectedFood> {

        if (
            detections.isEmpty()
        ) {
            return emptyList()
        }

        val weightedAreas =
            detections.map {
                    detection ->

                detection.boxArea *
                        getFoodDensityFactor(
                            detection.className
                        )
            }

        val totalWeightedArea =
            weightedAreas.sum()

        if (
            totalWeightedArea <= 0.0
        ) {
            val equalRatio =
                1.0 /
                        detections.size

            val equalGrams =
                TOTAL_BENTO_WEIGHT_GRAMS /
                        detections.size

            return detections.map {
                    detection ->

                detection.copy(
                    areaRatio =
                        equalRatio,
                    estimatedGrams =
                        equalGrams
                )
            }
        }

        return detections
            .mapIndexed {
                    index,
                    detection ->

                val areaRatio =
                    weightedAreas[index] /
                            totalWeightedArea

                val estimatedGrams =
                    TOTAL_BENTO_WEIGHT_GRAMS *
                            areaRatio

                detection.copy(
                    areaRatio =
                        areaRatio,
                    estimatedGrams =
                        estimatedGrams
                )
            }
    }

    private fun getFoodDensityFactor(
        foodName: String
    ): Double {

        val name =
            foodName
                .trim()
                .lowercase()

        return when {
            name.contains(
                "rice"
            ) -> 1.20

            name.contains(
                "chicken"
            ) -> 1.10

            name.contains(
                "pork"
            ) -> 1.10

            name.contains(
                "beef"
            ) -> 1.10

            name.contains(
                "fish"
            ) -> 1.05

            name.contains(
                "egg"
            ) -> 1.00

            name.contains(
                "winter noodles"
            ) -> 0.85

            name.contains(
                "noodle"
            ) -> 0.90

            name.contains(
                "tofu"
            ) -> 0.90

            name.contains(
                "cabbage"
            ) -> 0.55

            name.contains(
                "brocoli"
            ) ||
                    name.contains(
                        "broccoli"
                    ) -> 0.55

            name.contains(
                "vegetable"
            ) -> 0.55

            else -> 0.85
        }
    }

    private fun buildFoodName(
        detections: List<DetectedFood>,
        records: List<NutritionRecord>
    ): String {

        return detections
            .joinToString(
                "、"
            ) { detection ->

                val record =
                    records
                        .firstOrNull {
                            it.detection
                                .className
                                .equals(
                                    detection.className,
                                    ignoreCase = true
                                )
                        }

                if (
                    record == null
                ) {
                    detection.className

                } else {
                    jsonString(
                        record.nutrition,
                        "tfdaName",
                        "tfda_name"
                    )?.takeIf {
                        it.isNotBlank()
                    }
                        ?: jsonString(
                            record.nutrition,
                            "name"
                        )
                        ?: detection.className
                }
            }
    }

    private fun buildNutritionText(
        detections: List<DetectedFood>,
        records: List<NutritionRecord>
    ): String {

        if (
            records.isEmpty()
        ) {
            return buildString {
                append(
                    "已辨識："
                )

                append(
                    detections
                        .joinToString(
                            "、"
                        ) {
                            it.className
                        }
                )

                append(
                    "\n資料庫暫時找不到" +
                            "這些食物的營養資料。"
                )
            }
        }

        val builder =
            StringBuilder()

        builder.append(
            "份量估算方式：" +
                    "以整個便當約" +
                    "${formatNumber(TOTAL_BENTO_WEIGHT_GRAMS)}" +
                    "克計算\n"
        )

        builder.append(
            "各食材推估營養：\n"
        )

        records.forEachIndexed {
                index,
                record ->

            val displayName =
                jsonString(
                    record.nutrition,
                    "tfdaName",
                    "tfda_name"
                )?.takeIf {
                    it.isNotBlank()
                }
                    ?: jsonString(
                        record.nutrition,
                        "name"
                    )
                    ?: record
                        .detection
                        .className

            builder.append(
                "\n${index + 1}. " +
                        "$displayName\n"
            )

            builder.append(
                "辨識信心度：" +
                        "${
                            formatNumber(
                                record
                                    .detection
                                    .confidence *
                                        100
                            )
                        }%\n"
            )

            builder.append(
                "便當占比：" +
                        "${
                            formatNumber(
                                record
                                    .detection
                                    .areaRatio *
                                        100
                            )
                        }%\n"
            )

            builder.append(
                "推估份量：" +
                        "${
                            formatNumber(
                                record
                                    .detection
                                    .estimatedGrams
                            )
                        }克\n"
            )

            NUTRIENT_SPECS
                .forEach { spec ->

                    val valuePer100Gram =
                        jsonDouble(
                            record.nutrition,
                            *spec
                                .keys
                                .toTypedArray()
                        )

                    if (
                        valuePer100Gram != null
                    ) {
                        val estimatedValue =
                            valuePer100Gram *
                                    record
                                        .detection
                                        .estimatedGrams /
                                    100.0

                        builder.append(
                            "${spec.label}：" +
                                    "${
                                        formatNumber(
                                            estimatedValue
                                        )
                                    } " +
                                    "${spec.unit}\n"
                        )
                    }
                }
        }

        builder.append(
            "\n本餐推估總營養：\n"
        )

        NUTRIENT_SPECS
            .forEach { spec ->

                val total =
                    sumNutrient(
                        records,
                        spec.keys
                    )

                if (
                    total != null
                ) {
                    builder.append(
                        "${spec.label}：" +
                                "${
                                    formatNumber(
                                        total
                                    )
                                } " +
                                "${spec.unit}\n"
                    )
                }
            }

        val matchedNames =
            records
                .map {
                    it.detection
                        .className
                        .lowercase()
                }
                .toSet()

        val notFound =
            detections
                .filter {
                    it.className
                        .lowercase() !in matchedNames
                }

        if (
            notFound.isNotEmpty()
        ) {
            builder.append(
                "\n資料庫未找到："
            )

            builder.append(
                notFound
                    .joinToString(
                        "、"
                    ) {
                        it.className
                    }
            )
        }

        return builder
            .toString()
            .trim()
    }

    private fun sumNutrient(
        records: List<NutritionRecord>,
        keys: List<String>
    ): Double? {

        val values =
            records
                .mapNotNull { record ->

                    val nutrientPer100Gram =
                        jsonDouble(
                            record.nutrition,
                            *keys.toTypedArray()
                        )

                    if (
                        nutrientPer100Gram == null
                    ) {
                        null

                    } else {
                        nutrientPer100Gram *
                                record
                                    .detection
                                    .estimatedGrams /
                                100.0
                    }
                }

        return if (
            values.isEmpty()
        ) {
            null
        } else {
            values.sum()
        }
    }

    private fun jsonString(
        jsonObject: JsonObject,
        vararg keys: String
    ): String? {

        keys.forEach { key ->

            val value =
                jsonObject.get(key)

            if (
                value != null &&
                !value.isJsonNull &&
                value.isJsonPrimitive
            ) {
                return runCatching {
                    value.asString
                }.getOrNull()
            }
        }

        return null
    }

    private fun jsonDouble(
        jsonObject: JsonObject,
        vararg keys: String
    ): Double? {

        keys.forEach { key ->

            val value =
                jsonObject.get(key)

            if (
                value != null &&
                !value.isJsonNull &&
                value.isJsonPrimitive
            ) {
                val number =
                    runCatching {
                        value.asDouble
                    }.getOrNull()

                if (
                    number != null &&
                    number.isFinite()
                ) {
                    return number
                }
            }
        }

        return null
    }

    private fun formatNumber(
        value: Double
    ): String {

        return DecimalFormat(
            "0.##"
        ).format(
            value
        )
    }

    private fun enableCaptureButton() {
        setAnalysisButtonsEnabled(
            true
        )
    }

    private fun setAnalysisButtonsEnabled(
        enabled: Boolean
    ) {
        _binding
            ?.btnCapture
            ?.isEnabled =
            enabled

        _binding
            ?.btnImportPhoto
            ?.isEnabled =
            enabled
    }

    private fun showToast(
        message: String
    ) {
        if (
            !isAdded
        ) {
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

        imageCapture = null
        _binding = null
    }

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
        val nutrition: JsonObject
    )

    private data class NutrientSpec(
        val label: String,
        val unit: String,
        val keys: List<String>
    )

    companion object {

        private const val TOTAL_BENTO_WEIGHT_GRAMS =
            500.0

        private const val DEFAULT_EXPOSURE_COMPENSATION =
            -8

        /*
         * 請把下面內容換成重新產生的
         * Roboflow API Key。
         */
        private const val ROBOFLOW_API_KEY =
            "9iEd3YUCqmwgvVfMGhr2"

        private const val LOG_TAG =
            "ROBOFLOW"

        private val NUTRIENT_SPECS =
            listOf(
                NutrientSpec(
                    label = "熱量",
                    unit = "kcal",
                    keys = listOf(
                        "caloriesKcal",
                        "calories_kcal",
                        "calories"
                    )
                ),
                NutrientSpec(
                    label = "蛋白質",
                    unit = "g",
                    keys = listOf(
                        "proteinG",
                        "protein_g",
                        "protein"
                    )
                ),
                NutrientSpec(
                    label = "脂肪",
                    unit = "g",
                    keys = listOf(
                        "fatG",
                        "fat_g",
                        "fat"
                    )
                ),
                NutrientSpec(
                    label = "碳水化合物",
                    unit = "g",
                    keys = listOf(
                        "carbsG",
                        "carbs_g",
                        "carbs"
                    )
                ),
                NutrientSpec(
                    label = "膳食纖維",
                    unit = "g",
                    keys = listOf(
                        "fiberG",
                        "fiber_g",
                        "fiber"
                    )
                ),
                NutrientSpec(
                    label = "維生素 A",
                    unit = "μg RAE",
                    keys = listOf(
                        "vitaminAUgRe",
                        "vitAUgRe",
                        "vitaminA",
                        "vit_a_ug_re"
                    )
                ),
                NutrientSpec(
                    label = "維生素 D",
                    unit = "μg",
                    keys = listOf(
                        "vitaminDUg",
                        "vitDUg",
                        "vitaminD",
                        "vit_d_ug"
                    )
                ),
                NutrientSpec(
                    label = "維生素 E",
                    unit = "mg",
                    keys = listOf(
                        "vitaminEMg",
                        "vitEMg",
                        "vitaminE",
                        "vit_e_mg"
                    )
                ),
                NutrientSpec(
                    label = "維生素 K1",
                    unit = "μg",
                    keys = listOf(
                        "vitaminK1Ug",
                        "vitK1Ug",
                        "vitaminK1",
                        "vit_k1_ug"
                    )
                ),
                NutrientSpec(
                    label = "維生素 C",
                    unit = "mg",
                    keys = listOf(
                        "vitaminCMg",
                        "vitCMg",
                        "vitaminC",
                        "vit_c_mg"
                    )
                ),
                NutrientSpec(
                    label = "維生素 B1",
                    unit = "mg",
                    keys = listOf(
                        "vitaminB1Mg",
                        "b1Mg",
                        "vitaminB1",
                        "b1_mg"
                    )
                ),
                NutrientSpec(
                    label = "維生素 B2",
                    unit = "mg",
                    keys = listOf(
                        "vitaminB2Mg",
                        "b2Mg",
                        "vitaminB2",
                        "b2_mg"
                    )
                ),
                NutrientSpec(
                    label = "菸鹼素",
                    unit = "mg",
                    keys = listOf(
                        "niacinMg",
                        "niacin",
                        "niacin_mg"
                    )
                ),
                NutrientSpec(
                    label = "維生素 B6",
                    unit = "mg",
                    keys = listOf(
                        "vitaminB6Mg",
                        "b6Mg",
                        "vitaminB6",
                        "b6_mg"
                    )
                ),
                NutrientSpec(
                    label = "維生素 B12",
                    unit = "μg",
                    keys = listOf(
                        "vitaminB12Ug",
                        "b12Ug",
                        "vitaminB12",
                        "b12_ug"
                    )
                ),
                NutrientSpec(
                    label = "鈉",
                    unit = "mg",
                    keys = listOf(
                        "sodiumMg",
                        "sodium_mg",
                        "sodium"
                    )
                ),
                NutrientSpec(
                    label = "鉀",
                    unit = "mg",
                    keys = listOf(
                        "potassiumMg",
                        "potassium_mg",
                        "potassium"
                    )
                )
            )
    }
}