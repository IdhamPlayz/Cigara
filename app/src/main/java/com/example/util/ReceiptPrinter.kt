package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import com.example.R
import com.example.model.ExpenseRecord
import com.example.model.FinancialSummary
import com.example.model.Formatters
import com.example.model.OrderType
import com.example.model.StoreSettings
import com.example.model.TransactionRecord
import java.io.FileOutputStream
import java.io.OutputStream

enum class ThermalWidth(val mm: Int, val label: String, val pointsWidth: Int) {
    MM_58(58, "58mm", 164), // 58mm ≈ 164 PostScript points
    MM_80(80, "80mm", 226)  // 80mm ≈ 226 PostScript points
}

object ReceiptPrinter {

    fun printThermalReceipt(
        context: Context,
        transaction: TransactionRecord,
        settings: StoreSettings,
        width: ThermalWidth
    ) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val jobName = "Struk_${transaction.receiptNumber}_${width.label}"
        val adapter = ThermalPrintDocumentAdapter(context, transaction, settings, width)
        val mediaSize = PrintAttributes.MediaSize(
            "THERMAL_${width.label}",
            "Thermal ${width.label}",
            (width.mm * 1000 / 25.4).toInt(),
            8000 // Roll height up to ~200mm
        )
        val attributes = PrintAttributes.Builder()
            .setMediaSize(mediaSize)
            .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
            .build()
        printManager.print(jobName, adapter, attributes)
    }

    fun writeReceiptPdfToStream(
        context: Context,
        output: OutputStream,
        transaction: TransactionRecord,
        settings: StoreSettings,
        width: ThermalWidth
    ) {
        val pdf = createThermalPdfDocument(context, transaction, settings, width)
        try {
            pdf.writeTo(output)
        } finally {
            pdf.close()
        }
    }

    fun createThermalPdfDocument(
        context: Context,
        transaction: TransactionRecord,
        settings: StoreSettings,
        width: ThermalWidth
    ): PdfDocument {
        val pageWidth = width.pointsWidth
        val extraLines = settings.storeAddress.lines().size + settings.receiptFooter.lines().size
        val estimatedHeight = 280 + (transaction.items.size * 36) + (extraLines * 14) + 120
        val pdf = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, estimatedHeight, 1).create()
        val page = pdf.startPage(pageInfo)
        drawReceiptCanvas(context, page.canvas, pageWidth, transaction, settings, width)
        pdf.finishPage(page)
        return pdf
    }

    private fun drawReceiptCanvas(
        context: Context,
        canvas: Canvas,
        pageWidth: Int,
        tx: TransactionRecord,
        settings: StoreSettings,
        width: ThermalWidth
    ) {
        canvas.drawColor(Color.WHITE)
        val margin = if (width == ThermalWidth.MM_58) 8f else 10f
        val contentWidth = pageWidth - margin * 2f
        val isNarrow = width == ThermalWidth.MM_58

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = if (isNarrow) 9.5f else 11.5f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = if (isNarrow) 7.0f else 8.2f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
            textAlign = Paint.Align.LEFT
        }
        val boldPaint = Paint(bodyPaint).apply {
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val rightPaint = Paint(bodyPaint).apply {
            textAlign = Paint.Align.RIGHT
        }
        val rightBoldPaint = Paint(boldPaint).apply {
            textAlign = Paint.Align.RIGHT
        }
        val centerSmallPaint = Paint(bodyPaint).apply {
            textSize = if (isNarrow) 6.5f else 7.5f
            textAlign = Paint.Align.CENTER
        }
        val dashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.DKGRAY
            strokeWidth = 0.7f
        }

        var y = 14f

        // Logo header
        val logoBitmap = runCatching {
            BitmapFactory.decodeResource(context.resources, R.drawable.cigara_logo)
        }.getOrNull()
        if (logoBitmap != null) {
            val logoSize = if (isNarrow) 34 else 42
            val scaled = Bitmap.createScaledBitmap(logoBitmap, logoSize, logoSize, true)
            canvas.drawBitmap(scaled, (pageWidth - logoSize) / 2f, y, null)
            y += logoSize + 8f
        }

        val cx = pageWidth / 2f
        canvas.drawText(settings.storeName.uppercase(), cx, y, titlePaint)
        y += 10f
        wrapText(settings.storeAddress, centerSmallPaint, contentWidth).forEach { line ->
            canvas.drawText(line, cx, y, centerSmallPaint)
            y += 9f
        }
        if (settings.storePhone.isNotBlank()) {
            canvas.drawText("Telp: ${settings.storePhone}", cx, y, centerSmallPaint)
            y += 9f
        }

        y += 3f
        canvas.drawLine(margin, y, pageWidth - margin, y, dashPaint)
        y += 10f

        fun drawPair(left: String, right: String, isBold: Boolean = false) {
            canvas.drawText(left, margin, y, if (isBold) boldPaint else bodyPaint)
            canvas.drawText(right, pageWidth - margin, y, if (isBold) rightBoldPaint else rightPaint)
            y += 10f
        }

        drawPair("No", tx.receiptNumber)
        drawPair("Tgl", Formatters.receiptDateTime(tx.createdAt))
        drawPair("Kasir", tx.cashierName)
        val tipeStr = if (tx.orderType == OrderType.DINE_IN.label && tx.tableNumber.isNotBlank()) {
            "${tx.orderType} (${tx.tableNumber})"
        } else {
            tx.orderType
        }
        drawPair("Tipe", tipeStr)

        y += 2f
        canvas.drawLine(margin, y, pageWidth - margin, y, dashPaint)
        y += 10f

        tx.items.forEach { item ->
            wrapText(item.name, boldPaint, contentWidth).forEach { nameLine ->
                canvas.drawText(nameLine, margin, y, boldPaint)
                y += 9f
            }
            val qtyPrice = "${item.quantity} x ${Formatters.rupiah(item.unitPrice)}"
            val lineTotal = Formatters.rupiah(item.quantity * item.unitPrice)
            drawPair("  $qtyPrice", lineTotal)
            if (item.note.isNotBlank()) {
                canvas.drawText("  *${item.note}", margin, y, bodyPaint)
                y += 9f
            }
        }

        y += 2f
        canvas.drawLine(margin, y, pageWidth - margin, y, dashPaint)
        y += 10f

        drawPair("Subtotal", Formatters.rupiah(tx.subtotal))
        if (tx.discountAmount > 0L) {
            val discLabel = if (tx.discountLabel.isNotBlank()) "Diskon (${tx.discountLabel})" else "Diskon"
            drawPair(discLabel, "-${Formatters.rupiah(tx.discountAmount)}")
        }
        if (tx.taxAmount > 0L) {
            drawPair("Pajak PB1", Formatters.rupiah(tx.taxAmount))
        }
        y += 2f
        drawPair("TOTAL BAYAR", Formatters.rupiah(tx.totalAmount), isBold = true)
        drawPair("Metode", tx.paymentMethod)
        if (tx.cashReceived > 0L) {
            drawPair("Diterima", Formatters.rupiah(tx.cashReceived))
            drawPair("Kembalian", Formatters.rupiah(tx.changeAmount))
        }

        y += 4f
        canvas.drawLine(margin, y, pageWidth - margin, y, dashPaint)
        y += 11f

        wrapText(settings.receiptFooter, centerSmallPaint, contentWidth).forEach { line ->
            canvas.drawText(line, cx, y, centerSmallPaint)
            y += 9f
        }
    }

    private fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> {
        if (text.isBlank()) return emptyList()
        val lines = mutableListOf<String>()
        for (paragraph in text.lines()) {
            val trimmedPara = paragraph.trim()
            if (trimmedPara.isEmpty()) continue
            val words = trimmedPara.split(Regex("\\s+"))
            var current = ""
            for (w in words) {
                val candidate = if (current.isEmpty()) w else "$current $w"
                if (paint.measureText(candidate) <= maxWidth) {
                    current = candidate
                } else {
                    if (current.isNotEmpty()) lines.add(current)
                    current = w
                }
            }
            if (current.isNotEmpty()) lines.add(current)
        }
        return lines
    }

    private class ThermalPrintDocumentAdapter(
        private val context: Context,
        private val tx: TransactionRecord,
        private val settings: StoreSettings,
        private val width: ThermalWidth
    ) : PrintDocumentAdapter() {
        private var pdfDocument: PdfDocument? = null

        override fun onLayout(
            oldAttributes: PrintAttributes?,
            newAttributes: PrintAttributes,
            cancellationSignal: CancellationSignal?,
            callback: LayoutResultCallback,
            extras: Bundle?
        ) {
            if (cancellationSignal?.isCanceled == true) {
                callback.onLayoutCancelled()
                return
            }
            pdfDocument = createThermalPdfDocument(context, tx, settings, width)
            val info = PrintDocumentInfo.Builder("Struk_${tx.receiptNumber}.pdf")
                .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                .setPageCount(1)
                .build()
            callback.onLayoutFinished(info, true)
        }

        override fun onWrite(
            pages: Array<out PageRange>?,
            destination: ParcelFileDescriptor,
            cancellationSignal: CancellationSignal?,
            callback: WriteResultCallback
        ) {
            if (cancellationSignal?.isCanceled == true) {
                callback.onWriteCancelled()
                pdfDocument?.close()
                pdfDocument = null
                return
            }
            try {
                FileOutputStream(destination.fileDescriptor).use { out ->
                    pdfDocument?.writeTo(out)
                }
                callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
            } catch (e: Exception) {
                callback.onWriteFailed(e.localizedMessage)
            } finally {
                pdfDocument?.close()
                pdfDocument = null
            }
        }
    }

    fun buildFinancialCsvReport(
        periodLabel: String,
        summary: FinancialSummary,
        transactions: List<TransactionRecord>,
        expenses: List<ExpenseRecord>
    ): String {
        val sb = StringBuilder()
        // UTF-8 BOM for clean Excel import
        sb.append('\uFEFF')
        sb.appendLine("LAPORAN KEUANGAN CIGARA COFFEE AND EATERY")
        sb.appendLine("Periode,\"$periodLabel\"")
        sb.appendLine("Total Omzet (Pendapatan Kotor),${summary.grossRevenue}")
        sb.appendLine("Total Modal (HPP),${summary.totalHpp}")
        sb.appendLine("Total Pengeluaran Operasional,${summary.totalExpenses}")
        sb.appendLine("Laba Bersih (Net Profit),${summary.netProfit}")
        sb.appendLine("Jumlah Transaksi,${summary.transactionCount}")
        sb.appendLine()
        sb.appendLine("DAFTAR TRANSAKSI")
        sb.appendLine("No Struk,Tanggal,Tipe,Meja,Metode,Subtotal,Diskon,Pajak PB1,Total Bayar,HPP")
        transactions.forEach { tx ->
            sb.appendLine(
                "\"${tx.receiptNumber}\",\"${Formatters.dateTime(tx.createdAt)}\",\"${tx.orderType}\",\"${tx.tableNumber}\",\"${tx.paymentMethod}\",${tx.subtotal},${tx.discountAmount},${tx.taxAmount},${tx.totalAmount},${tx.totalCost}"
            )
        }
        sb.appendLine()
        sb.appendLine("PENGELUARAN OPERASIONAL")
        sb.appendLine("Tanggal,Judul,Kategori,Nominal,Catatan")
        expenses.forEach { exp ->
            sb.appendLine(
                "\"${Formatters.dateTime(exp.createdAt)}\",\"${exp.title.replace("\"", "'")}\",\"${exp.category}\",${exp.amount},\"${exp.notes.replace("\"", "'")}\""
            )
        }
        return sb.toString()
    }
}
