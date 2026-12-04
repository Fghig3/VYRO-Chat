
package com.vyro.chat

import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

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
        val memberCount: Int,
        val avatarUrl: String? = null,
        val otherUserAvatarUrl: String? = null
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

    data class UserProfile(
        val username: String,
        val displayName: String,
        val phone: String?,
        val avatarUrl: String?,
        val bio: String?
    )

    data class PublicUserProfile(
        val id: Int,
        val username: String,
        val displayName: String,
        val phone: String?,
        val avatarUrl: String?,
        val bio: String?
    )

    data class SearchUser(
        val id: Int,
        val username: String,
        val displayName: String,
        val avatarUrl: String?,
        val bio: String?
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

    private fun nullableString(
        json: JSONObject,
        key: String
    ): String? {
        val value = json.opt(key)

        return if (
            value == null ||
            value == JSONObject.NULL ||
            value.toString().isBlank() ||
            value.toString() == "null"
        ) {
            null
        } else {
            value.toString()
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

                        otherUsername = nullableString(
                            item,
                            "other_username"
                        ),

                        lastMessage = nullableString(
                            item,
                            "last_message"
                        ),

                        lastMessageType = nullableString(
                            item,
                            "last_message_type"
                        ),

                        lastSenderId = nullableInt(
                            item,
                            "last_sender_id"
                        ),

                        lastMessageAt = nullableString(
                            item,
                            "last_message_at"
                        ),

                        lastMessageDeleted =
                            item.optInt("last_message_deleted") == 1,

                        lastSenderName = nullableString(
                            item,
                            "last_sender_name"
                        ),

                        memberCount = item.optInt("member_count"),

                        avatarUrl = nullableString(
                            item,
                            "avatar_url"
                        ),

                        otherUserAvatarUrl = nullableString(
                            item,
                            "other_user_avatar_url"
                        )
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

                    messages.add(
                        ChatMessage(
                            id = item.optInt("id"),
                            chatId = item.optInt("chat_id"),
                            senderId = item.optInt("sender_id"),
                            senderName = item.optString("sender_name"),
                            messageType = item.optString("message_type"),
                            content = item.optString("content"),

                            fileUrl = nullableString(
                                item,
                                "file_url"
                            ),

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

    // دریافت پروفایل کاربر خودمان
    fun getProfile(
        token: String,
        callback: (Result<UserProfile>) -> Unit
    ) {
        Thread {
            try {
                val json = request(
                    BASE_URL + "get_profile.php",
                    "GET",
                    token
                )

                val profile = json
                    .getJSONObject("data")
                    .getJSONObject("profile")

                val result = UserProfile(
                    username = profile.optString("username"),
                    displayName = profile.optString("display_name"),
                    phone = nullableString(profile, "phone"),
                    avatarUrl = nullableString(profile, "avatar_url"),
                    bio = nullableString(profile, "bio")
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

    // دریافت پروفایل عمومی یک کاربر دیگر
    fun getPublicProfile(
        token: String,
        username: String,
        callback: (Result<PublicUserProfile>) -> Unit
    ) {
        Thread {
            try {
                val encodedUsername =
                    URLEncoder.encode(username.trim(), "UTF-8")

                val json = request(
                    BASE_URL +
                        "get_public_profile.php?username=$encodedUsername",
                    "GET",
                    token
                )

                val profile = json
                    .getJSONObject("data")
                    .getJSONObject("profile")

                val result = PublicUserProfile(
                    id = profile.optInt("id"),
                    username = profile.optString("username"),
                    displayName = profile.optString("display_name"),
                    phone = nullableString(profile, "phone"),
                    avatarUrl = nullableString(profile, "avatar_url"),
                    bio = nullableString(profile, "bio")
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

    // جست‌وجوی کاربران
    fun searchUsers(
        token: String,
        query: String,
        callback: (Result<List<SearchUser>>) -> Unit
    ) {
        Thread {
            try {
                val cleanQuery = query.trim()

                if (cleanQuery.length < 2) {
                    mainHandler.post {
                        callback(Result.success(emptyList()))
                    }
                    return@Thread
                }

                val encodedQuery =
                    URLEncoder.encode(cleanQuery, "UTF-8")

                val json = request(
                    BASE_URL +
                        "search_users.php?q=$encodedQuery",
                    "GET",
                    token
                )

                val data = json
                    .getJSONObject("data")
                    .optJSONArray("users") ?: JSONArray()

                val users = mutableListOf<SearchUser>()

                for (i in 0 until data.length()) {
                    val item = data.getJSONObject(i)

                    users.add(
                        SearchUser(
                            id = item.optInt("id"),
                            username = item.optString("username"),
                            displayName = item.optString("display_name"),
                            avatarUrl = nullableString(item, "avatar_url"),
                            bio = nullableString(item, "bio")
                        )
                    )
                }

                mainHandler.post {
                    callback(Result.success(users))
                }

            } catch (e: Exception) {
                mainHandler.post {
                    callback(Result.failure(e))
                }
            }
        }.start()
    }

    // ویرایش اطلاعات پروفایل
    fun updateProfile(
        token: String,
        username: String,
        displayName: String,
        phone: String,
        bio: String,
        callback: (Result<Boolean>) -> Unit
    ) {
        Thread {
            try {
                val body = JSONObject().apply {
                    put("username", username.trim())
                    put("display_name", displayName.trim())
                    put("phone", phone.trim())
                    put("bio", bio.trim())
                }

                request(
                    BASE_URL + "update_profile.php",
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

    // آپلود عکس پروفایل شخصی
    fun uploadAvatar(
        token: String,
        fileName: String,
        mimeType: String,
        imageBytes: ByteArray,
        callback: (Result<String>) -> Unit
    ) {
        Thread {
            try {
                val avatarUrl = uploadImage(
                    endpoint = "upload_avatar.php",
                    token = token,
                    fileName = fileName,
                    mimeType = mimeType,
                    imageBytes = imageBytes,
                    additionalFields = emptyMap()
                )

                mainHandler.post {
                    callback(Result.success(avatarUrl))
                }

            } catch (e: Exception) {
                mainHandler.post {
                    callback(Result.failure(e))
                }
            }
        }.start()
    }

    // آپلود عکس گروه
    fun uploadGroupAvatar(
        token: String,
        chatId: Int,
        fileName: String,
        mimeType: String,
        imageBytes: ByteArray,
        callback: (Result<String>) -> Unit
    ) {
        Thread {
            try {
                if (chatId <= 0) {
                    throw Exception("شناسه گروه معتبر نیست")
                }

                val avatarUrl = uploadImage(
                    endpoint = "upload_group_avatar.php",
                    token = token,
                    fileName = fileName,
                    mimeType = mimeType,
                    imageBytes = imageBytes,
                    additionalFields = mapOf(
                        "chat_id" to chatId.toString()
                    )
                )

                mainHandler.post {
                    callback(Result.success(avatarUrl))
                }

            } catch (e: Exception) {
                mainHandler.post {
                    callback(Result.failure(e))
                }
            }
        }.start()
    }

    // ارسال فایل تصویری به صورت multipart
    private fun uploadImage(
        endpoint: String,
        token: String,
        fileName: String,
        mimeType: String,
        imageBytes: ByteArray,
        additionalFields: Map<String, String>
    ): String {

        if (imageBytes.isEmpty()) {
            throw Exception("فایل تصویر خالی است")
        }

        val boundary =
            "VyroBoundary${System.currentTimeMillis()}"

        val connection =
            URL(BASE_URL + endpoint)
                .openConnection() as HttpURLConnection

        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 20000
            connection.readTimeout = 20000
            connection.doOutput = true

            connection.setRequestProperty(
                "Authorization",
                "Bearer $token"
            )

            connection.setRequestProperty(
                "Accept",
                "application/json"
            )

            connection.setRequestProperty(
                "Content-Type",
                "multipart/form-data; boundary=$boundary"
            )

            connection.outputStream.use { output ->

                additionalFields.forEach { (name, value) ->
                    val field = (
                        "--$boundary\r\n" +
                        "Content-Disposition: form-data; name=\"$name\"\r\n\r\n" +
                        "$value\r\n"
                    ).toByteArray(Charsets.UTF_8)

                    output.write(field)
                }

                val header = (
                    "--$boundary\r\n" +
                    "Content-Disposition: form-data; name=\"avatar\"; filename=\"$fileName\"\r\n" +
                    "Content-Type: $mimeType\r\n\r\n"
                ).toByteArray(Charsets.UTF_8)

                output.write(header)
                output.write(imageBytes)
                output.write("\r\n".toByteArray(Charsets.UTF_8))

                output.write(
                    "--$boundary--\r\n".toByteArray(Charsets.UTF_8)
                )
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

            if (
                responseCode !in 200..299 ||
                !json.optBoolean("success", false)
            ) {
                throw Exception(
                    json.optString(
                        "message",
                        "خطا در آپلود عکس"
                    )
                )
            }

            return json
                .getJSONObject("data")
                .getString("avatar_url")

        } finally {
            connection.disconnect()
        }
    }
}
