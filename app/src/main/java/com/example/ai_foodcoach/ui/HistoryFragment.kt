package com.example.ai_foodcoach.ui

import android.app.DatePickerDialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.ai_foodcoach.R
import com.example.ai_foodcoach.data.HistoryRecord
import com.example.ai_foodcoach.data.UserPrefs
import com.example.ai_foodcoach.databinding.FragmentHistoryBinding
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class HistoryFragment : Fragment() {

    private var _binding:
            FragmentHistoryBinding? = null

    private val binding
        get() = _binding!!

    private lateinit var prefs:
            UserPrefs

    private lateinit var historyAdapter:
            HistoryAdapter

    private val selectedCalendar:
            Calendar =
        Calendar.getInstance()

    override fun onCreate(
        savedInstanceState: Bundle?
    ) {
        super.onCreate(
            savedInstanceState
        )

        prefs = UserPrefs(
            requireContext()
        )
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding =
            FragmentHistoryBinding.inflate(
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

        setupRecyclerView()
        setupButtons()
        updateSelectedDateLabel()
        loadHistoryForSelectedDate()
    }

    override fun onResume() {
        super.onResume()

        loadHistoryForSelectedDate()
    }

    private fun setupRecyclerView() {
        historyAdapter =
            HistoryAdapter(
                items = mutableListOf(),

                /*
                 * 點擊餐點紀錄後，
                 * 開啟營養素詳細頁。
                 */
                onRecordClick = { record ->
                    openHistoryDetail(record)
                },

                onDeleteClick = { record ->
                    deleteRecord(record)
                }
            )

        binding.recyclerViewHistory
            .layoutManager =
            LinearLayoutManager(
                requireContext()
            )

        binding.recyclerViewHistory
            .adapter =
            historyAdapter
    }

    /**
     * 開啟歷史營養詳細頁。
     */
    private fun openHistoryDetail(
        record: HistoryRecord
    ) {
        parentFragmentManager
            .beginTransaction()
            .replace(
                R.id.fragmentContainer,
                HistoryDetailFragment
                    .newInstance(record)
            )
            .addToBackStack(null)
            .commit()
    }

    private fun setupButtons() {
        binding.btnBackHome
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

        binding.btnPrevDate
            .setOnClickListener {
                selectedCalendar.add(
                    Calendar.DAY_OF_YEAR,
                    -1
                )

                updateSelectedDateLabel()
                loadHistoryForSelectedDate()
            }

        binding.btnNextDate
            .setOnClickListener {
                val today =
                    Calendar.getInstance()

                if (
                    !isSameDay(
                        selectedCalendar,
                        today
                    )
                ) {
                    selectedCalendar.add(
                        Calendar.DAY_OF_YEAR,
                        1
                    )

                    updateSelectedDateLabel()
                    loadHistoryForSelectedDate()
                }
            }

        binding.txtSelectedDate
            .setOnClickListener {
                showDatePicker()
            }
    }

    private fun showDatePicker() {
        val year =
            selectedCalendar.get(
                Calendar.YEAR
            )

        val month =
            selectedCalendar.get(
                Calendar.MONTH
            )

        val day =
            selectedCalendar.get(
                Calendar.DAY_OF_MONTH
            )

        val dialog =
            DatePickerDialog(
                requireContext(),
                {
                        _,
                        selectedYear,
                        selectedMonth,
                        selectedDay ->

                    selectedCalendar.set(
                        Calendar.YEAR,
                        selectedYear
                    )

                    selectedCalendar.set(
                        Calendar.MONTH,
                        selectedMonth
                    )

                    selectedCalendar.set(
                        Calendar.DAY_OF_MONTH,
                        selectedDay
                    )

                    updateSelectedDateLabel()
                    loadHistoryForSelectedDate()
                },
                year,
                month,
                day
            )

        dialog.datePicker.maxDate =
            System.currentTimeMillis()

        dialog.show()
    }

    private fun loadHistoryForSelectedDate() {
        if (_binding == null) {
            return
        }

        val allHistory =
            prefs.getHistory()
                .sortedByDescending {
                    it.timestamp
                }

        val filtered =
            allHistory.filter {
                isSameDay(
                    it.timestamp,
                    selectedCalendar
                )
            }

        val displayList =
            filtered.map {
                HistoryListItem.RecordItem(it)
            }

        historyAdapter.updateData(
            displayList
        )

        val dayTotal =
            prefs.getTotalKcalForDate(
                selectedCalendar
            )

        binding.txtDayTotalKcal.text =
            "當日總熱量：$dayTotal kcal"

        updateEmptyState(
            filtered.isEmpty()
        )

        val today =
            Calendar.getInstance()

        binding.btnNextDate.isEnabled =
            !isSameDay(
                selectedCalendar,
                today
            )

        binding.btnNextDate.alpha =
            if (
                binding.btnNextDate
                    .isEnabled
            ) {
                1f
            } else {
                0.35f
            }
    }

    private fun deleteRecord(
        target: HistoryRecord
    ) {
        val list =
            prefs.getHistory()
                .toMutableList()

        val index =
            list.indexOfFirst {
                it.timestamp ==
                        target.timestamp &&
                        it.photoPath ==
                        target.photoPath &&
                        it.kcal ==
                        target.kcal
            }

        if (index != -1) {
            prefs.deleteHistoryAt(
                index
            )

            loadHistoryForSelectedDate()

            Toast.makeText(
                requireContext(),
                "已刪除歷史紀錄",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun updateSelectedDateLabel() {
        if (_binding == null) {
            return
        }

        val today =
            Calendar.getInstance()

        val yesterday =
            Calendar.getInstance().apply {
                add(
                    Calendar.DAY_OF_YEAR,
                    -1
                )
            }

        binding.txtSelectedDate.text =
            when {
                isSameDay(
                    selectedCalendar,
                    today
                ) -> {
                    "今天"
                }

                isSameDay(
                    selectedCalendar,
                    yesterday
                ) -> {
                    "昨天"
                }

                else -> {
                    formatDate(
                        selectedCalendar
                            .timeInMillis
                    )
                }
            }
    }

    private fun updateEmptyState(
        isEmpty: Boolean
    ) {
        binding.recyclerViewHistory
            .visibility =
            if (isEmpty) {
                View.GONE
            } else {
                View.VISIBLE
            }

        binding.txtEmptyHistory
            .visibility =
            if (isEmpty) {
                View.VISIBLE
            } else {
                View.GONE
            }
    }

    private fun isSameDay(
        timestamp: Long,
        calendar: Calendar
    ): Boolean {
        val itemCal =
            Calendar.getInstance().apply {
                timeInMillis = timestamp
            }

        return isSameDay(
            itemCal,
            calendar
        )
    }

    private fun isSameDay(
        cal1: Calendar,
        cal2: Calendar
    ): Boolean {
        return cal1.get(
            Calendar.YEAR
        ) == cal2.get(
            Calendar.YEAR
        ) &&
                cal1.get(
                    Calendar.DAY_OF_YEAR
                ) == cal2.get(
            Calendar.DAY_OF_YEAR
        )
    }

    private fun formatDate(
        timestamp: Long
    ): String {
        val sdf =
            SimpleDateFormat(
                "yyyy/MM/dd",
                Locale.getDefault()
            )

        return sdf.format(
            Date(timestamp)
        )
    }

    override fun onDestroyView() {
        super.onDestroyView()

        _binding = null
    }
}