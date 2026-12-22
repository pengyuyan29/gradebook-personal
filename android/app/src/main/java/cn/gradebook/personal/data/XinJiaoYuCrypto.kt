package cn.gradebook.personal.data

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

/**
 * 新教育智能平台（xinjiaoyu.com）前端协议加解密与请求签名工具：
 * - AES-256-ECB / PKCS7(PKCS5) + Base64（UTF-8 32 字节密钥）
 * - MD5 小写 32 位十六进制摘要
 * - 13 位毫秒时间戳 + 10 位随机字母数字构成 clientSessionId
 */
object XinJiaoYuCrypto {
    const val AES_KEY = "6f0c5ba452b24fa28989e9524d77407a"
    const val CLIENT_TYPE = "front"
    private const val SESSION_CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789"
    private val random = SecureRandom()

    fun generateClientSessionId(nowMs: Long = System.currentTimeMillis()): String {
        val sb = StringBuilder(23).append(nowMs)
        repeat(10) { sb.append(SESSION_CHARS[random.nextInt(SESSION_CHARS.length)]) }
        return sb.toString()
    }

    fun aesEncrypt(plainText: String, key: String = AES_KEY): String {
        val cipher = Cipher.getInstance("AES/ECB/PKCS5Padding")
        val secret = SecretKeySpec(key.toByteArray(Charsets.UTF_8), "AES")
        cipher.init(Cipher.ENCRYPT_MODE, secret)
        val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        return Base64.getEncoder().encodeToString(encrypted).replace(Regex("[\r\n]"), "")
    }

    fun aesDecrypt(base64Cipher: String, key: String = AES_KEY): String {
        val cleaned = base64Cipher.trim().replace(Regex("[\r\n]"), "")
        if (cleaned.startsWith("http")) return cleaned
        val cipher = Cipher.getInstance("AES/ECB/PKCS5Padding")
        val secret = SecretKeySpec(key.toByteArray(Charsets.UTF_8), "AES")
        cipher.init(Cipher.DECRYPT_MODE, secret)
        val decoded = Base64.getDecoder().decode(cleaned)
        return String(cipher.doFinal(decoded), Charsets.UTF_8)
    }

    fun md5Hex(input: String): String {
        val digest = MessageDigest.getInstance("MD5").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun safeCodeSign(clientSessionId: String, timestampMs: Long): String =
        md5Hex(CLIENT_TYPE + clientSessionId + timestampMs)

    fun requestHeaderSign(safeCode: String, timestampMs: Long, clientSessionId: String): String =
        md5Hex(safeCode + timestampMs + clientSessionId + CLIENT_TYPE)

    fun smsSendSign(safeCode: String, phone: String, timestampMs: Long): String =
        md5Hex(safeCode + phone + timestampMs)

    fun smsLoginSign(safeCode: String, phone: String, smsCode: String, timestampMs: Long): String =
        md5Hex(safeCode + phone + smsCode + timestampMs)
}
