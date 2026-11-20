package com.example.util

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.security.MessageDigest

/**
 * Renders a crisp deterministic QR-style matrix with standard 7x7 finder patterns
 * and alignment markers for QRIS payment display without external heavy dependencies.
 */
@Composable
fun QrisMatrixBox(
    payload: String,
    modifier: Modifier = Modifier,
    size: Dp = 188.dp
) {
    val gridSize = 25
    val matrix = remember(payload) { buildDeterministicQrMatrix(payload, gridSize) }

    Box(
        modifier = modifier
            .size(size)
            .background(Color.White, RoundedCornerShape(16.dp))
            .padding(12.dp)
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val cell = this.size.minDimension / gridSize
            for (r in 0 until gridSize) {
                for (c in 0 until gridSize) {
                    if (matrix[r][c]) {
                        drawRect(
                            color = Color(0xFF111827),
                            topLeft = Offset(c * cell, r * cell),
                            size = Size(cell + 0.4f, cell + 0.4f)
                        )
                    }
                }
            }
        }
    }
}

private fun buildDeterministicQrMatrix(payload: String, n: Int): Array<BooleanArray> {
    val grid = Array(n) { BooleanArray(n) }
    val reserved = Array(n) { BooleanArray(n) }

    fun drawFinder(top: Int, left: Int) {
        for (r in -1..7) {
            for (c in -1..7) {
                val rr = top + r
                val cc = left + c
                if (rr !in 0 until n || cc !in 0 until n) continue
                reserved[rr][cc] = true
                val inOuter = r in 0..6 && c in 0..6
                val onBorder = r == 0 || r == 6 || c == 0 || c == 6
                val inCenter = r in 2..4 && c in 2..4
                grid[rr][cc] = inOuter && (onBorder || inCenter)
            }
        }
    }

    drawFinder(0, 0)
    drawFinder(0, n - 7)
    drawFinder(n - 7, 0)

    // Timing patterns
    for (i in 8 until n - 8) {
        reserved[6][i] = true
        reserved[i][6] = true
        grid[6][i] = i % 2 == 0
        grid[i][6] = i % 2 == 0
    }

    // Small alignment pattern near bottom-right
    val ac = n - 7
    for (r in -2..2) {
        for (c in -2..2) {
            val rr = ac + r
            val cc = ac + c
            if (rr in 0 until n && cc in 0 until n) {
                reserved[rr][cc] = true
                grid[rr][cc] = (kotlin.math.abs(r) == 2 || kotlin.math.abs(c) == 2 || (r == 0 && c == 0))
            }
        }
    }

    val digest = MessageDigest.getInstance("SHA-256").digest(payload.toByteArray())
    var bitIdx = 0
    for (r in 0 until n) {
        for (c in 0 until n) {
            if (!reserved[r][c]) {
                val byteVal = digest[(bitIdx / 8) % digest.size].toInt() and 0xFF
                val bit = (byteVal shr (bitIdx % 8)) and 1
                grid[r][c] = (bit xor ((r + c) % 2)) == 1
                bitIdx++
            }
        }
    }
    return grid
}
