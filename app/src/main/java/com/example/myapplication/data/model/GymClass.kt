package com.example.myapplication.data.model

import com.google.firebase.firestore.DocumentSnapshot

/**
 * Modelo de una clase del gimnasio (sesión específica).
 *
 * Colección: `classes/{id}` (el ID del documento es [id] como texto).
 * Las clases eliminadas por el administrador no se borran: se marcan con
 * [active] = false para que su ID nunca se reutilice (las reservas usan
 * el ID determinista `{userId}_{classId}`).
 */
data class GymClass(
    val id: Int,
    val name: String,
    val startTime: String, // Formato ISO-8601 estricto (ej: "2026-10-11T12:00:00Z") para compatibilidad con Webhooks y Firestore
    val instructor: String,
    val availableSlots: Int,
    val active: Boolean = true,
    val isReserved: Boolean = false,
    val isLoading: Boolean = false
) {
    /**
     * Convierte la clase a un Map para guardar en Firestore.
     * Los campos de estado de UI ([isReserved], [isLoading]) no se persisten.
     */
    fun toMap(): Map<String, Any> = mapOf(
        "id" to id,
        "name" to name,
        "instructor" to instructor,
        "startTime" to startTime,
        "availableSlots" to availableSlots,
        "active" to active
    )

    companion object {
        const val COLLECTION = "classes"

        /**
         * Crea una [GymClass] a partir de un documento de Firestore.
         * Tolera IDs guardados como número o texto y devuelve null si el
         * documento no tiene un ID numérico válido.
         */
        fun fromDocument(doc: DocumentSnapshot): GymClass? {
            if (!doc.exists()) return null
            val id = doc.getLong("id")?.toInt() ?: doc.id.toIntOrNull() ?: return null
            return GymClass(
                id = id,
                name = doc.getString("name") ?: "",
                startTime = doc.getString("startTime") ?: "",
                instructor = doc.getString("instructor") ?: "",
                availableSlots = doc.getLong("availableSlots")?.toInt() ?: 0,
                active = doc.getBoolean("active") ?: true
            )
        }
    }
}
