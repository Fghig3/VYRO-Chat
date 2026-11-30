package com.vyro.chat

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Background = Color(0xFF0D0D0F)
private val SurfaceDark = Color(0xFF19191D)
private val Muted = Color(0xFF9A9AA3)
private val Accent = Color(0xFFFFFFFF)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MaterialTheme(colorScheme = darkColorScheme(
                    background = Background,
                    surface = SurfaceDark,
                    primary = Accent,
                    onPrimary = Color.Black,
                    onBackground = Color.White,
                    onSurface = Color.White
                )) {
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

@Composable
private fun VYROApp() {
    var selectedTab by remember { mutableStateOf("گفتگوها") }
    val chats = listOf(
        ChatPreview("علی رضایی", "سلام، خوبی؟", "۱۴:۳۰", "ع", 2),
        ChatPreview("محمد", "فایل رو فرستادم", "دیروز", "م"),
        ChatPreview("گروه دوستان", "امیر: چه خبر؟", "یکشنبه", "گ", 4),
        ChatPreview("سارا", "ممنون بابت کمکت 🌱", "شنبه", "س")
    )

    Surface(modifier = Modifier.fillMaxSize(), color = Background) {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("VYRO", fontSize = 25.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp)
                Text("＋", fontSize = 28.sp, color = Color.White)
            }

            Spacer(Modifier.size(28.dp))
            Text(
                text = selectedTab,
                fontSize = 27.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            Spacer(Modifier.size(8.dp))
            Text(
                text = "ارتباط ساده، سریع و امن",
                fontSize = 13.sp,
                color = Muted
            )
            Spacer(Modifier.size(22.dp))

            if (selectedTab == "گفتگوها") {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(chats) { chat ->
                        ChatRow(chat)
                    }
                }
            } else {
                Box(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "این بخش در نسخه‌های بعدی ساخته می‌شود",
                        color = Muted,
                        fontSize = 14.sp
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth()
                    .background(SurfaceDark, RoundedCornerShape(22.dp))
                    .padding(vertical = 15.dp, horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf("گفتگوها", "مخاطبین", "تنظیمات").forEach { tab ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clickable { selectedTab = tab }.padding(horizontal = 8.dp)
                    ) {
                        Text(
                            text = when (tab) {
                                "گفتگوها" -> "◉"
                                "مخاطبین" -> "◎"
                                else -> "⚙"
                            },
                            color = if (selectedTab == tab) Color.White else Muted,
                            fontSize = 19.sp
                        )
                        Spacer(Modifier.size(4.dp))
                        Text(
                            text = tab,
                            color = if (selectedTab == tab) Color.White else Muted,
                            fontSize = 11.sp,
                            fontWeight = if (selectedTab == tab) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatRow(chat: ChatPreview) {
    Row(
        modifier = Modifier.fillMaxWidth()
            .background(SurfaceDark, RoundedCornerShape(20.dp))
            .clickable { }
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(50.dp).background(Color(0xFF303038), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(chat.initial, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)
        }
        Spacer(Modifier.size(12.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
            Text(chat.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            Spacer(Modifier.size(5.dp))
            Text(chat.message, fontSize = 12.sp, color = Muted)
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.Center) {
            Text(chat.time, fontSize = 10.sp, color = Muted)
            if (chat.unread > 0) {
                Spacer(Modifier.size(7.dp))
                Box(
                    modifier = Modifier.background(Color.White, CircleShape).padding(horizontal = 7.dp, vertical = 3.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(chat.unread.toString(), fontSize = 10.sp, color = Color.Black, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
