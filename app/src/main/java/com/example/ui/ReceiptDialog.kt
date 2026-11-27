package com.example.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.model.Formatters
import com.example.model.OrderType
import com.example.model.StoreSettings
import com.example.model.TransactionRecord
import com.example.ui.theme.BorderOutline
import com.example.ui.theme.ForestGreen
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RosePink
import com.example.ui.theme.SlateDark
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberSoft
import com.example.util.ReceiptPrinter
import com.example.util.ThermalWidth

@Composable
fun ThermalReceiptDialog(
    transaction: TransactionRecord,
    settings: StoreSettings,
    isTestReceipt: Boolean = false,
    isPendingSync: Boolean = false,
    splitReceipts: List<TransactionRecord> = emptyList(),
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var selectedWidth by remember { mutableStateOf(ThermalWidth.MM_80) }
    var selectedReceiptIdx by remember(splitReceipts, transaction.id) { mutableIntStateOf(0) }
    val activeTx = splitReceipts.getOrNull(selectedReceiptIdx) ?: transaction

    val savePdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    ReceiptPrinter.writeReceiptPdfToStream(
                        context = context,
                        output = out,
                        transaction = activeTx,
                        settings = settings,
                        width = selectedWidth
                    )
                }
            }.onSuccess {
                Toast.makeText(context, "PDF struk berhasil disimpan.", Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(context, "Gagal menyimpan PDF: ${it.localizedMessage}", Toast.LENGTH_LONG).show()
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 460.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.background,
            tonalElevation = 8.dp
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isTestReceipt) "Uji Cetak Struk Thermal" else "Pratinjau Struk Thermal",
                        style = MaterialTheme.typography.titleLarge,
                        color = ForestGreen
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Tutup struk")
                    }
                }

                if (isPendingSync && !isTestReceipt) {
                    Surface(
                        color = WarningAmberSoft,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                            .testTag("receipt_pending_sync_badge")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CloudUpload,
                                contentDescription = "Menunggu sinkronisasi",
                                tint = WarningAmber,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Tersimpan offline • Menunggu sinkronisasi ke Firebase",
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateDark,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                if (splitReceipts.size > 1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(bottom = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        splitReceipts.forEachIndexed { idx, _ ->
                            FilterChip(
                                selected = selectedReceiptIdx == idx,
                                onClick = { selectedReceiptIdx = idx },
                                label = { Text("Struk ${idx + 1}/${splitReceipts.size}") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = RosePink,
                                    selectedLabelColor = SlateDark
                                ),
                                modifier = Modifier.testTag("split_receipt_tab_$idx")
                            )
                        }
                    }
                }

                // 58mm vs 80mm Paper Toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ThermalWidth.entries.forEach { w ->
                        FilterChip(
                            selected = selectedWidth == w,
                            onClick = { selectedWidth = w },
                            label = { Text("Kertas ${w.label}") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ForestGreen,
                                selectedLabelColor = PureWhite
                            ),
                            modifier = Modifier.testTag("thermal_width_${w.mm}")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Authentic Thermal Receipt Paper Preview
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    contentAlignment = Alignment.Center
                ) {
                    val previewWidth = if (selectedWidth == ThermalWidth.MM_58) 256.dp else 332.dp
                    val fontSize = if (selectedWidth == ThermalWidth.MM_58) 11.sp else 12.sp

                    Column(
                        modifier = Modifier
                            .width(previewWidth)
                            .background(PureWhite, RoundedCornerShape(8.dp))
                            .border(1.dp, BorderOutline, RoundedCornerShape(8.dp))
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        if (isTestReceipt) {
                            Text(
                                text = "*** UJI PRINTER THERMAL ***",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = fontSize,
                                color = Color.Black,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                        }
                        Image(
                            painter = painterResource(id = R.drawable.cigara_logo),
                            contentDescription = "Logo Struk Cigara",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(54.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = settings.storeName.uppercase(),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = if (selectedWidth == ThermalWidth.MM_58) 12.sp else 14.sp,
                            color = Color.Black,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = settings.storeAddress,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            color = Color.DarkGray,
                            textAlign = TextAlign.Center
                        )
                        if (settings.storePhone.isNotBlank()) {
                            Text(
                                text = "Telp: ${settings.storePhone}",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.sp,
                                color = Color.DarkGray
                            )
                        }

                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 8.dp),
                            color = Color.LightGray
                        )

                        ReceiptPairRow("No", activeTx.receiptNumber, fontSize)
                        ReceiptPairRow("Tgl", Formatters.receiptDateTime(activeTx.createdAt), fontSize)
                        ReceiptPairRow("Kasir", activeTx.cashierName, fontSize)
                        val orderInfo = if (activeTx.orderType == OrderType.DINE_IN.label && activeTx.tableNumber.isNotBlank()) {
                            "${activeTx.orderType} (${activeTx.tableNumber})"
                        } else activeTx.orderType
                        ReceiptPairRow("Tipe", orderInfo, fontSize)

                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 8.dp),
                            color = Color.LightGray
                        )

                        activeTx.items.forEach { item ->
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = item.name,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = fontSize,
                                    color = Color.Black
                                )
                                ReceiptPairRow(
                                    left = "  ${item.quantity} x ${Formatters.rupiah(item.unitPrice)}",
                                    right = Formatters.rupiah(item.quantity * item.unitPrice),
                                    fontSize = fontSize
                                )
                                if (item.note.isNotBlank()) {
                                    Text(
                                        text = "  *${item.note}",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.sp,
                                        color = Color.DarkGray
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                        }

                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 8.dp),
                            color = Color.LightGray
                        )

                        ReceiptPairRow("Subtotal", Formatters.rupiah(activeTx.subtotal), fontSize)
                        if (activeTx.discountAmount > 0L) {
                            val label = if (activeTx.discountLabel.isNotBlank()) "Diskon (${activeTx.discountLabel})" else "Diskon"
                            ReceiptPairRow(label, "-${Formatters.rupiah(activeTx.discountAmount)}", fontSize)
                        }
                        if (activeTx.taxAmount > 0L) {
                            ReceiptPairRow("Pajak PB1", Formatters.rupiah(activeTx.taxAmount), fontSize)
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        ReceiptPairRow(
                            "TOTAL BAYAR",
                            Formatters.rupiah(activeTx.totalAmount),
                            fontSize = fontSize,
                            bold = true
                        )
                        ReceiptPairRow("Metode", activeTx.paymentMethod, fontSize)
                        if (activeTx.cashReceived > 0L) {
                            ReceiptPairRow("Diterima", Formatters.rupiah(activeTx.cashReceived), fontSize)
                            ReceiptPairRow("Kembalian", Formatters.rupiah(activeTx.changeAmount), fontSize)
                        }

                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 8.dp),
                            color = Color.LightGray
                        )

                        Text(
                            text = settings.receiptFooter,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            color = Color.DarkGray,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            savePdfLauncher.launch("Struk_${activeTx.receiptNumber}_${selectedWidth.label}.pdf")
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("save_receipt_pdf_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Simpan PDF")
                    }

                    Button(
                        onClick = {
                            ReceiptPrinter.printThermalReceipt(
                                context = context,
                                transaction = activeTx,
                                settings = settings,
                                width = selectedWidth
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("print_receipt_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = RosePink,
                            contentColor = SlateDark
                        )
                    ) {
                        Icon(Icons.Rounded.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Cetak Struk", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun ReceiptPairRow(
    left: String,
    right: String,
    fontSize: androidx.compose.ui.unit.TextUnit,
    bold: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = left,
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            fontSize = fontSize,
            color = Color.Black
        )
        Text(
            text = right,
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            fontSize = fontSize,
            color = Color.Black
        )
    }
}
