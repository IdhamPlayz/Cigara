package com.example.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.CigaraRepository
import com.example.model.Formatters
import com.example.model.SubscriptionStatus
import com.example.ui.theme.BorderOutline
import com.example.ui.theme.DangerRed
import com.example.ui.theme.DangerRedSoft
import com.example.ui.theme.ForestGreen
import com.example.ui.theme.ForestGreenDark
import com.example.ui.theme.ForestGreenLogo
import com.example.ui.theme.ForestGreenSoft
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RosePink
import com.example.ui.theme.RosePinkSoft
import com.example.ui.theme.SlateDark
import com.example.ui.theme.SlateMuted
import com.example.ui.theme.SoftSurface
import com.example.util.QrisMatrixBox
import java.net.URLEncoder

@Composable
fun SubscriptionLockOverlay(
    subscription: SubscriptionStatus,
    isDismissible: Boolean,
    isBusy: Boolean,
    activeInvoice: CigaraRepository.GatewayInvoiceResult?,
    onDismiss: () -> Unit,
    onRefreshClock: () -> Unit,
    onStartGatewayPayment: (packageLabel: String, amount: Long, durationDays: Long, channel: String) -> Unit,
    onDismissGatewayInvoice: () -> Unit,
    onTriggerWebhook: (CigaraRepository.GatewayInvoiceResult) -> Unit,
    onRedeemVoucher: (String) -> Unit,
    onOpenSuperAdmin: () -> Unit
) {
    val context = LocalContext.current
    var selectedPkg by remember { mutableIntStateOf(1) } // 1 = 1 bulan, 3 = 3 bulan
    var selectedChannel by remember { mutableStateOf("QRIS") }
    var voucherCode by remember { mutableStateOf("") }

    val pkgLabel = if (selectedPkg == 3) "Paket 3 Bulan (+90 Hari)" else "Paket 1 Bulan (+30 Hari)"
    val pkgAmount = if (selectedPkg == 3) subscription.priceQuarterly else subscription.priceMonthly
    val pkgDays = if (selectedPkg == 3) 90L else 30L

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(ForestGreenLogo.copy(alpha = 0.97f), ForestGreenDark)
                )
            )
            .safeDrawingPadding()
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp),
            shape = RoundedCornerShape(26.dp),
            colors = CardDefaults.cardColors(containerColor = PureWhite),
            elevation = CardDefaults.cardElevation(defaultElevation = 14.dp)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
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
                        Column {
                            Text(
                                text = "CIGARA POS",
                                style = MaterialTheme.typography.titleLarge,
                                color = ForestGreen
                            )
                            Text(
                                text = "Kontrol Lisensi & Tagihan",
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateMuted
                            )
                        }
                    }

                    Row {
                        IconButton(onClick = onRefreshClock) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Cek status server", tint = ForestGreen)
                        }
                        if (isDismissible) {
                            IconButton(onClick = onDismiss) {
                                Icon(Icons.Rounded.Close, contentDescription = "Tutup")
                            }
                        }
                    }
                }

                // Lock Message Banner
                Surface(
                    color = if (isDismissible) ForestGreenSoft else DangerRedSoft,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = if (isDismissible) ForestGreen else DangerRed,
                            modifier = Modifier.size(28.dp)
                        )
                        Column {
                            Text(
                                text = when {
                                    isDismissible -> "Perpanjang Langganan Kasir"
                                    subscription.locked -> "Akses Kasir Ditangguhkan (Suspended)"
                                    else -> "Masa aktif langganan aplikasi kasir Cigara Coffee and Eatery telah berakhir."
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = if (isDismissible) ForestGreenDark else DangerRed,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Jatuh tempo server: ${Formatters.dateTime(subscription.expiredAt)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateDark
                            )
                        }
                    }
                }

                // Package Selection
                Text("Pilih Paket Perpanjangan", style = MaterialTheme.typography.titleSmall, color = ForestGreen)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PackageOptionCard(
                        title = "1 Bulan",
                        subtitle = "30 Hari Aktif",
                        price = Formatters.rupiah(subscription.priceMonthly),
                        selected = selectedPkg == 1,
                        onClick = { selectedPkg = 1 },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pkg_1_month")
                    )
                    PackageOptionCard(
                        title = "3 Bulan",
                        subtitle = "90 Hari • Hemat!",
                        price = Formatters.rupiah(subscription.priceQuarterly),
                        selected = selectedPkg == 3,
                        onClick = { selectedPkg = 3 },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pkg_3_months")
                    )
                }

                // Method 1: Automated Payment Gateway
                Surface(
                    color = SoftSurface,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "1. Pembayaran Otomatis (Midtrans / Xendit)",
                            style = MaterialTheme.typography.titleSmall,
                            color = ForestGreen
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("QRIS", "Virtual Account").forEach { ch ->
                                FilterChip(
                                    selected = selectedChannel == ch,
                                    onClick = { selectedChannel = ch },
                                    label = { Text(ch) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = ForestGreen,
                                        selectedLabelColor = PureWhite
                                    )
                                )
                            }
                        }
                        Button(
                            onClick = {
                                onStartGatewayPayment(pkgLabel, pkgAmount, pkgDays, selectedChannel)
                            },
                            enabled = !isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("pay_gateway_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = RosePink,
                                contentColor = SlateDark
                            )
                        ) {
                            Icon(Icons.Rounded.QrCode2, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Bayar Otomatis ($selectedChannel)",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                HorizontalDivider(color = BorderOutline)

                // Method 2: Manual Transfer, WhatsApp & Voucher Code
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "2. Aktivasi Manual / Kode Voucher",
                        style = MaterialTheme.typography.titleSmall,
                        color = ForestGreen
                    )
                    Surface(
                        color = RosePinkSoft,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("Rekening Transfer Admin:", style = MaterialTheme.typography.labelSmall, color = SlateMuted)
                            Text(
                                text = subscription.adminBankInfo,
                                style = MaterialTheme.typography.titleSmall,
                                fontFamily = JetBrainsMonoFontFamily,
                                color = SlateDark,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            val waNum = subscription.adminWhatsapp.filter { it.isDigit() }
                            val msg = "Halo Admin Cigara POS, saya ingin konfirmasi pembayaran perpanjangan $pkgLabel (${Formatters.rupiah(pkgAmount)}). Mohon kirimkan kode aktivasi."
                            val url = "https://wa.me/$waNum?text=${URLEncoder.encode(msg, "UTF-8")}"
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                            }.onFailure {
                                Toast.makeText(context, "Tidak dapat membuka WhatsApp.", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("whatsapp_confirm_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Chat, contentDescription = null, tint = ForestGreen)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Konfirmasi Pembayaran via WhatsApp", color = ForestGreen, fontWeight = FontWeight.SemiBold)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = voucherCode,
                            onValueChange = { voucherCode = it.uppercase() },
                            label = { Text("Masukkan Kode Aktivasi") },
                            placeholder = { Text("CGR-2026-PRO") },
                            leadingIcon = { Icon(Icons.Rounded.Key, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("voucher_code_input")
                        )
                        Button(
                            onClick = {
                                onRedeemVoucher(voucherCode)
                                voucherCode = ""
                            },
                            enabled = voucherCode.isNotBlank() && !isBusy,
                            modifier = Modifier
                                .height(54.dp)
                                .testTag("redeem_voucher_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ForestGreen)
                        ) {
                            Text("Aktifkan")
                        }
                    }
                }

                // Discreet Developer Super Admin button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center
                ) {
                    TextButton(
                        onClick = onOpenSuperAdmin,
                        modifier = Modifier.testTag("lock_screen_super_admin_button")
                    ) {
                        Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(16.dp), tint = SlateMuted)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Panel Super Admin (/super-admin)", style = MaterialTheme.typography.labelMedium, color = SlateMuted)
                    }
                }
            }
        }
    }

    // Payment Gateway Popup (QRIS / Virtual Account + Webhook Verification)
    activeInvoice?.let { invoice ->
        val clipboard = LocalClipboardManager.current
        AlertDialog(
            onDismissRequest = onDismissGatewayInvoice,
            title = {
                Text(
                    text = "Pembayaran ${invoice.channelLabel}",
                    color = ForestGreen
                )
            },
            text = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = Formatters.rupiah(invoice.amount),
                        style = MaterialTheme.typography.headlineSmall,
                        fontFamily = JetBrainsMonoFontFamily,
                        color = ForestGreen,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Order ID: ${invoice.orderId}",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = JetBrainsMonoFontFamily,
                        color = SlateMuted
                    )

                    if (invoice.channelLabel == "QRIS") {
                        QrisMatrixBox(payload = invoice.qrisOrVaContent, size = 180.dp)
                        Text(
                            text = "Scan QRIS menggunakan aplikasi e-Wallet atau Mobile Banking Anda.",
                            style = MaterialTheme.typography.bodySmall,
                            textAlign = TextAlign.Center,
                            color = SlateMuted
                        )
                    } else {
                        Surface(
                            color = ForestGreenSoft,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text("Nomor Virtual Account", style = MaterialTheme.typography.labelSmall, color = SlateMuted)
                                    Text(
                                        text = invoice.qrisOrVaContent,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        color = ForestGreenDark,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                IconButton(onClick = {
                                    clipboard.setText(AnnotatedString(invoice.qrisOrVaContent))
                                    Toast.makeText(context, "Nomor VA disalin.", Toast.LENGTH_SHORT).show()
                                }) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Salin VA")
                                }
                            }
                        }
                    }

                    Surface(
                        color = RosePinkSoft,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (invoice.isLiveMidtrans) {
                                "Terhubung ke Midtrans Sandbox. Setelah transfer, konfirmasi webhook."
                            } else {
                                "Mode Sandbox Gateway: Tekan tombol di bawah untuk memicu verifikasi /api/payment-webhook (status: settlement/paid)."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateDark,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { onTriggerWebhook(invoice) },
                    enabled = !isBusy,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RosePink,
                        contentColor = SlateDark
                    ),
                    modifier = Modifier.testTag("simulate_webhook_paid_button")
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Verifikasi Lunas (Webhook)", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissGatewayInvoice) { Text("Tutup") }
            }
        )
    }
}

@Composable
private fun PackageOptionCard(
    title: String,
    subtitle: String,
    price: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) RosePink else BorderOutline,
                shape = RoundedCornerShape(16.dp)
            )
            .clickable(onClick = onClick),
        color = if (selected) RosePinkSoft else PureWhite,
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = ForestGreen, fontWeight = FontWeight.Bold)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = SlateMuted)
            Text(
                text = price,
                style = MaterialTheme.typography.titleSmall,
                fontFamily = JetBrainsMonoFontFamily,
                color = SlateDark,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
