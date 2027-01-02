package io.aravind9643.vxplayer.data.local

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import io.aravind9643.vxplayer.data.model.VideoItem

sealed interface UnlockResult {
    data object Success : UnlockResult
    data class Wrong(val attemptsLeft: Int) : UnlockResult
    data class LockedOut(val untilMs: Long) : UnlockResult
}

/** A file held inside the app's private vault folder. */
data class VaultEntry(
    val fileName: String,
    val title: String,
    val displayName: String,
    val originalFolder: String,
    val mimeType: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val addedSec: Long,
)

/** PIN, recovery code and index of the Private Vault. Never part of a backup. */
class VaultSecurity(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(VAULT_PREFS, Context.MODE_PRIVATE)

    fun hasPin(): Boolean = !prefs.getString(KEY_PIN_HASH, null).isNullOrBlank()

    fun isBiometricEnabled(): Boolean = prefs.getBoolean(KEY_BIOMETRIC_ENABLED, false)

    fun setBiometricEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BIOMETRIC_ENABLED, enabled).apply()
    }

    fun setPin(pin: String) = storeSecret(KEY_PIN_HASH, KEY_PIN_SALT, pin)

    /** Creates a fresh recovery code. It is shown once; only its hash is kept. */
    fun createRecoveryCode(): String {
        val random = SecureRandom()
        val code = CharArray(RECOVERY_LENGTH) { RECOVERY_ALPHABET[random.nextInt(RECOVERY_ALPHABET.length)] }
            .concatToString()
        storeSecret(KEY_RECOVERY_HASH, KEY_RECOVERY_SALT, code)
        return code.chunked(4).joinToString("-")
    }

    fun hasRecoveryCode(): Boolean = prefs.contains(KEY_RECOVERY_HASH)

    fun tryPin(pin: String, nowMs: Long = System.currentTimeMillis()): UnlockResult =
        attempt(nowMs) { matches(KEY_PIN_HASH, KEY_PIN_SALT, pin) }

    fun tryRecoveryCode(code: String, nowMs: Long = System.currentTimeMillis()): UnlockResult =
        attempt(nowMs) { matches(KEY_RECOVERY_HASH, KEY_RECOVERY_SALT, normalizeCode(code)) }

    private inline fun attempt(nowMs: Long, check: () -> Boolean): UnlockResult {
        val lockedUntil = prefs.getLong(KEY_LOCKED_UNTIL, 0L)
        // A clock set back must not turn a short lock into a permanent one.
        if (nowMs < lockedUntil && lockedUntil - nowMs <= MAX_LOCK_MS) return UnlockResult.LockedOut(lockedUntil)
        if (check()) {
            prefs.edit().remove(KEY_FAILURES).remove(KEY_LOCKED_UNTIL).apply()
            return UnlockResult.Success
        }
        val failures = prefs.getInt(KEY_FAILURES, 0) + 1
        val lockMs = lockDurationMs(failures)
        // commit(): killing the app right after a wrong guess must not erase the count.
        prefs.edit().putInt(KEY_FAILURES, failures).putLong(KEY_LOCKED_UNTIL, nowMs + lockMs).commit()
        return if (lockMs > 0L) UnlockResult.LockedOut(nowMs + lockMs) else UnlockResult.Wrong(FREE_ATTEMPTS - failures)
    }

    private fun storeSecret(hashKey: String, saltKey: String, secret: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        prefs.edit()
            .putString(saltKey, Base64.getEncoder().encodeToString(salt))
            .putString(hashKey, hashPin(secret, salt))
            .apply()
    }

    private fun matches(hashKey: String, saltKey: String, secret: String): Boolean {
        val hash = prefs.getString(hashKey, null) ?: return false
        val salt = runCatching { Base64.getDecoder().decode(prefs.getString(saltKey, null)) }.getOrNull() ?: return false
        return MessageDigest.isEqual(hash.toByteArray(), hashPin(secret, salt).toByteArray())
    }

    fun entries(): List<VaultEntry> = runCatching {
        val arr = JSONArray(prefs.getString(KEY_ENTRIES, "[]"))
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            VaultEntry(
                fileName = o.getString("file"),
                title = o.getString("title"),
                displayName = o.getString("name"),
                originalFolder = o.optString("folder"),
                mimeType = o.optString("mime", "video/*"),
                durationMs = o.optLong("dur"),
                sizeBytes = o.optLong("size"),
                width = o.optInt("w"),
                height = o.optInt("h"),
                addedSec = o.optLong("added"),
            )
        }
    }.getOrDefault(emptyList())

    /** Written synchronously: the original is only deleted once the vault knows about the copy. */
    fun saveEntries(entries: List<VaultEntry>): Boolean {
        val arr = JSONArray(
            entries.map { e ->
                JSONObject().put("file", e.fileName).put("title", e.title).put("name", e.displayName)
                    .put("folder", e.originalFolder).put("mime", e.mimeType).put("dur", e.durationMs)
                    .put("size", e.sizeBytes).put("w", e.width).put("h", e.height).put("added", e.addedSec)
            },
        )
        return prefs.edit().putString(KEY_ENTRIES, arr.toString()).commit()
    }

    companion object {
        // A stored name from the first version; renaming it would lose the PIN.
        private const val VAULT_PREFS = "halo_vault"
        private const val KEY_PIN_HASH = "pin_hash"
        private const val KEY_PIN_SALT = "pin_salt"
        private const val KEY_RECOVERY_HASH = "recovery_hash"
        private const val KEY_RECOVERY_SALT = "recovery_salt"
        private const val KEY_BIOMETRIC_ENABLED = "biometric_enabled"
        private const val KEY_ENTRIES = "vault_entries"
        private const val KEY_FAILURES = "failures"
        private const val KEY_LOCKED_UNTIL = "locked_until"

        const val FREE_ATTEMPTS = 5
        private const val MAX_LOCK_MS = 30 * 60_000L
        private const val RECOVERY_LENGTH = 16
        private const val RECOVERY_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

        /** No wait for the first tries, then 30 s doubling up to 30 minutes. */
        fun lockDurationMs(failures: Int): Long {
            if (failures < FREE_ATTEMPTS) return 0L
            return (30_000L shl (failures - FREE_ATTEMPTS).coerceAtMost(6)).coerceAtMost(MAX_LOCK_MS)
        }

        fun normalizeCode(code: String): String = code.uppercase().filter { it in RECOVERY_ALPHABET }

        fun hashPin(pin: String, salt: ByteArray): String {
            val digest = MessageDigest.getInstance("SHA-256")
            var result = digest.digest(salt + pin.toByteArray(Charsets.UTF_8))
            repeat(5000) {
                digest.reset()
                result = digest.digest(result + salt)
            }
            return Base64.getEncoder().encodeToString(result)
        }

        fun VaultEntry.toVideoItem(uri: String) = VideoItem(
            id = fileName.hashCode().toLong(),
            title = title,
            displayName = displayName,
            uriString = uri,
            folderPath = VideoItem.VAULT_FOLDER,
            folderName = "Private vault",
            durationMs = durationMs,
            sizeBytes = sizeBytes,
            width = width,
            height = height,
            mimeType = mimeType,
            dateAddedSec = addedSec,
            dateModifiedSec = addedSec,
        )
    }
}
