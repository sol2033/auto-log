package com.carlog.data.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Правила проверки файла перед восстановлением (1.5.0) */
class RestoreCheckTest {

    private val current = 29

    @Test
    fun `заголовок SQLite узнаётся, фото и короткий файл — нет`() {
        assertTrue(RestoreCheck.isSqliteHeader("SQLite format 3\u0000rest".toByteArray(Charsets.US_ASCII)))
        assertFalse(RestoreCheck.isSqliteHeader(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())))
        assertFalse(RestoreCheck.isSqliteHeader("SQLite".toByteArray()))
    }

    @Test
    fun `своя база той же версии принимается`() {
        assertNull(RestoreCheck.verdict(current, hasCarsTable = true, integrityOk = true, currentVersion = current, identityMatches = true))
    }

    @Test
    fun `старая поддерживаемая версия принимается — её доведёт миграция`() {
        assertNull(RestoreCheck.verdict(RestoreCheck.MIN_SUPPORTED_VERSION, true, true, current))
    }

    @Test
    fun `граничные версии`() {
        assertEquals(RestoreRejection.TOO_OLD, RestoreCheck.verdict(RestoreCheck.MIN_SUPPORTED_VERSION - 1, true, true, current))
        assertEquals(RestoreRejection.TOO_NEW, RestoreCheck.verdict(current + 1, true, true, current))
    }

    @Test
    fun `чужая база и база с чужой схемой той же версии отклоняются`() {
        assertEquals(RestoreRejection.NOT_CAR_LOG, RestoreCheck.verdict(current, hasCarsTable = false, integrityOk = true, currentVersion = current))
        assertEquals(RestoreRejection.NOT_CAR_LOG, RestoreCheck.verdict(current, true, true, current, identityMatches = false))
    }

    @Test
    fun `повреждение важнее остальных причин`() {
        assertEquals(RestoreRejection.CORRUPT, RestoreCheck.verdict(current + 5, hasCarsTable = false, integrityOk = false, currentVersion = current))
    }

    @Test
    fun `хеш схемы не сравнивается, если его не удалось прочитать`() {
        assertNull(RestoreCheck.verdict(current, true, true, current, identityMatches = null))
    }
}
