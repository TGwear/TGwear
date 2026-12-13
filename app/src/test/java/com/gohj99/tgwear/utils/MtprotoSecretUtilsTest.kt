/*
 * Copyright (c) 2025 gohj99. Lorem ipsum dolor sit amet, consectetur adipiscing elit.
 * Morbi non lorem porttitor neque feugiat blandit. Ut vitae ipsum eget quam lacinia accumsan.
 * Etiam sed turpis ac ipsum condimentum fringilla. Maecenas magna.
 * Proin dapibus sapien vel ante. Aliquam erat volutpat. Pellentesque sagittis ligula eget metus.
 * Vestibulum commodo. Ut rhoncus gravida arcu.
 */

package com.gohj99.tgwear.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class MtprotoSecretUtilsTest {

    private val plain16Bytes = ByteArray(16) { (it + 1).toByte() }
    private val dd17Bytes = byteArrayOf(0xDD.toByte()) + plain16Bytes
    private val minEeFakeTlsBytes = byteArrayOf(0xEE.toByte()) + plain16Bytes + byteArrayOf('a'.code.toByte())
    private val eeFakeTlsBytes = byteArrayOf(0xEE.toByte()) + plain16Bytes + "example.com".toByteArray(Charsets.UTF_8)

    private fun ByteArray.toLowerHex(): String = joinToString("") { "%02x".format(it) }
    private fun ByteArray.toUpperHex(): String = joinToString("") { "%02X".format(it) }

    @Test
    fun acceptsRealWorldMtprotoSecrets() {
        // Standard 16-byte hex secret (32 chars)
        assertTrue(MtprotoSecretUtils.isValidSecret("0123456789abcdef0123456789abcdef"))

        // Random-padding 17-byte dd hex secret (34 chars)
        assertTrue(MtprotoSecretUtils.isValidSecret("dd000102030405060708090a0b0c0d0e0f"))

        // Fake-TLS ee hex secret for domain "google.com" (1 + 16 + 10 = 27 bytes = 54 hex chars)
        assertTrue(MtprotoSecretUtils.isValidSecret("ee000102030405060708090a0b0c0d0e0f676f6f676c652e636f6d"))

        // Fake-TLS Base64URL secret (0xee + 16 zero bytes + "cloudflare.com"), starts with '7'
        assertTrue(MtprotoSecretUtils.isValidSecret("7gAAAAAAAAAAAAAAAAAAAABjbG91ZGZsYXJlLmNvbQ"))
    }

    @Test
    fun acceptsValidHexSecrets() {
        // 16-byte plain hex (32 chars), lower & upper case, with whitespace
        assertTrue(MtprotoSecretUtils.isValidSecret(plain16Bytes.toLowerHex()))
        assertTrue(MtprotoSecretUtils.isValidSecret("  ${plain16Bytes.toUpperHex()}  "))

        // 17-byte dd random padding hex (34 chars), lower & upper case
        assertTrue(MtprotoSecretUtils.isValidSecret(dd17Bytes.toLowerHex()))
        assertTrue(MtprotoSecretUtils.isValidSecret(dd17Bytes.toUpperHex()))

        // 18..199-byte ee fake-TLS hex (variable length, from 18-byte lower bound up to 199-byte upper bound)
        assertEquals(18, minEeFakeTlsBytes.size)
        assertTrue(MtprotoSecretUtils.isValidSecret(minEeFakeTlsBytes.toLowerHex()))
        assertTrue(MtprotoSecretUtils.isValidSecret(minEeFakeTlsBytes.toUpperHex()))
        assertTrue(MtprotoSecretUtils.isValidSecret(eeFakeTlsBytes.toLowerHex()))
        assertTrue(MtprotoSecretUtils.isValidSecret(eeFakeTlsBytes.toUpperHex()))

        // Max allowed length: 17 + 182 = 199 bytes
        val maxEeBytes = byteArrayOf(0xEE.toByte()) + plain16Bytes + ByteArray(MtprotoSecretUtils.MAX_DOMAIN_LENGTH) { 'a'.code.toByte() }
        assertEquals(MtprotoSecretUtils.MAX_SECRET_BYTES, maxEeBytes.size)
        assertTrue(MtprotoSecretUtils.isValidSecret(maxEeBytes.toLowerHex()))
    }

    @Test
    fun acceptsValidBase64AndBase64UrlSecrets() {
        val samples = listOf(plain16Bytes, dd17Bytes, minEeFakeTlsBytes, eeFakeTlsBytes)
        for (raw in samples) {
            val expectedHex = raw.toLowerHex()

            // Base64URL without padding (most common modern Telegram fake-TLS secret format, e.g. starts with '7')
            val b64UrlNoPad = Base64.getUrlEncoder().withoutPadding().encodeToString(raw)
            assertTrue("Expected valid Base64URL (no pad): $b64UrlNoPad", MtprotoSecretUtils.isValidSecret(b64UrlNoPad))
            assertEquals(expectedHex, MtprotoSecretUtils.toHexSecret(b64UrlNoPad))

            // Base64URL with padding
            val b64UrlPad = Base64.getUrlEncoder().encodeToString(raw)
            assertTrue("Expected valid Base64URL (padded): $b64UrlPad", MtprotoSecretUtils.isValidSecret(b64UrlPad))
            assertEquals(expectedHex, MtprotoSecretUtils.toHexSecret(b64UrlPad))

            // Standard Base64 with padding
            val b64StdPad = Base64.getEncoder().encodeToString(raw)
            assertTrue("Expected valid Base64 (padded): $b64StdPad", MtprotoSecretUtils.isValidSecret(b64StdPad))
            assertEquals(expectedHex, MtprotoSecretUtils.toHexSecret(b64StdPad))
        }
    }

    @Test
    fun convertsValidSecretsToCanonicalLowercaseHexForTdlib() {
        // Uppercase hex with surrounding whitespace -> trimmed lowercase hex
        assertEquals(
            plain16Bytes.toLowerHex(),
            MtprotoSecretUtils.toHexSecret("  ${plain16Bytes.toUpperHex()}  ")
        )
        assertEquals(
            dd17Bytes.toLowerHex(),
            MtprotoSecretUtils.toHexSecret(dd17Bytes.toUpperHex())
        )

        // Real-world Base64URL Fake-TLS secret -> canonical lowercase hex (0xee + 16 zero bytes + "cloudflare.com")
        val expectedCloudflareHex =
            "ee00000000000000000000000000000000" + "cloudflare.com".toByteArray(Charsets.UTF_8).toLowerHex()
        assertEquals(
            expectedCloudflareHex,
            MtprotoSecretUtils.toHexSecret("  7gAAAAAAAAAAAAAAAAAAAABjbG91ZGZsYXJlLmNvbQ  ")
        )

        // Standard Base64 containing '+' and '/' -> canonical lowercase hex
        val plusSlashBytes = byteArrayOf(0xEE.toByte()) + ByteArray(16) { 0xFB.toByte() } + "a".toByteArray(Charsets.UTF_8)
        val stdB64 = Base64.getEncoder().encodeToString(plusSlashBytes)
        assertTrue(stdB64.contains('+') || stdB64.contains('/'))
        assertEquals(plusSlashBytes.toLowerHex(), MtprotoSecretUtils.toHexSecret(stdB64))

        // Invalid secrets return null
        assertNull(MtprotoSecretUtils.toHexSecret(""))
        assertNull(MtprotoSecretUtils.toHexSecret("0123456789abcdef01234567"))
        assertNull(MtprotoSecretUtils.toHexSecret("zzzzzzzzzzzzzzzzzzzzzz"))
        assertNull(MtprotoSecretUtils.toHexSecret("not!valid@secret#1234567890"))
    }

    @Test
    fun rejectsInvalidSecretsAndMatchesTdlibNoFallbackRule() {
        // Empty / blank / bare prefix
        assertFalse(MtprotoSecretUtils.isValidSecret(""))
        assertFalse(MtprotoSecretUtils.isValidSecret("   "))
        assertFalse(MtprotoSecretUtils.isValidSecret("dd"))
        assertFalse(MtprotoSecretUtils.isValidSecret("ee"))

        // Too short (< 16 bytes)
        assertFalse(MtprotoSecretUtils.isValidSecret(ByteArray(15) { 0x11 }.toLowerHex()))

        // 17 bytes without 0xdd prefix
        assertFalse(MtprotoSecretUtils.isValidSecret((byteArrayOf(0xAA.toByte()) + plain16Bytes).toLowerHex()))
        assertFalse(MtprotoSecretUtils.isValidSecret((byteArrayOf(0xEE.toByte()) + plain16Bytes).toLowerHex()))

        // 18+ bytes without 0xee prefix (including 18-byte lower bound with 0xdd or arbitrary byte, and 32-byte plain)
        assertFalse(MtprotoSecretUtils.isValidSecret((dd17Bytes + byteArrayOf('a'.code.toByte())).toLowerHex()))
        assertFalse(MtprotoSecretUtils.isValidSecret(ByteArray(18) { 0x11 }.toLowerHex()))
        assertFalse(MtprotoSecretUtils.isValidSecret(ByteArray(32) { 0x11 }.toLowerHex()))

        // Exceeds max allowed length (200 bytes > 199 bytes)
        val tooLongEe = byteArrayOf(0xEE.toByte()) + plain16Bytes + ByteArray(MtprotoSecretUtils.MAX_DOMAIN_LENGTH + 1) { 'a'.code.toByte() }
        assertFalse(MtprotoSecretUtils.isValidSecret(tooLongEe.toLowerHex()))

        // Hex/Base64 ambiguity: 24 valid hex chars decode as 12 bytes in hex (invalid).
        // Even though 24 chars could also decode as 18 bytes in Base64, TDLib does NOT fall back to Base64 once hex succeeds.
        assertFalse(MtprotoSecretUtils.isValidSecret("0123456789abcdef01234567"))

        // Non-zero trailing Base64 padding bits (22 'z' chars -> last 6-bit value 51 has non-zero low 4 bits)
        assertFalse(MtprotoSecretUtils.isValidSecret("zzzzzzzzzzzzzzzzzzzzzz"))

        // Non-hex / non-base64 characters
        assertFalse(MtprotoSecretUtils.isValidSecret("not!valid@secret#1234567890"))
    }

    @Test
    fun parsesProxyUrlPreservingBase64PaddingPlusAndUnicode() {
        val paddedSecret = Base64.getEncoder().encodeToString(plain16Bytes) // ends with "=="
        val url = "https://t.me/proxy?server=proxy.example.com&port=443&secret=$paddedSecret#frag"
        val params = MtprotoSecretUtils.parseProxyQueryParams(url)

        assertEquals("proxy.example.com", params["server"])
        assertEquals("443", params["port"])
        assertEquals(paddedSecret, params["secret"])

        // Percent-encoded characters and literal '+' should both decode cleanly
        val plusSecret = "7g+abc/def=="
        val encodedUrl = "https://t.me/proxy?server=1.2.3.4&port=8443&secret=7g+abc%2Fdef%3D%3D"
        val encodedParams = MtprotoSecretUtils.parseProxyQueryParams(encodedUrl)
        assertEquals(plusSecret, encodedParams["secret"])

        // Non-BMP characters (surrogate pairs) mixed with percent-encoding should stay intact
        val unicodeParams = MtprotoSecretUtils.parseProxyQueryParams("https://t.me/proxy?tag=🚀%20中文")
        assertEquals("🚀 中文", unicodeParams["tag"])

        // URL without query should safely return empty map
        assertTrue(MtprotoSecretUtils.parseProxyQueryParams("https://t.me/proxy").isEmpty())
        assertTrue(MtprotoSecretUtils.parseProxyQueryParams("null").isEmpty())
    }

    @Test
    fun rejectsMalformedPercentEscapesInProxyUrl() {
        // Incomplete or non-hex percent escapes should reject the malformed parameter without breaking valid ones
        val params = MtprotoSecretUtils.parseProxyQueryParams(
            "https://t.me/proxy?server=proxy.example.com&port=443&secret=7g%G1&bad1=abc%&bad2=abc%2&%G1=ignored"
        )
        assertEquals("proxy.example.com", params["server"])
        assertEquals("443", params["port"])
        assertNull(params["secret"])
        assertNull(params["bad1"])
        assertNull(params["bad2"])
        assertEquals(2, params.size)

        // Malformed later duplicate parameter clears earlier value instead of silently keeping stale data
        val dupParams = MtprotoSecretUtils.parseProxyQueryParams(
            "https://t.me/proxy?server=proxy.example.com&secret=0123456789abcdef0123456789abcdef&secret=bad%2Z"
        )
        assertEquals("proxy.example.com", dupParams["server"])
        assertNull(dupParams["secret"])

        // Lowercase hex percent escapes remain supported
        val lowerHexParams = MtprotoSecretUtils.parseProxyQueryParams(
            "https://t.me/proxy?secret=7g+abc%2fdef%3d%3d"
        )
        assertEquals("7g+abc/def==", lowerHexParams["secret"])
    }
}
