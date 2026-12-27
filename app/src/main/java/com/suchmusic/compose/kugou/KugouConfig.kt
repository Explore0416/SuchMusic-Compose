package com.suchmusic.compose.kugou

import com.suchmusic.compose.model.Source

/** 酷狗平台变体：概念版（lite / 3116）与标准版（1005）。参数参考 MakcRe/KuGouMusicApi 最新版。 */
enum class KugouPlatform(val code: String, val label: String) {
    Lite("lite", "酷狗概念版"),
    Standard("standard", "酷狗音乐");

    val source: Source get() = if (this == Lite) Source.Kugou else Source.KugouStd

    companion object {
        fun fromCode(code: String?): KugouPlatform = entries.firstOrNull { it.code == code } ?: Lite
    }
}

/**
 * 酷狗接口常量（对齐 MakcRe/KuGouMusicApi `util/config.json` 与 `util/helper.js`）。
 *
 * - Web 接口（扫码登录）：`webSecret` 盐；
 * - Android 接口（gateway 取链、榜单、推荐、歌词）：`androidSecret` 盐，分平台；
 * - 取链 `key`：`keySalt` 分平台。
 */
object KugouConfig {

    const val WEB_SECRET = "NVPh5oo715z5DIWAeQlhMDsWXXQV4hwt"
    const val ANDROID_SECRET_LITE = "LnT6xpN3khm36zse0QzvmgTZ3waWdRSA"
    const val ANDROID_SECRET_STANDARD = "OIlwieks28dk2k092lksi2UIkp"

    const val KEY_SALT_LITE = "185672dd44712f60bb1736df5a377e82"
    const val KEY_SALT_STANDARD = "57ae12eb6890223e355ccfcb74edf70d"

    const val LITE_APPID = 3116
    const val STANDARD_APPID = 1005

    const val LITE_CLIENTVER = 11440
    const val STANDARD_CLIENTVER = 20489

    const val SRC_APPID = 2919

    const val WEB_UA = "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36"
    const val ANDROID_UA = "Android15-1070-11083-46-0-DiscoveryDRADProtocol-wifi"
    const val MOBILE_UA = "Mozilla/5.0 (Linux; Android 13; M2012K11AC) AppleWebKit/537.36 " +
        "(KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"

    const val LITE_RSA_PEM =
        "-----BEGIN PUBLIC KEY-----\n" +
            "MIGfMA0GCSqGSIb3DQEBAQUAA4GNADCBiQKBgQDECi0Np2UR87scwrvTr72L6oO01rBbbBPriSDFPxr3Z5syug0O24QyQO8bg27+0+4kBzTBTBOZ/WWU0WryL1JSXRTXLgFVxtzIY41Pe7lPOgsfTCn5kZcvKhYKJesKnnJDNr5/abvTGf+rHG3YRwsCHcQ08/q6ifSioBszvb3QiwIDAQAB\n" +
            "-----END PUBLIC KEY-----"

    const val STANDARD_RSA_PEM =
        "-----BEGIN PUBLIC KEY-----\n" +
            "MIGfMA0GCSqGSIb3DQEBAQUAA4GNADCBiQKBgQDIAG7QOELSYoIJvTFJhMpe1s/gbjDJX51HBNnEl5HXqTW6lQ7LC8jr9fWZTwusknp+sVGzwd40MwP6U5yDE27M/X1+UR4tvOGOqp94TJtQ1EPnWGWXngpeIW5GxoQGao1rmYWAu6oi1z9XkChrsUdC6DJE5E221wf/4WLFxwAtRQIDAQAB\n" +
            "-----END PUBLIC KEY-----"

    val ANDROID_COMMON_HEADERS = mapOf(
        "kg-rc" to "1",
        "kg-thash" to "5d816a0",
        "kg-rec" to "1",
        "kg-rf" to "B9EDA08A64250DEFFBCADDEE00F8F25F",
    )

    const val GATEWAY = "https://gateway.kugou.com"
    const val REGISTER_URL = "https://userservice.kugou.com/risk/v2/r_register_dev"
    const val LOGIN_HOST = "https://login-user.kugou.com"
    const val QR_BASE = "https://h5.kugou.com/apps/loginQRCode/html/index.html"

    fun appidOf(p: KugouPlatform): Int = if (p == KugouPlatform.Lite) LITE_APPID else STANDARD_APPID
    fun clientverOf(p: KugouPlatform): String = if (p == KugouPlatform.Lite) "11440" else "20489"
    fun loginClientverOf(p: KugouPlatform): Int = if (p == KugouPlatform.Lite) LITE_CLIENTVER else STANDARD_CLIENTVER
    fun androidSaltOf(p: KugouPlatform): String =
        if (p == KugouPlatform.Lite) ANDROID_SECRET_LITE else ANDROID_SECRET_STANDARD

    fun keySaltOf(p: KugouPlatform): String =
        if (p == KugouPlatform.Lite) KEY_SALT_LITE else KEY_SALT_STANDARD

    fun rsaPemOf(p: KugouPlatform): String =
        if (p == KugouPlatform.Lite) LITE_RSA_PEM else STANDARD_RSA_PEM

    fun playPageIdOf(p: KugouPlatform): Int = if (p == KugouPlatform.Lite) 967177915 else 151369488
    fun playPidOf(p: KugouPlatform): Int = if (p == KugouPlatform.Lite) 411 else 2
    fun playPpageIdOf(p: KugouPlatform): String =
        if (p == KugouPlatform.Lite) "356753938,823673182,967485191" else "463467626,350369493,788954147"

    fun qrTxtOf(p: KugouPlatform): String = "$QR_BASE?appid=${appidOf(p)}&"
}
