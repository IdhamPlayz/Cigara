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
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.LockReset
import androidx.compose.material.icons.rounded.PersonAdd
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
import com.example.model.AdminBranchSnapshot
import com.example.model.AdminMonitorRange
import com.example.model.DatabaseBackupResult
import com.example.model.Formatters
import com.example.model.MainCashierMember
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
    onSetCustomCashierPin: (String) -> Unit = {},
    adminMonitorRange: AdminMonitorRange = AdminMonitorRange.TODAY,
    adminBranchSnapshot: AdminBranchSnapshot = AdminBranchSnapshot(),
    onSelectAdminMonitorRange: (AdminMonitorRange) -> Unit = {},
    isMainStoreCloudActive: Boolean = false,
    mainCashierMembersState: UiState<List<MainCashierMember>> = UiState.Success(emptyList()),
    onActivateMainStoreCloud: () -> Unit = {},
    onAddMainCashierEmail: (String, () -> Unit) -> Unit = { _, _ -> },
    onRemoveMainCashierEmail: (String) -> Unit = {},
    onDeleteTenant: (userId: String, storeName: String) -> Unit = { _, _ -> }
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
    var tenantPendingDelete by remember { mutableStateOf<TenantProfile?>(null) }
    var customNewPin by remember { mutableStateOf("") }
    var customPinError by remember { mutableStateOf<String?>(null) }
    var customVoucherCode by remember { mutableStateOf("") }
    var voucherDaysText by remember { mutableStateOf("30") }
    var newCashierEmail by remember { mutableStateOf("") }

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
                                    text = "Belum ada toko klien yang masuk. Toko yang menghubungkan perangkat via Google maupun Kasir PIN Lokal akan muncul di sini.",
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
                                                            overflow = TextOverflow.Ellipsis,
                                                            modifier = Modifier.weight(1f, fill = false)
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
                                                        } else if (isLocalPin) {
                                                            Surface(
                                                                color = if (isSelected) PureWhite else ForestGreenSoft,
                                                                shape = RoundedCornerShape(6.dp)
                                                            ) {
                                                                Text(
                                                                    text = if (isMainStoreCloudActive) "Utama • Cloud" else "PIN Lokal",
                                                                    style = MaterialTheme.typography.labelSmall,
                                                                    color = ForestGreenDark,
                                                                    fontWeight = FontWeight.SemiBold,
                                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                                )
                                                            }
                                                        } else {
                                                            Surface(
                                                                color = if (isSelected) PureWhite else ForestGreenSoft,
                                                                shape = RoundedCornerShape(6.dp)
                                                            ) {
                                                                Text(
                                                                    text = "Cabang Online",
                                                                    style = MaterialTheme.typography.labelSmall,
                                                                    color = ForestGreen,
                                                                    fontWeight = FontWeight.SemiBold,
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
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                                ) {
                                                    if (isSelected) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.CheckCircle,
                                                            contentDescription = "Terpilih",
                                                            tint = ForestGreen
                                                        )
                                                    }
                                                    if (!isSelfAdmin && !isLocalPin) {
                                                        IconButton(
                                                            onClick = { tenantPendingDelete = tenant },
                                                            enabled = !isBusy,
                                                            modifier = Modifier.testTag("delete_tenant_button_${tenant.userId}")
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Rounded.Delete,
                                                                contentDescription = "Hapus toko klien ${tenant.storeName}",
                                                                tint = DangerRed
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
            }
        }

        // Live Branch Monitoring & License Controls for selected client
        if (selectedTenant != null) {
            item {
                AdminBranchMonitorCard(
                    storeName = selectedTenant.storeName.ifBlank { "Toko Cigara POS" },
                    isLocalStore = selectedTenant.userId == LocalPosRepository.LOCAL_CASHIER_ID && !isMainStoreCloudActive,
                    snapshot = adminBranchSnapshot,
                    selectedRange = adminMonitorRange,
                    onSelectRange = onSelectAdminMonitorRange
                )
            }

            if (selectedTenant.userId == LocalPosRepository.LOCAL_CASHIER_ID) {
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = PureWhite),
                        border = BorderStroke(1.dp, if (isMainStoreCloudActive) ForestGreen.copy(alpha = 0.5f) else BorderOutline)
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
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = if (isMainStoreCloudActive) Icons.Rounded.CloudDone else Icons.Rounded.CloudSync,
                                        contentDescription = null,
                                        tint = ForestGreen
                                    )
                                    Text(
                                        text = "Kasir Utama Multi-Device",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = ForestGreen
                                    )
                                }
                                Surface(
                                    color = if (isMainStoreCloudActive) ForestGreenSoft else RosePinkSoft,
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = if (isMainStoreCloudActive) "CLOUD AKTIF" else "LOKAL",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isMainStoreCloudActive) ForestGreenDark else SlateDark,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            Text(
                                text = "Hubungkan semua HP kasir dengan PIN & data yang sama. Cukup Login Gmail / Google sekali di HP kasir memakai Gmail yang didaftarkan di bawah.",
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateMuted
                            )

                            if (!isMainStoreCloudActive) {
                                Button(
                                    onClick = onActivateMainStoreCloud,
                                    enabled = !isBusy,
                                    colors = ButtonDefaults.buttonColors(containerColor = ForestGreen),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("activate_main_store_cloud_button")
                                ) {
                                    Icon(Icons.Rounded.CloudSync, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Aktifkan Cloud Multi-Device", fontWeight = FontWeight.Bold)
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedTextField(
                                        value = newCashierEmail,
                                        onValueChange = { newCashierEmail = it.trim() },
                                        label = { Text("Gmail Kasir") },
                                        placeholder = { Text("kasir1@gmail.com") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("admin_add_cashier_email_input")
                                    )
                                    Button(
                                        onClick = {
                                            val candidate = newCashierEmail.trim()
                                            if (candidate.isNotBlank()) {
                                                onAddMainCashierEmail(candidate) {
                                                    newCashierEmail = ""
                                                }
                                            }
                                        },
                                        enabled = !isBusy && newCashierEmail.contains('@'),
                                        colors = ButtonDefaults.buttonColors(containerColor = ForestGreen),
                                        modifier = Modifier
                                            .height(52.dp)
                                            .testTag("admin_add_cashier_email_button")
                                    ) {
                                        Icon(Icons.Rounded.PersonAdd, contentDescription = "Tambah Gmail Kasir", modifier = Modifier.size(18.dp))
                                    }
                                }

                                when (mainCashierMembersState) {
                                    is UiState.Loading -> {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(8.dp),
                                            horizontalArrangement = Arrangement.Center
                                        ) {
                                            CircularProgressIndicator(
                                                color = ForestGreen,
                                                modifier = Modifier.size(22.dp),
                                                strokeWidth = 2.dp
                                            )
                                        }
                                    }
                                    is UiState.Error -> {
                                        Surface(
                                            color = DangerRedSoft,
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = "Gagal memuat daftar Gmail kasir: ${mainCashierMembersState.message}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = DangerRed,
                                                modifier = Modifier.padding(10.dp)
                                            )
                                        }
                                    }
                                    is UiState.Success -> {
                                        val memberList = mainCashierMembersState.data
                                        if (memberList.isEmpty()) {
                                            Surface(
                                                color = SoftSurface,
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Text(
                                                    text = "Belum ada Gmail kasir terdaftar. Tambahkan Gmail untuk menyinkronkan HP lain ke Kasir Utama.",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = SlateMuted,
                                                    modifier = Modifier.padding(10.dp)
                                                )
                                            }
                                        } else {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        memberList.forEach { member ->
                                            Surface(
                                                color = ForestGreenSoft,
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(start = 12.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = member.email,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = ForestGreenDark,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    IconButton(
                                                        onClick = { onRemoveMainCashierEmail(member.email) },
                                                        enabled = !isBusy
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Delete,
                                                            contentDescription = "Hapus akses ${member.email}",
                                                            tint = DangerRed,
                                                            modifier = Modifier.size(18.dp)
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
                }
            }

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
                                Text("+30 Hr")
                            }
                            Button(
                                onClick = { onExtendDays(90L) },
                                enabled = !isBusy,
                                colors = ButtonDefaults.buttonColors(containerColor = ForestGreen),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("admin_plus_90_button")
                            ) {
                                Text("+90 Hr")
                            }
                            Button(
                                onClick = { onExtendDays(365L) },
                                enabled = !isBusy,
                                colors = ButtonDefaults.buttonColors(containerColor = ForestGreen),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("admin_plus_365_button")
                            ) {
                                Text("+1 Thn")
                            }
                        }

                        OutlinedButton(
                            onClick = { showDatePicker = true },
                            enabled = !isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Atur Tanggal Jatuh Tempo Manual")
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

                        val isSelectedSelfAdmin = selectedTenant.userId == currentUserId
                        val isSelectedLocalPin = selectedTenant.userId == LocalPosRepository.LOCAL_CASHIER_ID
                        if (!isSelectedSelfAdmin) {
                            OutlinedButton(
                                onClick = {
                                    customNewPin = ""
                                    customPinError = null
                                    showResetPinDialog = true
                                },
                                enabled = !isBusy,
                                border = BorderStroke(1.25.dp, ForestGreen),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = ForestGreenDark),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("admin_reset_cashier_pin_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LockReset,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = when {
                                        isSelectedLocalPin && isMainStoreCloudActive -> "Reset PIN Kasir Utama (Semua HP)"
                                        isSelectedLocalPin -> "Reset PIN Kasir Lokal"
                                        else -> "Reset PIN Kasir (Sync Cloud)"
                                    },
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        } else {
                            Text(
                                text = "Akun Admin login menggunakan verifikasi Google.",
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateMuted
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
                        Text(
                            text = "Biarkan kode kosong untuk membuat token otomatis yang juga bisa diaktifkan di perangkat Kasir Mode PIN.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateMuted
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                "30" to "1 Bln (30 Hr)",
                                "90" to "3 Bln (90 Hr)",
                                "365" to "1 Thn (365 Hr)"
                            ).forEach { (days, label) ->
                                val isSelected = voucherDaysText == days
                                OutlinedButton(
                                    onClick = { voucherDaysText = days },
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = if (isSelected) ForestGreenSoft else PureWhite,
                                        contentColor = ForestGreen
                                    ),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = customVoucherCode,
                                onValueChange = { customVoucherCode = it.uppercase() },
                                label = { Text("Kode (Kosong = Acak)") },
                                placeholder = { Text("Otomatis CGR-...") },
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

    if (showResetPinDialog) {
        val isLocalTarget = selectedTenant?.userId == LocalPosRepository.LOCAL_CASHIER_ID
        AlertDialog(
            onDismissRequest = { showResetPinDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.LockReset,
                    contentDescription = null,
                    tint = ForestGreen
                )
            },
            title = {
                Text(
                    text = when {
                        isLocalTarget && isMainStoreCloudActive -> "Reset PIN Kasir Utama (Semua HP)"
                        isLocalTarget -> "Reset PIN Kasir Lokal"
                        else -> "Reset PIN Kasir Cabang"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = ForestGreen,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = when {
                            isLocalTarget && isMainStoreCloudActive ->
                                "PIN baru akan dikirim ke server dan otomatis menggantikan PIN di seluruh HP Kasir Utama yang terhubung saat online."
                            isLocalTarget ->
                                "Jika PIN Kasir Lokal lupa di perangkat ini, Anda bisa meresetnya kembali ke 1234 atau menetapkan PIN baru (4–6 angka)."
                            else ->
                                "PIN baru akan dikirim ke server dan otomatis menggantikan PIN layar kunci di perangkat ${selectedTenant?.storeName ?: "cabang ini"} saat terhubung internet."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateDark
                    )
                    OutlinedTextField(
                        value = customNewPin,
                        onValueChange = { input ->
                            customNewPin = input.filter { it.isDigit() }.take(6)
                            customPinError = null
                        },
                        label = { Text("PIN Baru (opsional, 4–6 angka)") },
                        placeholder = { Text("Kosongkan untuk reset ke 1234") },
                        singleLine = true,
                        isError = customPinError != null,
                        supportingText = customPinError?.let { err -> { Text(err) } },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_new_pin_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (customNewPin.isBlank()) {
                            onResetCashierPinToDefault()
                            showResetPinDialog = false
                        } else if (customNewPin.length in 4..6) {
                            onSetCustomCashierPin(customNewPin)
                            showResetPinDialog = false
                        } else {
                            customPinError = "PIN baru harus terdiri dari 4 hingga 6 angka."
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ForestGreen),
                    modifier = Modifier.testTag("admin_confirm_reset_pin_button")
                ) {
                    Text(if (customNewPin.isBlank()) "Reset ke 1234" else "Simpan PIN Baru")
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetPinDialog = false }) {
                    Text("Batal")
                }
            }
        )
    }

    tenantPendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { tenantPendingDelete = null },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.Delete,
                    contentDescription = null,
                    tint = DangerRed
                )
            },
            title = {
                Text(
                    text = "Hapus Toko Klien?",
                    style = MaterialTheme.typography.titleMedium,
                    color = DangerRed,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = target.storeName.ifBlank { "Toko Cigara POS" },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = SlateDark
                    )
                    Text(
                        text = target.ownerEmail.ifBlank { "UID: ${target.userId}" },
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateMuted
                    )
                    Text(
                        text = "Seluruh data cabang ini (menu, transaksi, pengeluaran, voucher, dan pengaturan) akan dihapus permanen agar daftar klien tetap bersih.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateDark
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        tenantPendingDelete = null
                        onDeleteTenant(target.userId, target.storeName.ifBlank { "Toko Cigara POS" })
                    },
                    enabled = !isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = DangerRed, contentColor = PureWhite),
                    modifier = Modifier.testTag("admin_confirm_delete_tenant_button")
                ) {
                    Text("Hapus Permanen", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { tenantPendingDelete = null }) {
                    Text("Batal")
                }
            }
        )
    }
}
