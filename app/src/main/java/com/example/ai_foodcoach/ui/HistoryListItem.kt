package com.example.ai_foodcoach.ui

import com.example.ai_foodcoach.data.HistoryRecord

sealed class HistoryListItem {
    data class DateHeader(val dateText: String) : HistoryListItem()
    data class RecordItem(val record: HistoryRecord) : HistoryListItem()
}