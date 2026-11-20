package com.example.ui

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PointOfSale
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.Formatters
import com.example.model.SubscriptionPayment
import com.example.model.TenantProfile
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
import com.example.ui.theme.SoftSurface
import com.example.ui.theme.SuccessGreen
import com.example.viewmodel.SubscriptionUiSummary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminDashboardScreen(
    currentUserId: String,
    adminEmail: String,
    tenantsState: UiState<List<TenantProfile>>,
    selectedTenant: TenantProfile?,
    subscriptionSummary: SubscriptionUiSummary,
    vouchersState: UiState<List<VoucherToken>>,
    paymentsState: UiState<List<SubscriptionPayment>>,
    isBusy: Boolean,
    onSelectTenant: (String) -> Unit,
    onSwitchToPos: () -> Unit,
    onSignOut: () -> Unit,
    onExtendDays: (Long) -> Unit,
    onSetExpiryMs: (Long) -> Unit,
    onToggleLock: (Boolean) -> Unit,
    onGenerateVoucher: (customCode: String, durationDays: Long) -> Unit,
    onUpdateBillingConfig: (priceMonthly: Long, priceQuarterly: Long, whatsapp: String, bankInfo: String) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    val sub = subscriptionSummary.status
    val selectedUid = selectedTenant?.userId.orEmpty()
    var showDatePicker by remember { mutableStateOf(false) }
    var customVoucherCode by remember { mutableStateOf("") }
    var voucherDaysText by remember { mutableStateOf("30") }

    var monthlyPriceText by remember(selectedUid, sub?.priceMonthly) {
        mutableStateOf((sub?.priceMonthly ?: 150_000L).toString())
    }
    var quarterlyPriceText by remember(selectedUid, sub?.priceQuarterly) {
        mutableStateOf((sub?.priceQuarterly ?: 400_000L).toString())
    }
    var adminWaText by remember(selectedUid, sub?.adminWhatsapp) {
        mutableStateOf(sub?.adminWhatsapp ?: "6281234567890")
    }
    var adminBankText by remember(selectedUid, sub?.adminBankInfo) {
        mutableStateOf(sub?.adminBankInfo ?: "BCA 8830-1122-9900 a.n. Cigara Tech")
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Admin Header Bar
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = ForestGreen)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.cigara_logo),
                            contentDescription = "Cigara Logo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.AdminPanelSettings,
                                    contentDescription = null,
                                    tint = RosePink,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Panel Admin",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = PureWhite,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = adminEmail.ifBlank { "idhamajja1122@gmail.com" },
                                style = MaterialTheme.typography.labelSmall,
                                color = RosePinkSoft,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onSwitchToPos,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = RosePink,
                                contentColor = SlateDark
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("admin_switch_to_pos_button")
                        ) {
                            Icon(Icons.Rounded.PointOfSale, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Buka Mode POS", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = onSignOut,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = PureWhite),
                            border = BorderStroke(1.dp, PureWhite.copy(alpha = 0.6f)),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("admin_sign_out_button")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = "Keluar", modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Keluar")
                        }
                    }
                }
            }
        }

        // Registered Client Stores Directory
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                border = BorderStroke(1.dp, BorderOutline)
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Storefront, contentDescription = null, tint = ForestGreen)
                            Text("Daftar Toko Klien", style = MaterialTheme.typography.titleMedium, color = ForestGreen)
                        }
                        val count = (tenantsState as? UiState.Success)?.data?.size ?: 0
                        Surface(color = ForestGreenSoft, shape = RoundedCornerShape(8.dp)) {
                            Text(
                                text = "$count Akun",
                                style = MaterialTheme.typography.labelSmall,
                                color = ForestGreenDark,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    when (tenantsState) {
                        is UiState.Loading -> {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                horizontalArrangement = Arrangement.Center
                            ) {
                                CircularProgressIndicator(color = ForestGreen, modifier = Modifier.size(28.dp))
                            }
                        }
                        is UiState.Error -> {
                            Text(
                                text = tenantsState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = DangerRed
                            )
                        }
                        is UiState.Success -> {
                            val tenants = tenantsState.data
                            if (tenants.isEmpty()) {
                                Text(
                                    text = "Belum ada toko klien yang masuk. Saat pengguna login dengan Google di aplikasi mereka, tokonya akan otomatis muncul di sini.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SlateMuted
                                )
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    tenants.forEach { tenant ->
                                        val isSelected = tenant.userId == selectedTenant?.userId
                                        val isSelfAdmin = tenant.userId == currentUserId
                                        Surface(
                                            shape = RoundedCornerShape(14.dp),
                                            color = if (isSelected) ForestGreenSoft else SoftSurface,
                                            border = BorderStroke(
                                                width = if (isSelected) 2.dp else 1.dp,
                                                color = if (isSelected) ForestGreen else BorderOutline
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(14.dp))
                                                .clickable { onSelectTenant(tenant.userId) }
                                                .testTag("tenant_item_${tenant.userId}")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(12.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        Text(
                                                            text = tenant.storeName.ifBlank { "Toko Cigara POS" },
                                                            style = MaterialTheme.typography.titleSmall,
                                                            color = if (isSelected) ForestGreenDark else SlateDark,
                                                            fontWeight = FontWeight.Bold,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        if (isSelfAdmin) {
                                                            Surface(color = RosePinkSoft, shape = RoundedCornerShape(6.dp)) {
                                                                Text(
                                                                    text = "Akun Admin",
                                                                    style = MaterialTheme.typography.labelSmall,
                                                                    color = SlateDark,
                                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                                )
                                                            }
                                                        }
                                                    }
                                                    Text(
                                                        text = tenant.ownerEmail.ifBlank { "UID: ${tenant.userId.take(10)}..." },
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = SlateMuted,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                if (isSelected) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.CheckCircle,
                                                        contentDescription = "Terpilih",
                                                        tint = ForestGreen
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
            }
        }

        // License Status & Quick Controls for selected client
        if (selectedTenant != null) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = PureWhite),
                    border = BorderStroke(1.dp, BorderOutline)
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
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = selectedTenant.storeName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = ForestGreen,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${selectedTenant.ownerEmail} • Paket: ${sub?.planName ?: "-"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SlateMuted
                                )
                            }
                            Surface(
                                color = if (subscriptionSummary.isLockedOrExpired) DangerRedSoft else ForestGreenSoft,
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(
                                    text = when {
                                        !subscriptionSummary.isReady -> "MEMUAT..."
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
                    border = BorderStroke(1.dp, BorderOutline)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Key, contentDescription = null, tint = ForestGreen)
                            Text("Buat Kode Token untuk Klien Ini", style = MaterialTheme.typography.titleMedium, color = ForestGreen)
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
                    Text("Daftar Kode Aktivasi Klien", style = MaterialTheme.typography.titleMedium, color = ForestGreen)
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
                    border = BorderStroke(1.dp, BorderOutline)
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

            // Subscription Payment History
            val paymentList = (paymentsState as? UiState.Success)?.data ?: emptyList()
            if (paymentList.isNotEmpty()) {
                item {
                    Text("Riwayat Aktivasi & Perpanjangan", style = MaterialTheme.typography.titleMedium, color = ForestGreen)
                }
                items(paymentList, key = { it.id }) { pay ->
                    Surface(
                        color = PureWhite,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, BorderOutline),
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
    }

    if (showDatePicker) {
        val dateState = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        dateState.selectedDateMillis?.let { millis ->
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
