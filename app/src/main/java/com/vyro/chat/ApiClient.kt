
package com.vyro.chat

import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL

object ApiClient {

    private const val BASE_URL =
        "http://192.168.43.249/vyro-api/"

    private val mainHandler = Handler(Looper.getMainLooper())

    data class LoginResult(
        val token: String,
        val userId: Int,
        val username: String,
        val displayName: String
    )

    data class ChatInfo(
        val id: Int,
        val type: String,
        val title: String,
        val otherUserId: Int?,
        val otherUsername: String?,
        val lastMessage: String?,
        val lastMessageType: String?,
        val lastSenderId: Int?,
        val lastMessageAt: String?,
        val lastMessageDeleted: Boolean,
        val lastSenderName: String?,
        val memberCount: Int
    )

    data class ChatMessage(
        val id: Int,
        val chatId: Int,
        val senderId: Int,
        val senderName: String,
        val messageType: String,
        val content: String,
        val fileUrl: String?,
        val replyTo: Int?,
        val isEdited: Boolean,
        val isDeleted: Boolean,
        val createdAt: String
    )

    private fun nullableInt(
        json: JSONObject,
        key: String
    ): Int? {
        val value = json.opt(key)

        return if (
            value == null ||
            value == JSONObject.NULL
        ) {
            null
        } else {
            value.toString().toIntOrNull()
        }
    }

    private fun request(
        url: String,
        method: String,
        token: String? = null,
        body: JSONObject? = null
    ): JSONObject {

        val connection =
            URL(url).openConnection() as HttpURLConnection

        try {
            connection.requestMethod = method
            connection.connectTimeout = 15000
            connection.readTimeout = 15000

            connection.setRequestProperty(
                "Accept",
                "application/json"
            )

            if (token != null) {
                connection.setRequestProperty(
                    "Authorization",
                    "Bearer $token"
                )
            }

            if (body != null) {
                connection.doOutput = true

                connection.setRequestProperty(
                    "Content-Type",
                    "application/json; charset=UTF-8"
                )

                connection.outputStream.use {
                    it.write(
                        body.toString().toByteArray(Charsets.UTF_8)
                    )
                }
            }

            val responseCode = connection.responseCode

            val stream =
                if (responseCode in 200..299) {
                    connection.inputStream
                } else {
                    connection.errorStream
                }

            val responseText = stream
                ?.bufferedReader()
                ?.use { it.readText() } ?: ""

            val json = JSONObject(responseText)

            if (responseCode !in 200..299) {
                throw Exception(
                    json.optString(
                        "message",
                        "خطا در ارتباط با سرور"
                    )
                )
            }

            if (!json.optBoolean("success", true)) {
                throw Exception(
                    json.optString(
                        "message",
                        "درخواست ناموفق بود"
                    )
                )
            }

            return json

        } finally {
            connection.disconnect()
        }
    }

    // ثبت نام کاربر جدید
    fun register(
        username: String,
        displayName: String,
        password: String,
        callback: (Result<Boolean>) -> Unit
    ) {
        Thread {
            try {
                val body = JSONObject().apply {
                    put("username", username.trim())
                    put("display_name", displayName.trim())
                    put("password", password)
                }

                request(
                    BASE_URL + "register.php",
                    "POST",
                    body = body
                )

                mainHandler.post {
                    callback(Result.success(true))
                }

            } catch (e: Exception) {
                mainHandler.post {
                    callback(Result.failure(e))
                }
            }
        }.start()
    }

    // ورود به حساب کاربری
    fun login(
        username: String,
        password: String,
        callback: (Result<LoginResult>) -> Unit
    ) {
        Thread {
            try {
                val body = JSONObject().apply {
                    put("username", username)
                    put("password", password)
                }

                val json = request(
                    BASE_URL + "login.php",
                    "POST",
                    body = body
                )

                val data = json.optJSONObject("data")
                    ?: throw Exception(
                        "اطلاعات ورود از سرور دریافت نشد"
                    )

                val user = data.optJSONObject("user")
                    ?: throw Exception(
                        "اطلاعات کاربر موجود نیست"
                    )

                val result = LoginResult(
                    token = data.getString("token"),
                    userId = user.getInt("id"),
                    username = user.getString("username"),
                    displayName = user.getString("display_name")
                )

                mainHandler.post {
                    callback(Result.success(result))
                }

            } catch (e: Exception) {
                mainHandler.post {
                    callback(Result.failure(e))
                }
            }
        }.start()
    }

    // دریافت گفتگوها
    fun getChats(
        token: String,
        callback: (Result<List<ChatInfo>>) -> Unit
    ) {
        Thread {
            try {
                val json = request(
                    BASE_URL + "get_chats.php",
                    "GET",
                    token
                )

                val data =
                    json.optJSONArray("chats") ?: JSONArray()

                val chats = mutableListOf<ChatInfo>()

                for (i in 0 until data.length()) {
                    val item = data.getJSONObject(i)

                    val chat = ChatInfo(
                        id = item.optInt("id"),
                        type = item.optString("type"),
                        title = item.optString("title"),

                        otherUserId = nullableInt(
                            item,
                            "other_user_id"
                        ),

                        otherUsername = item.optString(
                            "other_username"
                        ).takeUnless {
                            it.isBlank() || it == "null"
                        },

                        lastMessage = item.optString(
                            "last_message"
                        ).takeUnless {
                            it == "null"
                        },

                        lastMessageType = item.optString(
                            "last_message_type"
                        ).takeUnless {
                            it == "null"
                        },

                        lastSenderId = nullableInt(
                            item,
                            "last_sender_id"
                        ),

                        lastMessageAt = item.optString(
                            "last_message_at"
                        ).takeUnless {
                            it == "null"
                        },

                        lastMessageDeleted =
                            item.optInt("last_message_deleted") == 1,

                        lastSenderName = item.optString(
                            "last_sender_name"
                        ).takeUnless {
                            it == "null" || it.isBlank()
                        },

                        memberCount = item.optInt("member_count")
                    )

                    if (
                        chat.type != "private" ||
                        chat.memberCount >= 2
                    ) {
                        chats.add(chat)
                    }
                }

                mainHandler.post {
                    callback(Result.success(chats))
                }

            } catch (e: Exception) {
                mainHandler.post {
                    callback(Result.failure(e))
                }
            }
        }.start()
    }

    // دریافت پیام‌های گفتگو
    fun getMessages(
        token: String,
        chatId: Int,
        callback: (Result<List<ChatMessage>>) -> Unit
    ) {
        Thread {
            try {
                val json = request(
                    BASE_URL + "get_messages.php?chat_id=$chatId",
                    "GET",
                    token
                )

                val data =
                    json.optJSONArray("data") ?: JSONArray()

                val messages = mutableListOf<ChatMessage>()

                for (i in 0 until data.length()) {
                    val item = data.getJSONObject(i)
                    val fileValue = item.opt("file_url")

                    messages.add(
                        ChatMessage(
                            id = item.optInt("id"),
                            chatId = item.optInt("chat_id"),
                            senderId = item.optInt("sender_id"),
                            senderName = item.optString("sender_name"),
                            messageType = item.optString("message_type"),
                            content = item.optString("content"),

                            fileUrl = if (
                                fileValue == null ||
                                fileValue == JSONObject.NULL
                            ) {
                                null
                            } else {
                                fileValue.toString()
                            },

                            replyTo = nullableInt(
                                item,
                                "reply_to"
                            ),

                            isEdited =
                                item.optInt("is_edited") == 1,

                            isDeleted =
                                item.optInt("is_deleted") == 1,

                            createdAt = item.optString("created_at")
                        )
                    )
                }

                mainHandler.post {
                    callback(Result.success(messages))
                }

            } catch (e: Exception) {
                mainHandler.post {
                    callback(Result.failure(e))
                }
            }
        }.start()
    }

    // ارسال پیام متنی
    fun sendMessage(
        token: String,
        chatId: Int,
        content: String,
        callback: (Result<Boolean>) -> Unit
    ) {
        Thread {
            try {
                if (content.isBlank()) {
                    throw Exception(
                        "متن پیام نمی‌تواند خالی باشد"
                    )
                }

                val body = JSONObject().apply {
                    put("chat_id", chatId)
                    put("content", content)
                }

                request(
                    BASE_URL + "send_message.php",
                    "POST",
                    token,
                    body
                )

                mainHandler.post {
                    callback(Result.success(true))
                }

            } catch (e: Exception) {
                mainHandler.post {
                    callback(Result.failure(e))
                }
            }
        }.start()
    }

    // ویرایش پیام
    fun editMessage(
        token: String,
        messageId: Int,
        content: String,
        callback: (Result<Boolean>) -> Unit
    ) {
        Thread {
            try {
                if (content.isBlank()) {
                    throw Exception(
                        "متن پیام نمی‌تواند خالی باشد"
                    )
                }

                val body = JSONObject().apply {
                    put("message_id", messageId)
                    put("content", content)
                }

                request(
                    BASE_URL + "edit_message.php",
                    "POST",
                    token,
                    body
                )

                mainHandler.post {
                    callback(Result.success(true))
                }

            } catch (e: Exception) {
                mainHandler.post {
                    callback(Result.failure(e))
                }
            }
        }.start()
    }

    // حذف پیام
    fun deleteMessage(
        token: String,
        messageId: Int,
        deleteForEveryone: Boolean,
        callback: (Result<Boolean>) -> Unit
    ) {
        Thread {
            try {
                val body = JSONObject().apply {
                    put("message_id", messageId)
                    put("delete_for_everyone", deleteForEveryone)
                }

                request(
                    BASE_URL + "delete_message.php",
                    "POST",
                    token,
                    body
                )

                mainHandler.post {
                    callback(Result.success(true))
                }

            } catch (e: Exception) {
                mainHandler.post {
                    callback(Result.failure(e))
                }
            }
        }.start()
    }

    // ساخت گفتگوی خصوصی
    fun createPrivateChat(
        token: String,
        targetUsername: String,
        callback: (Result<Int>) -> Unit
    ) {
        Thread {
            try {
                val body = JSONObject().apply {
                    put("type", "private")
                    put(
                        "target_username",
                        targetUsername.trim()
                    )
                }

                val json = request(
                    BASE_URL + "create_chat.php",
                    "POST",
                    token,
                    body
                )

                val chatId = json.optInt("chat_id")

                if (chatId <= 0) {
                    throw Exception(
                        "شناسه گفتگو از سرور دریافت نشد"
                    )
                }

                mainHandler.post {
                    callback(Result.success(chatId))
                }

            } catch (e: Exception) {
                mainHandler.post {
                    callback(Result.failure(e))
                }
            }
        }.start()
    }

    // ساخت گروه
    fun createGroup(
        token: String,
        title: String,
        members: List<String>,
        callback: (Result<Int>) -> Unit
    ) {
        Thread {
            try {
                val memberArray = JSONArray()

                members.forEach { username ->
                    memberArray.put(username.trim())
                }

                val body = JSONObject().apply {
                    put("type", "group")
                    put("title", title.trim())
                    put("members", memberArray)
                }

                val json = request(
                    BASE_URL + "create_chat.php",
                    "POST",
                    token,
                    body
                )

                val chatId = json.optInt("chat_id")

                if (chatId <= 0) {
                    throw Exception(
                        "شناسه گروه از سرور دریافت نشد"
                    )
                }

                mainHandler.post {
                    callback(Result.success(chatId))
                }

            } catch (e: Exception) {
                mainHandler.post {
                    callback(Result.failure(e))
                }
            }
        }.start()
    }
}
