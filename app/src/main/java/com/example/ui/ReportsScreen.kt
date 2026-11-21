package com.example.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.model.DailyChartPoint
import com.example.model.DailySalesVolumePoint
import com.example.model.ExpenseRecord
import com.example.model.FinancialSummary
import com.example.model.Formatters
import com.example.model.ReportPeriod
import com.example.model.TransactionRecord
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
import com.example.ui.theme.WarningAmber
import com.example.util.ReceiptPrinter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportsScreen(
    period: ReportPeriod,
    summary: FinancialSummary,
    last7DaysVolume: List<DailySalesVolumePoint>,
    transactions: List<TransactionRecord>,
    expenses: List<ExpenseRecord>,
    isBusy: Boolean,
    onSelectPeriod: (ReportPeriod) -> Unit,
    onCustomDateRange: (Long, Long) -> Unit,
    onAddExpense: (title: String, category: String, amount: Long, notes: String, onDone: () -> Unit) -> Unit,
    onDeleteExpense: (String) -> Unit
) {
    val context = LocalContext.current
    var showDatePicker by remember { mutableStateOf(false) }
    var showExpenseDialog by remember { mutableStateOf(false) }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            runCatching {
                val csv = ReceiptPrinter.buildFinancialCsvReport(
                    periodLabel = period.label,
                    summary = summary,
                    transactions = transactions,
                    expenses = expenses
                )
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(csv.toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                Toast.makeText(context, "Laporan CSV/Excel berhasil diekspor.", Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(context, "Gagal ekspor CSV: ${it.localizedMessage}", Toast.LENGTH_LONG).show()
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Laporan Keuangan & Laba Bersih",
                        style = MaterialTheme.typography.headlineSmall,
                        color = ForestGreen
                    )
                    Text(
                        text = "Pantau omzet, HPP modal, pengeluaran, dan profit bersih",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateMuted
                    )
                }

                OutlinedButton(
                    onClick = {
                        exportCsvLauncher.launch("Laporan_Cigara_${period.name.lowercase()}.csv")
                    },
                    modifier = Modifier.testTag("export_csv_button")
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Export CSV")
                }
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ReportPeriod.entries.forEach { p ->
                    FilterChip(
                        selected = period == p,
                        onClick = {
                            if (p == ReportPeriod.CUSTOM) {
                                showDatePicker = true
                            } else {
                                onSelectPeriod(p)
                            }
                        },
                        label = { Text(p.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ForestGreen,
                            selectedLabelColor = PureWhite
                        )
                    )
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    KpiCard(
                        title = "Total Omzet",
                        value = Formatters.rupiah(summary.grossRevenue),
                        subtitle = "${summary.transactionCount} transaksi",
                        containerColor = ForestGreen,
                        contentColor = PureWhite,
                        modifier = Modifier.weight(1f)
                    )
                    KpiCard(
                        title = "Laba Bersih (Profit)",
                        value = Formatters.rupiah(summary.netProfit),
                        subtitle = "Omzet - HPP - Beban",
                        containerColor = if (summary.netProfit >= 0L) RosePinkSoft else DangerRedSoft,
                        contentColor = if (summary.netProfit >= 0L) SlateDark else DangerRed,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    KpiCard(
                        title = "Total Modal (HPP)",
                        value = Formatters.rupiah(summary.totalHpp),
                        subtitle = "Harga pokok menu",
                        containerColor = PureWhite,
                        contentColor = SlateDark,
                        modifier = Modifier.weight(1f)
                    )
                    KpiCard(
                        title = "Pengeluaran Ops",
                        value = Formatters.rupiah(summary.totalExpenses),
                        subtitle = "${expenses.size} pos beban",
                        containerColor = PureWhite,
                        contentColor = WarningAmber,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // 7-Day Daily Sales Volume Trend Chart
        item {
            DailySalesVolume7DaysCard(points = last7DaysVolume)
        }

        // Sales & Profit Bar Chart
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                border = androidx.compose.foundation.BorderStroke(1.dp, BorderOutline)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.TrendingUp, contentDescription = null, tint = ForestGreen)
                        Text("Grafik Penjualan & Laba Kotor", style = MaterialTheme.typography.titleMedium, color = ForestGreen)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        LegendChip(color = ForestGreen, label = "Omzet")
                        LegendChip(color = RosePink, label = "Laba (Setelah HPP)")
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    SalesBarChart(points = summary.dailySeries)
                }
            }
        }

        // Best Seller Ranking
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                border = androidx.compose.foundation.BorderStroke(1.dp, BorderOutline)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.LocalFireDepartment, contentDescription = null, tint = RosePink)
                        Text("Menu Terlaris (Best Seller)", style = MaterialTheme.typography.titleMedium, color = ForestGreen)
                    }
                    if (summary.bestSellers.isEmpty()) {
                        Text("Belum ada data penjualan pada periode ini.", style = MaterialTheme.typography.bodySmall, color = SlateMuted)
                    } else {
                        summary.bestSellers.forEachIndexed { idx, entry ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (idx == 0) RosePink else ForestGreenSoft
                                    ) {
                                        Text(
                                            text = "#${idx + 1}",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                    Column {
                                        Text(entry.name, style = MaterialTheme.typography.titleSmall)
                                        Text("${entry.quantitySold} porsi terjual", style = MaterialTheme.typography.bodySmall, color = SlateMuted)
                                    }
                                }
                                Text(
                                    text = Formatters.rupiah(entry.revenue),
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

        // Expenses Header + Add Button
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Pengeluaran Operasional",
                    style = MaterialTheme.typography.titleLarge,
                    color = ForestGreen
                )
                Button(
                    onClick = { showExpenseDialog = true },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RosePink,
                        contentColor = SlateDark
                    ),
                    modifier = Modifier.testTag("add_expense_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Catat Beban", fontWeight = FontWeight.Bold)
                }
            }
        }

        if (expenses.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = PureWhite,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Belum ada pengeluaran tercatat di periode ini.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateMuted,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(expenses, key = { it.id }) { exp ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = PureWhite),
                    border = androidx.compose.foundation.BorderStroke(1.dp, BorderOutline)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(exp.title, style = MaterialTheme.typography.titleSmall, color = SlateDark)
                            Text(
                                text = "${exp.category} • ${Formatters.dateTime(exp.createdAt)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateMuted
                            )
                            if (exp.notes.isNotBlank()) {
                                Text(exp.notes, style = MaterialTheme.typography.labelSmall, color = SlateMuted)
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "-${Formatters.rupiah(exp.amount)}",
                                style = MaterialTheme.typography.labelLarge,
                                fontFamily = JetBrainsMonoFontFamily,
                                color = DangerRed,
                                fontWeight = FontWeight.Bold
                            )
                            IconButton(onClick = { onDeleteExpense(exp.id) }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Hapus pengeluaran", tint = SlateMuted)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        val rangeState = rememberDateRangePickerState()
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val s = rangeState.selectedStartDateMillis
                        val e = rangeState.selectedEndDateMillis ?: s
                        if (s != null && e != null) {
                            onCustomDateRange(s, e)
                        }
                        showDatePicker = false
                    }
                ) {
                    Text("Terapkan")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Batal") }
            }
        ) {
            DateRangePicker(state = rangeState, modifier = Modifier.height(420.dp))
        }
    }

    if (showExpenseDialog) {
        var title by remember { mutableStateOf("") }
        var category by remember { mutableStateOf("Bahan Baku") }
        var amountText by remember { mutableStateOf("") }
        var notes by remember { mutableStateOf("") }
        val categories = listOf("Bahan Baku", "Operasional", "Utilitas", "Lainnya")

        AlertDialog(
            onDismissRequest = { showExpenseDialog = false },
            title = { Text("Catat Pengeluaran Harian", color = ForestGreen) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Nama Pengeluaran (misal: Es Batu, Gas)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        categories.forEach { cat ->
                            FilterChip(
                                selected = category == cat,
                                onClick = { category = cat },
                                label = { Text(cat) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it.filter { c -> c.isDigit() } },
                        label = { Text("Nominal (Rp)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Catatan (Opsional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAddExpense(title, category, amountText.toLongOrNull() ?: 0L, notes) {
                            showExpenseDialog = false
                        }
                    },
                    enabled = title.isNotBlank() && amountText.isNotBlank() && !isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = ForestGreen)
                ) {
                    Text("Simpan")
                }
            },
            dismissButton = {
                TextButton(onClick = { showExpenseDialog = false }) { Text("Batal") }
            }
        )
    }
}

@Composable
private fun KpiCard(
    title: String,
    value: String,
    subtitle: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = if (containerColor == PureWhite) androidx.compose.foundation.BorderStroke(1.dp, BorderOutline) else null
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = contentColor.copy(alpha = 0.85f))
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontFamily = JetBrainsMonoFontFamily,
                color = contentColor,
                fontWeight = FontWeight.Bold
            )
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = contentColor.copy(alpha = 0.7f))
        }
    }
}

@Composable
private fun LegendChip(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .background(color, RoundedCornerShape(3.dp))
        )
        Text(label, style = MaterialTheme.typography.labelSmall, color = SlateMuted)
    }
}

@Composable
private fun SalesBarChart(points: List<DailyChartPoint>) {
    if (points.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(120.dp),
            contentAlignment = Alignment.Center
        ) {
            Text("Belum ada grafik transaksi di periode ini", style = MaterialTheme.typography.bodySmall, color = SlateMuted)
        }
        return
    }

    val maxVal = (points.maxOfOrNull { maxOf(it.revenue, it.profit) } ?: 1L).coerceAtLeast(1L)

    Column {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(148.dp)
        ) {
            val groupCount = points.size
            val groupWidth = size.width / groupCount
            val barWidth = (groupWidth * 0.28f).coerceAtMost(28.dp.toPx())
            val maxBarHeight = size.height - 12.dp.toPx()

            points.forEachIndexed { idx, pt ->
                val cx = idx * groupWidth + groupWidth / 2f
                val revH = (pt.revenue.toFloat() / maxVal) * maxBarHeight
                val profH = (pt.profit.coerceAtLeast(0L).toFloat() / maxVal) * maxBarHeight

                drawRoundRect(
                    color = ForestGreen,
                    topLeft = Offset(cx - barWidth - 3f, size.height - revH),
                    size = Size(barWidth, revH),
                    cornerRadius = CornerRadius(6f, 6f)
                )
                drawRoundRect(
                    color = RosePink,
                    topLeft = Offset(cx + 3f, size.height - profH),
                    size = Size(barWidth, profH),
                    cornerRadius = CornerRadius(6f, 6f)
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceAround
        ) {
            points.forEach { pt ->
                Text(pt.label, style = MaterialTheme.typography.labelSmall, color = SlateMuted)
            }
        }
    }
}

private enum class VolumeChartMetric(val label: String) {
    ITEMS("Item Terjual"),
    TRANSACTIONS("Transaksi"),
    REVENUE("Omzet (Rp)")
}

@Composable
private fun DailySalesVolume7DaysCard(points: List<DailySalesVolumePoint>) {
    var selectedMetric by remember { mutableStateOf(VolumeChartMetric.ITEMS) }
    var selectedIndex by remember(points) {
        val lastActive = points.indexOfLast { it.transactionCount > 0 }
        mutableIntStateOf(if (lastActive >= 0) lastActive else (points.lastIndex).coerceAtLeast(0))
    }

    val totalItems7d = remember(points) { points.sumOf { it.itemsSold } }
    val totalTx7d = remember(points) { points.sumOf { it.transactionCount } }

    fun metricValue(pt: DailySalesVolumePoint): Long = when (selectedMetric) {
        VolumeChartMetric.ITEMS -> pt.itemsSold
        VolumeChartMetric.TRANSACTIONS -> pt.transactionCount.toLong()
        VolumeChartMetric.REVENUE -> pt.revenue
    }

    val maxValue = remember(points, selectedMetric) {
        (points.maxOfOrNull { metricValue(it) } ?: 0L).coerceAtLeast(1L)
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = PureWhite),
        border = BorderStroke(1.dp, BorderOutline),
        modifier = Modifier.testTag("sales_volume_7d_card")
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
                    Icon(Icons.Rounded.BarChart, contentDescription = null, tint = ForestGreen)
                    Column {
                        Text(
                            text = "Volume Penjualan 7 Hari Terakhir",
                            style = MaterialTheme.typography.titleMedium,
                            color = ForestGreen
                        )
                        Text(
                            text = "Ketuk batang grafik untuk melihat detail harian",
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateMuted
                        )
                    }
                }
                Surface(color = ForestGreenSoft, shape = RoundedCornerShape(10.dp)) {
                    Text(
                        text = "$totalItems7d item • $totalTx7d tx",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = JetBrainsMonoFontFamily,
                        color = ForestGreenDark,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VolumeChartMetric.entries.forEach { metric ->
                    FilterChip(
                        selected = selectedMetric == metric,
                        onClick = { selectedMetric = metric },
                        label = { Text(metric.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ForestGreen,
                            selectedLabelColor = PureWhite
                        ),
                        modifier = Modifier.testTag("volume_metric_${metric.name}")
                    )
                }
            }

            if (points.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Belum ada data transaksi 7 hari terakhir", style = MaterialTheme.typography.bodySmall, color = SlateMuted)
                }
            } else {
                val safeSelected = selectedIndex.coerceIn(0, points.lastIndex)
                val selectedPoint = points[safeSelected]

                // Selected Day Tooltip Detail Strip
                Surface(
                    color = RosePinkSoft,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, RosePink.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("volume_selected_day_detail")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = selectedPoint.fullDateLabel,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = SlateDark
                            )
                            Text(
                                text = "${selectedPoint.itemsSold} item terjual • ${selectedPoint.transactionCount} transaksi",
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateMuted
                            )
                        }
                        Text(
                            text = Formatters.rupiah(selectedPoint.revenue),
                            style = MaterialTheme.typography.titleSmall,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            color = ForestGreenDark
                        )
                    }
                }

                // Chart Grid + Interactive Animated Bars
                val yMidLabel = when (selectedMetric) {
                    VolumeChartMetric.REVENUE -> formatCompactRupiah(maxValue / 2L)
                    else -> (maxValue / 2L).toString()
                }
                val yTopLabel = when (selectedMetric) {
                    VolumeChartMetric.REVENUE -> formatCompactRupiah(maxValue)
                    else -> maxValue.toString()
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom
                ) {
                    // Y-Axis Scale Labels
                    Column(
                        modifier = Modifier
                            .width(44.dp)
                            .height(152.dp)
                            .padding(end = 6.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                        horizontalAlignment = Alignment.End
                    ) {
                        Text(yTopLabel, style = MaterialTheme.typography.labelSmall, fontFamily = JetBrainsMonoFontFamily, color = SlateMuted)
                        Text(yMidLabel, style = MaterialTheme.typography.labelSmall, fontFamily = JetBrainsMonoFontFamily, color = SlateMuted)
                        Text("0", style = MaterialTheme.typography.labelSmall, fontFamily = JetBrainsMonoFontFamily, color = SlateMuted)
                    }

                    // Dashed Gridlines + Bars
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(152.dp)
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                            listOf(0.05f, 0.5f, 0.98f).forEach { yFraction ->
                                val y = size.height * yFraction
                                drawLine(
                                    color = BorderOutline,
                                    start = Offset(0f, y),
                                    end = Offset(size.width, y),
                                    strokeWidth = 1.dp.toPx(),
                                    pathEffect = dash
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(top = 8.dp, bottom = 4.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            points.forEachIndexed { idx, pt ->
                                val rawVal = metricValue(pt)
                                val targetFraction = (rawVal.toFloat() / maxValue.toFloat()).coerceIn(0f, 1f)
                                val animatedFraction by animateFloatAsState(
                                    targetValue = targetFraction,
                                    animationSpec = tween(durationMillis = 320),
                                    label = "bar_anim_$idx"
                                )
                                val isSelected = idx == safeSelected

                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { selectedIndex = idx }
                                        .padding(horizontal = 4.dp)
                                        .testTag("volume_bar_$idx"),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Bottom
                                ) {
                                    if (rawVal > 0L) {
                                        val topText = when (selectedMetric) {
                                            VolumeChartMetric.REVENUE -> formatCompactRupiah(rawVal)
                                            else -> rawVal.toString()
                                        }
                                        Text(
                                            text = topText,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            color = if (isSelected) ForestGreenDark else SlateMuted,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                            maxLines = 1
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(0.68f)
                                            .height((112.dp * animatedFraction).coerceAtLeast(if (rawVal > 0L) 6.dp else 2.dp))
                                            .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                                            .background(
                                                brush = if (isSelected) {
                                                    Brush.verticalGradient(listOf(RosePink, ForestGreen))
                                                } else if (rawVal > 0L) {
                                                    Brush.verticalGradient(listOf(ForestGreen, ForestGreenDark))
                                                } else {
                                                    Brush.verticalGradient(listOf(BorderOutline, BorderOutline))
                                                }
                                            )
                                    )
                                }
                            }
                        }
                    }
                }

                // X-Axis Day Labels aligned to bars
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 44.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    points.forEachIndexed { idx, pt ->
                        val isSelected = idx == safeSelected
                        Text(
                            text = pt.label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            color = if (isSelected) ForestGreen else SlateMuted,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

private fun formatCompactRupiah(amount: Long): String {
    return when {
        amount >= 1_000_000L -> {
            val jt = amount / 1_000_000.0
            String.format(java.util.Locale.US, "%.1fjt", jt).replace(".0jt", "jt")
        }
        amount >= 1_000L -> "${amount / 1_000L}rb"
        else -> amount.toString()
    }
}
