package com.example.myapplication.data.model

/**
 * Modelo de una clase del gimnasio (sesión específica).
 */
data class GymClass(
    val id: Int,
    val name: String,
    val startTime: String, // Formato ISO-8601 estricto (ej: "2026-10-11T12:00:00Z") para compatibilidad con Webhooks y Firestore
    val instructor: String,
    val availableSlots: Int,
    val isReserved: Boolean = false,
    val isLoading: Boolean = false
)
