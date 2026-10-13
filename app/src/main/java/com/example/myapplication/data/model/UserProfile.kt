package com.example.myapplication.data.model

import com.google.firebase.firestore.DocumentSnapshot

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

    companion object {
        /**
         * Crea una instancia de [UserProfile] a partir de un [DocumentSnapshot] de Firestore.
         * Realiza conversiones seguras de tipos numéricos (Long a Int, Double) para prevenir
         * excepciones de casteo y provee valores por defecto ante campos ausentes.
         */
        fun fromDocument(doc: DocumentSnapshot): UserProfile? {
            if (!doc.exists()) return null
            return UserProfile(
                uid = doc.getString("uid") ?: doc.id,
                displayName = doc.getString("displayName") ?: "",
                email = doc.getString("email") ?: "",
                photoUrl = doc.getString("photoUrl") ?: "",
                membershipType = doc.getString("membershipType") ?: "Básico",
                membershipStatus = doc.getString("membershipStatus") ?: "Activo",
                membershipExpiry = doc.getString("membershipExpiry") ?: "15 de Diciembre, 2026",
                classesThisMonth = doc.getLong("classesThisMonth")?.toInt() ?: 0,
                totalClassesAttended = doc.getLong("totalClassesAttended")?.toInt() ?: 0,
                weight = doc.getDouble("weight") ?: 0.0,
                height = doc.getDouble("height") ?: 0.0,
                fitnessGoal = doc.getString("fitnessGoal") ?: "",
                emergencyContact = doc.getString("emergencyContact") ?: "",
                joinDate = doc.getLong("joinDate") ?: System.currentTimeMillis()
            )
        }
    }
}
