package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CallSplit
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.model.CartItem
import com.example.model.Formatters
import com.example.model.PaymentMethod
import com.example.model.SplitBillMode
import com.example.model.SplitPaymentShare
import com.example.model.StoreSettings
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
import com.example.viewmodel.CartTotals

@Composable
fun SplitBillDialog(
    cartItems: List<CartItem>,
    cartTotals: CartTotals,
    settings: StoreSettings,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onConfirmSplitByItem: (Map<String, Int>, PaymentMethod, Long) -> Unit,
    onConfirmSplitEqual: (List<SplitPaymentShare>) -> Unit
) {
    var mode by remember { mutableStateOf(SplitBillMode.BY_ITEM) }

    // --- State for BY_ITEM ---
    val selectedQtyMap = remember(cartItems) {
        mutableStateMapOf<String, Int>().apply {
            cartItems.forEach { put(it.menu.id, 0) }
        }
    }
    var itemPayMethod by remember { mutableStateOf(PaymentMethod.TUNAI) }
    var itemCashInput by remember { mutableStateOf("") }
    var qrisZoomAmount by remember { mutableStateOf<Long?>(null) }
    var showQrisZoom by remember { mutableStateOf(false) }
    val qrisBitmap = rememberDecodedQrisBitmap(settings.qrisImageBase64)

    val selectedSubtotal = cartItems.sumOf { item ->
        val q = (selectedQtyMap[item.menu.id] ?: 0).coerceIn(0, item.quantity)
        item.menu.sellingPrice * q.toLong()
    }
    val selectedCount = cartItems.sumOf { item ->
        (selectedQtyMap[item.menu.id] ?: 0).coerceIn(0, item.quantity)
    }
    val isAllItemsSelected = cartItems.isNotEmpty() &&
        cartItems.all { (selectedQtyMap[it.menu.id] ?: 0) == it.quantity }
    val splitItemDiscount = when {
        selectedSubtotal <= 0L || cartTotals.discountAmount <= 0L || cartTotals.subtotal <= 0L -> 0L
        isAllItemsSelected -> cartTotals.discountAmount
        else -> (cartTotals.discountAmount * selectedSubtotal) / cartTotals.subtotal
    }
    val afterDisc = (selectedSubtotal - splitItemDiscount).coerceAtLeast(0L)
    val splitItemTax = if (selectedSubtotal > 0L && settings.taxEnabled && settings.taxPercent > 0L) {
        afterDisc * settings.taxPercent / 100L
    } else 0L
    val splitItemTotal = afterDisc + splitItemTax
    val remainingTotal = (cartTotals.totalAmount - splitItemTotal).coerceAtLeast(0L)

    val itemCashValue = itemCashInput.filter { it.isDigit() }.toLongOrNull() ?: 0L
    val itemCashOk = itemPayMethod != PaymentMethod.TUNAI || itemCashValue >= splitItemTotal
    val itemChange = (itemCashValue - splitItemTotal).coerceAtLeast(0L)

    // --- State for EQUAL ---
    var splitCount by remember { mutableIntStateOf(2) }
    val equalMethods = remember {
        mutableStateMapOf<Int, PaymentMethod>()
    }
    val equalCashInputs = remember {
        mutableStateMapOf<Int, String>()
    }

    val totalCartCost = remember(cartItems) {
        cartItems.sumOf { it.menu.costPrice * it.quantity.toLong() }
    }
    val equalShares = remember(splitCount, cartTotals, totalCartCost, equalMethods.toMap(), equalCashInputs.toMap()) {
        val count = splitCount.coerceIn(2, 10)
        val subChunks = distributeEvenly(cartTotals.subtotal, count)
        val discChunks = distributeEvenly(cartTotals.discountAmount, count)
        val taxChunks = distributeEvenly(cartTotals.taxAmount, count)
        val totalChunks = distributeEvenly(cartTotals.totalAmount, count)
        val costChunks = distributeEvenly(totalCartCost, count)

        (0 until count).map { idx ->
            val shareIdx = idx + 1
            val method = equalMethods[shareIdx] ?: PaymentMethod.TUNAI
            val shareTotal = totalChunks[idx]
            val rawCash = equalCashInputs[shareIdx]?.filter { it.isDigit() }?.toLongOrNull()
                ?: shareTotal
            val actualReceived = if (method == PaymentMethod.TUNAI) rawCash else shareTotal
            val change = (actualReceived - shareTotal).coerceAtLeast(0L)
            SplitPaymentShare(
                shareIndex = shareIdx,
                totalShares = count,
                paymentMethod = method,
                subtotal = subChunks[idx],
                discountAmount = discChunks[idx],
                taxAmount = taxChunks[idx],
                totalAmount = shareTotal,
                totalCost = costChunks[idx],
                cashReceived = actualReceived,
                changeAmount = change
            )
        }
    }
    val allEqualSharesValid = equalShares.all {
        it.paymentMethod != PaymentMethod.TUNAI || it.cashReceived >= it.totalAmount
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .widthIn(max = 560.dp),
            shape = RoundedCornerShape(24.dp),
            color = PureWhite,
            tonalElevation = 8.dp
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .heightIn(max = 680.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .background(ForestGreenSoft, RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CallSplit,
                                contentDescription = null,
                                tint = ForestGreen
                            )
                        }
                        Column {
                            Text(
                                text = "Split Bill Pesanan",
                                style = MaterialTheme.typography.titleLarge,
                                color = ForestGreen,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Total Tagihan: ${Formatters.rupiah(cartTotals.totalAmount)}",
                                style = MaterialTheme.typography.labelMedium,
                                fontFamily = JetBrainsMonoFontFamily,
                                color = SlateMuted
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Tutup split bill")
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Mode Tabs
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SplitBillMode.entries.forEach { entry ->
                        val selected = mode == entry
                        FilterChip(
                            selected = selected,
                            onClick = { mode = entry },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (entry == SplitBillMode.BY_ITEM) {
                                        Icons.Rounded.ReceiptLong
                                    } else {
                                        Icons.Rounded.Group
                                    },
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = entry.label,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ForestGreen,
                                selectedLabelColor = PureWhite,
                                selectedLeadingIconColor = PureWhite
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("split_mode_${entry.name}")
                        )
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = BorderOutline)

                // Scrollable body
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (mode == SplitBillMode.BY_ITEM) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Pilih item yang dibayar sekarang",
                                style = MaterialTheme.typography.labelLarge,
                                color = SlateDark
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                TextButton(
                                    onClick = {
                                        cartItems.forEach { selectedQtyMap[it.menu.id] = it.quantity }
                                        itemCashInput = ""
                                    }
                                ) {
                                    Text("Semua", color = ForestGreen)
                                }
                                TextButton(
                                    onClick = {
                                        cartItems.forEach { selectedQtyMap[it.menu.id] = 0 }
                                        itemCashInput = ""
                                    }
                                ) {
                                    Text("Reset", color = SlateMuted)
                                }
                            }
                        }

                        cartItems.forEach { item ->
                            val picked = (selectedQtyMap[item.menu.id] ?: 0).coerceIn(0, item.quantity)
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (picked > 0) ForestGreenSoft else SoftSurface,
                                border = if (picked > 0) {
                                    androidx.compose.foundation.BorderStroke(1.2.dp, ForestGreen.copy(alpha = 0.45f))
                                } else null,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.menu.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = SlateDark,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${Formatters.rupiah(item.menu.sellingPrice)} • Pesanan: ${item.quantity}x",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            color = SlateMuted
                                        )
                                    }

                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            onClick = {
                                                if (picked > 0) {
                                                    selectedQtyMap[item.menu.id] = picked - 1
                                                }
                                            },
                                            enabled = picked > 0,
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(Icons.Rounded.Remove, contentDescription = "Kurangi item split")
                                        }
                                        Text(
                                            text = "$picked/${item.quantity}",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            color = if (picked > 0) ForestGreenDark else SlateMuted,
                                            modifier = Modifier.padding(horizontal = 4.dp)
                                        )
                                        IconButton(
                                            onClick = {
                                                if (picked < item.quantity) {
                                                    selectedQtyMap[item.menu.id] = picked + 1
                                                }
                                            },
                                            enabled = picked < item.quantity,
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(Icons.Rounded.Add, contentDescription = "Tambah item split")
                                        }
                                    }
                                }
                            }
                        }

                        // Summary Card for Selected Share
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = SoftSurface,
                            border = androidx.compose.foundation.BorderStroke(1.dp, BorderOutline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                SplitInfoRow("Subtotal Bagian ($selectedCount item)", Formatters.rupiah(selectedSubtotal))
                                if (splitItemDiscount > 0L) {
                                    SplitInfoRow("Diskon Proporsional", "-${Formatters.rupiah(splitItemDiscount)}", RosePink)
                                }
                                if (settings.taxEnabled && splitItemTax > 0L) {
                                    SplitInfoRow("Pajak PB1 (${settings.taxPercent}%)", Formatters.rupiah(splitItemTax))
                                }
                                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = BorderOutline)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Total Bayar Bagian Ini", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = Formatters.rupiah(splitItemTotal),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        color = ForestGreen,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                if (selectedCount > 0 && remainingTotal > 0L) {
                                    SplitInfoRow("Sisa di Keranjang Nanti", Formatters.rupiah(remainingTotal), SlateMuted)
                                }
                            }
                        }

                        if (selectedCount > 0) {
                            Text("Metode Pembayaran", style = MaterialTheme.typography.labelLarge)
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                PaymentMethod.entries.forEach { method ->
                                    FilterChip(
                                        selected = itemPayMethod == method,
                                        onClick = { itemPayMethod = method },
                                        label = { Text(method.label) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = ForestGreen,
                                            selectedLabelColor = PureWhite
                                        )
                                    )
                                }
                            }

                            if (itemPayMethod == PaymentMethod.TUNAI) {
                                OutlinedTextField(
                                    value = itemCashInput,
                                    onValueChange = { itemCashInput = it.filter { ch -> ch.isDigit() } },
                                    label = { Text("Tunai Diterima (Rp)") },
                                    placeholder = { Text(splitItemTotal.toString()) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { itemCashInput = splitItemTotal.toString() },
                                        modifier = Modifier.weight(1f),
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
                                    ) {
                                        Text("Uang Pas", style = MaterialTheme.typography.labelSmall)
                                    }
                                    OutlinedButton(
                                        onClick = { itemCashInput = "50000" },
                                        modifier = Modifier.weight(1f),
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
                                    ) {
                                        Text("50rb", style = MaterialTheme.typography.labelSmall)
                                    }
                                    OutlinedButton(
                                        onClick = { itemCashInput = "100000" },
                                        modifier = Modifier.weight(1f),
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
                                    ) {
                                        Text("100rb", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                                Surface(
                                    color = if (itemCashOk) ForestGreenSoft else DangerRedSoft,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = if (itemCashOk) "Kembalian" else "Tunai Kurang",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (itemCashOk) ForestGreenDark else DangerRed
                                        )
                                        Text(
                                            text = if (itemCashOk) Formatters.rupiah(itemChange) else Formatters.rupiah(splitItemTotal - itemCashValue),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            color = if (itemCashOk) ForestGreenDark else DangerRed,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            } else if (itemPayMethod == PaymentMethod.QRIS) {
                                StoreQrisPreviewCard(
                                    qrisBitmap = qrisBitmap,
                                    storeName = settings.storeName,
                                    emptyMessage = "QRIS toko belum diupload. Tambahkan di menu Pengaturan > QRIS Pembayaran Toko.",
                                    maxImageHeight = 160.dp,
                                    onZoomClick = if (qrisBitmap != null) {
                                        {
                                            qrisZoomAmount = splitItemTotal
                                            showQrisZoom = true
                                        }
                                    } else null
                                )
                            }
                        }
                    } else {
                        // EQUAL SPLIT MODE
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = SoftSurface,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Bagi menjadi berapa orang?", style = MaterialTheme.typography.labelLarge)
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            onClick = { if (splitCount > 2) splitCount-- },
                                            enabled = splitCount > 2,
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(Icons.Rounded.Remove, contentDescription = "Kurangi jumlah orang")
                                        }
                                        Text(
                                            text = "$splitCount",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            color = ForestGreen,
                                            modifier = Modifier.padding(horizontal = 6.dp)
                                        )
                                        IconButton(
                                            onClick = { if (splitCount < 10) splitCount++ },
                                            enabled = splitCount < 10,
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(Icons.Rounded.Add, contentDescription = "Tambah jumlah orang")
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    listOf(2, 3, 4, 5, 6).forEach { preset ->
                                        FilterChip(
                                            selected = splitCount == preset,
                                            onClick = { splitCount = preset },
                                            label = { Text("$preset Orang") },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = ForestGreen,
                                                selectedLabelColor = PureWhite
                                            )
                                        )
                                    }
                                }
                            }
                        }

                        equalShares.forEach { share ->
                            val idx = share.shareIndex
                            val isCash = share.paymentMethod == PaymentMethod.TUNAI
                            val cashFieldText = equalCashInputs[idx] ?: share.totalAmount.toString()
                            val cashSufficient = !isCash || share.cashReceived >= share.totalAmount

                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = PureWhite,
                                border = androidx.compose.foundation.BorderStroke(
                                    1.dp,
                                    if (cashSufficient) BorderOutline else DangerRed.copy(alpha = 0.6f)
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Orang $idx dari ${share.totalShares}",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = ForestGreen
                                        )
                                        Text(
                                            text = Formatters.rupiah(share.totalAmount),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            color = SlateDark
                                        )
                                    }

                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        PaymentMethod.entries.forEach { m ->
                                            FilterChip(
                                                selected = share.paymentMethod == m,
                                                onClick = { equalMethods[idx] = m },
                                                label = { Text(m.label, style = MaterialTheme.typography.labelSmall) },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = ForestGreen,
                                                    selectedLabelColor = PureWhite
                                                )
                                            )
                                        }
                                    }

                                    if (share.paymentMethod == PaymentMethod.QRIS) {
                                        StoreQrisPreviewCard(
                                            qrisBitmap = qrisBitmap,
                                            storeName = settings.storeName,
                                            emptyMessage = "QRIS toko belum diupload (atur di Pengaturan).",
                                            maxImageHeight = 130.dp,
                                            onZoomClick = if (qrisBitmap != null) {
                                                {
                                                    qrisZoomAmount = share.totalAmount
                                                    showQrisZoom = true
                                                }
                                            } else null
                                        )
                                    }

                                    if (isCash) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            OutlinedTextField(
                                                value = cashFieldText,
                                                onValueChange = { raw ->
                                                    equalCashInputs[idx] = raw.filter { it.isDigit() }
                                                },
                                                label = { Text("Tunai Orang $idx") },
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                                singleLine = true,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Surface(
                                                color = if (cashSufficient) ForestGreenSoft else DangerRedSoft,
                                                shape = RoundedCornerShape(10.dp)
                                            ) {
                                                Column(
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                                    horizontalAlignment = Alignment.End
                                                ) {
                                                    Text(
                                                        text = if (cashSufficient) "Kembali" else "Kurang",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = if (cashSufficient) ForestGreenDark else DangerRed
                                                    )
                                                    Text(
                                                        text = if (cashSufficient) {
                                                            Formatters.rupiah(share.changeAmount)
                                                        } else {
                                                            Formatters.rupiah(share.totalAmount - share.cashReceived)
                                                        },
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontFamily = JetBrainsMonoFontFamily,
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (cashSufficient) ForestGreenDark else DangerRed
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

                Spacer(modifier = Modifier.height(14.dp))

                // Footer Actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("Batal")
                    }

                    if (mode == SplitBillMode.BY_ITEM) {
                        Button(
                            onClick = {
                                val snapshot = selectedQtyMap.toMap()
                                val actualCash = if (itemPayMethod == PaymentMethod.TUNAI) itemCashValue else splitItemTotal
                                onConfirmSplitByItem(snapshot, itemPayMethod, actualCash)
                            },
                            enabled = selectedCount > 0 && itemCashOk && !isBusy,
                            modifier = Modifier
                                .weight(1.5f)
                                .height(48.dp)
                                .testTag("confirm_split_item_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = RosePink,
                                contentColor = SlateDark
                            )
                        ) {
                            Text(
                                text = "Bayar Bagian Ini",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    } else {
                        Button(
                            onClick = { onConfirmSplitEqual(equalShares) },
                            enabled = allEqualSharesValid && !isBusy,
                            modifier = Modifier
                                .weight(1.5f)
                                .height(48.dp)
                                .testTag("confirm_split_equal_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = RosePink,
                                contentColor = SlateDark
                            )
                        ) {
                            Text(
                                text = "Proses $splitCount Struk",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }

    if (showQrisZoom && qrisBitmap != null) {
        StoreQrisZoomDialog(
            qrisBitmap = qrisBitmap,
            storeName = settings.storeName,
            totalAmount = qrisZoomAmount,
            onDismiss = { showQrisZoom = false }
        )
    }
}

@Composable
private fun SplitInfoRow(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color = SlateDark
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = SlateMuted)
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontFamily = JetBrainsMonoFontFamily,
            color = valueColor,
            fontWeight = FontWeight.SemiBold
        )
    }
}

private fun distributeEvenly(total: Long, parts: Int): List<Long> {
    if (parts <= 0) return emptyList()
    val base = total / parts
    val remainder = (total % parts).toInt()
    return List(parts) { index ->
        if (index < remainder) base + 1L else base
    }
}
