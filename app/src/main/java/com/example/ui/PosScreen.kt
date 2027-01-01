package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BakeryDining
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.CallSplit
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Coffee
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.OpenBill
import com.example.model.CartItem
import com.example.model.DailySalesVolumePoint
import com.example.model.DiscountMode
import com.example.model.Formatters
import com.example.model.MenuCategory
import com.example.model.MenuItem
import com.example.model.OrderType
import com.example.model.PaymentMethod
import com.example.model.SplitPaymentShare
import com.example.model.StoreSettings
import com.example.model.UiState
import com.example.model.isLowStock
import com.example.model.isOutOfStock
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
import com.example.viewmodel.CartTotals

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PosScreen(
    menusState: UiState<List<MenuItem>>,
    last7DaysStats: List<DailySalesVolumePoint> = emptyList(),
    selectedCategory: MenuCategory,
    searchQuery: String,
    cartItems: List<CartItem>,
    orderType: OrderType,
    tableNumber: String,
    discountMode: DiscountMode,
    discountInput: String,
    cartTotals: CartTotals,
    settings: StoreSettings,
    isBusy: Boolean,
    onCategorySelect: (MenuCategory) -> Unit,
    onSearchChange: (String) -> Unit,
    onAddToCart: (MenuItem) -> Unit,
    onUpdateQty: (String, Int) -> Unit,
    onUpdateNote: (String, String) -> Unit,
    onOrderTypeChange: (OrderType) -> Unit,
    onTableNumberChange: (String) -> Unit,
    onDiscountModeChange: (DiscountMode) -> Unit,
    onDiscountInputChange: (String) -> Unit,
    onClearCart: () -> Unit,
    onCheckout: (PaymentMethod, Long) -> Unit,
    onSplitByItem: (Map<String, Int>, PaymentMethod, Long) -> Unit = { _, _, _ -> },
    onSplitEqual: (List<SplitPaymentShare>) -> Unit = {},
    openBills: List<OpenBill> = emptyList(),
    onSaveOpenBill: (String) -> Unit = {},
    onResumeOpenBill: (OpenBill) -> Unit = {},
    onDeleteOpenBill: (String) -> Unit = {}
) {
    var noteEditingItem by remember { mutableStateOf<CartItem?>(null) }
    var showPaymentDialog by remember { mutableStateOf(false) }
    var showSplitBillDialog by remember { mutableStateOf(false) }
    var showMobileCartSheet by remember { mutableStateOf(false) }
    var showSaveOpenBillDialog by remember { mutableStateOf(false) }
    var showOpenBillsSheet by remember { mutableStateOf(false) }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isSplitLayout = maxWidth >= 720.dp

        if (isSplitLayout) {
            Row(modifier = Modifier.fillMaxSize()) {
                MenuCatalogPane(
                    modifier = Modifier
                        .weight(1.35f)
                        .fillMaxHeight(),
                    menusState = menusState,
                    last7DaysStats = last7DaysStats,
                    selectedCategory = selectedCategory,
                    searchQuery = searchQuery,
                    cartItems = cartItems,
                    onCategorySelect = onCategorySelect,
                    onSearchChange = onSearchChange,
                    onAddToCart = onAddToCart,
                    openBillCount = openBills.size,
                    onOpenBillsClick = { showOpenBillsSheet = true }
                )

                Surface(
                    modifier = Modifier
                        .weight(0.9f)
                        .fillMaxHeight(),
                    color = PureWhite,
                    tonalElevation = 2.dp,
                    shadowElevation = 4.dp
                ) {
                    OrderCartPanel(
                        cartItems = cartItems,
                        orderType = orderType,
                        tableNumber = tableNumber,
                        discountMode = discountMode,
                        discountInput = discountInput,
                        cartTotals = cartTotals,
                        settings = settings,
                        isBusy = isBusy,
                        onUpdateQty = onUpdateQty,
                        onEditNote = { noteEditingItem = it },
                        onOrderTypeChange = onOrderTypeChange,
                        onTableNumberChange = onTableNumberChange,
                        onDiscountModeChange = onDiscountModeChange,
                        onDiscountInputChange = onDiscountInputChange,
                        onClearCart = onClearCart,
                        onSaveOpenBill = { showSaveOpenBillDialog = true },
                        onOpenSplitBill = { showSplitBillDialog = true },
                        onProceedPayment = { showPaymentDialog = true }
                    )
                }
            }
        } else {
            Box(modifier = Modifier.fillMaxSize()) {
                MenuCatalogPane(
                    modifier = Modifier.fillMaxSize(),
                    menusState = menusState,
                    last7DaysStats = last7DaysStats,
                    selectedCategory = selectedCategory,
                    searchQuery = searchQuery,
                    cartItems = cartItems,
                    onCategorySelect = onCategorySelect,
                    onSearchChange = onSearchChange,
                    onAddToCart = onAddToCart,
                    openBillCount = openBills.size,
                    onOpenBillsClick = { showOpenBillsSheet = true },
                    bottomExtraPadding = if (cartTotals.itemCount > 0) 88.dp else 12.dp
                )

                AnimatedVisibility(
                    visible = cartTotals.itemCount > 0,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Surface(
                        onClick = { showMobileCartSheet = true },
                        shape = RoundedCornerShape(20.dp),
                        color = ForestGreen,
                        shadowElevation = 8.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("mobile_cart_summary_bar")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(RosePink),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "${cartTotals.itemCount}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = SlateDark,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Column {
                                    Text(
                                        text = "Keranjang Pesanan",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = PureWhite
                                    )
                                    Text(
                                        text = if (orderType == OrderType.DINE_IN) "${orderType.label} • $tableNumber" else orderType.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = RosePinkSoft
                                    )
                                }
                            }

                            Text(
                                text = Formatters.rupiah(cartTotals.totalAmount),
                                style = MaterialTheme.typography.titleMedium,
                                fontFamily = JetBrainsMonoFontFamily,
                                color = PureWhite,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }

    if (showMobileCartSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showMobileCartSheet = false },
            sheetState = sheetState,
            containerColor = PureWhite
        ) {
            Box(modifier = Modifier.heightIn(max = 640.dp)) {
                OrderCartPanel(
                    cartItems = cartItems,
                    orderType = orderType,
                    tableNumber = tableNumber,
                    discountMode = discountMode,
                    discountInput = discountInput,
                    cartTotals = cartTotals,
                    settings = settings,
                    isBusy = isBusy,
                    onUpdateQty = onUpdateQty,
                    onEditNote = { noteEditingItem = it },
                    onOrderTypeChange = onOrderTypeChange,
                    onTableNumberChange = onTableNumberChange,
                    onDiscountModeChange = onDiscountModeChange,
                    onDiscountInputChange = onDiscountInputChange,
                    onClearCart = {
                        onClearCart()
                        showMobileCartSheet = false
                    },
                    onSaveOpenBill = {
                        showMobileCartSheet = false
                        showSaveOpenBillDialog = true
                    },
                    onOpenSplitBill = {
                        showMobileCartSheet = false
                        showSplitBillDialog = true
                    },
                    onProceedPayment = {
                        showMobileCartSheet = false
                        showPaymentDialog = true
                    }
                )
            }
        }
    }

    noteEditingItem?.let { item ->
        var noteDraft by remember(item.menu.id) { mutableStateOf(item.note) }
        val quickNotes = listOf("Less sugar", "Extra ice", "No ice", "Hot / Hangat", "Less spicy", "Pisah sambal")
        AlertDialog(
            onDismissRequest = { noteEditingItem = null },
            title = { Text("Catatan: ${item.menu.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = noteDraft,
                        onValueChange = { noteDraft = it },
                        label = { Text("Catatan khusus item") },
                        placeholder = { Text("Misal: less sugar, extra ice") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        quickNotes.forEach { preset ->
                            FilterChip(
                                selected = noteDraft.contains(preset, ignoreCase = true),
                                onClick = {
                                    noteDraft = if (noteDraft.isBlank()) preset else "$noteDraft, $preset"
                                },
                                label = { Text(preset, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateNote(item.menu.id, noteDraft.trim())
                        noteEditingItem = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ForestGreen)
                ) {
                    Text("Simpan")
                }
            },
            dismissButton = {
                TextButton(onClick = { noteEditingItem = null }) {
                    Text("Batal")
                }
            }
        )
    }

    if (showPaymentDialog) {
        CheckoutPaymentDialog(
            totalAmount = cartTotals.totalAmount,
            settings = settings,
            isBusy = isBusy,
            onDismiss = { showPaymentDialog = false },
            onConfirmPay = { method, cash ->
                showPaymentDialog = false
                onCheckout(method, cash)
            }
        )
    }

    if (showSplitBillDialog && cartItems.isNotEmpty()) {
        SplitBillDialog(
            cartItems = cartItems,
            cartTotals = cartTotals,
            settings = settings,
            isBusy = isBusy,
            onDismiss = { showSplitBillDialog = false },
            onConfirmSplitByItem = { selectedMap, method, cash ->
                showSplitBillDialog = false
                onSplitByItem(selectedMap, method, cash)
            },
            onConfirmSplitEqual = { shares ->
                showSplitBillDialog = false
                onSplitEqual(shares)
            }
        )
    }

    if (showSaveOpenBillDialog && cartItems.isNotEmpty()) {
        val suggested = if (orderType == OrderType.DINE_IN && tableNumber.isNotBlank()) tableNumber else orderType.label
        SaveOpenBillDialog(
            defaultLabel = suggested,
            itemCount = cartTotals.itemCount,
            estimatedSubtotal = cartTotals.subtotal,
            onDismiss = { showSaveOpenBillDialog = false },
            onConfirmSave = { label ->
                showSaveOpenBillDialog = false
                onSaveOpenBill(label)
            }
        )
    }

    if (showOpenBillsSheet) {
        OpenBillsBottomSheet(
            bills = openBills,
            onDismiss = { showOpenBillsSheet = false },
            onResumeBill = { bill ->
                showOpenBillsSheet = false
                onResumeOpenBill(bill)
            },
            onDeleteBill = onDeleteOpenBill
        )
    }
}

@Composable
private fun MenuCatalogPane(
    modifier: Modifier = Modifier,
    menusState: UiState<List<MenuItem>>,
    last7DaysStats: List<DailySalesVolumePoint>,
    selectedCategory: MenuCategory,
    searchQuery: String,
    cartItems: List<CartItem>,
    onCategorySelect: (MenuCategory) -> Unit,
    onSearchChange: (String) -> Unit,
    onAddToCart: (MenuItem) -> Unit,
    openBillCount: Int = 0,
    onOpenBillsClick: () -> Unit = {},
    bottomExtraPadding: androidx.compose.ui.unit.Dp = 12.dp
) {
    Column(
        modifier = modifier
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text("Cari kopi, makanan, camilan...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotBlank()) {
                        IconButton(onClick = { onSearchChange("") }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Hapus pencarian")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("pos_search_input")
            )

            Surface(
                onClick = onOpenBillsClick,
                shape = RoundedCornerShape(16.dp),
                color = if (openBillCount > 0) ForestGreen else PureWhite,
                border = androidx.compose.foundation.BorderStroke(1.2.dp, ForestGreen),
                modifier = Modifier
                    .height(56.dp)
                    .testTag("open_bills_toolbar_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Bookmarks,
                        contentDescription = "Open Bill",
                        tint = if (openBillCount > 0) PureWhite else ForestGreen,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (openBillCount > 0) "Bill ($openBillCount)" else "Bill",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (openBillCount > 0) PureWhite else ForestGreen,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MenuCategory.entries.forEach { category ->
                val selected = selectedCategory == category
                FilterChip(
                    selected = selected,
                    onClick = { onCategorySelect(category) },
                    label = { Text(category.label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ForestGreen,
                        selectedLabelColor = PureWhite
                    ),
                    modifier = Modifier.testTag("cat_chip_${category.name}")
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        when (menusState) {
            is UiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = ForestGreen)
                }
            }
            is UiState.Error -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(menusState.message, color = DangerRed)
                }
            }
            is UiState.Success -> {
                val filtered = remember(menusState.data, selectedCategory, searchQuery) {
                    menusState.data.filter { item ->
                        val catOk = selectedCategory == MenuCategory.ALL ||
                            item.category.equals(selectedCategory.label, ignoreCase = true)
                        val queryOk = searchQuery.isBlank() ||
                            item.name.contains(searchQuery, ignoreCase = true)
                        catOk && queryOk
                    }
                }
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 158.dp),
                    contentPadding = PaddingValues(bottom = bottomExtraPadding),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    item(
                        key = "pos_daily_stats_header",
                        span = { GridItemSpan(maxLineSpan) }
                    ) {
                        PosDailyStatsCard(points = last7DaysStats)
                    }

                    if (filtered.isEmpty()) {
                        item(
                            key = "pos_empty_menu_state",
                            span = { GridItemSpan(maxLineSpan) }
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 40.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(
                                        Icons.Rounded.LocalCafe,
                                        contentDescription = null,
                                        tint = SlateMuted,
                                        modifier = Modifier.size(44.dp)
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text("Menu tidak ditemukan", color = SlateMuted)
                                }
                            }
                        }
                    } else {
                        items(filtered, key = { it.id }) { menu ->
                            val qtyInCart = cartItems.firstOrNull { it.menu.id == menu.id }?.quantity ?: 0
                            MenuCatalogCard(
                                menu = menu,
                                qtyInCart = qtyInCart,
                                onClick = { onAddToCart(menu) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MenuCatalogCard(
    menu: MenuItem,
    qtyInCart: Int,
    onClick: () -> Unit
) {
    val outOfStock = menu.isOutOfStock()
    val lowStock = menu.isLowStock()

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !outOfStock, onClick = onClick)
            .testTag("menu_card_${menu.id}"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (outOfStock) SoftSurface else PureWhite
        ),
        border = when {
            qtyInCart > 0 -> androidx.compose.foundation.BorderStroke(2.dp, RosePink)
            outOfStock || lowStock -> androidx.compose.foundation.BorderStroke(1.2.dp, DangerRed.copy(alpha = 0.55f))
            else -> androidx.compose.foundation.BorderStroke(1.dp, BorderOutline)
        },
        elevation = CardDefaults.cardElevation(defaultElevation = if (outOfStock) 0.dp else 2.dp)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(104.dp)
                    .background(
                        Brush.linearGradient(
                            colors = listOf(ForestGreenSoft, RosePinkSoft)
                        )
                    ),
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
                    val icon = when (MenuCategory.fromLabel(menu.category)) {
                        MenuCategory.KOPI -> Icons.Rounded.Coffee
                        MenuCategory.NON_KOPI -> Icons.Rounded.LocalCafe
                        MenuCategory.MAKANAN_BERAT -> Icons.Rounded.Restaurant
                        else -> Icons.Rounded.BakeryDining
                    }
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = ForestGreen,
                        modifier = Modifier.size(40.dp)
                    )
                }

                // Stock Badge
                Surface(
                    color = when {
                        outOfStock || lowStock -> DangerRedSoft
                        else -> ForestGreenSoft
                    },
                    border = if (outOfStock || lowStock) {
                        androidx.compose.foundation.BorderStroke(1.dp, DangerRed.copy(alpha = 0.45f))
                    } else null,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .testTag("pos_stock_badge_${menu.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (outOfStock || lowStock) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = if (outOfStock) "Stok habis" else "Stok menipis",
                                tint = DangerRed,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                        Text(
                            text = when {
                                outOfStock -> "Habis"
                                lowStock -> "Menipis (${menu.stock})"
                                else -> "Stok ${menu.stock}"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (outOfStock || lowStock) DangerRed else ForestGreenDark,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                if (qtyInCart > 0) {
                    Badge(
                        containerColor = RosePink,
                        contentColor = SlateDark,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                    ) {
                        Text(
                            text = "${qtyInCart}x",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = menu.category.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = SlateMuted
                )
                Text(
                    text = menu.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = SlateDark,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = Formatters.rupiah(menu.sellingPrice),
                    style = MaterialTheme.typography.titleMedium,
                    fontFamily = JetBrainsMonoFontFamily,
                    color = ForestGreen,
                    fontWeight = FontWeight.Bold
                )
                if (lowStock || outOfStock) {
                    Text(
                        text = if (outOfStock) "Stok habis — perlu restok" else "Stok menipis! Sisa ${menu.stock}",
                        style = MaterialTheme.typography.labelSmall,
                        color = DangerRed,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("pos_stock_warning_text_${menu.id}")
                    )
                }
            }
        }
    }
}

@Composable
private fun OrderCartPanel(
    cartItems: List<CartItem>,
    orderType: OrderType,
    tableNumber: String,
    discountMode: DiscountMode,
    discountInput: String,
    cartTotals: CartTotals,
    settings: StoreSettings,
    isBusy: Boolean,
    onUpdateQty: (String, Int) -> Unit,
    onEditNote: (CartItem) -> Unit,
    onOrderTypeChange: (OrderType) -> Unit,
    onTableNumberChange: (String) -> Unit,
    onDiscountModeChange: (DiscountMode) -> Unit,
    onDiscountInputChange: (String) -> Unit,
    onClearCart: () -> Unit,
    onSaveOpenBill: () -> Unit = {},
    onOpenSplitBill: () -> Unit,
    onProceedPayment: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.ShoppingCart, contentDescription = null, tint = ForestGreen)
                Text(
                    text = "Pesanan Aktif",
                    style = MaterialTheme.typography.titleLarge,
                    color = ForestGreen
                )
            }
            if (cartItems.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = onSaveOpenBill,
                        modifier = Modifier.testTag("save_open_bill_button")
                    ) {
                        Icon(Icons.Rounded.BookmarkAdd, contentDescription = "Tahan pesanan", tint = ForestGreen, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Tahan", color = ForestGreen, fontWeight = FontWeight.Bold)
                    }
                    IconButton(
                        onClick = onClearCart,
                        modifier = Modifier.testTag("clear_cart_button")
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Kosongkan keranjang", tint = DangerRed, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }

        // Dine-In vs Takeaway + Table Number
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OrderType.entries.forEach { type ->
                FilterChip(
                    selected = orderType == type,
                    onClick = { onOrderTypeChange(type) },
                    leadingIcon = {
                        Icon(
                            imageVector = if (type == OrderType.DINE_IN) Icons.Rounded.Storefront else Icons.Rounded.ShoppingBag,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text(type.label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ForestGreen,
                        selectedLabelColor = PureWhite,
                        selectedLeadingIconColor = PureWhite
                    )
                )
            }

            if (orderType == OrderType.DINE_IN) {
                OutlinedTextField(
                    value = tableNumber,
                    onValueChange = onTableNumberChange,
                    label = { Text("No. Meja") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = BorderOutline)

        if (cartItems.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Rounded.ShoppingCart,
                        contentDescription = null,
                        tint = BorderOutline,
                        modifier = Modifier.size(56.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Belum ada item di keranjang", color = SlateMuted)
                    Text("Ketuk menu untuk menambahkan", style = MaterialTheme.typography.bodySmall, color = SlateMuted)
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(cartItems, key = { it.menu.id }) { item ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = SoftSurface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.menu.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = SlateDark
                                    )
                                    Text(
                                        text = Formatters.rupiah(item.menu.sellingPrice),
                                        style = MaterialTheme.typography.bodySmall,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        color = ForestGreen
                                    )
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = { onUpdateQty(item.menu.id, -1) }
                                    ) {
                                        Icon(Icons.Rounded.Remove, contentDescription = "Kurangi", modifier = Modifier.size(20.dp))
                                    }
                                    Text(
                                        text = "${item.quantity}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 4.dp)
                                    )
                                    IconButton(
                                        onClick = { onUpdateQty(item.menu.id, 1) }
                                    ) {
                                        Icon(Icons.Rounded.Add, contentDescription = "Tambah", modifier = Modifier.size(20.dp))
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onEditNote(item) }
                                    .padding(top = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Rounded.EditNote,
                                        contentDescription = "Catatan item",
                                        tint = ForestGreen,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = if (item.note.isBlank()) "+ Tambah catatan (less sugar, dll)" else item.note,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (item.note.isBlank()) SlateMuted else ForestGreenDark
                                    )
                                }
                                Text(
                                    text = Formatters.rupiah(item.menu.sellingPrice * item.quantity),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    color = SlateDark
                                )
                            }
                        }
                    }
                }
            }
        }

        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = BorderOutline)

        // Discount Input Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = discountMode == DiscountMode.PERCENT,
                onClick = { onDiscountModeChange(DiscountMode.PERCENT) },
                label = { Text("%") }
            )
            FilterChip(
                selected = discountMode == DiscountMode.NOMINAL,
                onClick = { onDiscountModeChange(DiscountMode.NOMINAL) },
                label = { Text("Rp") }
            )
            OutlinedTextField(
                value = discountInput,
                onValueChange = onDiscountInputChange,
                label = { Text(if (discountMode == DiscountMode.PERCENT) "Diskon (%)" else "Diskon (Rp)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        SummaryRow("Subtotal", Formatters.rupiah(cartTotals.subtotal))
        if (cartTotals.discountAmount > 0L) {
            SummaryRow("Diskon (${cartTotals.discountLabel})", "-${Formatters.rupiah(cartTotals.discountAmount)}", RosePink)
        }
        if (settings.taxEnabled) {
            SummaryRow("Pajak PB1 (${settings.taxPercent}%)", Formatters.rupiah(cartTotals.taxAmount))
        }
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Total Akhir", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                text = Formatters.rupiah(cartTotals.totalAmount),
                style = MaterialTheme.typography.headlineSmall,
                fontFamily = JetBrainsMonoFontFamily,
                color = ForestGreen,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onOpenSplitBill,
                enabled = cartItems.isNotEmpty() && !isBusy,
                modifier = Modifier
                    .weight(0.85f)
                    .height(52.dp)
                    .testTag("split_bill_button"),
                shape = RoundedCornerShape(16.dp),
                border = androidx.compose.foundation.BorderStroke(1.4.dp, ForestGreen),
                contentPadding = PaddingValues(horizontal = 10.dp)
            ) {
                Icon(
                    Icons.Rounded.CallSplit,
                    contentDescription = "Split Bill",
                    tint = ForestGreen,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Split Bill",
                    style = MaterialTheme.typography.titleSmall,
                    color = ForestGreen,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }

            Button(
                onClick = onProceedPayment,
                enabled = cartItems.isNotEmpty() && !isBusy,
                modifier = Modifier
                    .weight(1.15f)
                    .height(52.dp)
                    .testTag("checkout_pay_button"),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = RosePink,
                    contentColor = SlateDark
                )
            ) {
                Icon(Icons.Rounded.Payments, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Bayar",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun SummaryRow(label: String, value: String, valueColor: Color = SlateDark) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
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

@Composable
private fun CheckoutPaymentDialog(
    totalAmount: Long,
    settings: StoreSettings,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onConfirmPay: (PaymentMethod, Long) -> Unit
) {
    var selectedMethod by remember { mutableStateOf(PaymentMethod.TUNAI) }
    var cashInput by remember(totalAmount) { mutableStateOf(totalAmount.toString()) }
    var showQrisZoom by remember { mutableStateOf(false) }
    val qrisBitmap = rememberDecodedQrisBitmap(settings.qrisImageBase64)
    val cashValue = cashInput.filter { it.isDigit() }.toLongOrNull() ?: 0L
    val changeValue = (cashValue - totalAmount).coerceAtLeast(0L)
    val isCashSufficient = selectedMethod != PaymentMethod.TUNAI || cashValue >= totalAmount

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("Pembayaran Kasir", style = MaterialTheme.typography.titleLarge, color = ForestGreen)
                Text(
                    text = "Total: ${Formatters.rupiah(totalAmount)}",
                    style = MaterialTheme.typography.headlineSmall,
                    fontFamily = JetBrainsMonoFontFamily,
                    color = SlateDark
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Metode Pembayaran", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PaymentMethod.entries.forEach { method ->
                        FilterChip(
                            selected = selectedMethod == method,
                            onClick = { selectedMethod = method },
                            label = { Text(method.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ForestGreen,
                                selectedLabelColor = PureWhite
                            ),
                            modifier = Modifier.testTag("pay_method_${method.name}")
                        )
                    }
                }

                if (selectedMethod == PaymentMethod.TUNAI) {
                    OutlinedTextField(
                        value = cashInput,
                        onValueChange = { cashInput = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Tunai Diterima (Rp)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("cash_received_input")
                    )

                    val smartQuickAmounts = remember(totalAmount) {
                        val roundUp10 = ((totalAmount + 9_999L) / 10_000L) * 10_000L
                        val roundUp50 = ((totalAmount + 49_999L) / 50_000L) * 50_000L
                        val roundUp100 = ((totalAmount + 99_999L) / 100_000L) * 100_000L
                        listOf(roundUp10, 50_000L, roundUp50, 100_000L, roundUp100)
                            .filter { it > totalAmount }
                            .distinct()
                            .sorted()
                            .take(3)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { cashInput = totalAmount.toString() },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text("Uang Pas", style = MaterialTheme.typography.labelSmall)
                        }
                        smartQuickAmounts.forEach { amount ->
                            OutlinedButton(
                                onClick = { cashInput = amount.toString() },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Text("${amount / 1_000L}rb", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }

                    Surface(
                        color = if (isCashSufficient) ForestGreenSoft else DangerRedSoft,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isCashSufficient) "Kembalian" else "Tunai Kurang",
                                style = MaterialTheme.typography.titleSmall,
                                color = if (isCashSufficient) ForestGreenDark else DangerRed
                            )
                            Text(
                                text = if (isCashSufficient) Formatters.rupiah(changeValue) else Formatters.rupiah(totalAmount - cashValue),
                                style = MaterialTheme.typography.titleMedium,
                                fontFamily = JetBrainsMonoFontFamily,
                                color = if (isCashSufficient) ForestGreenDark else DangerRed,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                } else if (selectedMethod == PaymentMethod.QRIS) {
                    StoreQrisPreviewCard(
                        qrisBitmap = qrisBitmap,
                        storeName = settings.storeName,
                        emptyMessage = "QRIS toko belum diupload. Tambahkan di menu Pengaturan > QRIS Pembayaran Toko.",
                        maxImageHeight = 200.dp,
                        onZoomClick = if (qrisBitmap != null) {
                            { showQrisZoom = true }
                        } else null,
                        modifier = Modifier.testTag("checkout_qris_preview_card")
                    )
                    Text(
                        text = if (qrisBitmap != null) {
                            "Minta pelanggan scan QRIS di atas, lalu tekan Konfirmasi & Cetak setelah pembayaran masuk."
                        } else {
                            "Tunjukkan QRIS toko kepada pelanggan lalu tekan Konfirmasi & Cetak setelah notifikasi masuk."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateDark
                    )
                } else {
                    Surface(
                        color = SoftSurface,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = ForestGreen, modifier = Modifier.size(28.dp))
                            Text(
                                text = "Pastikan pembayaran EDC Debit / Transfer Bank telah berhasil sebelum mencetak struk.",
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateDark
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmPay(selectedMethod, cashValue) },
                enabled = isCashSufficient && !isBusy,
                colors = ButtonDefaults.buttonColors(
                    containerColor = RosePink,
                    contentColor = SlateDark
                ),
                modifier = Modifier.testTag("confirm_payment_button")
            ) {
                Text("Konfirmasi & Cetak", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )

    if (showQrisZoom && qrisBitmap != null) {
        StoreQrisZoomDialog(
            qrisBitmap = qrisBitmap,
            storeName = settings.storeName,
            totalAmount = totalAmount,
            onDismiss = { showQrisZoom = false }
        )
    }
}
