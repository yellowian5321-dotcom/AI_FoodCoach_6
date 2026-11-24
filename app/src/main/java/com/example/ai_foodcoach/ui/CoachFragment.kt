
package com.example.ai_foodcoach.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.ArrayAdapter
import android.widget.Spinner
import android.widget.Toast
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.ai_foodcoach.R
import com.example.ai_foodcoach.data.ChatMessage
import com.example.ai_foodcoach.data.UserPrefs
import com.example.ai_foodcoach.data.WorkoutRecord
import com.example.ai_foodcoach.database.ChatDatabaseHelper
import com.example.ai_foodcoach.database.WorkoutDatabaseHelper
import com.example.ai_foodcoach.databinding.FragmentCoachBinding
import com.example.ai_foodcoach.health.ThreeHighsAiContextReader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class CoachFragment : Fragment() {

    private var _binding: FragmentCoachBinding? = null
    private val binding get() = _binding!!

    private lateinit var prefs: UserPrefs
    private lateinit var workoutDatabase: WorkoutDatabaseHelper
    private lateinit var chatDatabase: ChatDatabaseHelper
    private lateinit var chatAdapter: ChatMessageAdapter

    private var localUserId = -1L
    private var currentSessionId = -1L
    private var isLoading = false

    // 直接連接 Gemini API，不使用 Firebase AI Logic
    private val directGemini by lazy {
        GeminiDirectClient()
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {

        _binding = FragmentCoachBinding.inflate(
            inflater,
            container,
            false
        )

        prefs = UserPrefs(requireContext())

        workoutDatabase = WorkoutDatabaseHelper(
            requireContext().applicationContext
        )

        chatDatabase = ChatDatabaseHelper(
            requireContext().applicationContext
        )

        return binding.root
    }

    override fun onViewCreated(
        view: View,
        savedInstanceState: Bundle?
    ) {
        super.onViewCreated(view, savedInstanceState)

        currentSessionId = savedInstanceState?.getLong(
            KEY_SESSION,
            -1L
        ) ?: -1L

        setupChatList()
        setupKeyboard()
        setupHistoryListener()

        // 美化三個下拉選單
        setupSpinners()

        setupButtons()
        refreshScreen()

        if (prefs.isCoachSetupCompleted()) {
            initializeChat()
        }
    }

    override fun onResume() {
        super.onResume()

        if (::prefs.isInitialized && _binding != null) {
            refreshScreen()
        }
    }

    // ========================================
    // 初始化聊天列表
    // ========================================

    private fun setupChatList() {

        chatAdapter = ChatMessageAdapter()

        binding.recyclerChat.apply {

            layoutManager = LinearLayoutManager(
                requireContext()
            ).apply {
                stackFromEnd = true
            }

            adapter = chatAdapter
        }
    }

    // ========================================
    // 鍵盤顯示處理
    // ========================================

    private fun setupKeyboard() {

        requireActivity().window.setSoftInputMode(
            WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        )

        ViewCompat.setOnApplyWindowInsetsListener(
            binding.root
        ) { view, insets ->

            val keyboardVisible = insets.isVisible(
                WindowInsetsCompat.Type.ime()
            )

            val bottom = if (keyboardVisible) {

                insets.getInsets(
                    WindowInsetsCompat.Type.ime()
                ).bottom

            } else {

                insets.getInsets(
                    WindowInsetsCompat.Type.navigationBars()
                ).bottom
            }

            view.updatePadding(bottom = bottom)

            if (keyboardVisible) {

                binding.recyclerChat.post {

                    val last = chatAdapter.itemCount - 1

                    if (last >= 0) {
                        binding.recyclerChat.scrollToPosition(last)
                    }
                }
            }

            insets
        }

        ViewCompat.requestApplyInsets(binding.root)
    }

    // ========================================
    // 聊天歷史切換
    // ========================================

    private fun setupHistoryListener() {

        parentFragmentManager.setFragmentResultListener(
            ChatHistoryDialogFragment.RESULT_KEY,
            viewLifecycleOwner
        ) { _, data ->

            val selected = data.getLong(
                ChatHistoryDialogFragment.RESULT_SESSION_ID,
                -1L
            )

            if (selected > 0L) {
                currentSessionId = selected
                loadCurrentConversation()
            }
        }
    }

    // ========================================
    // 深色 Spinner
    // 白色文字與下拉選項
    // ========================================

    private fun setupDarkSpinner(
        spinner: Spinner,
        options: List<String>
    ) {

        val adapter = ArrayAdapter(
            requireContext(),
            R.layout.spinner_item_selected_dark,
            options
        )

        adapter.setDropDownViewResource(
            R.layout.spinner_item_dropdown_dark
        )

        spinner.adapter = adapter

        spinner.setPopupBackgroundResource(
            R.drawable.bg_spinner_popup_dark
        )
    }

    // ========================================
    // 初始化三個選單
    // 使用原本 XML 正確 ID
    // ========================================

    private fun setupSpinners() {

        setupDarkSpinner(
            binding.spGender,
            listOf(
                "男",
                "女"
            )
        )

        setupDarkSpinner(
            binding.spGoal,
            listOf(
                "減脂",
                "增肌",
                "維持"
            )
        )

        setupDarkSpinner(
            binding.spWeeks,
            listOf(
                "4 週（快速）",
                "8 週（標準）",
                "12 週（穩健）"
            )
        )

        binding.spWeeks.setSelection(1)
    }

    // ========================================
    // 按鈕功能
    // ========================================

    private fun setupButtons() {

        binding.btnCreatePlan.setOnClickListener {
            createCoachProfileAndPlan()
        }

        binding.btnAskCoach.setOnClickListener {
            askCoach()
        }

        binding.btnNewChat.setOnClickListener {
            createNewConversation()
        }

        binding.btnChatHistory.setOnClickListener {
            openChatHistory()
        }

        binding.btnResetCoach.setOnClickListener {

            if (isLoading) return@setOnClickListener

            prefs.resetCoachSetup()
            clearSetupFields()
            refreshScreen()

            showToast("已清除 AI 教練設定")
        }
    }

    private fun refreshScreen() {

        if (_binding == null) return

        val completed = prefs.isCoachSetupCompleted()

        binding.layoutSetup.visibility =
            if (completed) View.GONE else View.VISIBLE

        binding.layoutCoach.visibility =
            if (completed) View.VISIBLE else View.GONE

        if (completed) {
            showCoachInformation()
        }
    }

    // ========================================
    // 初始化聊天資料庫
    // ========================================

    private fun initializeChat() {

        binding.btnNewChat.isEnabled = false
        binding.btnChatHistory.isEnabled = false

        viewLifecycleOwner.lifecycleScope.launch {

            try {

                val state = withContext(Dispatchers.IO) {

                    val userId =
                        chatDatabase.getOrCreateLocalUserId()

                    val sessionId = if (
                        currentSessionId > 0L &&
                        chatDatabase.sessionBelongsToUser(
                            currentSessionId,
                            userId
                        )
                    ) {

                        currentSessionId

                    } else {

                        chatDatabase.getLatestSessionId(userId)
                            ?: chatDatabase.createSession(userId)
                    }

                    migrateSavedPlanIfNeeded(
                        sessionId,
                        userId
                    )

                    ChatState(
                        userId,
                        sessionId,
                        chatDatabase.getSessionTitle(sessionId),
                        chatDatabase.getMessages(sessionId)
                    )
                }

                if (_binding == null) return@launch

                localUserId = state.userId
                currentSessionId = state.sessionId

                showConversation(state)

                binding.btnNewChat.isEnabled = true
                binding.btnChatHistory.isEnabled = true

            } catch (e: CancellationException) {
                throw e

            } catch (e: Exception) {

                showToast(
                    "無法讀取聊天紀錄：${e.message}"
                )
            }
        }
    }

    private fun migrateSavedPlanIfNeeded(
        sessionId: Long,
        userId: Long
    ) {

        if (
            chatDatabase.getUserMessageCount(userId) > 0
        ) {
            return
        }

        val savedPlan = prefs.getFirstWeekPlan()

        if (savedPlan.isBlank()) return

        chatDatabase.insertMessage(
            sessionId,
            ChatMessage.ROLE_USER,
            "請幫我建立第一週健身與飲食計畫。"
        )

        chatDatabase.insertMessage(
            sessionId,
            ChatMessage.ROLE_ASSISTANT,
            savedPlan
        )
    }

    // ========================================
    // 建立新對話
    // ========================================

    private fun createNewConversation() {

        if (isLoading) return

        if (localUserId <= 0L) {
            showToast("聊天紀錄尚未準備完成")
            return
        }

        viewLifecycleOwner.lifecycleScope.launch {

            try {

                currentSessionId = withContext(
                    Dispatchers.IO
                ) {
                    chatDatabase.createSession(localUserId)
                }

                loadCurrentConversation()

                binding.etQuestion.requestFocus()

            } catch (e: CancellationException) {
                throw e

            } catch (e: Exception) {

                showToast(
                    "建立新對話失敗：${e.message}"
                )
            }
        }
    }

    // ========================================
    // 開啟聊天歷史
    // ========================================

    private fun openChatHistory() {

        if (localUserId <= 0L) {
            showToast("聊天紀錄尚未準備完成")
            return
        }

        ChatHistoryDialogFragment.newInstance(
            userId = localUserId,
            currentSessionId = currentSessionId
        ).show(
            parentFragmentManager,
            ChatHistoryDialogFragment.TAG
        )
    }

    private fun loadCurrentConversation() {

        val sessionId = currentSessionId

        if (sessionId <= 0L || _binding == null) return

        viewLifecycleOwner.lifecycleScope.launch {

            try {

                val state = withContext(
                    Dispatchers.IO
                ) {

                    ChatState(
                        localUserId,
                        sessionId,
                        chatDatabase.getSessionTitle(sessionId),
                        chatDatabase.getMessages(sessionId)
                    )
                }

                if (
                    _binding != null &&
                    currentSessionId == sessionId
                ) {
                    showConversation(state)
                }

            } catch (e: CancellationException) {
                throw e

            } catch (e: Exception) {

                showToast(
                    "載入聊天失敗：${e.message}"
                )
            }
        }
    }

    private fun showConversation(
        state: ChatState
    ) {

        binding.txtSessionTitle.text = state.title

        chatAdapter.submitList(state.messages) {

            val last = state.messages.lastIndex

            if (last >= 0) {
                binding.recyclerChat.scrollToPosition(last)
            }
        }

        binding.txtEmptyChat.visibility =
            if (state.messages.isEmpty()) {
                View.VISIBLE
            } else {
                View.GONE
            }
    }

    // ========================================
    // 建立健身檔案
    // ========================================

    private fun createCoachProfileAndPlan() {

        val gender =
            binding.spGender.selectedItem?.toString() ?: "男"

        val age =
            binding.etAge.text.toString().toIntOrNull()

        val height =
            binding.etHeight.text.toString().toIntOrNull()

        val weight =
            binding.etWeight.text.toString().toFloatOrNull()

        val bodyFat =
            binding.etBodyFat.text.toString().toFloatOrNull()

        val goal =
            binding.spGoal.selectedItem?.toString() ?: "減脂"

        val targetWeight =
            binding.etTargetWeight.text.toString().toFloatOrNull()

        val targetBodyFat =
            binding.etTargetBodyFat.text.toString().toFloatOrNull()

        val totalWeeks = when (
            binding.spWeeks.selectedItemPosition
        ) {
            0 -> 4
            1 -> 8
            2 -> 12
            else -> 8
        }

        if (
            age == null ||
            height == null ||
            weight == null ||
            bodyFat == null ||
            targetWeight == null ||
            targetBodyFat == null
        ) {
            showToast("請完整填寫健康資料")
            return
        }

        if (age !in 10..100) {
            showToast("請輸入正確的年齡")
            return
        }

        if (height !in 100..250) {
            showToast("請輸入正確的身高")
            return
        }

        if (
            !weight.isFinite() ||
            weight <= 20f ||
            weight > 300f
        ) {
            showToast("請輸入正確的目前體重")
            return
        }

        if (
            !targetWeight.isFinite() ||
            targetWeight <= 20f ||
            targetWeight > 300f
        ) {
            showToast("請輸入正確的目標體重")
            return
        }

        if (
            !bodyFat.isFinite() ||
            bodyFat < 1f ||
            bodyFat > 70f
        ) {
            showToast("請輸入正確的目前體脂")
            return
        }

        if (
            !targetBodyFat.isFinite() ||
            targetBodyFat < 1f ||
            targetBodyFat > 70f
        ) {
            showToast("請輸入正確的目標體脂")
            return
        }

        if (
            goal == "減脂" &&
            targetWeight > weight
        ) {
            showToast("減脂目標體重應低於目前體重")
            return
        }

        if (
            goal == "增肌" &&
            targetWeight < weight
        ) {
            showToast("增肌目標體重應高於目前體重")
            return
        }

        prefs.saveCoachProfile(
            gender = gender,
            age = age,
            height = height,
            weight = weight,
            bodyFat = bodyFat,
            fitnessGoal = goal,
            targetWeight = targetWeight,
            targetBodyFat = targetBodyFat,
            totalWeeks = totalWeeks
        )

        generateFirstWeekPlan()
    }

    // ========================================
    // 第一週健身計畫
    // ========================================

    private fun generateFirstWeekPlan() {

        if (isLoading) return

        binding.layoutSetup.visibility = View.GONE
        binding.layoutCoach.visibility = View.VISIBLE

        showCoachInformation()

        val task = """
請建立第一週詳細健身與飲食計畫。

請包含：
1. 第一週階段目標
2. 每日建議熱量
3. 蛋白質、碳水化合物、脂肪建議
4. 七天運動安排
5. 最近訓練部位與休息時間
6. 每日飲食原則
7. 睡眠及恢復
8. 健康與運動安全提醒

如有三高疾病設定或測量紀錄，
應根據實際資料調整建議。
        """.trimIndent()

        sendToCoach(
            question = "請幫我建立第一週健身與飲食計畫。",
            task = task,
            saveAsFirstWeekPlan = true
        )
    }

    // ========================================
    // AI 教練提問
    // ========================================

    private fun askCoach() {

        val question = binding.etQuestion.text
            .toString()
            .trim()

        if (question.isBlank()) {
            showToast("請先輸入問題")
            return
        }

        val task = """
【使用者這次的問題】
$question

請依照使用者實際的：
- 健身目標
- 今日飲食與歷史紀錄
- 運動紀錄
- Health Connect 資料
- 高血壓、高血糖、糖尿病或高血脂設定
- 血壓、血糖、血脂測量紀錄

提供個人化回答。

如詢問三高相關問題，
應優先引用實際測量數值與日期。

如詢問飲食，
請結合熱量攝取及已知三高資料。

如詢問運動，
請考慮訓練部位、休息時間及已知健康風險。

沒有紀錄時必須明確說明。
        """.trimIndent()

        sendToCoach(
            question = question,
            task = task,
            saveAsFirstWeekPlan = false
        )
    }

    // ========================================
    // AI 請求共用流程
    // ========================================

    private fun sendToCoach(
        question: String,
        task: String,
        saveAsFirstWeekPlan: Boolean
    ) {

        if (isLoading) return

        setLoading(true)

        viewLifecycleOwner.lifecycleScope.launch {

            try {

                val request = withContext(
                    Dispatchers.IO
                ) {

                    val userId = if (localUserId > 0L) {
                        localUserId
                    } else {
                        chatDatabase.getOrCreateLocalUserId()
                    }

                    val sessionId = if (
                        currentSessionId > 0L &&
                        chatDatabase.sessionBelongsToUser(
                            currentSessionId,
                            userId
                        )
                    ) {
                        currentSessionId
                    } else {
                        chatDatabase.createSession(userId)
                    }

                    val messageId =
                        chatDatabase.insertMessage(
                            sessionId,
                            ChatMessage.ROLE_USER,
                            question
                        )

                    RequestState(
                        userId,
                        sessionId,
                        chatDatabase.getMessagesBefore(
                            sessionId,
                            messageId,
                            CHAT_CONTEXT_LIMIT
                        )
                    )
                }

                localUserId = request.userId
                currentSessionId = request.sessionId

                if (_binding == null) return@launch

                if (!saveAsFirstWeekPlan) {
                    binding.etQuestion.text?.clear()
                }

                loadCurrentConversation()

                // 讀取原本飲食紀錄
                val foodContext = loadFoodContext()

                // 讀取原本運動紀錄
                val workoutContext = loadWorkoutContext()

                // 讀取本機三高資料庫
                val threeHighsContext =
                    loadThreeHighsContext(
                        request.userId
                    )

                val prompt = buildCoachPrompt(
                    task = task,
                    foodContext = foodContext,
                    workoutContext = workoutContext,
                    conversationContext =
                        formatConversationContext(
                            request.previousMessages
                        ),
                    threeHighsContext = threeHighsContext
                )

                // Gemini API
                val answer =
                    generateContentWithRetry(prompt)

                if (saveAsFirstWeekPlan) {
                    prefs.saveFirstWeekPlan(answer)
                }

                // 儲存到 SQLite
                withContext(Dispatchers.IO) {
                    chatDatabase.insertMessage(
                        request.sessionId,
                        ChatMessage.ROLE_ASSISTANT,
                        answer
                    )
                }

                if (_binding == null) return@launch

                loadCurrentConversation()

                if (!saveAsFirstWeekPlan) {

                    val xp = if (
                        listOf(
                            "吃",
                            "喝",
                            "跑",
                            "走",
                            "運動",
                            "訓練"
                        ).any { question.contains(it) }
                    ) {
                        15
                    } else {
                        10
                    }

                    prefs.addCoachXp(xp)
                    showCoachInformation()
                }

            } catch (e: CancellationException) {
                throw e

            } catch (e: Exception) {

                val prefix = if (saveAsFirstWeekPlan) {
                    "健康檔案已儲存，但計畫產生失敗"
                } else {
                    "AI 教練連線失敗"
                }

                showToast(
                    "$prefix：${e.message ?: "未知錯誤"}"
                )

            } finally {

                if (_binding != null) {
                    setLoading(false)
                }
            }
        }
    }

    // ========================================
    // 讀取三高資料庫
    // ========================================

    private suspend fun loadThreeHighsContext(
        userId: Long
    ): String = withContext(Dispatchers.IO) {

        try {

            val reader = ThreeHighsAiContextReader(
                chatDatabase
            )

            reader.buildContext(userId)

        } catch (e: CancellationException) {
            throw e

        } catch (e: Exception) {

            """
【三高健康資料】
讀取失敗：${e.message ?: "未知錯誤"}

目前無法確認疾病設定及測量紀錄。
不能自行假設使用者沒有三高，
也不能捏造健康數值。
            """.trimIndent()
        }
    }

    // ========================================
    // Gemini REST API 呼叫
    // ========================================

    private suspend fun generateContentWithRetry(
        prompt: String,
        maxAttempts: Int = 3
    ): String {

        var lastException: Exception? = null

        repeat(maxAttempts) { attempt ->

            try {

                val answer = directGemini.generate(prompt)

                if (answer.isBlank()) {
                    throw IllegalStateException(
                        "Gemini 沒有回傳內容"
                    )
                }

                return answer

            } catch (e: CancellationException) {
                throw e

            } catch (e: Exception) {

                lastException = e

                val message = e.message
                    .orEmpty()
                    .lowercase()

                val retryable = listOf(
                    "429",
                    "503",
                    "temporarily",
                    "unavailable",
                    "resource exhausted"
                ).any {
                    message.contains(it)
                }

                if (
                    !retryable ||
                    attempt == maxAttempts - 1
                ) {
                    throw e
                }

                delay((attempt + 1) * 2000L)
            }
        }

        throw lastException
            ?: IllegalStateException(
                "Gemini API 呼叫失敗"
            )
    }

    // ========================================
    // 讀取飲食紀錄
    // ========================================

    private suspend fun loadFoodContext(): String =
        withContext(Dispatchers.IO) {

            try {

                val records = prefs.getHistory()
                    .sortedByDescending { it.timestamp }

                if (records.isEmpty()) {
                    return@withContext "目前沒有飲食歷史紀錄。"
                }

                buildString {

                    appendLine("【全部飲食歷史】")
                    appendLine("共 ${records.size} 筆")

                    appendLine(
                        "總紀錄熱量：" +
                                "${records.sumOf { it.kcal }} kcal"
                    )

                    records.forEach { record ->

                        appendLine(
                            "- ${formatDateTime(record.timestamp)}" +
                                    "｜${record.foodName}" +
                                    "｜${record.kcal} kcal"
                        )

                        if (record.advice.isNotBlank()) {

                            appendLine(
                                "當時建議：" +
                                        record.advice.take(300)
                            )
                        }
                    }
                }

            } catch (e: CancellationException) {
                throw e

            } catch (e: Exception) {

                "飲食紀錄讀取失敗，不能自行猜測資料。"
            }
        }

    // ========================================
    // 讀取運動紀錄
    // ========================================

    private suspend fun loadWorkoutContext(): String =
        withContext(Dispatchers.IO) {

            try {

                buildWorkoutContext(
                    workoutDatabase.getAll()
                )

            } catch (e: CancellationException) {
                throw e

            } catch (e: Exception) {

                "運動紀錄讀取失敗，不能自行猜測資料。"
            }
        }

    private fun buildWorkoutContext(
        allRecords: List<WorkoutRecord>
    ): String {

        val now = System.currentTimeMillis()

        val records = allRecords
            .filter { it.startTimeMillis <= now }
            .sortedByDescending {
                it.startTimeMillis
            }

        if (records.isEmpty()) {
            return "目前沒有可分析的本地運動紀錄。"
        }

        val last7 = records.filter {
            it.startTimeMillis >= getPeriodStart(7)
        }

        val last30 = records.filter {
            it.startTimeMillis >= getPeriodStart(30)
        }

        val latest = records.first()

        return buildString {

            appendLine("【最近一次運動】")

            appendLine(
                "${formatDateTime(latest.startTimeMillis)}" +
                        "｜${latest.name}"
            )

            appendLine(
                "距今 ${calculateDaysSince(latest.startTimeMillis)} 天"
            )

            appendLine(
                "最近連續訓練天數：" +
                        calculateTrainingStreak(last30)
            )

            appendLine()

            appendLine(
                buildPeriodSummary(
                    "最近 7 天",
                    last7
                )
            )

            appendLine()

            appendLine(
                buildPeriodSummary(
                    "最近 30 天",
                    last30
                )
            )

            appendLine()

            appendLine(
                buildPeriodSummary(
                    "全部期間",
                    records
                )
            )

            appendLine()

            appendLine("【逐筆運動紀錄】")

            records.forEach {
                appendLine(buildRecordLine(it))
            }
        }
    }

    private fun buildPeriodSummary(
        title: String,
        records: List<WorkoutRecord>
    ): String {

        if (records.isEmpty()) {
            return "【$title】\n運動紀錄：0 筆"
        }

        val days = records.map {
            dateKey(it.startTimeMillis)
        }.distinct().size

        val calories = records.mapNotNull {
            it.caloriesKcal
        }

        val sets = records.mapNotNull { it.sets }
        val reps = records.mapNotNull { it.reps }

        val weights = records.mapNotNull {
            it.weightKg
        }

        val distances = records.mapNotNull {
            it.distanceKm
        }

        val volumes = records.mapNotNull { record ->

            val weight = record.weightKg
            val count = record.sets
            val repsCount = record.reps

            if (
                weight != null &&
                count != null &&
                repsCount != null
            ) {
                weight * count * repsCount
            } else {
                null
            }
        }

        fun distribution(
            items: List<String>
        ): String {

            val counts = items
                .filter { it.isNotBlank() }
                .groupingBy { it }
                .eachCount()

            return if (counts.isEmpty()) {
                "無資料"
            } else {

                counts.entries
                    .sortedByDescending { it.value }
                    .joinToString("、") {
                        "${it.key} ${it.value} 次"
                    }
            }
        }

        fun sumKnown(
            values: List<Double>,
            unit: String
        ): String {

            return if (values.isEmpty()) {
                "無資料"
            } else {
                "${formatDecimal(values.sum())} $unit"
            }
        }

        return buildString {

            appendLine("【$title】")
            appendLine("紀錄：${records.size} 筆")
            appendLine("運動天數：$days 天")

            appendLine(
                "運動時間：" +
                        "${records.sumOf { it.durationMinutes }} 分鐘"
            )

            appendLine(
                "運動名稱：" +
                        distribution(records.map { it.name })
            )

            appendLine(
                "運動部位：" +
                        distribution(records.map { it.bodyPart })
            )

            appendLine(
                "運動類別：" +
                        distribution(records.map { it.category })
            )

            appendLine(
                "資料來源：" +
                        distribution(records.map { it.source })
            )

            appendLine(
                "已知熱量：" +
                        sumKnown(calories, "kcal")
            )

            appendLine("已知組數：${sets.sum()}")
            appendLine("已知次數：${reps.sum()}")

            appendLine(
                "重量範圍：" +
                        if (weights.isEmpty()) {
                            "無資料"
                        } else {
                            "${formatDecimal(weights.minOrNull()!!)}～" +
                                    "${formatDecimal(weights.maxOrNull()!!)} kg"
                        }
            )

            appendLine(
                "已知距離：" +
                        sumKnown(distances, "km")
            )

            appendLine(
                "已知訓練量：" +
                        sumKnown(volumes, "kg")
            )
        }
    }

    private fun buildRecordLine(
        record: WorkoutRecord
    ): String {

        val details = mutableListOf<String>()

        details.add(
            formatDateTime(record.startTimeMillis)
        )

        details.add(
            record.name.ifBlank { "未命名運動" }
        )

        if (record.category.isNotBlank()) {
            details.add("類別：${record.category}")
        }

        if (record.bodyPart.isNotBlank()) {
            details.add("部位：${record.bodyPart}")
        }

        details.add(
            "時間：${record.durationMinutes} 分鐘"
        )

        record.sets?.let {
            details.add("組數：$it")
        }

        record.reps?.let {
            details.add("次數：$it")
        }

        record.weightKg?.let {
            details.add("重量：${formatDecimal(it)} kg")
        }

        record.distanceKm?.let {
            details.add("距離：${formatDecimal(it)} km")
        }

        record.caloriesKcal?.let {
            details.add("熱量：${formatDecimal(it)} kcal")
        }

        if (record.source.isNotBlank()) {
            details.add("來源：${record.source}")
        }

        return "- " + details.joinToString("｜")
    }

    // ========================================
    // AI 提示詞
    // 整合體重、飲食、運動、三高
    // ========================================

    private fun buildCoachPrompt(
        task: String,
        foodContext: String,
        workoutContext: String,
        conversationContext: String,
        threeHighsContext: String
    ): String = """
你是 AI FoodCoach 的健身與營養教練。

【使用者基本資料】
性別：${prefs.getUserGender()}
年齡：${prefs.getUserAge()} 歲
身高：${prefs.getUserHeight()} 公分
目前體重：${prefs.getCurrentWeightCard()} kg
目前體脂：${prefs.getBodyFat()}%
主要目標：${prefs.getFitnessGoal()}
目標體重：${prefs.getTargetWeightValue()} kg
目標體脂：${prefs.getTargetBodyFat()}%
計畫週期：${prefs.getTotalWeeks()} 週
目前週數：${prefs.getCurrentWeek()} 週
本週目標體重：${prefs.getWeeklyTargetWeight()} kg
BMR：${prefs.getBmr()} kcal
TDEE：${prefs.getTdee()} kcal
今日攝取：${prefs.getTodayTotalKcal()} kcal
今日步數：${prefs.getSteps()} 步
今日運動時間：${prefs.getExerciseMinutes()} 分鐘
今日運動消耗：${prefs.getExerciseKcal()} kcal
經驗值：${prefs.getCoachXp()} XP
等級：LV.${prefs.getCoachLevel()}

【今日飲食摘要】
${prefs.getTodayFoodSummary()}

【飲食歷史】
$foodContext

【運動歷史】
$workoutContext

【APP 本機三高健康紀錄】
$threeHighsContext

【這場對話的先前內容】
$conversationContext

【健康資料分析規則】
1. 三高數據必須依據 APP 實際測量紀錄。
2. 不得自行編造血壓、血糖或血脂數值。
3. 引用健康數據時，盡可能包含時間與單位。
4. 未設定疾病不代表已確認沒有疾病。
5. 自行填寫的疾病不可直接視為醫師診斷。
6. 血糖分析需考慮空腹、飯前或飯後情境。
7. 血脂要分開說明 TC、TG、LDL、HDL。
8. 沒有測量數據時，必須明確說明資料不足。
9. 有高血壓設定時，注意鈉攝取及活動安全。
10. 有糖尿病設定時，注意碳水份量及血糖相關活動風險。
11. 有高血脂設定時，注意脂肪品質與膳食纖維。
12. 不建議停藥、調整藥量或自行更換藥物。
13. 不依單筆測量值進行疾病診斷。
14. 遇到危險症狀，提醒停止活動並尋求醫療協助。

【飲食與運動規則】
1. 只能使用 APP 裡實際有紀錄的資料。
2. 沒有飲食紀錄不代表使用者沒有吃東西。
3. 沒有運動紀錄不代表使用者沒有運動。
4. Health Connect 與本地同步紀錄可能重複，不可直接加總。
5. 不得自行猜測缺少的熱量或運動數值。
6. 需要估算時，必須明確標示為估算。
7. 運動建議須考慮訓練部位和休息間隔。
8. 不提供極端節食或危險運動方式。
9. 對話內容僅用於上下文，不能將猜測當成健康事實。
10. 健康資料若有更新，以實際最新紀錄為準。

【回答方式】
1. 使用繁體中文。
2. 清楚、簡單、有條理。
3. 給出具體可執行的建議。
4. 如果問題與三高無關，不要強行討論三高。
5. 不使用 HTML。

【本次問題】
$task
    """.trimIndent()

    private fun formatConversationContext(
        messages: List<ChatMessage>
    ): String {

        if (messages.isEmpty()) {
            return "尚無先前對話"
        }

        return messages.joinToString("\n\n") { message ->

            val speaker = when (message.role) {
                ChatMessage.ROLE_USER -> "使用者"
                ChatMessage.ROLE_ASSISTANT -> "AI 教練"
                else -> "系統"
            }

            "$speaker：${message.content.take(2000)}"
        }
    }

    // ========================================
    // 日期工具
    // ========================================

    private fun getPeriodStart(days: Int): Long =
        Calendar.getInstance().apply {

            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)

            add(
                Calendar.DAY_OF_MONTH,
                -(days - 1)
            )

        }.timeInMillis

    private fun dateKey(time: Long): String =
        SimpleDateFormat(
            "yyyyMMdd",
            Locale.TAIWAN
        ).format(Date(time))

    private fun startOfDay(time: Long): Long =
        Calendar.getInstance().apply {

            timeInMillis = time

            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)

        }.timeInMillis

    private fun calculateDaysSince(time: Long): Int =
        (
                (
                        startOfDay(System.currentTimeMillis()) -
                                startOfDay(time)
                        ) / DAY_MILLIS
                ).coerceAtLeast(0L).toInt()

    private fun calculateTrainingStreak(
        records: List<WorkoutRecord>
    ): Int {

        val days = records.map {
            startOfDay(it.startTimeMillis)
        }.distinct().sortedDescending()

        if (days.isEmpty()) return 0

        var streak = 1

        for (i in 1 until days.size) {

            if (
                days[i - 1] - days[i] == DAY_MILLIS
            ) {
                streak++
            } else {
                break
            }
        }

        return streak
    }

    private fun formatDateTime(time: Long): String =
        SimpleDateFormat(
            "yyyy/MM/dd HH:mm",
            Locale.TAIWAN
        ).format(Date(time))

    private fun formatDecimal(value: Double): String =
        if (value % 1.0 == 0.0) {
            value.toInt().toString()
        } else {
            String.format(
                Locale.TAIWAN,
                "%.1f",
                value
            )
        }

    // ========================================
    // 更新 AI 教練狀態
    // ========================================

    private fun showCoachInformation() {

        if (_binding == null) return

        binding.txtCoachStatus.text = """
第 ${prefs.getCurrentWeek()}／${prefs.getTotalWeeks()} 週 · ${prefs.getFitnessGoal()} · LV.${prefs.getCoachLevel()}
本週目標 ${String.format(Locale.TAIWAN, "%.2f", prefs.getWeeklyTargetWeight())} kg · 每日參考 ${prefs.getTdee()} kcal
今日已攝取 ${prefs.getTodayTotalKcal()} kcal · ${prefs.getCoachXp()} XP
        """.trimIndent()
    }

    private fun clearSetupFields() {

        binding.etAge.text?.clear()
        binding.etHeight.text?.clear()
        binding.etWeight.text?.clear()
        binding.etBodyFat.text?.clear()
        binding.etTargetWeight.text?.clear()
        binding.etTargetBodyFat.text?.clear()
        binding.etQuestion.text?.clear()

        binding.spGender.setSelection(0)
        binding.spGoal.setSelection(0)
        binding.spWeeks.setSelection(1)
    }

    private fun setLoading(loading: Boolean) {

        isLoading = loading

        binding.progressLoading.visibility =
            if (loading) View.VISIBLE else View.GONE

        binding.btnCreatePlan.isEnabled = !loading
        binding.btnAskCoach.isEnabled = !loading

        binding.btnNewChat.isEnabled =
            !loading && localUserId > 0L

        binding.btnChatHistory.isEnabled =
            !loading && localUserId > 0L

        binding.btnResetCoach.isEnabled = !loading
        binding.etQuestion.isEnabled = !loading
    }

    private fun showToast(message: String) {

        if (!isAdded) return

        Toast.makeText(
            requireContext(),
            message,
            Toast.LENGTH_LONG
        ).show()
    }

    override fun onSaveInstanceState(
        outState: Bundle
    ) {

        outState.putLong(
            KEY_SESSION,
            currentSessionId
        )

        super.onSaveInstanceState(outState)
    }

    override fun onDestroyView() {

        _binding = null

        super.onDestroyView()
    }

    override fun onDestroy() {

        if (::chatDatabase.isInitialized) {
            chatDatabase.close()
        }

        super.onDestroy()
    }

    private data class ChatState(
        val userId: Long,
        val sessionId: Long,
        val title: String,
        val messages: List<ChatMessage>
    )

    private data class RequestState(
        val userId: Long,
        val sessionId: Long,
        val previousMessages: List<ChatMessage>
    )

    companion object {

        private const val DAY_MILLIS =
            24L * 60L * 60L * 1000L

        private const val CHAT_CONTEXT_LIMIT = 20

        private const val KEY_SESSION =
            "current_ai_chat_session_id"
    }
}
