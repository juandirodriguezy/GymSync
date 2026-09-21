package com.example.myapplication.data.repository

import com.example.myapplication.data.model.UserProfile
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestore

/**
 * Repositorio que gestiona las operaciones de Firestore
 * relacionadas con los perfiles de usuario.
 *
 * Se encarga de crear, leer y actualizar documentos
 * en la colección "users".
 */
class UserRepository {

    private val db = FirebaseFirestore.getInstance()
    private val usersCollection = db.collection("users")

    /**
     * Crea o actualiza el perfil del usuario en Firestore.
     * Se llama después de un login exitoso (Google o Email).
     *
     * Si el usuario ya existe, solo actualiza nombre, email y foto.
     * Si es nuevo, crea el documento completo con valores por defecto.
     *
     * @param firebaseUser El usuario autenticado de Firebase Auth
     * @param onSuccess Callback al guardar exitosamente
     * @param onFailure Callback si falla la operación
     */
    fun createOrUpdateUser(
        firebaseUser: FirebaseUser,
        onSuccess: (UserProfile) -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        val uid = firebaseUser.uid

        usersCollection.document(uid).get()
            .addOnSuccessListener { document ->
                if (document.exists()) {
                    // Usuario existente: actualizar solo datos básicos de auth
                    val updates = mapOf(
                        "displayName" to (firebaseUser.displayName ?: ""),
                        "email" to (firebaseUser.email ?: ""),
                        "photoUrl" to (firebaseUser.photoUrl?.toString() ?: "")
                    )
                    usersCollection.document(uid).update(updates)
                        .addOnSuccessListener {
                            // Leer el perfil actualizado
                            getUser(uid, onSuccess, onFailure)
                        }
                        .addOnFailureListener(onFailure)
                } else {
                    // Usuario nuevo: crear perfil completo
                    val newProfile = UserProfile(
                        uid = uid,
                        displayName = firebaseUser.displayName ?: "",
                        email = firebaseUser.email ?: "",
                        photoUrl = firebaseUser.photoUrl?.toString() ?: ""
                    )
                    usersCollection.document(uid).set(newProfile.toMap())
                        .addOnSuccessListener { onSuccess(newProfile) }
                        .addOnFailureListener(onFailure)
                }
            }
            .addOnFailureListener(onFailure)
    }

    /**
     * Obtiene el perfil del usuario desde Firestore.
     *
     * @param uid ID del usuario en Firebase Auth
     * @param onSuccess Callback con el UserProfile
     * @param onFailure Callback si falla
     */
    fun getUser(
        uid: String,
        onSuccess: (UserProfile) -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        usersCollection.document(uid).get()
            .addOnSuccessListener { document ->
                val profile = document.toObject(UserProfile::class.java)
                if (profile != null) {
                    onSuccess(profile)
                } else {
                    onFailure(Exception("Perfil no encontrado"))
                }
            }
            .addOnFailureListener(onFailure)
    }
}
