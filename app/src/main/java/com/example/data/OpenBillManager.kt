package com.example.data

import android.content.Context
import com.example.model.CartItem
import com.example.model.DiscountMode
import com.example.model.MenuItem
import com.example.model.OrderType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class OpenBillLine(
    val menuId: String,
    val menuName: String,
    val category: String,
    val costPrice: Long,
    val sellingPrice: Long,
    val stockSnapshot: Long,
    val imageUri: String,
    val quantity: Int,
    val note: String
)

data class OpenBill(
    val id: String,
    val label: String,
    val orderType: OrderType,
    val tableNumber: String,
    val discountMode: DiscountMode,
    val discountInput: String,
    val createdAtMs: Long,
    val items: List<OpenBillLine>
) {
    val itemCount: Int get() = items.sumOf { it.quantity }
    val estimatedSubtotal: Long get() = items.sumOf { it.sellingPrice * it.quantity }
}

class OpenBillManager(context: Context, private val storeScopeId: String) {
    private val appContext = context.applicationContext
    private val file: File
        get() {
            val safeId = storeScopeId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
            return File(appContext.filesDir, "cigara_open_bills_$safeId.json")
        }

    private val _bills = MutableStateFlow<List<OpenBill>>(loadFromDisk())
    val billsFlow: Flow<List<OpenBill>> = _bills.asStateFlow()

    suspend fun saveBill(
        label: String,
        orderType: OrderType,
        tableNumber: String,
        discountMode: DiscountMode,
        discountInput: String,
        cartItems: List<CartItem>
    ): OpenBill = withContext(Dispatchers.IO) {
        val cleanLabel = label.trim().ifBlank {
            when {
                orderType == OrderType.DINE_IN && tableNumber.isNotBlank() -> "Meja $tableNumber"
                orderType == OrderType.DINE_IN -> "Dine-In"
                else -> "Takeaway"
            }
        }
        val bill = OpenBill(
            id = "bill_${UUID.randomUUID().toString().take(8)}",
            label = cleanLabel,
            orderType = orderType,
            tableNumber = tableNumber.trim(),
            discountMode = discountMode,
            discountInput = discountInput.trim(),
            createdAtMs = System.currentTimeMillis(),
            items = cartItems.map { item ->
                OpenBillLine(
                    menuId = item.menu.id,
                    menuName = item.menu.name,
                    category = item.menu.category,
                    costPrice = item.menu.costPrice,
                    sellingPrice = item.menu.sellingPrice,
                    stockSnapshot = item.menu.stock,
                    imageUri = item.menu.imageUri,
                    quantity = item.quantity,
                    note = item.note
                )
            }
        )
        val updated = listOf(bill) + _bills.value
        persistToDisk(updated)
        _bills.value = updated
        bill
    }

    suspend fun deleteBill(billId: String) = withContext(Dispatchers.IO) {
        val updated = _bills.value.filterNot { it.id == billId }
        persistToDisk(updated)
        _bills.value = updated
    }

    fun toCartItems(bill: OpenBill, latestMenus: List<MenuItem>): List<CartItem> {
        val menuMap = latestMenus.associateBy { it.id }
        return bill.items.map { line ->
            val menu = menuMap[line.menuId] ?: MenuItem(
                id = line.menuId,
                userId = storeScopeId,
                name = line.menuName,
                category = line.category,
                costPrice = line.costPrice,
                sellingPrice = line.sellingPrice,
                stock = line.stockSnapshot.coerceAtLeast(line.quantity.toLong()),
                imageUri = line.imageUri,
                available = true
            )
            val safeQty = if (menu.stock > 0L) line.quantity.coerceAtMost(menu.stock.toInt()) else line.quantity
            CartItem(
                menu = menu,
                quantity = safeQty.coerceAtLeast(1),
                note = line.note
            )
        }
    }

    private fun loadFromDisk(): List<OpenBill> {
        return runCatching {
            val target = file
            if (!target.exists()) return emptyList()
            val array = JSONArray(target.readText())
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val itemsArr = obj.optJSONArray("items") ?: JSONArray()
                    val lines = buildList {
                        for (j in 0 until itemsArr.length()) {
                            val itemObj = itemsArr.getJSONObject(j)
                            add(
                                OpenBillLine(
                                    menuId = itemObj.optString("menuId"),
                                    menuName = itemObj.optString("menuName"),
                                    category = itemObj.optString("category", "Kopi"),
                                    costPrice = itemObj.optLong("costPrice", 0L),
                                    sellingPrice = itemObj.optLong("sellingPrice", 0L),
                                    stockSnapshot = itemObj.optLong("stockSnapshot", 10L),
                                    imageUri = itemObj.optString("imageUri"),
                                    quantity = itemObj.optInt("quantity", 1).coerceAtLeast(1),
                                    note = itemObj.optString("note")
                                )
                            )
                        }
                    }
                    if (lines.isNotEmpty()) {
                        val orderTypeRaw = obj.optString("orderType", OrderType.DINE_IN.name)
                        val discountRaw = obj.optString("discountMode", DiscountMode.PERCENT.name)
                        add(
                            OpenBill(
                                id = obj.optString("id", "bill_$i"),
                                label = obj.optString("label", "Open Bill"),
                                orderType = runCatching { OrderType.valueOf(orderTypeRaw) }.getOrDefault(OrderType.DINE_IN),
                                tableNumber = obj.optString("tableNumber"),
                                discountMode = runCatching { DiscountMode.valueOf(discountRaw) }.getOrDefault(DiscountMode.PERCENT),
                                discountInput = obj.optString("discountInput"),
                                createdAtMs = obj.optLong("createdAtMs", System.currentTimeMillis()),
                                items = lines
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun persistToDisk(bills: List<OpenBill>) {
        runCatching {
            val array = JSONArray()
            bills.forEach { bill ->
                val obj = JSONObject().apply {
                    put("id", bill.id)
                    put("label", bill.label)
                    put("orderType", bill.orderType.name)
                    put("tableNumber", bill.tableNumber)
                    put("discountMode", bill.discountMode.name)
                    put("discountInput", bill.discountInput)
                    put("createdAtMs", bill.createdAtMs)
                    val itemsArr = JSONArray()
                    bill.items.forEach { line ->
                        itemsArr.put(
                            JSONObject().apply {
                                put("menuId", line.menuId)
                                put("menuName", line.menuName)
                                put("category", line.category)
                                put("costPrice", line.costPrice)
                                put("sellingPrice", line.sellingPrice)
                                put("stockSnapshot", line.stockSnapshot)
                                put("imageUri", line.imageUri)
                                put("quantity", line.quantity)
                                put("note", line.note)
                            }
                        )
                    }
                    put("items", itemsArr)
                }
                array.put(obj)
            }
            file.writeText(array.toString())
        }
    }
}
