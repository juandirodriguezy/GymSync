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
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * Repositorio de reservas en Firestore.
 *
 * Colección: `reservations/{autoId}`
 * Cada documento representa una reserva de un usuario a una clase.
 */
class ReservationRepository {

    private val db = FirebaseFirestore.getInstance()
    private val collection = db.collection(Reservation.COLLECTION)
    
    private val client = OkHttpClient()
    private val WEBHOOK_URL = " https://mastiff-plural-imperial.ngrok-free.dev/webhook-test/crear-reserva" // URL del Webhook de N8n/Make para la creación de reservas

    /**
     * Crea una reserva para el usuario enviando una petición HTTP (Webhook) al servidor de automatización (n8n).
     * El servidor será el encargado de insertar finalmente en Firestore.
     *
     * @throws Exception si la clase ya está reservada o si falla la petición HTTP.
     */
    suspend fun reserveClassViaWebhook(userId: String, gymClass: GymClass) = withContext(Dispatchers.IO) {
        val existing = getActiveReservation(userId, gymClass.id)
        if (existing != null) {
            throw IllegalStateException("La clase ${gymClass.name} ya está reservada")
        }

        val json = JSONObject().apply {
            put("userId", userId)
            put("classId", gymClass.id)
            put("className", gymClass.name)
            put("instructor", gymClass.instructor)
            put("startTime", gymClass.startTime)
            put("status", Reservation.STATUS_ACTIVE)
        }

        val body = json.toString().toRequestBody("application/json".toMediaTypeOrNull())
        val request = Request.Builder()
            .url(WEBHOOK_URL)
            .post(body)
            .build()

        val response = client.newCall(request).execute()
        if (!response.isSuccessful) {
            throw IOException("HTTP Error: ${response.code}")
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
                            // classId se valida como Number o String para tolerar diferencias de serialización en n8n/Make
                            classId = doc.getLong("classId")?.toInt() ?: doc.getString("classId")?.toIntOrNull() ?: 0,
                            className = doc.getString("className") ?: "",
                            instructor = doc.getString("instructor") ?: "",
                            startTime = doc.getString("startTime") ?: "",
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
                                // classId se valida como Number o String para tolerar diferencias de serialización en n8n/Make
                                classId = doc.getLong("classId")?.toInt() ?: doc.getString("classId")?.toIntOrNull() ?: 0,
                                className = doc.getString("className") ?: "",
                                instructor = doc.getString("instructor") ?: "",
                                startTime = doc.getString("startTime") ?: "",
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
                                classId = doc.getLong("classId")?.toInt() ?: doc.getString("classId")?.toIntOrNull() ?: 0,
                                className = doc.getString("className") ?: ""
                            )
                        )
                    }
                }
                .addOnFailureListener { cont.resume(null) }
        }
    }
}
