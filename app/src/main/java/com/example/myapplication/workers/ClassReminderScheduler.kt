package com.example.myapplication.workers

import android.content.Context
import android.util.Log
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.myapplication.data.model.Reservation
import com.example.myapplication.utils.DateFormatter
import java.util.concurrent.TimeUnit

/**
 * Programa y cancela recordatorios de clases usando WorkManager.
 *
 * - Cada reserva tiene un trabajo único `reminder_class_{classId}` (se reemplaza si cambia la hora).
 * - WorkManager persiste los trabajos en su base interna, por lo que sobreviven a reinicios.
 * - Si la reserva se crea con menos antelación que [DEFAULT_OFFSET_MILLIS], se emite un aviso inmediato.
 */
object ClassReminderScheduler {

    private const val TAG = "ClassReminderScheduler"

    /** Tag común para poder limpiar todos los recordatorios (p. ej. al cerrar sesión). */
    const val REMINDER_TAG = "class_reminder"

    /** Antelación estándar del recordatorio: 1 hora. */
    const val DEFAULT_OFFSET_MILLIS = 60 * 60 * 1000L

    private fun uniqueName(classId: Int) = "reminder_class_$classId"

    /**
     * Programa el recordatorio de una reserva.
     *
     * @param allowImmediate Si es true y faltan menos de [offsetMillis] para la clase,
     *                       se encola un aviso inmediato ("comienza en X min"). Debe ser true
     *                       solo para reservas recién creadas, para no repetir avisos en cada sync.
     */
    fun scheduleReminder(
        context: Context,
        reservation: Reservation,
        allowImmediate: Boolean,
        offsetMillis: Long = DEFAULT_OFFSET_MILLIS
    ) {
        val startMillis = DateFormatter.parseToEpochMillis(reservation.startTime) ?: return
        val now = System.currentTimeMillis()
        if (startMillis <= now) return // La clase ya comenzó

        val delay = startMillis - offsetMillis - now
        val workManager = WorkManager.getInstance(context.applicationContext)

        if (delay <= 0 && !allowImmediate) {
            // Ventana de aviso ya alcanzada en una sincronización: no repetir la alerta
            return
        }

        val request = OneTimeWorkRequestBuilder<ClassReminderWorker>()
            .setInitialDelay(delay.coerceAtLeast(0L), TimeUnit.MILLISECONDS)
            .setInputData(
                workDataOf(
                    ClassReminderWorker.KEY_CLASS_ID to reservation.classId,
                    ClassReminderWorker.KEY_CLASS_NAME to reservation.className,
                    ClassReminderWorker.KEY_INSTRUCTOR to reservation.instructor,
                    ClassReminderWorker.KEY_FORMATTED_TIME to DateFormatter.formatToDayTime(reservation.startTime),
                    ClassReminderWorker.KEY_START_MILLIS to startMillis
                )
            )
            .addTag(REMINDER_TAG)
            .build()

        workManager.enqueueUniqueWork(
            uniqueName(reservation.classId),
            ExistingWorkPolicy.REPLACE,
            request
        )
        Log.d(TAG, "Recordatorio programado classId=${reservation.classId} delay=${delay.coerceAtLeast(0L)}ms")
    }

    /** Cancela el recordatorio pendiente de una clase (reserva cancelada). */
    fun cancelReminder(context: Context, classId: Int) {
        WorkManager.getInstance(context.applicationContext).cancelUniqueWork(uniqueName(classId))
        Log.d(TAG, "Recordatorio cancelado classId=$classId")
    }

    /**
     * Sincroniza los recordatorios con la lista actual de reservas activas.
     *
     * @param reservations Reservas activas actuales.
     * @param newClassIds IDs de reservas detectadas como nuevas (permiten aviso inmediato).
     * @param removedClassIds IDs que dejaron de estar activas (se cancelan sus recordatorios).
     */
    fun syncReminders(
        context: Context,
        reservations: List<Reservation>,
        newClassIds: Set<Int>,
        removedClassIds: Set<Int>
    ) {
        removedClassIds.forEach { cancelReminder(context, it) }
        reservations.forEach { reservation ->
            scheduleReminder(
                context = context,
                reservation = reservation,
                allowImmediate = reservation.classId in newClassIds
            )
        }
    }

    /** Cancela todos los recordatorios (útil al cerrar sesión). */
    fun cancelAll(context: Context) {
        WorkManager.getInstance(context.applicationContext).cancelAllWorkByTag(REMINDER_TAG)
    }
}
