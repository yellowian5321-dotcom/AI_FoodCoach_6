
package com.example.ai_foodcoach

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.GravityCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import com.example.ai_foodcoach.assistant.AiQuickSuggestionManager
import com.example.ai_foodcoach.assistant.FloatingAiAssistantController
import com.example.ai_foodcoach.assistant.MealSuggestionInput
import com.example.ai_foodcoach.databinding.ActivityMainBinding
import com.example.ai_foodcoach.health.HealthOnboardingDialog
import com.example.ai_foodcoach.health.HealthRepository
import com.example.ai_foodcoach.ui.CameraFragment
import com.example.ai_foodcoach.ui.CoachFragment
import com.example.ai_foodcoach.ui.HistoryFragment
import com.example.ai_foodcoach.ui.HomeFragment
import com.example.ai_foodcoach.ui.SettingsFragment
import com.example.ai_foodcoach.ui.WorkoutHistoryFragment
import com.google.android.material.navigation.NavigationView

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    private lateinit var aiSuggestionManager:
            AiQuickSuggestionManager

    private lateinit var floatingAiAssistant:
            FloatingAiAssistantController

    // 新增：健康資料庫
    private lateinit var healthRepository:
            HealthRepository

    private val fragmentLifecycleCallbacks =
        object :
            FragmentManager.FragmentLifecycleCallbacks() {

            override fun onFragmentResumed(
                fragmentManager: FragmentManager,
                fragment: Fragment
            ) {
                super.onFragmentResumed(
                    fragmentManager,
                    fragment
                )

                if (
                    fragment.id == R.id.fragmentContainer &&
                    ::floatingAiAssistant.isInitialized
                ) {
                    floatingAiAssistant.setVisible(true)
                }
            }
        }

    override fun onCreate(
        savedInstanceState: Bundle?
    ) {
        super.onCreate(savedInstanceState)

        binding =
            ActivityMainBinding.inflate(
                layoutInflater
            )

        setContentView(binding.root)

        // 新增：初始化健康資料庫
        healthRepository =
            HealthRepository(applicationContext)

        setupToolbar()

        setupFloatingAiAssistant(
            savedInstanceState
        )

        supportFragmentManager
            .registerFragmentLifecycleCallbacks(
                fragmentLifecycleCallbacks,
                false
            )

        if (savedInstanceState == null) {
            openFragment(
                fragment = HomeFragment(),
                title = "AI FoodCoach"
            )

            binding.navView.setCheckedItem(
                R.id.menu_home
            )
        }

        binding.navView
            .setNavigationItemSelectedListener(
                navListener
            )

        // 新增：第一次開啟時詢問三高
        if (savedInstanceState == null) {
            binding.root.post {
                checkHealthOnboarding()
            }
        }
    }

    /**
     * 新增功能：
     * 檢查是否已經填寫健康問卷。
     *
     * 已填寫：不再顯示。
     * 未填寫：跳出三高詢問畫面。
     */
    private fun checkHealthOnboarding() {

        if (isFinishing || isDestroyed) {
            return
        }

        if (
            healthRepository.isOnboardingCompleted()
        ) {
            return
        }

        // 避免同時顯示重複的對話框
        val existingDialog =
            supportFragmentManager.findFragmentByTag(
                HealthOnboardingDialog.TAG
            )

        if (existingDialog != null) {
            return
        }

        if (supportFragmentManager.isStateSaved) {
            return
        }

        HealthOnboardingDialog().show(
            supportFragmentManager,
            HealthOnboardingDialog.TAG
        )
    }

    private fun setupToolbar() {
        setSupportActionBar(
            binding.toolbar
        )

        binding.toolbar.title =
            "AI FoodCoach"

        binding.toolbar.setNavigationIcon(
            android.R.drawable.ic_menu_sort_by_size
        )

        binding.toolbar
            .setNavigationOnClickListener {
                binding.drawerLayout.openDrawer(
                    GravityCompat.START
                )
            }
    }

    private fun setupFloatingAiAssistant(
        savedInstanceState: Bundle?
    ) {
        aiSuggestionManager =
            AiQuickSuggestionManager(
                applicationContext
            )

        /*
         * 明確宣告成 suspend Lambda，
         * 避免 generateSuggestion() 的 suspend 錯誤。
         */
        val provider: suspend () -> String = {
            aiSuggestionManager.generateSuggestion()
        }

        floatingAiAssistant =
            FloatingAiAssistantController(
                activity = this,

                overlay =
                    binding.aiAssistantOverlay,

                orbContainer =
                    binding.aiOrbContainer,

                orbImage =
                    binding.imgAiAssistant,

                glowView =
                    binding.aiGlow,

                menuDismissArea =
                    binding.aiMenuDismissArea,

                quickMenuCard =
                    binding.cardAiQuickMenu,

                quickMenuItems =
                    listOf(
                        binding.menuAiHome,
                        binding.menuAiCamera,
                        binding.menuAiWorkout,
                        binding.menuAiHistory,
                        binding.menuAiCoach,
                        binding.menuAiSettings
                    ),

                suggestionCard =
                    binding.cardAiSuggestion,

                suggestionText =
                    binding.txtAiSuggestion,

                suggestionAlreadyRequested =
                    savedInstanceState
                        ?.getBoolean(
                            KEY_AI_SUGGESTION_REQUESTED,
                            false
                        )
                        ?: false,

                suggestionProvider =
                    provider,

                onMenuItemSelected = {
                        menuItemId ->

                    openFromAiQuickMenu(
                        menuItemId
                    )
                },

                onOpenAssistant = {
                    openFromAiQuickMenu(
                        R.id.menuAiCoach
                    )
                }
            )
    }

    /**
     * 辨識結果頁建立完成後呼叫。
     * 本次餐點尚未寫入歷史，AiQuickSuggestionManager 會另外加上
     * 今天先前已存的餐點，因此不會重複計算。
     */
    fun showRecognizedMealSuggestion(
        currentMeal: MealSuggestionInput
    ) {
        if (
            !::aiSuggestionManager.isInitialized ||
            !::floatingAiAssistant.isInitialized
        ) {
            return
        }

        floatingAiAssistant
            .requestContextualSuggestion {
                aiSuggestionManager
                    .generateMealSuggestion(
                        currentMeal
                    )
            }
    }

    private fun openFromAiQuickMenu(
        menuItemId: Int
    ) {
        val destination =
            when (menuItemId) {
                R.id.menuAiHome -> {
                    Triple(
                        R.id.menu_home,
                        HomeFragment(),
                        "AI FoodCoach"
                    )
                }

                R.id.menuAiCamera -> {
                    Triple(
                        R.id.menu_camera,
                        CameraFragment(),
                        "拍照分析"
                    )
                }

                R.id.menuAiWorkout -> {
                    Triple(
                        R.id.menu_workout,
                        WorkoutHistoryFragment(),
                        "運動紀錄"
                    )
                }

                R.id.menuAiHistory -> {
                    Triple(
                        R.id.menu_history,
                        HistoryFragment(),
                        "飲食歷史紀錄"
                    )
                }

                R.id.menuAiCoach -> {
                    Triple(
                        R.id.menu_coach,
                        CoachFragment(),
                        "AI 健身教練"
                    )
                }

                R.id.menuAiSettings -> {
                    Triple(
                        R.id.menu_settings,
                        SettingsFragment(),
                        "設定"
                    )
                }

                else -> return
            }

        binding.navView.setCheckedItem(
            destination.first
        )

        openFragment(
            fragment = destination.second,
            title = destination.third
        )
    }

    private val navListener =
        NavigationView
            .OnNavigationItemSelectedListener {
                    item ->

                when (item.itemId) {
                    R.id.menu_home -> {
                        openFragment(
                            HomeFragment(),
                            "AI FoodCoach"
                        )
                    }

                    R.id.menu_camera -> {
                        openFragment(
                            CameraFragment(),
                            "拍照分析"
                        )
                    }

                    R.id.menu_workout -> {
                        openFragment(
                            WorkoutHistoryFragment(),
                            "運動紀錄"
                        )
                    }

                    R.id.menu_history -> {
                        openFragment(
                            HistoryFragment(),
                            "飲食歷史紀錄"
                        )
                    }

                    R.id.menu_coach -> {
                        openFragment(
                            CoachFragment(),
                            "AI 健身教練"
                        )
                    }

                    R.id.menu_settings -> {
                        openFragment(
                            SettingsFragment(),
                            "設定"
                        )
                    }
                }

                binding.drawerLayout.closeDrawer(
                    GravityCompat.START
                )

                true
            }

    private fun openFragment(
        fragment: Fragment,
        title: String
    ) {
        supportFragmentManager.popBackStack(
            null,
            FragmentManager.POP_BACK_STACK_INCLUSIVE
        )

        supportFragmentManager
            .beginTransaction()
            .replace(
                R.id.fragmentContainer,
                fragment
            )
            .commit()

        binding.toolbar.title =
            title
    }

    override fun onPostResume() {
        super.onPostResume()

        val currentFragment =
            supportFragmentManager
                .findFragmentById(
                    R.id.fragmentContainer
                )

        if (
            ::floatingAiAssistant.isInitialized
        ) {
            floatingAiAssistant.setVisible(
                currentFragment != null
            )
        }
    }

    override fun onSaveInstanceState(
        outState: Bundle
    ) {
        if (
            ::floatingAiAssistant.isInitialized
        ) {
            outState.putBoolean(
                KEY_AI_SUGGESTION_REQUESTED,

                floatingAiAssistant
                    .hasRequestedSuggestionThisLaunch()
            )
        }

        super.onSaveInstanceState(
            outState
        )
    }

    override fun onDestroy() {
        supportFragmentManager
            .unregisterFragmentLifecycleCallbacks(
                fragmentLifecycleCallbacks
            )

        if (
            ::floatingAiAssistant.isInitialized
        ) {
            floatingAiAssistant.dispose()
        }

        if (::healthRepository.isInitialized) {
            healthRepository.close()
        }

        super.onDestroy()
    }

    companion object {
        private const val
                KEY_AI_SUGGESTION_REQUESTED =
            "ai_suggestion_requested_this_launch"
    }
}
