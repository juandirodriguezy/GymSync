package com.example.myapplication.data.model

import com.google.firebase.Timestamp

/**
 * Modelo de una reserva de clase de gimnasio.
 * Representa un documento en la colección `reservations/` de Firestore.
 */
data class Reservation(
    val id: String = "",
    val userId: String = "",
    val classId: Int = 0,
    val className: String = "",
    val instructor: String = "",
    val startTime: String = "",
    val reservedAt: Timestamp = Timestamp.now(),
    val status: String = STATUS_ACTIVE,
    val attendedAt: Timestamp? = null,
    val cancelledBy: String = ""
) {
    val isAttended: Boolean get() = status == STATUS_ATTENDED
    val isCancelled: Boolean get() = status == STATUS_CANCELLED
    val isCancelledByAdmin: Boolean get() = cancelledBy == CANCELLED_BY_ADMIN

    /**
     * Convierte la reserva a un Map para guardar en Firestore.
     */
    fun toMap(): Map<String, Any?> = buildMap {
        put("userId", userId)
        put("classId", classId)
        put("className", className)
        put("instructor", instructor)
        put("startTime", startTime)
        put("reservedAt", reservedAt)
        put("status", status)
        if (attendedAt != null) put("attendedAt", attendedAt)
        if (cancelledBy.isNotEmpty()) put("cancelledBy", cancelledBy)
    }

    companion object {
        const val STATUS_ACTIVE = "active"
        const val STATUS_CANCELLED = "cancelled"

        /** El administrador confirmó que el socio asistió a la clase. */
        const val STATUS_ATTENDED = "attended"

        /** Valor de `cancelledBy` cuando la reserva se cancela porque se eliminó la clase. */
        const val CANCELLED_BY_ADMIN = "admin"

        const val COLLECTION = "reservations"

        /**
         * ID determinista de una reserva: `{userId}_{classId}`.
         * Las reglas de Firestore exigen este formato para las reservas creadas
         * desde la app, garantizando una sola reserva por usuario y clase.
         */
        fun buildId(userId: String, classId: Int): String = "${userId}_$classId"
    }
}
