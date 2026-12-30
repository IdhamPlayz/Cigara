package com.example.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.LockReset
import androidx.compose.material.icons.rounded.PointOfSale
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.rememberCoroutineScope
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
import com.example.data.LocalPosRepository
import com.example.model.DatabaseBackupResult
import com.example.model.Formatters
import com.example.model.SubscriptionPayment
import com.example.model.TenantProfile
import com.example.model.UiState
import com.example.model.VoucherToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
    onUpdateBillingConfig: (priceMonthly: Long, priceQuarterly: Long, whatsapp: String, bankInfo: String) -> Unit,
    onDownloadBackup: (onReady: (DatabaseBackupResult) -> Unit) -> Unit,
    onBackupFeedback: (String) -> Unit,
    onResetCashierPinToDefault: () -> Unit = {},
    onSetCustomCashierPin: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val ioScope = rememberCoroutineScope()

    var pendingBackup by remember { mutableStateOf<DatabaseBackupResult?>(null) }
    var lastBackupSummary by remember { mutableStateOf<String?>(null) }

    val saveCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        val backup = pendingBackup
        pendingBackup = null
        if (uri != null && backup != null) {
            ioScope.launch {
                val writeResult = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { stream ->
                            stream.write(backup.csvContent.toByteArray(Charsets.UTF_8))
                            stream.flush()
                        } ?: error("Tidak dapat membuka lokasi file tujuan.")
                    }
                }
                writeResult.onSuccess {
                    val info = "Tersimpan: ${backup.menuCount} menu & ${backup.transactionCount} transaksi (${backup.storeCount} toko)"
                    lastBackupSummary = info
                    onBackupFeedback("Backup CSV berhasil disimpan ($info).")
                }.onFailure { err ->
                    onBackupFeedback(err.localizedMessage ?: "Gagal menyimpan file CSV backup.")
                }
            }
        }
    }

    val sub = subscriptionSummary.status
    val selectedUid = selectedTenant?.userId.orEmpty()
    var showDatePicker by remember { mutableStateOf(false) }
    var showResetPinDialog by remember { mutableStateOf(false) }
    var customNewPin by remember { mutableStateOf("") }
    var customPinError by remember { mutableStateOf<String?>(null) }
    var customVoucherCode by remember { mutableStateOf("") }
    var voucherDaysText by remember { mutableStateOf("30") }

    var monthlyPriceText by remember(selectedUid, sub?.priceMonthly) {
        mutableStateOf((sub?.priceMonthly ?: 150_000L).toString())
    }
    var quarterlyPriceText by remember(selectedUid, sub?.priceQuarterly) {
        mutableStateOf((sub?.priceQuarterly ?: 400_000L).toString())
    }
    var adminWaText by remember(selectedUid, sub?.adminWhatsapp) {
        mutableStateOf(sub?.adminWhatsapp ?: "6281282845709")
    }
    var adminBankText by remember(selectedUid, sub?.adminBankInfo) {
        mutableStateOf(sub?.adminBankInfo ?: "SeaBank : 901829066443")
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

        // Database Backup Card (CSV Export)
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
                        Icon(Icons.Rounded.Storage, contentDescription = null, tint = ForestGreen)
                        Text("Database Backup (CSV)", style = MaterialTheme.typography.titleMedium, color = ForestGreen)
                    }
                    Text(
                        text = "Ekspor seluruh data menu dan riwayat transaksi saat ini ke file CSV lokal untuk penyimpanan manual.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateMuted
                    )
                    Button(
                        onClick = {
                            onDownloadBackup { result ->
                                pendingBackup = result
                                saveCsvLauncher.launch(result.fileName)
                            }
                        },
                        enabled = !isBusy,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ForestGreen,
                            contentColor = PureWhite
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("admin_download_backup_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = "Download Database Backup",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Download Database Backup", fontWeight = FontWeight.Bold)
                    }
                    lastBackupSummary?.let { info ->
                        Surface(
                            color = ForestGreenSoft,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = info,
                                style = MaterialTheme.typography.labelSmall,
                                color = ForestGreenDark,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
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
                                    text = "Belum ada toko klien yang masuk. Toko dari Mode Kasir PIN maupun pengguna yang login dengan Google akan otomatis muncul di sini.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SlateMuted
                                )
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    tenants.forEach { tenant ->
                                        val isSelected = tenant.userId == selectedTenant?.userId
                                        val isSelfAdmin = tenant.userId == currentUserId
                                        val isLocalPin = tenant.userId == LocalPosRepository.LOCAL_CASHIER_ID
                                        Surface(
                                            shape = RoundedCornerShape(14.dp),
                                            color = if (isSelected) ForestGreenSoft else SoftSurface,
                                            border = BorderStroke(
                                                width = if (isSelected) 
