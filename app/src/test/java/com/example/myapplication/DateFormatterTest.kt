package com.example.myapplication

import com.example.myapplication.utils.DateFormatter
import org.junit.Assert.*
import org.junit.Test

/**
 * Pruebas unitarias para [DateFormatter].
 * Valida la robustez ante diferentes formatos de fecha (ISO-8601 UTC estricto,
 * zonas horarias regionales, marcas vacías o malformadas).
 */
class DateFormatterTest {

    @Test
    fun parseToEpochMillis_validUtcIsoString_returnsCorrectEpoch() {
        // 2026-10-14T12:00:00Z en epoch millis es 1791979200000L
        val isoUtc = "2026-10-14T12:00:00Z"
        val epoch = DateFormatter.parseToEpochMillis(isoUtc)

        assertNotNull("El epoch no debe ser nulo para una fecha ISO válida", epoch)
        assertEquals(1791979200000L, epoch)
    }

    @Test
    fun parseToEpochMillis_emptyOrBlankString_returnsNullSafely() {
        assertNull(DateFormatter.parseToEpochMillis(""))
        assertNull(DateFormatter.parseToEpochMillis("   "))
    }

    @Test
    fun parseToEpochMillis_malformedString_returnsNullSafely() {
        assertNull(DateFormatter.parseToEpochMillis("fecha-invalida-123"))
    }

    @Test
    fun formatToDayTime_validIsoString_returnsFormattedDayTime() {
        val isoUtc = "2026-10-14T12:00:00Z"
        val result = DateFormatter.formatToDayTime(isoUtc)

        assertNotNull(result)
        assertTrue("El resultado no debe estar vacío", result.isNotBlank())
        // La primera letra debe estar en mayúscula (ej: "Mié, ...")
        assertTrue("La primera letra debe estar en mayúscula", result[0].isUpperCase())
    }

    @Test
    fun formatToDayTime_invalidString_returnsFallbackStringWithoutCrash() {
        val invalid = "Clase Mañana 8am"
        val result = DateFormatter.formatToDayTime(invalid)
        assertEquals("Debe retornar la cadena original ante error de parseo", invalid, result)
    }

    @Test
    fun formatToTimeParts_validIsoString_splitsTimeAndPeriod() {
        val isoUtc = "2026-10-14T12:00:00Z"
        val (time, period) = DateFormatter.formatToTimeParts(isoUtc)

        assertNotNull(time)
        assertNotNull(period)
        assertTrue("El tiempo debe contener ':'", time.contains(":"))
        assertTrue("El período no debe estar vacío", period.isNotBlank())
        // En español Java CLDR produce "a. m." / "p. m." o "AM" / "PM"
        assertTrue(
            "El período debe indicar meridiano (AM/PM o a. m./p. m.)",
            period.contains("m", ignoreCase = true)
        )
    }

    @Test
    fun getShortDayOfWeek_validIsoString_returnsThreeLetterSpanishDay() {
        // 2026-10-14 es Miércoles
        val isoUtc = "2026-10-14T12:00:00Z"
        val shortDay = DateFormatter.getShortDayOfWeek(isoUtc)

        // Puede ser Mié o Mie según la normalización del DateFormatter
        assertTrue("Debe retornar abreviatura de miércoles", shortDay.startsWith("Mi", ignoreCase = true))
    }

    @Test
    fun getShortDayOfWeek_invalidString_returnsEmptyString() {
        val shortDay = DateFormatter.getShortDayOfWeek("cadena_invalida")
        assertEquals("", shortDay)
    }

    @Test
    fun formatToDateSchedule_validIsoString_formatsScheduleCardDate() {
        val isoUtc = "2026-10-14T12:00:00Z"
        val result = DateFormatter.formatToDateSchedule(isoUtc)

        assertNotNull(result)
        assertTrue("Debe contener el separador •", result.contains("•"))
    }
}
