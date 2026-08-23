package com.example.ai_foodcoach.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.ai_foodcoach.R
import com.example.ai_foodcoach.data.ChatSession
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ChatSessionAdapter(
    private val onSessionClick: (ChatSession) -> Unit,
    private val onDeleteClick: (ChatSession) -> Unit
) : ListAdapter<
        ChatSession,
        ChatSessionAdapter.ChatSessionViewHolder
        >(DIFF_CALLBACK) {

    override fun onCreateViewHolder(
        parent: ViewGroup,
        viewType: Int
    ): ChatSessionViewHolder {

        val view =
            LayoutInflater
                .from(parent.context)
                .inflate(
                    R.layout.item_chat_session,
                    parent,
                    false
                )

        return ChatSessionViewHolder(
            itemView = view,
            onSessionClick = onSessionClick,
            onDeleteClick = onDeleteClick
        )
    }

    override fun onBindViewHolder(
        holder: ChatSessionViewHolder,
        position: Int
    ) {
        holder.bind(
            getItem(position)
        )
    }

    class ChatSessionViewHolder(
        itemView: View,
        private val onSessionClick: (ChatSession) -> Unit,
        private val onDeleteClick: (ChatSession) -> Unit
    ) : RecyclerView.ViewHolder(itemView) {

        private val titleText: TextView =
            itemView.findViewById(
                R.id.txtSessionItemTitle
            )

        private val previewText: TextView =
            itemView.findViewById(
                R.id.txtSessionPreview
            )

        private val metadataText: TextView =
            itemView.findViewById(
                R.id.txtSessionMetadata
            )

        private val deleteButton: ImageButton =
            itemView.findViewById(
                R.id.btnDeleteSession
            )

        private var boundSession: ChatSession? = null

        init {
            itemView.setOnClickListener {
                boundSession?.let(
                    onSessionClick
                )
            }

            deleteButton.setOnClickListener {
                boundSession?.let(
                    onDeleteClick
                )
            }
        }

        fun bind(
            session: ChatSession
        ) {
            boundSession = session

            titleText.text =
                session.title

            previewText.text =
                session.lastMessage.ifBlank {
                    "尚未開始對話"
                }

            val timeMillis =
                if (
                    session.updatedAt <
                    100_000_000_000L
                ) {
                    session.updatedAt * 1000L
                } else {
                    session.updatedAt
                }

            metadataText.text =
                "${session.messageCount} 則訊息 · " +
                        TIME_FORMAT.format(
                            Date(timeMillis)
                        )
        }
    }

    companion object {
        private val TIME_FORMAT =
            SimpleDateFormat(
                "yyyy/MM/dd HH:mm",
                Locale.TAIWAN
            )

        private val DIFF_CALLBACK =
            object :
                DiffUtil.ItemCallback<ChatSession>() {

                override fun areItemsTheSame(
                    oldItem: ChatSession,
                    newItem: ChatSession
                ): Boolean {
                    return oldItem.sessionId ==
                            newItem.sessionId
                }

                override fun areContentsTheSame(
                    oldItem: ChatSession,
                    newItem: ChatSession
                ): Boolean {
                    return oldItem == newItem
                }
            }
    }
}