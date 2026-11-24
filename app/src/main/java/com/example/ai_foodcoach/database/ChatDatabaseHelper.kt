
package com.example.ai_foodcoach.database

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.example.ai_foodcoach.data.ChatMessage
import com.example.ai_foodcoach.data.ChatSession
import java.io.File
import java.io.FileOutputStream

class ChatDatabaseHelper(
    context: Context
) : SQLiteOpenHelper(
    context.applicationContext,
    DATABASE_NAME,
    null,
    DATABASE_VERSION
) {

    private val appContext = context.applicationContext

    private val databaseFile: File =
        appContext.getDatabasePath(DATABASE_NAME)

    init {
        copyBundledDatabaseIfNeeded()
    }

    // ============================================
    // 資料庫設定
    // ============================================

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    // 第一次建立資料庫
    override fun onCreate(db: SQLiteDatabase) {
        createRequiredTables(db)
        ThreeHighsSchema.ensureTables(db)
    }

    // 資料庫版本升級
    override fun onUpgrade(
        db: SQLiteDatabase,
        oldVersion: Int,
        newVersion: Int
    ) {
        createRequiredTables(db)
        ThreeHighsSchema.ensureTables(db)
    }

    // 每次開啟資料庫時，補上缺少的資料表
    override fun onOpen(db: SQLiteDatabase) {
        super.onOpen(db)

        if (!db.isReadOnly) {
            createRequiredTables(db)
            ThreeHighsSchema.ensureTables(db)
        }
    }

    // ============================================
    // 使用者資料
    // ============================================

    fun getOrCreateLocalUserId(): Long {

        val db = writableDatabase

        db.beginTransaction()

        try {

            db.rawQuery(
                """
                SELECT user_id
                FROM user_accounts
                WHERE account = ?
                ORDER BY user_id
                LIMIT 1
                """.trimIndent(),
                arrayOf(LOCAL_ACCOUNT)
            ).use { cursor ->

                if (cursor.moveToFirst()) {

                    val userId = cursor.getLong(0)

                    db.setTransactionSuccessful()

                    return userId
                }
            }

            val values = ContentValues().apply {
                put("account", LOCAL_ACCOUNT)
                put("name", "本機使用者")
                put("gender", "未設定")
                put("birthday", 0L)
            }

            val userId = db.insertOrThrow(
                "user_accounts",
                null,
                values
            )

            db.setTransactionSuccessful()

            return userId

        } finally {
            db.endTransaction()
        }
    }

    // ============================================
    // 建立新的 AI 聊天
    // ============================================

    fun createSession(
        userId: Long,
        title: String = DEFAULT_TITLE
    ): Long {

        val now = currentUnixSeconds()

        val values = ContentValues().apply {
            put("user_id", userId)
            put(
                "title",
                title.ifBlank { DEFAULT_TITLE }
            )
            put("created_at", now)
            put("updated_at", now)
        }

        return writableDatabase.insertOrThrow(
            "ai_chat_sessions",
            null,
            values
        )
    }

    // ============================================
    // 取得最新聊天
    // ============================================

    fun getLatestSessionId(
        userId: Long
    ): Long? {

        readableDatabase.rawQuery(
            """
            SELECT session_id
            FROM ai_chat_sessions
            WHERE user_id = ?
            ORDER BY updated_at DESC, session_id DESC
            LIMIT 1
            """.trimIndent(),
            arrayOf(userId.toString())
        ).use { cursor ->

            return if (cursor.moveToFirst()) {
                cursor.getLong(0)
            } else {
                null
            }
        }
    }

    // ============================================
    // 檢查聊天是否屬於使用者
    // ============================================

    fun sessionBelongsToUser(
        sessionId: Long,
        userId: Long
    ): Boolean {

        readableDatabase.rawQuery(
            """
            SELECT 1
            FROM ai_chat_sessions
            WHERE session_id = ?
              AND user_id = ?
            LIMIT 1
            """.trimIndent(),
            arrayOf(
                sessionId.toString(),
                userId.toString()
            )
        ).use { cursor ->

            return cursor.moveToFirst()
        }
    }

    // ============================================
    // 取得聊天標題
    // ============================================

    fun getSessionTitle(
        sessionId: Long
    ): String {

        readableDatabase.rawQuery(
            """
            SELECT title
            FROM ai_chat_sessions
            WHERE session_id = ?
            LIMIT 1
            """.trimIndent(),
            arrayOf(sessionId.toString())
        ).use { cursor ->

            return if (cursor.moveToFirst()) {

                cursor.getString(0)
                    .orEmpty()
                    .ifBlank { DEFAULT_TITLE }

            } else {
                DEFAULT_TITLE
            }
        }
    }

    // ============================================
    // 取得聊天列表
    // ============================================

    fun getSessions(
        userId: Long
    ): List<ChatSession> {

        val sessions = mutableListOf<ChatSession>()

        readableDatabase.rawQuery(
            """
            SELECT
                s.session_id,
                s.user_id,
                s.title,
                s.created_at,
                s.updated_at,
                (
                    SELECT COUNT(*)
                    FROM ai_chat_messages m
                    WHERE m.session_id = s.session_id
                ) AS message_count,
                COALESCE(
                    (
                        SELECT m.content
                        FROM ai_chat_messages m
                        WHERE m.session_id = s.session_id
                        ORDER BY m.message_id DESC
                        LIMIT 1
                    ),
                    ''
                ) AS last_message
            FROM ai_chat_sessions s
            WHERE s.user_id = ?
            ORDER BY
                s.updated_at DESC,
                s.session_id DESC
            """.trimIndent(),
            arrayOf(userId.toString())
        ).use { cursor ->

            while (cursor.moveToNext()) {
                sessions.add(
                    cursorToSession(cursor)
                )
            }
        }

        return sessions
    }

    // ============================================
    // 取得完整聊天訊息
    // ============================================

    fun getMessages(
        sessionId: Long
    ): List<ChatMessage> {

        val messages = mutableListOf<ChatMessage>()

        readableDatabase.rawQuery(
            """
            SELECT
                message_id,
                session_id,
                role,
                content,
                created_at
            FROM ai_chat_messages
            WHERE session_id = ?
            ORDER BY message_id ASC
            """.trimIndent(),
            arrayOf(sessionId.toString())
        ).use { cursor ->

            while (cursor.moveToNext()) {
                messages.add(
                    cursorToMessage(cursor)
                )
            }
        }

        return messages
    }

    // ============================================
    // 取得指定訊息之前的聊天內容
    // ============================================

    fun getMessagesBefore(
        sessionId: Long,
        beforeMessageId: Long,
        limit: Int
    ): List<ChatMessage> {

        val safeLimit = limit.coerceIn(1, 50)

        val messages = mutableListOf<ChatMessage>()

        readableDatabase.rawQuery(
            """
            SELECT
                message_id,
                session_id,
                role,
                content,
                created_at
            FROM (
                SELECT
                    message_id,
                    session_id,
                    role,
                    content,
                    created_at
                FROM ai_chat_messages
                WHERE session_id = ?
                  AND message_id < ?
                ORDER BY message_id DESC
                LIMIT ?
            )
            ORDER BY message_id ASC
            """.trimIndent(),
            arrayOf(
                sessionId.toString(),
                beforeMessageId.toString(),
                safeLimit.toString()
            )
        ).use { cursor ->

            while (cursor.moveToNext()) {
                messages.add(
                    cursorToMessage(cursor)
                )
            }
        }

        return messages
    }

    // ============================================
    // 計算指定聊天訊息數量
    // ============================================

    fun getMessageCount(
        sessionId: Long
    ): Int {

        readableDatabase.rawQuery(
            """
            SELECT COUNT(*)
            FROM ai_chat_messages
            WHERE session_id = ?
            """.trimIndent(),
            arrayOf(sessionId.toString())
        ).use { cursor ->

            return if (cursor.moveToFirst()) {
                cursor.getInt(0)
            } else {
                0
            }
        }
    }

    // ============================================
    // 計算使用者全部訊息數量
    // ============================================

    fun getUserMessageCount(
        userId: Long
    ): Int {

        readableDatabase.rawQuery(
            """
            SELECT COUNT(*)
            FROM ai_chat_messages m
            INNER JOIN ai_chat_sessions s
                ON s.session_id = m.session_id
            WHERE s.user_id = ?
            """.trimIndent(),
            arrayOf(userId.toString())
        ).use { cursor ->

            return if (cursor.moveToFirst()) {
                cursor.getInt(0)
            } else {
                0
            }
        }
    }

    // ============================================
    // 儲存 AI 聊天訊息
    // ============================================

    fun insertMessage(
        sessionId: Long,
        role: String,
        content: String
    ): Long {

        require(
            role == ChatMessage.ROLE_USER ||
                    role == ChatMessage.ROLE_ASSISTANT ||
                    role == ChatMessage.ROLE_SYSTEM
        ) {
            "不支援的 AI 對話角色：$role"
        }

        val cleanContent = content.trim()

        require(cleanContent.isNotBlank()) {
            "AI 對話內容不可為空白"
        }

        val db = writableDatabase

        val now = currentUnixSeconds()

        db.beginTransaction()

        try {

            val messageValues = ContentValues().apply {
                put("session_id", sessionId)
                put("role", role)
                put("content", cleanContent)
                put("created_at", now)
            }

            val messageId = db.insertOrThrow(
                "ai_chat_messages",
                null,
                messageValues
            )

            // 第一則使用者訊息自動成為聊天標題
            if (role == ChatMessage.ROLE_USER) {

                val generatedTitle = createTitle(
                    cleanContent
                )

                val titleValues = ContentValues().apply {
                    put("title", generatedTitle)
                }

                db.update(
                    "ai_chat_sessions",
                    titleValues,
                    "session_id = ? AND title = ?",
                    arrayOf(
                        sessionId.toString(),
                        DEFAULT_TITLE
                    )
                )
            }

            // 更新最後聊天時間
            val sessionValues = ContentValues().apply {
                put("updated_at", now)
            }

            db.update(
                "ai_chat_sessions",
                sessionValues,
                "session_id = ?",
                arrayOf(sessionId.toString())
            )

            db.setTransactionSuccessful()

            return messageId

        } finally {
            db.endTransaction()
        }
    }

    // ============================================
    // 刪除聊天
    // ============================================

    fun deleteSession(
        sessionId: Long,
        userId: Long
    ): Boolean {

        val db = writableDatabase

        db.beginTransaction()

        try {

            // 刪除聊天訊息
            db.delete(
                "ai_chat_messages",
                """
                session_id IN (
                    SELECT session_id
                    FROM ai_chat_sessions
                    WHERE session_id = ?
                      AND user_id = ?
                )
                """.trimIndent(),
                arrayOf(
                    sessionId.toString(),
                    userId.toString()
                )
            )

            // 刪除聊天主紀錄
            val deleted = db.delete(
                "ai_chat_sessions",
                "session_id = ? AND user_id = ?",
                arrayOf(
                    sessionId.toString(),
                    userId.toString()
                )
            )

            db.setTransactionSuccessful()

            return deleted > 0

        } finally {
            db.endTransaction()
        }
    }

    // ============================================
    // Cursor 轉換為聊天訊息
    // ============================================

    private fun cursorToMessage(
        cursor: Cursor
    ): ChatMessage {

        return ChatMessage(
            messageId = cursor.getLong(0),
            sessionId = cursor.getLong(1),
            role = cursor.getString(2).orEmpty(),
            content = cursor.getString(3).orEmpty(),
            createdAt = cursor.getLong(4)
        )
    }

    // ============================================
    // Cursor 轉換為聊天列表資料
    // ============================================

    private fun cursorToSession(
        cursor: Cursor
    ): ChatSession {

        return ChatSession(
            sessionId = cursor.getLong(0),
            userId = cursor.getLong(1),
            title = cursor.getString(2).orEmpty(),
            createdAt = cursor.getLong(3),
            updatedAt = cursor.getLong(4),
            messageCount = cursor.getInt(5),
            lastMessage = cursor.getString(6).orEmpty()
        )
    }

    // ============================================
    // 自動產生聊天標題
    // ============================================

    private fun createTitle(
        firstQuestion: String
    ): String {

        val singleLine = firstQuestion
            .replace(
                Regex("\\s+"),
                " "
            )
            .trim()

        return singleLine
            .take(MAX_TITLE_LENGTH)
            .ifBlank { DEFAULT_TITLE }
    }

    // ============================================
    // 建立原本 AI 聊天資料表
    // ============================================

    private fun createRequiredTables(
        db: SQLiteDatabase
    ) {

        // 使用者資料表
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS user_accounts (
                user_id INTEGER PRIMARY KEY AUTOINCREMENT,
                account TEXT NOT NULL,
                name TEXT NOT NULL,
                gender TEXT NOT NULL,
                birthday INTEGER NOT NULL
            )
            """.trimIndent()
        )

        // AI 對話主表
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS ai_chat_sessions (
                session_id INTEGER PRIMARY KEY AUTOINCREMENT,
                user_id INTEGER NOT NULL,
                title TEXT NOT NULL DEFAULT '新對話',
                created_at INTEGER NOT NULL
                    DEFAULT (strftime('%s', 'now')),
                updated_at INTEGER NOT NULL
                    DEFAULT (strftime('%s', 'now')),
                FOREIGN KEY(user_id)
                    REFERENCES user_accounts(user_id)
                    ON DELETE CASCADE
            )
            """.trimIndent()
        )

        // AI 對話訊息表
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS ai_chat_messages (
                message_id INTEGER PRIMARY KEY AUTOINCREMENT,
                session_id INTEGER NOT NULL,
                role TEXT NOT NULL,
                content TEXT NOT NULL,
                created_at INTEGER NOT NULL
                    DEFAULT (strftime('%s', 'now')),
                FOREIGN KEY(session_id)
                    REFERENCES ai_chat_sessions(session_id)
                    ON DELETE CASCADE
            )
            """.trimIndent()
        )

        // 聊天列表查詢索引
        db.execSQL(
            """
            CREATE INDEX IF NOT EXISTS
                index_chat_sessions_user_updated
            ON ai_chat_sessions(
                user_id,
                updated_at DESC
            )
            """.trimIndent()
        )

        // 訊息查詢索引
        db.execSQL(
            """
            CREATE INDEX IF NOT EXISTS
                index_chat_messages_session_id
            ON ai_chat_messages(
                session_id,
                message_id
            )
            """.trimIndent()
        )
    }

    // ============================================
    // 第一次安裝時複製內附資料庫
    // ============================================

    @Synchronized
    private fun copyBundledDatabaseIfNeeded() {

        // 手機裡已有資料庫就不覆蓋
        if (
            databaseFile.exists() &&
            databaseFile.length() > 0L
        ) {
            return
        }

        databaseFile.parentFile?.mkdirs()

        val temporaryFile = File(
            "${databaseFile.absolutePath}.chat_tmp"
        )

        try {

            appContext.assets
                .open(DATABASE_NAME)
                .use { input ->

                    FileOutputStream(
                        temporaryFile
                    ).use { output ->

                        input.copyTo(output)
                    }
                }

            temporaryFile.copyTo(
                target = databaseFile,
                overwrite = true
            )

        } catch (e: Exception) {

            // 如果沒有內附資料庫，
            // SQLiteOpenHelper 仍可建立必要資料表
            // 但其他依賴食物資料的功能需要 assets/test1.db

        } finally {
            temporaryFile.delete()
        }
    }

    // ============================================
    // 時間工具
    // ============================================

    private fun currentUnixSeconds(): Long {
        return System.currentTimeMillis() / 1000L
    }

    companion object {

        private const val DATABASE_NAME = "test1.db"

        private const val DATABASE_VERSION = 1

        private const val LOCAL_ACCOUNT = "local_user"

        private const val DEFAULT_TITLE = "新對話"

        private const val MAX_TITLE_LENGTH = 24
    }
}
