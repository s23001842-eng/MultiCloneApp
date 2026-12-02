package com.example.multiclone.utils

import java.nio.ByteBuffer
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

object TotpHelper {
    private const val BASE32_CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"

    fun generateTOTP(secretKey: String): String {
        return try {
            val cleanSecret = secretKey.uppercase().replace(" ", "").replace("=", "")
            val keyBytes = decodeBase32(cleanSecret)
            if (keyBytes.isEmpty()) return "INVALID"

            val timeStep = (System.currentTimeMillis() / 1000L) / 30L
            val data = ByteBuffer.allocate(8).putLong(timeStep).array()

            val mac = Mac.getInstance("HmacSHA1")
            mac.init(SecretKeySpec(keyBytes, "HmacSHA1"))
            val hash = mac.doFinal(data)

            val offset = hash[hash.size - 1].toInt() and 0x0F
            val binary = ((hash[offset].toInt() and 0x7F) shl 24) or
                         ((hash[offset + 1].toInt() and 0xFF) shl 16) or
                         ((hash[offset + 2].toInt() and 0xFF) shl 8) or
                         (hash[offset + 3].toInt() and 0xFF)

            String.format("%06d", binary % 1_000_000)
        } catch (e: Exception) {
            "ERROR"
        }
    }

    private fun decodeBase32(base32: String): ByteArray {
        var buffer = 0
        var bitsLeft = 0
        val result = mutableListOf<Byte>()
        for (c in base32) {
            val val5 = BASE32_CHARS.indexOf(c)
            if (val5 == -1) continue
            buffer = (buffer shl 5) or val5
            bitsLeft += 5
            if (bitsLeft >= 8) {
                result.add(((buffer shr (bitsLeft - 8)) and 0xFF).toByte())
                bitsLeft -= 8
            }
        }
        return result.toByteArray()
    }
}
