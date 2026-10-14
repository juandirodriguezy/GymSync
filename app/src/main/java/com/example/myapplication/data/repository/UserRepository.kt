package com.example.myapplication.data.repository

import com.example.myapplication.data.model.UserProfile
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestore
import kotlin.coroutines.resume
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine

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
     * Escucha en tiempo real los cambios del perfil del usuario en Firestore.
     * Emite un nuevo [UserProfile] cada vez que el documento es modificado.
     *
     * @param uid ID del usuario en Firebase Auth
     * @return Flow con el perfil actualizado o null si el documento no existe
     */
    fun observeUserProfile(uid: String): Flow<UserProfile?> = callbackFlow {
        val listenerRegistration = usersCollection.document(uid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                val profile = snapshot?.let { UserProfile.fromDocument(it) }
                trySend(profile)
            }
        awaitClose { listenerRegistration.remove() }
    }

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
     * Obtiene el perfil del usuario desde Firestore (lectura única).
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
                val profile = UserProfile.fromDocument(document)
                if (profile != null) {
                    onSuccess(profile)
                } else {
                    onFailure(Exception("Perfil no encontrado"))
                }
            }
            .addOnFailureListener(onFailure)
    }

    /**
     * Actualiza la información personal, biométrica y de contacto del perfil en Firestore.
     *
     * @param uid Identificador único del usuario autenticado
     * @param displayName Nombre visible del usuario
     * @param weight Peso corporal en kilogramos
     * @param height Estatura en centímetros
     * @param fitnessGoal Objetivo fitness principal
     * @param emergencyContact Nombre y teléfono de contacto de emergencia
     * @return Result con éxito o excepción si Firestore rechaza la operación
     */
    suspend fun updateProfileDetails(
        uid: String,
        displayName: String,
        weight: Double,
        height: Double,
        fitnessGoal: String,
        emergencyContact: String
    ): Result<Unit> = suspendCancellableCoroutine { cont ->
        val updates = mapOf(
            "displayName" to displayName,
            "weight" to weight,
            "height" to height,
            "fitnessGoal" to fitnessGoal,
            "emergencyContact" to emergencyContact
        )
        usersCollection.document(uid).update(updates)
            .addOnSuccessListener {
                if (cont.isActive) cont.resume(Result.success(Unit))
            }
            .addOnFailureListener { e ->
                if (cont.isActive) cont.resume(Result.failure(e))
            }
    }

    /**
     * Obtiene el perfil de un usuario por su UID con corrutinas (lectura única).
     * Utilizado para obtener el nombre y correo de los alumnos inscritos en la lista de asistencia.
     */
    suspend fun getUserProfile(uid: String): UserProfile? = suspendCancellableCoroutine { cont ->
        usersCollection.document(uid).get()
            .addOnSuccessListener { doc ->
                if (cont.isActive) cont.resume(UserProfile.fromDocument(doc))
            }
            .addOnFailureListener {
                if (cont.isActive) cont.resume(null)
            }
    }
}
