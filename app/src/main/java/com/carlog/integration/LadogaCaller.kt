package com.carlog.integration

import android.content.Context
import android.content.pm.PackageManager
import com.carlog.BuildConfig

/**
 * Кто вправе запросить историю. Одного имени пакета мало: без установленной «Ладоги» любое
 * приложение из стороннего источника может назваться `ru.vazlab.vazlab`. Поэтому сверяем
 * ещё и сертификат подписи с отпечатками SHA-256 из `gradle.properties` (`ladoga.certSha256`).
 */
internal object LadogaCaller {
    const val PACKAGE = "ru.vazlab.vazlab"

    /**
     * Причина отказа в результате `LadogaConnectActivity` (`RESULT_CANCELED`), чтобы Ладога
     * отличала отказ от отмены пользователем. Читает `MainActivity.kt` в car_tuner.
     */
    const val EXTRA_REFUSAL = "com.carlog.ladoga.REFUSAL"
    const val REFUSAL_UNTRUSTED = "untrusted_caller"

    fun isTrusted(context: Context, callingPackage: String?): Boolean {
        if (callingPackage != PACKAGE) return false
        val digests = parseDigests(BuildConfig.LADOGA_CERT_SHA256)
        // Отпечатки не заданы — проверка только по имени пакета, как до 1.4.1.
        if (digests.isEmpty()) return true
        val pm = context.packageManager
        return digests.any { digest ->
            try {
                pm.hasSigningCertificate(PACKAGE, digest, PackageManager.CERT_INPUT_SHA256)
            } catch (_: Exception) {
                false
            }
        }
    }

    /**
     * Отпечатки через запятую, в любом регистре, двоеточия допустимы (формат `apksigner`
     * и `keytool`). Кривой отпечаток — ошибка, а не молча пропущенный пин; значение из
     * `gradle.properties` проверяет `LadogaContractTest` ещё до выпуска.
     */
    fun parseDigests(raw: String): List<ByteArray> =
        raw.split(',').map { it.replace(":", "").trim() }.filter { it.isNotEmpty() }.map { hex ->
            require(hex.length == 64 && hex.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) {
                "Некорректный SHA-256 сертификата Ладоги: $hex"
            }
            ByteArray(32) { i -> hex.substring(i * 2, i * 2 + 2).toInt(16).toByte() }
        }
}
