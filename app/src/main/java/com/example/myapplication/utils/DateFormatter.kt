package com.example.myapplication.utils

import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

object DateFormatter {
    private val zoneId = ZoneId.systemDefault()
    private val locale = Locale("es", "ES")

    /**
     * Parsea una fecha tolerando tanto el estándar ISO-8601 estricto (Instant, ej: "2026-10-11T12:00:00Z")
     * como cadenas extendidas con zona horaria regional (ZonedDateTime, ej: "...[America/Bogota]").
     * Previene fallos ante discrepancias de serialización en servicios externos o Webhooks.
     */
    private fun parseDate(isoString: String): ZonedDateTime {
        return try {
            ZonedDateTime.parse(isoString)
        } catch (e: Exception) {
            Instant.parse(isoString).atZone(zoneId)
        }
    }

    /**
     * Devuelve la fecha formateada como "Mar, 6:30 PM".
     * Ideal para tarjetas de clase.
     */
    fun formatToDayTime(isoString: String): String {
        return try {
            val dateTime = parseDate(isoString)
            val formatter = DateTimeFormatter.ofPattern("EEE, h:mm a", locale)
            dateTime.format(formatter).replaceFirstChar { it.uppercase() }
        } catch (e: Exception) {
            isoString // Fallback si no es ISO válido
        }
    }

    /**
     * Devuelve la fecha formateada en partes para el ScheduleClassAdapter.
     * Ejemplo: "6:30" y "PM".
     */
    fun formatToTimeParts(isoString: String): Pair<String, String> {
        return try {
            val dateTime = parseDate(isoString)
            val time = dateTime.format(DateTimeFormatter.ofPattern("h:mm", locale))
            val period = dateTime.format(DateTimeFormatter.ofPattern("a", locale))
            Pair(time, period)
        } catch (e: Exception) {
            val parts = isoString.substringAfter(" ").split(" ")
            Pair(parts.getOrElse(0) { "" }, parts.getOrElse(1) { "" })
        }
    }

    /**
     * Devuelve el día abreviado como "Lun", "Mar" para el filtro del ScheduleFragment.
     */
    fun getShortDayOfWeek(isoString: String): String {
        return try {
            val dateTime = parseDate(isoString)
            val dayStr = dateTime.format(DateTimeFormatter.ofPattern("EEE", locale))
            
            // Reemplazamos acentos típicos de Locale(es) para el filtrado, o usamos la inicial mayúscula
            val day = dayStr.replaceFirstChar { it.uppercase() }
            when (day) {
                "Sáb.", "Sáb", "Sab", "Sab." -> "Sáb"
                "Mié.", "Mié", "Mie", "Mie." -> "Mié"
                "Lun.", "Lun" -> "Lun"
                "Mar.", "Mar" -> "Mar"
                "Jue.", "Jue" -> "Jue"
                "Vie.", "Vie" -> "Vie"
                "Dom.", "Dom" -> "Dom"
                else -> day.replace(".", "")
            }
        } catch (e: Exception) {
            ""
        }
    }

    /**
     * Convierte una fecha ISO-8601 (UTC o con zona) a milisegundos desde época (epoch).
     * Usado por [com.example.myapplication.workers.ClassReminderScheduler] para calcular
     * el retardo de los recordatorios.
     *
     * @return Milisegundos epoch, o null si la cadena no es una fecha válida.
     */
    fun parseToEpochMillis(isoString: String): Long? {
        if (isoString.isBlank()) return null
        return try {
            parseDate(isoString).toInstant().toEpochMilli()
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Devuelve la fecha formateada para el historial de reservas.
     * Ejemplo: "Lun, 14 de oct • 7:00 AM".
     */
    fun formatToDateSchedule(isoString: String): String {
        return try {
            val dateTime = parseDate(isoString)
            val formatter = DateTimeFormatter.ofPattern("EEE, d 'de' MMM • h:mm a", locale)
            dateTime.format(formatter).replaceFirstChar { it.uppercase() }
        } catch (e: Exception) {
            formatToDayTime(isoString)
        }
    }

    /**
     * Devuelve un Timestamp de Firestore formateado como fecha y hora local.
     * Ejemplo: "14 de oct, 7:05 AM".
     */
    fun formatTimestamp(timestamp: com.google.firebase.Timestamp?): String {
        if (timestamp == null) return ""
        return try {
            val zdt = timestamp.toDate().toInstant().atZone(zoneId)
            val formatter = DateTimeFormatter.ofPattern("d 'de' MMM, h:mm a", locale)
            zdt.format(formatter)
        } catch (e: Exception) {
            ""
        }
    }
}
