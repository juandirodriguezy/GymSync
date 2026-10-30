package com.example.myapplication.workers

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.myapplication.data.model.Reservation
import com.example.myapplication.utils.NotificationHelper
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * Worker en segundo plano que emite el recordatorio de una clase reservada.
 *
 * Antes de notificar, verifica en Firestore que la reserva siga activa; así se evita
 * recordar una clase que fue cancelada por el usuario o por un administrador mientras
 * la app estaba cerrada. Si no hay red (timeout), se notifica igualmente como fallback.
 */
class ClassReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val classId = inputData.getInt(KEY_CLASS_ID, -1)
        if (classId == -1) return Result.failure()

        val className = inputData.getString(KEY_CLASS_NAME).orEmpty()
        val instructor = inputData.getString(KEY_INSTRUCTOR).orEmpty()
        val formattedTime = inputData.getString(KEY_FORMATTED_TIME).orEmpty()
        val startMillis = inputData.getLong(KEY_START_MILLIS, 0L)

        // Si la clase ya comenzó (p. ej. el dispositivo estuvo apagado), no tiene sentido avisar
        val now = System.currentTimeMillis()
        if (startMillis in 1..now) {
            Log.d(TAG, "Clase $classId ya inició; recordatorio descartado")
            return Result.success()
        }

        if (!isReservationStillActive(classId)) {
            Log.d(TAG, "Reserva de clase $classId ya no está activa; recordatorio descartado")
            return Result.success()
        }

        val minutesLeft = if (startMillis > 0) {
            ((startMillis - now) / 60_000L).coerceAtLeast(0L)
        } else {
            60L
        }

        NotificationHelper.showClassReminder(
            context = applicationContext,
            classId = classId,
            className = className,
            instructor = instructor,
            formattedTime = formattedTime,
            minutesLeft = minutesLeft
        )
        Log.d(TAG, "Recordatorio emitido para clase $classId ($minutesLeft min restantes)")
        return Result.success()
    }

    /**
     * Consulta `reservations/{uid}_{classId}`.
     * @return false solo si se confirma que la reserva no existe o no está activa.
     */
    private suspend fun isReservationStillActive(classId: Int): Boolean {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return false
        val docId = Reservation.buildId(uid, classId)

        val status: String? = withTimeoutOrNull(10_000L) {
            suspendCancellableCoroutine<String?> { cont ->
                FirebaseFirestore.getInstance()
                    .collection(Reservation.COLLECTION)
                    .document(docId)
                    .get()
                    .addOnSuccessListener { doc ->
                        if (cont.isActive) cont.resume(if (doc.exists()) doc.getString("status") ?: "" else "")
                    }
                    .addOnFailureListener {
                        // Error de red/permisos: se trata como desconocido (null) para no perder el aviso
                        if (cont.isActive) cont.resume(null)
                    }
            }
        }

        return status == null || status == Reservation.STATUS_ACTIVE
    }

    companion object {
        private const val TAG = "ClassReminderWorker"
        const val KEY_CLASS_ID = "class_id"
        const val KEY_CLASS_NAME = "class_name"
        const val KEY_INSTRUCTOR = "instructor"
        const val KEY_FORMATTED_TIME = "formatted_time"
        const val KEY_START_MILLIS = "start_millis"
    }
}
