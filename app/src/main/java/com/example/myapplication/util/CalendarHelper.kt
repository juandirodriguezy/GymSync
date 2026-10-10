package com.example.myapplication.util

import android.content.Intent
import android.provider.CalendarContract
import java.time.Instant

/**
 * Helper para crear eventos en el calendario del dispositivo.
 */
object CalendarHelper {

    /**
     * Crea un Intent pre-llenado para agregar una clase al calendario.
     *
     * @param className Nombre de la clase (ej: "Yoga")
     * @param instructor Nombre del instructor
     * @param startTime Horario en formato ISO-8601
     * @return Intent listo para lanzar con startActivity()
     */
    fun createClassCalendarIntent(
        className: String,
        instructor: String,
        startTime: String
    ): Intent {
        val startMillis = try {
            Instant.parse(startTime).toEpochMilli()
        } catch (e: Exception) {
            System.currentTimeMillis() + 24 * 60 * 60 * 1000 // Mañana como fallback
        }
        val endMillis = startMillis + 60 * 60 * 1000 // 1 hora de duración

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
}
