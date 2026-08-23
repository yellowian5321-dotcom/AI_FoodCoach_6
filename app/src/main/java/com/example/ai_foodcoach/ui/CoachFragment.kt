package com.example.ai_foodcoach.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.ai_foodcoach.data.ChatMessage
import com.example.ai_foodcoach.data.UserPrefs
import com.example.ai_foodcoach.data.WorkoutRecord
import com.example.ai_foodcoach.database.ChatDatabaseHelper
import com.example.ai_foodcoach.database.WorkoutDatabaseHelper
import com.example.ai_foodcoach.databinding.FragmentCoachBinding
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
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

    private val binding: FragmentCoachBinding
        get() = _binding!!

    private lateinit var prefs: UserPrefs
    private lateinit var workoutDatabase: WorkoutDatabaseHelper
    private lateinit var chatDatabase: ChatDatabaseHelper
    private lateinit var chatAdapter: ChatMessageAdapter

    private var localUserId: Long = -1L
    private var currentSessionId: Long = -1L

    private val model by lazy {
        Firebase.ai(
            backend = GenerativeBackend.googleAI()
        ).generativeModel(
            modelName = "gemini-3.5-flash-lite"
        )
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

        prefs = UserPrefs(
            requireContext()
        )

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

        currentSessionId =
            savedInstanceState?.getLong(KEY_CURRENT_SESSION_ID, -1L)
                ?: -1L

        setupChatList()
        setupKeyboardInsets()
        setupChatResultListener()
        setupSpinners()
        setupButtons()
        refreshScreen()

        if (prefs.isCoachSetupCompleted()) {
            initializeChat()
        }
    }

    override fun onResume() {
        super.onResume()

        if (
            ::prefs.isInitialized &&
            prefs.isCoachSetupCompleted()
        ) {
            refreshScreen()
        }
    }

    private fun setupChatList() {
        chatAdapter = ChatMessageAdapter()

        binding.recyclerChat.apply {
            layoutManager = LinearLayoutManager(requireContext()).apply {
                stackFromEnd = true
            }
            adapter = chatAdapter
        }
    }

    private fun setupKeyboardInsets() {
        requireActivity().window.setSoftInputMode(
            WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        )

        ViewCompat.setOnApplyWindowInsetsListener(
            binding.root
        ) { view, windowInsets ->
            val imeInsets = windowInsets.getInsets(
                WindowInsetsCompat.Type.ime()
            )

            val navigationInsets = windowInsets.getInsets(
                WindowInsetsCompat.Type.navigationBars()
            )

            val keyboardVisible = windowInsets.isVisible(
                WindowInsetsCompat.Type.ime()
            )

            view.updatePadding(
                bottom =
                    if (keyboardVisible) {
                        imeInsets.bottom
                    } else {
                        navigationInsets.bottom
                    }
            )

            if (
                keyboardVisible &&
                ::chatAdapter.isInitialized
            ) {
                binding.recyclerChat.post {
                    val lastPosition =
                        chatAdapter.itemCount - 1

                    if (lastPosition >= 0) {
                        binding.recyclerChat.scrollToPosition(
                            lastPosition
                        )
                    }
                }
            }

            windowInsets
        }

        ViewCompat.requestApplyInsets(
            binding.root
        )
    }

    private fun setupChatResultListener() {
        parentFragmentManager.setFragmentResultListener(
            ChatHistoryDialogFragment.RESULT_KEY,
            viewLifecycleOwner
        ) { _, bundle ->
            val selectedSessionId =
                bundle.getLong(
                    ChatHistoryDialogFragment.RESULT_SESSION_ID,
                    -1L
                )

            if (selectedSessionId > 0L) {
                currentSessionId = selectedSessionId
                loadCurrentConversation()
            }
        }
    }

    private fun setupSpinners() {
        val genderList = listOf(
            "男",
            "女"
        )

        val goalList = listOf(
            "減脂",
            "增肌",
            "維持"
        )

        val weekList = listOf(
            "4 週（快速）",
            "8 週（標準）",
            "12 週（穩健）"
        )

        binding.spGender.adapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_spinner_item,
            genderList
        ).apply {
            setDropDownViewResource(
                android.R.layout.simple_spinner_dropdown_item
            )
        }

        binding.spGoal.adapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_spinner_item,
            goalList
        ).apply {
            setDropDownViewResource(
                android.R.layout.simple_spinner_dropdown_item
            )
        }

        binding.spWeeks.adapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_spinner_item,
            weekList
        ).apply {
            setDropDownViewResource(
                android.R.layout.simple_spinner_dropdown_item
            )
        }

        binding.spWeeks.setSelection(1)
    }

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
            prefs.resetCoachSetup()
            clearSetupFields()
            refreshScreen()

            showToast(
                "已清除 AI 教練設定"
            )
        }
    }

    private fun refreshScreen() {
        val setupCompleted =
            prefs.isCoachSetupCompleted()

        binding.layoutSetup.visibility =
            if (setupCompleted) {
                View.GONE
            } else {
                View.VISIBLE
            }

        binding.layoutCoach.visibility =
            if (setupCompleted) {
                View.VISIBLE
            } else {
                View.GONE
            }

        if (setupCompleted) {
            showCoachInformation()
        }
    }

    private fun initializeChat() {
        binding.btnNewChat.isEnabled = false
        binding.btnChatHistory.isEnabled = false

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val chatState = withContext(Dispatchers.IO) {
                    val userId =
                        chatDatabase.getOrCreateLocalUserId()

                    val requestedSessionId =
                        currentSessionId

                    val sessionId =
                        if (
                            requestedSessionId > 0L &&
                            chatDatabase.sessionBelongsToUser(
                                requestedSessionId,
                                userId
                            )
                        ) {
                            requestedSessionId
                        } else {
                            chatDatabase.getLatestSessionId(userId)
                                ?: chatDatabase.createSession(userId)
                        }

                    migrateSavedPlanIfNeeded(
                        sessionId = sessionId,
                        userId = userId
                    )

                    ChatScreenState(
                        userId = userId,
                        sessionId = sessionId,
                        title = chatDatabase.getSessionTitle(sessionId),
                        messages = chatDatabase.getMessages(sessionId)
                    )
                }

                localUserId = chatState.userId
                currentSessionId = chatState.sessionId
                showConversation(chatState)

                binding.btnNewChat.isEnabled = true
                binding.btnChatHistory.isEnabled = true

            } catch (exception: Exception) {
                showToast(
                    "無法讀取 AI 對話紀錄：${exception.message ?: "未知錯誤"}"
                )
            }
        }
    }

    private fun migrateSavedPlanIfNeeded(
        sessionId: Long,
        userId: Long
    ) {
        if (chatDatabase.getUserMessageCount(userId) > 0) {
            return
        }

        val savedPlan = prefs.getFirstWeekPlan()
        if (savedPlan.isBlank()) {
            return
        }

        chatDatabase.insertMessage(
            sessionId = sessionId,
            role = ChatMessage.ROLE_USER,
            content = "請幫我建立第一週健身與飲食計畫。"
        )

        chatDatabase.insertMessage(
            sessionId = sessionId,
            role = ChatMessage.ROLE_ASSISTANT,
            content = savedPlan
        )
    }

    private fun createNewConversation() {
        if (localUserId <= 0L) {
            showToast("AI 對話紀錄尚未準備完成")
            return
        }

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val sessionId = withContext(Dispatchers.IO) {
                    chatDatabase.createSession(localUserId)
                }

                currentSessionId = sessionId
                loadCurrentConversation()
                binding.etQuestion.requestFocus()

            } catch (exception: Exception) {
                showToast(
                    "無法建立新對話：${exception.message ?: "未知錯誤"}"
                )
            }
        }
    }

    private fun openChatHistory() {
        if (localUserId <= 0L) {
            showToast("AI 對話紀錄尚未準備完成")
            return
        }

        ChatHistoryDialogFragment
            .newInstance(
                userId = localUserId,
                currentSessionId = currentSessionId
            )
            .show(
                parentFragmentManager,
                ChatHistoryDialogFragment.TAG
            )
    }

    private fun loadCurrentConversation() {
        val sessionId = currentSessionId
        if (sessionId <= 0L) {
            return
        }

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val chatState = withContext(Dispatchers.IO) {
                    ChatScreenState(
                        userId = localUserId,
                        sessionId = sessionId,
                        title = chatDatabase.getSessionTitle(sessionId),
                        messages = chatDatabase.getMessages(sessionId)
                    )
                }

                if (currentSessionId == sessionId) {
                    showConversation(chatState)
                }

            } catch (exception: Exception) {
                showToast(
                    "無法載入對話：${exception.message ?: "未知錯誤"}"
                )
            }
        }
    }

    private fun showConversation(
        chatState: ChatScreenState
    ) {
        binding.txtSessionTitle.text = chatState.title
        chatAdapter.submitList(chatState.messages) {
            val lastPosition = chatState.messages.lastIndex
            if (lastPosition >= 0) {
                binding.recyclerChat.scrollToPosition(lastPosition)
            }
        }

        binding.txtEmptyChat.visibility =
            if (chatState.messages.isEmpty()) {
                View.VISIBLE
            } else {
                View.GONE
            }
    }

    private fun createCoachProfileAndPlan() {
        val gender =
            binding.spGender.selectedItem
                ?.toString()
                ?: "男"

        val age =
            binding.etAge.text
                .toString()
                .trim()
                .toIntOrNull()

        val height =
            binding.etHeight.text
                .toString()
                .trim()
                .toIntOrNull()

        val weight =
            binding.etWeight.text
                .toString()
                .trim()
                .toFloatOrNull()

        val bodyFat =
            binding.etBodyFat.text
                .toString()
                .trim()
                .toFloatOrNull()

        val fitnessGoal =
            binding.spGoal.selectedItem
                ?.toString()
                ?: "減脂"

        val targetWeight =
            binding.etTargetWeight.text
                .toString()
                .trim()
                .toFloatOrNull()

        val targetBodyFat =
            binding.etTargetBodyFat.text
                .toString()
                .trim()
                .toFloatOrNull()

        val totalWeeks =
            when (
                binding.spWeeks
                    .selectedItemPosition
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
            showToast(
                "請完整填寫所有健康資料"
            )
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

        if (weight <= 20f || weight > 300f) {
            showToast("請輸入正確的目前體重")
            return
        }

        if (
            targetWeight <= 20f ||
            targetWeight > 300f
        ) {
            showToast("請輸入正確的目標體重")
            return
        }

        if (bodyFat < 1f || bodyFat > 70f) {
            showToast("請輸入正確的目前體脂")
            return
        }

        if (
            targetBodyFat < 1f ||
            targetBodyFat > 70f
        ) {
            showToast("請輸入正確的目標體脂")
            return
        }

        if (
            fitnessGoal == "減脂" &&
            targetWeight > weight
        ) {
            showToast(
                "減脂目標體重應低於目前體重"
            )
            return
        }

        if (
            fitnessGoal == "增肌" &&
            targetWeight < weight
        ) {
            showToast(
                "增肌目標體重應高於目前體重"
            )
            return
        }

        prefs.saveCoachProfile(
            gender = gender,
            age = age,
            height = height,
            weight = weight,
            bodyFat = bodyFat,
            fitnessGoal = fitnessGoal,
            targetWeight = targetWeight,
            targetBodyFat = targetBodyFat,
            totalWeeks = totalWeeks
        )

        generateFirstWeekPlan()
    }

    private fun generateFirstWeekPlan() {
        setLoading(true)

        binding.layoutSetup.visibility =
            View.GONE

        binding.layoutCoach.visibility =
            View.VISIBLE

        showCoachInformation()

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val planRequest =
                    "請幫我建立第一週詳細健身與飲食計畫。"

                val chatRequest = withContext(Dispatchers.IO) {
                    val userId =
                        if (localUserId > 0L) {
                            localUserId
                        } else {
                            chatDatabase.getOrCreateLocalUserId()
                        }

                    val sessionId =
                        if (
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

                    val messageId = chatDatabase.insertMessage(
                        sessionId = sessionId,
                        role = ChatMessage.ROLE_USER,
                        content = planRequest
                    )

                    ChatRequestState(
                        userId = userId,
                        sessionId = sessionId,
                        previousMessages =
                            chatDatabase.getMessagesBefore(
                                sessionId = sessionId,
                                beforeMessageId = messageId,
                                limit = CHAT_CONTEXT_LIMIT
                            )
                    )
                }

                localUserId = chatRequest.userId
                currentSessionId = chatRequest.sessionId
                loadCurrentConversation()

                val workoutContext =
                    loadWorkoutContextForCoach()

                val foodContext =
                    loadFoodContextForCoach()

                val prompt = buildCoachPrompt(
                    userMessage =
                        """
請根據我的健康資料、飲食紀錄與實際運動紀錄，產生第 1 週詳細健身與飲食計畫。

內容必須包含：
1. 第一週階段目標。
2. 每日建議熱量。
3. 每日蛋白質、碳水化合物與脂肪建議。
4. 七天運動安排。
5. 必須考慮最近訓練過的部位與休息時間。
6. 每日飲食原則。
7. 睡眠與休息建議。
8. 執行注意事項。
                        """.trimIndent(),
                    workoutContext = workoutContext,
                    foodContext = foodContext,
                    conversationContext =
                        formatConversationContext(
                            chatRequest.previousMessages
                        )
                )

                val answer =
                    generateContentWithRetry(
                        prompt
                    )

                prefs.saveFirstWeekPlan(
                    answer
                )

                withContext(Dispatchers.IO) {
                    chatDatabase.insertMessage(
                        sessionId = chatRequest.sessionId,
                        role = ChatMessage.ROLE_ASSISTANT,
                        content = answer
                    )
                }

                loadCurrentConversation()

            } catch (exception: Exception) {
                showToast(
                    "健康資料已儲存，但計畫產生失敗：" +
                            (exception.message ?: "未知錯誤")
                )

            } finally {
                setLoading(false)
            }
        }
    }

    private fun askCoach() {
        val question =
            binding.etQuestion.text
                .toString()
                .trim()

        if (question.isBlank()) {
            showToast(
                "請先輸入問題"
            )
            return
        }

        setLoading(true)

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val chatRequest = withContext(Dispatchers.IO) {
                    val userId =
                        if (localUserId > 0L) {
                            localUserId
                        } else {
                            chatDatabase.getOrCreateLocalUserId()
                        }

                    val sessionId =
                        if (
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

                    val messageId = chatDatabase.insertMessage(
                        sessionId = sessionId,
                        role = ChatMessage.ROLE_USER,
                        content = question
                    )

                    ChatRequestState(
                        userId = userId,
                        sessionId = sessionId,
                        previousMessages =
                            chatDatabase.getMessagesBefore(
                                sessionId = sessionId,
                                beforeMessageId = messageId,
                                limit = CHAT_CONTEXT_LIMIT
                            )
                    )
                }

                localUserId = chatRequest.userId
                currentSessionId = chatRequest.sessionId
                binding.etQuestion.text?.clear()
                loadCurrentConversation()

                val workoutContext =
                    loadWorkoutContextForCoach()

                val foodContext =
                    loadFoodContextForCoach()

                val prompt = buildCoachPrompt(
                    userMessage =
                        """
目前是第 ${prefs.getCurrentWeek()} 週。

使用者輸入：
$question

請根據：
- 今天與全部歷史飲食紀錄
- 今日總攝取熱量
- 使用者健身目標
- Health Connect 今日資料
- 本地運動紀錄最近 7 天、30 天及全部期間摘要
- 每一筆實際記錄的運動名稱、日期、部位、組數、次數、重量、距離與已知熱量

提供個人化回答。

如果是飲食問題：
1. 評估今天目前的飲食。
2. 判斷剩餘熱量空間。
3. 提供下一餐具體建議。

如果是運動或健身問題：
1. 先說明你從紀錄中看見使用者最近做過哪些運動。
2. 考慮最近訓練部位、訓練量與休息時間。
3. 使用容易理解的方式說明。
4. 提供安全且可以執行的建議。
                        """.trimIndent(),
                    workoutContext = workoutContext,
                    foodContext = foodContext,
                    conversationContext =
                        formatConversationContext(
                            chatRequest.previousMessages
                        )
                )

                val answer =
                    generateContentWithRetry(
                        prompt
                    )

                withContext(Dispatchers.IO) {
                    chatDatabase.insertMessage(
                        sessionId = chatRequest.sessionId,
                        role = ChatMessage.ROLE_ASSISTANT,
                        content = answer
                    )
                }

                loadCurrentConversation()

                val xpAmount =
                    if (
                        question.contains("吃") ||
                        question.contains("喝") ||
                        question.contains("跑") ||
                        question.contains("走") ||
                        question.contains("運動") ||
                        question.contains("訓練")
                    ) {
                        15
                    } else {
                        10
                    }

                prefs.addCoachXp(
                    xpAmount
                )

                showCoachInformation()

            } catch (exception: Exception) {
                showToast(
                    "AI 教練連線失敗：${exception.message ?: "未知錯誤"}"
                )

            } finally {
                setLoading(false)
            }
        }
    }

    private suspend fun generateContentWithRetry(
        prompt: String,
        maxAttempts: Int = 3
    ): String {
        var lastException: Exception? = null

        repeat(maxAttempts) { attempt ->
            try {
                val response =
                    model.generateContent(
                        prompt
                    )

                val answer =
                    response.text

                if (answer.isNullOrBlank()) {
                    throw IllegalStateException(
                        "AI 教練沒有回傳內容"
                    )
                }

                return answer

            } catch (exception: Exception) {
                lastException =
                    exception

                val message =
                    exception.message
                        .orEmpty()
                        .lowercase()

                val retryable =
                    message.contains("high demand") ||
                            message.contains("temporarily") ||
                            message.contains("unavailable") ||
                            message.contains("resource exhausted") ||
                            message.contains("too many requests") ||
                            message.contains("429") ||
                            message.contains("503")

                if (
                    !retryable ||
                    attempt == maxAttempts - 1
                ) {
                    throw exception
                }

                delay(
                    (attempt + 1) * 2000L
                )
            }
        }

        throw lastException
            ?: IllegalStateException(
                "Gemini 呼叫失敗"
            )
    }

    /*
     * 在背景執行緒讀取運動資料庫，
     * 並轉換成可以交給 Gemini 的文字摘要。
     */
    private suspend fun loadWorkoutContextForCoach(): String =
        withContext(Dispatchers.IO) {
            try {
                val records =
                    workoutDatabase.getAll()

                buildWorkoutContext(
                    records
                )

            } catch (exception: Exception) {
                """
本地運動紀錄讀取失敗。
目前不能確認使用者最近做過哪些運動。
禁止自行猜測或產生不存在的運動、組數、次數、重量、距離及熱量。
                """.trimIndent()
            }
        }

    /*
     * 讀取全部飲食歷史，不限紀錄日期。
     */
    private suspend fun loadFoodContextForCoach(): String =
        withContext(Dispatchers.IO) {
            try {
                buildFoodContext(
                    prefs.getHistory()
                )
            } catch (exception: Exception) {
                "飲食歷史讀取失敗，禁止自行猜測不存在的飲食紀錄。"
            }
        }

    private fun buildFoodContext(
        records: List<com.example.ai_foodcoach.data.HistoryRecord>
    ): String {
        val sortedRecords =
            records.sortedByDescending {
                it.timestamp
            }

        if (sortedRecords.isEmpty()) {
            return "目前 App 內沒有任何可供分析的飲食歷史紀錄。"
        }

        val totalKcal =
            sortedRecords.sumOf {
                it.kcal
            }

        val recordedDays =
            sortedRecords
                .map {
                    DATE_KEY_FORMAT.format(
                        Date(it.timestamp)
                    )
                }
                .distinct()
                .size

        val earliestRecord =
            sortedRecords.last()

        val latestRecord =
            sortedRecords.first()

        return buildString {
            appendLine("以下內容來自 AI FoodCoach 實際儲存的全部飲食紀錄。")
            appendLine("紀錄範圍不限日期，禁止自行補上沒有出現的食物。")
            appendLine()
            appendLine("【全部飲食紀錄摘要】")
            appendLine("- 總紀錄：${sortedRecords.size} 筆")
            appendLine("- 有紀錄的日期：$recordedDays 天")
            appendLine("- 已紀錄熱量合計：$totalKcal kcal")
            appendLine("- 最早紀錄：${formatDateTime(earliestRecord.timestamp)}")
            appendLine("- 最新紀錄：${formatDateTime(latestRecord.timestamp)}")
            appendLine()
            appendLine("【全部逐筆飲食紀錄】")

            sortedRecords.forEach { record ->
                val foodName =
                    record.foodName.ifBlank {
                        "未命名餐點"
                    }

                append("- ${formatDateTime(record.timestamp)}")
                append("｜餐點：$foodName")
                append("｜熱量：${record.kcal} kcal")

                if (record.advice.isNotBlank()) {
                    append(
                        "｜當時建議：" +
                                record.advice
                                    .replace("\n", " ")
                                    .take(MAX_FOOD_ADVICE_CHARS)
                    )
                }

                appendLine()
            }
        }.trimEnd()
    }

    /*
     * 產生最近 7 天、30 天與全部期間運動摘要。
     */
    private fun buildWorkoutContext(
        allRecords: List<WorkoutRecord>
    ): String {
        val now =
            System.currentTimeMillis()

        val sortedRecords =
            allRecords
                .filter {
                    it.startTimeMillis <= now
                }
                .sortedByDescending {
                    it.startTimeMillis
                }

        if (sortedRecords.isEmpty()) {
            return """
目前本地運動資料庫沒有任何運動紀錄。
這代表沒有可供分析的實際運動資料，不代表使用者完全沒有運動。
禁止自行猜測運動名稱、部位、組數、次數、重量、距離或運動熱量。
            """.trimIndent()
        }

        val sevenDayStart =
            getPeriodStart(
                days = 7
            )

        val thirtyDayStart =
            getPeriodStart(
                days = 30
            )

        val last7Days =
            sortedRecords.filter {
                it.startTimeMillis >= sevenDayStart
            }

        val last30Days =
            sortedRecords.filter {
                it.startTimeMillis >= thirtyDayStart
            }

        val latestRecord =
            last30Days.firstOrNull()
                ?: sortedRecords.first()

        val daysSinceLatest =
            calculateDaysSince(
                latestRecord.startTimeMillis
            )

        val recentStreak =
            calculateRecentTrainingStreak(
                last30Days
            )

        return buildString {
            appendLine("以下內容來自 AI FoodCoach 本地運動資料庫的實際紀錄。")
            appendLine("沒有填寫的欄位會顯示為無資料，不得推估。")
            appendLine()

            appendLine("【最近一次運動】")
            appendLine(
                "日期：${formatDateTime(latestRecord.startTimeMillis)}"
            )
            appendLine(
                "運動：${latestRecord.name}"
            )
            appendLine(
                "距今天：$daysSinceLatest 天"
            )
            appendLine(
                "最近一次連續訓練天數：$recentStreak 天"
            )
            appendLine()

            appendLine(
                buildPeriodSummary(
                    title = "最近 7 天",
                    records = last7Days
                )
            )
            appendLine()

            appendLine(
                buildPeriodSummary(
                    title = "最近 30 天",
                    records = last30Days
                )
            )
            appendLine()

            appendLine(
                buildPeriodSummary(
                    title = "全部期間",
                    records = sortedRecords
                )
            )
            appendLine()

            appendLine("【全部逐筆運動紀錄】")

            sortedRecords.forEach { record ->
                appendLine(
                    buildRecordLine(
                        record
                    )
                )
            }
        }.trimEnd()
    }

    private fun buildPeriodSummary(
        title: String,
        records: List<WorkoutRecord>
    ): String {
        if (records.isEmpty()) {
            return """
【$title】
- 運動紀錄：0 筆
- 沒有可供分析的運動名稱、部位、組數、次數、重量、距離或熱量資料。
            """.trimIndent()
        }

        val activeDays =
            records
                .map {
                    DATE_KEY_FORMAT.format(
                        Date(it.startTimeMillis)
                    )
                }
                .distinct()
                .size

        val totalMinutes =
            records.sumOf {
                it.durationMinutes
            }

        val knownCalories =
            records.mapNotNull {
                it.caloriesKcal
            }

        val knownSets =
            records.mapNotNull {
                it.sets
            }

        val knownReps =
            records.mapNotNull {
                it.reps
            }

        val knownWeights =
            records.mapNotNull {
                it.weightKg
            }

        val knownDistances =
            records.mapNotNull {
                it.distanceKm
            }

        val trainingVolumes =
            records.mapNotNull { record ->
                val weight =
                    record.weightKg

                val sets =
                    record.sets

                val reps =
                    record.reps

                if (
                    weight != null &&
                    sets != null &&
                    reps != null
                ) {
                    weight * sets * reps
                } else {
                    null
                }
            }

        val nameDistribution =
            formatDistribution(
                records.map {
                    it.name
                }
            )

        val bodyPartDistribution =
            formatDistribution(
                records.map {
                    it.bodyPart
                }
            )

        val categoryDistribution =
            formatDistribution(
                records.map {
                    it.category
                }
            )

        val sourceDistribution =
            formatDistribution(
                records.map {
                    it.source
                }
            )

        return buildString {
            appendLine("【$title】")
            appendLine("- 運動紀錄：${records.size} 筆")
            appendLine("- 有運動的日期：$activeDays 天")
            appendLine("- 總運動時間：${formatMinutes(totalMinutes)}")
            appendLine("- 運動名稱分布：$nameDistribution")
            appendLine("- 運動類別分布：$categoryDistribution")
            appendLine("- 訓練部位分布：$bodyPartDistribution")
            appendLine("- 資料來源：$sourceDistribution")

            appendLine(
                "- 已知運動熱量：" +
                        formatKnownSum(
                            values = knownCalories,
                            totalRecords = records.size,
                            unit = "kcal"
                        )
            )

            appendLine(
                "- 已知組數合計：" +
                        formatKnownIntSum(
                            values = knownSets,
                            totalRecords = records.size,
                            unit = "組"
                        )
            )

            appendLine(
                "- 已知次數合計：" +
                        formatKnownIntSum(
                            values = knownReps,
                            totalRecords = records.size,
                            unit = "次"
                        )
            )

            appendLine(
                "- 重量紀錄：" +
                        formatWeightRange(
                            values = knownWeights,
                            totalRecords = records.size
                        )
            )

            appendLine(
                "- 已知距離合計：" +
                        formatKnownSum(
                            values = knownDistances,
                            totalRecords = records.size,
                            unit = "km"
                        )
            )

            append(
                "- 已知訓練量（重量×組數×次數）：" +
                        formatKnownSum(
                            values = trainingVolumes,
                            totalRecords = records.size,
                            unit = "kg"
                        )
            )
        }
    }

    private fun buildRecordLine(
        record: WorkoutRecord
    ): String {
        val details =
            mutableListOf<String>()

        details.add(
            formatDateTime(
                record.startTimeMillis
            )
        )

        details.add(
            record.name.ifBlank {
                "未命名運動"
            }
        )

        if (record.category.isNotBlank()) {
            details.add(
                "類別：${record.category}"
            )
        }

        if (record.bodyPart.isNotBlank()) {
            details.add(
                "部位：${record.bodyPart}"
            )
        }

        details.add(
            "時間：${record.durationMinutes} 分鐘"
        )

        record.sets?.let {
            details.add(
                "組數：$it 組"
            )
        }

        record.reps?.let {
            details.add(
                "次數：$it 次"
            )
        }

        record.weightKg?.let {
            details.add(
                "重量：${formatDecimal(it)} kg"
            )
        }

        record.distanceKm?.let {
            details.add(
                "距離：${formatDecimal(it)} km"
            )
        }

        record.caloriesKcal?.let {
            details.add(
                "熱量：${formatDecimal(it)} kcal"
            )
        }

        if (record.source.isNotBlank()) {
            details.add(
                "來源：${record.source}"
            )
        }

        return "- " + details.joinToString(
            separator = "｜"
        )
    }

    private fun formatDistribution(
        values: List<String>
    ): String {
        val distribution =
            values
                .map {
                    it.trim()
                }
                .filter {
                    it.isNotBlank()
                }
                .groupingBy {
                    it
                }
                .eachCount()
                .entries
                .sortedWith(
                    compareByDescending<Map.Entry<String, Int>> {
                        it.value
                    }.thenBy {
                        it.key
                    }
                )

        return if (distribution.isEmpty()) {
            "無資料"
        } else {
            distribution.joinToString(
                separator = "、"
            ) {
                "${it.key} ${it.value} 次"
            }
        }
    }

    private fun formatKnownSum(
        values: List<Double>,
        totalRecords: Int,
        unit: String
    ): String {
        return if (values.isEmpty()) {
            "無資料（0/$totalRecords 筆有填寫）"
        } else {
            "${formatDecimal(values.sum())} $unit" +
                    "（${values.size}/$totalRecords 筆有填寫）"
        }
    }

    private fun formatKnownIntSum(
        values: List<Int>,
        totalRecords: Int,
        unit: String
    ): String {
        return if (values.isEmpty()) {
            "無資料（0/$totalRecords 筆有填寫）"
        } else {
            "${values.sum()} $unit" +
                    "（${values.size}/$totalRecords 筆有填寫）"
        }
    }

    private fun formatWeightRange(
        values: List<Double>,
        totalRecords: Int
    ): String {
        return if (values.isEmpty()) {
            "無資料（0/$totalRecords 筆有填寫）"
        } else {
            val minimum =
                values.minOrNull()
                    ?: 0.0

            val maximum =
                values.maxOrNull()
                    ?: 0.0

            val range =
                if (minimum == maximum) {
                    "${formatDecimal(minimum)} kg"
                } else {
                    "${formatDecimal(minimum)}～${formatDecimal(maximum)} kg"
                }

            "$range（${values.size}/$totalRecords 筆有填寫）"
        }
    }

    private fun formatMinutes(
        totalMinutes: Int
    ): String {
        return if (totalMinutes >= 60) {
            val hours =
                totalMinutes / 60

            val minutes =
                totalMinutes % 60

            "${hours}小時 ${minutes}分"
        } else {
            "$totalMinutes 分鐘"
        }
    }

    private fun getPeriodStart(
        days: Int
    ): Long {
        return Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(
                Calendar.DAY_OF_MONTH,
                -(days - 1)
            )
        }.timeInMillis
    }

    private fun calculateDaysSince(
        timeMillis: Long
    ): Int {
        val todayStart =
            startOfDay(
                System.currentTimeMillis()
            )

        val recordDayStart =
            startOfDay(
                timeMillis
            )

        return (
                (todayStart - recordDayStart) /
                        DAY_MILLIS
                )
            .coerceAtLeast(0L)
            .toInt()
    }

    private fun calculateRecentTrainingStreak(
        records: List<WorkoutRecord>
    ): Int {
        val trainingDays =
            records
                .map {
                    startOfDay(
                        it.startTimeMillis
                    )
                }
                .distinct()
                .sortedDescending()

        if (trainingDays.isEmpty()) {
            return 0
        }

        var streak = 1

        for (index in 1 until trainingDays.size) {
            val difference =
                trainingDays[index - 1] -
                        trainingDays[index]

            if (difference == DAY_MILLIS) {
                streak += 1
            } else {
                break
            }
        }

        return streak
    }

    private fun startOfDay(
        timeMillis: Long
    ): Long {
        return Calendar.getInstance().apply {
            this.timeInMillis =
                timeMillis

            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun formatDateTime(
        timeMillis: Long
    ): String {
        return DATE_TIME_FORMAT.format(
            Date(timeMillis)
        )
    }

    private fun formatDecimal(
        value: Double
    ): String {
        return if (value % 1.0 == 0.0) {
            value.toInt().toString()
        } else {
            String.format(
                Locale.TAIWAN,
                "%.1f",
                value
            )
        }
    }

    private fun buildCoachPrompt(
        userMessage: String,
        workoutContext: String,
        foodContext: String,
        conversationContext: String = "尚無先前對話"
    ): String =
        """
你是一個整合數據分析能力的專業健身與營養教練。

【客戶資料】
- 性別：${prefs.getUserGender()}
- 年齡：${prefs.getUserAge()} 歲
- 身高：${prefs.getUserHeight()} 公分
- 目前體重：${prefs.getCurrentWeightCard()} 公斤
- 目前體脂：${prefs.getBodyFat()}%
- 主要方向：${prefs.getFitnessGoal()}
- 最終目標體重：${prefs.getTargetWeightValue()} 公斤
- 最終目標體脂：${prefs.getTargetBodyFat()}%
- 計畫總時程：${prefs.getTotalWeeks()} 週
- 目前週數：第 ${prefs.getCurrentWeek()} 週
- 本週目標體重：${formatWeight(prefs.getWeeklyTargetWeight())} 公斤
- 基礎代謝率：${prefs.getBmr()} 大卡
- 每日總消耗熱量參考：${prefs.getTdee()} 大卡
- 今日已攝取熱量：${prefs.getTodayTotalKcal()} 大卡
- 今日步數：${prefs.getSteps()} 步
- Health Connect 今日運動時間：${prefs.getExerciseMinutes()} 分鐘
- Health Connect 今日運動消耗：${prefs.getExerciseKcal()} 大卡
- 經驗值：${prefs.getCoachXp()} XP
- 等級：LV.${prefs.getCoachLevel()}

【今天的飲食摘要】
${prefs.getTodayFoodSummary()}

【全部飲食歷史】
$foodContext

【本地運動紀錄】
$workoutContext

【目前這場對話的先前內容】
$conversationContext

【對話紀錄使用規則】
1. 對話紀錄只用來延續上下文，不可把使用者先前的猜測當成已確認的健康事實。
2. 如果較新的飲食、運動或健康資料與舊對話衝突，以較新的實際資料為準。
3. 不要重複詢問對話紀錄中已經明確回答過的資料。

【運動資料使用規則】
1. 本地紀錄中的運動名稱、類別、部位、分鐘、組數、次數、重量、距離、熱量及來源，只有明確列出的內容才是已知資料。
2. 欄位沒有出現或標示「無資料」時，禁止自行補值、推估或捏造。
3. 手動紀錄與 Health Connect 紀錄都可能存在；回答時可說明資料來源。
4. Health Connect 今日摘要可能與已同步到本地資料庫的 Health Connect 運動紀錄重複，禁止將兩者直接相加。
5. 如果本地資料庫沒有紀錄，只能說目前沒有可供分析的紀錄，不能說使用者一定沒有運動。
6. 根據訓練部位、運動日期與休息間隔提出建議，但不得假設沒有記錄的肌群已經訓練過。
7. 運動熱量只有在紀錄有 caloriesKcal 時才算已知；缺失熱量不能當成 0 kcal，也不能自行估算後說成實際值。
8. 如需提供估算，必須明確標示為「估算」，並說明估算依據。

【飲食資料使用規則】
1. 可以使用全部日期的飲食紀錄，不限於今天、最近 7 天或最近 30 天。
2. 使用者詢問特定日期或期間時，必須以每筆紀錄上的日期篩選後回答。
3. 只能使用實際列出的餐點名稱、熱量與建議，不得猜測沒有紀錄的份量或營養素。
4. App 沒有某日紀錄時，只能說當日沒有可供分析的紀錄，不能說使用者當日沒有吃東西。

【回答規則】
1. 一律使用繁體中文。
2. 使用清楚的條列式排版。
3. 禁止使用 HTML。
4. 提供具體、容易執行的建議。
5. 不提供極端節食或危險運動方式。
6. 不進行疾病診斷。
7. 資料不足時，必須直接說明缺少哪些資料。
8. 若涉及胸痛、呼吸困難、昏厥或嚴重疼痛，提醒停止運動並就醫。

【本次任務】
$userMessage
        """.trimIndent()

    private fun formatConversationContext(
        messages: List<ChatMessage>
    ): String {
        if (messages.isEmpty()) {
            return "尚無先前對話"
        }

        return messages.joinToString(
            separator = "\n\n"
        ) { message ->
            val speaker =
                if (message.role == ChatMessage.ROLE_USER) {
                    "使用者"
                } else {
                    "AI 教練"
                }

            "$speaker：${message.content.take(MAX_CONTEXT_MESSAGE_CHARS)}"
        }
    }

    private fun showCoachInformation() {
        binding.txtCoachStatus.text =
            """
第 ${prefs.getCurrentWeek()}／${prefs.getTotalWeeks()} 週 · ${prefs.getFitnessGoal()} · LV.${prefs.getCoachLevel()}
本週目標 ${formatWeight(prefs.getWeeklyTargetWeight())} kg · 每日參考 ${prefs.getTdee()} kcal
今日已攝取 ${prefs.getTodayTotalKcal()} kcal · ${prefs.getCoachXp()} XP
            """.trimIndent()
    }

    private fun formatWeight(
        weight: Float
    ): String =
        String.format(
            Locale.TAIWAN,
            "%.2f",
            weight
        )

    private fun clearSetupFields() {
        binding.etAge.text?.clear()
        binding.etHeight.text?.clear()
        binding.etWeight.text?.clear()
        binding.etBodyFat.text?.clear()
        binding.etTargetWeight.text?.clear()
        binding.etTargetBodyFat.text?.clear()

        binding.spGender.setSelection(0)
        binding.spGoal.setSelection(0)
        binding.spWeeks.setSelection(1)

        binding.etQuestion.text?.clear()
    }

    private fun setLoading(
        loading: Boolean
    ) {
        binding.progressLoading.visibility =
            if (loading) {
                View.VISIBLE
            } else {
                View.GONE
            }

        binding.btnCreatePlan.isEnabled =
            !loading

        binding.btnAskCoach.isEnabled =
            !loading

        binding.btnNewChat.isEnabled =
            !loading && localUserId > 0L

        binding.btnChatHistory.isEnabled =
            !loading && localUserId > 0L

        binding.btnResetCoach.isEnabled =
            !loading

        binding.etQuestion.isEnabled =
            !loading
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
            Toast.LENGTH_SHORT
        ).show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    override fun onDestroy() {
        if (::chatDatabase.isInitialized) {
            chatDatabase.close()
        }
        super.onDestroy()
    }

    override fun onSaveInstanceState(
        outState: Bundle
    ) {
        outState.putLong(
            KEY_CURRENT_SESSION_ID,
            currentSessionId
        )
        super.onSaveInstanceState(outState)
    }

    private data class ChatScreenState(
        val userId: Long,
        val sessionId: Long,
        val title: String,
        val messages: List<ChatMessage>
    )

    private data class ChatRequestState(
        val userId: Long,
        val sessionId: Long,
        val previousMessages: List<ChatMessage>
    )

    companion object {
        private const val DAY_MILLIS =
            24L * 60L * 60L * 1000L

        private const val MAX_FOOD_ADVICE_CHARS =
            300

        private const val CHAT_CONTEXT_LIMIT =
            20

        private const val MAX_CONTEXT_MESSAGE_CHARS =
            2000

        private const val KEY_CURRENT_SESSION_ID =
            "current_ai_chat_session_id"

        private val DATE_KEY_FORMAT =
            SimpleDateFormat(
                "yyyyMMdd",
                Locale.TAIWAN
            )

        private val DATE_TIME_FORMAT =
            SimpleDateFormat(
                "yyyy/MM/dd HH:mm",
                Locale.TAIWAN
            )
    }
}