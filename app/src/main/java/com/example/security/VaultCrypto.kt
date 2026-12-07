package com.example.security

import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Pure JVM/Android zero-knowledge End-to-End Encryption (E2EE) engine.
 *
 * Uses AES-256-GCM with random 96-bit IVs per ciphertext and PBKDF2WithHmacSHA256
 * (120,000 iterations) for passphrase key derivation.
 *
 * All raw keys and passphrases stay strictly on the user's device and are never
 * sent to Firebase in plaintext.
 */
object VaultCrypto {
    const val CIPHERTEXT_PREFIX = "enc:v1:"
    const val KEY_BYTES = 32 // 256-bit AES
    const val IV_BYTES = 12  // 96-bit GCM nonce
    const val GCM_TAG_BITS = 128
    const val SALT_BYTES = 16
    const val DEFAULT_PBKDF2_ITERATIONS = 120_000
    const val MIN_PBKDF2_ITERATIONS = 60_000
    const val MIN_PASSPHRASE_LENGTH = 6

    private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
    private const val PBKDF2_ALGORITHM = "PBKDF2WithHmacSHA256"

    private val secureRandom = SecureRandom()

    fun generateRandomKey(): ByteArray = ByteArray(KEY_BYTES).also { secureRandom.nextBytes(it) }

    fun generateSalt(): ByteArray = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }

    /**
     * Generates a human-readable high-entropy recovery passphrase (e.g. "K7M4-P9X2-Q8R5-W3N6")
     * for users who prefer not to invent a password manually.
     */
    fun generateRecoveryPassphrase(): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return List(4) {
            buildString(4) {
                repeat(4) {
                    append(alphabet[secureRandom.nextInt(alphabet.length)])
                }
            }
        }.joinToString("-")
    }

    fun deriveKeyFromPassphrase(
        passphrase: String,
        salt: ByteArray,
        iterations: Int = DEFAULT_PBKDF2_ITERATIONS
    ): ByteArray {
        require(passphrase.length >= MIN_PASSPHRASE_LENGTH) {
            "加密密碼至少需 $MIN_PASSPHRASE_LENGTH 個字元"
        }
        require(salt.size >= 16) { "無效的金鑰鹽值" }
        require(iterations >= MIN_PBKDF2_ITERATIONS) { "金鑰推導強度不足" }

        val chars = passphrase.toCharArray()
        val spec = PBEKeySpec(chars, salt, iterations, KEY_BYTES * 8)
        return try {
            val factory = SecretKeyFactory.getInstance(PBKDF2_ALGORITHM)
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
            chars.fill('\u0000')
        }
    }

    /**
     * Wraps (encrypts) a 32-byte key using another 32-byte wrapping key with optional AAD.
     * Output format: Base64URL(iv12 || ciphertext || gcmTag16)
     */
    fun wrapKey(
        targetKey: ByteArray,
        wrappingKey: ByteArray,
        aad: String = ""
    ): String {
        require(targetKey.size == KEY_BYTES) { "金鑰長度不正確" }
        require(wrappingKey.size == KEY_BYTES) { "封裝金鑰長度不正確" }
        val iv = ByteArray(IV_BYTES).also { secureRandom.nextBytes(it) }
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(
            Cipher.ENCRYPT_MODE,
            SecretKeySpec(wrappingKey, "AES"),
            GCMParameterSpec(GCM_TAG_BITS, iv)
        )
        if (aad.isNotEmpty()) {
            cipher.updateAAD(aad.toByteArray(StandardCharsets.UTF_8))
        }
        val encrypted = cipher.doFinal(targetKey)
        val combined = ByteArray(iv.size + encrypted.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(encrypted, 0, combined, iv.size, encrypted.size)
        return base64UrlEncode(combined)
    }

    /**
     * Unwraps a 32-byte key wrapped via [wrapKey].
     * Throws AEADBadTagException / IllegalArgumentException if passphrase or AAD does not match.
     */
    fun unwrapKey(
        wrappedBase64: String,
        wrappingKey: ByteArray,
        aad: String = ""
    ): ByteArray {
        require(wrappingKey.size == KEY_BYTES) { "封裝金鑰長度不正確" }
        val combined = base64UrlDecode(wrappedBase64)
        require(combined.size > IV_BYTES + 16) { "加密金鑰格式異常" }
        val iv = combined.copyOfRange(0, IV_BYTES)
        val ciphertext = combined.copyOfRange(IV_BYTES, combined.size)
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(
            Cipher.DECRYPT_MODE,
            SecretKeySpec(wrappingKey, "AES"),
            GCMParameterSpec(GCM_TAG_BITS, iv)
        )
        if (aad.isNotEmpty()) {
            cipher.updateAAD(aad.toByteArray(StandardCharsets.UTF_8))
        }
        val unwrapped = cipher.doFinal(ciphertext)
        require(unwrapped.size == KEY_BYTES) { "還原金鑰長度不正確" }
        return unwrapped
    }

    fun isEncrypted(value: String): Boolean = value.startsWith(CIPHERTEXT_PREFIX)

    /**
     * Encrypts a sensitive string field. Empty strings remain empty so optional fields
     * (like pinCode or secondaryBarcode) do not inflate storage unnecessarily.
     */
    fun encryptField(
        plaintext: String,
        key: ByteArray,
        aad: String = ""
    ): String {
        if (plaintext.isEmpty()) return ""
        if (isEncrypted(plaintext)) return plaintext
        require(key.size == KEY_BYTES) { "加密金鑰長度不正確" }

        val iv = ByteArray(IV_BYTES).also { secureRandom.nextBytes(it) }
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(
            Cipher.ENCRYPT_MODE,
            SecretKeySpec(key, "AES"),
            GCMParameterSpec(GCM_TAG_BITS, iv)
        )
        if (aad.isNotEmpty()) {
            cipher.updateAAD(aad.toByteArray(StandardCharsets.UTF_8))
        }
        val encrypted = cipher.doFinal(plaintext.toByteArray(StandardCharsets.UTF_8))
        val combined = ByteArray(iv.size + encrypted.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(encrypted, 0, combined, iv.size, encrypted.size)
        return CIPHERTEXT_PREFIX + base64UrlEncode(combined)
    }

    /**
     * Decrypts a field encrypted with [encryptField].
     * Non-encrypted legacy plaintext values are returned as-is for backward compatibility.
     */
    fun decryptField(
        value: String,
        key: ByteArray?,
        aad: String = ""
    ): String {
        if (value.isEmpty() || !isEncrypted(value)) return value
        if (key == null || key.size != KEY_BYTES) {
            throw SecurityException("缺少此票夾的解密金鑰")
        }
        val payload = value.removePrefix(CIPHERTEXT_PREFIX)
        val combined = base64UrlDecode(payload)
        require(combined.size >= IV_BYTES + 16) { "密文長度異常" }
        val iv = combined.copyOfRange(0, IV_BYTES)
        val ciphertext = combined.copyOfRange(IV_BYTES, combined.size)
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(
            Cipher.DECRYPT_MODE,
            SecretKeySpec(key, "AES"),
            GCMParameterSpec(GCM_TAG_BITS, iv)
        )
        if (aad.isNotEmpty()) {
            cipher.updateAAD(aad.toByteArray(StandardCharsets.UTF_8))
        }
        val decrypted = cipher.doFinal(ciphertext)
        return String(decrypted, StandardCharsets.UTF_8)
    }

    /**
     * Builds a zero-knowledge shared wallet invite token: "<INVITE_CODE>-<BASE64URL_KEY>".
     * Only <INVITE_CODE> is ever sent to Firestore; <BASE64URL_KEY> travels directly between family members.
     */
    fun formatEncryptedInviteToken(inviteCode: String, walletKey: ByteArray?): String {
        val cleanCode = inviteCode.trim().uppercase(Locale.US)
        if (walletKey == null || walletKey.size != KEY_BYTES) return cleanCode
        return "$cleanCode-${base64UrlEncode(walletKey)}"
    }

    data class ParsedInviteToken(
        val inviteCode: String,
        val walletKey: ByteArray?
    )

    /**
     * Parses either an encrypted invite token ("TW8K4M9P-<43_char_b64url_key>")
     * or a legacy plain 6..16 char invite code ("TW8K4M9P").
     */
    fun parseInviteToken(rawInput: String): ParsedInviteToken {
        val trimmed = rawInput.trim()
        val dashIdx = trimmed.indexOf('-')
        if (dashIdx > 0) {
            val codePart = trimmed.substring(0, dashIdx)
                .uppercase(Locale.US)
                .filter { it in 'A'..'Z' || it in '0'..'9' }
            val keyPart = trimmed.substring(dashIdx + 1)
                .filter { it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9' || it == '-' || it == '_' }
            if (codePart.length in 6..16 && keyPart.length in 40..48) {
                val decoded = runCatching { base64UrlDecode(keyPart) }.getOrNull()
                if (decoded != null && decoded.size == KEY_BYTES) {
                    return ParsedInviteToken(inviteCode = codePart, walletKey = decoded)
                }
            }
        }
        val legacyCode = trimmed.uppercase(Locale.US).filter { it in 'A'..'Z' || it in '0'..'9' }
        return ParsedInviteToken(inviteCode = legacyCode, walletKey = null)
    }

    /**
     * Pure-Kotlin RFC 4648 URL-safe Base64 (no padding) compatible with Android API 24+ and JVM tests.
     */
    fun base64UrlEncode(input: ByteArray): String {
        if (input.isEmpty()) return ""
        val table = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"
        val out = StringBuilder((input.size * 4 + 2) / 3)
        var i = 0
        while (i < input.size) {
            val b0 = input[i++].toInt() and 0xFF
            val hasB1 = i < input.size
            val b1 = if (hasB1) input[i++].toInt() and 0xFF else 0
            val hasB2 = i < input.size
            val b2 = if (hasB2) input[i++].toInt() and 0xFF else 0

            out.append(table[b0 ushr 2])
            out.append(table[((b0 and 0x03) shl 4) or (b1 ushr 4)])
            if (hasB1) {
                out.append(table[((b1 and 0x0F) shl 2) or (b2 ushr 6)])
            }
            if (hasB2) {
                out.append(table[b2 and 0x3F])
            }
        }
        return out.toString()
    }

    fun base64UrlDecode(input: String): ByteArray {
        val clean = input.trim().trimEnd('=')
        if (clean.isEmpty()) return ByteArray(0)
        val decodeTable = IntArray(128) { -1 }.apply {
            for (c in 'A'..'Z') this[c.code] = c - 'A'
            for (c in 'a'..'z') this[c.code] = c - 'a' + 26
            for (c in '0'..'9') this[c.code] = c - '0' + 52
            this['-'.code] = 62
            this['+'.code] = 62
            this['_'.code] = 63
            this['/'.code] = 63
        }
        val rem = clean.length % 4
        require(rem != 1) { "Base64 格式不正確" }

        val outLen = (clean.length * 3) / 4
        val out = ByteArray(outLen)
        var outPos = 0
        var i = 0
        while (i < clean.length) {
            fun nextVal(): Int {
                if (i >= clean.length) return -2
                val ch = clean[i++].code
                if (ch >= 128 || decodeTable[ch] == -1) {
                    throw IllegalArgumentException("Base64 包含無效字元")
                }
                return decodeTable[ch]
            }
            val v0 = nextVal()
            val v1 = nextVal()
            val v2 = nextVal()
            val v3 = nextVal()

            out[outPos++] = ((v0 shl 2) or (v1 ushr 4)).toByte()
            if (v2 >= 0 && outPos < outLen) {
                out[outPos++] = (((v1 and 0x0F) shl 4) or (v2 ushr 2)).toByte()
            }
            if (v3 >= 0 && outPos < outLen) {
                out[outPos++] = (((v2 and 0x03) shl 6) or v3).toByte()
            }
        }
        return out
    }
}
