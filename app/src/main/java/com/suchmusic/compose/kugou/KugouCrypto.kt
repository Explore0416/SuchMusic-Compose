package com.suchmusic.compose.kugou

import java.security.KeyFactory
import java.security.SecureRandom
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/** 酷狗设备注册所需加解密（AES-CBC/PKCS7 与 RSA PKCS#1 v1.5）。 */
object KugouCrypto {

    private const val POOL = "1234567890ABCDEFGHIJKLMNOPQRSTUVWXYZ"
    private val random = SecureRandom()

    fun randomAlnum(length: Int): String =
        buildString(length) { repeat(length) { append(POOL[random.nextInt(POOL.length)]) } }.lowercase()

    fun md5Hex(input: String): String = KugouSign.md5Hex(input)

    /** 加密返回 `(6 位密钥, Base64 密文)`。 */
    fun playlistAesEncrypt(plainText: String): Pair<String, String> {
        val key = randomAlnum(6)
        val md5 = md5Hex(key)
        val cipherBytes = Cipher.getInstance("AES/CBC/PKCS5Padding").run {
            init(
                Cipher.ENCRYPT_MODE,
                SecretKeySpec(md5.substring(0, 16).toByteArray(Charsets.UTF_8), "AES"),
                IvParameterSpec(md5.substring(16, 32).toByteArray(Charsets.UTF_8)),
            )
            doFinal(plainText.toByteArray(Charsets.UTF_8))
        }
        return key to Base64.getEncoder().encodeToString(cipherBytes)
    }

    /** 解密响应原始字节，返回 UTF-8 字符串（调用方再解析 JSON）。 */
    fun playlistAesDecrypt(cipherBytes: ByteArray, key: String): String {
        val md5 = md5Hex(key)
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(
            Cipher.DECRYPT_MODE,
            SecretKeySpec(md5.substring(0, 16).toByteArray(Charsets.UTF_8), "AES"),
            IvParameterSpec(md5.substring(16, 32).toByteArray(Charsets.UTF_8)),
        )
        return String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
    }

    /** RSA PKCS#1 v1.5 加密 PEM（SubjectPublicKeyInfo）公钥，返回小写 hex。 */
    fun rsaPkcs1EncryptHex(plain: ByteArray, pem: String): String {
        val b64 = pem
            .replace("-----BEGIN PUBLIC KEY-----", "")
            .replace("-----END PUBLIC KEY-----", "")
            .replace(Regex("\\s+"), "")
        val der = Base64.getDecoder().decode(b64)
        val publicKey = KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(der))
        val cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding")
        cipher.init(Cipher.ENCRYPT_MODE, publicKey)
        return cipher.doFinal(plain).joinToString("") { "%02x".format(it) }
    }
}
