package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.DailySalesVolumePoint
import com.example.model.Formatters
import com.example.ui.theme.BorderOutline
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
import java.util.Locale

@Composable
fun PosDailyStatsCard(
    points: List<DailySalesVolumePoint>,
    modifier: Modifier = Modifier
) {
    var isExpanded by remember { mutableStateOf(true) }
    var selectedIndex by remember(points) {
        val lastActive = points.indexOfLast { it.transactionCount > 0 || it.revenue > 0L }
        mutableIntStateOf(if (lastActive >= 0) lastActive else (points.lastIndex).coerceAtLeast(0))
    }

    val totalRevenue7d = remember(points) { points.sumOf { it.revenue } }
    val totalTx7d = remember(points) { points.sumOf { it.transactionCount } }
    val todayPoint = points.lastOrNull()
    val todayRevenue = todayPoint?.revenue ?: 0L
    val todayTx = todayPoint?.transactionCount ?: 0

    val maxRevenue = remember(points) {
        (points.maxOfOrNull { it.revenue } ?: 0L).coerceAtLeast(1L)
    }
    val maxTx = remember(points) {
        (points.maxOfOrNull { it.transactionCount } ?: 0).coerceAtLeast(1)
    }

    val animProgress by animateFloatAsState(
        targetValue = if (isExpanded) 1f else 0f,
        animationSpec = tween(durationMillis = 360),
        label = "pos_stats_chart_anim"
    )

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = PureWhite),
        border = BorderStroke(1.dp, BorderOutline),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("pos_daily_stats_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header row with expand/collapse button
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
                        color = ForestGreenSoft,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.size(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Insights,
                                contentDescription = null,
                                tint = ForestGreen,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "Statistik Harian (7 Hari)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = ForestGreen,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Pantau total pendapatan & transaksi",
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                IconButton(
                    onClick = { isExpanded = !isExpanded },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("pos_stats_toggle_button")
                ) {
                    Icon(
                        imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (isExpanded) "Sembunyikan grafik" else "Tampilkan grafik",
                        tint = ForestGreen
                    )
                }
            }

            // 7-Day & Today Quick KPI Strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    color = ForestGreenSoft,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Pendapatan 7 Hari",
                            style = MaterialTheme.typography.labelSmall,
                            color = ForestGreenDark
                        )
                        Text(
                            text = Formatters.rupiah(totalRevenue7d),
                            style = MaterialTheme.typography.titleSmall,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            color = ForestGreen,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Hari ini: ${Formatters.rupiah(todayRevenue)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Surface(
                    color = RosePinkSoft,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Transaksi 7 Hari",
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateDark
                        )
                        Text(
                            text = "$totalTx7d transaksi",
                            style = MaterialTheme.typography.titleSmall,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            color = SlateDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Hari ini: $todayTx transaksi",
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            AnimatedVisibility(visible = isExpanded) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (points.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(100.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Belum ada data transaksi 7 hari terakhir",
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateMuted
                            )
                        }
                    } else {
                        val safeSelected = selectedIndex.coerceIn(0, points.lastIndex)
                        val selectedPoint = points[safeSelected]

                        // Legend + Selected Day Tooltip Strip
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .background(ForestGreen, RoundedCornerShape(3.dp))
                                    )
                                    Text(
                                        text = "Pendapatan",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SlateMuted
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(RosePink)
                                    )
                                    Text(
                                        text = "Transaksi",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SlateMuted
                                    )
                                }
                            }

                            Text(
                                text = "Ketuk hari untuk detail",
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateMuted
                            )
                        }

                        // Selected day detail chip
                        Surface(
                            color = SoftSurface,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, BorderOutline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("pos_stats_selected_day")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = selectedPoint.fullDateLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = SlateDark
                                )
                                Text(
                                    text = "${Formatters.rupiah(selectedPoint.revenue)} • ${selectedPoint.transactionCount} tx",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    color = ForestGreenDark
                                )
                            }
                        }

                        // Composed Bar (Revenue) + Line (Transaction Count) Chart
                        val hasAnyRevenue = points.any { it.revenue > 0L }
                        val hasAnyTx = points.any { it.transactionCount > 0 }
                        val yRevTop = if (hasAnyRevenue) formatPosCompactRupiah(maxRevenue) else "0"
                        val yRevMid = if (hasAnyRevenue) formatPosCompactRupiah(maxRevenue / 2L) else ""
                        val yTxTop = if (hasAnyTx) "${maxTx}tx" else "0"

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Bottom
                        ) {
                            // Left Y-Axis: Revenue
                            Column(
                                modifier = Modifier
                                    .width(44.dp)
                                    .height(126.dp)
                                    .padding(end = 6.dp),
                                verticalArrangement = Arrangement.SpaceBetween,
                                horizontalAlignment = Alignment.End
                            ) {
                                Text(
                                    text = yRevTop,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 10.sp,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    color = ForestGreen,
                                    maxLines = 1
                                )
                                Text(
                                    text = yRevMid,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 10.sp,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    color = SlateMuted,
                                    maxLines = 1
                                )
                                Text(
                                    text = "0",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 10.sp,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    color = SlateMuted
                                )
                            }

                            // Center Chart Canvas + Tap Columns
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(126.dp)
                            ) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                                    val topPad = 10.dp.toPx()
                                    val bottomPad = 4.dp.toPx()
                                    val chartHeight = (size.height - topPad - bottomPad).coerceAtLeast(1f)
                                    val baseLineY = size.height - bottomPad

                                    // Gridlines
                                    listOf(topPad, topPad + chartHeight * 0.5f, baseLineY).forEach { y ->
                                        drawLine(
                                            color = BorderOutline,
                                            start = Offset(0f, y),
                                            end = Offset(size.width, y),
                                            strokeWidth = 1.dp.toPx(),
                                            pathEffect = dash
                                        )
                                    }

                                    val count = points.size
                                    val slotWidth = size.width / count.toFloat()
                                    val barWidth = (slotWidth * 0.44f).coerceAtMost(24.dp.toPx())
                                    val linePoints = ArrayList<Offset>(count)

                                    points.forEachIndexed { idx, pt ->
                                        val cx = idx * slotWidth + slotWidth / 2f
                                        val isSelected = idx == safeSelected

                                        if (isSelected) {
                                            drawRoundRect(
                                                color = RosePinkSoft.copy(alpha = 0.7f),
                                                topLeft = Offset(idx * slotWidth + 2.dp.toPx(), 2.dp.toPx()),
                                                size = Size((slotWidth - 4.dp.toPx()).coerceAtLeast(1f), size.height - 4.dp.toPx()),
                                                cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                                            )
                                        }

                                        val revFrac = if (hasAnyRevenue) {
                                            (pt.revenue.toFloat() / maxRevenue.toFloat()).coerceIn(0f, 1f) * animProgress
                                        } else 0f
                                        val barHeight = if (pt.revenue > 0L) {
                                            (chartHeight * revFrac).coerceAtLeast(4.dp.toPx())
                                        } else {
                                            2.dp.toPx()
                                        }

                                        val barBrush = when {
                                            pt.revenue <= 0L -> Brush.verticalGradient(listOf(BorderOutline, BorderOutline))
                                            isSelected -> Brush.verticalGradient(listOf(ForestGreen, ForestGreenDark))
                                            else -> Brush.verticalGradient(
                                                listOf(ForestGreen.copy(alpha = 0.78f), ForestGreenDark.copy(alpha = 0.85f))
                                            )
                                        }

                                        drawRoundRect(
                                            brush = barBrush,
                                            topLeft = Offset(cx - barWidth / 2f, baseLineY - barHeight),
                                            size = Size(barWidth, barHeight),
                                            cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
                                        )

                                        val txFrac = if (hasAnyTx) {
                                            (pt.transactionCount.toFloat() / maxTx.toFloat()).coerceIn(0f, 1f) * animProgress
                                        } else 0f
                                        val dotY = baseLineY - (chartHeight * txFrac)
                                        linePoints.add(Offset(cx, dotY))
                                    }

                                    // Transaction Count Line Overlay
                                    if (linePoints.size >= 2) {
                                        val path = Path().apply {
                                            moveTo(linePoints.first().x, linePoints.first().y)
                                            for (i in 1 until linePoints.size) {
                                                lineTo(linePoints[i].x, linePoints[i].y)
                                            }
                                        }
                                        drawPath(
                                            path = path,
                                            color = RosePink,
                                            style = Stroke(
                                                width = 2.4.dp.toPx(),
                                                cap = StrokeCap.Round,
                                                join = StrokeJoin.Round
                                            )
                                        )
                                    }

                                    // Data dots for Transaction Count
                                    linePoints.forEachIndexed { idx, center ->
                                        val isSelected = idx == safeSelected
                                        val outerRadius = if (isSelected) 5.5.dp.toPx() else 4.dp.toPx()
                                        drawCircle(
                                            color = PureWhite,
                                            radius = outerRadius + 1.5.dp.toPx(),
                                            center = center
                                        )
                                        drawCircle(
                                            color = if (isSelected) ForestGreenDark else RosePink,
                                            radius = outerRadius,
                                            center = center
                                        )
                                    }
                                }

                                // Interactive day tap columns
                                Row(modifier = Modifier.fillMaxSize()) {
                                    points.forEachIndexed { idx, _ ->
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight()
                                                .clickable { selectedIndex = idx }
                                                .testTag("pos_stats_day_$idx")
                                        )
                                    }
                                }
                            }

                            // Right Y-Axis: Transaction Count
                            Column(
                                modifier = Modifier
                                    .width(34.dp)
                                    .height(126.dp)
                                    .padding(start = 6.dp),
                                verticalArrangement = Arrangement.SpaceBetween,
                                horizontalAlignment = Alignment.Start
                            ) {
                                Text(
                                    text = yTxTop,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 10.sp,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    color = SlateDark,
                                    maxLines = 1
                                )
                                Spacer(modifier = Modifier.height(1.dp))
                                Text(
                                    text = "0",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 10.sp,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    color = SlateMuted
                                )
                            }
                        }

                        // X-Axis Day Labels aligned to columns
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 44.dp, end = 34.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            points.forEachIndexed { idx, pt ->
                                val isSelected = idx == safeSelected
                                Text(
                                    text = pt.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 10.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isSelected) ForestGreen else SlateMuted,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatPosCompactRupiah(amount: Long): String {
    return when {
        amount >= 1_000_000L -> {
            val jt = amount / 1_000_000.0
            String.format(Locale.US, "%.1fjt", jt).replace(".0jt", "jt")
        }
        amount >= 1_000L -> "${amount / 1_000L}rb"
        else -> amount.toString()
    }
}
