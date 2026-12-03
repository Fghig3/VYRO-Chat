
package com.vyro.chat

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Locale

private val Background = Color(0xFF080A09)
private val SurfaceDark = Color(0xFF14251E)
private val SurfaceLight = Color(0xFF1B2B23)
private val Muted = Color(0xFFA5AEA9)
private val Accent = Color(0xFF36745C)
private val OwnMessageColor = Color(0xFF285B4A)
private val OtherMessageColor = Color(0xFF202B25)
private val ErrorColor = Color(0xFFFF7777)

private const val SESSION_PREFS = "vyro_session"

class MainActivity : ComponentActivity() {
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

    val prefs = remember {
        context.getSharedPreferences(
            SESSION_PREFS,
            Context.MODE_PRIVATE
        )
    }

    var token by remember {
        mutableStateOf(prefs.getString("token", null) ?: "")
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
        prefs.edit().clear().apply()

        token = ""
        userId = 0
        username = ""
        displayName = ""

        chats.clear()
        selectedChat = null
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

    LaunchedEffect(token) {
        if (token.isNotBlank()) {
            refreshChats()
        }
    }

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

            selectedChat != null -> {
                ChatScreen(
                    chat = selectedChat!!,
                    token = token,
                    userId = userId,
                    onBack = {
                        selectedChat = null
                        refreshChats()
                    },
                    onRefreshChats = {
                        refreshChats()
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
                                    onNewChat = {
                                        showNewChat = true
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
                                        showNewChat = true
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
                "سلام $displayName"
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

    val preview = if (
        chat.type == "group" &&
        !chat.lastSenderName.isNullOrBlank() &&
        !chat.lastMessage.isNullOrBlank() &&
        !chat.lastMessageDeleted
    ) {
        "${chat.lastSenderName}: $lastMessage"
    } else {
        lastMessage
    }

    Row(
        Modifier
            .fillMaxWidth()
            .background(
                SurfaceDark,
                RoundedCornerShape(18.dp)
            )
            .clickable {
                onClick()
            }
            .padding(13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Avatar(chat.title.take(1))

        Spacer(Modifier.width(12.dp))

        Column(
            Modifier.weight(1f)
        ) {
            VText(
                chat.title.ifBlank {
                    "گفتگوی خصوصی"
                },
                14,
                bold = true,
                maxLines = 1
            )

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

            if (chat.type == "group") {
                VText(
                    "${chat.memberCount} عضو",
                    9,
                    color = Accent
                )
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
            .background(
                SurfaceDark,
                RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
            )
            .padding(horizontal = 7.dp, vertical = 7.dp)
    ) {
        listOf(
            "گفتگوها",
            "مخاطبین",
            "تنظیمات"
        ).forEach { page ->

            Box(
                Modifier
                    .weight(1f)
                    .background(
                        if (currentPage == page) {
                            OtherMessageColor
                        } else {
                            Color.Transparent
                        },
                        RoundedCornerShape(14.dp)
                    )
                    .clickable {
                        onPage(page)
                    }
                    .padding(vertical = 13.dp),
                contentAlignment = Alignment.Center
            ) {
                VText(
                    page,
                    12,
                    bold = currentPage == page,
                    color = if (currentPage == page) {
                        Color.White
                    } else {
                        Muted
                    }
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

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun ChatScreen(
    chat: ApiClient.ChatInfo,
    token: String,
    userId: Int,
    onBack: () -> Unit,
    onRefreshChats: () -> Unit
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
            }

            result.onFailure {
                error = it.message ?: "دریافت پیام‌ها ناموفق بود"
            }
        }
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

    // منوی عملیات پیام
    if (showActions && selectedMessage != null) {
        val message = selectedMessage!!
        val mine = message.senderId == userId

        AlertDialog(
            onDismissRequest = {
                showActions = false
            },
            containerColor = SurfaceDark,
            title = {
                Text("عملیات پیام", color = Color.White)
            },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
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
                            Text("ویرایش پیام", color = Color.White)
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
                        Text("حذف برای من", color = Color.White)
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
                            Text("حذف برای همه", color = ErrorColor)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showActions = false
                    }
                ) {
                    Text("بستن", color = Muted)
                }
            }
        )
    }

    // پنجره ویرایش پیام
    if (showEditDialog && selectedMessage != null) {
        AlertDialog(
            onDismissRequest = {
                if (!actionLoading) showEditDialog = false
            },
            containerColor = SurfaceDark,
            title = {
                Text("ویرایش پیام", color = Color.White)
            },
            text = {
                BasicTextField(
                    value = editText,
                    onValueChange = { editText = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            SurfaceLight,
                            RoundedCornerShape(12.dp)
                        )
                        .padding(14.dp),
                    textStyle = TextStyle(
                        color = Color.White,
                        fontSize = 14.sp
                    ),
                    decorationBox = { inner ->
                        Box {
                            if (editText.isEmpty()) {
                                Text(
                                    "متن جدید پیام...",
                                    color = Muted
                                )
                            }
                            inner()
                        }
                    }
                )
            },
            confirmButton = {
                TextButton(
                    enabled = !actionLoading && editText.trim().isNotEmpty(),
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
                        if (actionLoading) "در حال ذخیره..." else "ذخیره",
                        color = Accent
                    )
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !actionLoading,
                    onClick = {
                        showEditDialog = false
                    }
                ) {
                    Text("انصراف", color = Muted)
                }
            }
        )
    }

    // تأیید حذف پیام
    if (showDeleteDialog && selectedMessage != null) {
        AlertDialog(
            onDismissRequest = {
                if (!actionLoading) showDeleteDialog = false
            },
            containerColor = SurfaceDark,
            title = {
                Text(
                    if (deleteForEveryone) {
                        "حذف برای همه"
                    } else {
                        "حذف برای من"
                    },
                    color = Color.White
                )
            },
            text = {
                Text(
                    if (deleteForEveryone) {
                        "این پیام از گفتگوی تمام اعضا حذف می‌شود."
                    } else {
                        "این پیام فقط از گفتگوی شما حذف می‌شود."
                    },
                    color = Muted
                )
            },
            confirmButton = {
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
                        if (actionLoading) "در حال حذف..." else "حذف",
                        color = ErrorColor
                    )
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !actionLoading,
                    onClick = {
                        showDeleteDialog = false
                    }
                ) {
                    Text("انصراف", color = Muted)
                }
            }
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
                "‹",
                30,
                Modifier.clickable { onBack() },
                color = Muted
            )

            Spacer(Modifier.width(10.dp))

            Avatar(chat.title.take(1), 40)

            Spacer(Modifier.width(10.dp))

            Column(Modifier.weight(1f)) {
                VText(
                    chat.title,
                    14,
                    bold = true,
                    maxLines = 1
                )

                VText(
                    if (chat.type == "group") {
                        "${chat.memberCount} عضو"
                    } else {
                        "گفتگوی خصوصی"
                    },
                    10,
                    color = Muted
                )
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
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(9.dp),
                        contentPadding = PaddingValues(vertical = 12.dp)
                    ) {
                        items(
                            messages,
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
                value = input,
                onValueChange = { input = it },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 35.dp),
                textStyle = TextStyle(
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
                    message.senderName,
                    10,
                    color = Color(0xFF9BC7AC),
                    bold = true
                )

                Spacer(Modifier.height(4.dp))
            }

            VText(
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

            Spacer(Modifier.height(5.dp))

            Row(
                Modifier.fillMaxWidth(),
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
            }
        }
    }
}

@Composable
private fun ContactsScreen(
    onNewChat: () -> Unit
) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(18.dp)
    ) {
        VText(
            "مخاطبین",
            25,
            bold = true
        )

        Spacer(Modifier.height(5.dp))

        VText(
            "افرادی که می‌توانی با آن‌ها گفتگو کنی",
            12,
            color = Muted
        )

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
                    "مخاطبی نمایش داده نمی‌شود",
                    16,
                    bold = true
                )

                Spacer(Modifier.height(8.dp))

                VText(
                    "برای شروع گفتگو، نام کاربری فرد را وارد کن.",
                    12,
                    color = Muted
                )

                Spacer(Modifier.height(18.dp))

                VButton(
                    "گفتگوی جدید",
                    Modifier.fillMaxWidth()
                ) {
                    onNewChat()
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
    onLogout: () -> Unit
) {
    when (settingsPage) {
        "اصلی" -> SettingsScreen(
            onOpen = onOpen
        )

        "حساب کاربری" -> AccountScreen(
            displayName = displayName,
            username = username,
            onOpenProfile = {
                onOpen("پروفایل")
            },
            onBack = onBack,
            onLogout = onLogout
        )

        "پروفایل" -> ProfileScreen(
            displayName = displayName,
            username = username,
            userId = userId,
            onBack = {
                onOpen("حساب کاربری")
            }
        )

        "حریم خصوصی و امنیت" -> InformationSettingsScreen(
            title = "حریم خصوصی و امنیت",
            description = "امنیت حساب و حریم خصوصی در VYRO",
            details = listOf(
                "ارتباط حساب با سرور",
                "مدیریت نشست ورود",
                "خروج از حساب در بخش حساب کاربری"
            ),
            onBack = onBack
        )

        "اعلان‌ها" -> ToggleSettingsScreen(
            title = "اعلان‌ها",
            options = listOf(
                "اعلان پیام‌های جدید",
                "صدای اعلان",
                "لرزش"
            ),
            context = LocalContext.current,
            onBack = onBack
        )

        "گفتگوها" -> ToggleSettingsScreen(
            title = "گفتگوها",
            options = listOf(
                "نمایش پیش‌نمایش پیام",
                "اسکرول خودکار پیام‌ها"
            ),
            context = LocalContext.current,
            onBack = onBack
        )

        "زبان" -> InformationSettingsScreen(
            title = "زبان برنامه",
            description = "زبان پیش‌فرض VYRO Chat فارسی است.",
            details = listOf(
                "فارسی — زبان فعلی",
                "پشتیبانی از زبان‌های دیگر در نسخه‌های آینده"
            ),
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
            "اعلان‌ها",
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
    displayName: String,
    username: String,
    onOpenProfile: () -> Unit,
    onBack: () -> Unit,
    onLogout: () -> Unit
) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(18.dp)
    ) {
        Header("حساب کاربری", onBack)

        Spacer(Modifier.height(24.dp))

        Row(
            Modifier
                .fillMaxWidth()
                .background(SurfaceDark, RoundedCornerShape(18.dp))
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Avatar(
                displayName.take(1).ifBlank { "V" },
                54
            )

            Spacer(Modifier.width(13.dp))

            Column(Modifier.weight(1f)) {
                VText(
                    displayName.ifBlank { "کاربر VYRO" },
                    15,
                    bold = true
                )

                Spacer(Modifier.height(5.dp))

                VText(
                    "@$username",
                    11,
                    color = Muted
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        SettingsRow("پروفایل من", onOpenProfile)

        Spacer(Modifier.weight(1f))

        VButton(
            "خروج از حساب کاربری",
            Modifier.fillMaxWidth()
        ) {
            onLogout()
        }
    }
}

@Composable
private fun ProfileScreen(
    displayName: String,
    username: String,
    userId: Int,
    onBack: () -> Unit
) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(18.dp)
    ) {
        Header("پروفایل من", onBack)

        Spacer(Modifier.height(30.dp))

        Box(
            Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            Avatar(
                displayName.take(1).ifBlank { "V" },
                100
            )
        }

        Spacer(Modifier.height(25.dp))

        ProfileInfoRow(
            "نام نمایشی",
            displayName.ifBlank { "ثبت نشده" }
        )

        ProfileInfoRow(
            "نام کاربری",
            "@$username"
        )

        ProfileInfoRow(
            "شناسه کاربر",
            if (userId > 0) userId.toString() else "نامشخص"
        )

        Spacer(Modifier.height(15.dp))

        VText(
            "ویرایش نام و تصویر پروفایل پس از آماده شدن API مربوطه فعال می‌شود.",
            11,
            color = Muted
        )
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

        VText("‹", 21, color = Muted)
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
            "‹",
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
        text = text,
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
        value = value,
        onValueChange = onChange,
        modifier = Modifier
            .fillMaxWidth()
            .background(SurfaceDark, RoundedCornerShape(15.dp))
            .padding(15.dp),
        textStyle = TextStyle(
            color = Color.White,
            fontSize = 14.sp
        ),
        decorationBox = { inner ->
            Box {
                if (value.isEmpty()) {
                    VText(hint, 13, color = Muted)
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
        VText(title, 14, bold = true)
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

        val date = input.parse(value) ?: return value

        SimpleDateFormat(
            "HH:mm",
            Locale.getDefault()
        ).format(date)

    } catch (_: Exception) {
        value
    }
}
