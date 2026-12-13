/*
 * Copyright (c) 2025 gohj99. Lorem ipsum dolor sit amet, consectetur adipiscing elit.
 * Morbi non lorem porttitor neque feugiat blandit. Ut vitae ipsum eget quam lacinia accumsan.
 * Etiam sed turpis ac ipsum condimentum fringilla. Maecenas magna.
 * Proin dapibus sapien vel ante. Aliquam erat volutpat. Pellentesque sagittis ligula eget metus.
 * Vestibulum commodo. Ut rhoncus gravida arcu.
 */

package com.gohj99.tgwear.utils

import java.io.ByteArrayOutputStream

/**
 * MTProto proxy secret validation and proxy URL parsing utilities.
 *
 * Validation rules align with TDLib's `td::mtproto::ProxySecret::from_link`:
 * 1. Decode secret as hexadecimal, Base64URL, or standard Base64 (in that order).
 * 2. Check decoded byte length and prefix:
 *    - 16 bytes: standard MTProto secret
 *    - 17 bytes starting with 0xdd: random-padding secret
 *    - 18..199 bytes starting with 0xee: Fake-TLS secret (1 + 16 + 1..182 domain bytes)
 */
object MtprotoSecretUtils {
    const val MAX_DOMAIN_LENGTH = 182
    const val MAX_SECRET_BYTES = 17 + MAX_DOMAIN_LENGTH

    private const val HEX_CHARS = "0123456789abcdef"

    private const val BASE64_URL_CHARS =
        "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"
    private const val BASE64_STD_CHARS =
        "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"

    private val BASE64_URL_TABLE = buildDecodeTable(BASE64_URL_CHARS)
    private val BASE64_STD_TABLE = buildDecodeTable(BASE64_STD_CHARS)

    fun normalizeSecret(secret: String): String = secret.trim()

    fun isValidSecret(secret: String): Boolean {
        val rawBytes = decodeSecret(secret) ?: return false
        return isValidRawSecret(rawBytes)
    }

    /**
     * Validates and encodes [secret] into canonical lowercase hexadecimal suitable for
     * `TdApi.ProxyTypeMtproto(secret)`, or returns `null` if invalid.
     */
    fun toHexSecret(secret: String): String? {
        val rawBytes = decodeSecret(secret) ?: return null
        if (!isValidRawSecret(rawBytes)) return null
        return encodeHex(rawBytes)
    }

    fun decodeSecret(secret: String): ByteArray? {
        val normalized = normalizeSecret(secret)
        if (normalized.isEmpty()) return null

        return decodeHex(normalized)
            ?: decodeBase64(normalized, isUrlSafe = true)
            ?: decodeBase64(normalized, isUrlSafe = false)
    }

    fun isValidRawSecret(rawBytes: ByteArray): Boolean {
        if (rawBytes.size > MAX_SECRET_BYTES) return false
        if (rawBytes.size == 16) return true
        val firstByte = rawBytes.firstOrNull()?.toInt()?.and(0xFF) ?: return false
        if (rawBytes.size == 17 && firstByte == 0xDD) return true
        if (rawBytes.size >= 18 && firstByte == 0xEE) return true
        return false
    }

    fun parseProxyQueryParams(url: String): Map<String, String> {
        val queryStart = url.indexOf('?')
        if (queryStart == -1 || queryStart == url.lastIndex) return emptyMap()

        val query = url.substring(queryStart + 1).substringBefore('#')
        if (query.isEmpty()) return emptyMap()

        val result = mutableMapOf<String, String>()
        for (param in query.split("&")) {
            if (param.isEmpty()) continue
            val keyValue = param.split("=", limit = 2)
            if (keyValue.size == 2) {
                val key = percentDecode(keyValue[0]) ?: continue
                if (key.isEmpty()) continue
                val value = percentDecode(keyValue[1])
                if (value == null) {
                    result.remove(key)
                    continue
                }
                result[key] = value
            }
        }
        return result
    }

    private fun percentDecode(input: String): String? {
        if (!input.contains('%')) return input
        val out = ByteArrayOutputStream(input.length)
        var textStart = 0
        var i = 0
        while (i < input.length) {
            if (input[i] == '%') {
                if (i + 2 >= input.length) return null
                val hi = hexDigitValue(input[i + 1])
                val lo = hexDigitValue(input[i + 2])
                if (hi < 0 || lo < 0) return null
                if (textStart < i) {
                    out.write(input.substring(textStart, i).toByteArray(Charsets.UTF_8))
                }
                out.write((hi shl 4) or lo)
                i += 3
                textStart = i
                continue
            }
            i++
        }
        if (textStart < input.length) {
            out.write(input.substring(textStart).toByteArray(Charsets.UTF_8))
        }
        return String(out.toByteArray(), Charsets.UTF_8)
    }

    private fun encodeHex(bytes: ByteArray): String {
        val chars = CharArray(bytes.size * 2)
        for (i in bytes.indices) {
            val value = bytes[i].toInt() and 0xFF
            chars[i * 2] = HEX_CHARS[value ushr 4]
            chars[i * 2 + 1] = HEX_CHARS[value and 0x0F]
        }
        return String(chars)
    }

    private fun decodeHex(input: String): ByteArray? {
        if (input.isEmpty() || input.length % 2 != 0) return null
        val result = ByteArray(input.length / 2)
        for (i in result.indices) {
            val hi = hexDigitValue(input[i * 2])
            val lo = hexDigitValue(input[i * 2 + 1])
            if (hi < 0 || lo < 0) return null
            result[i] = ((hi shl 4) or lo).toByte()
        }
        return result
    }

    private fun decodeBase64(input: String, isUrlSafe: Boolean): ByteArray? {
        var end = input.length
        var paddingLength = 0
        while (end > 0 && input[end - 1] == '=') {
            end--
            paddingLength++
        }
        if (end == 0 || paddingLength >= 3) return null
        if ((!isUrlSafe || paddingLength > 0) && ((end + paddingLength) and 3) != 0) return null
        if (isUrlSafe && (end and 3) == 1) return null

        val table = if (isUrlSafe) BASE64_URL_TABLE else BASE64_STD_TABLE
        val outputLength = (end / 4) * 3 + (((end and 3) + 1) / 2)
        val output = ByteArray(outputLength)

        var i = 0
        var outIndex = 0
        while (i < end) {
            val left = minOf(end - i, 4)
            var chunk = 0
            for (t in 0 until left) {
                val ch = input[i++]
                val code = ch.code
                val value = if (code < 128) table[code] else -1
                if (value < 0) return null
                chunk = chunk or (value shl ((3 - t) * 6))
            }

            output[outIndex++] = (chunk ushr 16).toByte()
            if (left == 2) {
                if ((chunk and 0xFFFF) != 0) return null
            } else {
                output[outIndex++] = (chunk ushr 8).toByte()
                if (left == 3) {
                    if ((chunk and 0xFF) != 0) return null
                } else {
                    output[outIndex++] = chunk.toByte()
                }
            }
        }
        return output
    }

    private fun hexDigitValue(ch: Char): Int = when (ch) {
        in '0'..'9' -> ch - '0'
        in 'a'..'f' -> ch - 'a' + 10
        in 'A'..'F' -> ch - 'A' + 10
        else -> -1
    }

    private fun buildDecodeTable(alphabet: String): IntArray {
        val table = IntArray(128) { -1 }
        alphabet.forEachIndexed { index, ch ->
            table[ch.code] = index
        }
        return table
    }
}
