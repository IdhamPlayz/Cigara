package com.example.model

import java.util.Calendar

enum class AdminMonitorRange(val label: String) {
    TODAY("Hari Ini"),
    LAST_7_DAYS("7 Hari"),
    THIS_MONTH("Bulan Ini")
}

data class PaymentBreakdownEntry(
    val methodLabel: String,
    val amount: Long,
    val count: Int,
    val shareFraction: Float
)

data class AdminBranchSnapshot(
    val isLoaded: Boolean = false,
    val range: AdminMonitorRange = AdminMonitorRange.TODAY,
    val revenue: Long = 0L,
    val totalHpp: Long = 0L,
    val expensesTotal: Long = 0L,
    val netProfit: Long = 0L,
    val transactionCount: Int = 0,
    val avgTicket: Long = 0L,
    val monthRevenue: Long = 0L,
    val totalMenuCount: Int = 0,
    val lowStockMenus: List<MenuItem> = emptyList(),
    val outOfStockMenus: List<MenuItem> = emptyList(),
    val topMenus: List<BestSellerEntry> = emptyList(),
    val paymentBreakdown: List<PaymentBreakdownEntry> = emptyList(),
    val recentTransactions: List<TransactionRecord> = emptyList(),
    val errorMessage: String? = null
)

object AdminBranchAggregator {
    fun buildSnapshot(
        menus: List<MenuItem>,
        transactions: List<TransactionRecord>,
        expenses: List<ExpenseRecord>,
        range: AdminMonitorRange,
        nowMs: Long = System.currentTimeMillis()
    ): AdminBranchSnapshot {
        val rangeStartMs = computeStartMillis(range, nowMs)
        val monthStartMs = computeStartMillis(AdminMonitorRange.THIS_MONTH, nowMs)

        val scopedTx = transactions.filter { tx ->
            val ts = tx.createdAt?.toDate()?.time ?: 0L
            ts >= rangeStartMs
        }
        val scopedExpenses = expenses.filter { exp ->
            val ts = exp.createdAt?.toDate()?.time ?: 0L
            ts >= rangeStartMs
        }
        val monthRevenue = transactions
            .filter { (it.createdAt?.toDate()?.time ?: 0L) >= monthStartMs }
            .sumOf { it.totalAmount }

        val revenue = scopedTx.sumOf { it.totalAmount }
        val hpp = scopedTx.sumOf { it.totalCost }
        val expTotal = scopedExpenses.sumOf { it.amount }
        val netProfit = revenue - hpp - expTotal
        val txCount = scopedTx.size
        val avgTicket = if (txCount > 0) revenue / txCount else 0L

        val itemMap = mutableMapOf<String, Pair<Long, Long>>()
        scopedTx.forEach { tx ->
            tx.items.forEach { line ->
                val cur = itemMap[line.name] ?: (0L to 0L)
                itemMap[line.name] = (cur.first + line.quantity) to (cur.second + line.quantity * line.unitPrice)
            }
        }
        val topMenus = itemMap.entries
            .map { BestSellerEntry(it.key, it.value.first, it.value.second) }
            .sortedByDescending { it.quantitySold }
            .take(3)

        val payOrder = listOf(
            PaymentMethod.TUNAI.label,
            PaymentMethod.QRIS.label,
            PaymentMethod.TRANSFER.label
        )
        val paymentBreakdown = payOrder.map { method ->
            val matching = scopedTx.filter { it.paymentMethod.equals(method, ignoreCase = true) }
            val amt = matching.sumOf { it.totalAmount }
            val fraction = if (revenue > 0L) (amt.toFloat() / revenue.toFloat()).coerceIn(0f, 1f) else 0f
            PaymentBreakdownEntry(
                methodLabel = method,
                amount = amt,
                count = matching.size,
                shareFraction = fraction
            )
        }

        val outOfStock = menus.filter { it.isOutOfStock() }.sortedBy { it.name }
        val lowStock = menus.filter { it.isLowStock() }.sortedBy { it.stock }

        return AdminBranchSnapshot(
            isLoaded = true,
            range = range,
            revenue = revenue,
            totalHpp = hpp,
            expensesTotal = expTotal,
            netProfit = netProfit,
            transactionCount = txCount,
            avgTicket = avgTicket,
            monthRevenue = monthRevenue,
            totalMenuCount = menus.size,
            lowStockMenus = lowStock,
            outOfStockMenus = outOfStock,
            topMenus = topMenus,
            paymentBreakdown = paymentBreakdown,
            recentTransactions = transactions
                .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                .take(5)
        )
    }

    private fun computeStartMillis(range: AdminMonitorRange, nowMs: Long): Long {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
        when (range) {
            AdminMonitorRange.TODAY -> {
                cal.set(Calendar.HOUR_OF_DAY, 0)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
            }
            AdminMonitorRange.LAST_7_DAYS -> {
                cal.add(Calendar.DAY_OF_YEAR, -6)
                cal.set(Calendar.HOUR_OF_DAY, 0)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
            }
            AdminMonitorRange.THIS_MONTH -> {
                cal.set(Calendar.DAY_OF_MONTH, 1)
                cal.set(Calendar.HOUR_OF_DAY, 0)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
            }
        }
        return cal.timeInMillis
    }
}
