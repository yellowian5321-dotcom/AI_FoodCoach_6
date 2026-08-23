package com.example.ai_foodcoach.ui

import android.app.DatePickerDialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import androidx.fragment.app.Fragment
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.ai_foodcoach.R
import com.example.ai_foodcoach.data.WorkoutRecord
import com.example.ai_foodcoach.database.WorkoutDatabaseHelper
import com.example.ai_foodcoach.databinding.FragmentWorkoutHistoryBinding
import com.example.ai_foodcoach.databinding.ItemWorkoutRecordBinding
import com.example.ai_foodcoach.health.HealthConnectManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class WorkoutHistoryFragment : Fragment() {

    private var _binding:
            FragmentWorkoutHistoryBinding? = null

    private val binding
        get() = _binding!!

    private lateinit var database:
            WorkoutDatabaseHelper

    private lateinit var healthConnectManager:
            HealthConnectManager

    private lateinit var permissionLauncher:
            ActivityResultLauncher<Set<String>>

    private var healthConnectClient:
            HealthConnectClient? = null

    private val allRecords =
        mutableListOf<WorkoutRecord>()

    private var selectedDateMillis: Long = 0L

    private val workoutAdapter =
        WorkoutAdapter(
            onEdit = ::openEditPage,
            onDelete = ::confirmDelete
        )

    override fun onCreate(
        savedInstanceState: Bundle?
    ) {
        super.onCreate(savedInstanceState)

        selectedDateMillis =
            savedInstanceState?.getLong(
                STATE_SELECTED_DATE
            ) ?: startOfDay(
                System.currentTimeMillis()
            )

        permissionLauncher =
            registerForActivityResult(
                PermissionController
                    .createRequestPermissionResultContract()
            ) { grantedPermissions ->

                if (
                    grantedPermissions.containsAll(
                        healthConnectManager
                            .workoutImportPermissions
                    )
                ) {
                    syncHealthConnectRecords()
                } else {
                    showToast(
                        "必須允許讀取運動紀錄與燃燒卡路里"
                    )
                }
            }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding =
            FragmentWorkoutHistoryBinding.inflate(
                inflater,
                container,
                false
            )

        database =
            WorkoutDatabaseHelper(
                requireContext()
                    .applicationContext
            )

        healthConnectManager =
            HealthConnectManager(
                requireContext()
                    .applicationContext
            )

        healthConnectClient =
            healthConnectManager.createClient()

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

        setupRecyclerView()
        setupButtons()
        updateSelectedDateView()
        loadRecords()
    }

    override fun onResume() {
        super.onResume()

        if (_binding != null) {
            loadRecords()
        }
    }

    override fun onSaveInstanceState(
        outState: Bundle
    ) {
        super.onSaveInstanceState(
            outState
        )

        outState.putLong(
            STATE_SELECTED_DATE,
            selectedDateMillis
        )
    }

    private fun setupRecyclerView() {
        binding.recyclerWorkout.apply {
            layoutManager =
                LinearLayoutManager(
                    requireContext()
                )

            adapter = workoutAdapter
        }
    }

    private fun setupButtons() {
        binding.btnPreviousDate
            .setOnClickListener {
                changeSelectedDate(-1)
            }

        binding.btnSelectDate
            .setOnClickListener {
                showDatePicker()
            }

        binding.btnNextDate
            .setOnClickListener {
                changeSelectedDate(1)
            }

        binding.btnToday
            .setOnClickListener {
                selectedDateMillis =
                    startOfDay(
                        System.currentTimeMillis()
                    )

                updateSelectedDateView()
                showSelectedDateRecords()
            }

        binding.btnAddWorkout
            .setOnClickListener {
                parentFragmentManager
                    .beginTransaction()
                    .replace(
                        R.id.fragmentContainer,
                        AddWorkoutFragment()
                    )
                    .addToBackStack(null)
                    .commit()
            }

        binding.btnSyncHealthConnect
            .setOnClickListener {
                checkPermissionAndSync()
            }

        binding.btnBackHome
            .setOnClickListener {
                parentFragmentManager
                    .popBackStack(
                        null,
                        androidx.fragment.app
                            .FragmentManager
                            .POP_BACK_STACK_INCLUSIVE
                    )

                parentFragmentManager
                    .beginTransaction()
                    .replace(
                        R.id.fragmentContainer,
                        HomeFragment()
                    )
                    .commit()
            }
    }

    private fun showDatePicker() {
        val selectedCalendar =
            Calendar.getInstance().apply {
                timeInMillis =
                    selectedDateMillis
            }

        DatePickerDialog(
            requireContext(),
            { _, year, month, dayOfMonth ->
                val newDate =
                    Calendar.getInstance().apply {
                        clear()

                        set(
                            year,
                            month,
                            dayOfMonth,
                            0,
                            0,
                            0
                        )
                    }

                selectedDateMillis =
                    newDate.timeInMillis

                updateSelectedDateView()
                showSelectedDateRecords()
            },
            selectedCalendar.get(
                Calendar.YEAR
            ),
            selectedCalendar.get(
                Calendar.MONTH
            ),
            selectedCalendar.get(
                Calendar.DAY_OF_MONTH
            )
        ).show()
    }

    private fun changeSelectedDate(
        days: Int
    ) {
        val calendar =
            Calendar.getInstance().apply {
                timeInMillis =
                    selectedDateMillis

                add(
                    Calendar.DAY_OF_MONTH,
                    days
                )
            }

        selectedDateMillis =
            startOfDay(
                calendar.timeInMillis
            )

        updateSelectedDateView()
        showSelectedDateRecords()
    }

    private fun updateSelectedDateView() {
        if (_binding == null) {
            return
        }

        val isToday =
            isSameDay(
                selectedDateMillis,
                System.currentTimeMillis()
            )

        val dateText =
            SELECTED_DATE_FORMAT.format(
                Date(selectedDateMillis)
            )

        binding.btnSelectDate.text =
            if (isToday) {
                "今天・$dateText"
            } else {
                dateText
            }

        binding.btnToday.isEnabled =
            !isToday
    }

    private fun checkPermissionAndSync() {
        when (
            healthConnectManager
                .getAvailabilityStatus()
        ) {
            HealthConnectClient.SDK_AVAILABLE -> {
                val client =
                    healthConnectClient
                        ?: healthConnectManager
                            .createClient()
                            ?.also {
                                healthConnectClient =
                                    it
                            }

                if (client == null) {
                    showToast(
                        "Health Connect 連線失敗"
                    )

                    return
                }

                viewLifecycleOwner
                    .lifecycleScope
                    .launch {
                        try {
                            val hasPermission =
                                healthConnectManager
                                    .hasExercisePermission(
                                        client
                                    )

                            if (hasPermission) {
                                syncHealthConnectRecords()
                            } else {
                                permissionLauncher.launch(
                                    healthConnectManager
                                        .workoutImportPermissions
                                )
                            }
                        } catch (
                            exception: Exception
                        ) {
                            showToast(
                                "權限檢查失敗：" +
                                        exception.message
                            )
                        }
                    }
            }

            HealthConnectClient
                .SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> {
                showToast(
                    "請先安裝或更新 Health Connect"
                )
            }

            else -> {
                showToast(
                    "這台手機無法使用 Health Connect"
                )
            }
        }
    }

    /**
     * 同步最近30天的運動紀錄及對應卡路里。
     */
    private fun syncHealthConnectRecords() {
        val client =
            healthConnectClient

        if (client == null) {
            showToast(
                "Health Connect 連線失敗"
            )

            return
        }

        setSyncing(true)

        viewLifecycleOwner
            .lifecycleScope
            .launch {
                try {
                    val sessions =
                        healthConnectManager
                            .readWorkoutSessions(
                                client = client,
                                days = 30L
                            )

                    val syncedCount =
                        withContext(
                            Dispatchers.IO
                        ) {
                            database
                                .insertHealthConnectRecords(
                                    sessions
                                )
                        }

                    loadRecords()

                    showToast(
                        "同步完成：找到 " +
                                "${sessions.size} 筆，" +
                                "更新／新增 " +
                                "$syncedCount 筆"
                    )
                } catch (
                    exception: SecurityException
                ) {
                    showToast(
                        "Health Connect 運動或卡路里權限已被取消"
                    )
                } catch (
                    exception: Exception
                ) {
                    showToast(
                        "同步失敗：" +
                                (
                                        exception.message
                                            ?: "未知錯誤"
                                        )
                    )
                } finally {
                    setSyncing(false)
                }
            }
    }

    private fun loadRecords() {
        if (_binding == null) {
            return
        }

        viewLifecycleOwner
            .lifecycleScope
            .launch {
                try {
                    val records =
                        withContext(
                            Dispatchers.IO
                        ) {
                            database.getAll()
                        }

                    allRecords.clear()
                    allRecords.addAll(records)

                    showSelectedDateRecords()
                } catch (
                    exception: Exception
                ) {
                    showToast(
                        "讀取運動紀錄失敗：" +
                                (
                                        exception.message
                                            ?: "未知錯誤"
                                        )
                    )
                }
            }
    }

    private fun showSelectedDateRecords() {
        if (_binding == null) {
            return
        }

        val (
            dayStart,
            nextDayStart
        ) = getSelectedDayRange()

        val filteredRecords =
            allRecords
                .filter { record ->
                    record.startTimeMillis >=
                            dayStart &&
                            record.startTimeMillis <
                            nextDayStart
                }
                .sortedByDescending {
                    it.startTimeMillis
                }

        workoutAdapter.submit(
            filteredRecords
        )

        binding.txtEmpty.visibility =
            if (filteredRecords.isEmpty()) {
                View.VISIBLE
            } else {
                View.GONE
            }

        binding.txtEmpty.text =
            EMPTY_DATE_FORMAT.format(
                Date(selectedDateMillis)
            ) + " 沒有運動紀錄"

        updateSummary(
            filteredRecords
        )
    }

    private fun updateSummary(
        records: List<WorkoutRecord>
    ) {
        val totalMinutes =
            records.sumOf {
                it.durationMinutes
            }

        val totalCalories =
            records.sumOf {
                it.caloriesKcal ?: 0.0
            }

        binding.txtWorkoutCount.text =
            "${records.size} 次"

        binding.txtWorkoutMinutes.text =
            if (totalMinutes >= 60) {
                val hours =
                    totalMinutes / 60

                val minutes =
                    totalMinutes % 60

                "${hours}小時 ${minutes}分"
            } else {
                "$totalMinutes 分"
            }

        binding.txtWorkoutCalories.text =
            "${totalCalories.toInt()} kcal"
    }

    private fun getSelectedDayRange():
            Pair<Long, Long> {
        val startCalendar =
            Calendar.getInstance().apply {
                timeInMillis =
                    selectedDateMillis

                set(
                    Calendar.HOUR_OF_DAY,
                    0
                )

                set(
                    Calendar.MINUTE,
                    0
                )

                set(
                    Calendar.SECOND,
                    0
                )

                set(
                    Calendar.MILLISECOND,
                    0
                )
            }

        val endCalendar =
            startCalendar.clone()
                    as Calendar

        endCalendar.add(
            Calendar.DAY_OF_MONTH,
            1
        )

        return startCalendar.timeInMillis to
                endCalendar.timeInMillis
    }

    private fun startOfDay(
        timeMillis: Long
    ): Long {
        return Calendar
            .getInstance()
            .apply {
                this.timeInMillis =
                    timeMillis

                set(
                    Calendar.HOUR_OF_DAY,
                    0
                )

                set(
                    Calendar.MINUTE,
                    0
                )

                set(
                    Calendar.SECOND,
                    0
                )

                set(
                    Calendar.MILLISECOND,
                    0
                )
            }
            .timeInMillis
    }

    private fun isSameDay(
        firstTimeMillis: Long,
        secondTimeMillis: Long
    ): Boolean {
        val first =
            Calendar.getInstance().apply {
                timeInMillis =
                    firstTimeMillis
            }

        val second =
            Calendar.getInstance().apply {
                timeInMillis =
                    secondTimeMillis
            }

        return first.get(
            Calendar.ERA
        ) == second.get(
            Calendar.ERA
        ) &&
                first.get(
                    Calendar.YEAR
                ) == second.get(
            Calendar.YEAR
        ) &&
                first.get(
                    Calendar.DAY_OF_YEAR
                ) == second.get(
            Calendar.DAY_OF_YEAR
        )
    }

    private fun openEditPage(
        record: WorkoutRecord
    ) {
        parentFragmentManager
            .beginTransaction()
            .replace(
                R.id.fragmentContainer,
                AddWorkoutFragment.newInstance(
                    record.id
                )
            )
            .addToBackStack(null)
            .commit()
    }

    private fun confirmDelete(
        record: WorkoutRecord
    ) {
        val message =
            if (
                record.source ==
                WorkoutRecord
                    .SOURCE_HEALTH_CONNECT
            ) {
                "只會從 AI FoodCoach 隱藏這筆紀錄，\n" +
                        "不會刪除 Health Connect 原始資料。"
            } else {
                "刪除後無法復原。"
            }

        MaterialAlertDialogBuilder(
            requireContext()
        )
            .setTitle(
                "刪除「${record.name}」？"
            )
            .setMessage(message)
            .setNegativeButton(
                "取消",
                null
            )
            .setPositiveButton(
                "刪除"
            ) { _, _ ->
                deleteRecord(record)
            }
            .show()
    }

    private fun deleteRecord(
        record: WorkoutRecord
    ) {
        viewLifecycleOwner
            .lifecycleScope
            .launch {
                val deleted =
                    withContext(
                        Dispatchers.IO
                    ) {
                        database.delete(record)
                    }

                if (deleted) {
                    showToast(
                        "運動紀錄已刪除"
                    )

                    loadRecords()
                } else {
                    showToast(
                        "刪除失敗"
                    )
                }
            }
    }

    private fun setSyncing(
        syncing: Boolean
    ) {
        if (_binding == null) {
            return
        }

        binding.progressSync.visibility =
            if (syncing) {
                View.VISIBLE
            } else {
                View.GONE
            }

        binding.btnSyncHealthConnect
            .isEnabled = !syncing

        binding.btnAddWorkout
            .isEnabled = !syncing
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
            Toast.LENGTH_LONG
        ).show()
    }

    override fun onDestroyView() {
        super.onDestroyView()

        _binding = null
    }

    private class WorkoutAdapter(
        private val onEdit:
            (WorkoutRecord) -> Unit,
        private val onDelete:
            (WorkoutRecord) -> Unit
    ) : RecyclerView.Adapter<
            WorkoutAdapter.ViewHolder
            >() {

        private val items =
            mutableListOf<WorkoutRecord>()

        fun submit(
            newItems: List<WorkoutRecord>
        ) {
            items.clear()

            items.addAll(
                newItems.sortedByDescending {
                    it.startTimeMillis
                }
            )

            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(
            parent: ViewGroup,
            viewType: Int
        ): ViewHolder {
            val itemBinding =
                ItemWorkoutRecordBinding
                    .inflate(
                        LayoutInflater.from(
                            parent.context
                        ),
                        parent,
                        false
                    )

            return ViewHolder(
                itemBinding
            )
        }

        override fun onBindViewHolder(
            holder: ViewHolder,
            position: Int
        ) {
            val record =
                items[position]

            val currentDate =
                DATE_KEY_FORMAT.format(
                    Date(
                        record.startTimeMillis
                    )
                )

            val previousDate =
                if (position > 0) {
                    DATE_KEY_FORMAT.format(
                        Date(
                            items[
                                position - 1
                            ].startTimeMillis
                        )
                    )
                } else {
                    null
                }

            val showDateHeader =
                position == 0 ||
                        currentDate != previousDate

            holder.bind(
                record = record,
                showDateHeader =
                    showDateHeader
            )
        }

        override fun getItemCount(): Int {
            return items.size
        }

        inner class ViewHolder(
            private val itemBinding:
            ItemWorkoutRecordBinding
        ) : RecyclerView.ViewHolder(
            itemBinding.root
        ) {

            fun bind(
                record: WorkoutRecord,
                showDateHeader: Boolean
            ) {
                itemBinding
                    .txtDateHeader
                    .visibility =
                    if (showDateHeader) {
                        View.VISIBLE
                    } else {
                        View.GONE
                    }

                itemBinding
                    .txtDateHeader
                    .text =
                    DATE_HEADER_FORMAT.format(
                        Date(
                            record.startTimeMillis
                        )
                    )

                itemBinding
                    .txtWorkoutName
                    .text = record.name

                itemBinding
                    .txtWorkoutDate
                    .text =
                    TIME_FORMAT.format(
                        Date(
                            record.startTimeMillis
                        )
                    )

                itemBinding
                    .txtWorkoutSource
                    .text = record.source

                itemBinding
                    .txtWorkoutDetails
                    .text =
                    buildDetails(record)

                itemBinding
                    .btnEdit
                    .setOnClickListener {
                        onEdit(record)
                    }

                itemBinding
                    .btnDelete
                    .setOnClickListener {
                        onDelete(record)
                    }
            }

            private fun buildDetails(
                record: WorkoutRecord
            ): String {
                val details =
                    mutableListOf<String>()

                details.add(
                    "${record.durationMinutes} 分鐘"
                )

                if (
                    record.category.isNotBlank()
                ) {
                    details.add(
                        record.category
                    )
                }

                if (
                    record.bodyPart.isNotBlank()
                ) {
                    details.add(
                        record.bodyPart
                    )
                }

                record.sets?.let {
                    details.add(
                        "$it 組"
                    )
                }

                record.reps?.let {
                    details.add(
                        "$it 次"
                    )
                }

                record.weightKg?.let {
                    details.add(
                        "${formatDecimal(it)} kg"
                    )
                }

                record.distanceKm?.let {
                    details.add(
                        "${formatDecimal(it)} km"
                    )
                }

                record.caloriesKcal?.let {
                    details.add(
                        "${formatDecimal(it)} kcal"
                    )
                }

                return details.joinToString(
                    separator = "・"
                )
            }

            private fun formatDecimal(
                value: Double
            ): String {
                return if (
                    value % 1.0 == 0.0
                ) {
                    value
                        .toInt()
                        .toString()
                } else {
                    String.format(
                        Locale.TAIWAN,
                        "%.1f",
                        value
                    )
                }
            }
        }

        companion object {
            private val DATE_KEY_FORMAT =
                SimpleDateFormat(
                    "yyyyMMdd",
                    Locale.TAIWAN
                )

            private val DATE_HEADER_FORMAT =
                SimpleDateFormat(
                    "yyyy/MM/dd EEEE",
                    Locale.TAIWAN
                )

            private val TIME_FORMAT =
                SimpleDateFormat(
                    "HH:mm",
                    Locale.TAIWAN
                )
        }
    }

    companion object {
        private const val STATE_SELECTED_DATE =
            "selected_date"

        private val SELECTED_DATE_FORMAT =
            SimpleDateFormat(
                "yyyy/MM/dd EEEE",
                Locale.TAIWAN
            )

        private val EMPTY_DATE_FORMAT =
            SimpleDateFormat(
                "yyyy/MM/dd",
                Locale.TAIWAN
            )
    }
}