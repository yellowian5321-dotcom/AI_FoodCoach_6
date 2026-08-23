package com.example.ai_foodcoach.ui

import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import com.example.ai_foodcoach.data.HistoryRecord
import com.example.ai_foodcoach.databinding.FragmentHistoryDetailBinding
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class HistoryDetailFragment : Fragment() {

    private var _binding:
            FragmentHistoryDetailBinding? = null

    private val binding
        get() = _binding!!

    private var photoPath = ""
    private var foodName = ""
    private var kcal = 0
    private var nutritionAndAdvice = ""
    private var timestamp = 0L

    override fun onCreate(
        savedInstanceState: Bundle?
    ) {
        super.onCreate(
            savedInstanceState
        )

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

        nutritionAndAdvice =
            arguments
                ?.getString(
                    ARG_NUTRITION_AND_ADVICE
                )
                .orEmpty()

        timestamp =
            arguments
                ?.getLong(ARG_TIMESTAMP)
                ?: 0L
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding =
            FragmentHistoryDetailBinding.inflate(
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

        showRecord()
        setupButtons()
    }

    private fun showRecord() {
        binding.txtFoodName.text =
            foodName.ifBlank {
                "本次餐點"
            }

        binding.txtCalories.text =
            "$kcal kcal"

        binding.txtRecordTime.text =
            if (timestamp > 0L) {
                formatDateTime(timestamp)
            } else {
                "時間未記錄"
            }

        binding.txtNutritionDetail.text =
            nutritionAndAdvice.ifBlank {
                "這筆歷史紀錄沒有保存營養素資料。"
            }

        showMealPhoto()
    }

    /**
     * 顯示歷史紀錄的餐點照片。
     */
    private fun showMealPhoto() {
        /*
         * 清除 XML 或其他地方可能設定的 tint，
         * 避免餐點照片被染成單一顏色。
         */
        binding.imgMealDetail.imageTintList = null

        if (photoPath.isBlank()) {
            showDefaultImage()
            return
        }

        val photoFile = File(photoPath)

        if (!photoFile.exists()) {
            showDefaultImage()
            return
        }

        val bitmap =
            decodeSampledBitmap(
                path = photoPath,
                reqWidth = 1080,
                reqHeight = 1080
            )

        if (bitmap != null) {
            binding.imgMealDetail
                .imageTintList = null

            binding.imgMealDetail
                .setImageBitmap(bitmap)
        } else {
            showDefaultImage()
        }
    }

    private fun setupButtons() {
        binding.btnBack
            .setOnClickListener {
                parentFragmentManager
                    .popBackStack()
            }
    }

    /**
     * 照片不存在或讀取失敗時，
     * 顯示預設圖片圖示。
     */
    private fun showDefaultImage() {
        binding.imgMealDetail
            .setImageResource(
                android.R.drawable
                    .ic_menu_report_image
            )

        binding.imgMealDetail
            .imageTintList =
            ColorStateList.valueOf(
                Color.parseColor(
                    "#8F94A5"
                )
            )
    }

    private fun formatDateTime(
        timestamp: Long
    ): String {
        val format =
            SimpleDateFormat(
                "yyyy/MM/dd HH:mm",
                Locale.getDefault()
            )

        return format.format(
            Date(timestamp)
        )
    }

    /**
     * 將大尺寸照片縮小後讀取，
     * 避免發生記憶體不足。
     */
    private fun decodeSampledBitmap(
        path: String,
        reqWidth: Int,
        reqHeight: Int
    ): Bitmap? {
        val boundsOptions =
            BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }

        BitmapFactory.decodeFile(
            path,
            boundsOptions
        )

        val originalWidth =
            boundsOptions.outWidth

        val originalHeight =
            boundsOptions.outHeight

        if (
            originalWidth <= 0 ||
            originalHeight <= 0
        ) {
            return null
        }

        var sampleSize = 1

        while (
            originalWidth / sampleSize >
            reqWidth * 2 ||
            originalHeight / sampleSize >
            reqHeight * 2
        ) {
            sampleSize *= 2
        }

        val finalOptions =
            BitmapFactory.Options().apply {
                inJustDecodeBounds = false

                inSampleSize =
                    sampleSize.coerceAtLeast(1)
            }

        return BitmapFactory.decodeFile(
            path,
            finalOptions
        )
    }

    override fun onDestroyView() {
        super.onDestroyView()

        _binding = null
    }

    companion object {
        private const val ARG_PHOTO_PATH =
            "photo_path"

        private const val ARG_FOOD_NAME =
            "food_name"

        private const val ARG_KCAL =
            "kcal"

        private const val ARG_NUTRITION_AND_ADVICE =
            "nutrition_and_advice"

        private const val ARG_TIMESTAMP =
            "timestamp"

        fun newInstance(
            record: HistoryRecord
        ): HistoryDetailFragment {
            return HistoryDetailFragment().apply {
                arguments = Bundle().apply {
                    putString(
                        ARG_PHOTO_PATH,
                        record.photoPath
                    )

                    putString(
                        ARG_FOOD_NAME,
                        record.foodName
                    )

                    putInt(
                        ARG_KCAL,
                        record.kcal
                    )

                    putString(
                        ARG_NUTRITION_AND_ADVICE,
                        record.advice
                    )

                    putLong(
                        ARG_TIMESTAMP,
                        record.timestamp
                    )
                }
            }
        }
    }
}