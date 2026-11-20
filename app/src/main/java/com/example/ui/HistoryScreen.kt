package com.example.ui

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
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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

@Composable
fun HistoryScreen(
    transactionsState: UiState<List<TransactionRecord>>,
    onReprintReceipt: (TransactionRecord) -> Unit
) {
    var query by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Text(
            text = "Riwayat Transaksi & Cetak Ulang",
            style = MaterialTheme.typography.headlineSmall,
            color = ForestGreen
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Cari nomor struk, metode, atau item...") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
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
                            Icon(Icons.AutoMirrored.Rounded.ReceiptLong, contentDescription = null, tint = SlateMuted, modifier = Modifier.size(48.dp))
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("Belum ada transaksi", color = SlateMuted)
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
                                border = androidx.compose.foundation.BorderStroke(1.dp, BorderOutline)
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
                                        Column {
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
                                    }

                                    val itemsPreview = tx.items.joinToString(", ") { "${it.quantity}x ${it.name}" }
                                    Text(itemsPreview, style = MaterialTheme.typography.bodySmall, color = SlateDark)

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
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

                                        OutlinedButton(
                                            onClick = { onReprintReceipt(tx) },
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = ForestGreen),
                                            modifier = Modifier.testTag("reprint_button_${tx.id}")
                                        ) {
                                            Icon(Icons.Rounded.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Cetak Ulang")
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
