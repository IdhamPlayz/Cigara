package com.example.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.PointOfSale
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.AdminBranchSnapshot
import com.example.model.AdminMonitorRange
import com.example.model.Formatters
import com.example.model.OrderType
import com.example.model.PaymentMethod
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
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberSoft

@Composable
fun AdminBranchMonitorCard(
    storeName: String,
    isLocalStore: Boolean,
    snapshot: AdminBranchSnapshot,
    selectedRange: AdminMonitorRange,
    onSelectRange: (AdminMonitorRange) -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = PureWhite),
        border = BorderStroke(1.dp, BorderOutline),
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize()
            .testTag("admin_branch_monitor_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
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
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(ForestGreenSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Assessment,
                            contentDescription = null,
                            tint = ForestGreen,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Pantau Live Cabang",
                            style = MaterialTheme.typography.titleMedium,
                            color = ForestGreen,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (isLocalStore) "$storeName • Lokal" else "$storeName • Cloud Live",
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Surface(
                    color = ForestGreenSoft,
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(SuccessGreen)
                        )
                        Text(
                            text = if (isLocalStore) "LOKAL" else "LIVE",
                            style = MaterialTheme.typography.labelSmall,
                            color = ForestGreenDark,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Period filter chips
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AdminMonitorRange.entries.forEach { range ->
                    FilterChip(
                        selected = selectedRange == range,
                        onClick = { onSelectRange(range) },
                        label = {
                            Text(
                                text = range.label,
                                fontWeight = if (selectedRange == range) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ForestGreen,
                            selectedLabelColor = PureWhite
                        ),
                        modifier = Modifier.testTag("admin_monitor_range_${range.name}")
                    )
                }
            }

            if (!snapshot.isLoaded) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 20.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(color = ForestGreen, modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Memuat data cabang...", style = MaterialTheme.typography.bodySmall, color = SlateMuted)
                }
                return@Column
            }

            if (snapshot.errorMessage != null) {
                Surface(
                    color = DangerRedSoft,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = snapshot.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = DangerRed,
                        modifier = Modifier.padding(12.dp)
                    )
                }
                return@Column
            }

            // Hero KPI highlight: Omzet & Laba Bersih
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MonitorHeroTile(
                    title = "Omzet (${selectedRange.label})",
                    value = Formatters.rupiah(snapshot.revenue),
                    subtitle = "${snapshot.transactionCount} transaksi",
                    icon = Icons.Rounded.PointOfSale,
                    containerBrush = Brush.linearGradient(listOf(ForestGreen, ForestGreenDark)),
                    contentColor = PureWhite,
                    accentColor = RosePinkSoft,
                    modifier = Modifier.weight(1f)
                )
                MonitorHeroTile(
                    title = "Laba Bersih",
                    value = Formatters.rupiah(snapshot.netProfit),
                    subtitle = "Beban: ${Formatters.rupiah(snapshot.expensesTotal)}",
                    icon = Icons.AutoMirrored.Rounded.TrendingUp,
                    containerBrush = if (snapshot.netProfit >= 0L) {
                        Brush.linearGradient(listOf(ForestGreenSoft, SoftSurface))
                    } else {
                        Brush.linearGradient(listOf(DangerRedSoft, PureWhite))
                    },
                    contentColor = if (snapshot.netProfit >= 0L) ForestGreenDark else DangerRed,
                    accentColor = if (snapshot.netProfit >= 0L) SlateMuted else DangerRed,
                    modifier = Modifier.weight(1f)
                )
            }

            // Secondary KPI Row: Avg Ticket & Bulan Ini & Menu Aktif
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MiniStatChip(
                    label = "Rata-rata Struk",
                    value = Formatters.rupiah(snapshot.avgTicket),
                    modifier = Modifier.weight(1f)
                )
                MiniStatChip(
                    label = "Omzet Bulan Ini",
                    value = Formatters.rupiah(snapshot.monthRevenue),
                    modifier = Modifier.weight(1f)
                )
            }

            // Payment Method Breakdown Bar
            if (snapshot.revenue > 0L) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.Payments, contentDescription = null, tint = ForestGreen, modifier = Modifier.size(16.dp))
                        Text(
                            text = "Metode Pembayaran",
                            style = MaterialTheme.typography.labelLarge,
                            color = SlateDark,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(SoftSurface)
                    ) {
                        snapshot.paymentBreakdown.forEach { entry ->
                            if (entry.shareFraction > 0.01f) {
                                val barColor = when (entry.methodLabel) {
                                    PaymentMethod.TUNAI.label -> ForestGreen
                                    PaymentMethod.QRIS.label -> RosePink
                                    else -> WarningAmber
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(entry.shareFraction)
                                        .height(10.dp)
                                        .background(barColor)
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        snapshot.paymentBreakdown.forEach { entry ->
                            val dotColor = when (entry.methodLabel) {
                                PaymentMethod.TUNAI.label -> ForestGreen
                                PaymentMethod.QRIS.label -> RosePink
                                else -> WarningAmber
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(dotColor)
                                    )
                                    Text(
                                        text = if (entry.methodLabel.startsWith("Transfer")) "Transfer" else entry.methodLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SlateMuted
                                    )
                                }
                                Text(
                                    text = "${(entry.shareFraction * 100).toInt()}% (${entry.count})",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    color = SlateDark,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }

            // Stock Alerts (Out of stock / Low stock)
            val totalAlerts = snapshot.outOfStockMenus.size + snapshot.lowStockMenus.size
            if (totalAlerts > 0) {
                Surface(
                    color = if (snapshot.outOfStockMenus.isNotEmpty()) DangerRedSoft else WarningAmberSoft,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(
                        1.dp,
                        if (snapshot.outOfStockMenus.isNotEmpty()) DangerRed.copy(alpha = 0.35f) else WarningAmber.copy(alpha = 0.45f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = "Peringatan stok",
                                tint = if (snapshot.outOfStockMenus.isNotEmpty()) DangerRed else WarningAmber,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Peringatan Stok ($totalAlerts menu perlu restok)",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (snapshot.outOfStockMenus.isNotEmpty()) DangerRed else SlateDark,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        val previewNames = (snapshot.outOfStockMenus.map { "${it.name} (Habis)" } +
                            snapshot.lowStockMenus.map { "${it.name} (sisa ${it.stock})" }).take(4)
                        Text(
                            text = previewNames.joinToString(" • "),
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateDark,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Top 3 Best Sellers
            if (snapshot.topMenus.isNotEmpty()) {
                HorizontalDivider(color = BorderOutline)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.LocalFireDepartment, contentDescription = null, tint = RosePink, modifier = Modifier.size(16.dp))
                        Text(
                            text = "Menu Terlaris (${selectedRange.label})",
                            style = MaterialTheme.typography.labelLarge,
                            color = SlateDark,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    snapshot.topMenus.forEachIndexed { idx, entry ->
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
                                Surface(
                                    color = if (idx == 0) RosePinkSoft else ForestGreenSoft,
                                    shape = CircleShape,
                                    modifier = Modifier.size(22.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = "${idx + 1}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (idx == 0) SlateDark else ForestGreenDark
                                        )
                                    }
                                }
                                Text(
                                    text = entry.name,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SlateDark,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = "${entry.quantitySold}x • ${Formatters.rupiah(entry.revenue)}",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = JetBrainsMonoFontFamily,
                                color = ForestGreenDark,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            // Recent 5 Transactions
            HorizontalDivider(color = BorderOutline)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ReceiptLong,
                        contentDescription = null,
                        tint = ForestGreen,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Transaksi Terakhir",
                        style = MaterialTheme.typography.labelLarge,
                        color = SlateDark,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (snapshot.recentTransactions.isEmpty()) {
                    Surface(
                        color = SoftSurface,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Belum ada transaksi tercatat di cabang ini. Setiap pesanan kasir akan langsung muncul di sini.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateMuted,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                } else {
                    snapshot.recentTransactions.forEach { tx ->
                        Surface(
                            color = SoftSurface,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${tx.receiptNumber} • ${if (tx.orderType == OrderType.DINE_IN.label && tx.tableNumber.isNotBlank()) tx.tableNumber else tx.orderType}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = SlateDark,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${Formatters.dateTime(tx.createdAt)} • ${tx.cashierName} • ${tx.paymentMethod}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SlateMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = Formatters.rupiah(tx.totalAmount),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    color = ForestGreen,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MonitorHeroTile(
    title: String,
    value: String,
    subtitle: String,
    icon: ImageVector,
    containerBrush: Brush,
    contentColor: Color,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(containerBrush)
            .padding(12.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(icon, contentDescription = null, tint = accentColor, modifier = Modifier.size(14.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelSmall,
                    color = accentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontFamily = JetBrainsMonoFontFamily,
                color = contentColor,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun MiniStatChip(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = SoftSurface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, BorderOutline),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = SlateMuted)
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                fontFamily = JetBrainsMonoFontFamily,
                color = SlateDark,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
