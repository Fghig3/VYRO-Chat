package com.vyro.chat

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.RadioButton
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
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

private val Background = Color(0xFF080B12)
private val SurfaceDark = Color(0xFF101A30)
private val Muted = Color(0xFF929DB2)
private val Accent = Color(0xFF4785FF)
private val MessageColor = Color(0xFF192B4C)
private const val PREFS_NAME = "vyro_chat_messages"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                background = Background, surface = SurfaceDark, primary = Accent,
                onPrimary = Color.White, onBackground = Color.White, onSurface = Color.White
            )) { VYROApp() }
        }
    }
}

private data class ChatPreview(
    val id: String, var name: String, var message: String, var time: String,
    val initial: String, var unread: Int = 0, val isGroup: Boolean = false,
    val members: MutableList<String> = mutableListOf(), var owner: String = "شما",
    val admins: MutableList<String> = mutableListOf(), var description: String = ""
)

private data class ChatMessage(
    var text: String, val mine: Boolean, val time: String,
    var sender: String = "شما", var reply: String = "", var edited: Boolean = false,
    var status: Int = 1, var deletedForAll: Boolean = false
)

private fun currentTime() = SimpleDateFormat("HH:mm", Locale("fa", "IR")).format(Date())

private fun loadMessages(context: Context, id: String, legacyName: String = id): MutableList<ChatMessage> {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val raw = prefs.getString("chat_$id", null) ?: prefs.getString("chat_$legacyName", null)
        ?: return mutableStateListOf(
            ChatMessage("سلام! خوبی؟", false, "۱۴:۲۸", "علی رضایی"),
            ChatMessage("ممنون، تو خوبی؟", true, "۱۴:۲۹"),
            ChatMessage("چه خبر؟", false, "۱۴:۳۰", "علی رضایی")
        )
    return try {
        val arr = JSONArray(raw)
        mutableStateListOf<ChatMessage>().apply {
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                add(ChatMessage(o.optString("text"), o.optBoolean("mine"), o.optString("time"),
                    o.optString("sender", if (o.optBoolean("mine")) "شما" else "مخاطب"),
                    o.optString("reply"), o.optBoolean("edited"), o.optInt("status", 1), o.optBoolean("deleted")))
            }
        }
    } catch (_: Exception) { mutableStateListOf() }
}

private fun saveMessages(context: Context, id: String, messages: List<ChatMessage>) {
    val arr = JSONArray()
    messages.forEach { m -> arr.put(JSONObject().apply {
        put("text", m.text); put("mine", m.mine); put("time", m.time); put("sender", m.sender)
        put("reply", m.reply); put("edited", m.edited); put("status", m.status); put("deleted", m.deletedForAll)
    }) }
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putString("chat_$id", arr.toString()).apply()
}

@Composable
fun VYROApp() {
    val context = LocalContext.current
    var tab by remember { mutableStateOf("گفتگوها") }
    var selectedChat by remember { mutableStateOf<ChatPreview?>(null) }
    var showNewChat by remember { mutableStateOf(false) }
    var showGroupInfo by remember { mutableStateOf(false) }
    var selectedMember by remember { mutableStateOf<String?>(null) }
    var settingsPage by remember { mutableStateOf<String?>(null) }
    val settingsPrefs = remember { context.getSharedPreferences("vyro_settings", Context.MODE_PRIVATE) }
    // Only the exact English value selects English; missing/unknown values default to Persian.
    var language by remember {
        mutableStateOf(if (settingsPrefs.getString("language", "فارسی") == "English") "English" else "فارسی")
    }
    val privacyKeys = listOf("phone", "photo", "last_seen", "online")
    val privacyLabels = listOf("چه کسی شماره تلفن را ببیند؟", "چه کسی عکس پروفایل را ببیند؟", "چه کسی آخرین بازدید را ببیند؟", "چه کسی وضعیت آنلاین را ببیند؟")
    val privacyValues = remember {
        mutableStateMapOf<String, String>().apply {
            privacyKeys.forEach { key -> this[key] = settingsPrefs.getString("privacy_$key", "مخاطبین من") ?: "مخاطبین من" }
        }
    }
    var profileName by remember { mutableStateOf("کاربر وایرو") }
    var username by remember { mutableStateOf("@vyro_user") }
    var bio by remember { mutableStateOf("در حال ساختن تجربه‌ای بهتر برای ارتباط") }
    var phone by remember { mutableStateOf("شماره ثبت نشده") }
    val contacts = remember { mutableStateListOf("علی رضایی", "محمد", "سارا", "امیر") }
    val chats = remember {
        mutableStateListOf(
            ChatPreview("1", "علی رضایی", "سلام، خوبی؟", "۱۴:۳۰", "ع", 2, members = mutableListOf("علی رضایی")),
            ChatPreview("2", "محمد", "فایل رو فرستادم", "دیروز", "م", members = mutableListOf("محمد")),
            ChatPreview("3", "گروه دوستان", "امیر: چه خبر؟", "یکشنبه", "گ", 4, true,
                mutableListOf("شما", "امیر", "علی رضایی", "محمد", "سارا"), admins = mutableListOf("امیر")),
            ChatPreview("4", "سارا", "ممنون بابت کمکت", "شنبه", "س", members = mutableListOf("سارا"))
        )
    }
    val messageCache = remember { mutableStateMapOf<String, MutableList<ChatMessage>>() }

    fun openChat(chat: ChatPreview) { selectedChat = chat; chat.unread = 0 }
    fun createChat(name: String, group: Boolean, members: List<String>) {
        val existing = if (!group) chats.firstOrNull { !it.isGroup && it.name == name } else null
        if (existing != null) openChat(existing) else {
            val c = ChatPreview(System.currentTimeMillis().toString(), name, "گفتگوی جدید", currentTime(),
                name.take(1), isGroup = group, members = (if (group) listOf("شما") + members else listOf(name)).toMutableList())
            chats.add(0, c); openChat(c)
        }
        showNewChat = false; tab = "گفتگوها"
    }

    CompositionLocalProvider(LocalLayoutDirection provides if (language == "فارسی") LayoutDirection.Rtl else LayoutDirection.Ltr) {
    Surface(Modifier.fillMaxSize(), color = Background) {
        when {
            selectedMember != null -> ProfileScreen(selectedMember!!, false, onBack = { selectedMember = null })
            showGroupInfo && selectedChat != null -> GroupInfoScreen(selectedChat!!,
                onBack = { showGroupInfo = false }, onMember = { selectedMember = it },
                onUpdate = { name, desc -> selectedChat!!.name = name; selectedChat!!.description = desc })
            selectedChat != null -> {
                val c = selectedChat!!
                val msgs = messageCache.getOrPut(c.id) { loadMessages(context, c.id, c.name) }
                ChatScreen(c, msgs, onBack = { selectedChat = null },
                    onInfo = { if (c.isGroup) showGroupInfo = true else selectedMember = c.name },
                    onChanged = {
                        saveMessages(context, c.id, msgs)
                        c.message = msgs.lastOrNull()?.let { if (it.deletedForAll) "این پیام حذف شد" else it.text } ?: "گفتگوی جدید"
                        c.time = currentTime()
                    }, onClear = { msgs.clear(); saveMessages(context, c.id, msgs); c.message = "" },
                    onBlock = { chats.remove(c); selectedChat = null })
            }
            showNewChat -> NewChatScreen(contacts, onBack = { showNewChat = false }, onCreate = ::createChat)
            settingsPage != null -> SettingsDetailScreen(settingsPage!!, language,
                onLanguage = { language = it; settingsPrefs.edit().putString("language", it).apply() },
                privacyValues = privacyValues,
                onPrivacyChange = { key, value -> privacyValues[key] = value; settingsPrefs.edit().putString("privacy_$key", value).apply() },
                onBack = { settingsPage = null },
                profileName = profileName, onName = { profileName = it }, username = username,
                onUsername = { username = it }, bio = bio, onBio = { bio = it }, phone = phone, onPhone = { phone = it })
            else -> HomeScreen(tab, chats, contacts, onTab = { tab = it }, onNew = { showNewChat = true },
                onChat = ::openChat, onContact = { selectedMember = it }, onSetting = { settingsPage = it },
                profileName = profileName, language = language)
        }
    }
    }
}

@Composable
private fun HomeScreen(tab: String, chats: List<ChatPreview>, contacts: List<String>, onTab: (String) -> Unit,
    onNew: () -> Unit, onChat: (ChatPreview) -> Unit, onContact: (String) -> Unit,
    onSetting: (String) -> Unit, profileName: String, language: String) {
    var contactSearch by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 18.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (tab == "گفتگوها") VText("＋", 31, Modifier.clickable { onNew() })
            Spacer(Modifier.weight(1f)); VText("VYRO", 25, bold = true)
        }
        val displayTab = if (language == "English") when (tab) { "گفتگوها" -> "Chats"; "مخاطبین" -> "Contacts"; else -> "Settings" } else tab
        Spacer(Modifier.height(24.dp)); VText(displayTab, 27, bold = true)
        Spacer(Modifier.height(7.dp)); VText(if (language == "English") "Simple, fast and secure communication" else "ارتباط ساده، سریع و امن", 13, color = Muted)
        Spacer(Modifier.height(20.dp))
        when (tab) {
            "گفتگوها" -> LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                items(chats, key = { it.id }) { c ->
                    Row(Modifier.fillMaxWidth().background(SurfaceDark, RoundedCornerShape(19.dp))
                        .clickable { onChat(c) }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Avatar(c.initial); Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) { VText(c.name, 15, bold = true); Spacer(Modifier.height(5.dp));
                            VText(c.message, 12, color = Muted, maxLines = 1) }
                        Column(horizontalAlignment = Alignment.End) { VText(c.time, 10, color = Muted)
                            if (c.unread > 0) { Spacer(Modifier.height(6.dp)); Box(Modifier.background(Background, CircleShape).padding(horizontal = 8.dp, vertical = 3.dp)) { VText(c.unread.toString(), 10) } } }
                    }
                }
            }
            "مخاطبین" -> {
                VInput(contactSearch, { contactSearch = it }, if (language == "English") "Search contacts" else "جست‌وجوی مخاطب")
                Spacer(Modifier.height(10.dp))
                val filteredContacts = contacts.filter { it.contains(contactSearch.trim(), ignoreCase = true) }
                if (filteredContacts.isEmpty()) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        VText(if (language == "English") { if (contactSearch.isBlank()) "No contacts" else "No matching contacts" } else { if (contactSearch.isBlank()) "مخاطبی وجود ندارد" else "مخاطبی با این نام پیدا نشد" }, 13, color = Muted)
                    }
                } else LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(filteredContacts) { name -> Row(Modifier.fillMaxWidth().background(SurfaceDark, RoundedCornerShape(18.dp))
                    .clickable { onContact(name) }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Avatar(name.take(1)); Spacer(Modifier.width(12.dp)); VText(name, 15, bold = true); Spacer(Modifier.weight(1f)); VText("›", 24, color = Muted)
                } }
            }
            }
            else -> LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                listOf("حساب کاربری", "حریم خصوصی و امنیت", "اعلان‌ها", "گفتگوها", "زبان", "درباره وایرو").forEach { settingName ->
                    val label = if (language == "English") when (settingName) {
                        "حساب کاربری" -> "Account"; "حریم خصوصی و امنیت" -> "Privacy & Security"; "اعلان‌ها" -> "Notifications"
                        "گفتگوها" -> "Chats"; "زبان" -> "Language"; else -> "About VYRO"
                    } else settingName
                    item { SettingsRow(label) { onSetting(settingName) } }
                }
            }
        }
        Spacer(Modifier.height(12.dp)); Row(Modifier.fillMaxWidth().navigationBarsPadding().background(SurfaceDark, RoundedCornerShape(20.dp)).padding(5.dp)) {
            listOf("گفتگوها", "مخاطبین", "تنظیمات").forEach { item ->
                val label = if (language == "English") when (item) { "گفتگوها" -> "Chats"; "مخاطبین" -> "Contacts"; else -> "Settings" } else item
                Box(Modifier.weight(1f).background(if (tab == item) MessageColor else Color.Transparent, RoundedCornerShape(15.dp)
                    ).clickable { onTab(item) }.padding(vertical = 13.dp), contentAlignment = Alignment.Center) { VText(label, 12, bold = tab == item) }
            }
        }
    }
}

@Composable private fun NewChatScreen(contacts: List<String>, onBack: () -> Unit, onCreate: (String, Boolean, List<String>) -> Unit) {
    var group by remember { mutableStateOf(false) }; var name by remember { mutableStateOf("") }
    var search by remember { mutableStateOf("") }; val selected = remember { mutableStateListOf<String>() }
    Column(Modifier.fillMaxSize().padding(20.dp)) {
        Header("گفتگوی جدید", onBack); Spacer(Modifier.height(20.dp))
        Row(Modifier.fillMaxWidth().background(SurfaceDark, RoundedCornerShape(17.dp)).padding(5.dp)) {
            listOf(false, true).forEach { g -> Box(Modifier.weight(1f).background(if (group == g) Accent else Color.Transparent, RoundedCornerShape(13.dp))
                .clickable { group = g; selected.clear() }.padding(13.dp), contentAlignment = Alignment.Center) { VText(if (g) "گروه" else "خصوصی", 13, bold = group == g) } }
        }
        if (group) { Spacer(Modifier.height(14.dp)); VInput(name, { name = it }, "نام گروه") }
        Spacer(Modifier.height(12.dp)); VInput(search, { search = it }, "جست‌وجوی مخاطب")
        Spacer(Modifier.height(12.dp)); LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(contacts.filter { it.contains(search, true) }) { person ->
                val checked = person in selected
                Row(Modifier.fillMaxWidth().background(SurfaceDark, RoundedCornerShape(16.dp)).clickable {
                    if (group) { if (checked) selected.remove(person) else selected.add(person) } else onCreate(person, false, emptyList())
                }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) { Avatar(person.take(1)); Spacer(Modifier.width(12.dp)); VText(person, 14); Spacer(Modifier.weight(1f)); if (group) VText(if (checked) "✓" else "○", 19, color = Accent) }
            }
        }
        if (group) VButton("ساخت گروه · ${selected.size} عضو", Modifier.fillMaxWidth()) { if (name.isNotBlank() && selected.isNotEmpty()) onCreate(name.trim(), true, selected.toList()) }
    }
}

@Composable private fun ChatScreen(chat: ChatPreview, messages: MutableList<ChatMessage>, onBack: () -> Unit,
    onInfo: () -> Unit, onChanged: () -> Unit, onClear: () -> Unit, onBlock: () -> Unit) {
    var input by remember { mutableStateOf("") }; var reply by remember { mutableStateOf<ChatMessage?>(null) }
    var editing by remember { mutableStateOf<ChatMessage?>(null) }; var selected by remember { mutableStateOf<ChatMessage?>(null) }
    var searchOpen by remember { mutableStateOf(false) }; var search by remember { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }; var attach by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf("") }; var toast by remember { mutableStateOf("") }
    val clipboard = LocalClipboardManager.current
    Column(Modifier.fillMaxSize().padding(horizontal = 13.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp).background(SurfaceDark, RoundedCornerShape(20.dp)).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            VText("‹", 32, Modifier.clickable { onBack() }); Spacer(Modifier.width(10.dp)); Avatar(chat.initial)
            Column(Modifier.weight(1f).clickable { onInfo() }.padding(horizontal = 10.dp)) { VText(chat.name, 15, bold = true); VText(if (chat.isGroup) "${chat.members.size} عضو" else "آخرین بازدید اخیراً", 10, color = Muted) }
            Box { VText("⋮", 25, Modifier.clickable { menu = true }, color = Muted); DropdownMenu(menu, { menu = false }) {
                listOf("جست‌وجو در گفتگو", "پاک‌کردن تاریخچه گفتگو", "مسدودکردن مخاطب").filterNot { it == "مسدودکردن مخاطب" && chat.isGroup }.forEach { option ->
                    DropdownMenuItem(text = { VText(option, 13) }, onClick = { menu = false; when (option) { "جست‌وجو در گفتگو" -> searchOpen = true; "پاک‌کردن تاریخچه گفتگو" -> confirm = "clear"; else -> confirm = "block" } })
                }
            } }
        }
        if (searchOpen) { Row(verticalAlignment = Alignment.CenterVertically) { VInput(search, { search = it }, "جست‌وجو در پیام‌ها", Modifier.weight(1f)); VText("×", 24, Modifier.clickable { searchOpen = false; search = "" }) } }
        if (reply != null) Row(Modifier.fillMaxWidth().background(SurfaceDark, RoundedCornerShape(12.dp)).padding(8.dp)) { VText("پاسخ به: ${reply!!.text}", 11, color = Muted, modifier = Modifier.weight(1f)); VText("×", 18, Modifier.clickable { reply = null }) }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(vertical = 12.dp)) {
            itemsIndexed(messages.filter { search.isBlank() || it.text.contains(search, true) }) { _, m ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = if (m.mine) Arrangement.Start else Arrangement.End) {
                    Column(Modifier.widthIn(max = 290.dp).background(if (m.mine) Accent else MessageColor, RoundedCornerShape(17.dp))
                        .clickable { selected = m }.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        if (chat.isGroup && !m.mine) VText(m.sender, 10, color = Color(0xFFB8D0FF), bold = true)
                        if (m.reply.isNotBlank()) VText("پاسخ: ${m.reply}", 10, color = Color.White.copy(alpha = .7f))
                        VText(if (m.deletedForAll) "این پیام حذف شده است" else m.text, 14, color = Color.White)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                            if (m.edited) VText("ویرایش‌شده · ", 9, color = Color.White.copy(alpha = .65f))
                            VText(m.time, 9, color = Color.White.copy(alpha = .7f))
                            if (m.mine) VText(if (m.status >= 3) "  ✓✓" else if (m.status == 2) "  ✓✓" else "  ✓", 10, color = if (m.status >= 3) Color(0xFFB8D5FF) else Color.White.copy(alpha = .7f))
                        }
                    }
                }
            }
        }
        if (toast.isNotBlank()) { VText(toast, 11, color = Accent, modifier = Modifier.padding(4.dp)); LaunchedEffect(toast) { kotlinx.coroutines.delay(1800); toast = "" } }
        Row(
            Modifier.fillMaxWidth()
                .padding(top = 8.dp, bottom = 12.dp)
                .heightIn(min = 62.dp)
                .background(SurfaceDark, RoundedCornerShape(28.dp))
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // دکمه ارسال در سمت راست و دقیقاً وسط نوار قرار می‌گیرد.
            Box(
                Modifier.size(42.dp)
                    .align(Alignment.CenterVertically)
                    .background(Accent, CircleShape)
                    .clickable {
                        if (input.isNotBlank()) {
                            if (editing != null) {
                                editing!!.text = input.trim()
                                editing!!.edited = true
                                editing = null
                            } else {
                                messages.add(ChatMessage(input.trim(), true, currentTime(), reply = reply?.text ?: ""))
                            }
                            input = ""
                            reply = null
                            onChanged()
                        }
                    },
                contentAlignment = Alignment.Center
            ) { VText("➤", 18) }

            Spacer(Modifier.width(10.dp))
            BasicTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f).heightIn(min = 34.dp).align(Alignment.CenterVertically),
                textStyle = TextStyle(
                    color = Color.White,
                    fontSize = 14.sp,
                    textAlign = TextAlign.Start,
                    lineHeight = 20.sp
                ),
                decorationBox = { inner ->
                    Box(Modifier.fillMaxWidth().heightIn(min = 34.dp), contentAlignment = Alignment.CenterStart) {
                        if (input.isEmpty()) VText(if (editing == null) "پیامت رو بنویس..." else "ویرایش پیام...", 12, color = Muted)
                        inner()
                    }
                }
            )
            Spacer(Modifier.width(10.dp))
            Box(
                Modifier.size(38.dp).align(Alignment.CenterVertically)
                    .clickable { toast = "ضبط صوت در این نسخه نمایشی است؛ برای ضبط واقعی باید مجوز و ذخیره‌سازی صوت اضافه شود." },
                contentAlignment = Alignment.Center
            ) { VText("●", 17, color = Muted) }
            Spacer(Modifier.width(6.dp))
            Box {
                VText("＋", 25, Modifier.clickable { attach = true }, color = Muted)
                DropdownMenu(attach, { attach = false }) {
                    listOf("عکس و ویدئو", "فایل", "دوربین", "موقعیت مکانی").forEach { item ->
                        DropdownMenuItem(
                            text = { VText(item, 13) },
                            onClick = {
                                attach = false
                                toast = "$item در نسخه محلی آماده‌سازی شده؛ ارسال واقعی به سرور نیاز دارد."
                            }
                        )
                    }
                }
            }
        }
    }
    if (selected != null) AlertDialog(onDismissRequest = { selected = null }, containerColor = SurfaceDark,
        title = { VText("عملیات پیام", 17, bold = true) }, text = { Column {
            val options = mutableListOf("پاسخ", "بازنشر", "کپی متن")
            if (selected!!.mine) options.add("ویرایش")
            options.add("حذف برای خودم"); if (selected!!.mine) options.add("حذف برای همه")
            options.forEach { action -> TextButton(onClick = {
                val m = selected!!; selected = null
                when (action) {
                    "پاسخ" -> reply = m
                    "بازنشر" -> { messages.add(ChatMessage(m.text, true, currentTime(), reply = "بازنشر از ${m.sender}")); onChanged() }
                    "کپی متن" -> { clipboard.setText(AnnotatedString(m.text)); toast = "متن کپی شد" }
                    "ویرایش" -> { editing = m; input = m.text }
                    "حذف برای خودم" -> { messages.remove(m); onChanged() }
                    "حذف برای همه" -> { m.deletedForAll = true; m.text = ""; onChanged() }
                }
            }) { VText(action, 13) } }
        } }, confirmButton = { TextButton(onClick = { selected = null }) { VText("بستن") } })
    if (confirm.isNotBlank()) AlertDialog(onDismissRequest = { confirm = "" }, containerColor = SurfaceDark,
        title = { VText(if (confirm == "clear") "پاک‌کردن تاریخچه" else "مسدودکردن مخاطب", 17, bold = true) },
        text = { VText(if (confirm == "clear") "تمام پیام‌های این گفتگو پاک شوند؟" else "این مخاطب از فهرست گفتگوها حذف شود؟", 13, color = Muted) },
        confirmButton = { TextButton(onClick = { val action = confirm; confirm = ""; if (action == "clear") onClear() else onBlock() }) { VText("تأیید") } },
        dismissButton = { TextButton(onClick = { confirm = "" }) { VText("انصراف") } })
}

@Composable
private fun GroupInfoScreen(
    chat: ChatPreview,
    onBack: () -> Unit,
    onMember: (String) -> Unit,
    onUpdate: (String, String) -> Unit
) {
    var editing by remember { mutableStateOf(false) }
    var name by remember(chat.id) { mutableStateOf(chat.name) }
    var desc by remember(chat.id) { mutableStateOf(chat.description) }
    var memberToManage by remember { mutableStateOf<String?>(null) }
    var pendingRemoval by remember { mutableStateOf<String?>(null) }

    val isOwner = chat.owner == "شما"
    val isAdmin = isOwner || "شما" in chat.admins

    Column(
        Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        Header("اطلاعات گروه", onBack)
        Spacer(Modifier.height(22.dp))
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Avatar(chat.initial, 76)
        }
        Spacer(Modifier.height(12.dp))
        VText(chat.name, 22, modifier = Modifier.fillMaxWidth(), bold = true, maxLines = 2)
        Spacer(Modifier.height(4.dp))
        VText(
            "${chat.members.size} عضو · ${chat.admins.size + 1} مدیر و مالک",
            12, color = Muted, maxLines = 1
        )
        if (chat.description.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            VText(chat.description, 13, color = Muted, maxLines = 4)
        }

        if (isOwner) {
            Spacer(Modifier.height(18.dp))
            VButton("ویرایش گروه", Modifier.fillMaxWidth()) { editing = true }
        }

        Spacer(Modifier.height(20.dp))
        VText("اعضای گروه", 16, bold = true)
        Spacer(Modifier.height(10.dp))

        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 12.dp)
        ) {
            items(chat.members.distinct(), key = { it }) { member ->
                val memberIsOwner = member == chat.owner
                val memberIsAdmin = member in chat.admins
                val canManageThisMember = member != "شما" &&
                    !memberIsOwner &&
                    (isOwner || (isAdmin && !memberIsAdmin))

                Row(
                    Modifier.fillMaxWidth()
                        .background(SurfaceDark, RoundedCornerShape(16.dp))
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        Modifier.weight(1f).clickable { onMember(member) },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Avatar(member.take(1))
                        Spacer(Modifier.width(10.dp))
                        VText(member, 14, modifier = Modifier.weight(1f), maxLines = 1)
                        if (memberIsOwner) {
                            VText("مالک", 11, color = Accent, bold = true)
                        } else if (memberIsAdmin) {
                            VText("مدیر", 11, color = Accent, bold = true)
                        }
                    }
                    if (canManageThisMember) {
                        Spacer(Modifier.width(8.dp))
                        VText(
                            "⋮", 22,
                            Modifier.clickable { memberToManage = member },
                            color = Muted
                        )
                    }
                }
            }
        }
    }

    if (editing) {
        AlertDialog(
            onDismissRequest = { editing = false },
            containerColor = SurfaceDark,
            title = { VText("ویرایش گروه", 17, bold = true) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    VInput(name, { name = it }, "نام گروه")
                    VInput(desc, { desc = it }, "توضیحات گروه")
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (name.isNotBlank()) onUpdate(name.trim(), desc.trim())
                    editing = false
                }) { VText("ذخیره", 14) }
            },
            dismissButton = {
                TextButton(onClick = { editing = false }) { VText("انصراف", 14) }
            }
        )
    }

    memberToManage?.let { member ->
        val memberIsAdmin = member in chat.admins
        AlertDialog(
            onDismissRequest = { memberToManage = null },
            containerColor = SurfaceDark,
            title = { VText("مدیریت عضو", 17, bold = true) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (isOwner) {
                        if (memberIsAdmin) {
                            TextButton(onClick = {
                                chat.admins.remove(member)
                                memberToManage = null
                            }) { VText("حذف نقش مدیر", 14) }
                        } else {
                            TextButton(onClick = {
                                chat.admins.add(member)
                                memberToManage = null
                            }) { VText("ارتقا به مدیر", 14) }
                        }
                    }
                    TextButton(onClick = {
                        pendingRemoval = member
                        memberToManage = null
                    }) { VText("حذف از گروه", 14, color = Color(0xFFFF7777)) }
                }
            },
            confirmButton = {
                TextButton(onClick = { memberToManage = null }) { VText("بستن", 14) }
            }
        )
    }

    pendingRemoval?.let { member ->
        AlertDialog(
            onDismissRequest = { pendingRemoval = null },
            containerColor = SurfaceDark,
            title = { VText("حذف عضو", 17, bold = true) },
            text = { VText("آیا مطمئنی $member از گروه حذف شود؟", 13, color = Muted) },
            confirmButton = {
                TextButton(onClick = {
                    chat.members.remove(member)
                    chat.admins.remove(member)
                    pendingRemoval = null
                }) { VText("حذف", 14, color = Color(0xFFFF7777)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingRemoval = null }) { VText("انصراف", 14) }
            }
        )
    }
}

@Composable
private fun ProfileScreen(name: String, own: Boolean, onBack: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        Header("پروفایل", onBack)
        Spacer(Modifier.height(35.dp))

        Avatar(name.take(1), 82)
        Spacer(Modifier.height(14.dp))
        VText(name, 22, bold = true)
        Spacer(Modifier.height(4.dp))
        VText("@${name.replace(" ", "_").lowercase()}", 12, color = Muted)
        Spacer(Modifier.height(12.dp))
        VText("در حال ساختن تجربه‌ای بهتر برای ارتباط", 13, color = Muted)

        // فضای انعطاف‌پذیر، دکمه را به پایین صفحه منتقل می‌کند.
        Spacer(Modifier.weight(1f))

        if (!own) {
            VButton(
                title = "ارسال پیام",
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
            ) {
                onBack()
            }
        }
    }
}

@Composable
private fun SettingsDetailScreen(
    page: String,
    language: String,
    onLanguage: (String) -> Unit,
    privacyValues: Map<String, String>,
    onPrivacyChange: (String, String) -> Unit,
    onBack: () -> Unit,
    profileName: String,
    onName: (String) -> Unit,
    username: String,
    onUsername: (String) -> Unit,
    bio: String,
    onBio: (String) -> Unit,
    phone: String,
    onPhone: (String) -> Unit
) {
    Column(
        Modifier.fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        val pageTitle = if (language == "English") when (page) {
            "حساب کاربری" -> "Account"; "حریم خصوصی و امنیت" -> "Privacy & Security"; "اعلان‌ها" -> "Notifications"
            "گفتگوها" -> "Chats"; "زبان" -> "Language"; else -> "About VYRO"
        } else page
        Header(pageTitle, onBack)
        when (page) {
            "حساب کاربری" -> {
                var n by remember(page) { mutableStateOf(profileName) }
                var u by remember(page) { mutableStateOf(username) }
                var b by remember(page) { mutableStateOf(bio) }
                VInput(n, { n = it }, "نام نمایشی")
                VInput(u, { u = it }, "نام کاربری با @")
                VInput(b, { b = it }, "بیوگرافی")
                VButton("ذخیره تغییرات", Modifier.fillMaxWidth()) {
                    onName(n)
                    onUsername(if (u.startsWith("@")) u else "@$u")
                    onBio(b)
                }
                Spacer(Modifier.height(6.dp))
                SettingsRow("دستگاه‌های فعال") {}
                SettingsRow("خروج از دستگاه‌های دیگر") {}
                SettingsRow("حذف حساب کاربری") {}
            }
            "حریم خصوصی و امنیت" -> {
                val keys = listOf("phone", "photo", "last_seen", "online")
                val titlesFa = listOf("چه کسی شماره تلفن را ببیند؟", "چه کسی عکس پروفایل را ببیند؟", "چه کسی آخرین بازدید را ببیند؟", "چه کسی وضعیت آنلاین را ببیند؟")
                val titlesEn = listOf("Who can see my phone number?", "Who can see my profile photo?", "Who can see my last seen?", "Who can see my online status?")
                var editingPrivacy by remember { mutableStateOf<Pair<String, String>?>(null) }
                keys.forEachIndexed { index, key ->
                    Column(Modifier.fillMaxWidth().background(SurfaceDark, RoundedCornerShape(16.dp)).clickable { editingPrivacy = key to (if (language == "English") titlesEn[index] else titlesFa[index]) }.padding(14.dp)) {
                        VText(if (language == "English") titlesEn[index] else titlesFa[index], 13, bold = true)
                        Spacer(Modifier.height(5.dp))
                        val currentPrivacy = privacyValues[key] ?: "مخاطبین من"
                        VText(if (language == "English") when (currentPrivacy) { "همه" -> "Everyone"; "هیچ‌کس" -> "Nobody"; else -> "My contacts" } else currentPrivacy, 12, color = Accent)
                    }
                }
                SettingsRow("فهرست مسدودشده‌ها") { }
                if (editingPrivacy != null) {
                    val pair = editingPrivacy!!
                    AlertDialog(onDismissRequest = { editingPrivacy = null }, containerColor = SurfaceDark,
                        title = { VText(pair.second, 16, bold = true) },
                        text = { Column {
                            listOf("همه", "مخاطبین من", "هیچ‌کس").forEach { option ->
                                val optionLabel = if (language == "English") when (option) { "همه" -> "Everyone"; "هیچ‌کس" -> "Nobody"; else -> "My contacts" } else option
                                Row(Modifier.fillMaxWidth().clickable { onPrivacyChange(pair.first, option); editingPrivacy = null }.padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                                    RadioButton(selected = (privacyValues[pair.first] ?: "مخاطبین من") == option, onClick = { onPrivacyChange(pair.first, option); editingPrivacy = null })
                                    Spacer(Modifier.width(8.dp)); VText(optionLabel, 14)
                                }
                            }
                        } }, confirmButton = { TextButton(onClick = { editingPrivacy = null }) { VText(if (language == "English") "Close" else "بستن", 14) } })
                }
            }
            "اعلان‌ها" -> {
                ToggleRow("اعلان پیام‌ها")
                ToggleRow("اعلان گروه‌ها")
                ToggleRow("صدای اعلان‌ها")
            }
            "گفتگوها" -> {
                SettingsRow("ذخیره رسانه‌ها") {}
                SettingsRow("مدیریت داده‌ها") {}
                SettingsRow("تاریخچه گفتگوها") {}
            }
            "زبان" -> {
                VText(if (language == "English") "App language" else "زبان برنامه", 15, bold = true)
                LanguageOption(
                    title = "فارسی",
                    selected = language == "فارسی",
                    onClick = { onLanguage("فارسی") }
                )
                LanguageOption(
                    title = "English",
                    selected = language == "English",
                    onClick = { onLanguage("English") }
                )
                VText(
                    if (language == "English") "Your language preference is saved." else "زبان انتخاب‌شده ذخیره می‌شود.",
                    11, color = Muted
                )
            }
            "درباره وایرو" -> {
                VText("VYRO", 28, bold = true)
                VText("نسخه 1.0", 12, color = Muted)
                VText("وایرو؛ بستری برای ارتباط ساده، سریع و امن.", 14)
            }
        }
    }
}

@Composable
private fun LanguageOption(
    title: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (selected) MessageColor else SurfaceDark,
                RoundedCornerShape(16.dp)
            )
            .clickable { onClick() }
            .padding(horizontal = 15.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        VText(
            title,
            14,
            modifier = Modifier.weight(1f),
            bold = selected
        )

        if (selected) {
            VText("✓", 17, color = Accent, bold = true)
        }
    }
}

@Composable
private fun ToggleRow(title: String) {
    var enabled by remember { mutableStateOf(true) }
    Row(
        Modifier.fillMaxWidth()
            .background(SurfaceDark, RoundedCornerShape(16.dp))
            .clickable { enabled = !enabled }
            .padding(horizontal = 15.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        VText(title, 14, modifier = Modifier.weight(1f))
        VText(if (enabled) "روشن" else "خاموش", 12, color = if (enabled) Accent else Muted)
    }
}

@Composable
private fun SettingsRow(title: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .heightIn(min = 54.dp)
            .background(SurfaceDark, RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .padding(horizontal = 15.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        VText(title, 14, modifier = Modifier.weight(1f), maxLines = 2)
        Spacer(Modifier.width(8.dp))
        VText("‹", 22, color = Muted)
    }
}

@Composable private fun Header(title: String, onBack: () -> Unit) { Row(verticalAlignment = Alignment.CenterVertically) { VText("‹", 32, Modifier.clickable { onBack() }); Spacer(Modifier.width(10.dp)); VText(title, 21, bold = true) } }
@Composable private fun Avatar(text: String, size: Int = 46) { Box(Modifier.size(size.dp).background(MessageColor, CircleShape), contentAlignment = Alignment.Center) { VText(text.take(1), (size / 2.4f).toInt(), bold = true) } }
@Composable
private fun VText(
    text: String,
    size: Int = 14,
    modifier: Modifier = Modifier,
    color: Color = Color.White,
    bold: Boolean = false,
    maxLines: Int = Int.MAX_VALUE
) {
    val direction = LocalLayoutDirection.current
    Text(
        text = text,
        modifier = modifier,
        color = color,
        fontSize = size.sp,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        maxLines = maxLines,
        textAlign = if (direction == LayoutDirection.Rtl) TextAlign.Right else TextAlign.Left
    )
}
@Composable private fun VInput(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier) { BasicTextField(value, onChange, modifier.fillMaxWidth().background(SurfaceDark, RoundedCornerShape(15.dp)).padding(14.dp), textStyle = TextStyle(color = Color.White, fontSize = 14.sp), decorationBox = { inner -> Box { if (value.isEmpty()) VText(hint, 13, color = Muted); inner() } }) }
@Composable private fun VButton(title: String, modifier: Modifier = Modifier, onClick: () -> Unit) { Box(modifier.background(Accent, RoundedCornerShape(16.dp)).clickable { onClick() }.padding(15.dp), contentAlignment = Alignment.Center) { VText(title, 14, bold = true) } }
