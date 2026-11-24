
package com.example.ai_foodcoach.ui

import com.example.ai_foodcoach.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.nio.charset.StandardCharsets

/**
 * AI FoodCoach - Gemini 直接連線
 *
 * 只供本機 Debug 測試。
 * API Key 編譯進 APK 後仍可能被提取。
 */
class GeminiDirectClient {

    companion object {

        // 使用原本專案指定的 Gemini 模型
        // 若 HTTP 404，需確認這把 Key 支援的模型名稱
        private const val MODEL_NAME =
            "gemini-3.5-flash-lite"

        private const val API_URL =
            "https://generativelanguage.googleapis.com/" +
                    "v1beta/models/$MODEL_NAME:generateContent"

        private const val CONNECT_TIMEOUT = 15000
        private const val READ_TIMEOUT = 90000
    }

    suspend fun generate(prompt: String): String =
        withContext(Dispatchers.IO) {

            if (!BuildConfig.DEBUG) {
                throw IllegalStateException(
                    "直接呼叫 Gemini 只允許 Debug 測試版本"
                )
            }

            val apiKey =
                BuildConfig.GEMINI_API_KEY.trim()

            if (apiKey.isBlank()) {
                throw IllegalStateException(
                    "尚未設定 GEMINI_API_KEY，請檢查 local.properties"
                )
            }

            if (prompt.isBlank()) {
                throw IllegalArgumentException(
                    "Gemini 提示詞不可為空白"
                )
            }

            // 建立請求 JSON
            val requestBody = JSONObject().apply {

                put(
                    "contents",
                    JSONArray().put(
                        JSONObject().apply {

                            put("role", "user")

                            put(
                                "parts",
                                JSONArray().put(
                                    JSONObject().apply {
                                        put("text", prompt)
                                    }
                                )
                            )
                        }
                    )
                )

                put(
                    "generationConfig",
                    JSONObject().apply {
                        put("temperature", 0.7)
                        put("maxOutputTokens", 4096)
                    }
                )
            }

            var connection: HttpURLConnection? = null

            try {
                connection = (
                        URL(API_URL).openConnection()
                                as HttpURLConnection
                        ).apply {

                        requestMethod = "POST"
                        connectTimeout = CONNECT_TIMEOUT
                        readTimeout = READ_TIMEOUT
                        doOutput = true

                        setRequestProperty(
                            "Content-Type",
                            "application/json; charset=UTF-8"
                        )

                        setRequestProperty(
                            "Accept",
                            "application/json"
                        )

                        setRequestProperty(
                            "x-goog-api-key",
                            apiKey
                        )
                    }

                // 發送 Gemini 請求
                connection.outputStream.use { output ->

                    output.write(
                        requestBody.toString().toByteArray(
                            StandardCharsets.UTF_8
                        )
                    )

                    output.flush()
                }

                val status = connection.responseCode

                val responseText =
                    if (status in 200..299) {

                        connection.inputStream
                            .bufferedReader(
                                StandardCharsets.UTF_8
                            )
                            .use { it.readText() }

                    } else {

                        connection.errorStream
                            ?.bufferedReader(
                                StandardCharsets.UTF_8
                            )
                            ?.use { it.readText() }
                            .orEmpty()
                    }

                if (status !in 200..299) {

                    throw IllegalStateException(
                        "Gemini API HTTP $status：" +
                                parseError(responseText)
                    )
                }

                val response = JSONObject(responseText)

                val candidates =
                    response.optJSONArray("candidates")

                if (
                    candidates == null ||
                    candidates.length() == 0
                ) {

                    val reason = response
                        .optJSONObject("promptFeedback")
                        ?.optString("blockReason")
                        .orEmpty()

                    throw IllegalStateException(
                        if (reason.isBlank()) {
                            "Gemini 沒有產生回覆"
                        } else {
                            "Gemini 未產生回覆：$reason"
                        }
                    )
                }

                val candidate =
                    candidates.optJSONObject(0)

                val parts = candidate
                    ?.optJSONObject("content")
                    ?.optJSONArray("parts")

                val answer = StringBuilder()

                if (parts != null) {

                    for (i in 0 until parts.length()) {

                        val part =
                            parts.optJSONObject(i)
                                ?: continue

                        // 不顯示模型的思考內容
                        if (part.optBoolean("thought", false)) {
                            continue
                        }

                        val text =
                            part.optString("text", "")

                        if (text.isNotBlank()) {

                            if (answer.isNotEmpty()) {
                                answer.append("\n")
                            }

                            answer.append(text)
                        }
                    }
                }

                val finalAnswer =
                    answer.toString().trim()

                if (finalAnswer.isBlank()) {

                    val reason = candidate
                        ?.optString("finishReason")
                        .orEmpty()

                    throw IllegalStateException(
                        "Gemini 沒有回傳文字" +
                                if (reason.isNotBlank()) {
                                    "（$reason）"
                                } else {
                                    ""
                                }
                    )
                }

                finalAnswer

            } catch (e: SocketTimeoutException) {

                throw IllegalStateException(
                    "Gemini 回應逾時，請稍後再試",
                    e
                )

            } catch (e: UnknownHostException) {

                throw IllegalStateException(
                    "無法連線到 Gemini，請確認手機網路",
                    e
                )

            } finally {
                connection?.disconnect()
            }
        }

    private fun parseError(responseText: String): String {

        return try {

            val json = JSONObject(responseText)

            json.optJSONObject("error")
                ?.optString("message")
                ?.take(300)
                ?.ifBlank {
                    "請檢查 API Key 和模型權限"
                }
                ?: "請檢查 API Key 和模型權限"

        } catch (e: Exception) {

            "請檢查 API Key、模型名稱或網路"
        }
    }
}
