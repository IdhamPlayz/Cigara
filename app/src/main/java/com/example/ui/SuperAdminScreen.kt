package com.example.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.model.Formatters
import com.example.model.SubscriptionPayment
import com.example.model.UiState
import com.example.model.VoucherToken
import com.example.ui.theme.BorderOutline
import com.example.ui.theme.DangerRed
import com.example.ui.theme.DangerRedSoft
import com.example.ui.theme.ForestGreen
import com.example.ui.theme.ForestGreenDark
import com.example.ui.theme.ForestGreenSoft
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RosePink
import com.example.ui.theme.RosePinkSoft
import com.example.ui.theme.SlateDark
import com.example.ui.theme.SlateMuted
import com.example.ui.theme.SuccessGreen
import com.example.viewmodel.SubscriptionUiSummary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SuperAdminScreen(
    isUnlocked: Boolean,
    subscriptionSummary: SubscriptionUiSummary,
    vouchersState: UiState<List<VoucherToken>>,
    paymentsState: UiState<List<SubscriptionPayment>>,
    isBusy: Boolean,
    onVerifyPin: (String) -> Boolean,
    onBack: () -> Unit,
    onExtendDays: (Long) -> Unit,
    onSetExpiryMs: (Long) -> Unit,
    onToggleLock: (Boolean) -> Unit,
    onGenerateVoucher: (customCode: String, durationDays: Long) -> Unit,
    onUpdateBillingConfig: (priceMonthly: Long, priceQuarterly: Long, whatsapp: String, bankInfo: String) -> Unit,
    onUpdatePin: (newPin: String, onSuccess: () -> Unit) -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    if (!isUnlocked) {
        var pinInput by remember { mutableStateOf("") }
        var pinVisible by remember { mutableStateOf(false) }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                border = androidx.compose.foundation.BorderStroke(1.dp, BorderOutline)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(
                        Icons.Rounded.AdminPanelSettings,
                        contentDescription = null,
                        tint = ForestGreen,
                        modifier = Modifier.size(48.dp)
                    )
                    Text("Super Admin (/super-admin)", style = MaterialTheme.typography.titleLarge, color = ForestGreen)
                    Text(
                        text = "Masukkan Kata Sandi / PIN Developer untuk mengelola masa aktif langganan, suspend kasir, dan membuat token aktivasi.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateMuted
                    )
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = { pinInput = it },
                        label = { Text("Kata Sandi / PIN Developer") },
                        placeholder = { Text("Masukkan kata sandi atau PIN") },
                        visualTransformation = if (pinVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        trailingIcon = {
                            IconButton(onClick = { pinVisible = !pinVisible }) {
                                Icon(
                                    imageVector = if (pinVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = if (pinVisible) "Sembunyikan kata sandi" else "Lihat kata sandi"
                                )
                            }
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("super_admin_pin_input")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(onClick = onBack, modifier = Modifier.weight(1f)) {
                            Text("Kembali")
                        }
                        Button(
                            onClick = { onVerifyPin(pinInput) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = RosePink,
                                contentColor = SlateDark
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("unlock_super_admin_button")
                        ) {
                            Text("Buka Panel", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
        return
    }

    val sub = subscriptionSummary.status
    var showDatePicker by remember { mutableStateOf(false) }
    var customVoucherCode by remember { mutableStateOf("") }
    var voucherDaysText by remember { mutableStateOf("30") }

    var monthlyPriceText by remember(sub?.priceMonthly) { mutableStateOf((sub?.priceMonthly ?: 150_000L).toString()) }
    var quarterlyPriceText by remember(sub?.priceQuarterly) { mutableStateOf((sub?.priceQuarterly ?: 400_000L).toString()) }
    var adminWaText by remember(sub?.adminWhatsapp) { mutableStateOf(sub?.adminWhatsapp ?: "6281234567890") }
    var adminBankText by remember(sub?.adminBankInfo) { mutableStateOf(sub?.adminBankInfo ?: "BCA 8830-1122-9900 a.n. Cigara Tech") }

    var newPinText by remember { mutableStateOf("") }
    var confirmPinText by remember { mutableStateOf("") }
    var showNewPin by remember { mutableStateOf(false) }
    var pinValidationError by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Kembali", tint = ForestGreen)
                }
                Column {
                    Text("Panel Super Admin", style = MaterialTheme.typography.headlineSmall, color = ForestGreen)
                    Text("Route: /super-admin • Kontrol SaaS Subscription", style = MaterialTheme.typography.labelSmall, color = SlateMuted)
                }
            }
        }

        // License Status & Quick Controls
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                border = androidx.compose.foundation.BorderStroke(1.dp, BorderOutline)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Status Lisensi Toko", style = MaterialTheme.typography.titleMedium, color = ForestGreen)
                            Text("Paket: ${sub?.planName ?: "-"}", style = MaterialTheme.typography.bodySmall, color = SlateMuted)
                        }
                        Surface(
                            color = if (subscriptionSummary.isLockedOrExpired) DangerRedSoft else ForestGreenSoft,
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                text = when {
                                    sub?.locked == true -> "SUSPENDED"
                                    subscriptionSummary.isLockedOrExpired -> "EXPIRED"
                                    else -> "AKTIF (${subscriptionSummary.remainingDays} Hari)"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (subscriptionSummary.isLockedOrExpired) DangerRed else SuccessGreen,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }

                    Text(
                        text = "Jatuh Tempo (Server): ${Formatters.dateTime(sub?.expiredAt)}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontFamily = JetBrainsMonoFontFamily,
                        color = SlateDark
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onExtendDays(30L) },
                            enabled = !isBusy,
                            colors = ButtonDefaults.buttonColors(containerColor = ForestGreen),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("admin_plus_30_button")
                        ) {
                            Text("+30 Hari")
                        }
                        Button(
                            onClick = { onExtendDays(90L) },
                            enabled = !isBusy,
                            colors = ButtonDefaults.buttonColors(containerColor = ForestGreen),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("admin_plus_90_button")
                        ) {
                            Text("+90 Hari")
                        }
                        OutlinedButton(
                            onClick = { showDatePicker = true },
                            enabled = !isBusy,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Tanggal")
                        }
                    }

                    val isCurrentlyLocked = sub?.locked == true
                    Button(
                        onClick = { onToggleLock(!isCurrentlyLocked) },
                        enabled = !isBusy,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isCurrentlyLocked) SuccessGreen else DangerRed,
                            contentColor = PureWhite
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("admin_suspend_toggle_button")
                    ) {
                        Icon(
                            imageVector = if (isCurrentlyLocked) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                            contentDescription = null
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isCurrentlyLocked) "Buka Kunci (Aktifkan Kasir)" else "Kunci Paksa (Suspend)",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Token / Voucher Generator
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                border = androidx.compose.foundation.BorderStroke(1.dp, BorderOutline)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Key, contentDescription = null, tint = ForestGreen)
                        Text("Generator Kode Token Aktivasi", style = MaterialTheme.typography.titleMedium, color = ForestGreen)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = customVoucherCode,
                            onValueChange = { customVoucherCode = it.uppercase() },
                            label = { Text("Kode (Kosong = Acak)") },
                            placeholder = { Text("CGR-2026-VIP") },
                            singleLine = true,
                            modifier = Modifier.weight(1.4f)
                        )
                        OutlinedTextField(
                            value = voucherDaysText,
                            onValueChange = { voucherDaysText = it.filter { c -> c.isDigit() } },
                            label = { Text("Hari") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(0.7f)
                        )
                    }
                    Button(
                        onClick = {
                            onGenerateVoucher(customVoucherCode, voucherDaysText.toLongOrNull() ?: 30L)
                            customVoucherCode = ""
                        },
                        enabled = !isBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = RosePink, contentColor = SlateDark),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("generate_voucher_button")
                    ) {
                        Icon(Icons.Rounded.AddCircle, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Buat Token Sekali Pakai", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Generated Vouchers List
        val voucherList = (vouchersState as? UiState.Success)?.data ?: emptyList()
        if (voucherList.isNotEmpty()) {
            item {
                Text("Daftar Kode Aktivasi", style = MaterialTheme.typography.titleMedium, color = ForestGreen)
            }
            items(voucherList, key = { it.code }) { v ->
                Surface(
                    color = if (v.used) MaterialTheme.colorScheme.surfaceVariant else ForestGreenSoft,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = v.code,
                                style = MaterialTheme.typography.titleSmall,
                                fontFamily = JetBrainsMonoFontFamily,
                                color = if (v.used) SlateMuted else ForestGreenDark,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "+${v.durationDays} hari • ${if (v.used) "Sudah dipakai (Hangus)" else "Tersedia"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (v.used) DangerRed else ForestGreen
                            )
                        }
                        if (!v.used) {
                            IconButton(onClick = {
                                clipboard.setText(AnnotatedString(v.code))
                                Toast.makeText(context, "Kode ${v.code} disalin.", Toast.LENGTH_SHORT).show()
                            }) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Salin kode", tint = ForestGreen)
                            }
                        }
                    }
                }
            }
        }

        // Billing Config (Package prices & WA Admin)
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                border = androidx.compose.foundation.BorderStroke(1.dp, BorderOutline)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Pengaturan Harga Paket & WA Admin", style = MaterialTheme.typography.titleMedium, color = ForestGreen)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = monthlyPriceText,
                            onValueChange = { monthlyPriceText = it.filter { c -> c.isDigit() } },
                            label = { Text("Harga 1 Bulan (Rp)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = quarterlyPriceText,
                            onValueChange = { quarterlyPriceText = it.filter { c -> c.isDigit() } },
                            label = { Text("Harga 3 Bulan (Rp)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = adminWaText,
                        onValueChange = { adminWaText = it },
                        label = { Text("Nomor WhatsApp Admin (628xxx)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = adminBankText,
                        onValueChange = { adminBankText = it },
                        label = { Text("Info Rekening Bank Admin") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            onUpdateBillingConfig(
                                monthlyPriceText.toLongOrNull() ?: 150_000L,
                                quarterlyPriceText.toLongOrNull() ?: 400_000L,
                                adminWaText,
                                adminBankText
                            )
                        },
                        enabled = !isBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = ForestGreen),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Simpan Pengaturan Paket")
                    }
                }
            }
        }

        // Security: Change Super Admin Password / PIN
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                border = androidx.compose.foundation.BorderStroke(1.dp, BorderOutline)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Security, contentDescription = null, tint = ForestGreen)
                        Text("Ubah Kata Sandi / PIN Super Admin", style = MaterialTheme.typography.titleMedium, color = ForestGreen)
                    }
                    Text(
                        text = "Gunakan 4–20 karakter (angka atau kombinasi huruf) untuk mengamankan akses panel Super Admin.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateMuted
                    )
                    OutlinedTextField(
                        value = newPinText,
                        onValueChange = {
                            newPinText = it
                            pinValidationError = null
                        },
                        label = { Text("Kata Sandi / PIN Baru") },
                        visualTransformation = if (showNewPin) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        trailingIcon = {
                            IconButton(onClick = { showNewPin = !showNewPin }) {
                                Icon(
                                    imageVector = if (showNewPin) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = if (showNewPin) "Sembunyikan" else "Tampilkan"
                                )
                            }
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_new_pin_input")
                    )
                    OutlinedTextField(
                        value = confirmPinText,
                        onValueChange = {
                            confirmPinText = it
                            pinValidationError = null
                        },
                        label = { Text("Konfirmasi Kata Sandi / PIN Baru") },
                        visualTransformation = if (showNewPin) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_confirm_pin_input")
                    )
                    pinValidationError?.let { errText ->
                        Text(
                            text = errText,
                            style = MaterialTheme.typography.bodySmall,
                            color = DangerRed
                        )
                    }
                    Button(
                        onClick = {
                            val trimmed = newPinText.trim()
                            val confirmed = confirmPinText.trim()
                            when {
                                trimmed.length !in 4..20 -> {
                                    pinValidationError = "Kata sandi / PIN harus 4–20 karakter."
                                }
                                trimmed != confirmed -> {
                                    pinValidationError = "Konfirmasi kata sandi tidak cocok."
                                }
                                else -> {
                                    pinValidationError = null
                                    onUpdatePin(trimmed) {
                                        newPinText = ""
                                        confirmPinText = ""
                                    }
                                }
                            }
                        },
                        enabled = !isBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = ForestGreen),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("save_admin_pin_button")
                    ) {
                        Text("Simpan Kata Sandi Baru")
                    }
                }
            }
        }

        // Subscription Payment History
        val paymentList = (paymentsState as? UiState.Success)?.data ?: emptyList()
        if (paymentList.isNotEmpty()) {
            item {
                Text("Riwayat Pembayaran Langganan", style = MaterialTheme.typography.titleMedium, color = ForestGreen)
            }
            items(paymentList, key = { it.id }) { pay ->
                Surface(
                    color = PureWhite,
                    shape = RoundedCornerShape(14.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, BorderOutline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(pay.packageLabel, style = MaterialTheme.typography.titleSmall, color = SlateDark)
                            Text("${pay.method} • Ref: ${pay.referenceCode}", style = MaterialTheme.typography.bodySmall, color = SlateMuted)
                            Text(Formatters.dateTime(pay.createdAt), style = MaterialTheme.typography.labelSmall, color = SlateMuted)
                        }
                        Surface(
                            color = if (pay.status == "PAID") ForestGreenSoft else RosePinkSoft,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = pay.status,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (pay.status == "PAID") ForestGreen else SlateDark,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        val dateState = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        dateState.selectedDateMillis?.let { millis ->
                            // End of selected day
                            onSetExpiryMs(millis + 86_399_000L)
                        }
                        showDatePicker = false
                    }
                ) {
                    Text("Simpan Tanggal")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Batal") }
            }
        ) {
            DatePicker(state = dateState)
        }
    }
}
