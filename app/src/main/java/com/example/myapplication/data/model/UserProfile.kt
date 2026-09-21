package com.example.myapplication.data.model

/**
 * Modelo de perfil de usuario almacenado en Firestore.
 *
 * Colección: users/{uid}
 *
 * Contiene toda la información del usuario incluyendo
 * su membresía, estadísticas y preferencias del gimnasio.
 */
data class UserProfile(
    val uid: String = "",
    val displayName: String = "",
    val email: String = "",
    val photoUrl: String = "",
    val membershipType: String = "Básico",     // Básico, Plus, Premium
    val membershipStatus: String = "Activo",   // Activo, Inactivo
    val membershipExpiry: String = "15 de Diciembre, 2026",
    val classesThisMonth: Int = 0,
    val totalClassesAttended: Int = 0,
    val weight: Double = 0.0,                  // kg (para seguimiento)
    val height: Double = 0.0,                  // cm
    val fitnessGoal: String = "",              // Ganar músculo, Bajar peso, etc.
    val emergencyContact: String = "",
    val joinDate: Long = System.currentTimeMillis()
) {
    /**
     * Convierte a un Map para guardar en Firestore.
     * Firestore necesita Map<String, Any> para escritura.
     */
    fun toMap(): Map<String, Any> = mapOf(
        "uid" to uid,
        "displayName" to displayName,
        "email" to email,
        "photoUrl" to photoUrl,
        "membershipType" to membershipType,
        "membershipStatus" to membershipStatus,
        "membershipExpiry" to membershipExpiry,
        "classesThisMonth" to classesThisMonth,
        "totalClassesAttended" to totalClassesAttended,
        "weight" to weight,
        "height" to height,
        "fitnessGoal" to fitnessGoal,
        "emergencyContact" to emergencyContact,
        "joinDate" to joinDate
    )
}
