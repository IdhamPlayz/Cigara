package com.example.data

import java.security.MessageDigest
import java.util.Locale
import java.util.UUID

object CigaraVoucherCodec {
    private const val SIGNING_PEPPER = "cigara_pos_idham_store_voucher_v1"
    private val TOKEN_REGEX = Regex("^CGR-(\\d{1,4})D-([A-Z0-9]{4})-([A-F0-9]{4})$")

    fun generateToken(durationDays: Long): String {
        val cleanDays = durationDays.coerceIn(1L, 3650L)
        val nonce = UUID.randomUUID()
            .toString()
            .replace("-", "")
            .take(4)
            .uppercase(Locale.US)
        val sig = computeSig4(cleanDays, nonce)
        return "CGR-${cleanDays}D-$nonce-$sig"
    }

    fun verifyTokenDays(rawCode: String): Long? {
        val code = rawCode.trim().uppercase(Locale.US)
        val match = TOKEN_REGEX.matchEntire(code) ?: return null
        val days = match.groupValues[1].toLongOrNull()?.takeIf { it in 1L..3650L } ?: return null
        val nonce = match.groupValues[2]
        val sig = match.groupValues[3]
        return if (sig == computeSig4(days, nonce)) days else null
    }

    private fun computeSig4(days: Long, nonce: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val bytes = digest.digest("$SIGNING_PEPPER:$days:$nonce".toByteArray(Charsets.UTF_8))
        return bytes.take(2).joinToString("") { "%02X".format(it) }
    }
}
