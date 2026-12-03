
package com.vyro.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun LoginScreen(
    onLoginSuccess: (ApiClient.LoginResult) -> Unit
) {
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF080A09))
            .padding(25.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            "VYRO",
            color = Color.White,
            fontSize = 38.sp,
            fontWeight = FontWeight.Bold
        )

        Text(
            "CHAT",
            color = Color(0xFF36745C),
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(Modifier.height(45.dp))

        Text(
            "ورود به حساب کاربری",
            color = Color.White,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(Modifier.height(25.dp))

        BasicTextField(
            value = username,
            onValueChange = { username = it },
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF14251E), RoundedCornerShape(15.dp))
                .padding(16.dp),
            singleLine = true,
            textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
            decorationBox = { inner ->
                Box {
                    if (username.isEmpty()) {
                        Text("نام کاربری", color = Color(0xFFA5AEA9))
                    }
                    inner()
                }
            }
        )

        Spacer(Modifier.height(13.dp))

        BasicTextField(
            value = password,
            onValueChange = { password = it },
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF14251E), RoundedCornerShape(15.dp))
                .padding(16.dp),
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
            decorationBox = { inner ->
                Box {
                    if (password.isEmpty()) {
                        Text("رمز عبور", color = Color(0xFFA5AEA9))
                    }
                    inner()
                }
            }
        )

        Spacer(Modifier.height(15.dp))

        if (error.isNotBlank()) {
            Text(error, color = Color(0xFFFF7777), fontSize = 12.sp)
            Spacer(Modifier.height(10.dp))
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    if (loading) Color(0xFF285B4A) else Color(0xFF36745C),
                    RoundedCornerShape(15.dp)
                )
                .clickable {
                    if (!loading && username.isNotBlank() && password.isNotBlank()) {
                        loading = true
                        error = ""

                        ApiClient.login(
                            username.trim(),
                            password
                        ) { result ->
                            loading = false
                            result.fold(
                                onSuccess = { onLoginSuccess(it) },
                                onFailure = {
                                    error = it.message ?: "ورود ناموفق بود"
                                }
                            )
                        }
                    } else if (username.isBlank() || password.isBlank()) {
                        error = "نام کاربری و رمز عبور را وارد کن"
                    }
                }
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                if (loading) "در حال ورود..." else "ورود",
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
