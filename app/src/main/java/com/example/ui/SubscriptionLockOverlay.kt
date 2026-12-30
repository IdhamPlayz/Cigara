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
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import java.net.URLEncoder

@Composable
fun SubscriptionLockOverlay(
    subscription: SubscriptionStatus,
    isDismissible: Boolean,
    isBusy: Boolean,
    isLocalPinMode: Boolean = false,
    onDismiss: () -> Unit,
    onRefreshClock: () -> Unit,
    onConfirmDirectPayment: (
        packageLabel: String,
        method: String,
        amount: Long,
        durationDays: Long,
        referenceNote: String
    ) -> Unit = { _, _, _, _, _ -> },
    onRedeemVoucher: (String) -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var selectedPkg by remember { mutableIntStateOf(1) } // 1 = 1 bulan, 3 = 3 bulan, 12 = 1 tahun
    var selectedMethod by remember { mutableStateOf("QRIS") } // "QRIS" | "Transfer Bank"
    var voucherCode by remember { mutableStateOf("") }
    var showZoomedQris by remember { mutableStateOf(false) }
    var showDirectConfirmDialog by remember { mutableStateOf(false) }
    var paymentRefNote by remember { mutableStateOf("") }

    val priceYearly = if (subscription.priceMonthly > 0L) subscription.priceMonthly * 10L else 1_500_000L
    val pkgDays = when (selectedPkg) {
        3 -> 90L
        12 -> 365L
        else -> 30L
    }
    val pkgLabel = when (selectedPkg) {
        3 -> "Paket 3 Bulan (+90 Hari)"
        12 -> "Paket 1 Tahun (+365 Hari)"
        else -> "Paket 1 Bulan (+30 Hari)"
    }
    val pkgAmount = when (selectedPkg) {
        3 -> subscription.priceQuarterly
        12 -> priceYearly
        else -> subscription.priceMonthly
    }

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

                // Package Selection (Bulanan, Triwulan, Tahunan)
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
                PackageOptionCard(
                    title = "1 Tahun",
                    subtitle = "365 Hari Aktif • Hemat 2 Bulan!",
                    price = Formatters.rupiah(priceYearly),
                    selected = selectedPkg == 12,
                    onClick = { selectedPkg = 12 },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pkg_1_year")
                )

                // Payment Method Selection (QRIS / Transfer Bank -> Aktivasi Langsung)
                Text("Pilih Metode Pembayaran (Aktivasi via Admin)", style = MaterialTheme.typography.titleSmall, color = ForestGreen)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { selectedMethod = "QRIS" },
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (selectedMethod == "QRIS") ForestGreenSoft else PureWhite,
                            contentColor = ForestGreen
                        ),
                        border = BorderStroke(
                            width = if (selectedMethod == "QRIS") 2.dp else 1.dp,
                            color = if (selectedMethod == "QRIS") ForestGreen else BorderOutline
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("method_qris_tab")
                    ) {
                        Icon(Icons.Rounded.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("QRIS", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = { selectedMethod = "Transfer Bank" },
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (selectedMethod == "Transfer Bank") ForestGreenSoft else PureWhite,
                            contentColor = ForestGreen
                        ),
                        border = BorderStroke(
                            width = if (selectedMethod == "Transfer Bank") 2.dp else 1.dp,
                            color = if (selectedMethod == "Transfer Bank") ForestGreen else BorderOutline
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("method_bank_tab")
                    ) {
                        Icon(Icons.Rounded.AccountBalance, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Transfer Bank", fontWeight = FontWeight.Bold)
                    }
                }

                if (selectedMethod == "QRIS") {
                    Surface(
                        color = SoftSurface,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Rounded.QrCode2, contentDescription = null, tint = ForestGreen)
                                    Text(
                                        text = "Bayar via QRIS Resmi",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = ForestGreen
                                    )
                                }
                                Surface(
                                    color = RosePinkSoft,
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = Formatters.rupiah(pkgAmount),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        color = SlateDark,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = PureWhite,
                                border = BorderStroke(1.dp, BorderOutline),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable { showZoomedQris = true }
                                    .testTag("qris_idham_card")
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Image(
                                        painter = painterResource(id = R.drawable.qris_idham_store),
                                        contentDescription = "QRIS IDHAM STORE - SOFTWARE",
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .widthIn(max = 260.dp)
                                            .aspectRatio(0.71f)
                                            .clip(RoundedCornerShape(12.dp))
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ZoomIn,
                                            contentDescription = null,
                                            tint = ForestGreen,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = "Ketuk gambar untuk memperbesar QRIS",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ForestGreen,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }

                            Text(
                                text = "Scan QRIS di atas dengan nominal ${Formatters.rupiah(pkgAmount)} ($pkgLabel), lalu tekan tombol konfirmasi di bawah agar paket langsung aktif.",
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateMuted,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                } else {
                    Surface(
                        color = SoftSurface,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Rounded.AccountBalance, contentDescription = null, tint = ForestGreen)
                                    Text(
                                        text = "Transfer Bank Resmi",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = ForestGreen
                                    )
                                }
                                Surface(
                                    color = RosePinkSoft,
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = Formatters.rupiah(pkgAmount),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        color = SlateDark,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            Surface(
                                color = PureWhite,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, BorderOutline),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Rekening Tujuan Transfer:", style = MaterialTheme.typography.labelSmall, color = SlateMuted)
                                        Text(
                                            text = subscription.adminBankInfo,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            color = SlateDark,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            clipboard.setText(AnnotatedString(subscription.adminBankInfo))
                                            Toast.makeText(context, "Info rekening disalin.", Toast.LENGTH_SHORT).show()
                                        }
                                    ) {
                                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Salin rekening", tint = ForestGreen)
                                    }
                                }
                            }

                            Text(
                                text = "Transfer sesuai nominal ${Formatters.rupiah(pkgAmount)} ($pkgLabel) ke rekening di atas, lalu tekan tombol konfirmasi di bawah agar paket langsung aktif.",
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateMuted
                            )
                        }
                    }
                }

                // Direct Instant Activation Button after QRIS / Bank Payment
                Button(
                    onClick = { showDirectConfirmDialog = true },
                    enabled = !isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("confirm_direct_payment_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ForestGreen,
                        contentColor = PureWhite
                    )
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Sudah Bayar via $selectedMethod • Aktifkan Langsung",
                        fontWeight = FontWeight.Bold
                    )
                }

                OutlinedButton(
                    onClick = {
                        val rawDigits = subscription.adminWhatsapp.filter { it.isDigit() }
                        val waNum = when {
                            rawDigits.isBlank() -> "6281282845709"
                            rawDigits.startsWith("0") -> "62" + rawDigits.drop(1)
                            else -> rawDigits
                        }
                        val msg = "Halo Admin Cigara POS, saya sudah bayar via $selectedMethod untuk $pkgLabel (${Formatters.rupiah(pkgAmount)})."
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
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, RosePink),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = RosePinkSoft,
                        contentColor = SlateDark
                    )
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Chat, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Kirim Bukti ke WhatsApp Admin (Opsional)", fontWeight = FontWeight.SemiBold)
                }

                HorizontalDivider(color = BorderOutline)

                // Voucher Code Alternative
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Atau Punya Kode Voucher Aktivasi?",
                        style = MaterialTheme.typography.titleSmall,
                        color = ForestGreen
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = voucherCode,
                            onValueChange = { voucherCode = it.uppercase() },
                            label = { Text("Masukkan Kode Aktivasi") },
                            placeholder = { Text("CGR-30D-XXXX-XXXX") },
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

                // Discreet account switch / sign-out / lock button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center
                ) {
                    TextButton(
                        onClick = onSignOut,
                        modifier = Modifier.testTag("lock_screen_sign_out_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.Logout,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = SlateMuted
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isLocalPinMode) "Kunci / Kembali ke Layar PIN" else "Keluar / Ganti Akun Google",
                            style = MaterialTheme.typography.labelMedium,
                            color = SlateMuted
                        )
                    }
                }
            }
        }
    }

    if (showZoomedQris) {
        AlertDialog(
            onDismissRequest = { showZoomedQris = false },
            title = {
                Text(
                    text = "QRIS IDHAM STORE - SOFTWARE",
                    style = MaterialTheme.typography.titleMedium,
                    color = ForestGreen,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "$pkgLabel • ${Formatters.rupiah(pkgAmount)}",
                        style = MaterialTheme.typography.titleSmall,
                        fontFamily = JetBrainsMonoFontFamily,
                        color = ForestGreenDark,
                        fontWeight = FontWeight.Bold
                    )
                    Image(
                        painter = painterResource(id = R.drawable.qris_idham_store),
                        contentDescription = "QRIS IDHAM STORE - SOFTWARE (Diperbesar)",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(0.71f)
                            .clip(RoundedCornerShape(14.dp))
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showZoomedQris = false }) {
                    Text("Tutup")
                }
            }
        )
    }

    if (showDirectConfirmDialog) {
        AlertDialog(
            onDismissRequest = { if (!isBusy) showDirectConfirmDialog = false },
            title = {
                Text(
                    text = "Konfirmasi Pembayaran $selectedMethod",
                    style = MaterialTheme.typography.titleMedium,
                    color = ForestGreen,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Pastikan Anda telah menyelesaikan pembayaran berikut agar paket langsung diaktifkan:",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateDark
                    )
                    Surface(
                        color = ForestGreenSoft,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(pkgLabel, style = MaterialTheme.typography.titleSmall, color = ForestGreenDark, fontWeight = FontWeight.Bold)
                            Text("Metode: $selectedMethod", style = MaterialTheme.typography.bodySmall, color = SlateDark)
                            Text(
                                text = "Total: ${Formatters.rupiah(pkgAmount)}",
                                style = MaterialTheme.typography.titleSmall,
                                fontFamily = JetBrainsMonoFontFamily,
                                color = ForestGreen,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    OutlinedTextField(
                        value = paymentRefNote,
                        onValueChange = { paymentRefNote = it.take(60) },
                        label = { Text("Nama Pengirim / No. Ref (Opsional)") },
                        placeholder = { Text("Contoh: BCA a.n. Budi / QRIS") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("direct_payment_ref_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDirectConfirmDialog = false
                        val ref = paymentRefNote.trim()
                        paymentRefNote = ""
                        onConfirmDirectPayment(
                            pkgLabel,
                            selectedMethod,
                            pkgAmount,
                            pkgDays,
                            ref
                        )
                    },
                    enabled = !isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = ForestGreen),
                    modifier = Modifier.testTag("confirm_activate_now_button")
                ) {
                    Text("Aktifkan Sekarang", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDirectConfirmDialog = false },
                    enabled = !isBusy
                ) {
                    Text("Batal")
                }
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
