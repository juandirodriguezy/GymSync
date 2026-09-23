package com.example.myapplication.util

import android.content.Intent
import android.provider.CalendarContract
import java.util.Calendar
import java.util.Locale

/**
 * Helper para crear eventos en el calendario del dispositivo.
 *
 * Usa CalendarContract.Events (Android Intent), que abre la app de
 * calendario del usuario (Google Calendar, Samsung Calendar, Outlook, etc.)
 * con los datos pre-llenados. El usuario confirma con un tap.
 *
 * Funciona para TODOS los usuarios sin importar cómo se autenticaron.
 */
object CalendarHelper {

    /**
     * Crea un Intent pre-llenado para agregar una clase al calendario.
     *
     * @param className Nombre de la clase (ej: "Yoga")
     * @param instructor Nombre del instructor
     * @param schedule Horario (ej: "Lun-Mié-Vie 8:00 AM")
     * @return Intent listo para lanzar con startActivity()
     */
    fun createClassCalendarIntent(
        className: String,
        instructor: String,
        schedule: String
    ): Intent {
        // Calcular la próxima ocurrencia de la clase
        val (startMillis, endMillis) = calculateNextOccurrence(schedule)

        return Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.Events.TITLE, "🏋️ $className — BodyFit")
            putExtra(
                CalendarContract.Events.DESCRIPTION,
                "Clase de $className con $instructor\nReservado desde GymSync"
            )
            putExtra(CalendarContract.Events.EVENT_LOCATION, "Gimnasio BodyFit")
            putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startMillis)
            putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endMillis)
            putExtra(CalendarContract.Events.AVAILABILITY, CalendarContract.Events.AVAILABILITY_BUSY)
        }
    }

    /**
     * Calcula la próxima fecha/hora de una clase basándose en su horario.
     *
     * @param schedule Formato: "Lun-Mié-Vie 7:00 AM" o "Mar-Jue 6:30 PM"
     * @return Par (startMillis, endMillis) — la clase dura 1 hora por defecto
     */
    private fun calculateNextOccurrence(schedule: String): Pair<Long, Long> {
        val calendar = Calendar.getInstance()

        try {
            // Extraer la hora del schedule (última parte)
            val parts = schedule.split(" ")
            val timePart = parts.dropWhile { !it.contains(":") }.take(2)
            val timeStr = timePart.joinToString(" ") // "7:00 AM" o "6:30 PM"

            // Extraer los días
            val daysPart = parts.takeWhile { !it.contains(":") }.joinToString(" ")
            val dayAbbreviations = daysPart.split("-").map { it.trim() }
            val targetDays = dayAbbreviations.mapNotNull { dayToCalendarDay(it) }

            // Parsear hora y minutos
            val hourMinute = timeStr.replace("AM", "").replace("PM", "").trim()
            val isPM = timeStr.uppercase(Locale.ROOT).contains("PM")
            val hourMinParts = hourMinute.split(":")
            var hour = hourMinParts[0].trim().toIntOrNull() ?: 7
            val minute = hourMinParts.getOrNull(1)?.trim()?.toIntOrNull() ?: 0

            // Convertir a 24h
            if (isPM && hour != 12) hour += 12
            if (!isPM && hour == 12) hour = 0

            // Buscar el próximo día que coincida (hoy o futuro)
            val today = calendar.get(Calendar.DAY_OF_WEEK)
            var daysAhead = 0

            if (targetDays.isNotEmpty()) {
                // Encontrar cuántos días faltan para el próximo día válido
                daysAhead = (0..6).firstOrNull { offset ->
                    val futureDay = ((today - 1 + offset) % 7) + 1
                    futureDay in targetDays
                } ?: 0
            }

            calendar.add(Calendar.DAY_OF_YEAR, daysAhead)
            calendar.set(Calendar.HOUR_OF_DAY, hour)
            calendar.set(Calendar.MINUTE, minute)
            calendar.set(Calendar.SECOND, 0)
            calendar.set(Calendar.MILLISECOND, 0)

            // Si el resultado es en el pasado (hoy pero ya pasó la hora), avanzar una semana
            if (calendar.timeInMillis < System.currentTimeMillis()) {
                calendar.add(Calendar.WEEK_OF_YEAR, 1)
            }
        } catch (_: Exception) {
            // Si falla el parsing, usar mañana a las 7AM como fallback
            calendar.add(Calendar.DAY_OF_YEAR, 1)
            calendar.set(Calendar.HOUR_OF_DAY, 7)
            calendar.set(Calendar.MINUTE, 0)
            calendar.set(Calendar.SECOND, 0)
        }

        val startMillis = calendar.timeInMillis
        val endMillis = startMillis + 60 * 60 * 1000 // 1 hora de duración

        return Pair(startMillis, endMillis)
    }

    /**
     * Convierte abreviatura de día en español al valor de Calendar.
     */
    private fun dayToCalendarDay(day: String): Int? {
        return when (day.trim().lowercase(Locale.ROOT)) {
            "lun" -> Calendar.MONDAY
            "mar" -> Calendar.TUESDAY
            "mié", "mie" -> Calendar.WEDNESDAY
            "jue" -> Calendar.THURSDAY
            "vie" -> Calendar.FRIDAY
            "sáb", "sab" -> Calendar.SATURDAY
            "dom" -> Calendar.SUNDAY
            else -> null
        }
    }
}
