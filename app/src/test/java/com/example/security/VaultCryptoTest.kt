package com.example.security

import javax.crypto.AEADBadTagException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class VaultCryptoTest {

    @Test
    fun encryptAndDecryptField_roundTripPreservesTaiwanVoucherSecrets() {
        val key = VaultCrypto.generateRandomKey()
        val barcode = "71100998877665544"
        val pin = "A9B8C7"
        val url = "https://txp.rs/v/secret-token-12345"
        val notes = "公司福委會中秋禮券，含兩顆茶葉蛋"

        val encBarcode = VaultCrypto.encryptField(barcode, key, aad = "cardNumber")
        val encPin = VaultCrypto.encryptField(pin, key, aad = "pinCode")
        val encUrl = VaultCrypto.encryptField(url, key, aad = "sourceUrl")
        val encNotes = VaultCrypto.encryptField(notes, key, aad = "notes")

        assertTrue(VaultCrypto.isEncrypted(encBarcode))
        assertFalse(encBarcode.contains(barcode))
        assertFalse(encPin.contains(pin))
        assertFalse(encUrl.contains("secret-token"))
        assertFalse(encNotes.contains("茶葉蛋"))

        assertEquals(barcode, VaultCrypto.decryptField(encBarcode, key, aad = "cardNumber"))
        assertEquals(pin, VaultCrypto.decryptField(encPin, key, aad = "pinCode"))
        assertEquals(url, VaultCrypto.decryptField(encUrl, key, aad = "sourceUrl"))
        assertEquals(notes, VaultCrypto.decryptField(encNotes, key, aad = "notes"))
    }

    @Test
    fun encryptField_usesUniqueRandomIvEveryTime() {
        val key = VaultCrypto.generateRandomKey()
        val enc1 = VaultCrypto.encryptField("1234567890123456", key)
        val enc2 = VaultCrypto.encryptField("1234567890123456", key)
        assertNotEquals(enc1, enc2)
        assertEquals("1234567890123456", VaultCrypto.decryptField(enc1, key))
        assertEquals("1234567890123456", VaultCrypto.decryptField(enc2, key))
    }

    @Test
    fun decryptField_rejectsWrongKeyAndTamperedCiphertext() {
        val key1 = VaultCrypto.generateRandomKey()
        val key2 = VaultCrypto.generateRandomKey()
        val enc = VaultCrypto.encryptField("9876543210123456", key1, aad = "cardNumber")

        try {
            VaultCrypto.decryptField(enc, key2, aad = "cardNumber")
            fail("Expected AEADBadTagException with wrong key")
        } catch (_: AEADBadTagException) {
            // expected
        }

        // Tamper with ciphertext bytes
        val rawBytes = VaultCrypto.base64UrlDecode(enc.removePrefix(VaultCrypto.CIPHERTEXT_PREFIX))
        rawBytes[rawBytes.lastIndex] = (rawBytes[rawBytes.lastIndex].toInt() xor 0xFF).toByte()
        val tampered = VaultCrypto.CIPHERTEXT_PREFIX + VaultCrypto.base64UrlEncode(rawBytes)
        try {
            VaultCrypto.decryptField(tampered, key1, aad = "cardNumber")
            fail("Expected AEADBadTagException with tampered ciphertext")
        } catch (_: AEADBadTagException) {
            // expected
        }
    }

    @Test
    fun decryptField_passesThroughLegacyPlaintextAndEmptyStrings() {
        val key = VaultCrypto.generateRandomKey()
        assertEquals("", VaultCrypto.encryptField("", key))
        assertEquals("", VaultCrypto.decryptField("", key))
        assertEquals("711000111222", VaultCrypto.decryptField("711000111222", key))
        assertEquals("711000111222", VaultCrypto.decryptField("711000111222", null))
    }

    @Test
    fun pbkdf2KeyWrapAndUnwrap_succeedsWithCorrectPassphraseAndFailsWithWrongPassphrase() {
        val salt = VaultCrypto.generateSalt()
        val masterKey = VaultCrypto.generateRandomKey()
        val kek = VaultCrypto.deriveKeyFromPassphrase("MySecretVault2026!", salt, iterations = 60_000)
        val wrapped = VaultCrypto.wrapKey(masterKey, kek, aad = "vault-mk:uid-alice")

        val derivedAgain = VaultCrypto.deriveKeyFromPassphrase("MySecretVault2026!", salt, iterations = 60_000)
        val unwrapped = VaultCrypto.unwrapKey(wrapped, derivedAgain, aad = "vault-mk:uid-alice")
        assertArrayEquals(masterKey, unwrapped)

        val wrongKek = VaultCrypto.deriveKeyFromPassphrase("WrongPassword999", salt, iterations = 60_000)
        try {
            VaultCrypto.unwrapKey(wrapped, wrongKek, aad = "vault-mk:uid-alice")
            fail("Expected AEADBadTagException with wrong passphrase")
        } catch (_: AEADBadTagException) {
            // expected
        }
    }

    @Test
    fun encryptedInviteToken_roundTripsWalletKeyWithoutSendingKeyToServer() {
        val walletKey = VaultCrypto.generateRandomKey()
        val token = VaultCrypto.formatEncryptedInviteToken("TW8K4M9P", walletKey)
        assertTrue(token.startsWith("TW8K4M9P-"))

        val parsed = VaultCrypto.parseInviteToken("  $token  ")
        assertEquals("TW8K4M9P", parsed.inviteCode)
        assertArrayEquals(walletKey, parsed.walletKey)

        // Legacy 8-char invite code without key
        val legacy = VaultCrypto.parseInviteToken("tw8k-4m9p")
        assertEquals("TW8K4M9P", legacy.inviteCode)
        assertNull(legacy.walletKey)
    }

    @Test
    fun generateRecoveryPassphrase_matchesExpectedFormat() {
        val phrase = VaultCrypto.generateRecoveryPassphrase()
        assertTrue(phrase.matches(Regex("^[A-Z0-9]{4}-[A-Z0-9]{4}-[A-Z0-9]{4}-[A-Z0-9]{4}$")))
    }
}
