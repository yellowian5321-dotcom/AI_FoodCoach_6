package com.example.ai_foodcoach.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.example.ai_foodcoach.R
import com.example.ai_foodcoach.data.HistoryRecord
import com.example.ai_foodcoach.databinding.ItemHistoryBinding
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class HistoryAdapter(
    private val items: MutableList<HistoryListItem>,
    private val onRecordClick:
    ((record: HistoryRecord) -> Unit)? = null,
    private val onDeleteClick:
    ((record: HistoryRecord) -> Unit)? = null
) : RecyclerView.Adapter<
        RecyclerView.ViewHolder
        >() {

    companion object {
        private const val TYPE_DATE = 0
        private const val TYPE_RECORD = 1
    }

    inner class DateViewHolder(
        private val textView: TextView
    ) : RecyclerView.ViewHolder(
        textView
    ) {
        fun bind(
            item: HistoryListItem.DateHeader
        ) {
            textView.text = item.dateText
        }
    }

    inner class RecordViewHolder(
        val binding: ItemHistoryBinding
    ) : RecyclerView.ViewHolder(
        binding.root
    )

    override fun getItemViewType(
        position: Int
    ): Int {
        return when (items[position]) {
            is HistoryListItem.DateHeader ->
                TYPE_DATE

            is HistoryListItem.RecordItem ->
                TYPE_RECORD
        }
    }

    override fun onCreateViewHolder(
        parent: ViewGroup,
        viewType: Int
    ): RecyclerView.ViewHolder {
        return if (viewType == TYPE_DATE) {
            val view =
                LayoutInflater.from(
                    parent.context
                ).inflate(
                    R.layout.item_history_date,
                    parent,
                    false
                ) as TextView

            DateViewHolder(view)
        } else {
            val binding =
                ItemHistoryBinding.inflate(
                    LayoutInflater.from(
                        parent.context
                    ),
                    parent,
                    false
                )

            RecordViewHolder(binding)
        }
    }

    override fun onBindViewHolder(
        holder: RecyclerView.ViewHolder,
        position: Int
    ) {
        when (
            val item = items[position]
        ) {
            is HistoryListItem.DateHeader -> {
                (
                        holder as DateViewHolder
                        ).bind(item)
            }

            is HistoryListItem.RecordItem -> {
                bindRecord(
                    holder as RecordViewHolder,
                    item.record
                )
            }
        }
    }

    private fun bindRecord(
        holder: RecordViewHolder,
        item: HistoryRecord
    ) {
        val binding = holder.binding

        if (
            item.photoPath.isNotBlank() &&
            File(item.photoPath).exists()
        ) {
            binding.imgMeal.setImageBitmap(
                decodeSampledBitmap(
                    item.photoPath,
                    300,
                    300
                )
            )
        } else {
            binding.imgMeal.setImageResource(
                android.R.drawable
                    .ic_menu_report_image
            )
        }

        binding.txtMealTitle.text =
            if (item.foodName.isNotBlank()) {
                item.foodName
            } else {
                "本次餐點"
            }

        binding.txtMealDesc.text =
            item.advice

        binding.txtMealCalories.text =
            "Calories: ${item.kcal} kcal"

        binding.txtMealTime.text =
            formatTime(item.timestamp)

        /*
         * 點擊整張卡片後，
         * 開啟營養紀錄詳細頁。
         */
        binding.root.setOnClickListener {
            onRecordClick?.invoke(item)
        }

        binding.btnDelete.setOnClickListener {
            onDeleteClick?.invoke(item)
        }

        binding.btnEdit.setOnClickListener {
            // 之後可擴充編輯功能
        }
    }

    override fun getItemCount(): Int {
        return items.size
    }

    fun updateData(
        newItems: List<HistoryListItem>
    ) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }

    private fun formatTime(
        timestamp: Long
    ): String {
        val sdf =
            SimpleDateFormat(
                "HH:mm",
                Locale.getDefault()
            )

        return sdf.format(
            Date(timestamp)
        )
    }

    private fun decodeSampledBitmap(
        path: String,
        reqW: Int,
        reqH: Int
    ): Bitmap? {
        val options =
            BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }

        BitmapFactory.decodeFile(
            path,
            options
        )

        var inSampleSize = 1
        val height = options.outHeight
        val width = options.outWidth

        if (
            height > reqH ||
            width > reqW
        ) {
            val halfHeight = height / 2
            val halfWidth = width / 2

            while (
                halfHeight / inSampleSize >= reqH &&
                halfWidth / inSampleSize >= reqW
            ) {
                inSampleSize *= 2
            }
        }

        val finalOptions =
            BitmapFactory.Options().apply {
                inJustDecodeBounds = false
                this.inSampleSize =
                    inSampleSize
            }

        return BitmapFactory.decodeFile(
            path,
            finalOptions
        )
    }
}