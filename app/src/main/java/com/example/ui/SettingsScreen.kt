package com.example.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.CardMembership
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Pin
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.PinConfig
import com.example.data.QrisImageCodec
import com.example.model.Formatters
import kotlinx.coroutines.launch
import com.example.model.OrderType
import com.example.model.PaymentMethod
import com.example.model.StoreSettings
import com.example.model.TransactionLineItem
import com.example.model.TransactionRecord
import com.google.firebase.Timestamp
import com.example.ui.theme.BorderOutline
import com.example.ui.theme.DangerRed
import com.example.ui.theme.ForestGreen
import com.example.ui.theme.ForestGreenDark
import com.example.ui.theme.ForestGreenSoft
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RosePink
import com.example.ui.theme.SlateDark
import com.example.ui.theme.SlateMuted
import com.example.ui.theme.SoftSurface
import com.example.viewmodel.SubscriptionUiSummary

@Composable
fun SettingsScreen(
    settings: StoreSettings,
    subscriptionSummary: SubscriptionUiSummary,
    userEmail: String,
    isBusy: Boolean,
    isLocalPinMode: Boolean = false,
    isSharedMainStore: Boolean = false,
    pinConfig: PinConfig = PinConfig(),
    onSaveSettings: (
        storeName: String,
        storeAddress: String,
        storePhone: String,
        cashierName: String,
        receiptFooter: String,
        taxEnabled: Boolean,
        taxPercent: Long
    ) -> Unit,
    onSaveQrisImage: (String) -> Unit = {},
    onTogglePinEnabled: (Boolean) -> Unit = {},
    onChangePin: (currentPin: String, newPin: String, onDone: () -> Unit) -> Unit = { _, _, _ -> },
    onLockNow: () -> Unit = {},
    onOpenRenewalSheet: () -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var storeName by remember(settings.storeName) { mutableStateOf(settings.storeName) }
    var storeAddress by remember(settings.storeAddress) { mutableStateOf(settings.storeAddress) }
    var storePhone by remember(settings.storePhone) { mutableStateOf(settings.storePhone) }
    var cashierName by remember(settings.cashierName) { mutableStateOf(settings.cashierName) }
    var receiptFooter by remember(settings.receiptFooter) { mutableStateOf(settings.receiptFooter) }
    var taxEnabled by remember(settings.taxEnabled) { mutableStateOf(settings.taxEnabled) }
    var taxPercentText by remember(settings.taxPercent) { mutableStateOf(settings.taxPercent.toString()) }
    var testReceiptPreview by remember { mutableStateOf<Pair<TransactionRecord, StoreSettings>?>(null) }
    var isProcessingQris by remember { mutableStateOf(false) }
    var qrisUploadError by remember { mutableStateOf<String?>(null) }
    var showQrisZoomDialog by remember { mutableStateOf(false) }
    val qrisBitmap = rememberDecodedQrisBitmap(settings.qrisImageBase64)
    val qrisPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isProcessingQris = true
                qrisUploadError = null
                QrisImageCodec.encodeUriToBase64(context, uri)
                    .onSuccess { encoded ->
                        onSaveQrisImage(encoded)
                    }
                    .onFailure { err ->
                        qrisUploadError = err.localizedMessage ?: "Gagal memproses gambar QRIS."
                    }
                isProcessingQris = false
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("Pengaturan Toko & Pajak", style = MaterialTheme.typography.headlineSmall, color = ForestGreen)
        }

        // Subscription card (shown in both PIN Cashier mode & Google mode)
        item {
            val sub = subscriptionSummary.status
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = ForestGreenSoft)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.CardMembership, contentDescription = null, tint = ForestGreen)
                        Text("Status Langganan", style = MaterialTheme.typography.titleMedium, color = ForestGreenDark)
                    }
                    Text(
                        text = "${sub?.planName ?: "-"} • Sisa ${subscriptionSummary.remainingDays} hari",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = SlateDark
                    )
                    Text(
                        text = "Berakhir: ${Formatters.dateTime(sub?.expiredAt)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateMuted
                    )
                    Button(
                        onClick = onOpenRenewalSheet,
                        colors = ButtonDefaults.buttonColors(containerColor = RosePink, contentColor = SlateDark),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("open_renewal_button")
                    ) {
                        Text("Perpanjang Paket", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Store profile & Thermal Receipt Customization + Tax form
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
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ReceiptLong, contentDescription = null, tint = ForestGreen)
                        Text("Kustomisasi Struk Thermal & Pajak", style = MaterialTheme.typography.titleMedium, color = ForestGreen)
                    }
                    Text(
                        text = "Atur nama toko, alamat kop, dan catatan kaki yang tercetak pada struk kasir.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateMuted
                    )

                    OutlinedTextField(
                        value = storeName,
                        onValueChange = { storeName = it.take(100) },
                        label = { Text("Nama Toko (Kop Struk)") },
                        isError = storeName.isBlank(),
                        supportingText = if (storeName.isBlank()) {
                            { Text("Nama toko wajib diisi") }
                        } else null,
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_store_name_input")
                    )
                    OutlinedTextField(
                        value = storeAddress,
                        onValueChange = { storeAddress = it.take(200) },
                        label = { Text("Alamat Toko (Kop Struk)") },
                        minLines = 2,
                        maxLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_store_address_input")
                    )
                    OutlinedTextField(
                        value = storePhone,
                        onValueChange = { storePhone = it.take(40) },
                        label = { Text("No. Telepon Toko") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_store_phone_input")
                    )
                    OutlinedTextField(
                        value = cashierName,
                        onValueChange = { cashierName = it.take(60) },
                        label = { Text("Nama Kasir Aktif") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_cashier_name_input")
                    )
                    OutlinedTextField(
                        value = receiptFooter,
                        onValueChange = { receiptFooter = it.take(250) },
                        label = { Text("Catatan Penutup / Footer Struk") },
                        supportingText = { Text("${receiptFooter.length}/250 karakter • Mendukung beberapa baris") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_receipt_footer_input")
                    )

                    // Live Miniature Receipt Header & Footer Preview
                    Surface(
                        color = SoftSurface,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, BorderOutline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_receipt_mini_preview")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "PRATINJAU KOP & FOOTER STRUK",
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateMuted
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = storeName.ifBlank { "NAMA TOKO" }.uppercase(),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = SlateDark,
                                textAlign = TextAlign.Center
                            )
                            if (storeAddress.isNotBlank()) {
                                Text(
                                    text = storeAddress,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.sp,
                                    color = SlateMuted,
                                    textAlign = TextAlign.Center
                                )
                            }
                            if (storePhone.isNotBlank()) {
                                Text(
                                    text = "Telp: $storePhone",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.sp,
                                    color = SlateMuted,
                                    textAlign = TextAlign.Center
                                )
                            }
                            HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp), color = BorderOutline)
                            Text(
                                text = "... item pesanan ...",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.sp,
                                color = SlateMuted
                            )
                            HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp), color = BorderOutline)
                            Text(
                                text = receiptFooter.ifBlank { "(Footer struk kosong)" },
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.sp,
                                color = SlateDark,
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Aktifkan Pajak / PB1", style = MaterialTheme.typography.titleSmall)
                            Text("Otomatis ditambahkan di keranjang kasir", style = MaterialTheme.typography.bodySmall, color = SlateMuted)
                        }
                        Switch(
                            checked = taxEnabled,
                            onCheckedChange = { taxEnabled = it },
                            modifier = Modifier.testTag("tax_enabled_switch")
                        )
                    }

                    if (taxEnabled) {
                        OutlinedTextField(
                            value = taxPercentText,
                            onValueChange = { taxPercentText = it.filter { c -> c.isDigit() } },
                            label = { Text("Persentase Pajak PB1 (%)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Button(
                        onClick = {
                            onSaveSettings(
                                storeName,
                                storeAddress,
                                storePhone,
                                cashierName,
                                receiptFooter,
                                taxEnabled,
                                taxPercentText.toLongOrNull() ?: 10L
                            )
                        },
                        enabled = !isBusy && storeName.trim().isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(containerColor = ForestGreen),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("save_settings_button")
                    ) {
                        Icon(Icons.Rounded.Save, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Simpan Pengaturan")
                    }
                }
            }
        }

        // Cafe Owner QRIS Payment Upload Card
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
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.QrCode2, contentDescription = null, tint = ForestGreen)
                        Text(
                            text = "QRIS Pembayaran Toko",
                            style = MaterialTheme.typography.titleMedium,
                            color = ForestGreen
                        )
                    }
                    Text(
                        text = if (isLocalPinMode) {
                            "Upload gambar QRIS kafe Anda agar langsung tampil saat pelanggan memilih bayar QRIS di kasir."
                        } else {
                            "Upload gambar QRIS kafe Anda agar otomatis tampil di seluruh perangkat kasir yang tersinkron."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateMuted
                    )

                    StoreQrisPreviewCard(
                        qrisBitmap = qrisBitmap,
                        storeName = storeName.ifBlank { settings.storeName },
                        emptyMessage = "Belum ada QRIS toko. Upload foto/tangkapan layar QRIS kafe Anda dari galeri.",
                        maxImageHeight = 200.dp,
                        onZoomClick = if (qrisBitmap != null) {
                            { showQrisZoomDialog = true }
                        } else null,
                        modifier = Modifier.testTag("settings_qris_preview_card")
                    )

                    qrisUploadError?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = DangerRed
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                qrisPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            enabled = !isBusy && !isProcessingQris,
                            colors = ButtonDefaults.buttonColors(containerColor = ForestGreen),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("upload_store_qris_button")
                        ) {
                            if (isProcessingQris) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = PureWhite,
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Memproses...")
                            } else {
                                Icon(Icons.Rounded.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (qrisBitmap == null) "Upload QRIS" else "Ganti QRIS")
                            }
                        }

                        if (settings.qrisImageBase64.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    qrisUploadError = null
                                    onSaveQrisImage("")
                                },
                                enabled = !isBusy && !isProcessingQris,
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = DangerRed),
                                border = BorderStroke(1.dp, DangerRed.copy(alpha = 0.6f)),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("delete_store_qris_button")
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Hapus QRIS toko", modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Hapus")
                            }
                        }
                    }
                }
            }
            if (showQrisZoomDialog && qrisBitmap != null) {
                StoreQrisZoomDialog(
                    qrisBitmap = qrisBitmap,
                    storeName = storeName.ifBlank { settings.storeName },
                    onDismiss = { showQrisZoomDialog = false }
                )
            }
        }

        // Thermal Printer Test Card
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
                        Icon(Icons.Rounded.Print, contentDescription = null, tint = ForestGreen)
                        Text("Printer Thermal & Uji Cetak", style = MaterialTheme.typography.titleMedium, color = ForestGreen)
                    }
                    Text(
                        text = "Buat contoh struk uji coba untuk memeriksa lebar kertas (58mm / 80mm), kop toko, dan koneksi printer thermal sebelum melayani pesanan.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateMuted
                    )
                    OutlinedButton(
                        onClick = {
                            val activeTaxPct = (taxPercentText.toLongOrNull() ?: settings.taxPercent).coerceIn(0L, 50L)
                            val draftSettings = settings.copy(
                                storeName = storeName.ifBlank { settings.storeName },
                                storeAddress = storeAddress,
                                storePhone = storePhone,
                                cashierName = cashierName.ifBlank { settings.cashierName },
                                receiptFooter = receiptFooter.ifBlank { settings.receiptFooter },
                                taxEnabled = taxEnabled,
                                taxPercent = activeTaxPct
                            )
                            val sampleItems = listOf(
                                TransactionLineItem(
                                    menuId = "sample_latte",
                                    name = "Cigara Signature Latte",
                                    quantity = 2L,
                                    unitPrice = 28_000L,
                                    unitCost = 12_000L,
                                    note = "Less sugar"
                                ),
                                TransactionLineItem(
                                    menuId = "sample_croissant",
                                    name = "Butter Croissant",
                                    quantity = 1L,
                                    unitPrice = 24_000L,
                                    unitCost = 10_000L,
                                    note = "Hangat"
                                )
                            )
                            val subtotal = sampleItems.sumOf { it.quantity * it.unitPrice }
                            val taxAmount = if (taxEnabled) (subtotal * activeTaxPct) / 100L else 0L
                            val totalAmount = subtotal + taxAmount
                            val cashReceived = 100_000L
                            val sampleTx = TransactionRecord(
                                id = "printer_test_sample",
                                userId = settings.userId,
                                receiptNumber = "TEST-PRINT-001",
                                cashierName = draftSettings.cashierName,
                                orderType = OrderType.DINE_IN.label,
                                tableNumber = "Meja 01",
                                paymentMethod = PaymentMethod.TUNAI.label,
                                items = sampleItems,
                                subtotal = subtotal,
                                discountAmount = 0L,
                                discountLabel = "",
                                taxAmount = taxAmount,
                                totalAmount = totalAmount,
                                totalCost = 34_000L,
                                cashReceived = cashReceived,
                                changeAmount = (cashReceived - totalAmount).coerceAtLeast(0L),
                                createdAt = Timestamp.now()
                            )
                            testReceiptPreview = sampleTx to draftSettings
                        },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = ForestGreen),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("printer_test_button")
                    ) {
                        Icon(Icons.Rounded.Print, contentDescription = "Printer Test")
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Printer Test", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Security & PIN Lock Card
        item {
            var currentPin by remember { mutableStateOf("") }
            var newPin by remember { mutableStateOf("") }
            var confirmPin by remember { mutableStateOf("") }
            var showPins by remember { mutableStateOf(false) }

            val newPinValid = newPin.length in 4..6 && newPin.all { it.isDigit() }
            val confirmMatches = newPin == confirmPin
            val canSavePin = !isBusy && currentPin.length in 4..6 && newPinValid && confirmMatches

            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                border = BorderStroke(1.dp, BorderOutline),
                modifier = Modifier.testTag("settings_pin_card")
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
                            Icon(Icons.Rounded.Pin, contentDescription = null, tint = ForestGreen)
                            Text("Keamanan & PIN Masuk", style = MaterialTheme.typography.titleMedium, color = ForestGreen)
                        }
                        Surface(
                            color = if (pinConfig.isEnabled) ForestGreenSoft else SoftSurface,
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                text = if (pinConfig.isEnabled) "Aktif • ${pinConfig.pinLength} digit" else "Nonaktif",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (pinConfig.isEnabled) ForestGreenDark else SlateMuted,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Kunci PIN di Tampilan Awal", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Minta PIN setiap membuka aplikasi untuk masuk kasir lebih cepat & aman",
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateMuted
                            )
                        }
                        Switch(
                            checked = pinConfig.isEnabled,
                            onCheckedChange = onTogglePinEnabled,
                            modifier = Modifier.testTag("pin_enabled_switch")
                        )
                    }

                    Text(
                        text = when {
                            isSharedMainStore -> "PIN ini tersinkron ke seluruh HP Kasir Utama & bisa direset dari Panel Admin."
                            isLocalPinMode -> "Untuk sinkron banyak HP & kontrol jarak jauh Admin, gunakan Login Gmail / Google."
                            else -> "PIN cabang tersinkron ke server & dapat direset dari Panel Admin."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateMuted
                    )

                    HorizontalDivider(color = BorderOutline)

                    Text(
                        text = "Ubah PIN Masuk (4 - 6 angka)",
                        style = MaterialTheme.typography.labelLarge,
                        color = SlateDark,
                        fontWeight = FontWeight.SemiBold
                    )

                    val pinTransformation = if (showPins) VisualTransformation.None else PasswordVisualTransformation()

                    OutlinedTextField(
                        value = currentPin,
                        onValueChange = { currentPin = it.filter { c -> c.isDigit() }.take(6) },
                        label = { Text("PIN Saat Ini") },
                        placeholder = { Text("Masukkan PIN lama") },
                        visualTransformation = pinTransformation,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        trailingIcon = {
                            IconButton(onClick = { showPins = !showPins }) {
                                Icon(
                                    imageVector = if (showPins) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = if (showPins) "Sembunyikan PIN" else "Lihat PIN"
                                )
                            }
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_current_pin_input")
                    )

                    OutlinedTextField(
                        value = newPin,
                        onValueChange = { newPin = it.filter { c -> c.isDigit() }.take(6) },
                        label = { Text("PIN Baru (4 - 6 angka)") },
                        visualTransformation = pinTransformation,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        isError = newPin.isNotEmpty() && !newPinValid,
                        supportingText = if (newPin.isNotEmpty() && !newPinValid) {
                            { Text("PIN baru minimal 4 angka dan maksimal 6 angka") }
                        } else null,
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_new_pin_input")
                    )

                    OutlinedTextField(
                        value = confirmPin,
                        onValueChange = { confirmPin = it.filter { c -> c.isDigit() }.take(6) },
                        label = { Text("Konfirmasi PIN Baru") },
                        visualTransformation = pinTransformation,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        isError = confirmPin.isNotEmpty() && !confirmMatches,
                        supportingText = if (confirmPin.isNotEmpty() && !confirmMatches) {
                            { Text("Konfirmasi PIN tidak cocok") }
                        } else null,
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_confirm_pin_input")
                    )

                    Button(
                        onClick = {
                            onChangePin(currentPin, newPin) {
                                currentPin = ""
                                newPin = ""
                                confirmPin = ""
                            }
                        },
                        enabled = canSavePin,
                        colors = ButtonDefaults.buttonColors(containerColor = ForestGreen),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("save_pin_button")
                    ) {
                        Icon(Icons.Rounded.Save, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Simpan PIN Baru")
                    }

                    if (pinConfig.isEnabled) {
                        OutlinedButton(
                            onClick = onLockNow,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = ForestGreenDark),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("lock_screen_now_button")
                        ) {
                            Icon(Icons.Rounded.Lock, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Kunci Layar Sekarang", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        // Account & Sign Out
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = PureWhite,
                border = androidx.compose.foundation.BorderStroke(1.dp, BorderOutline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when {
                                isLocalPinMode -> "Mode Kasir Offline (PIN)"
                                isSharedMainStore -> "Kasir Utama (Cloud Multi-Device)"
                                else -> "Akun Google Terhubung"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateMuted
                        )
                        Text(
                            text = if (isLocalPinMode) "Kasir Lokal • ${settings.cashierName}" else userEmail.ifBlank { "Pemilik Toko" },
                            style = MaterialTheme.typography.titleSmall,
                            color = SlateDark
                        )
                    }
                    OutlinedButton(
                        onClick = onSignOut,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = DangerRed),
                        modifier = Modifier.testTag("sign_out_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isLocalPinMode) "Kunci / Keluar" else "Keluar")
                    }
                }
            }
        }
    }

    testReceiptPreview?.let { (sampleTx, draftSettings) ->
        ThermalReceiptDialog(
            transaction = sampleTx,
            settings = draftSettings,
            isTestReceipt = true,
            onDismiss = { testReceiptPreview = null }
        )
    }
}
