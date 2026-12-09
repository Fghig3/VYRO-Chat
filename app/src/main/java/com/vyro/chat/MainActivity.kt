
package com.vyro.chat

import android.Manifest
import android.content.Context
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.ContactsContract
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.widget.Toast
import org.json.JSONObject
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URL
import java.io.File
import com.yalantis.ucrop.UCrop
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

private val Background = Color(0xFF080A09)
private val SurfaceDark = Color(0xFF14251E)
private val SurfaceLight = Color(0xFF1B2B23)
private val Muted = Color(0xFFA5AEA9)
private val Accent = Color(0xFF36745C)
private val OwnMessageColor = Color(0xFF285B4A)
private val OtherMessageColor = Color(0xFF202B25)
private val ErrorColor = Color(0xFFFF7777)
private val OnlineGreen = Color(0xFF3DDC84)
private val GroupTint = Color(0xFF12292F)
private val GroupAccent = Color(0xFF3B8EA0)

private fun createSquareCropIntent(context: Context, source: Uri): Intent {
    val destination = Uri.fromFile(
        File(context.cacheDir, "vyro_crop_${System.currentTimeMillis()}.jpg")
    )
    val options = UCrop.Options().apply {
        setToolbarTitle("تنظیم عکس پروفایل")
        setToolbarColor(android.graphics.Color.rgb(8, 10, 9))
        setStatusBarColor(android.graphics.Color.rgb(8, 10, 9))
        setToolbarWidgetColor(android.graphics.Color.WHITE)
        setActiveControlsWidgetColor(android.graphics.Color.rgb(54, 116, 92))
        setDimmedLayerColor(android.graphics.Color.BLACK)
        setCircleDimmedLayer(true)
        setShowCropFrame(true)
        setShowCropGrid(true)
        setHideBottomControls(false)
        setFreeStyleCropEnabled(false)
        setCompressionQuality(92)
        setCompressionFormat(Bitmap.CompressFormat.JPEG)
    }
    return UCrop.of(source, destination)
        .withAspectRatio(1f, 1f)
        .withMaxResultSize(1200, 1200)
        .withOptions(options)
        .getIntent(context)
}

private const val SESSION_PREFS = "vyro_session"
private const val API_BASE_URL = "https://5.144.133.108/vyro-api/"


/**
 * نگاشت نام مخاطبین محلی به شناسه کاربران VYRO.
 * پس از همگام‌سازی دفترچه تلفن ذخیره می‌شود تا در همه صفحات قابل استفاده باشد.
 */
private object LocalContactNames {
    private const val PREFS_NAME = "vyro_local_contacts"
    private const val KEY_NAMES = "user_names"

    val names = mutableStateMapOf<Int, String>()

    fun load(context: Context) {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_NAMES, null) ?: return
        try {
            val json = JSONObject(raw)
            val restored = mutableMapOf<Int, String>()
            val keys = json.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val id = key.toIntOrNull() ?: continue
                val name = json.optString(key).trim()
                if (id > 0 && name.isNotBlank()) restored[id] = name
            }
            names.clear()
            names.putAll(restored)
        } catch (_: Exception) {
            // در صورت خراب بودن کش، نام نمایشی سرور استفاده می‌شود.
        }
    }

    fun update(context: Context, values: Map<Int, String>) {
        names.clear()
        names.putAll(values.filterValues { it.isNotBlank() })
        val json = JSONObject()
        names.forEach { (id, name) -> json.put(id.toString(), name) }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_NAMES, json.toString())
            .apply()
    }

    fun resolve(userId: Int?, fallback: String): String {
        val localName = userId?.let { names[it] }?.trim()
        return localName?.takeIf { it.isNotBlank() } ?: fallback
    }
}

private fun formatPresenceLastSeen(value: String?): String? {
    if (value.isNullOrBlank()) return null
    return try {
        val inputFormats = listOf("yyyy-MM-dd HH:mm:ss", "yyyy-MM-dd\'T\'HH:mm:ss")
        val parsed = inputFormats.firstNotNullOfOrNull { pattern ->
            runCatching {
                SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }.parse(value)
            }.getOrNull()
        } ?: return value
        SimpleDateFormat("d MMM، HH:mm", Locale("fa")).apply {
            timeZone = TimeZone.getDefault()
        }.format(parsed)
    } catch (_: Exception) {
        value
    }
}

// فقط «آخرین بازدید» نمایش داده می‌شود (بدون آنلاین/آفلاین).
// اگر کاربر دسترسی را بسته باشد یا زمان در دسترس نباشد: «آخرین بازدید به تازگی»
@Suppress("UNUSED_PARAMETER")
private fun presenceLabel(isOnline: Boolean?, lastSeen: String?): String {
    val formatted = formatPresenceLastSeen(lastSeen)
    return if (formatted != null) {
        if (activeLanguage == "en") "Last seen: $formatted" else "آخرین بازدید: $formatted"
    } else {
        if (activeLanguage == "en") "Last seen recently" else "آخرین بازدید به تازگی"
    }
}


private data class DeviceContact(
    val name: String,
    val phone: String,
    val normalizedPhone: String?
)

private fun normalizePhoneForMatching(raw: String): String? {
    val converted = buildString {
        raw.forEach { char ->
            when (char) {
                in '۰'..'۹' -> append(char.code - '۰'.code)
                in '٠'..'٩' -> append(char.code - '٠'.code)
                else -> if (char.isDigit()) append(char)
            }
        }
    }

    var digits = converted
    if (digits.startsWith("0098")) digits = digits.removePrefix("0098")
    else if (digits.startsWith("98")) digits = digits.removePrefix("98")
    else if (digits.startsWith("0")) digits = digits.removePrefix("0")

    if (digits.length == 10 && digits.startsWith("9")) {
        return "+98$digits"
    }

    return null
}

/**
 * نام‌های ذخیره‌شده در دفترچه تلفن را بدون نیاز به باز کردن تب مخاطبین
 * با کاربران VYRO تطبیق می‌دهد تا در لیست گفتگوها و چت‌ها نمایش داده شوند.
 */
private fun refreshLocalContactNames(context: Context, token: String) {
    if (token.isBlank()) return
    val granted = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.READ_CONTACTS
    ) == PackageManager.PERMISSION_GRANTED
    if (!granted) return

    Thread {
        val localContacts = readDeviceContacts(context)
        val phones = localContacts.mapNotNull { it.normalizedPhone }.distinct()
        if (phones.isEmpty()) return@Thread

        ApiClient.matchContacts(token, phones) { result ->
            result.onSuccess { users ->
                val localNamesByPhone = localContacts.mapNotNull { contact ->
                    contact.normalizedPhone?.let { it to contact.name }
                }.toMap()

                val namesByUserId = users.mapNotNull { user ->
                    val normalized = user.matchedPhone
                        ?.let { normalizePhoneForMatching(it) }
                    val localName = normalized?.let { localNamesByPhone[it] }
                    if (localName.isNullOrBlank()) null else user.id to localName
                }.toMap()

                LocalContactNames.update(context, namesByUserId)
            }
        }
    }.start()
}

private fun readDeviceContacts(context: Context): List<DeviceContact> {
    val contactsByPhone = linkedMapOf<String, DeviceContact>()
    val projection = arrayOf(
        ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
        ContactsContract.CommonDataKinds.Phone.NUMBER
    )

    try {
        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            projection,
            null,
            null,
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} COLLATE LOCALIZED ASC"
        )?.use { cursor ->
            val nameIndex = cursor.getColumnIndex(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME
            )
            val phoneIndex = cursor.getColumnIndex(
                ContactsContract.CommonDataKinds.Phone.NUMBER
            )

            if (nameIndex >= 0 && phoneIndex >= 0) {
                while (cursor.moveToNext()) {
                    val name = cursor.getString(nameIndex)?.trim().orEmpty()
                    val phone = cursor.getString(phoneIndex)?.trim().orEmpty()
                    if (phone.isBlank()) continue
                    val normalized = normalizePhoneForMatching(phone)
                    val key = normalized ?: phone.filter { it.isDigit() }

                    if (key.isNotBlank() && !contactsByPhone.containsKey(key)) {
                        contactsByPhone[key] = DeviceContact(
                            name = name.ifBlank { phone },
                            phone = phone,
                            normalizedPhone = normalized
                        )
                    }
                }
            }
        }
    } catch (_: SecurityException) {
        return emptyList()
    } catch (_: Exception) {
        return emptyList()
    }

    return contactsByPhone.values.toList()
}


private var activeLanguage by mutableStateOf("fa")

private fun localizedText(value: String): String {
    if (activeLanguage != "en") return value
    val translations = mapOf(
        "گفتگوها" to "Chats", "مخاطبین" to "Contacts", "تنظیمات" to "Settings",
        "حساب کاربری" to "Account", "پروفایل" to "Profile", "پروفایل من" to "My profile",
        "حریم خصوصی و امنیت" to "Privacy & Security", "اعلان‌ها" to "Notifications",
        "زبان" to "Language", "درباره وایرو" to "About VYRO", "اصلی" to "Main",
        "خصوصی" to "Private", "گروه" to "Group", "گفتگوی جدید" to "New chat",
        "گفتگوی خصوصی" to "Private chat", "نام کاربری مخاطب" to "Contact username",
        "نام گروه" to "Group name", "نام کاربری اعضا" to "Members' usernames",
        "ساخت گروه" to "Create group", "شروع گفتگو" to "Start chat",
        "گفتگوی جدید" to "New chat", "شروع گفتگوی جدید" to "Start a new chat",
        "هنوز گفتگویی نداری" to "No chats yet",
        "برای شروع، یک گفتگوی جدید بساز." to "Create a new chat to get started.",
        "ارتباط ساده، سریع و امن" to "Simple, fast and secure communication",
        "تلاش دوباره" to "Try again", "مخاطبی نمایش داده نمی‌شود" to "No contacts to display",
        "افرادی که می‌توانی با آن‌ها گفتگو کنی" to "People you can chat with",
        "برای شروع گفتگو، نام کاربری فرد را وارد کن." to "Search by username to start a chat.",
        "پروفایل عمومی" to "Public profile", "شروع گفتگو با این کاربر" to "Start chat",
        "نام نمایشی" to "Display name", "نام کاربری" to "Username",
        "شماره تلفن (اختیاری)" to "Phone number (optional)", "شماره تلفن" to "Phone number",
        "درباره من" to "About me", "ذخیره تغییرات" to "Save changes",
        "در حال ذخیره..." to "Saving...", "در حال آپلود تصویر..." to "Uploading image...",
        "برای تغییر عکس پروفایل لمس کن" to "Tap to change profile photo",
        "عکس پروفایل با موفقیت تغییر کرد." to "Profile photo updated successfully.",
        "اطلاعات پروفایل با موفقیت ذخیره شد." to "Profile saved successfully.",
        "حذف برای من" to "Delete for me", "حذف برای همه" to "Delete for everyone",
        "ویرایش پیام" to "Edit message", "عملیات پیام" to "Message actions",
        "بستن" to "Close", "انصراف" to "Cancel", "ذخیره" to "Save",
        "حذف" to "Delete", "پیامت رو بنویس..." to "Write a message...",
        "هنوز پیامی در این گفتگو نیست" to "No messages in this chat yet",
        "این پیام حذف شده است" to "This message was deleted",
        "این پیام از گفتگوی تمام اعضا حذف می‌شود." to "This message will be deleted for everyone.",
        "این پیام فقط از گفتگوی شما حذف می‌شود." to "This message will be deleted only for you.",
        "ویرایش‌شده · " to "Edited · ", "اعضای گروه" to "Group members",
        "مالک" to "Owner", "مدیریت" to "Admin",
        "مدیریت حساب و تنظیمات برنامه" to "Manage your account and app settings",
        "خروج از حساب کاربری" to "Log out", "پروفایل من" to "My profile",
        "زبان برنامه" to "App language", "فارسی" to "Persian", "انگلیسی" to "English",
        "فارسی — زبان فعلی" to "Persian — current language",
        "پشتیبانی از زبان‌های دیگر در نسخه‌های آینده" to "More languages may be added later",
        "VYRO Chat" to "VYRO Chat", "محصولی از مجموعه VYRO" to "A product by VYRO",
        "ارتباط حساب با سرور" to "Account-server connection",
        "مدیریت نشست ورود" to "Manage login session",
        "خروج از حساب در بخش حساب کاربری" to "Log out from the Account section",
        "اعلان پیام‌های جدید" to "New message notifications",
        "صدای اعلان" to "Notification sound", "لرزش" to "Vibration",
        "نمایش پیش‌نمایش پیام" to "Show message preview",
        "اسکرول خودکار پیام‌ها" to "Auto-scroll messages",
        "امنیت حساب و حریم خصوصی در VYRO" to "VYRO account security and privacy",
        "ارتباط ساده، سریع و امن" to "Simple, fast and secure communication",
        "برای خروج، دوباره دکمه برگشت را بزنید" to "Press back again to exit",
        "دریافت گفتگوها ناموفق بود" to "Could not load chats",
        "دریافت پیام‌ها ناموفق بود" to "Could not load messages",
        "ارسال پیام ناموفق بود" to "Could not send message",
        "دریافت پروفایل ناموفق بود" to "Could not load profile",
        "ذخیره اطلاعات ناموفق بود" to "Could not save profile",
        "آپلود عکس ناموفق بود" to "Could not upload photo",
        "عکس پروفایل" to "Profile photo",
        "جست‌وجوی نام یا نام کاربری..." to "Search name or username...",
        "تمام مخاطبین گوشی و اعضای VYRO" to "All phone contacts and VYRO members",
        "جست‌وجوی نام یا شماره..." to "Search name or phone...",
        "همگام‌سازی" to "Sync",
        "عضو VYRO" to "VYRO member",
        "گفتگو" to "Chat",
        "دعوت" to "Invite",
        "ساخت گروه" to "Create group",
        "ساخت گروه ناموفق بود" to "Could not create group",
        "مخاطبی با شماره موبایل معتبر پیدا نشد." to "No contacts with valid mobile numbers were found.",
        "برای نمایش دفترچه تلفن، دسترسی مخاطبین لازم است." to "Contacts permission is required to show your phonebook.",
        "دادن دسترسی" to "Grant permission",
        "مخاطبی در دفترچه تلفن پیدا نشد." to "No contacts found in your phonebook.",
        "نتیجه‌ای پیدا نشد" to "No results found",
        "لینک دانلود رسمی VYRO Chat: (به‌زودی)" to "Official VYRO Chat download link: (coming soon)",
        "نتیجه‌ای پیدا نشد" to "No results found",
        "در حال جست‌وجو..." to "Searching...",
        "هنوز پیامی ارسال نشده" to "No messages sent yet",
        "نام گروه را وارد کن" to "Enter a group name",
        "مثلاً: user1, user2" to "Example: user1, user2",
        "نام‌های کاربری را با کاما جدا کن." to "Separate usernames with commas.",
        "مثلاً: vyro_user" to "Example: vyro_user",
        "در حال ساخت..." to "Creating...",
        "نام گروه را وارد کن." to "Enter a group name.",
        "نام کاربری حداقل یک عضو را وارد کن." to "Enter at least one member username.",
        "ساخت گروه ناموفق بود" to "Could not create group",
        "نام کاربری را وارد کن." to "Enter a username.",
        "ساخت گفتگو ناموفق بود" to "Could not create chat",
        "متن جدید پیام..." to "New message text...",
        "ویرایش پیام ناموفق بود" to "Could not edit message",
        "حذف پیام ناموفق بود" to "Could not delete message",
        "در حال حذف..." to "Deleting...",
        "دریافت گفتگو ناموفق بود" to "Could not load chat",
        "شروع گفتگو ناموفق بود" to "Could not start chat",
        "درباره VYRO" to "About VYRO",
        "زبان موردنظر را انتخاب کن" to "Choose your preferred language",
        "کاربر VYRO" to "VYRO user",
        "خواندن تصویر ناموفق بود" to "Could not read image",
        "حجم تصویر نباید بیشتر از ۵ مگابایت باشد." to "Image must be 5 MB or smaller.",
        "فرمت تصویر باید JPG، PNG یا WebP باشد." to "Image must be JPG, PNG, or WebP.",
        "چند کلمه درباره خودت..." to "A few words about you...",
        "نام نمایشی نمی‌تواند خالی باشد." to "Display name cannot be empty.",
        "نام نمایشی نباید بیشتر از ۱۰۰ کاراکتر باشد." to "Display name cannot exceed 100 characters.",
        "نام کاربری باید ۳ تا ۵۰ کاراکتر و فقط شامل حروف انگلیسی، عدد یا _ باشد." to "Username must be 3–50 characters and contain only English letters, numbers, or underscores.",
        "شماره تلفن نباید بیشتر از ۲۰ کاراکتر باشد." to "Phone number cannot exceed 20 characters.",
        "بیو نباید بیشتر از ۵۰۰ کاراکتر باشد." to "Bio cannot exceed 500 characters.",
        "جست‌وجوی مخاطبین ناموفق بود" to "Could not search contacts",
        "برای پیدا کردن افراد، نام یا نام کاربری را جست‌وجو کن." to "Search by name or username to find people.",
        "آپلود عکس گروه ناموفق بود" to "Could not upload group photo",
        "این پیام حذف شده است" to "This message was deleted",
        "📷 تصویر" to "📷 Photo",
        "📎 فایل" to "📎 File",
        "گفتگوی خصوصی" to "Private chat",
        "این پیام حذف شده است" to "This message was deleted"
    )
    return translations[value] ?: value
}

/**
 * هر ۲۵ ثانیه، وقتی اپ باز است، حضور کاربر را به سرور اعلام می‌کند
 * تا «آنلاین» و «آخرین بازدید» درست کار کنند.
 */
private object PresenceTracker {
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    @Volatile var token: String = ""
    private var running = false

    private val tick = object : Runnable {
        override fun run() {
            if (!running) return
            beat()
            handler.postDelayed(this, 25_000L)
        }
    }

    fun beat() {
        if (token.isNotBlank()) ApiClient.setPresence(token, true)
    }

    fun start() {
        if (running) return
        running = true
        handler.post(tick)
    }

    fun stop() {
        if (!running) return
        running = false
        handler.removeCallbacks(tick)
        if (token.isNotBlank()) ApiClient.setPresence(token, false)
    }
}

class MainActivity : ComponentActivity() {
    override fun onStart() {
        super.onStart()
        PresenceTracker.start()
    }

    override fun onStop() {
        PresenceTracker.stop()
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    background = Background,
                    surface = SurfaceDark,
                    primary = Accent,
                    onPrimary = Color.White,
                    onBackground = Color.White,
                    onSurface = Color.White
                )
            ) {
                VYROApp()
            }
        }
    }
}

@Composable
fun VYROApp() {
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        LocalContactNames.load(context)
    }

    val prefs = remember {
        context.getSharedPreferences(
            SESSION_PREFS,
            Context.MODE_PRIVATE
        )
    }

    var language by remember {
        mutableStateOf(prefs.getString("language", "fa") ?: "fa")
    }

    SideEffect {
        activeLanguage = language
    }

    var token by remember {
        mutableStateOf(prefs.getString("token", null) ?: "")
    }

    LaunchedEffect(token) {
        refreshLocalContactNames(context, token)
    }

    LaunchedEffect(token) {
        PresenceTracker.token = token
        PresenceTracker.beat()
    }

    var userId by remember {
        mutableIntStateOf(prefs.getInt("user_id", 0))
    }

    var displayName by remember {
        mutableStateOf(
            prefs.getString("display_name", "") ?: ""
        )
    }

    var username by remember {
        mutableStateOf(
            prefs.getString("username", "") ?: ""
        )
    }

    val chats = remember {
        mutableStateListOf<ApiClient.ChatInfo>()
    }

    var selectedChat by remember {
        mutableStateOf<ApiClient.ChatInfo?>(null)
    }

    var publicProfileUsername by remember {
        mutableStateOf<String?>(null)
    }

    var showGroupProfile by remember {
        mutableStateOf(false)
    }

    var currentPage by remember {
        mutableStateOf("گفتگوها")
    }

    var settingsPage by remember {
        mutableStateOf("اصلی")
    }

    var showNewChat by remember {
        mutableStateOf(false)
    }

    var loadingChats by remember {
        mutableStateOf(false)
    }

    var chatError by remember {
        mutableStateOf("")
    }

    var lastBackPress by remember {
        mutableLongStateOf(0L)
    }

    fun saveSession(result: ApiClient.LoginResult) {
        token = result.token
        userId = result.userId
        username = result.username
        displayName = result.displayName

        prefs.edit()
            .putString("token", result.token)
            .putInt("user_id", result.userId)
            .putString("username", result.username)
            .putString("display_name", result.displayName)
            .apply()
    }

    fun logout() {
        prefs.edit().clear().putString("language", language).apply()

        token = ""
        userId = 0
        username = ""
        displayName = ""

        chats.clear()
        selectedChat = null
        publicProfileUsername = null
        showNewChat = false
        currentPage = "گفتگوها"
        settingsPage = "اصلی"
    }

    fun refreshChats() {
        if (token.isBlank() || loadingChats) return

        loadingChats = true
        chatError = ""

        ApiClient.getChats(token) { result ->
            loadingChats = false

            result.onSuccess { serverChats ->
                chats.clear()
                chats.addAll(serverChats)
            }

            result.onFailure {
                chatError =
                    it.message ?: "دریافت گفتگوها ناموفق بود"
            }
        }
    }

    BackHandler(enabled = token.isNotBlank()) {
        when {
            publicProfileUsername != null -> {
                publicProfileUsername = null
            }

            showGroupProfile && selectedChat != null -> {
                showGroupProfile = false
            }

            selectedChat != null -> {
                selectedChat = null
                refreshChats()
            }

            showNewChat -> {
                showNewChat = false
            }

            currentPage == "تنظیمات" &&
                settingsPage != "اصلی" -> {

                settingsPage = when (settingsPage) {
                    "پروفایل" -> "حساب کاربری"
                    else -> "اصلی"
                }
            }

            currentPage != "گفتگوها" -> {
                currentPage = "گفتگوها"
                settingsPage = "اصلی"
            }

            else -> {
                val now = SystemClock.elapsedRealtime()

                if (now - lastBackPress < 2000L) {
                    (context as? ComponentActivity)?.finish()
                } else {
                    lastBackPress = now

                    Toast.makeText(
                        context,
                        localizedText("برای خروج، دوباره دکمه برگشت را بزنید"),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    LaunchedEffect(token) {
        if (token.isNotBlank()) {
            refreshChats()
            while (true) {
                delay(5000)
                refreshChats()
            }
        }
    }

    CompositionLocalProvider(
        LocalLayoutDirection provides if (language == "fa") LayoutDirection.Rtl else LayoutDirection.Ltr
    ) {
    Surface(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding(),
        color = Background
    ) {
        when {
            token.isBlank() -> {
                LoginScreen(
                    onLoginSuccess = { saveSession(it) }
                )
            }

            publicProfileUsername != null -> {
                PublicUserProfileScreen(
                    token = token,
                    userId = publicProfileUsername!!,
                    onBack = { publicProfileUsername = null },
                    onStartChat = { targetUserId ->
                        ApiClient.createPrivateChatById(token, targetUserId.toIntOrNull() ?: 0) { result ->
                            result.onSuccess { chatId ->
                                publicProfileUsername = null
                                ApiClient.getChats(token) { chatsResult ->
                                    chatsResult.onSuccess { serverChats ->
                                        chats.clear()
                                        chats.addAll(serverChats)
                                        selectedChat = serverChats.firstOrNull { it.id == chatId }
                                    }
                                    chatsResult.onFailure {
                                        chatError = it.message ?: "دریافت گفتگو ناموفق بود"
                                    }
                                }
                            }
                            result.onFailure {
                                chatError = it.message ?: "شروع گفتگو ناموفق بود"
                            }
                        }
                    }
                )
            }

            selectedChat != null && showGroupProfile -> {
                GroupInfoScreen(
                    token = token,
                    chat = selectedChat!!,
                    myUserId = userId,
                    onBack = {
                        val currentId = selectedChat!!.id
                        showGroupProfile = false
                        ApiClient.getChats(token) { result ->
                            result.onSuccess { serverChats ->
                                chats.clear()
                                chats.addAll(serverChats)
                                selectedChat = serverChats.firstOrNull { it.id == currentId }
                                    ?: selectedChat
                            }
                        }
                    },
                    onLeft = {
                        showGroupProfile = false
                        selectedChat = null
                        refreshChats()
                    }
                )
            }

            selectedChat != null -> {
                ChatScreen(
                    chat = chats.firstOrNull { it.id == selectedChat!!.id } ?: selectedChat!!,
                    token = token,
                    userId = userId,
                    onBack = {
                        selectedChat = null
                        refreshChats()
                    },
                    onRefreshChats = {
                        refreshChats()
                    },
                    onOpenProfile = { target ->
                        if (!target.isNullOrBlank()) publicProfileUsername = target
                    },
                    onOpenGroup = {
                        showGroupProfile = true
                    }
                )
            }

            showNewChat -> {
                NewChatScreen(
                    token = token,
                    onBack = {
                        showNewChat = false
                    },
                    onCreated = { chatId ->
                        showNewChat = false

                        ApiClient.getChats(token) { result ->
                            result.onSuccess { serverChats ->
                                chats.clear()
                                chats.addAll(serverChats)

                                selectedChat =
                                    serverChats.firstOrNull {
                                        it.id == chatId
                                    }
                            }

                            result.onFailure {
                                chatError =
                                    it.message ?: "دریافت گفتگو ناموفق بود"
                            }
                        }
                    }
                )
            }

            else -> {
                Column(
                    Modifier.fillMaxSize()
                ) {
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        when (currentPage) {
                            "مخاطبین" -> {
                                ContactsScreen(
                                    token = token,
                                    onNewChat = { currentPage = "مخاطبین" },
                                    onOpenProfile = { publicProfileUsername = it },
                                    onStartChat = { targetUserId ->
                                        ApiClient.createPrivateChatById(token, targetUserId) { result ->
                                            result.onSuccess { chatId ->
                                                ApiClient.getChats(token) { chatsResult ->
                                                    chatsResult.onSuccess { serverChats ->
                                                        chats.clear()
                                                        chats.addAll(serverChats)
                                                        selectedChat = serverChats.firstOrNull { it.id == chatId }
                                                    }
                                                    chatsResult.onFailure {
                                                        chatError = it.message ?: "دریافت گفتگوها ناموفق بود"
                                                    }
                                                }
                                            }
                                            result.onFailure {
                                                chatError = it.message ?: "شروع گفتگو ناموفق بود"
                                            }
                                        }
                                    },
                                    onGroupCreated = { chatId ->
                                        ApiClient.getChats(token) { result ->
                                            result.onSuccess { serverChats ->
                                                chats.clear()
                                                chats.addAll(serverChats)
                                                selectedChat = serverChats.firstOrNull { it.id == chatId }
                                            }
                                            result.onFailure {
                                                chatError = it.message ?: "دریافت گفتگوها ناموفق بود"
                                            }
                                        }
                                    }
                                )
                            }

                            "تنظیمات" -> {
                                SettingsNavigation(
                                    settingsPage = settingsPage,
                                    onOpen = {
                                        settingsPage = it
                                    },
                                    onBack = {
                                        settingsPage = "اصلی"
                                    },
                                    displayName = displayName,
                                    username = username,
                                    userId = userId,
                                    token = token,
                                    language = language,
                                    onLanguageChange = { selected ->
                                        language = selected
                                        prefs.edit().putString("language", selected).apply()
                                    },
                                    onProfileUpdated = { profile ->
                                        displayName = profile.displayName
                                        username = profile.username

                                        prefs.edit()
                                            .putString(
                                                "display_name",
                                                profile.displayName
                                            )
                                            .putString(
                                                "username",
                                                profile.username
                                            )
                                            .apply()
                                    },
                                    onLogout = {
                                        logout()
                                    }
                                )
                            }

                            else -> {
                                HomeScreen(
                                    chats = chats,
                                    loading = loadingChats,
                                    error = chatError,
                                    onRefresh = {
                                        refreshChats()
                                    },
                                    onNew = {
                                        currentPage = "مخاطبین"
                                    },
                                    onChat = {
                                        selectedChat = it
                                    },
                                    displayName = displayName
                                )
                            }
                        }
                    }

                    BottomNavigation(
                        currentPage = currentPage,
                        onPage = {
                            currentPage = it

                            if (it != "تنظیمات") {
                                settingsPage = "اصلی"
                            }
                        }
                    )
                }
            }
        }
    }
    }
}

@Composable
private fun HomeScreen(
    chats: List<ApiClient.ChatInfo>,
    loading: Boolean,
    error: String,
    onRefresh: () -> Unit,
    onNew: () -> Unit,
    onChat: (ApiClient.ChatInfo) -> Unit,
    displayName: String
) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 18.dp)
            .padding(top = 14.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            VText(
                "＋",
                29,
                Modifier.clickable {
                    onNew()
                },
                color = Accent
            )

            Spacer(Modifier.weight(1f))

            Image(
                painter = painterResource(
                    id = R.drawable.vyro_logo
                ),
                contentDescription = "VYRO Chat",
                modifier = Modifier
                    .width(125.dp)
                    .height(48.dp),
                contentScale = ContentScale.Fit
            )

            Spacer(Modifier.weight(1f))

            Spacer(Modifier.width(29.dp))
        }

        Spacer(Modifier.height(23.dp))

        VText(
            "گفتگوها",
            25,
            bold = true
        )

        Spacer(Modifier.height(5.dp))

        VText(
            if (displayName.isNotBlank()) {
                if (activeLanguage == "en") "Hello $displayName" else "سلام $displayName"
            } else {
                "ارتباط ساده، سریع و امن"
            },
            12,
            color = Muted
        )

        Spacer(Modifier.height(18.dp))

        when {
            loading && chats.isEmpty() -> {
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = Accent)
                }
            }

            error.isNotBlank() && chats.isEmpty() -> {
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        VText(error, 13, color = Muted)

                        Spacer(Modifier.height(12.dp))

                        VButton(
                            "تلاش دوباره",
                            Modifier.fillMaxWidth()
                        ) {
                            onRefresh()
                        }
                    }
                }
            }

            chats.isEmpty() -> {
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        VText(
                            "هنوز گفتگویی نداری",
                            17,
                            bold = true
                        )

                        Spacer(Modifier.height(8.dp))

                        VText(
                            "برای شروع، یک گفتگوی جدید بساز.",
                            12,
                            color = Muted
                        )

                        Spacer(Modifier.height(18.dp))

                        VButton(
                            "شروع گفتگوی جدید",
                            Modifier.fillMaxWidth()
                        ) {
                            onNew()
                        }
                    }
                }
            }

            else -> {
                LazyColumn(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(9.dp),
                    contentPadding = PaddingValues(bottom = 12.dp)
                ) {
                    items(
                        chats,
                        key = { it.id }
                    ) { chat ->
                        ChatListItem(chat) {
                            onChat(chat)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatListItem(
    chat: ApiClient.ChatInfo,
    onClick: () -> Unit
) {
    val lastMessage = when {
        chat.lastMessageDeleted ->
            "این پیام حذف شده است"

        chat.lastMessage.isNullOrBlank() ->
            "هنوز پیامی ارسال نشده"

        chat.lastMessageType == "image" ->
            "📷 تصویر"

        chat.lastMessageType == "file" ->
            "📎 فایل"

        else ->
            chat.lastMessage!!
    }

    val chatDisplayName = if (chat.type == "private") {
        LocalContactNames.resolve(chat.otherUserId, chat.title)
    } else {
        chat.title
    }

    val preview = if (
        chat.type == "group" &&
        !chat.lastSenderName.isNullOrBlank() &&
        !chat.lastMessage.isNullOrBlank() &&
        !chat.lastMessageDeleted
    ) {
        "${LocalContactNames.resolve(chat.lastSenderId, chat.lastSenderName)}: $lastMessage"
    } else {
        lastMessage
    }

    Row(
        Modifier
            .fillMaxWidth()
            .then(
                if (chat.type == "group") {
                    Modifier
                        .background(
                            GroupTint,
                            RoundedCornerShape(18.dp)
                        )
                        .border(
                            1.dp,
                            GroupAccent.copy(alpha = 0.60f),
                            RoundedCornerShape(18.dp)
                        )
                } else {
                    Modifier.background(
                        SurfaceDark,
                        RoundedCornerShape(18.dp)
                    )
                }
            )
            .clickable {
                onClick()
            }
            .padding(13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box {
            ProfileAvatar(
                avatarUrl = chat.avatarUrl ?: chat.otherUserAvatarUrl,
                fallback = chatDisplayName.take(1),
                size = 52
            )

            if (chat.type == "private" && chat.otherUserIsOnline == true) {
                Box(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .width(14.dp)
                        .height(14.dp)
                        .background(OnlineGreen, CircleShape)
                        .border(2.dp, SurfaceDark, CircleShape)
                )
            }
        }

        Spacer(Modifier.width(12.dp))

        Column(
            Modifier.weight(1f)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                VText(
                    chatDisplayName.ifBlank {
                        "گفتگوی خصوصی"
                    },
                    14,
                    modifier = Modifier.weight(1f, fill = false),
                    bold = true,
                    maxLines = 1
                )

                if (chat.type == "group") {
                    Box(
                        modifier = Modifier
                            .background(
                                GroupAccent.copy(alpha = 0.28f),
                                RoundedCornerShape(6.dp)
                            )
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    ) {
                        VText(
                            "گروه",
                            9,
                            color = Color(0xFF9FD3DE),
                            bold = true,
                            maxLines = 1
                        )
                    }
                }
            }

            Spacer(Modifier.height(5.dp))

            VText(
                preview,
                11,
                color = Muted,
                maxLines = 1
            )
        }

        Spacer(Modifier.width(8.dp))

        Column(
            horizontalAlignment = Alignment.End
        ) {
            VText(
                formatTime(chat.lastMessageAt),
                10,
                color = Muted
            )

            Spacer(Modifier.height(5.dp))

            if (chat.unreadCount > 0) {
                Box(
                    modifier = Modifier
                        .defaultMinSize(minWidth = 22.dp, minHeight = 22.dp)
                        .background(Color(0xFF080A09), CircleShape)
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                    contentAlignment = Alignment.Center
                ) {
                    VText(
                        if (chat.unreadCount > 99) "99+" else chat.unreadCount.toString(),
                        10,
                        color = Color.White,
                        bold = true
                    )
                }
            }
        }
    }
}

@Composable
private fun BottomNavigation(
    currentPage: String,
    onPage: (String) -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 10.dp)
            .background(SurfaceDark, RoundedCornerShape(50.dp))
            .padding(horizontal = 7.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        listOf("گفتگوها", "مخاطبین", "تنظیمات").forEach { page ->
            Box(
                Modifier
                    .weight(1f)
                    .background(
                        if (currentPage == page) Accent else Color.Transparent,
                        RoundedCornerShape(40.dp)
                    )
                    .clickable { onPage(page) }
                    .padding(vertical = 13.dp),
                contentAlignment = Alignment.Center
            ) {
                VText(
                    page,
                    12,
                    bold = currentPage == page,
                    color = if (currentPage == page) Color.White else Muted
                )
            }
        }
    }
}

@Composable
private fun NewChatScreen(
    token: String,
    onBack: () -> Unit,
    onCreated: (Int) -> Unit
) {
    var group by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var membersText by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }

    Column(
        Modifier
            .fillMaxSize()
            .padding(18.dp)
    ) {
        Header("گفتگوی جدید", onBack)

        Spacer(Modifier.height(20.dp))

        Row(
            Modifier
                .fillMaxWidth()
                .background(SurfaceDark, RoundedCornerShape(16.dp))
                .padding(5.dp)
        ) {
            listOf(false, true).forEach { isGroup ->

                Box(
                    Modifier
                        .weight(1f)
                        .background(
                            if (group == isGroup) Accent else Color.Transparent,
                            RoundedCornerShape(12.dp)
                        )
                        .clickable {
                            group = isGroup
                            error = ""
                        }
                        .padding(13.dp),
                    contentAlignment = Alignment.Center
                ) {
                    VText(
                        if (isGroup) "گروه" else "خصوصی",
                        13,
                        bold = group == isGroup
                    )
                }
            }
        }

        Spacer(Modifier.height(20.dp))

        if (group) {
            VText("نام گروه", 13, color = Muted)

            Spacer(Modifier.height(7.dp))

            VInput(title, { title = it }, "نام گروه را وارد کن")

            Spacer(Modifier.height(15.dp))

            VText("نام کاربری اعضا", 13, color = Muted)

            Spacer(Modifier.height(7.dp))

            VInput(
                membersText,
                { membersText = it },
                "مثلاً: user1, user2"
            )

            Spacer(Modifier.height(7.dp))

            VText(
                "نام‌های کاربری را با کاما جدا کن.",
                10,
                color = Muted
            )
        } else {
            VText("نام کاربری مخاطب", 13, color = Muted)

            Spacer(Modifier.height(7.dp))

            VInput(
                username,
                { username = it },
                "مثلاً: vyro_user"
            )
        }

        if (error.isNotBlank()) {
            Spacer(Modifier.height(12.dp))
            VText(error, 12, color = ErrorColor)
        }

        Spacer(Modifier.weight(1f))

        VButton(
            if (loading) {
                "در حال ساخت..."
            } else if (group) {
                "ساخت گروه"
            } else {
                "شروع گفتگو"
            },
            Modifier.fillMaxWidth()
        ) {
            if (loading) return@VButton

            error = ""

            if (group) {
                val members = membersText
                    .split(",")
                    .map { it.trim().removePrefix("@") }
                    .filter { it.isNotBlank() }
                    .distinct()

                if (title.isBlank()) {
                    error = "نام گروه را وارد کن."
                } else if (members.isEmpty()) {
                    error = "نام کاربری حداقل یک عضو را وارد کن."
                } else {
                    loading = true

                    ApiClient.createGroup(
                        token,
                        title,
                        members
                    ) { result ->
                        loading = false

                        result.onSuccess {
                            onCreated(it)
                        }

                        result.onFailure {
                            error = it.message ?: "ساخت گروه ناموفق بود"
                        }
                    }
                }
            } else {
                val target = username.trim().removePrefix("@")

                if (target.isBlank()) {
                    error = "نام کاربری را وارد کن."
                } else {
                    loading = true

                    ApiClient.createPrivateChat(
                        token,
                        target
                    ) { result ->
                        loading = false

                        result.onSuccess {
                            onCreated(it)
                        }

                        result.onFailure {
                            error = it.message ?: "ساخت گفتگو ناموفق بود"
                        }
                    }
                }
            }
        }
    }
}

private class PickedFile(
    val name: String,
    val mime: String,
    val bytes: ByteArray
)

// خواندن فایل انتخاب‌شده از سیستم (حداکثر ۲۵ مگابایت)
private fun readPickedFile(context: Context, uri: Uri): PickedFile? {
    return try {
        val resolver = context.contentResolver
        var name = "file"

        resolver.query(
            uri,
            arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(
                    android.provider.OpenableColumns.DISPLAY_NAME
                )
                if (index >= 0) {
                    cursor.getString(index)?.let { name = it }
                }
            }
        }

        val mime = resolver.getType(uri) ?: "application/octet-stream"
        val limit = ApiClient.MAX_ATTACHMENT_BYTES
        val output = java.io.ByteArrayOutputStream()

        val stream = resolver.openInputStream(uri) ?: return null

        stream.use { input ->
            val buffer = ByteArray(16 * 1024)
            var total = 0

            while (true) {
                val count = input.read(buffer)
                if (count < 0) break

                total += count
                if (total > limit) return null

                output.write(buffer, 0, count)
            }
        }

        PickedFile(name, mime, output.toByteArray())
    } catch (_: Exception) {
        null
    }
}

// کش حافظه‌ای کوچک تا با اسکرول، عکس‌ها دوباره دانلود نشوند
private val chatImageCache = android.util.LruCache<String, Bitmap>(24)

private fun resolveAttachmentUrl(fileUrl: String?): String? {
    if (fileUrl.isNullOrBlank()) return null

    return if (
        fileUrl.startsWith("http://") ||
        fileUrl.startsWith("https://")
    ) {
        fileUrl
    } else {
        API_BASE_URL + fileUrl.trimStart('/')
    }
}

// نمایش تصویر داخل پیام؛ با لمس، تمام‌صفحه باز می‌شود
@Composable
private fun ChatImage(url: String) {
    var bitmap by remember(url) { mutableStateOf<Bitmap?>(null) }
    var failed by remember(url) { mutableStateOf(false) }
    var showFull by remember { mutableStateOf(false) }

    LaunchedEffect(url) {
        bitmap = null
        failed = false

        val cached = chatImageCache.get(url)
        if (cached != null) {
            bitmap = cached
            return@LaunchedEffect
        }

        val loaded = withContext(Dispatchers.IO) {
            try {
                val connection = URL(url).openConnection()
                connection.connectTimeout = 15000
                connection.readTimeout = 30000

                val bytes = connection.getInputStream().use { it.readBytes() }

                val bounds = BitmapFactory.Options().apply {
                    inJustDecodeBounds = true
                }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)

                var sample = 1
                while (
                    bounds.outWidth / sample > 1600 ||
                    bounds.outHeight / sample > 1600
                ) {
                    sample *= 2
                }

                val options = BitmapFactory.Options().apply {
                    inSampleSize = sample
                }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
            } catch (_: Exception) {
                null
            }
        }

        if (loaded != null) chatImageCache.put(url, loaded)
        bitmap = loaded
        failed = loaded == null
    }

    val current = bitmap

    when {
        current != null -> {
            Image(
                bitmap = current.asImageBitmap(),
                contentDescription = "تصویر",
                modifier = Modifier
                    .widthIn(max = 240.dp)
                    .heightIn(max = 320.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { showFull = true },
                contentScale = ContentScale.Fit
            )
        }

        failed -> VText("📷 تصویر قابل نمایش نیست", 12, color = Muted)

        else -> Box(
            Modifier
                .size(width = 200.dp, height = 140.dp)
                .background(Color.Black.copy(alpha = .2f), RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                color = Accent,
                strokeWidth = 2.dp
            )
        }
    }

    if (showFull && current != null) {
        Dialog(onDismissRequest = { showFull = false }) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = .92f))
                    .clickable { showFull = false },
                contentAlignment = Alignment.Center
            ) {
                Image(
                    bitmap = current.asImageBitmap(),
                    contentDescription = "تصویر",
                    modifier = Modifier.fillMaxWidth(),
                    contentScale = ContentScale.Fit
                )
            }
        }
    }
}

// ردیف فایل داخل پیام؛ با لمس در برنامه یا مرورگر مناسب باز می‌شود
@Composable
private fun ChatFileRow(name: String, url: String) {
    val context = LocalContext.current

    Row(
        Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable {
                try {
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW, Uri.parse(url))
                    )
                } catch (_: Exception) {
                    Toast.makeText(
                        context,
                        "برنامه‌ای برای باز کردن این فایل پیدا نشد",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        VText("📎", 20)
        Spacer(Modifier.width(8.dp))
        VText(
            name.ifBlank { "فایل" },
            13,
            modifier = Modifier.widthIn(max = 200.dp),
            maxLines = 2
        )
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun ChatScreen(
    chat: ApiClient.ChatInfo,
    token: String,
    userId: Int,
    onBack: () -> Unit,
    onRefreshChats: () -> Unit,
    onOpenProfile: (String?) -> Unit,
    onOpenGroup: () -> Unit = {}
) {
    val messages = remember(chat.id) {
        mutableStateListOf<ApiClient.ChatMessage>()
    }

    val listState = rememberLazyListState()

    var input by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    var sending by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var requestRunning by remember { mutableStateOf(false) }

    var selectedMessage by remember {
        mutableStateOf<ApiClient.ChatMessage?>(null)
    }

    var showActions by remember { mutableStateOf(false) }
    var showEditDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }

    var editText by remember { mutableStateOf("") }
    var actionLoading by remember { mutableStateOf(false) }
    var deleteForEveryone by remember { mutableStateOf(false) }
    var showChatMenu by remember { mutableStateOf(false) }
    var searchMode by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showClearHistoryDialog by remember { mutableStateOf(false) }
    var showBlockDialog by remember { mutableStateOf(false) }
    var showLeaveGroupDialog by remember { mutableStateOf(false) }
    var menuBusy by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var groupAvatarUrl by remember(chat.id) {
        mutableStateOf(chat.avatarUrl)
    }
    var uploadingGroupAvatar by remember { mutableStateOf(false) }

    val groupCropLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { cropResult ->
        val uri = if (cropResult.resultCode == Activity.RESULT_OK) {
            cropResult.data?.let(UCrop::getOutput)
        } else null
        if (uri != null && chat.type == "group" && !uploadingGroupAvatar) {
            scope.launch {
                try {
                    val imageData = withContext(Dispatchers.IO) {
                        val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
                        val bytes = context.contentResolver.openInputStream(uri)
                            ?.use { it.readBytes() }
                            ?: throw Exception("خواندن تصویر ناموفق بود")
                        mime to bytes
                    }

                    if (imageData.second.size > 5 * 1024 * 1024) {
                        error = "حجم تصویر نباید بیشتر از ۵ مگابایت باشد."
                        return@launch
                    }

                    val mimeType = imageData.first.lowercase()
                    val extension = when (mimeType) {
                        "image/png" -> "png"
                        "image/webp" -> "webp"
                        "image/jpeg", "image/jpg" -> "jpg"
                        else -> {
                            error = "فرمت تصویر باید JPG، PNG یا WebP باشد."
                            return@launch
                        }
                    }

                    uploadingGroupAvatar = true
                    ApiClient.uploadGroupAvatar(
                        token,
                        chat.id,
                        "group_avatar.$extension",
                        mimeType,
                        imageData.second
                    ) { result ->
                        uploadingGroupAvatar = false
                        result.onSuccess {
                            groupAvatarUrl = it
                            onRefreshChats()
                        }
                        result.onFailure {
                            error = it.message ?: "آپلود عکس گروه ناموفق بود"
                        }
                    }
                } catch (e: Exception) {
                    error = e.message ?: "خواندن تصویر ناموفق بود"
                }
            }
        }
    }

    val groupAvatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { sourceUri: Uri? ->
        if (sourceUri != null && !uploadingGroupAvatar) {
            groupCropLauncher.launch(createSquareCropIntent(context, sourceUri))
        }
    }

    fun loadMessages() {
        if (requestRunning) return

        requestRunning = true
        error = ""

        ApiClient.getMessages(token, chat.id) { result ->
            requestRunning = false
            loading = false

            result.onSuccess { serverMessages ->
                messages.clear()
                messages.addAll(serverMessages)
                ApiClient.markRead(token, chat.id) {
                    onRefreshChats()
                }
            }

            result.onFailure {
                error = it.message ?: "دریافت پیام‌ها ناموفق بود"
            }
        }
    }

    var showAttachMenu by remember { mutableStateOf(false) }

    fun sendPickedFile(uri: Uri) {
        if (sending) return

        sending = true
        error = ""

        scope.launch {
            val picked = withContext(Dispatchers.IO) {
                readPickedFile(context, uri)
            }

            if (picked == null) {
                sending = false
                error = "خواندن فایل ناموفق بود یا حجم آن بیشتر از ۲۵ مگابایت است"
                return@launch
            }

            ApiClient.sendAttachment(
                token,
                chat.id,
                picked.name,
                picked.mime,
                picked.bytes
            ) { result ->
                sending = false

                result.onSuccess {
                    loadMessages()
                    onRefreshChats()
                }

                result.onFailure {
                    error = it.message ?: "ارسال فایل ناموفق بود"
                }
            }
        }
    }

    val chatImagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) sendPickedFile(uri)
    }

    val chatFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) sendPickedFile(uri)
    }

    LaunchedEffect(chat.id) {
        loadMessages()
    }

    LaunchedEffect(chat.id) {
        while (true) {
            delay(4000)
            loadMessages()
        }
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    if (showActions && selectedMessage != null) {
        val message = selectedMessage!!
        val mine = message.senderId == userId

        Dialog(
            onDismissRequest = {
                showActions = false
            }
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 270.dp),
                shape = RoundedCornerShape(20.dp),
                color = SurfaceDark
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    VText(
                        "عملیات پیام",
                        16,
                        bold = true
                    )

                    Spacer(Modifier.height(5.dp))

                    if (
                        mine &&
                        message.messageType == "text" &&
                        !message.isDeleted
                    ) {
                        TextButton(
                            onClick = {
                                editText = message.content
                                showActions = false
                                showEditDialog = true
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                localizedText("ویرایش پیام"),
                                color = Color.White
                            )
                        }
                    }

                    TextButton(
                        onClick = {
                            deleteForEveryone = false
                            showActions = false
                            showDeleteDialog = true
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            localizedText("حذف برای من"),
                            color = Color.White
                        )
                    }

                    if (mine && !message.isDeleted) {
                        TextButton(
                            onClick = {
                                deleteForEveryone = true
                                showActions = false
                                showDeleteDialog = true
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                localizedText("حذف برای همه"),
                                color = ErrorColor
                            )
                        }
                    }

                    TextButton(
                        onClick = {
                            showActions = false
                        },
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text(localizedText("بستن"), color = Muted)
                    }
                }
            }
        }
    }

    if (showEditDialog && selectedMessage != null) {
        Dialog(
            onDismissRequest = {
                if (!actionLoading) {
                    showEditDialog = false
                }
            }
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 290.dp),
                shape = RoundedCornerShape(20.dp),
                color = SurfaceDark
            ) {
                Column(
                    modifier = Modifier.padding(18.dp)
                ) {
                    VText(
                        "ویرایش پیام",
                        16,
                        bold = true
                    )

                    Spacer(Modifier.height(15.dp))

                    BasicTextField(
        cursorBrush = SolidColor(Color.White),
                        value = editText,
                        onValueChange = {
                            editText = it
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                SurfaceLight,
                                RoundedCornerShape(12.dp)
                            )
                            .padding(13.dp),
                        textStyle = TextStyle(
                            textDirection = androidx.compose.ui.text.style.TextDirection.ContentOrRtl,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Start,
                            color = Color.White,
                            fontSize = 14.sp
                        ),
                        decorationBox = { inner ->
                            Box {
                                if (editText.isEmpty()) {
                                    Text(
                                        localizedText("متن جدید پیام..."),
                                        color = Muted,
                                        fontSize = 13.sp
                                    )
                                }

                                inner()
                            }
                        }
                    )

                    Spacer(Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            enabled = !actionLoading,
                            onClick = {
                                showEditDialog = false
                            }
                        ) {
                            Text(localizedText("انصراف"), color = Muted)
                        }

                        TextButton(
                            enabled = !actionLoading &&
                                editText.trim().isNotEmpty(),
                            onClick = {
                                val message = selectedMessage
                                    ?: return@TextButton

                                val newContent = editText.trim()

                                actionLoading = true

                                ApiClient.editMessage(
                                    token,
                                    message.id,
                                    newContent
                                ) { result ->
                                    actionLoading = false

                                    result.onSuccess {
                                        showEditDialog = false
                                        selectedMessage = null
                                        loadMessages()
                                        onRefreshChats()
                                    }

                                    result.onFailure {
                                        error = it.message
                                            ?: "ویرایش پیام ناموفق بود"
                                    }
                                }
                            }
                        ) {
                            Text(
                                localizedText(
                                    if (actionLoading) "در حال ذخیره..." else "ذخیره"
                                ),
                                color = Accent
                            )
                        }
                    }
                }
            }
        }
    }

    if (showDeleteDialog && selectedMessage != null) {
        Dialog(
            onDismissRequest = {
                if (!actionLoading) {
                    showDeleteDialog = false
                }
            }
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 280.dp),
                shape = RoundedCornerShape(20.dp),
                color = SurfaceDark
            ) {
                Column(
                    modifier = Modifier.padding(18.dp)
                ) {
                    VText(
                        if (deleteForEveryone) {
                            "حذف برای همه"
                        } else {
                            "حذف برای من"
                        },
                        16,
                        bold = true
                    )

                    Spacer(Modifier.height(12.dp))

                    VText(
                        if (deleteForEveryone) {
                            "این پیام از گفتگوی تمام اعضا حذف می‌شود."
                        } else {
                            "این پیام فقط از گفتگوی شما حذف می‌شود."
                        },
                        12,
                        color = Muted
                    )

                    Spacer(Modifier.height(15.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            enabled = !actionLoading,
                            onClick = {
                                showDeleteDialog = false
                            }
                        ) {
                            Text(localizedText("انصراف"), color = Muted)
                        }

                        TextButton(
                            enabled = !actionLoading,
                            onClick = {
                                val message = selectedMessage
                                    ?: return@TextButton

                                actionLoading = true

                                ApiClient.deleteMessage(
                                    token,
                                    message.id,
                                    deleteForEveryone
                                ) { result ->
                                    actionLoading = false

                                    result.onSuccess {
                                        showDeleteDialog = false
                                        selectedMessage = null
                                        loadMessages()
                                        onRefreshChats()
                                    }

                                    result.onFailure {
                                        error = it.message
                                            ?: "حذف پیام ناموفق بود"
                                    }
                                }
                            }
                        ) {
                            Text(
                                localizedText(
                                    if (actionLoading) "در حال حذف..." else "حذف"
                                ),
                                color = ErrorColor
                            )
                        }
                    }
                }
            }
        }
    }

    if (showClearHistoryDialog) {
        AlertDialog(
            onDismissRequest = { if (!menuBusy) showClearHistoryDialog = false },
            containerColor = SurfaceDark,
            title = { Text("پاک‌کردن تاریخچه", color = Color.White) },
            text = { Text("تاریخچه این گفتگو فقط از حساب تو پاک می‌شود.", color = Muted) },
            confirmButton = {
                TextButton(enabled = !menuBusy, onClick = {
                    menuBusy = true
                    ApiClient.clearChatHistory(token, chat.id) { result ->
                        menuBusy = false
                        result.onSuccess {
                            showClearHistoryDialog = false
                            messages.clear()
                            searchQuery = ""
                            searchMode = false
                            onRefreshChats()
                        }
                        result.onFailure { error = it.message ?: "پاک‌کردن تاریخچه ناموفق بود" }
                    }
                }) { Text(if (menuBusy) "در حال انجام..." else "پاک‌کردن", color = ErrorColor) }
            },
            dismissButton = { TextButton(enabled = !menuBusy, onClick = { showClearHistoryDialog = false }) { Text("انصراف", color = Muted) } }
        )
    }

    if (showBlockDialog) {
        AlertDialog(
            onDismissRequest = { if (!menuBusy) showBlockDialog = false },
            containerColor = SurfaceDark,
            title = { Text("مسدودکردن کاربر", color = Color.White) },
            text = { Text("با مسدودکردن این کاربر، گفتگو را ترک می‌کنی و دیگر نمی‌توانی از این مسیر با او ارتباط بگیری.", color = Muted) },
            confirmButton = {
                TextButton(enabled = !menuBusy, onClick = {
                    val targetId = chat.otherUserId ?: 0
                    menuBusy = true
                    ApiClient.blockUser(token, targetId) { result ->
                        menuBusy = false
                        result.onSuccess {
                            showBlockDialog = false
                            onRefreshChats()
                            onBack()
                        }
                        result.onFailure { error = it.message ?: "مسدودکردن کاربر ناموفق بود" }
                    }
                }) { Text(if (menuBusy) "در حال انجام..." else "مسدودکردن", color = ErrorColor) }
            },
            dismissButton = { TextButton(enabled = !menuBusy, onClick = { showBlockDialog = false }) { Text("انصراف", color = Muted) } }
        )
    }

    if (showLeaveGroupDialog) {
        AlertDialog(
            onDismissRequest = { if (!menuBusy) showLeaveGroupDialog = false },
            containerColor = SurfaceDark,
            title = { Text("ترک گروه", color = Color.White) },
            text = { Text("مطمئنی می‌خواهی از این گروه خارج شوی؟", color = Muted) },
            confirmButton = {
                TextButton(enabled = !menuBusy, onClick = {
                    menuBusy = true
                    ApiClient.manageGroup(token, chat.id, "leave") { result ->
                        menuBusy = false
                        result.onSuccess {
                            showLeaveGroupDialog = false
                            onRefreshChats()
                            onBack()
                        }
                        result.onFailure { error = it.message ?: "خروج از گروه ناموفق بود" }
                    }
                }) { Text(if (menuBusy) "در حال خروج..." else "ترک گروه", color = ErrorColor) }
            },
            dismissButton = { TextButton(enabled = !menuBusy, onClick = { showLeaveGroupDialog = false }) { Text("انصراف", color = Muted) } }
        )
    }

    Column(
        Modifier
            .fillMaxSize()
            .imePadding()
            .padding(horizontal = 12.dp)
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 9.dp)
                .background(SurfaceDark, RoundedCornerShape(18.dp))
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            VText(
                if (activeLanguage == "fa") "›" else "‹",
                30,
                Modifier.clickable { onBack() },
                color = Muted
            )

            Spacer(Modifier.width(10.dp))

            Box(
                Modifier.clickable {
                    if (chat.type == "group") {
                        onOpenGroup()
                    } else {
                        onOpenProfile(chat.otherUserId?.toString())
                    }
                }
            ) {
                ProfileAvatar(
                    avatarUrl = groupAvatarUrl ?: chat.otherUserAvatarUrl,
                    fallback = (if (chat.type == "private") LocalContactNames.resolve(chat.otherUserId, chat.title) else chat.title).take(1),
                    size = 40
                )
            }

            Spacer(Modifier.width(10.dp))

            Column(
                Modifier
                    .weight(1f)
                    .clickable {
                        if (chat.type == "private") onOpenProfile(chat.otherUserId?.toString())
                        else onOpenGroup()
                    }
            ) {
                VText(
                    if (chat.type == "private") LocalContactNames.resolve(chat.otherUserId, chat.title) else chat.title,
                    14,
                    bold = true,
                    maxLines = 1
                )

                if (uploadingGroupAvatar) {
                    VText("در حال آپلود تصویر...", 10, color = Muted)
                } else if (chat.type == "group") {
                    VText(
                        if (activeLanguage == "en") "${chat.memberCount} members" else "${chat.memberCount} عضو",
                        10,
                        color = Muted
                    )
                } else {
                    if (chat.otherUserIsOnline == true) {
                        VText(
                            if (activeLanguage == "en") "Online" else "آنلاین",
                            10,
                            color = OnlineGreen,
                            maxLines = 1
                        )
                    } else {
                        VText(
                            presenceLabel(null, chat.otherUserLastSeen),
                            10,
                            color = Muted,
                            maxLines = 1
                        )
                    }
                }
            }

            Box {
                TextButton(onClick = { showChatMenu = true }) {
                    Text("⋮", color = Color.White, fontSize = 23.sp)
                }
                DropdownMenu(
                    expanded = showChatMenu,
                    onDismissRequest = { showChatMenu = false },
                    modifier = Modifier.background(SurfaceDark)
                ) {
                    DropdownMenuItem(
                        text = { Text("جست‌وجو در گفتگو", color = Color.White) },
                        onClick = { showChatMenu = false; searchMode = true }
                    )
                    DropdownMenuItem(
                        text = { Text("پاک‌کردن تاریخچه برای من", color = Color.White) },
                        onClick = { showChatMenu = false; showClearHistoryDialog = true }
                    )
                    if (chat.type != "private") {
                        DropdownMenuItem(
                            text = { Text("ترک گروه", color = ErrorColor) },
                            onClick = { showChatMenu = false; showLeaveGroupDialog = true }
                        )
                    }
                }
            }
        }

        if (searchMode) {
            Row(
                Modifier.fillMaxWidth().padding(bottom = 8.dp)
                    .background(SurfaceDark, RoundedCornerShape(14.dp)).padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BasicTextField(
        cursorBrush = SolidColor(Color.White),
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    textStyle = TextStyle(
                            textDirection = androidx.compose.ui.text.style.TextDirection.ContentOrRtl,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Start,color = Color.White, fontSize = 13.sp),
                    decorationBox = { inner ->
                        Box {
                            if (searchQuery.isEmpty()) Text("جست‌وجوی متن پیام...", color = Muted, fontSize = 12.sp)
                            inner()
                        }
                    }
                )
                TextButton(onClick = { searchQuery = ""; searchMode = false }) {
                    Text("بستن", color = Muted)
                }
            }
        }

        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            when {
                loading && messages.isEmpty() -> {
                    Box(
                        Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = Accent)
                    }
                }

                error.isNotBlank() && messages.isEmpty() -> {
                    Column(
                        Modifier
                            .fillMaxSize()
                            .padding(15.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        VText(error, 12, color = Muted)

                        Spacer(Modifier.height(12.dp))

                        VButton(
                            "تلاش دوباره",
                            Modifier.fillMaxWidth()
                        ) {
                            loadMessages()
                        }
                    }
                }

                messages.isEmpty() -> {
                    Box(
                        Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        VText(
                            "هنوز پیامی در این گفتگو نیست",
                            13,
                            color = Muted
                        )
                    }
                }

                else -> {
                    val visibleMessages = if (searchQuery.isBlank()) messages.toList() else
                        messages.filter { it.content.contains(searchQuery, ignoreCase = true) }
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(9.dp),
                        contentPadding = PaddingValues(vertical = 12.dp)
                    ) {
                        items(
                            visibleMessages,
                            key = { it.id }
                        ) { message ->
                            MessageBubble(
                                message = message,
                                mine = message.senderId == userId,
                                isGroup = chat.type == "group",
                                onLongPress = {
                                    if (!message.isDeleted) {
                                        selectedMessage = message
                                        showActions = true
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }

        if (error.isNotBlank() && messages.isNotEmpty()) {
            VText(error, 10, color = ErrorColor)
        }

        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, bottom = 9.dp)
                .heightIn(min = 58.dp)
                .background(SurfaceDark, RoundedCornerShape(26.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(40.dp)
                    .background(Accent, CircleShape)
                    .clickable {
                        val content = input.trim()

                        if (content.isNotBlank() && !sending) {
                            sending = true
                            error = ""

                            ApiClient.sendMessage(
                                token,
                                chat.id,
                                content
                            ) { result ->
                                sending = false

                                result.onSuccess {
                                    input = ""
                                    loadMessages()
                                    onRefreshChats()
                                }

                                result.onFailure {
                                    error = it.message
                                        ?: "ارسال پیام ناموفق بود"
                                }
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                VText("➤", 18)
            }

            Spacer(Modifier.width(10.dp))

            BasicTextField(
        cursorBrush = SolidColor(Color.White),
                value = input,
                onValueChange = { input = it },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 35.dp),
                textStyle = TextStyle(
                            textDirection = androidx.compose.ui.text.style.TextDirection.ContentOrRtl,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Start,
                    color = Color.White,
                    fontSize = 14.sp
                ),
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (input.isEmpty()) {
                            VText(
                                "پیامت رو بنویس...",
                                12,
                                color = Muted
                            )
                        }

                        inner()
                    }
                }
            )

            Spacer(Modifier.width(6.dp))

            Box {
                Box(
                    Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .clickable(enabled = !sending) {
                            showAttachMenu = true
                        },
                    contentAlignment = Alignment.Center
                ) {
                    VText("📎", 20)
                }

                DropdownMenu(
                    expanded = showAttachMenu,
                    onDismissRequest = { showAttachMenu = false },
                    modifier = Modifier.background(SurfaceDark)
                ) {
                    DropdownMenuItem(
                        text = { VText("📷 عکس", 14) },
                        onClick = {
                            showAttachMenu = false
                            chatImagePicker.launch("image/*")
                        }
                    )

                    DropdownMenuItem(
                        text = { VText("📎 فایل", 14) },
                        onClick = {
                            showAttachMenu = false
                            chatFilePicker.launch("*/*")
                        }
                    )
                }
            }

            if (sending) {
                Spacer(Modifier.width(8.dp))

                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    color = Accent,
                    strokeWidth = 2.dp
                )
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun MessageBubble(
    message: ApiClient.ChatMessage,
    mine: Boolean,
    isGroup: Boolean,
    onLongPress: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = if (mine) {
            Arrangement.Start
        } else {
            Arrangement.End
        }
    ) {
        Column(
            Modifier
                .widthIn(max = 290.dp)
                .wrapContentWidth()
                .background(
                    if (mine) OwnMessageColor else OtherMessageColor,
                    RoundedCornerShape(17.dp)
                )
                .combinedClickable(
                    onClick = {},
                    onLongClick = onLongPress
                )
                .padding(
                    horizontal = 13.dp,
                    vertical = 10.dp
                )
        ) {
            if (isGroup && !mine) {
                VText(
                    LocalContactNames.resolve(message.senderId, message.senderName),
                    10,
                    color = Color(0xFF9BC7AC),
                    bold = true
                )

                Spacer(Modifier.height(4.dp))
            }

            val attachmentUrl = resolveAttachmentUrl(message.fileUrl)

            when {
                !message.isDeleted &&
                    message.messageType == "image" &&
                    attachmentUrl != null ->
                    ChatImage(attachmentUrl)

                !message.isDeleted &&
                    message.messageType == "file" &&
                    attachmentUrl != null ->
                    ChatFileRow(message.content, attachmentUrl)

                else -> VText(
                    when {
                        message.isDeleted ->
                            "این پیام حذف شده است"

                        message.messageType == "image" ->
                            "📷 تصویر"

                        message.messageType == "file" ->
                            "📎 فایل"

                        else ->
                            message.content
                    },
                    14,
                    color = Color.White
                )
            }

            Spacer(Modifier.height(5.dp))

            Row(
                modifier = Modifier.align(Alignment.End),
                horizontalArrangement = Arrangement.End
            ) {
                if (message.isEdited && !message.isDeleted) {
                    VText(
                        "ویرایش‌شده · ",
                        9,
                        color = Color.White.copy(alpha = .7f)
                    )
                }

                VText(
                    formatTime(message.createdAt),
                    9,
                    color = Color.White.copy(alpha = .7f)
                )

                if (mine && message.receiptStatus != "none") {
                    Spacer(Modifier.width(4.dp))
                    VText(
                        if (message.receiptStatus == "read") "✓✓" else "✓",
                        10,
                        color = if (message.receiptStatus == "read") Color(0xFF75B99A) else Color.White.copy(alpha = .75f),
                        bold = true
                    )
                }
            }
        }
    }
}

@Composable
private fun ContactsScreen(
    token: String,
    onNewChat: () -> Unit,
    onOpenProfile: (String) -> Unit,
    onStartChat: (Int) -> Unit,
    onGroupCreated: (Int) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val contacts = remember { mutableStateListOf<DeviceContact>() }
    var matchedUsers by remember { mutableStateOf<Map<String, ApiClient.SearchUser>>(emptyMap()) }
    var query by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var syncing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var permissionDenied by remember { mutableStateOf(false) }
    val selectedUserIds = remember { mutableStateListOf<Int>() }
    var showGroupDialog by remember { mutableStateOf(false) }
    var groupTitle by remember { mutableStateOf("") }
    var creatingGroup by remember { mutableStateOf(false) }
    val contactsListState = rememberLazyListState()

    fun syncContacts() {
        if (syncing || token.isBlank()) return
        syncing = true
        loading = true
        error = ""

        scope.launch {
            val localContacts = withContext(Dispatchers.IO) {
                readDeviceContacts(context)
            }

            contacts.clear()
            contacts.addAll(localContacts)

            val matchablePhones = localContacts.mapNotNull { it.normalizedPhone }.distinct()

            if (matchablePhones.isEmpty()) {
                matchedUsers = emptyMap()
                LocalContactNames.update(context, emptyMap())
                syncing = false
                loading = false
                error = ""
                return@launch
            }

            ApiClient.matchContacts(
                token,
                matchablePhones
            ) { result ->
                syncing = false
                loading = false

                result.onSuccess { users ->
                    val localNamesByPhone = localContacts.mapNotNull { contact ->
                        contact.normalizedPhone?.let { it to contact.name }
                    }.toMap()

                    val namesByUserId = users.mapNotNull { user ->
                        val normalized = user.matchedPhone
                            ?.let { normalizePhoneForMatching(it) }
                        val localName = normalized?.let { localNamesByPhone[it] }
                        if (localName.isNullOrBlank()) null else user.id to localName
                    }.toMap()

                    LocalContactNames.update(context, namesByUserId)

                    matchedUsers = users.mapNotNull { user ->
                        user.matchedPhone
                            ?.let { normalizePhoneForMatching(it) }
                            ?.let { normalized -> normalized to user }
                    }.toMap()
                }

                result.onFailure {
                    error = it.message ?: "همگام‌سازی مخاطبین ناموفق بود"
                }
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        permissionDenied = !granted
        if (granted) syncContacts()
    }

    LaunchedEffect(token) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED

        if (granted) {
            syncContacts()
        } else {
            permissionLauncher.launch(Manifest.permission.READ_CONTACTS)
        }
    }

    // وقتی نتیجه‌ی تطبیق می‌رسد یا جست‌وجو عوض می‌شود، لیست از بالا شروع شود
    LaunchedEffect(matchedUsers, query) {
        contactsListState.scrollToItem(0)
    }

    val filteredContacts = contacts.filter { contact ->
        query.isBlank() ||
            contact.name.contains(query, ignoreCase = true) ||
            contact.phone.contains(query, ignoreCase = true) ||
            (contact.normalizedPhone?.contains(query, ignoreCase = true) == true)
    }

    val orderedContacts = filteredContacts.sortedBy { contact ->
        if (contact.normalizedPhone?.let { matchedUsers.containsKey(it) } == true) 0 else 1
    }

    if (showGroupDialog) {
        Dialog(
            onDismissRequest = {
                if (!creatingGroup) showGroupDialog = false
            }
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = SurfaceDark
            ) {
                Column(Modifier.padding(18.dp)) {
                    VText("نام گروه", 17, bold = true)
                    Spacer(Modifier.height(13.dp))
                    VInput(
                        groupTitle,
                        { groupTitle = it },
                        "نام گروه را وارد کن"
                    )
                    Spacer(Modifier.height(15.dp))
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(
                            enabled = !creatingGroup,
                            onClick = { showGroupDialog = false }
                        ) {
                            Text("انصراف", color = Muted)
                        }
                        TextButton(
                            enabled = !creatingGroup && groupTitle.isNotBlank(),
                            onClick = {
                                if (creatingGroup || groupTitle.isBlank()) return@TextButton
                                creatingGroup = true
                                error = ""
                                ApiClient.createGroupByIds(
                                    token,
                                    groupTitle.trim(),
                                    selectedUserIds.distinct()
                                ) { result ->
                                    creatingGroup = false
                                    result.onSuccess { chatId ->
                                        showGroupDialog = false
                                        groupTitle = ""
                                        selectedUserIds.clear()
                                        onGroupCreated(chatId)
                                    }
                                    result.onFailure {
                                        error = it.message ?: "ساخت گروه ناموفق بود"
                                    }
                                }
                            }
                        ) {
                            Text(
                                if (creatingGroup) "در حال ساخت..." else "ساخت گروه",
                                color = Accent
                            )
                        }
                    }
                }
            }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 18.dp)
            .padding(top = 18.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                VText("مخاطبین", 25, bold = true)
                Spacer(Modifier.height(5.dp))
                VText("تمام مخاطبین گوشی و اعضای VYRO", 12, color = Muted)
            }
            TextButton(
                enabled = !syncing,
                onClick = {
                    val granted = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.READ_CONTACTS
                    ) == PackageManager.PERMISSION_GRANTED
                    if (granted) syncContacts()
                    else permissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                }
            ) {
                Text("همگام‌سازی", color = Accent)
            }
        }

        Spacer(Modifier.height(14.dp))
        VInput(query, { query = it }, "جست‌وجوی نام یا شماره...")
        Spacer(Modifier.height(10.dp))

        if (selectedUserIds.isNotEmpty()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(SurfaceDark, RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                VText("${selectedUserIds.size} عضو انتخاب‌شده", 12, color = Muted)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { selectedUserIds.clear() }) {
                    Text("پاک‌کردن انتخاب", color = Muted)
                }
                TextButton(onClick = { showGroupDialog = true }) {
                    Text("ساخت گروه", color = Accent)
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        if (permissionDenied) {
            Box(
                Modifier.fillMaxWidth().weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    VText("برای نمایش دفترچه تلفن، دسترسی مخاطبین لازم است.", 13, color = Muted)
                    Spacer(Modifier.height(12.dp))
                    VButton("دادن دسترسی", Modifier.fillMaxWidth()) {
                        permissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                    }
                }
            }
        } else if (loading && contacts.isEmpty()) {
            Box(
                Modifier.fillMaxWidth().weight(1f),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = Accent)
            }
        } else if (contacts.isEmpty()) {
            Box(
                Modifier.fillMaxWidth().weight(1f),
                contentAlignment = Alignment.Center
            ) {
                VText(error.ifBlank { "مخاطبی در دفترچه تلفن پیدا نشد." }, 12, color = Muted)
            }
        } else if (filteredContacts.isEmpty()) {
            Box(
                Modifier.fillMaxWidth().weight(1f),
                contentAlignment = Alignment.Center
            ) {
                VText("نتیجه‌ای پیدا نشد", 13, color = Muted)
            }
        } else {
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                state = contactsListState,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                itemsIndexed(
                    orderedContacts,
                    key = { _, contact -> contact.normalizedPhone ?: contact.phone }
                ) { index, contact ->
                    val user = contact.normalizedPhone?.let { matchedUsers[it] }
                    val isSelected = user != null && selectedUserIds.contains(user.id)
                    val isMember = user != null
                    val previousIsMember = if (index > 0) {
                        orderedContacts[index - 1].normalizedPhone?.let { matchedUsers.containsKey(it) } == true
                    } else null
                    Column {
                        if (index == 0 || previousIsMember != isMember) {
                            VText(
                                if (isMember) "اعضای VYRO" else "دعوت به VYRO",
                                13,
                                color = if (isMember) Color(0xFF8BC7A8) else Muted,
                                bold = true
                            )
                            Spacer(Modifier.height(3.dp))
                        }
                        Row(
                        Modifier
                            .fillMaxWidth()
                            .background(SurfaceDark, RoundedCornerShape(16.dp))
                            .then(
                                if (user != null) {
                                    Modifier.clickable { onOpenProfile(user.id.toString()) }
                                } else {
                                    Modifier
                                }
                            )
                            .padding(horizontal = 11.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (user != null) {
                            Checkbox(
                                checked = isSelected,
                                onCheckedChange = { checked ->
                                    if (checked && !selectedUserIds.contains(user.id)) {
                                        selectedUserIds.add(user.id)
                                    } else if (!checked) {
                                        selectedUserIds.remove(user.id)
                                    }
                                },
                                colors = CheckboxDefaults.colors(
                                    checkedColor = Accent,
                                    uncheckedColor = Muted
                                )
                            )
                        } else {
                            Spacer(Modifier.width(8.dp))
                        }

                        ProfileAvatar(
                            avatarUrl = user?.avatarUrl,
                            fallback = contact.name.take(1),
                            size = 44
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            VText(contact.name, 13, bold = true, maxLines = 1)
                            Spacer(Modifier.height(3.dp))
                            VText(
                                if (user != null) {
                                    user.matchedPhone?.takeIf { it.isNotBlank() } ?: "عضو VYRO"
                                } else {
                                    contact.phone
                                },
                                10,
                                color = if (user != null) Color(0xFF8BC7A8) else Muted,
                                maxLines = 1
                            )
                        }

                        if (user != null) {
                            TextButton(
                                onClick = { onStartChat(user.id) }
                            ) {
                                Text("گفتگو", color = Accent)
                            }
                        } else {
                            TextButton(
                                onClick = {
                                    val body = "سلام! من از VYRO Chat استفاده می‌کنم. برای ارتباط راحت‌تر می‌تونی به ما بپیوندی.\nلینک دانلود رسمی VYRO Chat: (به‌زودی)"
                                    val smsIntent = Intent(Intent.ACTION_SENDTO).apply {
                                        data = Uri.parse("smsto:${contact.phone}")
                                        putExtra("sms_body", body)
                                    }
                                    try {
                                        context.startActivity(smsIntent)
                                    } catch (_: Exception) {
                                        Toast.makeText(
                                            context,
                                            "برنامه پیامک در دسترس نیست.",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            ) {
                                Text("دعوت", color = Accent)
                            }
                        }
                    }
                    }
                }
            }
        }

        if (error.isNotBlank() && contacts.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            VText(error, 10, color = ErrorColor)
        }
    }
}

@Composable
private fun PublicUserProfileScreen(
    token: String,
    userId: String,
    onBack: () -> Unit,
    onStartChat: (String) -> Unit
) {
    var profile by remember(userId) { mutableStateOf<ApiClient.PublicUserProfile?>(null) }
    var blocked by remember(userId) { mutableStateOf(false) }
    var blockBusy by remember(userId) { mutableStateOf(false) }
    var blockError by remember(userId) { mutableStateOf("") }
    var showBlockConfirm by remember(userId) { mutableStateOf(false) }
    var loading by remember(userId) { mutableStateOf(true) }
    var error by remember(userId) { mutableStateOf("") }

    LaunchedEffect(userId, token) {
        loading = true
        error = ""
        ApiClient.getPublicProfile(token, userId.toIntOrNull() ?: 0) { result ->
            loading = false
            result.onSuccess {
                profile = it
                blocked = it.isBlockedByMe
            }
            result.onFailure { error = it.message ?: "دریافت پروفایل ناموفق بود" }
        }
    }

    Column(
        Modifier.fillMaxSize().padding(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Header("پروفایل عمومی", onBack)
        Spacer(Modifier.height(28.dp))
        when {
            loading -> CircularProgressIndicator(color = Accent)
            error.isNotBlank() -> VText(error, 12, color = ErrorColor)
            profile != null -> {
                val item = profile!!
                val profileDisplayName = LocalContactNames.resolve(item.id, item.displayName)
                ProfileAvatar(item.avatarUrl, profileDisplayName.take(1), 112)
                Spacer(Modifier.height(15.dp))
                VText(profileDisplayName, 21, bold = true)
                Spacer(Modifier.height(24.dp))
                if (!item.phone.isNullOrBlank()) {
                    ProfileInfoRow("شماره تلفن", item.phone!!)
                    Spacer(Modifier.height(10.dp))
                }
                if (!item.bio.isNullOrBlank()) {
                    ProfileInfoRow("درباره من", item.bio!!)
                }
                Spacer(Modifier.weight(1f))
                if (blocked) {
                    VText("این کاربر را مسدود کرده‌ای", 12, color = Muted)
                    Spacer(Modifier.height(8.dp))
                }
                VButton("شروع گفتگو با این کاربر", Modifier.fillMaxWidth()) {
                    onStartChat(userId)
                }
                if (blockError.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    VText(blockError, 11, color = ErrorColor)
                }
                TextButton(
                    enabled = !blockBusy,
                    onClick = {
                        blockError = ""
                        if (blocked) {
                            blockBusy = true
                            ApiClient.unblockUser(token, item.id) { r ->
                                blockBusy = false
                                r.onSuccess { blocked = false }
                                r.onFailure {
                                    blockError = it.message ?: "رفع مسدودی ناموفق بود"
                                }
                            }
                        } else {
                            showBlockConfirm = true
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        if (blocked) "رفع مسدودی" else "مسدود کردن کاربر",
                        color = if (blocked) Accent else ErrorColor
                    )
                }

                if (showBlockConfirm) {
                    AlertDialog(
                        onDismissRequest = { if (!blockBusy) showBlockConfirm = false },
                        containerColor = SurfaceDark,
                        title = { Text("مسدود کردن کاربر", color = Color.White) },
                        text = {
                            Text(
                                "این کاربر دیگه نمی‌تونه به تو پیام بده و تو هم نمی‌تونی به اون پیام بدی. هر وقت خواستی از همین صفحه رفع مسدودی می‌کنی.",
                                color = Muted
                            )
                        },
                        confirmButton = {
                            TextButton(
                                enabled = !blockBusy,
                                onClick = {
                                    blockBusy = true
                                    ApiClient.blockUser(token, item.id) { r ->
                                        blockBusy = false
                                        showBlockConfirm = false
                                        r.onSuccess { blocked = true }
                                        r.onFailure {
                                            blockError = it.message ?: "مسدود کردن کاربر ناموفق بود"
                                        }
                                    }
                                }
                            ) {
                                Text(
                                    if (blockBusy) "در حال انجام..." else "مسدود کن",
                                    color = ErrorColor
                                )
                            }
                        },
                        dismissButton = {
                            TextButton(
                                enabled = !blockBusy,
                                onClick = { showBlockConfirm = false }
                            ) {
                                Text("انصراف", color = Muted)
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun GroupInputField(
    value: String,
    onChange: (String) -> Unit,
    hint: String,
    singleLine: Boolean = true
) {
    BasicTextField(
        cursorBrush = SolidColor(Color.White),
        value = value,
        onValueChange = onChange,
        singleLine = singleLine,
        modifier = Modifier
            .fillMaxWidth()
            .background(SurfaceLight, RoundedCornerShape(12.dp))
            .padding(13.dp),
        textStyle = TextStyle(
                            textDirection = androidx.compose.ui.text.style.TextDirection.ContentOrRtl,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Start,
            color = Color.White,
            fontSize = 14.sp
        ),
        decorationBox = { inner ->
            Box {
                if (value.isEmpty()) {
                    Text(
                        localizedText(hint),
                        color = Muted,
                        fontSize = 13.sp
                    )
                }
                inner()
            }
        }
    )
}

@Composable
private fun GroupInfoScreen(
    token: String,
    chat: ApiClient.ChatInfo,
    myUserId: Int,
    onBack: () -> Unit,
    onLeft: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var group by remember(chat.id) { mutableStateOf<ApiClient.GroupInfo?>(null) }
    var loading by remember(chat.id) { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }

    var showEdit by remember { mutableStateOf(false) }
    var editTitle by remember { mutableStateOf("") }
    var editDescription by remember { mutableStateOf("") }
    var showAdd by remember { mutableStateOf(false) }
    var addPhone by remember { mutableStateOf("") }
    var selectedMember by remember { mutableStateOf<ApiClient.GroupMember?>(null) }
    var showLeave by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }

    fun load() {
        ApiClient.getGroup(token, chat.id) { result ->
            loading = false
            result.onSuccess {
                group = it
                error = ""
            }
            result.onFailure {
                error = it.message ?: "دریافت اطلاعات گروه ناموفق بود"
            }
        }
    }

    fun manage(
        action: String,
        fields: Map<String, Any> = emptyMap(),
        onDone: () -> Unit = {}
    ) {
        if (busy) return
        busy = true
        error = ""
        ApiClient.manageGroup(token, chat.id, action, fields) { result ->
            busy = false
            result.onSuccess { onDone() }
            result.onFailure {
                error = it.message ?: "عملیات ناموفق بود"
            }
        }
    }

    LaunchedEffect(chat.id) { load() }

    val groupInfoCropLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { cropResult ->
        val uri = if (cropResult.resultCode == Activity.RESULT_OK) {
            cropResult.data?.let(UCrop::getOutput)
        } else null
        if (uri != null && !busy) {
            scope.launch {
                try {
                    val imageData = withContext(Dispatchers.IO) {
                        val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
                        val bytes = context.contentResolver.openInputStream(uri)
                            ?.use { it.readBytes() }
                            ?: throw Exception("خواندن تصویر ناموفق بود")
                        mime to bytes
                    }

                    if (imageData.second.size > 5 * 1024 * 1024) {
                        error = "حجم تصویر نباید بیشتر از ۵ مگابایت باشد."
                        return@launch
                    }

                    val mimeType = imageData.first.lowercase()
                    val extension = when (mimeType) {
                        "image/png" -> "png"
                        "image/webp" -> "webp"
                        "image/jpeg", "image/jpg" -> "jpg"
                        else -> {
                            error = "فرمت تصویر باید JPG، PNG یا WebP باشد."
                            return@launch
                        }
                    }

                    busy = true
                    error = ""
                    ApiClient.uploadGroupAvatar(
                        token,
                        chat.id,
                        "group_avatar.$extension",
                        mimeType,
                        imageData.second
                    ) { result ->
                        busy = false
                        result.onSuccess { load() }
                        result.onFailure {
                            error = it.message ?: "آپلود عکس گروه ناموفق بود"
                        }
                    }
                } catch (e: Exception) {
                    error = e.message ?: "خواندن تصویر ناموفق بود"
                }
            }
        }
    }

    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { sourceUri: Uri? ->
        if (sourceUri != null && !busy) {
            groupInfoCropLauncher.launch(createSquareCropIntent(context, sourceUri))
        }
    }

    val info = group
    val isOwner = info?.myRole == "owner"
    val canManage = isOwner || info?.myRole == "admin"

    Column(
        Modifier
            .fillMaxSize()
            .padding(18.dp)
    ) {
        Header("اطلاعات گروه", onBack)
        Spacer(Modifier.height(12.dp))

        when {
            loading -> {
                Box(
                    Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = Accent)
                }
            }

            info == null -> {
                VText(error.ifBlank { "اطلاعات گروه در دسترس نیست" }, 12, color = ErrorColor)
                Spacer(Modifier.height(14.dp))
                VButton("تلاش دوباره", Modifier.fillMaxWidth()) {
                    loading = true
                    load()
                }
            }

            else -> {
                LazyColumn(Modifier.fillMaxSize()) {
                    item {
                        Column(
                            Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(contentAlignment = Alignment.BottomEnd) {
                                ProfileAvatar(
                                    avatarUrl = info.avatarUrl,
                                    fallback = info.title.take(1),
                                    size = 104
                                )

                                if (canManage) {
                                    Box(
                                        Modifier
                                            .size(34.dp)
                                            .background(Accent, CircleShape)
                                            .clickable { if (!busy) avatarPicker.launch("image/*") },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        VText(if (busy) "..." else "＋", 21, bold = true)
                                    }
                                }
                            }

                            if (canManage) {
                                Spacer(Modifier.height(9.dp))
                                VText(
                                    if (busy) "در حال آپلود تصویر..." else "برای تغییر عکس پروفایل لمس کن",
                                    11,
                                    color = Muted
                                )
                            }

                            Spacer(Modifier.height(12.dp))
                            VText(info.title, 21, bold = true)
                            Spacer(Modifier.height(4.dp))
                            VText(
                                if (activeLanguage == "en") "${info.members.size} members"
                                else "${info.members.size} عضو",
                                11,
                                color = Muted
                            )
                            Spacer(Modifier.height(18.dp))
                        }

                        if (!info.description.isNullOrBlank()) {
                            ProfileInfoRow("توضیحات", info.description)
                        }

                        if (error.isNotBlank()) {
                            VText(error, 11, color = ErrorColor)
                            Spacer(Modifier.height(8.dp))
                        }

                        if (canManage) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                VButton("ویرایش اطلاعات", Modifier.weight(1f)) {
                                    editTitle = info.title
                                    editDescription = info.description ?: ""
                                    showEdit = true
                                }
                                VButton("افزودن عضو", Modifier.weight(1f)) {
                                    addPhone = ""
                                    error = ""
                                    showAdd = true
                                }
                            }
                            Spacer(Modifier.height(16.dp))
                        }

                        VText("اعضا", 14, bold = true)
                        Spacer(Modifier.height(8.dp))
                    }

                    items(info.members) { member ->
                        val tappable = canManage &&
                            member.id != myUserId &&
                            member.role != "owner" &&
                            (isOwner || member.role == "member")

                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp)
                                .background(SurfaceDark, RoundedCornerShape(15.dp))
                                .clickable(enabled = tappable) {
                                    error = ""
                                    selectedMember = member
                                }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ProfileAvatar(
                                avatarUrl = member.avatarUrl,
                                fallback = member.displayName.take(1),
                                size = 40
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                VText(
                                    LocalContactNames.resolve(member.id, member.displayName) + if (member.id == myUserId) " (شما)" else "",
                                    14,
                                    bold = true,
                                    maxLines = 1
                                )
                            }
                            when (member.role) {
                                "owner" -> VText("مالک", 11, color = Accent)
                                "admin" -> VText("مدیر", 11, color = Accent)
                            }
                        }
                    }

                    item {
                        Spacer(Modifier.height(14.dp))
                        TextButton(
                            onClick = { showLeave = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(localizedText("خروج از گروه"), color = ErrorColor)
                        }
                        if (isOwner) {
                            TextButton(
                                onClick = { showDelete = true },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(localizedText("حذف گروه"), color = ErrorColor)
                            }
                        }
                        Spacer(Modifier.height(20.dp))
                    }
                }
            }
        }
    }

    // ---------- ویرایش نام و توضیحات ----------
    if (showEdit) {
        Dialog(onDismissRequest = { if (!busy) showEdit = false }) {
            Surface(
                modifier = Modifier.fillMaxWidth().widthIn(max = 290.dp),
                shape = RoundedCornerShape(20.dp),
                color = SurfaceDark
            ) {
                Column(Modifier.padding(18.dp)) {
                    VText("ویرایش اطلاعات گروه", 16, bold = true)
                    Spacer(Modifier.height(15.dp))
                    GroupInputField(editTitle, { editTitle = it }, "نام گروه")
                    Spacer(Modifier.height(10.dp))
                    GroupInputField(editDescription, { editDescription = it }, "توضیحات (اختیاری)", false)
                    Spacer(Modifier.height(16.dp))
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(enabled = !busy, onClick = { showEdit = false }) {
                            Text(localizedText("انصراف"), color = Muted)
                        }
                        TextButton(
                            enabled = !busy && editTitle.trim().isNotEmpty(),
                            onClick = {
                                manage(
                                    "update_info",
                                    mapOf(
                                        "title" to editTitle.trim(),
                                        "description" to editDescription.trim()
                                    )
                                ) {
                                    showEdit = false
                                    load()
                                }
                            }
                        ) {
                            Text(localizedText("ذخیره"), color = Accent)
                        }
                    }
                }
            }
        }
    }

    // ---------- افزودن عضو با شماره موبایل ----------
    if (showAdd) {
        Dialog(onDismissRequest = { if (!busy) showAdd = false }) {
            Surface(
                modifier = Modifier.fillMaxWidth().widthIn(max = 290.dp),
                shape = RoundedCornerShape(20.dp),
                color = SurfaceDark
            ) {
                Column(Modifier.padding(18.dp)) {
                    VText("افزودن عضو", 16, bold = true)
                    Spacer(Modifier.height(15.dp))
                    GroupInputField(addPhone, { addPhone = it }, "شماره موبایل کاربر")
                    if (error.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        VText(error, 11, color = ErrorColor)
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(enabled = !busy, onClick = { showAdd = false }) {
                            Text(localizedText("انصراف"), color = Muted)
                        }
                        TextButton(
                            enabled = !busy && addPhone.trim().isNotEmpty(),
                            onClick = {
                                busy = true
                                error = ""
                                ApiClient.searchUsers(token, addPhone.trim()) { result ->
                                    busy = false
                                    result.onSuccess { users ->
                                        val user = users.firstOrNull()
                                        if (user == null) {
                                            error = "کاربری با این شماره پیدا نشد"
                                        } else {
                                            manage(
                                                "add_members",
                                                mapOf("member_ids" to listOf(user.id))
                                            ) {
                                                showAdd = false
                                                load()
                                            }
                                        }
                                    }
                                    result.onFailure {
                                        error = it.message ?: "جستجوی کاربر ناموفق بود"
                                    }
                                }
                            }
                        ) {
                            Text(localizedText("افزودن"), color = Accent)
                        }
                    }
                }
            }
        }
    }

    // ---------- عملیات روی یک عضو ----------
    val member = selectedMember
    if (member != null) {
        Dialog(onDismissRequest = { if (!busy) selectedMember = null }) {
            Surface(
                modifier = Modifier.fillMaxWidth().widthIn(max = 290.dp),
                shape = RoundedCornerShape(20.dp),
                color = SurfaceDark
            ) {
                Column(Modifier.padding(18.dp)) {
                    VText(LocalContactNames.resolve(member.id, member.displayName), 16, bold = true, maxLines = 1)
                    Spacer(Modifier.height(8.dp))

                    if (isOwner && member.role == "member") {
                        TextButton(
                            enabled = !busy,
                            onClick = {
                                manage("set_admin", mapOf("user_id" to member.id)) {
                                    selectedMember = null
                                    load()
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(localizedText("ارتقا به مدیر"), color = Color.White)
                        }
                    }

                    if (isOwner && member.role == "admin") {
                        TextButton(
                            enabled = !busy,
                            onClick = {
                                manage("remove_admin", mapOf("user_id" to member.id)) {
                                    selectedMember = null
                                    load()
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(localizedText("عزل از مدیری"), color = Color.White)
                        }
                    }

                    TextButton(
                        enabled = !busy,
                        onClick = {
                            manage("remove_member", mapOf("user_id" to member.id)) {
                                selectedMember = null
                                load()
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(localizedText("حذف از گروه"), color = ErrorColor)
                    }

                    if (error.isNotBlank()) {
                        VText(error, 11, color = ErrorColor)
                    }

                    TextButton(
                        onClick = { selectedMember = null },
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text(localizedText("بستن"), color = Muted)
                    }
                }
            }
        }
    }

    // ---------- خروج از گروه ----------
    if (showLeave) {
        Dialog(onDismissRequest = { if (!busy) showLeave = false }) {
            Surface(
                modifier = Modifier.fillMaxWidth().widthIn(max = 290.dp),
                shape = RoundedCornerShape(20.dp),
                color = SurfaceDark
            ) {
                Column(Modifier.padding(18.dp)) {
                    VText("خروج از گروه", 16, bold = true)
                    Spacer(Modifier.height(10.dp))
                    VText("مطمئنی می‌خوای از این گروه خارج بشی؟", 13, color = Muted)
                    Spacer(Modifier.height(16.dp))
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(enabled = !busy, onClick = { showLeave = false }) {
                            Text(localizedText("انصراف"), color = Muted)
                        }
                        TextButton(
                            enabled = !busy,
                            onClick = { manage("leave") { onLeft() } }
                        ) {
                            Text(localizedText("خروج"), color = ErrorColor)
                        }
                    }
                }
            }
        }
    }

    // ---------- حذف گروه (فقط مالک) ----------
    if (showDelete) {
        Dialog(onDismissRequest = { if (!busy) showDelete = false }) {
            Surface(
                modifier = Modifier.fillMaxWidth().widthIn(max = 290.dp),
                shape = RoundedCornerShape(20.dp),
                color = SurfaceDark
            ) {
                Column(Modifier.padding(18.dp)) {
                    VText("حذف گروه", 16, bold = true)
                    Spacer(Modifier.height(10.dp))
                    VText("گروه برای همه‌ی اعضا حذف می‌شه و برنمی‌گرده. مطمئنی؟", 13, color = Muted)
                    Spacer(Modifier.height(16.dp))
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(enabled = !busy, onClick = { showDelete = false }) {
                            Text(localizedText("انصراف"), color = Muted)
                        }
                        TextButton(
                            enabled = !busy,
                            onClick = { manage("delete") { onLeft() } }
                        ) {
                            Text(localizedText("حذف"), color = ErrorColor)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsNavigation(
    settingsPage: String,
    onOpen: (String) -> Unit,
    onBack: () -> Unit,
    displayName: String,
    username: String,
    userId: Int,
    token: String,
    language: String,
    onLanguageChange: (String) -> Unit,
    onProfileUpdated: (ApiClient.UserProfile) -> Unit,
    onLogout: () -> Unit
) {
    when (settingsPage) {
        "اصلی" -> SettingsScreen(
            onOpen = onOpen
        )

        "حساب کاربری" -> AccountScreen(
            token = token,
            displayName = displayName,
            username = username,
            onProfileUpdated = onProfileUpdated,
            onBack = onBack,
            onLogout = onLogout
        )

        "حریم خصوصی و امنیت" -> SyncedSettingsScreen(
            token = token,
            title = "حریم خصوصی و امنیت",
            onBack = onBack,
            privacyMode = true
        )

        "گفتگوها" -> SyncedSettingsScreen(
            token = token,
            title = "گفتگوها",
            onBack = onBack,
            privacyMode = false
        )

        "زبان" -> LanguageSettingsScreen(
            language = language,
            onLanguageChange = onLanguageChange,
            onBack = onBack
        )

        "درباره وایرو" -> InformationSettingsScreen(
            title = "درباره VYRO",
            description = "VYRO Chat",
            details = listOf(
                "ارتباط ساده، سریع و امن",
                "محصولی از مجموعه VYRO"
            ),
            onBack = onBack
        )

        else -> SettingsScreen(
            onOpen = onOpen
        )
    }
}

@Composable
private fun PrivacyVisibilityRow(
    label: String,
    selected: String,
    onSelect: (String) -> Unit
) {
    val options = listOf(
        "nobody" to "هیچ‌کس",
        "contacts" to "مخاطبین",
        "everyone" to "همه"
    )
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp)
            .background(SurfaceDark, RoundedCornerShape(15.dp))
            .padding(horizontal = 12.dp, vertical = 11.dp)
    ) {
        VText(label, 13, bold = true)
        Spacer(Modifier.height(9.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            options.forEach { (value, title) ->
                Box(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected == value) Accent else SurfaceLight)
                        .clickable { if (selected != value) onSelect(value) }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    VText(
                        title,
                        11,
                        color = Color.White,
                        bold = selected == value
                    )
                }
            }
        }
    }
}

@Composable
private fun SyncedSettingsScreen(
    token: String,
    title: String,
    onBack: () -> Unit,
    privacyMode: Boolean
) {
    val context = LocalContext.current
    var settings by remember { mutableStateOf(ApiClient.UserSettings()) }
    var loading by remember { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }

    fun persist(next: ApiClient.UserSettings) {
        settings = next
        saving = true
        ApiClient.updateUserSettings(token, next) { result ->
            saving = false
            result.onFailure {
                error = "ذخیره آنلاین انجام نشد؛ تغییرات روی این دستگاه باقی ماند."
                context.getSharedPreferences("vyro_settings", Context.MODE_PRIVATE)
                    .edit().putString("pending_settings", JSONObject()
                        .put("online_visibility", next.onlineVisibility)
                        .put("last_seen_visibility", next.lastSeenVisibility)
                        .put("avatar_visibility", next.avatarVisibility)
                        .put("phone_visibility", next.phoneVisibility)
                        .put("bio_visibility", next.bioVisibility)
                        .put("online_visible", next.onlineVisible)
                        .put("last_seen_visible", next.lastSeenVisible)
                        .put("avatar_visible", next.avatarVisible)
                        .put("phone_visible", next.phoneVisible)
                        .put("auto_download_media", next.autoDownloadMedia)
                        .put("save_received_media", next.saveReceivedMedia)
                        .put("confirm_delete_chat", next.confirmDeleteChat)
                        .toString()).apply()
            }
            result.onSuccess {
                error = ""
                context.getSharedPreferences("vyro_settings", Context.MODE_PRIVATE)
                    .edit().remove("pending_settings").apply()
            }
        }
    }

    LaunchedEffect(token) {
        val prefs = context.getSharedPreferences("vyro_settings", Context.MODE_PRIVATE)
        val pending = prefs.getString("pending_settings", null)
        if (!pending.isNullOrBlank()) {
            try {
                val json = JSONObject(pending)
                val queued = ApiClient.UserSettings(
                    onlineVisible = json.optString("online_visibility", if (json.optBoolean("online_visible", true)) "everyone" else "nobody") != "nobody",
                    lastSeenVisible = json.optString("last_seen_visibility", if (json.optBoolean("last_seen_visible", true)) "everyone" else "nobody") != "nobody",
                    avatarVisible = json.optString("avatar_visibility", if (json.optBoolean("avatar_visible", true)) "everyone" else "nobody") != "nobody",
                    phoneVisible = json.optString("phone_visibility", if (json.optBoolean("phone_visible", false)) "everyone" else "nobody") != "nobody",
                    onlineVisibility = json.optString("online_visibility", if (json.optBoolean("online_visible", true)) "everyone" else "nobody"),
                    lastSeenVisibility = json.optString("last_seen_visibility", if (json.optBoolean("last_seen_visible", true)) "everyone" else "nobody"),
                    avatarVisibility = json.optString("avatar_visibility", if (json.optBoolean("avatar_visible", true)) "everyone" else "nobody"),
                    phoneVisibility = json.optString("phone_visibility", if (json.optBoolean("phone_visible", false)) "everyone" else "nobody"),
                    bioVisibility = json.optString("bio_visibility", "everyone"),
                    autoDownloadMedia = json.optBoolean("auto_download_media", true),
                    saveReceivedMedia = json.optBoolean("save_received_media", false),
                    confirmDeleteChat = json.optBoolean("confirm_delete_chat", true)
                )
                ApiClient.updateUserSettings(token, queued) { result ->
                    if (result.isSuccess) prefs.edit().remove("pending_settings").apply()
                }
            } catch (_: Exception) { }
        }
        ApiClient.getUserSettings(token) { result ->
            loading = false
            result.onSuccess { settings = it }
            result.onFailure { error = "دریافت تنظیمات از سرور ناموفق بود." }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(18.dp)
    ) {
        Header(title, onBack)
        Spacer(Modifier.height(18.dp))
        if (loading) {
            VText("در حال دریافت تنظیمات...", 13, color = Muted)
        } else {
            if (privacyMode) {
                VText("مشخص کن چه کسانی به اطلاعات پروفایلت دسترسی داشته باشند.", 12, color = Muted)
                Spacer(Modifier.height(8.dp))
                val privacyRows = listOf(
                    Triple("نمایش آنلاین بودن", settings.onlineVisibility, { v: String -> settings.copy(onlineVisibility = v, onlineVisible = v != "nobody") }),
                    Triple("نمایش آخرین بازدید", settings.lastSeenVisibility, { v: String -> settings.copy(lastSeenVisibility = v, lastSeenVisible = v != "nobody") }),
                    Triple("نمایش تصویر پروفایل", settings.avatarVisibility, { v: String -> settings.copy(avatarVisibility = v, avatarVisible = v != "nobody") }),
                    Triple("نمایش شماره موبایل", settings.phoneVisibility, { v: String -> settings.copy(phoneVisibility = v, phoneVisible = v != "nobody") }),
                    Triple("نمایش درباره من", settings.bioVisibility, { v: String -> settings.copy(bioVisibility = v) })
                )
                privacyRows.forEach { (label, selected, makeNext) ->
                    PrivacyVisibilityRow(
                        label = label,
                        selected = selected,
                        onSelect = { persist(makeNext(it)) }
                    )
                }
            } else {
                val rows = listOf(
                    Triple("دانلود خودکار رسانه‌ها", settings.autoDownloadMedia, { v: Boolean -> settings.copy(autoDownloadMedia = v) }),
                    Triple("ذخیره رسانه‌های دریافتی", settings.saveReceivedMedia, { v: Boolean -> settings.copy(saveReceivedMedia = v) }),
                    Triple("تأیید پیش از حذف گفتگو", settings.confirmDeleteChat, { v: Boolean -> settings.copy(confirmDeleteChat = v) })
                )
            rows.forEach { (label, checked, makeNext) ->
                Row(
                    Modifier.fillMaxWidth()
                        .padding(vertical = 6.dp)
                        .background(SurfaceDark, RoundedCornerShape(15.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    VText(label, 13, Modifier.weight(1f))
                    Switch(
                        checked = checked,
                        onCheckedChange = { persist(makeNext(it)) }
                    )
                }
            }
            }
        }
        if (saving) VText("در حال ذخیره...", 11, color = Muted)
        if (error.isNotBlank()) VText(error, 11, color = ErrorColor)
    }
}

@Composable
private fun LanguageSettingsScreen(
    language: String,
    onLanguageChange: (String) -> Unit,
    onBack: () -> Unit
) {
    Column(Modifier.fillMaxSize().padding(18.dp)) {
        Header("زبان برنامه", onBack)
        Spacer(Modifier.height(22.dp))
        VText("زبان موردنظر را انتخاب کن", 14, color = Muted)
        Spacer(Modifier.height(15.dp))
        listOf("fa" to "فارسی", "en" to "English").forEach { (code, title) ->
            Row(
                Modifier.fillMaxWidth()
                    .padding(bottom = 10.dp)
                    .background(SurfaceDark, RoundedCornerShape(16.dp))
                    .clickable { onLanguageChange(code) }
                    .padding(17.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                VText(title, 14, Modifier.weight(1f), bold = language == code)
                if (language == code) VText("✓", 18, color = Accent, bold = true)
            }
        }
    }
}

@Composable
private fun SettingsScreen(
    onOpen: (String) -> Unit
) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(18.dp)
    ) {
        VText(
            "تنظیمات",
            25,
            bold = true
        )

        Spacer(Modifier.height(7.dp))

        VText(
            "مدیریت حساب و تنظیمات برنامه",
            12,
            color = Muted
        )

        Spacer(Modifier.height(22.dp))

        listOf(
            "حساب کاربری",
            "حریم خصوصی و امنیت",
            "گفتگوها",
            "زبان",
            "درباره وایرو"
        ).forEach { title ->
            SettingsRow(title) {
                onOpen(title)
            }

            Spacer(Modifier.height(9.dp))
        }
    }
}

@Composable
private fun AccountScreen(
    token: String,
    displayName: String,
    username: String,
    onProfileUpdated: (ApiClient.UserProfile) -> Unit,
    onBack: () -> Unit,
    onLogout: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var nameInput by remember { mutableStateOf(displayName) }
    var phoneInput by remember { mutableStateOf("") }
    var bioInput by remember { mutableStateOf("") }
    var avatarUrl by remember { mutableStateOf<String?>(null) }

    var loading by remember { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var uploading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var successMessage by remember { mutableStateOf("") }

    fun applyProfile(profile: ApiClient.UserProfile) {
        nameInput = profile.displayName
        phoneInput = profile.phone ?: ""
        bioInput = profile.bio ?: ""
        avatarUrl = profile.avatarUrl
    }

    LaunchedEffect(token) {
        loading = true
        error = ""

        ApiClient.getProfile(token) { result ->
            loading = false

            result.onSuccess { profile ->
                applyProfile(profile)
            }

            result.onFailure {
                error = it.message ?: "دریافت پروفایل ناموفق بود"
            }
        }
    }

    val profileCropLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { cropResult ->
        val uri = if (cropResult.resultCode == Activity.RESULT_OK) {
            cropResult.data?.let(UCrop::getOutput)
        } else null

        if (uri != null && !uploading) {
            scope.launch {
                error = ""
                successMessage = ""

                val imageData = withContext(Dispatchers.IO) {
                    try {
                        val mime = context.contentResolver
                            .getType(uri)
                            ?: "image/jpeg"

                        val bytes = context.contentResolver
                            .openInputStream(uri)
                            ?.use { it.readBytes() }
                            ?: throw Exception("خواندن تصویر ناموفق بود")

                        Pair(mime, bytes)
                    } catch (e: Exception) {
                        throw e
                    }
                }

                if (imageData.second.size > 5 * 1024 * 1024) {
                    error = "حجم تصویر نباید بیشتر از ۵ مگابایت باشد."
                    return@launch
                }

                val mimeType = imageData.first.lowercase()

                val extension = when (mimeType) {
                    "image/png" -> "png"
                    "image/webp" -> "webp"
                    "image/jpeg", "image/jpg" -> "jpg"
                    else -> {
                        error = "فرمت تصویر باید JPG، PNG یا WebP باشد."
                        return@launch
                    }
                }

                uploading = true

                ApiClient.uploadAvatar(
                    token,
                    "avatar.$extension",
                    mimeType,
                    imageData.second
                ) { result ->
                    uploading = false

                    result.onSuccess { uploadedUrl ->
                        avatarUrl = uploadedUrl
                        successMessage = "عکس پروفایل با موفقیت تغییر کرد."
                    }

                    result.onFailure {
                        error = it.message ?: "آپلود عکس ناموفق بود"
                    }
                }
            }
        }
    }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { sourceUri: Uri? ->
        if (sourceUri != null && !uploading) {
            profileCropLauncher.launch(createSquareCropIntent(context, sourceUri))
        }
    }

    val scrollState = rememberScrollState()

    Column(
        Modifier
            .fillMaxSize()
            .padding(18.dp)
    ) {
        Header("حساب کاربری", onBack)

        Spacer(Modifier.height(18.dp))

        if (loading) {
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = Accent)
            }
        } else {
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(scrollState),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(Modifier.height(8.dp))

                Box(
                    contentAlignment = Alignment.BottomEnd
                ) {
                    ProfileAvatar(
                        avatarUrl = avatarUrl,
                        fallback = nameInput.take(1).ifBlank { "V" },
                        size = 104
                    )

                    Box(
                        Modifier
                            .size(34.dp)
                            .background(Accent, CircleShape)
                            .clickable {
                                if (!uploading) {
                                    imagePicker.launch("image/*")
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        VText(
                            if (uploading) "..." else "＋",
                            21,
                            bold = true
                        )
                    }
                }

                Spacer(Modifier.height(9.dp))

                VText(
                    if (uploading) {
                        "در حال آپلود تصویر..."
                    } else {
                        "برای تغییر عکس پروفایل لمس کن"
                    },
                    11,
                    color = Muted
                )

                Spacer(Modifier.height(25.dp))

                Column(
                    Modifier.fillMaxWidth()
                ) {
                    VText("نام نمایشی", 12, color = Muted)

                    Spacer(Modifier.height(7.dp))

                    VInput(
                        nameInput,
                        { nameInput = it },
                        "نام نمایشی"
                    )

                    Spacer(Modifier.height(16.dp))

                    VText("شماره تلفن حساب", 12, color = Muted)

                    Spacer(Modifier.height(7.dp))

                    Box(
                        Modifier
                            .fillMaxWidth()
                            .background(SurfaceDark, RoundedCornerShape(15.dp))
                            .padding(15.dp)
                    ) {
                        VText(
                            phoneInput.ifBlank { "شماره ثبت‌شده حساب" },
                            14,
                            color = if (phoneInput.isBlank()) Muted else Color.White
                        )
                    }

                    Spacer(Modifier.height(16.dp))

                    VText("درباره من", 12, color = Muted)

                    Spacer(Modifier.height(7.dp))

                    VInput(
                        bioInput,
                        { bioInput = it },
                        "چند کلمه درباره خودت..."
                    )
                }

                if (error.isNotBlank()) {
                    Spacer(Modifier.height(14.dp))

                    VText(
                        error,
                        11,
                        color = ErrorColor
                    )
                }

                if (successMessage.isNotBlank()) {
                    Spacer(Modifier.height(12.dp))

                    VText(
                        successMessage,
                        11,
                        color = Color(0xFF8BC7A8)
                    )
                }

                Spacer(Modifier.height(20.dp))

                VButton(
                    if (saving) {
                        "در حال ذخیره..."
                    } else {
                        "ذخیره تغییرات"
                    },
                    Modifier.fillMaxWidth()
                ) {
                    if (saving) return@VButton

                    error = ""
                    successMessage = ""

                    val cleanName = nameInput.trim()
                    val cleanPhone = phoneInput.trim()
                    val cleanBio = bioInput.trim()

                    when {
                        cleanName.isBlank() -> {
                            error = "نام نمایشی نمی‌تواند خالی باشد."
                        }

                        cleanName.length > 100 -> {
                            error = "نام نمایشی نباید بیشتر از ۱۰۰ کاراکتر باشد."
                        }

                        cleanBio.length > 500 -> {
                            error = "بیو نباید بیشتر از ۵۰۰ کاراکتر باشد."
                        }

                        else -> {
                            saving = true

                            ApiClient.updateProfile(
                                token,
                                cleanName,
                                cleanBio
                            ) { result ->
                                saving = false

                                result.onSuccess {
                                    val updatedProfile =
                                        ApiClient.UserProfile(
                                            username = "",
                                            displayName = cleanName,
                                            phone = cleanPhone
                                                .takeIf { it.isNotBlank() },
                                            avatarUrl = avatarUrl,
                                            bio = cleanBio
                                                .takeIf { it.isNotBlank() }
                                        )

                                    applyProfile(updatedProfile)
                                    onProfileUpdated(updatedProfile)

                                    successMessage =
                                        "اطلاعات پروفایل با موفقیت ذخیره شد."
                                }

                                result.onFailure {
                                    error = it.message
                                        ?: "ذخیره اطلاعات ناموفق بود"
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(20.dp))
            }
        }

        Spacer(Modifier.height(10.dp))
        VButton(
            "خروج از حساب کاربری",
            Modifier.fillMaxWidth()
        ) {
            onLogout()
        }
    }
}

@Composable
private fun ProfileAvatar(
    avatarUrl: String?,
    fallback: String,
    size: Int = 100
) {
    val imageAddress = remember(avatarUrl) {
        when {
            avatarUrl.isNullOrBlank() -> null

            avatarUrl.startsWith("http://") ||
                avatarUrl.startsWith("https://") -> avatarUrl

            else -> API_BASE_URL + avatarUrl.trimStart('/')
        }
    }

    var bitmap by remember(imageAddress) {
        mutableStateOf<Bitmap?>(null)
    }

    LaunchedEffect(imageAddress) {
        bitmap = null

        if (imageAddress != null) {
            bitmap = withContext(Dispatchers.IO) {
                try {
                    val connection = URL(imageAddress).openConnection()
                    connection.connectTimeout = 15000
                    connection.readTimeout = 15000

                    connection.getInputStream().use { stream ->
                        BitmapFactory.decodeStream(stream)
                    }
                } catch (_: Exception) {
                    null
                }
            }
        }
    }

    Box(
        Modifier
            .size(size.dp)
            .background(OtherMessageColor, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap!!.asImageBitmap(),
                contentDescription = "عکس پروفایل",
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(OtherMessageColor, CircleShape),
                contentScale = ContentScale.Crop
            )
        } else {
            VText(
                fallback.ifBlank { "V" }.take(1),
                (size / 2.4f).toInt(),
                bold = true,
                color = Color.White
            )
        }
    }
}

@Composable
private fun ProfileInfoRow(
    title: String,
    value: String
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp)
            .background(SurfaceDark, RoundedCornerShape(15.dp))
            .padding(15.dp)
    ) {
        VText(title, 11, color = Muted)

        Spacer(Modifier.height(6.dp))

        VText(value, 14, bold = true)
    }
}

@Composable
private fun InformationSettingsScreen(
    title: String,
    description: String,
    details: List<String>,
    onBack: () -> Unit
) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(18.dp)
    ) {
        Header(title, onBack)

        Spacer(Modifier.height(24.dp))

        VText(description, 16, bold = true)

        Spacer(Modifier.height(18.dp))

        details.forEach { detail ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = 9.dp)
                    .background(SurfaceDark, RoundedCornerShape(15.dp))
                    .padding(15.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                VText("•", 17, color = Accent)

                Spacer(Modifier.width(10.dp))

                VText(detail, 12, color = Muted)
            }
        }
    }
}

@Composable
private fun ToggleSettingsScreen(
    title: String,
    options: List<String>,
    context: Context,
    onBack: () -> Unit
) {
    val prefs = remember(title) {
        context.getSharedPreferences(
            "vyro_preferences",
            Context.MODE_PRIVATE
        )
    }

    Column(
        Modifier
            .fillMaxSize()
            .padding(18.dp)
    ) {
        Header(title, onBack)

        Spacer(Modifier.height(22.dp))

        options.forEachIndexed { index, option ->
            val key = "${title}_$index"

            var enabled by remember(key) {
                mutableStateOf(
                    prefs.getBoolean(key, true)
                )
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = 9.dp)
                    .background(SurfaceDark, RoundedCornerShape(15.dp))
                    .clickable {
                        enabled = !enabled

                        prefs.edit()
                            .putBoolean(key, enabled)
                            .apply()
                    }
                    .padding(15.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                VText(
                    option,
                    13,
                    modifier = Modifier.weight(1f)
                )

                Switch(
                    checked = enabled,
                    onCheckedChange = {
                        enabled = it

                        prefs.edit()
                            .putBoolean(key, it)
                            .apply()
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = Accent
                    )
                )
            }
        }
    }
}

@Composable
private fun SettingsRow(
    title: String,
    onClick: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(SurfaceDark, RoundedCornerShape(15.dp))
            .clickable {
                onClick()
            }
            .padding(15.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        VText(
            title,
            13,
            modifier = Modifier.weight(1f)
        )

        VText(if (activeLanguage == "fa") "›" else "‹", 21, color = Muted)
    }
}

@Composable
private fun Header(
    title: String,
    onBack: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically
    ) {
        VText(
            if (activeLanguage == "fa") "›" else "‹",
            31,
            Modifier.clickable {
                onBack()
            },
            color = Muted
        )

        Spacer(Modifier.width(10.dp))

        VText(
            title,
            20,
            bold = true
        )
    }
}

@Composable
private fun Avatar(
    text: String,
    size: Int = 46
) {
    Box(
        Modifier
            .size(size.dp)
            .background(OtherMessageColor, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        VText(
            text.ifBlank { "?" }.take(1),
            (size / 2.4f).toInt(),
            bold = true,
            color = Color.White
        )
    }
}

@Composable
private fun VText(
    text: String,
    size: Int = 14,
    modifier: Modifier = Modifier,
    color: Color = Color.White,
    bold: Boolean = false,
    maxLines: Int = Int.MAX_VALUE
) {
    Text(
        text = localizedText(text),
        modifier = modifier,
        color = color,
        fontSize = size.sp,
        fontWeight = if (bold) {
            FontWeight.Bold
        } else {
            FontWeight.Normal
        },
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
private fun VInput(
    value: String,
    onChange: (String) -> Unit,
    hint: String
) {
    BasicTextField(
        cursorBrush = SolidColor(Color.White),
        value = value,
        onValueChange = onChange,
        modifier = Modifier
            .fillMaxWidth()
            .background(SurfaceDark, RoundedCornerShape(15.dp))
            .padding(15.dp),
        textStyle = TextStyle(
                            textDirection = androidx.compose.ui.text.style.TextDirection.ContentOrRtl,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Start,
            color = Color.White,
            fontSize = 14.sp
        ),
        decorationBox = { inner ->
            Box {
                if (value.isEmpty()) {
                    VText(localizedText(hint), 13, color = Muted)
                }

                inner()
            }
        }
    )
}

@Composable
private fun VButton(
    title: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier
            .background(Accent, RoundedCornerShape(15.dp))
            .clickable {
                onClick()
            }
            .padding(15.dp),
        contentAlignment = Alignment.Center
    ) {
        VText(localizedText(title), 14, bold = true)
    }
}

private fun formatTime(value: String?): String {
    if (value.isNullOrBlank() || value == "null") {
        return ""
    }

    return try {
        val input = SimpleDateFormat(
            "yyyy-MM-dd HH:mm:ss",
            Locale.US
        )

        input.timeZone = TimeZone.getTimeZone("UTC")
        val date = input.parse(value) ?: return value

        SimpleDateFormat(
            "HH:mm",
            Locale.getDefault()
        ).format(date)

    } catch (_: Exception) {
        value
    }
}
