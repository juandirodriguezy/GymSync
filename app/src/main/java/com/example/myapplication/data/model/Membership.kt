package com.example.myapplication.data.model

/**
 * Representa la membresía del usuario en el gimnasio.
 * Modelo de vista (UI) que refleja el estado actual de la suscripción del usuario.
 */
data class Membership(
    val planName: String,
    val isActive: Boolean,
    val expirationDate: String
)
