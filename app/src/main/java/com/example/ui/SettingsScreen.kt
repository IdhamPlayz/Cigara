package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.CardMembership
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.model.Formatters
import com.example.model.StoreSettings
import com.example.ui.theme.BorderOutline
import com.example.ui.theme.DangerRed
import com.example.ui.theme.ForestGreen
import com.example.ui.theme.ForestGreenDark
import com.example.ui.theme.ForestGreenSoft
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RosePink
import com.example.ui.theme.SlateDark
import com.example.ui.theme.SlateMuted
import com.example.viewmodel.SubscriptionUiSummary

@Composable
fun SettingsScreen(
    settings: StoreSettings,
    subscriptionSummary: SubscriptionUiSummary,
    userEmail: String,
    isBusy: Boolean,
    onSaveSettings: (
        storeName: String,
        storeAddress: String,
        storePhone: String,
        cashierName: String,
        receiptFooter: String,
        taxEnabled: Boolean,
        taxPercent: Long
    ) -> Unit,
    onOpenRenewalSheet: () -> Unit,
    onOpenSuperAdmin: () -> Unit,
    onSignOut: () -> Unit
) {
    var storeName by remember(settings.storeName) { mutableStateOf(settings.storeName) }
    var storeAddress by remember(settings.storeAddress) { mutableStateOf(settings.storeAddress) }
    var storePhone by remember(settings.storePhone) { mutableStateOf(settings.storePhone) }
    var cashierName by remember(settings.cashierName) { mutableStateOf(settings.cashierName) }
    var receiptFooter by remember(settings.receiptFooter) { mutableStateOf(settings.receiptFooter) }
    var taxEnabled by remember(settings.taxEnabled) { mutableStateOf(settings.taxEnabled) }
    var taxPercentText by remember(settings.taxPercent) { mutableStateOf(settings.taxPercent.toString()) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("Pengaturan Toko & Pajak", style = MaterialTheme.typography.headlineSmall, color = ForestGreen)
        }

        // Subscription card
        item {
            val sub = subscriptionSummary.status
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = ForestGreenSoft)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.CardMembership, contentDescription = null, tint = ForestGreen)
                        Text("Status Langganan SaaS", style = MaterialTheme.typography.titleMedium, color = ForestGreenDark)
                    }
                    Text(
                        text = "${sub?.planName ?: "-"} • Sisa ${subscriptionSummary.remainingDays} hari",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = SlateDark
                    )
                    Text(
                        text = "Berakhir (Server): ${Formatters.dateTime(sub?.expiredAt)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateMuted
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onOpenRenewalSheet,
                            colors = ButtonDefaults.buttonColors(containerColor = RosePink, contentColor = SlateDark),
                            modifier = Modifier.testTag("open_renewal_button")
                        ) {
                            Text("Perpanjang Paket", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = onOpenSuperAdmin,
                            modifier = Modifier.testTag("settings_super_admin_button")
                        ) {
                            Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Super Admin")
                        }
                    }
                }
            }
        }

        // Store profile & Tax form
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                border = androidx.compose.foundation.BorderStroke(1.dp, BorderOutline)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Identitas Struk & Pajak PB1", style = MaterialTheme.typography.titleMedium, color = ForestGreen)
                    OutlinedTextField(
                        value = storeName,
                        onValueChange = { storeName = it },
                        label = { Text("Nama Toko") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = storeAddress,
                        onValueChange = { storeAddress = it },
                        label = { Text("Alamat Toko (Kop Struk)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = storePhone,
                        onValueChange = { storePhone = it },
                        label = { Text("No. Telepon Toko") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = cashierName,
                        onValueChange = { cashierName = it },
                        label = { Text("Nama Kasir Aktif") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = receiptFooter,
                        onValueChange = { receiptFooter = it },
                        label = { Text("Catatan Penutup Struk") },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Aktifkan Pajak / PB1", style = MaterialTheme.typography.titleSmall)
                            Text("Otomatis ditambahkan di keranjang kasir", style = MaterialTheme.typography.bodySmall, color = SlateMuted)
                        }
                        Switch(
                            checked = taxEnabled,
                            onCheckedChange = { taxEnabled = it },
                            modifier = Modifier.testTag("tax_enabled_switch")
                        )
                    }

                    if (taxEnabled) {
                        OutlinedTextField(
                            value = taxPercentText,
                            onValueChange = { taxPercentText = it.filter { c -> c.isDigit() } },
                            label = { Text("Persentase Pajak PB1 (%)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Button(
                        onClick = {
                            onSaveSettings(
                                storeName,
                                storeAddress,
                                storePhone,
                                cashierName,
                                receiptFooter,
                                taxEnabled,
                                taxPercentText.toLongOrNull() ?: 10L
                            )
                        },
                        enabled = !isBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = ForestGreen),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("save_settings_button")
                    ) {
                        Icon(Icons.Rounded.Save, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Simpan Pengaturan")
                    }
                }
            }
        }

        // Account & Sign Out
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = PureWhite,
                border = androidx.compose.foundation.BorderStroke(1.dp, BorderOutline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Akun Google Terhubung", style = MaterialTheme.typography.labelSmall, color = SlateMuted)
                        Text(userEmail.ifBlank { "Pemilik Toko" }, style = MaterialTheme.typography.titleSmall, color = SlateDark)
                    }
                    OutlinedButton(
                        onClick = onSignOut,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = DangerRed),
                        modifier = Modifier.testTag("sign_out_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Keluar")
                    }
                }
            }
        }
    }
}
