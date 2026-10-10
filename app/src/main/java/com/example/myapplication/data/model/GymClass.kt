package com.example.myapplication.data.model

/**
 * Modelo de una clase del gimnasio (sesión específica).
 */
data class GymClass(
    val id: Int,
    val name: String,
    val startTime: String,
    val instructor: String,
    val availableSlots: Int,
    val isReserved: Boolean = false,
    val isLoading: Boolean = false
)
