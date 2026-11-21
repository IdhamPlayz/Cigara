package com.example.ui

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.Formatters
import com.example.model.OrderType
import com.example.model.TransactionRecord
import com.example.model.UiState
import com.example.ui.theme.BorderOutline
import com.example.ui.theme.DangerRed
import com.example.ui.theme.ForestGreen
import com.example.ui.theme.ForestGreenSoft
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SlateDark
import com.example.ui.theme.SlateMuted
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberSoft

private const val MILLIS_PER_DAY = 24L * 60L * 60L * 1000L

@Composable
fun HistoryScreen(
    transactionsState: UiState<List<TransactionRecord>>,
    pendingTransactionIds: Set<String> = emptySet(),
    isBusy: Boolean = false,
    onReprintReceipt: (TransactionRecord) -> Unit,
    onDeleteTransaction: (String) -> Unit,
    onDeleteTransactionsBulk: (List<String>) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var pendingDeleteTx by remember { mutableStateOf<TransactionRecord?>(null) }
    var showCleanupSheet by remember { mutableStateOf(false) }
    var pendingBulkConfirm by remember { mutableStateOf<Pair<String, List<String>>?>(null) }

    val allTransactions = (transactionsState as? UiState.Success)?.data.orEmpty()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Riwayat Transaksi",
                    style = MaterialTheme.typography.headlineSmall,
                    color = ForestGreen
                )
                val pendingCount = pendingTransactionIds.size
                val subtitle = when {
                    pendingCount > 0 && allTransactions.isNotEmpty() ->
                        "${allTransactions.size} struk tersimpan • $pendingCount menunggu sync"
                    allTransactions.isNotEmpty() ->
                        "${allTransactions.size} struk tersimpan • Cetak ulang atau hapus"
                    else -> "Cetak ulang & kelola riwayat struk"
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (pendingCount > 0) WarningAmber else SlateMuted
                )
            }
            if (allTransactions.isNotEmpty()) {
                Spacer(modifier = Modifier.width(8.dp))
                OutlinedButton(
                    onClick = { showCleanupSheet = true },
                    enabled = !isBusy,
                    border = BorderStroke(1.dp, DangerRed.copy(alpha = 0.5f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = DangerRed),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("clear_history_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteSweep,
                        contentDescription = "Bersihkan riwayat transaksi",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Bersihkan")
                }
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Cari nomor struk, metode, atau item...") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("history_search_input")
        )
        Spacer(modifier = Modifier.height(12.dp))

        when (transactionsState) {
            is UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = ForestGreen)
            }
            is UiState.Error -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(transactionsState.message, color = DangerRed)
            }
            is UiState.Success -> {
                val filtered = remember(transactionsState.data, query) {
                    if (query.isBlank()) transactionsState.data
                    else transactionsState.data.filter { tx ->
                        tx.receiptNumber.contains(query, ignoreCase = true) ||
                            tx.paymentMethod.contains(query, ignoreCase = true) ||
                            tx.items.any { it.name.contains(query, ignoreCase = true) }
                    }
                }
                if (filtered.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                Icons.AutoMirrored.Rounded.ReceiptLong,
                                contentDescription = null,
                                tint = SlateMuted,
                                modifier = Modifier.size(48.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = if (query.isBlank()) "Belum ada transaksi" else "Tidak ada transaksi yang cocok",
                                color = SlateMuted
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(filtered, key = { it.id }) { tx ->
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = PureWhite),
                                border = BorderStroke(1.dp, BorderOutline)
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = tx.receiptNumber,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontFamily = JetBrainsMonoFontFamily,
                                                color = ForestGreen,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "${Formatters.dateTime(tx.createdAt)} • ${tx.cashierName}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = SlateMuted
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Column(
                                            horizontalAlignment = Alignment.End,
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Surface(
                                                color = ForestGreenSoft,
                                                shape = RoundedCornerShape(10.dp)
                                            ) {
                                                Text(
                                                    text = tx.paymentMethod,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = ForestGreen,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                                )
                                            }
                                            if (tx.id in pendingTransactionIds) {
                                                Surface(
                                                    color = WarningAmberSoft,
                                                    shape = RoundedCornerShape(10.dp),
                                                    modifier = Modifier.testTag("pending_sync_badge_${tx.id}")
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.CloudUpload,
                                                            contentDescription = "Menunggu sinkronisasi",
                                                            tint = WarningAmber,
                                                            modifier = Modifier.size(13.dp)
                                                        )
                                                        Text(
                                                            text = "Menunggu Sync",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = SlateDark,
                                                            fontWeight = FontWeight.SemiBold
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    val itemsPreview = tx.items.joinToString(", ") { "${it.quantity}x ${it.name}" }
                                    Text(itemsPreview, style = MaterialTheme.typography.bodySmall, color = SlateDark)

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            val typeText = if (tx.orderType == OrderType.DINE_IN.label && tx.tableNumber.isNotBlank()) {
                                                "${tx.orderType} (${tx.tableNumber})"
                                            } else tx.orderType
                                            Text(typeText, style = MaterialTheme.typography.labelSmall, color = SlateMuted)
                                            Text(
                                                text = Formatters.rupiah(tx.totalAmount),
                                                style = MaterialTheme.typography.titleMedium,
                                                fontFamily = JetBrainsMonoFontFamily,
                                                color = SlateDark,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }

                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            OutlinedButton(
                                                onClick = { onReprintReceipt(tx) },
                                                colors = ButtonDefaults.outlinedButtonColors(contentColor = ForestGreen),
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .testTag("reprint_button_${tx.id}")
                                            ) {
                                                Icon(Icons.Rounded.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Cetak Ulang")
                                            }

                                            IconButton(
                                                onClick = { pendingDeleteTx = tx },
                                                enabled = !isBusy,
                                                colors = IconButtonDefaults.iconButtonColors(
                                                    containerColor = DangerRed.copy(alpha = 0.08f),
                                                    contentColor = DangerRed
                                                ),
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .testTag("delete_tx_${tx.id}")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.DeleteOutline,
                                                    contentDescription = "Hapus transaksi ${tx.receiptNumber}"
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

    pendingDeleteTx?.let { tx ->
        AlertDialog(
            onDismissRequest = { if (!isBusy) pendingDeleteTx = null },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = DangerRed
                )
            },
            title = { Text("Hapus Riwayat Transaksi?") },
            text = {
                Text(
                    "Struk ${tx.receiptNumber} (${Formatters.rupiah(tx.totalAmount)}) akan dihapus permanen. " +
                        "Transaksi yang dihapus juga tidak lagi dihitung dalam Laporan Keuangan."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteTransaction(tx.id)
                        pendingDeleteTx = null
                    },
                    enabled = !isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = DangerRed, contentColor = PureWhite),
                    modifier = Modifier.testTag("confirm_delete_tx_button")
                ) {
                    Text("Hapus")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingDeleteTx = null },
                    enabled = !isBusy
                ) {
                    Text("Batal")
                }
            }
        )
    }

    if (showCleanupSheet) {
        val nowMs = remember(allTransactions) { System.currentTimeMillis() }
        val olderThan30Ids = remember(allTransactions, nowMs) {
            val cutoff = nowMs - 30L * MILLIS_PER_DAY
            allTransactions.filter { (it.createdAt?.toDate()?.time ?: nowMs) < cutoff }.map { it.id }
        }
        val olderThan7Ids = remember(allTransactions, nowMs) {
            val cutoff = nowMs - 7L * MILLIS_PER_DAY
            allTransactions.filter { (it.createdAt?.toDate()?.time ?: nowMs) < cutoff }.map { it.id }
        }
        val allIds = remember(allTransactions) { allTransactions.map { it.id } }

        AlertDialog(
            onDismissRequest = {
                if (!isBusy) {
                    showCleanupSheet = false
                    pendingBulkConfirm = null
                }
            },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.DeleteSweep,
                    contentDescription = null,
                    tint = DangerRed
                )
            },
            title = {
                Text(
                    text = if (pendingBulkConfirm == null) "Bersihkan Riwayat Transaksi" else "Konfirmasi Hapus Massal"
                )
            },
            text = {
                val activeConfirm = pendingBulkConfirm
                if (activeConfirm == null) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Pilih rentang riwayat yang ingin dihapus agar daftar tetap ringkas. " +
                                "Catatan: transaksi yang dihapus juga akan hilang dari Laporan Keuangan.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateMuted
                        )
                        CleanupOptionRow(
                            title = "Lebih dari 30 hari",
                            count = olderThan30Ids.size,
                            isDanger = false,
                            enabled = olderThan30Ids.isNotEmpty() && !isBusy,
                            tag = "cleanup_30d_button",
                            onClick = {
                                pendingBulkConfirm = "lebih dari 30 hari" to olderThan30Ids
                            }
                        )
                        CleanupOptionRow(
                            title = "Lebih dari 7 hari",
                            count = olderThan7Ids.size,
                            isDanger = false,
                            enabled = olderThan7Ids.isNotEmpty() && !isBusy,
                            tag = "cleanup_7d_button",
                            onClick = {
                                pendingBulkConfirm = "lebih dari 7 hari" to olderThan7Ids
                            }
                        )
                        CleanupOptionRow(
                            title = "Semua riwayat transaksi",
                            count = allIds.size,
                            isDanger = true,
                            enabled = allIds.isNotEmpty() && !isBusy,
                            tag = "cleanup_all_button",
                            onClick = {
                                pendingBulkConfirm = "semua" to allIds
                            }
                        )
                    }
                } else {
                    Text(
                        "Yakin ingin menghapus ${activeConfirm.second.size} riwayat transaksi (${activeConfirm.first})? " +
                            "Tindakan ini permanen dan menghapus data tersebut dari Laporan Keuangan."
                    )
                }
            },
            confirmButton = {
                val activeConfirm = pendingBulkConfirm
                if (activeConfirm != null) {
                    Button(
                        onClick = {
                            onDeleteTransactionsBulk(activeConfirm.second)
                            pendingBulkConfirm = null
                            showCleanupSheet = false
                        },
                        enabled = !isBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = DangerRed, contentColor = PureWhite),
                        modifier = Modifier.testTag("confirm_bulk_delete_button")
                    ) {
                        Text("Ya, Hapus (${activeConfirm.second.size})")
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        if (pendingBulkConfirm != null) {
                            pendingBulkConfirm = null
                        } else {
                            showCleanupSheet = false
                        }
                    },
                    enabled = !isBusy
                ) {
                    Text(if (pendingBulkConfirm != null) "Kembali" else "Tutup")
                }
            }
        )
    }
}

@Composable
private fun CleanupOptionRow(
    title: String,
    count: Int,
    isDanger: Boolean,
    enabled: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    val accent = if (isDanger) DangerRed else SlateDark
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(12.dp),
        color = when {
            !enabled -> SlateMuted.copy(alpha = 0.08f)
            isDanger -> DangerRed.copy(alpha = 0.08f)
            else -> PureWhite
        },
        border = BorderStroke(
            width = 1.dp,
            color = when {
                !enabled -> BorderOutline.copy(alpha = 0.5f)
                isDanger -> DangerRed.copy(alpha = 0.45f)
                else -> BorderOutline
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (enabled) accent else SlateMuted
            )
            Text(
                text = "$count struk",
                style = MaterialTheme.typography.labelMedium,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                color = if (enabled) accent else SlateMuted
            )
        }
    }
}
