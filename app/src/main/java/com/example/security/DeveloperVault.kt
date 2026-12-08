package com.example.security

import android.app.ActivityManager
import android.content.Context
import com.example.debug.MozukuLog
import java.io.File
import java.security.MessageDigest

/**
 * Stores an obfuscated, salted 1024-round SHA-256 verifier for Mozuku Developer Mode
 * so no plaintext owner passphrase exists anywhere in source or compiled DEX strings.
 */
object DeveloperVault {
    const val MAX_PASSWORD_ATTEMPTS = 3

    private val maskedSalt = byteArrayOf(
        0x77.toByte(), 0x22.toByte(), 0x1A.toByte(), 0x06.toByte(),
        0xED.toByte(), 0xEC.toByte(), 0xFA.toByte(), 0x8E.toByte(),
        0xE5.toByte(), 0xC8.toByte(), 0xB5.toByte(), 0x3A.toByte(),
        0x2F.toByte(), 0x10.toByte(), 0xDD.toByte(), 0x0D.toByte(),
    )

    private val maskedDigest = byteArrayOf(
        0x6D.toByte(), 0x33.toByte(), 0x5F.toByte(), 0x8D.toByte(),
        0x60.toByte(), 0x1D.toByte(), 0x32.toByte(), 0x13.toByte(),
        0xB9.toByte(), 0x6A.toByte(), 0xAE.toByte(), 0x3E.toByte(),
        0x47.toByte(), 0x8A.toByte(), 0xE3.toByte(), 0x1E.toByte(),
        0xEE.toByte(), 0x68.toByte(), 0x8D.toByte(), 0x1B.toByte(),
        0x0F.toByte(), 0x5C.toByte(), 0x24.toByte(), 0xE0.toByte(),
        0x59.toByte(), 0xE4.toByte(), 0x2B.toByte(), 0x90.toByte(),
        0xBE.toByte(), 0x83.toByte(), 0xA0.toByte(), 0xA9.toByte(),
    )

    private fun unmaskSalt(): ByteArray = ByteArray(maskedSalt.size) { i ->
        (maskedSalt[i].toInt() xor ((i * 19 + 0x3A) and 0xFF)).toByte()
    }

    private fun unmaskDigest(): ByteArray = ByteArray(maskedDigest.size) { i ->
        (maskedDigest[i].toInt() xor ((i * 37 + 0x5C) and 0xFF)).toByte()
    }

    fun computeDigest(candidate: String): ByteArray {
        val md = MessageDigest.getInstance("SHA-256")
        val salt = unmaskSalt()
        val inputBytes = candidate.toByteArray(Charsets.UTF_8)
        var state = ByteArray(salt.size + inputBytes.size)
        System.arraycopy(salt, 0, state, 0, salt.size)
        System.arraycopy(inputBytes, 0, state, salt.size, inputBytes.size)
        repeat(1024) {
            state = md.digest(state)
        }
        return state
    }

    fun verifyOwnerPassphrase(candidate: String): Boolean {
        if (candidate.isEmpty()) return false
        val actual = computeDigest(candidate)
        val expected = unmaskDigest()
        return MessageDigest.isEqual(actual, expected)
    }

    fun inspectVaultIntegrity(): String {
        val expected = unmaskDigest()
        val hexPrefix = expected.take(4).joinToString("") { "%02x".format(it) }
        return "SHA-256 x1024 salted verifier active (prefix=$hexPrefix..., maxTries=$MAX_PASSWORD_ATTEMPTS)"
    }

    data class SelfDestructResult(
        val deletedEntries: Int,
        val freedBytes: Long,
        val clearedUserDataApi: Boolean,
    )

    /**
     * Clears all internal/external caches, logs, files, DataStore state, and invokes
     * ActivityManager.clearApplicationUserData() to reset and terminate the app safely
     * without requiring risky uninstall permissions in AndroidManifest.xml.
     */
    fun executeSelfDestructWipe(context: Context): SelfDestructResult {
        var deletedCount = 0
        var freedBytes = 0L

        runCatching { MozukuLog.clearLogs() }

        val targetDirs = listOfNotNull(
            context.cacheDir,
            context.codeCacheDir,
            context.filesDir,
            context.getExternalFilesDir(null),
            context.externalCacheDir,
        )

        targetDirs.forEach { dir ->
            val stats = wipeDirectoryContents(dir)
            deletedCount += stats.first
            freedBytes += stats.second
        }

        val apiCleared = runCatching {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            am?.clearApplicationUserData() ?: false
        }.getOrDefault(false)

        return SelfDestructResult(
            deletedEntries = deletedCount,
            freedBytes = freedBytes,
            clearedUserDataApi = apiCleared,
        )
    }

    private fun wipeDirectoryContents(root: File): Pair<Int, Long> {
        if (!root.exists()) return 0 to 0L
        var count = 0
        var bytes = 0L
        root.walkBottomUp().forEach { file ->
            if (file != root) {
                val len = if (file.isFile) file.length() else 0L
                if (runCatching { file.delete() }.getOrDefault(false)) {
                    count++
                    bytes += len
                }
            }
        }
        return count to bytes
    }
}
