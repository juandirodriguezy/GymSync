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
    val role: String = ROLE_CLIENT,            // client, admin (solo editable desde la consola de Firebase)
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
    /** Indica si el usuario tiene permisos de administración del gimnasio. */
    val isAdmin: Boolean
        get() = role.equals(ROLE_ADMIN, ignoreCase = true)

    /**
     * Calcula el Índice de Masa Corporal (IMC).
     * Retorna null si el peso o la estatura no están configurados o no son válidos (> 0).
     */
    fun calculateBmi(): Double? {
        if (weight <= 0.0 || height <= 0.0) return null
        val heightInMeters = height / 100.0
        return weight / (heightInMeters * heightInMeters)
    }

    /**
     * Categoriza el IMC según los estándares de la OMS.
     */
    fun getBmiCategory(): BmiCategory {
        val bmi = calculateBmi() ?: return BmiCategory.UNKNOWN
        return when {
            bmi < 18.5 -> BmiCategory.UNDERWEIGHT
            bmi < 25.0 -> BmiCategory.NORMAL
            bmi < 30.0 -> BmiCategory.OVERWEIGHT
            else -> BmiCategory.OBESITY
        }
    }

    /**
     * Convierte a un Map para guardar en Firestore.
     * Firestore necesita Map<String, Any> para escritura.
     */
    fun toMap(): Map<String, Any> = mapOf(
        "uid" to uid,
        "displayName" to displayName,
        "email" to email,
        "photoUrl" to photoUrl,
        "role" to role,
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
        /** Rol por defecto de todo usuario nuevo. */
        const val ROLE_CLIENT = "client"

        /** Rol con permisos para gestionar clases y asistencias. */
        const val ROLE_ADMIN = "admin"

        /**
         * Crea una instancia de [UserProfile] a partir de un [DocumentSnapshot] de Firestore.
         * Realiza conversiones seguras de tipos numéricos (Long a Int, Double) para prevenir
         * excepciones de casteo y provee valores por defecto ante campos ausentes.
         * Los perfiles antiguos sin campo `role` se tratan como [ROLE_CLIENT].
         */
        fun fromDocument(doc: DocumentSnapshot): UserProfile? {
            if (!doc.exists()) return null
            return UserProfile(
                uid = doc.getString("uid") ?: doc.id,
                displayName = doc.getString("displayName") ?: "",
                email = doc.getString("email") ?: "",
                photoUrl = doc.getString("photoUrl") ?: "",
                role = doc.getString("role") ?: ROLE_CLIENT,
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

/**
 * Categorías nutricionales del Índice de Masa Corporal (IMC) según la OMS.
 */
enum class BmiCategory {
    UNDERWEIGHT,
    NORMAL,
    OVERWEIGHT,
    OBESITY,
    UNKNOWN
}
