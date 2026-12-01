
package com.vyro.chat

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Background = Color(0xFF0D0D0F)
private val SurfaceDark = Color(0xFF19191D)
private val Muted = Color(0xFF92929B)
private val Accent = Color(0xFF4785FF)
private val MessageColor = Color(0xFF24242B)

private const val PREFS_NAME = "vyro_chat_messages"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl
            ) {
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
}

private data class ChatPreview(
    val name: String,
    val message: String,
    val time: String,
    val initial: String,
    val unread: Int = 0
)

private data class ChatMessage(
    val text: String,
    val mine: Boolean,
    val time: String
)

private fun currentTime(): String {
    return SimpleDateFormat("HH:mm", Locale("fa", "IR")).format(Date())
}

// بارگذاری پیام‌های ذخیره‌شده
private fun loadMessages(
    context: Context,
    chatName: String
): MutableList<ChatMessage> {
    val prefs = context.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    val savedData = prefs.getString("chat_$chatName", null)

    if (savedData != null) {
        try {
            val array = JSONArray(savedData)
            val result = mutableStateListOf<ChatMessage>()

            for (i in 0 until array.length()) {
                val item = array.getJSONObject(i)

                result.add(
                    ChatMessage(
                        text = item.getString("text"),
                        mine = item.getBoolean("mine"),
                        time = item.getString("time")
                    )
                )
            }

            return result
        } catch (e: Exception) {
            // در صورت خراب بودن اطلاعات، پیام‌های اولیه نمایش داده می‌شوند.
        }
    }

    return mutableStateListOf(
        ChatMessage("سلام! خوبی؟", false, "۱۴:۲۸"),
        ChatMessage("ممنون، تو خوبی؟", true, "۱۴:۲۹"),
        ChatMessage("چه خبر؟", false, "۱۴:۳۰")
    )
}

// ذخیره پیام‌ها
private fun saveMessages(
    context: Context,
    chatName: String,
    messages: List<ChatMessage>
) {
    val array = JSONArray()

    messages.forEach { message ->
        val item = JSONObject().apply {
            put("text", message.text)
            put("mine", message.mine)
            put("time", message.time)
        }

        array.put(item)
    }

    context.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    ).edit()
        .putString("chat_$chatName", array.toString())
        .apply()
}

@Composable
private fun VYROApp() {
    val context = LocalContext.current

    var selectedTab by remember { mutableStateOf("گفتگوها") }
    var selectedChat by remember { mutableStateOf<ChatPreview?>(null) }

    val chats = remember {
        listOf(
            ChatPreview("علی رضایی", "سلام، خوبی؟", "۱۴:۳۰", "ع", 2),
            ChatPreview("محمد", "فایل رو فرستادم", "دیروز", "م"),
            ChatPreview("گروه دوستان", "امیر: چه خبر؟", "یکشنبه", "گ", 4),
            ChatPreview("سارا", "ممنون بابت کمکت", "شنبه", "س")
        )
    }

    val messages = remember {
        mutableStateMapOf<String, MutableList<ChatMessage>>()
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Background
    ) {
        if (selectedChat != null) {
            val chat = selectedChat!!

            val chatMessages = messages.getOrPut(chat.name) {
                loadMessages(context, chat.name)
            }

            ChatScreen(
                chat = chat,
                messages = chatMessages,
                onBack = { selectedChat = null },
                onMessagesChanged = {
                    saveMessages(
                        context,
                        chat.name,
                        chatMessages
                    )
                }
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp, vertical = 18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "VYRO",
                        fontSize = 25.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 2.sp
                    )

                    Text(
                        "＋",
                        fontSize = 28.sp,
                        color = Color.White
                    )
                }

                Spacer(Modifier.size(28.dp))

                Text(
                    selectedTab,
                    fontSize = 27.sp,
                    fontWeight = FontWeight.Bold
                )

                Spacer(Modifier.size(8.dp))

                Text(
                    "ارتباط ساده، سریع و امن",
                    fontSize = 13.sp,
                    color = Muted
                )

                Spacer(Modifier.size(22.dp))

                if (selectedTab == "گفتگوها") {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        itemsIndexed(chats) { _, chat ->
                            ChatRow(chat) {
                                selectedChat = chat
                            }
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "این بخش در نسخه‌های بعدی ساخته می‌شود",
                            color = Muted,
                            fontSize = 14.sp
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            SurfaceDark,
                            RoundedCornerShape(22.dp)
                        )
                        .padding(vertical = 15.dp, horizontal = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf("گفتگوها", "مخاطبین", "تنظیمات").forEach { tab ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clickable { selectedTab = tab }
                                .padding(horizontal = 8.dp)
                        ) {
                            Text(
                                when (tab) {
                                    "گفتگوها" -> "◉"
                                    "مخاطبین" -> "◎"
                                    else -> "⚙"
                                },
                                color = if (selectedTab == tab) Color.White else Muted,
                                fontSize = 19.sp
                            )

                            Spacer(Modifier.size(4.dp))

                            Text(
                                tab,
                                color = if (selectedTab == tab) Color.White else Muted,
                                fontSize = 11.sp,
                                fontWeight = if (selectedTab == tab)
                                    FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatRow(
    chat: ChatPreview,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(SurfaceDark, RoundedCornerShape(20.dp))
            .clickable { onClick() }
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(50.dp)
                .background(Color(0xFF303038), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                chat.initial,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(Modifier.size(12.dp))

        Column(
            modifier = Modifier.weight(1f)
        ) {
            Text(chat.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)

            Spacer(Modifier.size(5.dp))

            Text(chat.message, fontSize = 12.sp, color = Muted)
        }

        Column(horizontalAlignment = Alignment.End) {
            Text(chat.time, fontSize = 10.sp, color = Muted)

            if (chat.unread > 0) {
                Spacer(Modifier.size(7.dp))

                Box(
                    modifier = Modifier
                        .background(Accent, CircleShape)
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                ) {
                    Text(
                        chat.unread.toString(),
                        fontSize = 10.sp,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatScreen(
    chat: ChatPreview,
    messages: MutableList<ChatMessage>,
    onBack: () -> Unit,
    onMessagesChanged: () -> Unit
) {
    var input by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Background)
            .padding(horizontal = 14.dp)
    ) {
        // Chat header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp, bottom = 10.dp)
                .background(SurfaceDark, RoundedCornerShape(22.dp))
                .padding(horizontal = 12.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "‹",
                fontSize = 34.sp,
                color = Color.White,
                modifier = Modifier.clickable { onBack() }
            )

            Spacer(Modifier.size(12.dp))

            Box(
                modifier = Modifier
                    .size(44.dp)
                    .background(Color(0xFF303038), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    chat.initial,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(Modifier.size(11.dp))

            Column(
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    chat.name,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .background(Color(0xFF42D68A), CircleShape)
                    )

                    Spacer(Modifier.size(5.dp))

                    Text(
                        "آنلاین",
                        fontSize = 11.sp,
                        color = Color(0xFF42D68A)
                    )
                }
            }

            Text("⋮", fontSize = 26.sp, color = Muted)
        }

        // Date separator
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                "امروز",
                color = Muted,
                fontSize = 11.sp,
                modifier = Modifier
                    .background(SurfaceDark, RoundedCornerShape(20.dp))
                    .padding(horizontal = 16.dp, vertical = 7.dp)
            )
        }

        // Messages
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            state = listState,
            verticalArrangement = Arrangement.spacedBy(13.dp),
            contentPadding = PaddingValues(vertical = 12.dp)
        ) {
            itemsIndexed(messages) { _, message ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (message.mine)
                        Arrangement.Start else Arrangement.End
                ) {
                    Column(
                        modifier = Modifier.widthIn(max = 285.dp),
                        horizontalAlignment = if (message.mine)
                            Alignment.Start else Alignment.End
                    ) {
                        Column(
                            modifier = Modifier
                                .background(
                                    if (message.mine) Accent else MessageColor,
                                    RoundedCornerShape(
                                        topStart = 19.dp,
                                        topEnd = 19.dp,
                                        bottomStart = if (message.mine) 5.dp else 19.dp,
                                        bottomEnd = if (message.mine) 19.dp else 5.dp
                                    )
                                )
                                .padding(horizontal = 15.dp, vertical = 11.dp)
                        ) {
                            Text(
                                message.text,
                                color = Color.White,
                                fontSize = 14.sp
                            )

                            Spacer(Modifier.size(5.dp))

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.End
                            ) {
                                Text(
                                    message.time,
                                    color = Color.White.copy(alpha = 0.7f),
                                    fontSize = 10.sp
                                )

                                if (message.mine) {
                                    Spacer(Modifier.size(5.dp))
                                    Text(
                                        "✓✓",
                                        color = Color.White.copy(alpha = 0.8f),
                                        fontSize = 10.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Message input
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp, bottom = 12.dp)
                .background(SurfaceDark, RoundedCornerShape(25.dp))
                .padding(horizontal = 13.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "＋",
                fontSize = 25.sp,
                color = Muted
            )

            Spacer(Modifier.size(10.dp))

            BasicTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                textStyle = androidx.compose.ui.text.TextStyle(
                    color = Color.White,
                    fontSize = 14.sp,
                    textAlign = TextAlign.Start
                ),
                decorationBox = { innerTextField ->
                    Box {
                        if (input.isEmpty()) {
                            Text(
                                "پیامت رو بنویس...",
                                color = Muted,
                                fontSize = 13.sp
                            )
                        }
                        innerTextField()
                    }
                }
            )

            Spacer(Modifier.size(10.dp))

            Box(
                modifier = Modifier
                    .size(42.dp)
                    .background(Accent, CircleShape)
                    .clickable {
                        if (input.isNotBlank()) {
                            messages.add(
                                ChatMessage(
                                    input.trim(),
                                    true,
                                    currentTime()
                                )
                            )

                            onMessagesChanged()
                            input = ""
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "➤",
                    color = Color.White,
                    fontSize = 18.sp
                )
            }
        }
    }
}
