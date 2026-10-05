package com.example.myapplication.data.repository

import com.example.myapplication.data.model.GymClass
import com.example.myapplication.data.model.Reservation
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Repositorio de reservas en Firestore.
 *
 * Colección: `reservations/{autoId}`
 * Cada documento representa una reserva de un usuario a una clase.
 */
class ReservationRepository {

    private val db = FirebaseFirestore.getInstance()
    private val collection = db.collection(Reservation.COLLECTION)

    /**
     * Crea una reserva para el usuario.
     *
     * @return El ID del documento creado en Firestore
     * @throws Exception si la clase ya está reservada o falla Firestore
     */
    suspend fun reserveClass(userId: String, gymClass: GymClass): String {
        // Verificar que no esté ya reservada (cubre también reservas antiguas
        // o creadas por Make.com con ID aleatorio)
        val existing = getActiveReservation(userId, gymClass.id)
        if (existing != null) {
            throw IllegalStateException("La clase ${gymClass.name} ya está reservada")
        }

        return suspendCancellableCoroutine { cont ->
            // ID determinista: una sola reserva posible por usuario y clase.
            // Las reglas de seguridad exigen este formato, lo que impide duplicados
            // desde el servidor. Si existe una reserva cancelada con este ID,
            // set() la reemplaza (reactivación permitida por las reglas).
            val docRef = collection.document(Reservation.buildId(userId, gymClass.id))

            val data = mapOf(
                "userId" to userId,
                "classId" to gymClass.id,
                "className" to gymClass.name,
                "instructor" to gymClass.instructor,
                "schedule" to gymClass.schedule,
                // Fecha asignada por el servidor: las reglas exigen reservedAt == request.time
                "reservedAt" to FieldValue.serverTimestamp(),
                "status" to Reservation.STATUS_ACTIVE
            )

            docRef.set(data)
                .addOnSuccessListener { cont.resume(docRef.id) }
                .addOnFailureListener { cont.resumeWithException(it) }
        }
    }

    /**
     * Cancela una reserva activa de una clase por nombre.
     *
     * @return true si se canceló exitosamente
     */
    suspend fun cancelReservationByClassName(userId: String, className: String): Boolean {
        return suspendCancellableCoroutine { cont ->
            collection
                .whereEqualTo("userId", userId)
                .whereEqualTo("className", className)
                .whereEqualTo("status", Reservation.STATUS_ACTIVE)
                .get()
                .addOnSuccessListener { snapshot ->
                    if (snapshot.isEmpty) {
                        cont.resume(false)
                        return@addOnSuccessListener
                    }

                    val doc = snapshot.documents.first()
                    doc.reference.update("status", Reservation.STATUS_CANCELLED)
                        .addOnSuccessListener { cont.resume(true) }
                        .addOnFailureListener { cont.resume(false) }
                }
                .addOnFailureListener { cont.resume(false) }
        }
    }

    /**
     * Cancela una reserva por classId.
     */
    suspend fun cancelReservationByClassId(userId: String, classId: Int): Boolean {
        return suspendCancellableCoroutine { cont ->
            collection
                .whereEqualTo("userId", userId)
                .whereEqualTo("classId", classId)
                .whereEqualTo("status", Reservation.STATUS_ACTIVE)
                .get()
                .addOnSuccessListener { snapshot ->
                    if (snapshot.isEmpty) {
                        cont.resume(false)
                        return@addOnSuccessListener
                    }

                    val doc = snapshot.documents.first()
                    doc.reference.update("status", Reservation.STATUS_CANCELLED)
                        .addOnSuccessListener { cont.resume(true) }
                        .addOnFailureListener { cont.resume(false) }
                }
                .addOnFailureListener { cont.resume(false) }
        }
    }

    /**
     * Escucha en tiempo real las reservas activas del usuario.
     * Se dispara automáticamente cuando Make.com inserta un nuevo documento.
     *
     * Nota: Make.com no envía el campo `reservedAt`, por eso se trata como
     * opcional (usa Timestamp.now() como valor por defecto).
     */
    fun observeActiveReservations(userId: String): Flow<List<Reservation>> = callbackFlow {
        val listenerRegistration = collection
            .whereEqualTo("userId", userId)
            .whereEqualTo("status", Reservation.STATUS_ACTIVE)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }

                val reservations = snapshot?.documents?.mapNotNull { doc ->
                    try {
                        Reservation(
                            id = doc.id,
                            userId = doc.getString("userId") ?: "",
                            classId = (doc.getLong("classId") ?: 0).toInt(),
                            className = doc.getString("className") ?: "",
                            instructor = doc.getString("instructor") ?: "",
                            schedule = doc.getString("schedule") ?: "",
                            reservedAt = doc.getTimestamp("reservedAt") ?: Timestamp.now(),
                            status = doc.getString("status") ?: Reservation.STATUS_ACTIVE
                        )
                    } catch (_: Exception) {
                        null
                    }
                } ?: emptyList()

                trySend(reservations)
            }

        awaitClose { listenerRegistration.remove() }
    }

    /**
     * Carga todas las reservas activas del usuario (lectura única).
     */
    suspend fun loadUserReservations(userId: String): List<Reservation> {
        return suspendCancellableCoroutine { cont ->
            collection
                .whereEqualTo("userId", userId)
                .whereEqualTo("status", Reservation.STATUS_ACTIVE)
                .get()
                .addOnSuccessListener { snapshot ->
                    val reservations = snapshot.documents.mapNotNull { doc ->
                        try {
                            Reservation(
                                id = doc.id,
                                userId = doc.getString("userId") ?: "",
                                classId = (doc.getLong("classId") ?: 0).toInt(),
                                className = doc.getString("className") ?: "",
                                instructor = doc.getString("instructor") ?: "",
                                schedule = doc.getString("schedule") ?: "",
                                reservedAt = doc.getTimestamp("reservedAt") ?: Timestamp.now(),
                                status = doc.getString("status") ?: Reservation.STATUS_ACTIVE
                            )
                        } catch (_: Exception) {
                            null
                        }
                    }
                    cont.resume(reservations)
                }
                .addOnFailureListener {
                    cont.resume(emptyList())
                }
        }
    }

    /**
     * Verifica si una clase específica está reservada por el usuario.
     */
    private suspend fun getActiveReservation(userId: String, classId: Int): Reservation? {
        return suspendCancellableCoroutine { cont ->
            collection
                .whereEqualTo("userId", userId)
                .whereEqualTo("classId", classId)
                .whereEqualTo("status", Reservation.STATUS_ACTIVE)
                .get()
                .addOnSuccessListener { snapshot ->
                    if (snapshot.isEmpty) {
                        cont.resume(null)
                    } else {
                        val doc = snapshot.documents.first()
                        cont.resume(
                            Reservation(
                                id = doc.id,
                                classId = (doc.getLong("classId") ?: 0).toInt(),
                                className = doc.getString("className") ?: ""
                            )
                        )
                    }
                }
                .addOnFailureListener { cont.resume(null) }
        }
    }
}
