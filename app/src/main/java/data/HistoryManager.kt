package com.example.ai_foodcoach.data

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

object HistoryManager {

    private const val PREF_NAME = "history_prefs"
    private const val KEY_HISTORY = "history_list"

    fun save(context: Context, item: HistoryItem) {
        val historyList = getAll(context).toMutableList()
        historyList.add(0, item) // 最新的放最上面

        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val json = Gson().toJson(historyList)
        prefs.edit().putString(KEY_HISTORY, json).apply()
    }

    fun getAll(context: Context): List<HistoryItem> {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val json = prefs.getString(KEY_HISTORY, null) ?: return emptyList()

        val type = object : TypeToken<List<HistoryItem>>() {}.type
        return Gson().fromJson(json, type) ?: emptyList()
    }

    fun clear(context: Context) {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        prefs.edit().remove(KEY_HISTORY).apply()
    }

    fun deleteItem(context: Context, position: Int) {
        val historyList = getAll(context).toMutableList()
        if (position in historyList.indices) {
            historyList.removeAt(position)

            val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            val json = Gson().toJson(historyList)
            prefs.edit().putString(KEY_HISTORY, json).apply()
        }
    }

    fun updateAll(context: Context, newList: List<HistoryItem>) {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val json = Gson().toJson(newList)
        prefs.edit().putString(KEY_HISTORY, json).apply()
    }
}