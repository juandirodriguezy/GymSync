package com.example.myapplication.data.model

/**
 * Representa una clase disponible en el gimnasio.
 * En fases futuras, esta data class se mapeará a una entidad de Room o Firestore.
 */
data class GymClass(
    val id: Int,
    val name: String,
    val schedule: String,
    val instructor: String,
    val availableSlots: Int,
    val isReserved: Boolean = false
)
