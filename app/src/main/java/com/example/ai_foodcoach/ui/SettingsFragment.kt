package com.example.ai_foodcoach.ui

import android.R
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.fragment.app.Fragment
import com.example.ai_foodcoach.data.UserPrefs
import com.example.ai_foodcoach.databinding.FragmentSettingsBinding

class SettingsFragment : Fragment() {

    private var _binding: FragmentSettingsBinding? = null
    private val binding get() = _binding!!

    private lateinit var prefs: UserPrefs

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentSettingsBinding.inflate(inflater, container, false)
        prefs = UserPrefs(requireContext())
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {

        val genderOptions = listOf("男", "女", "其他")
        val genderAdapter = ArrayAdapter(
            requireContext(),
            R.layout.simple_spinner_dropdown_item,
            genderOptions
        )
        binding.spinnerGender.adapter = genderAdapter

        // 載入已儲存設定
        binding.etName.setText(prefs.getUserName())
        binding.etAge.setText(prefs.getUserAge().toString())
        binding.etHeight.setText(prefs.getUserHeight().toString())
        binding.etWeight.setText(prefs.getUserWeight().toString())
        binding.etGoal.setText(prefs.getGoalKcal().toString())
        binding.swTips.isChecked = prefs.getShowTips()

        val savedGender = prefs.getUserGender()
        val genderIndex = genderOptions.indexOf(savedGender).let { if (it >= 0) it else 0 }
        binding.spinnerGender.setSelection(genderIndex)

        // 儲存設定
        binding.btnSave.setOnClickListener {
            val name = binding.etName.text.toString().ifBlank { "使用者" }
            val age = binding.etAge.text.toString().toIntOrNull() ?: 20
            val height = binding.etHeight.text.toString().toIntOrNull() ?: 170
            val weight = binding.etWeight.text.toString().toFloatOrNull() ?: 60f
            val gender = binding.spinnerGender.selectedItem.toString()
            val goal = binding.etGoal.text.toString().toIntOrNull() ?: 2100
            val tips = binding.swTips.isChecked

            prefs.saveSettings(
                name = name,
                age = age,
                height = height,
                weight = weight,
                gender = gender,
                goalKcal = goal,
                showTips = tips
            )

            Toast.makeText(requireContext(), "已儲存設定", Toast.LENGTH_SHORT).show()
        }

        binding.btnBack.setOnClickListener {
            val popped = parentFragmentManager.popBackStackImmediate()
            if (!popped) {
                parentFragmentManager.beginTransaction()
                    .replace(com.example.ai_foodcoach.R.id.fragmentContainer, HomeFragment())
                    .commit()
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}