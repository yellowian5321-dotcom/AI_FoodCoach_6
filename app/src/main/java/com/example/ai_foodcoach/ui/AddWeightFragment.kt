package com.example.ai_foodcoach.ui

import android.app.DatePickerDialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import com.example.ai_foodcoach.R
import com.example.ai_foodcoach.data.UserPrefs
import com.example.ai_foodcoach.databinding.FragmentAddWeightBinding
import com.example.ai_foodcoach.ui.HomeFragment
import java.util.Calendar

class AddWeightFragment : Fragment() {

    private var _binding: FragmentAddWeightBinding? = null
    private val binding get() = _binding!!

    private lateinit var prefs: UserPrefs
    private val selectedDate: Calendar = Calendar.getInstance()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentAddWeightBinding.inflate(inflater, container, false)
        prefs = UserPrefs(requireContext())
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        updateDateText()

        binding.btnBack.setOnClickListener {
            parentFragmentManager.popBackStack()
        }

        binding.rowDate.setOnClickListener {
            showDatePicker()
        }

        binding.btnSave.setOnClickListener {
            saveWeight()
        }
    }

    private fun showDatePicker() {
        val year = selectedDate.get(Calendar.YEAR)
        val month = selectedDate.get(Calendar.MONTH)
        val day = selectedDate.get(Calendar.DAY_OF_MONTH)

        val dialog = DatePickerDialog(
            requireContext(),
            { _, y, m, d ->
                selectedDate.set(Calendar.YEAR, y)
                selectedDate.set(Calendar.MONTH, m)
                selectedDate.set(Calendar.DAY_OF_MONTH, d)
                updateDateText()
            },
            year,
            month,
            day
        )

        dialog.datePicker.maxDate = System.currentTimeMillis()
        dialog.show()
    }

    private fun updateDateText() {
        val year = selectedDate.get(Calendar.YEAR)
        val month = selectedDate.get(Calendar.MONTH) + 1
        val day = selectedDate.get(Calendar.DAY_OF_MONTH)
        binding.txtDateValue.text = "${year}年${month}月${day}日"
    }

    private fun saveWeight() {
        val input = binding.etWeight.text.toString().trim()
        val weight = input.toFloatOrNull()

        if (weight == null || weight <= 0f) {
            Toast.makeText(requireContext(), "請輸入正確體重", Toast.LENGTH_SHORT).show()
            return
        }

        selectedDate.set(Calendar.HOUR_OF_DAY, 0)
        selectedDate.set(Calendar.MINUTE, 0)
        selectedDate.set(Calendar.SECOND, 0)
        selectedDate.set(Calendar.MILLISECOND, 0)

        prefs.addOrUpdateWeightRecord(
            timestamp = selectedDate.timeInMillis,
            weight = weight
        )

        Toast.makeText(requireContext(), "體重已儲存", Toast.LENGTH_SHORT).show()

        parentFragmentManager.popBackStack()
        parentFragmentManager.beginTransaction()
            .replace(R.id.fragmentContainer, HomeFragment())
            .commit()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}