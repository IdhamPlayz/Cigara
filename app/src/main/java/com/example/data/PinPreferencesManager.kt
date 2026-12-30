package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.MessageDigest

private val Context.pinDataStore: DataStore<Preferences> by preferencesDataStore(name = "cigara_pin_prefs")

data class PinConfig(
    val isLoaded: Boolean = false,
    val isEnabled: Boolean = true,
    val pinLength: Int = 4,
    val isDefaultPin: Boolean = true
)

class PinPreferencesManager(context: Context) {
    private val appContext = context.applicationContext

    companion object {
        const val DEFAULT_PIN = "1234"
        const val MIN_PIN_LENGTH = 4
        const val MAX_PIN_LENGTH = 6
        const val CASHIER_PIN_SCOPE = "local_cashier"
    }

    private val lastUserIdKey = stringPreferencesKey("last_pin_user_id")
    private fun enabledKey(uid: String) = booleanPreferencesKey("pin_enabled_$uid")
    private fun hashKey(uid: String) = stringPreferencesKey("pin_hash_$uid")
    private fun lengthKey(uid: String) = intPreferencesKey("pin_length_$uid")
    private fun customizedKey(uid: String) = booleanPreferencesKey("pin_customized_$uid")

    fun observeCashierPinConfig(): Flow<PinConfig> = observePinConfig(CASHIER_PIN_SCOPE)

    suspend fun verifyCashierPin(candidatePin: String): Boolean = verifyPin(CASHIER_PIN_SCOPE, candidatePin)

    suspend fun changeCashierPin(currentPin: String, newPin: String): Result<Unit> =
        changePin(CASHIER_PIN_SCOPE, currentPin, newPin)

    suspend fun setCashierPinEnabled(enabled: Boolean) = setPinEnabled(CASHIER_PIN_SCOPE, enabled)

    suspend fun resetCashierPinToDefault() = resetPinToDefault(CASHIER_PIN_SCOPE)

    suspend fun adminSetCashierPin(newPin: String): Result<Unit> {
        val cleanNew = newPin.trim()
        if (cleanNew.length !in MIN_PIN_LENGTH..MAX_PIN_LENGTH || !cleanNew.all { it.isDigit() }) {
            return Result.failure(IllegalArgumentException("PIN baru harus terdiri dari 4 hingga 6 angka."))
        }
        appContext.pinDataStore.edit { prefs ->
            prefs[lastUserIdKey] = CASHIER_PIN_SCOPE
            prefs[hashKey(CASHIER_PIN_SCOPE)] = hashPin(CASHIER_PIN_SCOPE, cleanNew)
            prefs[lengthKey(CASHIER_PIN_SCOPE)] = cleanNew.length
            prefs[customizedKey(CASHIER_PIN_SCOPE)] = true
            prefs[enabledKey(CASHIER_PIN_SCOPE)] = true
        }
        return Result.success(Unit)
    }

    suspend fun markActiveUser(userId: String) {
        appContext.pinDataStore.edit { prefs ->
            prefs[lastUserIdKey] = userId
        }
    }

    fun observeInitialPinConfig(): Flow<PinConfig> = observeCashierPinConfig()

    suspend fun verifyInitialPin(candidatePin: String): Boolean = verifyCashierPin(candidatePin)

    fun observePinConfig(userId: String): Flow<PinConfig> = appContext.pinDataStore.data.map { prefs ->
        val enabled = prefs[enabledKey(userId)] ?: true
        val length = (prefs[lengthKey(userId)] ?: DEFAULT_PIN.length).coerceIn(MIN_PIN_LENGTH, MAX_PIN_LENGTH)
        val customized = prefs[customizedKey(userId)] ?: false
        PinConfig(
            isLoaded = true,
            isEnabled = enabled,
            pinLength = length,
            isDefaultPin = !customized
        )
    }

    suspend fun verifyPin(userId: String, candidatePin: String): Boolean {
        val clean = candidatePin.trim()
        if (clean.length !in MIN_PIN_LENGTH..MAX_PIN_LENGTH || !clean.all { it.isDigit() }) {
            return false
        }
        val prefs = appContext.pinDataStore.data.first()
        val storedHash = prefs[hashKey(userId)] ?: hashPin(userId, DEFAULT_PIN)
        return hashPin(userId, clean) == storedHash
    }

    suspend fun changePin(userId: String, currentPin: String, newPin: String): Result<Unit> {
        val cleanCurrent = currentPin.trim()
        val cleanNew = newPin.trim()
        if (cleanNew.length !in MIN_PIN_LENGTH..MAX_PIN_LENGTH || !cleanNew.all { it.isDigit() }) {
            return Result.failure(IllegalArgumentException("PIN baru harus terdiri dari 4 hingga 6 angka."))
        }
        if (!verifyPin(userId, cleanCurrent)) {
            return Result.failure(IllegalArgumentException("PIN saat ini salah."))
        }
        appContext.pinDataStore.edit { prefs ->
            prefs[lastUserIdKey] = userId
            prefs[hashKey(userId)] = hashPin(userId, cleanNew)
            prefs[lengthKey(userId)] = cleanNew.length
            prefs[customizedKey(userId)] = true
            prefs[enabledKey(userId)] = true
        }
        return Result.success(Unit)
    }

    suspend fun setPinEnabled(userId: String, enabled: Boolean) {
        appContext.pinDataStore.edit { prefs ->
            prefs[lastUserIdKey] = userId
            prefs[enabledKey(userId)] = enabled
        }
    }

    suspend fun resetPinToDefault(userId: String) {
        appContext.pinDataStore.edit { prefs ->
            prefs.remove(hashKey(userId))
            prefs.remove(lengthKey(userId))
            prefs.remove(customizedKey(userId))
            prefs[enabledKey(userId)] = true
        }
    }

    private fun hashPin(userId: String, pin: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val bytes = digest.digest("$userId:$pin:cigara_pos_pin".toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
