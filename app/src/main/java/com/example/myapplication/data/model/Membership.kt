package com.example.myapplication.data.model

/**
 * Representa la membresía del usuario en el gimnasio.
 * En fases futuras, se obtendrá desde Firebase o Room.
 */
data class Membership(
    val planName: String,
    val isActive: Boolean,
    val expirationDate: String
)
