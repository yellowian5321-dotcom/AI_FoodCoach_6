package com.example.ai_foodcoach.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import androidx.fragment.app.DialogFragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.ai_foodcoach.data.ChatSession
import com.example.ai_foodcoach.database.ChatDatabaseHelper
import com.example.ai_foodcoach.databinding.DialogChatHistoryBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ChatHistoryDialogFragment :
    DialogFragment() {

    private var _binding:
            DialogChatHistoryBinding? = null

    private val binding:
            DialogChatHistoryBinding
        get() = _binding!!

    private lateinit var chatDatabase:
            ChatDatabaseHelper

    private lateinit var sessionAdapter:
            ChatSessionAdapter

    private var userId: Long =
        -1L

    private var currentSessionId: Long =
        -1L

    override fun onCreate(
        savedInstanceState: Bundle?
    ) {
        super.onCreate(savedInstanceState)

        userId =
            requireArguments()
                .getLong(
                    ARG_USER_ID,
                    -1L
                )

        currentSessionId =
            requireArguments()
                .getLong(
                    ARG_CURRENT_SESSION_ID,
                    -1L
                )
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {

        _binding =
            DialogChatHistoryBinding.inflate(
                inflater,
                container,
                false
            )

        chatDatabase =
            ChatDatabaseHelper(
                requireContext()
                    .applicationContext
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

        sessionAdapter =
            ChatSessionAdapter(
                onSessionClick =
                    ::selectSession,

                onDeleteClick =
                    ::confirmDeleteSession
            )

        binding.recyclerChatSessions.apply {
            layoutManager =
                LinearLayoutManager(
                    requireContext()
                )

            adapter =
                sessionAdapter
        }

        binding.btnCloseHistory
            .setOnClickListener {
                dismiss()
            }

        binding.btnCreateSession
            .setOnClickListener {
                createSession()
            }

        loadSessions()
    }

    override fun onStart() {
        super.onStart()

        dialog?.window?.setLayout(
            WindowManager.LayoutParams.MATCH_PARENT,
            (
                    resources.displayMetrics
                        .heightPixels * 0.85f
                    ).toInt()
        )
    }

    private fun loadSessions() {
        viewLifecycleOwner
            .lifecycleScope
            .launch {

                val sessions =
                    withContext(
                        Dispatchers.IO
                    ) {
                        chatDatabase
                            .getSessions(userId)
                    }

                sessionAdapter
                    .submitList(sessions)

                binding.txtEmptyHistory
                    .visibility =
                    if (sessions.isEmpty()) {
                        View.VISIBLE
                    } else {
                        View.GONE
                    }
            }
    }

    private fun createSession() {
        viewLifecycleOwner
            .lifecycleScope
            .launch {

                val sessionId =
                    withContext(
                        Dispatchers.IO
                    ) {
                        chatDatabase
                            .createSession(userId)
                    }

                sendSelectedSession(
                    sessionId
                )

                dismiss()
            }
    }

    private fun selectSession(
        session: ChatSession
    ) {
        sendSelectedSession(
            session.sessionId
        )

        dismiss()
    }

    private fun confirmDeleteSession(
        session: ChatSession
    ) {
        MaterialAlertDialogBuilder(
            requireContext()
        )
            .setTitle(
                "刪除對話"
            )
            .setMessage(
                "確定要刪除「${session.title}」和裡面的完整訊息嗎？"
            )
            .setNegativeButton(
                "取消",
                null
            )
            .setPositiveButton(
                "刪除"
            ) { _, _ ->

                deleteSession(
                    session
                )
            }
            .show()
    }

    private fun deleteSession(
        session: ChatSession
    ) {
        viewLifecycleOwner
            .lifecycleScope
            .launch {

                val replacementSessionId =
                    withContext(
                        Dispatchers.IO
                    ) {
                        chatDatabase
                            .deleteSession(
                                sessionId =
                                    session.sessionId,

                                userId =
                                    userId
                            )

                        if (
                            session.sessionId ==
                            currentSessionId
                        ) {
                            chatDatabase
                                .getLatestSessionId(
                                    userId
                                )
                                ?: chatDatabase
                                    .createSession(
                                        userId
                                    )
                        } else {
                            -1L
                        }
                    }

                if (
                    replacementSessionId > 0L
                ) {
                    currentSessionId =
                        replacementSessionId

                    sendSelectedSession(
                        replacementSessionId
                    )
                }

                loadSessions()
            }
    }

    private fun sendSelectedSession(
        sessionId: Long
    ) {
        parentFragmentManager
            .setFragmentResult(
                RESULT_KEY,
                Bundle().apply {
                    putLong(
                        RESULT_SESSION_ID,
                        sessionId
                    )
                }
            )
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    override fun onDestroy() {
        if (
            ::chatDatabase.isInitialized
        ) {
            chatDatabase.close()
        }

        super.onDestroy()
    }

    companion object {
        const val TAG =
            "ChatHistoryDialog"

        const val RESULT_KEY =
            "ai_chat_session_result"

        const val RESULT_SESSION_ID =
            "selected_ai_chat_session_id"

        private const val ARG_USER_ID =
            "chat_user_id"

        private const val ARG_CURRENT_SESSION_ID =
            "current_chat_session_id"

        fun newInstance(
            userId: Long,
            currentSessionId: Long
        ): ChatHistoryDialogFragment {

            return ChatHistoryDialogFragment()
                .apply {
                    arguments =
                        Bundle().apply {
                            putLong(
                                ARG_USER_ID,
                                userId
                            )

                            putLong(
                                ARG_CURRENT_SESSION_ID,
                                currentSessionId
                            )
                        }
                }
        }
    }
}
