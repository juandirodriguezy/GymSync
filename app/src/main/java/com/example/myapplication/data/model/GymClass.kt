package com.example.myapplication.data.model

/**
 * Modelo de una clase del gimnasio.
 * @property days Lista de días abreviados en que se imparte (ej: ["Lun", "Mié", "Vie"]).
 *               Se usa para filtrar clases por día en la pantalla de Horario.
 */
data class GymClass(
    val id: Int,
    val name: String,
    val schedule: String,
    val instructor: String,
    val availableSlots: Int,
    val isReserved: Boolean = false,
    val days: List<String> = emptyList(),
    val isLoading: Boolean = false
)
