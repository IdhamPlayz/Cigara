package com.example.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Coffee
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.material3.minimumInteractiveComponentSize
import coil.compose.AsyncImage
import com.example.model.Formatters
import com.example.model.LOW_STOCK_THRESHOLD
import com.example.model.MenuCategory
import com.example.model.MenuItem
import com.example.model.UiState
import com.example.model.isLowStock
import com.example.model.isOutOfStock
import com.example.ui.theme.BorderOutline
import com.example.ui.theme.DangerRed
import com.example.ui.theme.DangerRedSoft
import com.example.ui.theme.ForestGreen
import com.example.ui.theme.ForestGreenSoft
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RosePink
import com.example.ui.theme.SlateDark
import com.example.ui.theme.SlateMuted

@Composable
fun MenuManagementScreen(
    menusState: UiState<List<MenuItem>>,
    isBusy: Boolean,
    onSaveMenu: (
        existingId: String?,
        name: String,
        category: String,
        costPrice: Long,
        sellingPrice: Long,
        stock: Long,
        imageUri: String,
        available: Boolean,
        onDone: () -> Unit
    ) -> Unit,
    onDeleteMenu: (String) -> Unit
) {
    var editingMenu by remember { mutableStateOf<MenuItem?>(null) }
    var showFormDialog by remember { mutableStateOf(false) }
    var deleteCandidate by remember { mutableStateOf<MenuItem?>(null) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingMenu = null
                    showFormDialog = true
                },
                containerColor = RosePink,
                contentColor = SlateDark,
                modifier = Modifier.testTag("add_menu_fab")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Tambah Menu")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Text(
                text = "Manajemen Menu & Stok (HPP)",
                style = MaterialTheme.typography.headlineSmall,
                color = ForestGreen
            )
            Text(
                text = "Kelola harga modal (HPP), harga jual, foto, dan ketersediaan stok harian.",
                style = MaterialTheme.typography.bodySmall,
                color = SlateMuted
            )

            Spacer(modifier = Modifier.height(12.dp))

            when (menusState) {
                is UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = ForestGreen)
                }
                is UiState.Error -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(menusState.message, color = DangerRed)
                }
                is UiState.Success -> {
                    val lowStockCount = remember(menusState.data) {
                        menusState.data.count { it.isLowStock() }
                    }
                    val outOfStockCount = remember(menusState.data) {
                        menusState.data.count { it.isOutOfStock() }
                    }
                    if (lowStockCount > 0 || outOfStockCount > 0) {
                        Surface(
                            color = DangerRedSoft,
                            shape = RoundedCornerShape(14.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, DangerRed.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp)
                                .testTag("menu_low_stock_summary_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WarningAmber,
                                    contentDescription = "Peringatan stok menipis",
                                    tint = DangerRed,
                                    modifier = Modifier.size(20.dp)
                                )
                                val alertParts = buildList {
                                    if (lowStockCount > 0) add("$lowStockCount menu stok menipis (≤ $LOW_STOCK_THRESHOLD)")
                                    if (outOfStockCount > 0) add("$outOfStockCount habis/nonaktif")
                                }.joinToString(" • ")
                                Text(
                                    text = "Perhatian Stok: $alertParts",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = DangerRed,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 84.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(menusState.data, key = { it.id }) { menu ->
                            val margin = menu.sellingPrice - menu.costPrice
                            val outOfStock = menu.isOutOfStock()
                            val lowStock = menu.isLowStock()
                            val hasStockWarning = outOfStock || lowStock

                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = PureWhite),
                                border = androidx.compose.foundation.BorderStroke(
                                    width = if (hasStockWarning) 1.5.dp else 1.dp,
                                    color = if (hasStockWarning) DangerRed.copy(alpha = 0.55f) else BorderOutline
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(64.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (hasStockWarning) DangerRedSoft else ForestGreenSoft),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (menu.imageUri.isNotBlank()) {
                                            AsyncImage(
                                                model = menu.imageUri,
                                                contentDescription = menu.name,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        } else {
                                            Icon(
                                                Icons.Rounded.Coffee,
                                                contentDescription = null,
                                                tint = if (hasStockWarning) DangerRed else ForestGreen
                                            )
                                        }
                                    }

                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = menu.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = SlateDark
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = "${menu.category} • Stok: ${menu.stock}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (hasStockWarning) DangerRed else SlateMuted,
                                                fontWeight = if (hasStockWarning) FontWeight.Bold else FontWeight.Normal
                                            )
                                            if (hasStockWarning) {
                                                Surface(
                                                    color = DangerRedSoft,
                                                    shape = RoundedCornerShape(8.dp),
                                                    border = androidx.compose.foundation.BorderStroke(
                                                        1.dp,
                                                        DangerRed.copy(alpha = 0.45f)
                                                    ),
                                                    modifier = Modifier.testTag("menu_low_stock_badge_${menu.id}")
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.WarningAmber,
                                                            contentDescription = "Peringatan stok",
                                                            tint = DangerRed,
                                                            modifier = Modifier.size(12.dp)
                                                        )
                                                        Text(
                                                            text = when {
                                                                !menu.available -> "Nonaktif"
                                                                menu.stock <= 0L -> "Habis"
                                                                else -> "Stok Menipis"
                                                            },
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = DangerRed,
                                                            fontWeight = FontWeight.Bold
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            Text(
                                                text = "Jual: ${Formatters.rupiah(menu.sellingPrice)}",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontFamily = JetBrainsMonoFontFamily,
                                                color = ForestGreen,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "HPP: ${Formatters.rupiah(menu.costPrice)} (+${Formatters.rupiah(margin)})",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontFamily = JetBrainsMonoFontFamily,
                                                color = SlateMuted
                                            )
                                        }
                                    }

                                    Row {
                                        IconButton(
                                            onClick = {
                                                editingMenu = menu
                                                showFormDialog = true
                                            },
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("edit_menu_${menu.id}")
                                        ) {
                                            Icon(Icons.Rounded.Edit, contentDescription = "Edit menu", tint = ForestGreen)
                                        }
                                        IconButton(
                                            onClick = { deleteCandidate = menu },
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("delete_menu_${menu.id}")
                                        ) {
                                            Icon(Icons.Rounded.Delete, contentDescription = "Hapus menu", tint = DangerRed)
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

    if (showFormDialog) {
        MenuEditorDialog(
            initial = editingMenu,
            isBusy = isBusy,
            onDismiss = { showFormDialog = false },
            onSubmit = { name, category, cost, sell, stock, imgUri, available ->
                onSaveMenu(
                    editingMenu?.id,
                    name,
                    category,
                    cost,
                    sell,
                    stock,
                    imgUri,
                    available
                ) {
                    showFormDialog = false
                }
            }
        )
    }

    deleteCandidate?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            title = { Text("Hapus Menu?") },
            text = { Text("Menu '${target.name}' akan dihapus permanen dari katalog kasir.") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteMenu(target.id)
                        deleteCandidate = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DangerRed)
                ) {
                    Text("Hapus")
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteCandidate = null }) { Text("Batal") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MenuEditorDialog(
    initial: MenuItem?,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (String, String, Long, Long, Long, String, Boolean) -> Unit
) {
    val context = LocalContext.current
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var category by remember { mutableStateOf(initial?.category ?: MenuCategory.KOPI.label) }
    var costText by remember { mutableStateOf(initial?.costPrice?.toString() ?: "") }
    var sellingText by remember { mutableStateOf(initial?.sellingPrice?.toString() ?: "") }
    var stockText by remember { mutableStateOf(initial?.stock?.toString() ?: "20") }
    var imageUri by remember { mutableStateOf(initial?.imageUri ?: "") }
    var available by remember { mutableStateOf(initial?.available ?: true) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            imageUri = uri.toString()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (initial == null) "Tambah Menu Baru" else "Edit Menu",
                color = ForestGreen
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nama Menu") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Kategori", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MenuCategory.selectableCategories.take(2).forEach { cat ->
                        FilterChip(
                            selected = category == cat.label,
                            onClick = { category = cat.label },
                            label = { Text(cat.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ForestGreen,
                                selectedLabelColor = PureWhite
                            ),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MenuCategory.selectableCategories.drop(2).forEach { cat ->
                        FilterChip(
                            selected = category == cat.label,
                            onClick = { category = cat.label },
                            label = { Text(cat.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ForestGreen,
                                selectedLabelColor = PureWhite
                            ),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = costText,
                        onValueChange = { costText = it.filter { c -> c.isDigit() } },
                        label = { Text("Harga Modal (HPP)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = sellingText,
                        onValueChange = { sellingText = it.filter { c -> c.isDigit() } },
                        label = { Text("Harga Jual") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = stockText,
                    onValueChange = { stockText = it.filter { c -> c.isDigit() } },
                    label = { Text("Stok Tersedia") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    OutlinedButton(
                        onClick = {
                            photoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    ) {
                        Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (imageUri.isBlank()) "Pilih Foto Menu" else "Ganti Foto")
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Aktif", style = MaterialTheme.typography.bodySmall)
                        Spacer(modifier = Modifier.width(6.dp))
                        Switch(checked = available, onCheckedChange = { available = it })
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSubmit(
                        name,
                        category,
                        costText.toLongOrNull() ?: 0L,
                        sellingText.toLongOrNull() ?: 0L,
                        stockText.toLongOrNull() ?: 0L,
                        imageUri,
                        available
                    )
                },
                enabled = name.isNotBlank() && sellingText.isNotBlank() && !isBusy,
                colors = ButtonDefaults.buttonColors(containerColor = ForestGreen)
            ) {
                Text("Simpan Menu")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}
