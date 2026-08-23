package com.example.ai_foodcoach.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.ai_foodcoach.R
import com.example.ai_foodcoach.data.ChatMessage
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ChatMessageAdapter :
    ListAdapter<
            ChatMessage,
            ChatMessageAdapter.ChatMessageViewHolder
            >(DIFF_CALLBACK) {

    override fun getItemViewType(
        position: Int
    ): Int {

        return if (
            getItem(position).role ==
            ChatMessage.ROLE_USER
        ) {
            VIEW_TYPE_USER
        } else {
            VIEW_TYPE_ASSISTANT
        }
    }

    override fun onCreateViewHolder(
        parent: ViewGroup,
        viewType: Int
    ): ChatMessageViewHolder {

        val layoutId =
            if (viewType == VIEW_TYPE_USER) {
                R.layout.item_chat_user
            } else {
                R.layout.item_chat_assistant
            }

        val view =
            LayoutInflater
                .from(parent.context)
                .inflate(
                    layoutId,
                    parent,
                    false
                )

        return ChatMessageViewHolder(view)
    }

    override fun onBindViewHolder(
        holder: ChatMessageViewHolder,
        position: Int
    ) {
        holder.bind(
            getItem(position)
        )
    }

    class ChatMessageViewHolder(
        itemView: View
    ) : RecyclerView.ViewHolder(itemView) {

        private val messageText: TextView =
            itemView.findViewById(
                R.id.txtMessage
            )

        private val timeText: TextView =
            itemView.findViewById(
                R.id.txtMessageTime
            )

        fun bind(
            message: ChatMessage
        ) {
            messageText.text =
                message.content

            timeText.text =
                TIME_FORMAT.format(
                    Date(
                        normalizeTimestamp(
                            message.createdAt
                        )
                    )
                )
        }

        private fun normalizeTimestamp(
            value: Long
        ): Long {

            return if (
                value < 100_000_000_000L
            ) {
                value * 1000L
            } else {
                value
            }
        }
    }

    companion object {
        private const val VIEW_TYPE_USER =
            1

        private const val VIEW_TYPE_ASSISTANT =
            2

        private val TIME_FORMAT =
            SimpleDateFormat(
                "MM/dd HH:mm",
                Locale.TAIWAN
            )

        private val DIFF_CALLBACK =
            object :
                DiffUtil.ItemCallback<ChatMessage>() {

                override fun areItemsTheSame(
                    oldItem: ChatMessage,
                    newItem: ChatMessage
                ): Boolean {

                    return oldItem.messageId ==
                            newItem.messageId
                }

                override fun areContentsTheSame(
                    oldItem: ChatMessage,
                    newItem: ChatMessage
                ): Boolean {

                    return oldItem == newItem
                }
            }
    }
}
