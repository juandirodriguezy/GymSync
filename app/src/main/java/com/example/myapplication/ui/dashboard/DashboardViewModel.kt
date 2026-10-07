package com.example.myapplication.ui.dashboard

import androidx.lifecycle.LiveData
import androidx.lifecycle.MediatorLiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.map
import androidx.lifecycle.viewModelScope
import com.example.myapplication.data.model.GymClass
import com.example.myapplication.data.model.Membership
import com.example.myapplication.data.repository.ReservationRepository
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * ViewModel compartido (scoped a la Activity).
 * Gestiona las clases del gimnasio, membresía, horario por día,
 * y datos del perfil. Los datos del usuario vienen de Firebase Auth.
 *
 * Las reservas se persisten en Firestore via [ReservationRepository].
 */
class DashboardViewModel : ViewModel() {

    // ── Datos del usuario (desde Firebase Auth) ──
    private val currentUser = FirebaseAuth.getInstance().currentUser
    val userName: String = currentUser?.displayName?.split(" ")?.firstOrNull() ?: "Usuario"
    val userFullName: String = currentUser?.displayName ?: "Usuario"
    val userEmail: String = currentUser?.email ?: ""
    val classesThisMonth: Int = 12

    private val userId: String = currentUser?.uid ?: ""

    // ── Repositorio de reservas ──
    private val reservationRepository = ReservationRepository()

    // ── Job del listener en tiempo real (para cancelarlo si se reinicia) ──
    private var observeJob: Job? = null

    // ── Eventos de error para la UI ──
    private val _errorEvents = MutableSharedFlow<String>()
    val errorEvents = _errorEvents.asSharedFlow()

    // ── Clases del gimnasio ──
    private val _gymClasses = MutableLiveData<List<GymClass>>()
    val gymClasses: LiveData<List<GymClass>> = _gymClasses

    /** Lista derivada: solo las clases que el usuario ha reservado */
    val reservedClasses: LiveData<List<GymClass>> = _gymClasses.map { classes ->
        classes.filter { it.isReserved }
    }

    // ── Horario: filtrado por día ──
    private val _selectedDay = MutableLiveData("Lun")
    val selectedDay: LiveData<String> = _selectedDay

    /** Clases filtradas por el día seleccionado. Se actualiza reactivamente. */
    val classesForSelectedDay: LiveData<List<GymClass>> = MediatorLiveData<List<GymClass>>().apply {
        addSource(_gymClasses) { classes ->
            value = classes.filter { (_selectedDay.value ?: "Lun") in it.days }
        }
        addSource(_selectedDay) { day ->
            value = _gymClasses.value?.filter { day in it.days } ?: emptyList()
        }
    }

    // ── Membresía ──
    private val _membership = MutableLiveData<Membership>()
    val membership: LiveData<Membership> = _membership

    // ── Última clase reservada (para ofrecer Calendar) ──
    private val _lastReservedClass = MutableLiveData<GymClass?>()
    val lastReservedClass: LiveData<GymClass?> = _lastReservedClass

    init {
        loadDummyData()
        startObservingReservations()
    }

    /**
     * Carga datos de clases. En el futuro podría venir de Firestore.
     */
    private fun loadDummyData() {
        _gymClasses.value = listOf(
            GymClass(
                id = 1,
                name = "Spinning",
                schedule = "Lun-Mié-Vie 7:00 AM",
                instructor = "Carlos López",
                availableSlots = 5,
                days = listOf("Lun", "Mié", "Vie")
            ),
            GymClass(
                id = 2,
                name = "CrossFit",
                schedule = "Mar-Jue 6:30 PM",
                instructor = "Ana Martínez",
                availableSlots = 3,
                days = listOf("Mar", "Jue")
            ),
            GymClass(
                id = 3,
                name = "Yoga",
                schedule = "Lun-Mié 8:00 AM",
                instructor = "Laura García",
                availableSlots = 8,
                days = listOf("Lun", "Mié")
            ),
            GymClass(
                id = 4,
                name = "Zumba",
                schedule = "Mar-Jue-Sáb 5:00 PM",
                instructor = "Pedro Ruiz",
                availableSlots = 2,
                days = listOf("Mar", "Jue", "Sáb")
            ),
            GymClass(
                id = 5,
                name = "Pilates",
                schedule = "Lun-Vie 9:00 AM",
                instructor = "María Torres",
                availableSlots = 6,
                days = listOf("Lun", "Vie")
            )
        )

        _membership.value = Membership(
            planName = "Plan Premium",
            isActive = true,
            expirationDate = "15 de Diciembre, 2026"
        )
    }

    /**
     * Inicia la escucha reactiva en tiempo real de las reservas del usuario.
     * Cada vez que Make.com (o la propia app) inserta/modifica/elimina un
     * documento en la colección `reservations`, este Flow se dispara
     * automáticamente y la UI se actualiza sin intervención del usuario.
     */
    private fun startObservingReservations() {
        if (userId.isEmpty()) return

        observeJob?.cancel()
        observeJob = viewModelScope.launch {
            reservationRepository.observeActiveReservations(userId)
                .catch { /* Si Firestore falla, mantener datos locales */ }
                .collectLatest { reservations ->
                    applyReservations(reservations.map { it.classId }.toSet())
                }
        }
    }

    /**
     * Aplica los IDs de las clases reservadas al listado local de GymClasses.
     * Reutilizado por la escucha reactiva y la recarga manual.
     */
    private fun applyReservations(reservedClassIds: Set<Int>) {
        // Partimos de los datos base (sin reservas) para evitar
        // decrementos acumulativos en availableSlots.
        loadDummyData()
        val updatedClasses = _gymClasses.value?.map { gymClass ->
            if (gymClass.id in reservedClassIds) {
                gymClass.copy(isReserved = true, availableSlots = gymClass.availableSlots - 1)
            } else {
                gymClass
            }
        }
        _gymClasses.value = updatedClasses ?: emptyList()
    }

    /**
     * Recarga manual (lectura única). Se mantiene como fallback
     * para disparar desde AssistantBottomSheetFragment al colgar la llamada.
     */
    fun loadReservationsFromFirestore() {
        if (userId.isEmpty()) return

        viewModelScope.launch {
            try {
                val reservations = reservationRepository.loadUserReservations(userId)
                applyReservations(reservations.map { it.classId }.toSet())
            } catch (_: Exception) {
                // Si Firestore falla, mantener datos locales
            }
        }
    }

    /** Cambia el día seleccionado en la pantalla de Horario */
    fun selectDay(day: String) {
        _selectedDay.value = day
    }

    /**
     * Reserva una clase por ID.
     * Actualiza localmente + persiste en Firestore.
     *
     * @return El nombre de la clase reservada, o cadena vacía si no se pudo.
     */
    fun reserveClass(classId: Int): String {
        val currentList = _gymClasses.value?.toMutableList() ?: return ""
        val index = currentList.indexOfFirst { it.id == classId }

        if (index != -1) {
            val gymClass = currentList[index]
            if (!gymClass.isReserved && gymClass.availableSlots > 0) {
                currentList[index] = gymClass.copy(
                    isReserved = true,
                    availableSlots = gymClass.availableSlots - 1
                )
                _gymClasses.value = currentList
                _lastReservedClass.value = gymClass

                // Persistir en Firestore
                if (userId.isNotEmpty()) {
                    viewModelScope.launch {
                        try {
                            reservationRepository.reserveClass(userId, gymClass)
                            android.util.Log.d("Firestore", "Reserva guardada exitosamente en Firestore")
                        } catch (e: Exception) {
                            android.util.Log.e("Firestore", "Error al guardar reserva en Firestore: ${e.message}", e)
                            
                            // Revertir el estado local
                            val revertList = _gymClasses.value?.toMutableList() ?: return@launch
                            val revertIndex = revertList.indexOfFirst { it.id == classId }
                            if (revertIndex != -1) {
                                revertList[revertIndex] = currentList[revertIndex].copy(
                                    isReserved = false,
                                    availableSlots = currentList[revertIndex].availableSlots + 1
                                )
                                _gymClasses.value = revertList
                                _lastReservedClass.value = null
                            }
                            
                            // Notificar a la UI
                            _errorEvents.emit("Error de conexión: No se pudo confirmar la reserva.")
                        }
                    }
                }

                return gymClass.name
            }
        }
        return ""
    }

    /**
     * Reserva una clase por nombre (usado por el asistente de voz).
     * Busca la clase por nombre (case-insensitive) y la reserva.
     *
     * @return La GymClass reservada, o null si no se encontró/no se pudo
     */
    suspend fun reserveClassByName(className: String): GymClass? {
        val currentList = _gymClasses.value?.toMutableList() ?: return null
        val index = currentList.indexOfFirst {
            it.name.equals(className, ignoreCase = true)
        }

        if (index == -1) return null

        val gymClass = currentList[index]
        if (gymClass.isReserved) return null
        if (gymClass.availableSlots <= 0) return null

        // Actualizar localmente
        currentList[index] = gymClass.copy(
            isReserved = true,
            availableSlots = gymClass.availableSlots - 1
        )
        _gymClasses.postValue(currentList)
        _lastReservedClass.postValue(gymClass)

        // Persistir en Firestore
        if (userId.isNotEmpty()) {
            try {
                reservationRepository.reserveClass(userId, gymClass)
                android.util.Log.d("Firestore", "Reserva (voz) guardada exitosamente en Firestore")
            } catch (e: Exception) { 
                android.util.Log.e("Firestore", "Error (voz) al guardar reserva en Firestore: ${e.message}", e)
                
                // Revertir
                val revertList = _gymClasses.value?.toMutableList()
                if (revertList != null) {
                    val revertIndex = revertList.indexOfFirst { it.id == gymClass.id }
                    if (revertIndex != -1) {
                        revertList[revertIndex] = currentList[index].copy(
                            isReserved = false,
                            availableSlots = currentList[index].availableSlots + 1
                        )
                        _gymClasses.postValue(revertList)
                        _lastReservedClass.postValue(null)
                    }
                }
                
                _errorEvents.emit("Error de conexión: No se pudo reservar (asistente).")
                return null
            }
        }

        return gymClass
    }

    /**
     * Cancela una reserva por ID.
     * Actualiza localmente + persiste en Firestore.
     */
    fun cancelReservation(classId: Int): String {
        val currentList = _gymClasses.value?.toMutableList() ?: return ""
        val index = currentList.indexOfFirst { it.id == classId }

        if (index != -1) {
            val gymClass = currentList[index]
            if (gymClass.isReserved) {
                currentList[index] = gymClass.copy(
                    isReserved = false,
                    availableSlots = gymClass.availableSlots + 1
                )
                _gymClasses.value = currentList

                // Persistir en Firestore
                if (userId.isNotEmpty()) {
                    viewModelScope.launch {
                        try {
                            reservationRepository.cancelReservationByClassId(userId, classId)
                            android.util.Log.d("Firestore", "Cancelación guardada exitosamente en Firestore")
                        } catch (e: Exception) { 
                            android.util.Log.e("Firestore", "Error al cancelar reserva en Firestore: ${e.message}", e)
                            
                            // Revertir el estado local
                            val revertList = _gymClasses.value?.toMutableList() ?: return@launch
                            val revertIndex = revertList.indexOfFirst { it.id == classId }
                            if (revertIndex != -1) {
                                revertList[revertIndex] = currentList[revertIndex].copy(
                                    isReserved = true,
                                    availableSlots = currentList[revertIndex].availableSlots - 1
                                )
                                _gymClasses.value = revertList
                            }
                            
                            // Notificar a la UI
                            _errorEvents.emit("Error de conexión: No se pudo cancelar la reserva.")
                        }
                    }
                }

                return gymClass.name
            }
        }
        return ""
    }

    /**
     * (Voz/IA) Cancela una reserva buscando por nombre de clase.
     *
     * @return true si se encontró y canceló, false en caso contrario
     */
    suspend fun cancelReservationByName(className: String): Boolean {
        val currentList = _gymClasses.value?.toMutableList() ?: return false
        val index = currentList.indexOfFirst {
            it.name.equals(className, ignoreCase = true)
        }

        if (index == -1) return false
        val gymClass = currentList[index]
        if (!gymClass.isReserved) return false

        // Actualizar localmente
        currentList[index] = gymClass.copy(
            isReserved = false,
            availableSlots = gymClass.availableSlots + 1
        )
        _gymClasses.postValue(currentList)

        // Persistir en Firestore
        if (userId.isNotEmpty()) {
            try {
                reservationRepository.cancelReservationByClassName(userId, className)
                android.util.Log.d("Firestore", "Cancelación (voz) guardada exitosamente en Firestore")
            } catch (e: Exception) { 
                android.util.Log.e("Firestore", "Error (voz) al cancelar reserva en Firestore: ${e.message}", e)
                
                // Revertir
                val revertList = _gymClasses.value?.toMutableList()
                if (revertList != null) {
                    val revertIndex = revertList.indexOfFirst { it.name.equals(className, ignoreCase = true) }
                    if (revertIndex != -1) {
                        revertList[revertIndex] = currentList[index].copy(
                            isReserved = true,
                            availableSlots = currentList[index].availableSlots - 1
                        )
                        _gymClasses.postValue(revertList)
                    }
                }
                
                _errorEvents.emit("Error de conexión: No se pudo cancelar (asistente).")
                return false
            }
        }

        return true
    }

    /**
     * Retorna un resumen de las reservas activas del usuario.
     * Usado por el asistente para la función listReservations.
     */
    fun getReservationsSummary(): String {
        val reserved = _gymClasses.value?.filter { it.isReserved } ?: emptyList()
        if (reserved.isEmpty()) return "No tienes reservas activas."

        return reserved.joinToString("\n") { gymClass ->
            "• ${gymClass.name} — ${gymClass.schedule} (${gymClass.instructor})"
        }
    }

    /**
     * Retorna un resumen de las clases disponibles.
     * Usado por el asistente para la función listAvailableClasses.
     */
    fun getAvailableClassesSummary(): String {
        val classes = _gymClasses.value ?: emptyList()
        return classes.joinToString("\n") { gymClass ->
            val status = if (gymClass.isReserved) "✓ Reservada" else "${gymClass.availableSlots} cupos"
            "• ${gymClass.name} — ${gymClass.schedule} (${gymClass.instructor}) [$status]"
        }
    }

    /** Limpia el último evento de clase reservada */
    fun clearLastReservedClass() {
        _lastReservedClass.value = null
    }
}
