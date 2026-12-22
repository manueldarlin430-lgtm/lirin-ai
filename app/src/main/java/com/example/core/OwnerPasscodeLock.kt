package com.example.core

import android.content.Context
import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Control de acceso exclusivo del propietario dentro de este teléfono.
 * Solo almacena un resumen criptográfico con sal aleatoria (PBKDF2WithHmacSHA256)
 * en preferencias privadas del dispositivo. Nunca guarda contraseñas en texto plano
 * ni almacena credenciales de cuentas externas (Google u otros servicios).
 */
class OwnerPasscodeLock(context: Context, private val userId: String) {
    private val prefs = context.applicationContext.getSharedPreferences(
        "lirin_owner_lock_prefs",
        Context.MODE_PRIVATE
    )

    private fun keySalt() = "salt_$userId"
    private fun keyHash() = "hash_$userId"
    private fun keyEnabled() = "enabled_$userId"
    private fun keyFailures() = "failures_$userId"
    private fun keyCooldownUntil() = "cooldown_$userId"

    fun isLockConfigured(): Boolean {
        val enabled = prefs.getBoolean(keyEnabled(), false)
        val hasHash = !prefs.getString(keyHash(), null).isNullOrBlank()
        val hasSalt = !prefs.getString(keySalt(), null).isNullOrBlank()
        return enabled && hasHash && hasSalt
    }

    fun getRemainingCooldownSeconds(): Long {
        val until = prefs.getLong(keyCooldownUntil(), 0L)
        val remaining = until - System.currentTimeMillis()
        return if (remaining > 0L) (remaining + 999L) / 1000L else 0L
    }

    fun setExclusivePasscode(passcode: String): Result<Unit> {
        val clean = passcode.trim()
        if (clean.length < 6) {
            return Result.failure(
                IllegalArgumentException("La contraseña exclusiva debe tener al menos 6 caracteres.")
            )
        }
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val hash = pbkdf2(clean.toCharArray(), salt)
        prefs.edit()
            .putString(keySalt(), Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString(keyHash(), Base64.encodeToString(hash, Base64.NO_WRAP))
            .putBoolean(keyEnabled(), true)
            .putInt(keyFailures(), 0)
            .putLong(keyCooldownUntil(), 0L)
            .commit()
        return Result.success(Unit)
    }

    fun verifyPasscode(attempt: String): VerificationResult {
        val cooldown = getRemainingCooldownSeconds()
        if (cooldown > 0L) {
            return VerificationResult.LockedOut(cooldown)
        }
        val saltB64 = prefs.getString(keySalt(), null) ?: return VerificationResult.NotConfigured
        val hashB64 = prefs.getString(keyHash(), null) ?: return VerificationResult.NotConfigured
        val salt = Base64.decode(saltB64, Base64.NO_WRAP)
        val expectedHash = Base64.decode(hashB64, Base64.NO_WRAP)
        val candidateHash = pbkdf2(attempt.trim().toCharArray(), salt)
        val matches = MessageDigest.isEqual(expectedHash, candidateHash)
        candidateHash.fill(0)
        return if (matches) {
            prefs.edit()
                .putInt(keyFailures(), 0)
                .putLong(keyCooldownUntil(), 0L)
                .commit()
            VerificationResult.Success
        } else {
            val nextFailures = prefs.getInt(keyFailures(), 0) + 1
            val cooldownMs = if (nextFailures >= 5) 30_000L else 0L
            prefs.edit()
                .putInt(keyFailures(), nextFailures)
                .putLong(keyCooldownUntil(), if (cooldownMs > 0L) System.currentTimeMillis() + cooldownMs else 0L)
                .commit()
            if (cooldownMs > 0L) {
                VerificationResult.LockedOut(30L)
            } else {
                VerificationResult.WrongPasscode(attemptsLeft = (5 - nextFailures).coerceAtLeast(1))
            }
        }
    }

    fun removeExclusivePasscode() {
        prefs.edit()
            .remove(keySalt())
            .remove(keyHash())
            .putBoolean(keyEnabled(), false)
            .putInt(keyFailures(), 0)
            .putLong(keyCooldownUntil(), 0L)
            .commit()
    }

    private fun pbkdf2(chars: CharArray, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(chars, salt, 100_000, 256)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
            chars.fill('\u0000')
        }
    }

    sealed interface VerificationResult {
        data object Success : VerificationResult
        data object NotConfigured : VerificationResult
        data class WrongPasscode(val attemptsLeft: Int) : VerificationResult
        data class LockedOut(val secondsRemaining: Long) : VerificationResult
    }
}
