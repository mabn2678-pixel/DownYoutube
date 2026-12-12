package com.mohamed.mediaforge.util

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.webkit.CookieManager
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts YouTube Netscape cookies at rest using Android Keystore AES-256-GCM
 * and maintains an app-private (`0600`) Netscape cookies file for `yt-dlp --cookies`.
 */
object CookieCryptoStore {

    private const val KEY_ALIAS = "mediaforge_yt_cookies_aes_key"
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val SECURE_DIR = "secure_cookies"
    private const val ENCRYPTED_FILENAME = "yt_cookies.enc"
    private const val RUNTIME_NETSCAPE_FILENAME = "yt_cookies_active.txt"

    data class CookieSaveResult(
        val runtimeFilePath: String,
        val cookieCount: Int
    )

    fun saveNetscapeCookies(context: Context, rawNetscapeText: String): Result<CookieSaveResult> = runCatching {
        val normalized = normalizeToNetscapeFormat(rawNetscapeText)
        val count = countValidCookies(normalized)
        require(count > 0) { "No valid Netscape cookie entries found" }

        val dir = File(context.filesDir, SECURE_DIR).apply { mkdirs() }

        // 1. Encrypt and persist backup via Android Keystore AES-256-GCM
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val iv = cipher.iv
        val encrypted = cipher.doFinal(normalized.toByteArray(Charsets.UTF_8))

        val encFile = File(dir, ENCRYPTED_FILENAME)
        encFile.outputStream().use { out ->
            out.write(iv.size)
            out.write(iv)
            out.write(encrypted)
        }
        restrictPrivateFile(encFile)

        // 2. Write owner-only private Netscape file for yt-dlp --cookies
        val runtimeFile = File(dir, RUNTIME_NETSCAPE_FILENAME)
        runtimeFile.writeText(normalized, Charsets.UTF_8)
        restrictPrivateFile(runtimeFile)

        CookieSaveResult(
            runtimeFilePath = runtimeFile.absolutePath,
            cookieCount = count
        )
    }

    fun readEncryptedCookies(context: Context): String? = runCatching {
        val encFile = File(File(context.filesDir, SECURE_DIR), ENCRYPTED_FILENAME)
        if (!encFile.exists()) return null
        val bytes = encFile.readBytes()
        if (bytes.size < 14) return null
        val ivLen = bytes[0].toInt() and 0xFF
        val iv = bytes.copyOfRange(1, 1 + ivLen)
        val ciphertext = bytes.copyOfRange(1 + ivLen, bytes.size)

        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(128, iv))
        String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }.getOrNull()

    fun clearSavedCookies(context: Context) {
        val dir = File(context.filesDir, SECURE_DIR)
        File(dir, ENCRYPTED_FILENAME).delete()
        File(dir, RUNTIME_NETSCAPE_FILENAME).delete()
        runCatching {
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
        }
    }

    fun getStoredCookieCount(context: Context): Int {
        val decrypted = readEncryptedCookies(context) ?: return 0
        return countValidCookies(decrypted)
    }

    /**
     * Exports active WebView cookies for YouTube & Google domains into standard Netscape format.
     */
    fun exportWebViewCookiesToNetscape(): String {
        val cm = CookieManager.getInstance()
        cm.flush()

        val targets = listOf(
            "https://www.youtube.com" to ".youtube.com",
            "https://m.youtube.com" to ".youtube.com",
            "https://music.youtube.com" to ".youtube.com",
            "https://accounts.google.com" to ".google.com",
            "https://www.google.com" to ".google.com"
        )

        val expiryEpoch = (System.currentTimeMillis() / 1000L) + (365L * 24L * 3600L)
        val seen = linkedMapOf<Pair<String, String>, String>()

        for ((url, domain) in targets) {
            val cookieHeader = cm.getCookie(url).orEmpty()
            if (cookieHeader.isBlank()) continue
            cookieHeader.split(";").forEach { part ->
                val trimmed = part.trim()
                val eqIdx = trimmed.indexOf('=')
                if (eqIdx > 0) {
                    val name = trimmed.substring(0, eqIdx).trim()
                    val value = trimmed.substring(eqIdx + 1).trim()
                    if (name.isNotBlank() && value.isNotBlank()) {
                        seen[domain to name] = value
                    }
                }
            }
        }

        if (seen.isEmpty()) return ""

        return buildString {
            appendLine("# Netscape HTTP Cookie File")
            appendLine("# Exported securely by MediaForge")
            seen.forEach { (domainAndName, value) ->
                val (domain, name) = domainAndName
                appendLine("$domain\tTRUE\t/\tTRUE\t$expiryEpoch\t$name\t$value")
            }
        }
    }

    fun hasYouTubeAuthSession(): Boolean {
        val cookies = CookieManager.getInstance().getCookie("https://www.youtube.com").orEmpty() +
            ";" + CookieManager.getInstance().getCookie("https://m.youtube.com").orEmpty()
        return cookies.contains("SAPISID=") ||
            cookies.contains("LOGIN_INFO=") ||
            cookies.contains("__Secure-3PAPISID=") ||
            cookies.contains("SID=")
    }

    private fun normalizeToNetscapeFormat(raw: String): String {
        val trimmed = raw.trim()
        return if (trimmed.startsWith("# Netscape HTTP Cookie File", ignoreCase = true) ||
            trimmed.startsWith("# HTTP Cookie File", ignoreCase = true)
        ) {
            trimmed
        } else {
            "# Netscape HTTP Cookie File\n$trimmed"
        }
    }

    private fun countValidCookies(netscapeText: String): Int =
        netscapeText.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .count { line -> line.split('\t').size >= 7 }

    private fun restrictPrivateFile(file: File) {
        runCatching {
            file.setReadable(false, false)
            file.setWritable(false, false)
            file.setReadable(true, true)
            file.setWritable(true, true)
        }
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }
}
