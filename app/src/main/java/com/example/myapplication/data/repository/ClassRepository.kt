package com.example.myapplication.data.repository

import com.example.myapplication.data.model.GymClass
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import java.time.ZonedDateTime
import kotlin.coroutines.resume

/**
 * Repositorio para la gestión del catálogo de clases del gimnasio en Firestore.
 *
 * Colección: `classes/{classId}`
 * Soporta sincronización reactiva en tiempo real y operaciones CRUD para el rol administrador.
 */
class ClassRepository {

    private val db = FirebaseFirestore.getInstance()
    private val classesCollection = db.collection(GymClass.COLLECTION)

    /**
     * Escucha en tiempo real todas las clases activas del catálogo.
     * Ordena las clases por fecha de inicio o ID.
     */
    fun observeActiveClasses(): Flow<List<GymClass>> = callbackFlow {
        val listenerRegistration = classesCollection
            .whereEqualTo("active", true)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }

                val list = snapshot?.documents?.mapNotNull { doc ->
                    GymClass.fromDocument(doc)
                }?.sortedWith(compareBy({ it.startTime }, { it.id })) ?: emptyList()

                trySend(list)
            }

        awaitClose { listenerRegistration.remove() }
    }

    /**
     * Obtiene una clase por su ID numérico (lectura única).
     */
    suspend fun getClassById(classId: Int): GymClass? = suspendCancellableCoroutine { cont ->
        classesCollection.document(classId.toString()).get()
            .addOnSuccessListener { doc ->
                if (cont.isActive) cont.resume(GymClass.fromDocument(doc))
            }
            .addOnFailureListener {
                if (cont.isActive) cont.resume(null)
            }
    }

    /**
     * Crea una nueva clase en Firestore.
     * El documento se almacena bajo el ID `classes/{id}`.
     *
     * @param gymClass Instancia de la clase a crear.
     */
    suspend fun createClass(gymClass: GymClass): Result<Unit> = suspendCancellableCoroutine { cont ->
        classesCollection.document(gymClass.id.toString())
            .set(gymClass.toMap())
            .addOnSuccessListener {
                if (cont.isActive) cont.resume(Result.success(Unit))
            }
            .addOnFailureListener { e ->
                if (cont.isActive) cont.resume(Result.failure(e))
            }
    }

    /**
     * Actualiza una clase existente en Firestore.
     * Mantiene el ID numérico inmutable según lo estipulado por las reglas de seguridad.
     */
    suspend fun updateClass(gymClass: GymClass): Result<Unit> = suspendCancellableCoroutine { cont ->
        classesCollection.document(gymClass.id.toString())
            .set(gymClass.toMap())
            .addOnSuccessListener {
                if (cont.isActive) cont.resume(Result.success(Unit))
            }
            .addOnFailureListener { e ->
                if (cont.isActive) cont.resume(Result.failure(e))
            }
    }

    /**
     * Realiza un borrado lógico de la clase marcándola con `active = false`.
     * No se elimina el documento para que el ID numérico nunca se reutilice,
     * protegiendo la integridad de las reservas pasadas.
     */
    suspend fun deleteClass(classId: Int): Result<Unit> = suspendCancellableCoroutine { cont ->
        classesCollection.document(classId.toString())
            .update("active", false)
            .addOnSuccessListener {
                if (cont.isActive) cont.resume(Result.success(Unit))
            }
            .addOnFailureListener { e ->
                if (cont.isActive) cont.resume(Result.failure(e))
            }
    }

    /**
     * Calcula el siguiente ID disponible para una nueva clase.
     * Busca el valor máximo entre las clases existentes en Firestore y le suma 1.
     */
    suspend fun getNextClassId(): Int = suspendCancellableCoroutine { cont ->
        classesCollection.get()
            .addOnSuccessListener { snapshot ->
                val maxId = snapshot.documents.mapNotNull { doc ->
                    doc.getLong("id")?.toInt() ?: doc.id.toIntOrNull()
                }.maxOrNull() ?: 5 // Si no hay nada, inicia a partir de 6 (tras las 5 iniciales)
                if (cont.isActive) cont.resume(maxId + 1)
            }
            .addOnFailureListener {
                if (cont.isActive) cont.resume(6)
            }
    }

    /**
     * Si la colección `classes` está vacía, puebla las 5 clases iniciales del catálogo
     * con fechas vigentes en formato ISO-8601 UTC.
     */
    suspend fun seedInitialClassesIfEmpty(): Result<Unit> = suspendCancellableCoroutine { cont ->
        classesCollection.limit(1).get()
            .addOnSuccessListener { snapshot ->
                if (snapshot.isEmpty) {
                    val now = ZonedDateTime.now()
                    val initialClasses = listOf(
                        GymClass(
                            id = 1,
                            name = "Spinning",
                            startTime = now.plusDays(1).withHour(7).withMinute(0).withSecond(0).toInstant().toString(),
                            instructor = "Carlos López",
                            availableSlots = 5,
                            active = true
                        ),
                        GymClass(
                            id = 2,
                            name = "CrossFit",
                            startTime = now.plusDays(2).withHour(18).withMinute(30).withSecond(0).toInstant().toString(),
                            instructor = "Ana Martínez",
                            availableSlots = 3,
                            active = true
                        ),
                        GymClass(
                            id = 3,
                            name = "Yoga",
                            startTime = now.plusDays(3).withHour(8).withMinute(0).withSecond(0).toInstant().toString(),
                            instructor = "Laura García",
                            availableSlots = 8,
                            active = true
                        ),
                        GymClass(
                            id = 4,
                            name = "Zumba",
                            startTime = now.plusDays(0).withHour(17).withMinute(0).withSecond(0).toInstant().toString(),
                            instructor = "Pedro Ruiz",
                            availableSlots = 2,
                            active = true
                        ),
                        GymClass(
                            id = 5,
                            name = "Pilates",
                            startTime = now.plusDays(1).withHour(9).withMinute(0).withSecond(0).toInstant().toString(),
                            instructor = "María Torres",
                            availableSlots = 6,
                            active = true
                        )
                    )

                    val batch = db.batch()
                    for (gymClass in initialClasses) {
                        val docRef = classesCollection.document(gymClass.id.toString())
                        batch.set(docRef, gymClass.toMap())
                    }

                    batch.commit()
                        .addOnSuccessListener {
                            if (cont.isActive) cont.resume(Result.success(Unit))
                        }
                        .addOnFailureListener { e ->
                            if (cont.isActive) cont.resume(Result.failure(e))
                        }
                } else {
                    if (cont.isActive) cont.resume(Result.success(Unit))
                }
            }
            .addOnFailureListener { e ->
                if (cont.isActive) cont.resume(Result.failure(e))
            }
    }
}
