package com.nexogram.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexogram.app.R

@Composable
private fun Heading(title: String, subtitle: String) {
    Text(
        text = title,
        modifier = Modifier.fillMaxWidth(),
        textAlign = TextAlign.Center,
        fontSize = 26.sp,
        fontWeight = FontWeight.Bold,
        color = Color.White,
    )
    Spacer(Modifier.height(8.dp))
    Text(
        text = subtitle,
        modifier = Modifier.fillMaxWidth(),
        textAlign = TextAlign.Center,
        fontSize = 15.sp,
        color = NexoColors.TextSecondary,
    )
}

@Composable
private fun ErrorText(error: String?) {
    if (error != null) {
        Spacer(Modifier.height(12.dp))
        Text(
            text = error,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
            color = NexoColors.Error,
            fontSize = 14.sp,
        )
    }
}

// ---------- 1. Почта ----------

@Composable
fun EmailScreen(
    state: AuthUiState,
    onEmailChange: (String) -> Unit,
    onContinue: () -> Unit,
) {
    NexoScreen {
        Spacer(Modifier.height(64.dp))
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Image(
                painter = painterResource(R.drawable.ic_logo),
                contentDescription = null,
                modifier = Modifier.size(88.dp),
                contentScale = ContentScale.Fit,
            )
            Spacer(Modifier.height(4.dp))
            Text("NexoGram", fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
        }
        Spacer(Modifier.height(48.dp))
        Heading("Введите почту", "Мы отправим 6-значный код на этот адрес")
        Spacer(Modifier.height(28.dp))
        NexoTextField(
            value = state.email,
            onValueChange = onEmailChange,
            placeholder = "name@gmail.com",
            keyboardType = KeyboardType.Email,
            onDone = onContinue,
        )
        ErrorText(state.error)
        Spacer(Modifier.weight(1f))
        PrimaryButton(
            text = "Продолжить",
            enabled = isValidEmail(state.email),
            loading = state.loading,
            onClick = onContinue,
        )
        Spacer(Modifier.height(16.dp))
    }
}

// ---------- 2. Код из письма ----------

@Composable
fun CodeScreen(
    state: AuthUiState,
    onCodeChange: (String) -> Unit,
    onBack: () -> Unit,
    onResend: () -> Unit,
) {
    NexoScreen {
        Spacer(Modifier.height(12.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = "Назад",
            tint = Color.White,
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .clickable(onClick = onBack)
                .padding(8.dp),
        )
        Spacer(Modifier.height(40.dp))
        Heading(
            title = "Мы отправили код",
            subtitle = "Введите 6 цифр из письма на ${state.email}.\nЕсли письма нет, проверьте папку «Спам»",
        )
        Spacer(Modifier.height(32.dp))
        CodeInput(
            code = state.code,
            length = AuthViewModel.CODE_LENGTH,
            isError = state.error != null,
            onChange = onCodeChange,
        )
        ErrorText(state.error)
        Spacer(Modifier.height(24.dp))
        if (state.loading) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                androidx.compose.material3.CircularProgressIndicator(
                    modifier = Modifier.size(28.dp),
                    color = NexoColors.Accent,
                    strokeWidth = 3.dp,
                )
            }
        }
        Spacer(Modifier.weight(1f))
        Box(Modifier.fillMaxWidth().padding(bottom = 20.dp), contentAlignment = Alignment.Center) {
            if (state.resendIn > 0) {
                Text(
                    text = "Отправить ещё раз можно через ${formatTime(state.resendIn)}",
                    color = NexoColors.TextSecondary,
                    fontSize = 14.sp,
                )
            } else {
                TextButton(onClick = onResend, enabled = !state.loading) {
                    Text("Отправить код ещё раз", color = NexoColors.Accent, fontSize = 15.sp)
                }
            }
        }
    }
}

private fun formatTime(seconds: Int) = "%d:%02d".format(seconds / 60, seconds % 60)

// ---------- 3. Имя (регистрация) ----------

@Composable
fun NameScreen(
    state: AuthUiState,
    onNameChange: (String) -> Unit,
    onSubmit: () -> Unit,
) {
    NexoScreen {
        Spacer(Modifier.height(120.dp))
        Heading("Как вас зовут?", "Это имя увидят ваши контакты")
        Spacer(Modifier.height(28.dp))
        NexoTextField(
            value = state.name,
            onValueChange = onNameChange,
            placeholder = "Имя",
            keyboardType = KeyboardType.Text,
            onDone = onSubmit,
        )
        ErrorText(state.error)
        Spacer(Modifier.weight(1f))
        PrimaryButton(
            text = "Готово",
            enabled = state.name.trim().length >= 2,
            loading = state.loading,
            onClick = onSubmit,
        )
        Spacer(Modifier.height(16.dp))
    }
}

// ---------- 4. Заглушка главного экрана ----------

@Composable
fun HomeScreen(state: AuthUiState, onLogout: () -> Unit) {
    val name = state.user?.name ?: state.name
    NexoScreen {
        Spacer(Modifier.height(120.dp))
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier.size(88.dp).clip(CircleShape).background(NexoColors.Accent),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = name.trim().take(1).uppercase(),
                    fontSize = 40.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
            }
            Spacer(Modifier.height(20.dp))
            Text(name, fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Spacer(Modifier.height(4.dp))
            Text(state.user?.email.orEmpty(), fontSize = 15.sp, color = NexoColors.TextSecondary)
            Spacer(Modifier.height(32.dp))
            Text(
                text = "Вход выполнен. Здесь появится список чатов.",
                fontSize = 15.sp,
                color = NexoColors.TextSecondary,
                textAlign = TextAlign.Center,
            )
        }
        Spacer(Modifier.weight(1f))
        TextButton(onClick = onLogout, modifier = Modifier.fillMaxWidth()) {
            Text("Выйти", color = NexoColors.Error, fontSize = 16.sp)
        }
        Spacer(Modifier.height(16.dp))
    }
}
