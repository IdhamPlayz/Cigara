package com.example.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.PinConfig
import com.example.ui.theme.BorderOutline
import com.example.ui.theme.DangerRed
import com.example.ui.theme.DangerRedSoft
import com.example.ui.theme.ForestGreen
import com.example.ui.theme.ForestGreenDark
import com.example.ui.theme.ForestGreenLogo
import com.example.ui.theme.ForestGreenSoft
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RosePink
import com.example.ui.theme.RosePinkSoft
import com.example.ui.theme.SlateDark
import com.example.ui.theme.SlateMuted
import com.example.ui.theme.SoftSurface
import kotlinx.coroutines.launch

@Composable
fun PinLockScreen(
    storeName: String,
    userEmail: String,
    pinConfig: PinConfig,
    onVerifyPin: suspend (String) -> Boolean,
    onUnlocked: () -> Unit,
    onResetAndSignOut: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var enteredPin by remember(pinConfig.pinLength) { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var isVerifying by remember { mutableStateOf(false) }
    var showSwitchAccountDialog by remember { mutableStateOf(false) }

    fun submitDigit(digit: String) {
        if (isVerifying || enteredPin.length >= pinConfig.pinLength) return
        errorMessage = null
        val updated = enteredPin + digit
        enteredPin = updated
        if (updated.length == pinConfig.pinLength) {
            isVerifying = true
            scope.launch {
                val ok = onVerifyPin(updated)
                isVerifying = false
                if (ok) {
                    onUnlocked()
                } else {
                    enteredPin = ""
                    errorMessage = "PIN salah. Silakan coba lagi."
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(ForestGreenLogo, ForestGreen, ForestGreenDark)
                )
            )
            .safeDrawingPadding()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp),
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(containerColor = PureWhite),
            elevation = CardDefaults.cardElevation(defaultElevation = 12.dp)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.cigara_logo),
                        contentDescription = "Logo Cigara",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(14.dp))
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = storeName.ifBlank { "CIGARA POS" },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = ForestGreen,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (userEmail.isNotBlank()) {
                            Text(
                                text = userEmail,
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Surface(
                        color = ForestGreenSoft,
                        shape = CircleShape,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = "Layar Terkunci",
                                tint = ForestGreen,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "Masukkan PIN Masuk",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = SlateDark
                    )
                    Text(
                        text = "Ketuk ${pinConfig.pinLength} digit PIN untuk membuka kasir",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateMuted,
                        textAlign = TextAlign.Center
                    )
                }

                if (pinConfig.isDefaultPin) {
                    Surface(
                        color = RosePinkSoft,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, RosePink.copy(alpha = 0.6f))
                    ) {
                        Text(
                            text = "PIN awal: 1234 • Dapat diubah di Pengaturan",
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateDark,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                }

                // PIN Dots Indicator
                PinDotsIndicator(
                    pinLength = pinConfig.pinLength,
                    enteredLength = enteredPin.length,
                    hasError = errorMessage != null,
                    modifier = Modifier
                        .padding(vertical = 4.dp)
                        .testTag("pin_dots_row")
                )

                if (errorMessage != null) {
                    Surface(
                        color = DangerRedSoft,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pin_error_text")
                    ) {
                        Text(
                            text = errorMessage.orEmpty(),
                            style = MaterialTheme.typography.labelMedium,
                            color = DangerRed,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }
                }

                // Numeric Keypad
                PinNumericKeypad(
                    enabled = !isVerifying,
                    hasInput = enteredPin.isNotEmpty(),
                    onDigitClick = { digit -> submitDigit(digit) },
                    onClearClick = {
                        enteredPin = ""
                        errorMessage = null
                    },
                    onBackspaceClick = {
                        if (enteredPin.isNotEmpty()) {
                            enteredPin = enteredPin.dropLast(1)
                            errorMessage = null
                        }
                    }
                )

                Spacer(modifier = Modifier.height(2.dp))

                TextButton(
                    onClick = { showSwitchAccountDialog = true },
                    colors = ButtonDefaults.textButtonColors(contentColor = SlateMuted),
                    modifier = Modifier.testTag("pin_forgot_or_switch_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Logout,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Lupa PIN / Ganti Akun Google")
                }
            }
        }
    }

    if (showSwitchAccountDialog) {
        AlertDialog(
            onDismissRequest = { showSwitchAccountDialog = false },
            title = { Text("Reset PIN & Keluar Akun?", color = ForestGreen) },
            text = {
                Text(
                    "Aplikasi akan keluar dari akun Google saat ini dan mengatur ulang PIN perangkat ke default (1234) setelah Anda masuk kembali."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showSwitchAccountDialog = false
                        onResetAndSignOut()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DangerRed, contentColor = PureWhite),
                    modifier = Modifier.testTag("confirm_reset_pin_signout")
                ) {
                    Text("Keluar & Reset PIN")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSwitchAccountDialog = false }) {
                    Text("Batal")
                }
            }
        )
    }
}

@Composable
fun PinDotsIndicator(
    pinLength: Int,
    enteredLength: Int,
    hasError: Boolean,
    modifier: Modifier = Modifier
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
    ) {
        repeat(pinLength) { idx ->
            val isFilled = idx < enteredLength
            val dotColor by animateColorAsState(
                targetValue = when {
                    hasError -> DangerRed
                    isFilled -> ForestGreen
                    else -> SoftSurface
                },
                label = "pin_dot_$idx"
            )
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(dotColor)
                    .border(
                        width = 1.5.dp,
                        color = when {
                            hasError -> DangerRed
                            isFilled -> ForestGreen
                            else -> BorderOutline
                        },
                        shape = CircleShape
                    )
            )
        }
    }
}

@Composable
fun PinNumericKeypad(
    enabled: Boolean,
    hasInput: Boolean,
    onDigitClick: (String) -> Unit,
    onClearClick: () -> Unit,
    onBackspaceClick: () -> Unit,
    keyHeight: Dp = 56.dp,
    tagPrefix: String = "pin"
) {
    val rows = listOf(
        listOf("1", "2", "3"),
        listOf("4", "5", "6"),
        listOf("7", "8", "9"),
        listOf("CLEAR", "0", "BACK")
    )
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        rows.forEach { rowKeys ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                rowKeys.forEach { key ->
                    when (key) {
                        "CLEAR" -> {
                            Surface(
                                onClick = onClearClick,
                                enabled = enabled && hasInput,
                                shape = RoundedCornerShape(14.dp),
                                color = SoftSurface,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(keyHeight)
                                    .testTag("${tagPrefix}_key_clear")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "Hapus",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = SlateMuted,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                        "BACK" -> {
                            Surface(
                                onClick = onBackspaceClick,
                                enabled = enabled && hasInput,
                                shape = RoundedCornerShape(14.dp),
                                color = SoftSurface,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(keyHeight)
                                    .testTag("${tagPrefix}_key_backspace")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Backspace,
                                        contentDescription = "Hapus satu digit",
                                        tint = SlateDark
                                    )
                                }
                            }
                        }
                        else -> {
                            Surface(
                                onClick = { onDigitClick(key) },
                                enabled = enabled,
                                shape = RoundedCornerShape(14.dp),
                                color = PureWhite,
                                border = BorderStroke(1.dp, BorderOutline),
                                tonalElevation = 1.dp,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(keyHeight)
                                    .testTag("${tagPrefix}_key_$key")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = key,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = ForestGreenDark
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
