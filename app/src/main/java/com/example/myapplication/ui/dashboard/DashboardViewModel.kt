package com.example.myapplication.ui.dashboard

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MediatorLiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.map
import androidx.lifecycle.viewModelScope
import com.example.myapplication.data.model.GymClass
import com.example.myapplication.data.model.Membership
import com.example.myapplication.data.model.Reservation
import com.example.myapplication.data.model.UserProfile
import com.example.myapplication.data.repository.ClassRepository
import com.example.myapplication.data.repository.ReservationRepository
import com.example.myapplication.data.repository.UserRepository
import com.example.myapplication.workers.ClassReminderScheduler
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.userProfileChangeRequest
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * ViewModel compartido (scoped a la Activity).
 * Gestiona las clases del gimnasio, membresía, horario por día,
 * y datos del perfil. Los datos del usuario y membresía se sincronizan
 * en tiempo real con Firestore y Firebase Auth.
 *
 * Las reservas se persisten en Firestore via [ReservationRepository].
 * Extiende [AndroidViewModel] para disponer del Context de aplicación al programar
 * recordatorios con WorkManager ([ClassReminderScheduler]) sin fugas de memoria.
 */
class DashboardViewModel(application: Application) : AndroidViewModel(application) {

    // ── Datos del usuario (Firebase Auth + Firestore) ──
    private val currentUser = FirebaseAuth.getInstance().currentUser
    private val userId: String = currentUser?.uid ?: ""

    // ── Repositorios ──
    private val classRepository = ClassRepository()
    private val reservationRepository = ReservationRepository()
    private val userRepository = UserRepository()

    // ── Jobs de listeners en tiempo real ──
    private var observeJob: Job? = null
    private var userObserveJob: Job? = null
    private var classesObserveJob: Job? = null

    // ── Perfil del usuario en Firestore ──
    private val _userProfile = MutableLiveData<UserProfile?>()
    val userProfile: LiveData<UserProfile?> = _userProfile

    val userName: String
        get() = _userProfile.value?.displayName?.split(" ")?.firstOrNull()
            ?: currentUser?.displayName?.split(" ")?.firstOrNull()
            ?: "Usuario"

    val userFullName: String
        get() = _userProfile.value?.displayName?.ifEmpty { null }
            ?: currentUser?.displayName?.ifEmpty { null }
            ?: "Usuario"

    val userEmail: String
        get() = _userProfile.value?.email?.ifEmpty { null }
            ?: currentUser?.email
            ?: ""

    val classesThisMonth: Int
        get() = _userProfile.value?.classesThisMonth ?: 0

    // ── Eventos para notificaciones locales ──
    /**
     * Eventos para emitir notificaciones locales en el dispositivo móvil.
     */
    sealed class NotificationEvent {
        /** Notificación de confirmación tras recibir una nueva reserva activa de Firestore */
        data class Confirmed(
            val classId: Int,
            val className: String,
            val instructor: String,
            val formattedTime: String
        ) : NotificationEvent()

        /** Notificación informativa tras cancelar una reserva */
        data class Cancelled(
            val classId: Int,
            val className: String
        ) : NotificationEvent()
    }

    private val _notificationEvents = MutableSharedFlow<NotificationEvent>()
    val notificationEvents = _notificationEvents.asSharedFlow()

    // Control para evitar alertar reservas preexistentes en la primera lectura de Firestore
    private var isInitialReservationLoad = true
    private val knownReservationIds = mutableSetOf<Int>()

    // ── Eventos de error para la UI ──
    private val _errorEvents = MutableSharedFlow<String>()
    val errorEvents = _errorEvents.asSharedFlow()

    // ── Clases del gimnasio ──
    private val _gymClasses = MutableLiveData<List<GymClass>>()
    val gymClasses: LiveData<List<GymClass>> = _gymClasses

    // Catálogo base obtenido de Firestore y conjunto de reservas activas
    private var rawClassesFromFirestore: List<GymClass> = emptyList()
    private var currentActiveReservationIds: Set<Int> = emptySet()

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
            val day = _selectedDay.value ?: "Lun"
            value = classes.filter { com.example.myapplication.utils.DateFormatter.getShortDayOfWeek(it.startTime).equals(day, ignoreCase = true) }
        }
        addSource(_selectedDay) { day ->
            value = _gymClasses.value?.filter { com.example.myapplication.utils.DateFormatter.getShortDayOfWeek(it.startTime).equals(day, ignoreCase = true) } ?: emptyList()
        }
    }

    // ── Membresía ──
    private val _membership = MutableLiveData<Membership>()
    val membership: LiveData<Membership> = _membership

    // ── Última clase reservada (para ofrecer Calendar) ──
    private val _lastReservedClass = MutableLiveData<GymClass?>()
    val lastReservedClass: LiveData<GymClass?> = _lastReservedClass

    // ── Historial de reservas (asistidas y canceladas) ──
    private val _historyReservations = MutableLiveData<List<Reservation>>(emptyList())
    val historyReservations: LiveData<List<Reservation>> = _historyReservations

    private val _selectedHistoryFilter = MutableLiveData("ALL")
    val selectedHistoryFilter: LiveData<String> = _selectedHistoryFilter

    /** Lista de historial filtrada según "ALL", "ATTENDED" o "CANCELLED" */
    val filteredHistoryReservations: LiveData<List<Reservation>> = MediatorLiveData<List<Reservation>>().apply {
        fun update() {
            val list = _historyReservations.value.orEmpty()
            val filter = _selectedHistoryFilter.value ?: "ALL"
            value = when (filter) {
                "ATTENDED" -> list.filter { it.status == Reservation.STATUS_ATTENDED }
                "CANCELLED" -> list.filter { it.status == Reservation.STATUS_CANCELLED }
                else -> list
            }
        }
        addSource(_historyReservations) { update() }
        addSource(_selectedHistoryFilter) { update() }
    }

    fun setHistoryFilter(filter: String) {
        _selectedHistoryFilter.value = filter
    }

    // ── Estados de carga inicial (Skeletons / Shimmer) ──
    // Permanecen en true hasta la primera emisión de Firestore, evitando mostrar
    // estados vacíos o datos de respaldo de forma fugaz (flicker).
    private val _isLoadingClasses = MutableLiveData(true)
    val isLoadingClasses: LiveData<Boolean> = _isLoadingClasses

    private val _isLoadingReservations = MutableLiveData(true)
    val isLoadingReservations: LiveData<Boolean> = _isLoadingReservations

    private val _isLoadingProfile = MutableLiveData(true)
    val isLoadingProfile: LiveData<Boolean> = _isLoadingProfile

    init {
        loadInitialDummyData()
        startObservingClasses()
        startObservingReservations()
        startObservingUserProfile()
        startLoadingSafetyTimeout()
    }

    /**
     * Si Firestore no responde (sin red y sin caché), libera los skeletons tras
     * [LOADING_TIMEOUT_MS] para mostrar los datos de respaldo o el estado vacío.
     */
    private fun startLoadingSafetyTimeout() {
        viewModelScope.launch {
            delay(LOADING_TIMEOUT_MS)
            if (_isLoadingClasses.value == true) _isLoadingClasses.value = false
            if (_isLoadingReservations.value == true) _isLoadingReservations.value = false
            if (_isLoadingProfile.value == true) _isLoadingProfile.value = false
        }
    }

    /**
     * Retorna el conjunto de clases iniciales por defecto con horarios relativos al momento actual.
     */
    private fun getInitialClasses(): List<GymClass> {
        val now = java.time.ZonedDateTime.now()
        return listOf(
            GymClass(
                id = 1,
                name = "Spinning",
                startTime = now.plusDays(1).withHour(7).withMinute(0).toInstant().toString(),
                instructor = "Carlos López",
                availableSlots = 5
            ),
            GymClass(
                id = 2,
                name = "CrossFit",
                startTime = now.plusDays(2).withHour(18).withMinute(30).toInstant().toString(),
                instructor = "Ana Martínez",
                availableSlots = 3
            ),
            GymClass(
                id = 3,
                name = "Yoga",
                startTime = now.plusDays(3).withHour(8).withMinute(0).toInstant().toString(),
                instructor = "Laura García",
                availableSlots = 8
            ),
            GymClass(
                id = 4,
                name = "Zumba",
                startTime = now.plusDays(0).withHour(17).withMinute(0).toInstant().toString(),
                instructor = "Pedro Ruiz",
                availableSlots = 2
            ),
            GymClass(
                id = 5,
                name = "Pilates",
                startTime = now.plusDays(1).withHour(9).withMinute(0).toInstant().toString(),
                instructor = "María Torres",
                availableSlots = 6
            )
        )
    }

    /**
     * Carga el catálogo base de clases y la membresía del usuario.
     * Sirve como fallback inmediato para rendering offline o inicial.
     */
    private fun loadInitialDummyData() {
        _gymClasses.value = getInitialClasses()

        _membership.value = Membership(
            planName = "Plan Premium",
            isActive = true,
            expirationDate = "15 de Diciembre, 2026"
        )
    }

    /**
     * Escucha en tiempo real la colección `classes` de Firestore.
     * Si la colección está vacía, la siembra automáticamente.
     */
    private fun startObservingClasses() {
        classesObserveJob?.cancel()
        classesObserveJob = viewModelScope.launch {
            try {
                classRepository.seedInitialClassesIfEmpty()
            } catch (_: Exception) {
                // Si no hay permisos o no hay red aún, continuar con la observación
            }

            classRepository.observeActiveClasses()
                .catch { _isLoadingClasses.value = false /* Si Firestore está offline o hay error, conservar catálogo actual */ }
                .collectLatest { classes ->
                    if (classes.isNotEmpty()) {
                        rawClassesFromFirestore = classes
                        applyReservations(currentActiveReservationIds)
                    }
                    _isLoadingClasses.value = false
                }
        }
    }

    /**
     * Inicia la escucha reactiva en tiempo real de las reservas del usuario.
     * Cada vez que Make.com (o la propia app) inserta/modifica/elimina un
     * documento en la colección `reservations`, este Flow se dispara
     * automáticamente y la UI se actualiza sin intervención del usuario.
     */
    private fun startObservingReservations() {
        if (userId.isEmpty()) {
            _isLoadingReservations.value = false
            return
        }

        observeJob?.cancel()
        observeJob = viewModelScope.launch {
            reservationRepository.observeUserReservations(userId)
                .catch { _isLoadingReservations.value = false /* Si Firestore falla, mantener datos locales */ }
                .collectLatest { allReservations ->
                    val activeReservations = allReservations.filter { it.status == Reservation.STATUS_ACTIVE }
                    val currentIds = activeReservations.map { it.classId }.toSet()
                    val newIds: Set<Int>
                    val removedIds: Set<Int>

                    if (isInitialReservationLoad) {
                        // En la primera carga, registrar las reservas existentes silenciosamente
                        knownReservationIds.addAll(currentIds)
                        isInitialReservationLoad = false
                        newIds = emptySet()
                        removedIds = emptySet()
                    } else {
                        newIds = currentIds - knownReservationIds
                        removedIds = knownReservationIds - currentIds
                        // Detectar reservas añadidas recientemente (creadas por el servidor / Webhook)
                        for (reservation in activeReservations) {
                            if (reservation.classId !in knownReservationIds) {
                                knownReservationIds.add(reservation.classId)
                                val formattedTime = if (reservation.startTime.isNotEmpty()) {
                                    com.example.myapplication.utils.DateFormatter.formatToDayTime(reservation.startTime)
                                } else {
                                    ""
                                }
                                _notificationEvents.emit(
                                    NotificationEvent.Confirmed(
                                        classId = reservation.classId,
                                        className = reservation.className,
                                        instructor = reservation.instructor,
                                        formattedTime = formattedTime
                                    )
                                )
                            }
                        }
                        // Sincronizar identificadores activos si alguna reserva fue cancelada externamente
                        knownReservationIds.retainAll(currentIds)
                    }

                    // Programar / reprogramar / cancelar recordatorios en segundo plano (WorkManager).
                    // Cubre cancelaciones hechas por el administrador (la reserva desaparece de las activas).
                    try {
                        ClassReminderScheduler.syncReminders(
                            context = getApplication(),
                            reservations = activeReservations,
                            newClassIds = newIds,
                            removedClassIds = removedIds
                        )
                    } catch (e: Exception) {
                        android.util.Log.e("DashboardViewModel", "Error sincronizando recordatorios: ${e.message}", e)
                    }

                    applyReservations(currentIds)

                    // Actualizar lista de historial (asistidas y canceladas), ordenadas cronológicamente (más recientes primero)
                    val historyList = allReservations
                        .filter { it.status != Reservation.STATUS_ACTIVE }
                        .sortedWith(
                            compareByDescending<Reservation> { it.startTime }
                                .thenByDescending { it.attendedAt ?: it.reservedAt }
                        )
                    _historyReservations.value = historyList

                    _isLoadingReservations.value = false
                }
        }
    }

    /**
     * Inicia la escucha reactiva en tiempo real del perfil del usuario en Firestore (`users/{uid}`).
     * Sincroniza dinámicamente el nombre, correo, estadísticas y estado de membresía.
     */
    private fun startObservingUserProfile() {
        if (userId.isEmpty()) {
            _isLoadingProfile.value = false
            return
        }

        userObserveJob?.cancel()
        userObserveJob = viewModelScope.launch {
            userRepository.observeUserProfile(userId)
                .catch { _isLoadingProfile.value = false /* Si Firestore falla o está offline, mantener fallback local */ }
                .collectLatest { profile ->
                    _isLoadingProfile.value = false
                    if (profile != null) {
                        _userProfile.value = profile

                        // Sincronizar membresía real desde Firestore
                        val plan = if (profile.membershipType.startsWith("Plan", ignoreCase = true)) {
                            profile.membershipType
                        } else {
                            "Plan ${profile.membershipType}"
                        }
                        _membership.value = Membership(
                            planName = plan,
                            isActive = profile.membershipStatus.equals("Activo", ignoreCase = true),
                            expirationDate = profile.membershipExpiry
                        )
                    }
                }
        }
    }

    /**
     * Cruza las reservas activas (obtenidas de Firestore) con el catálogo local de clases
     * utilizando `classId` como identificador de unión.
     * Marca `isReserved = true` y decrementa los cupos disponibles de forma no acumulativa.
     */
    private fun applyReservations(reservedClassIds: Set<Int>) {
        // Partimos de los datos base (sin reservas) para evitar
        // decrementos acumulativos en availableSlots.
        currentActiveReservationIds = reservedClassIds
        val baseList = if (rawClassesFromFirestore.isNotEmpty()) rawClassesFromFirestore else getInitialClasses()
        val updatedClasses = baseList.map { gymClass ->
            if (gymClass.id in reservedClassIds) {
                gymClass.copy(isReserved = true, availableSlots = maxOf(0, gymClass.availableSlots - 1))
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
     * Inicia el proceso de reserva mediante Webhook.
     * Muestra estado de "Procesando..." en la UI (isLoading) hasta recibir respuesta.
     */
    fun reserveClass(classId: Int) {
        val currentList = _gymClasses.value?.toMutableList() ?: return
        val index = currentList.indexOfFirst { it.id == classId }

        if (index != -1) {
            val gymClass = currentList[index]
            if (!gymClass.isReserved && gymClass.availableSlots > 0 && !gymClass.isLoading) {
                // 1. Mostrar estado de carga en la UI local
                currentList[index] = gymClass.copy(isLoading = true)
                _gymClasses.value = currentList
                
                if (userId.isNotEmpty()) {
                    viewModelScope.launch {
                        try {
                            // 2. Ejecutar petición Webhook
                            reservationRepository.reserveClassViaWebhook(userId, gymClass)
                            android.util.Log.d("Webhook", "Reserva enviada exitosamente")
                            
                            // 3. Quitar estado de carga.
                            // NO ponemos isReserved = true, dejaremos que el SnapshotListener lo haga
                            val updatedList = _gymClasses.value?.toMutableList() ?: return@launch
                            val updatedIndex = updatedList.indexOfFirst { it.id == classId }
                            if (updatedIndex != -1) {
                                updatedList[updatedIndex] = updatedList[updatedIndex].copy(isLoading = false)
                                _gymClasses.value = updatedList
                            }
                            
                        } catch (e: Exception) {
                            android.util.Log.e("Webhook", "Error al guardar reserva: ${e.message}", e)
                            
                            // Revertir el estado de carga
                            val revertList = _gymClasses.value?.toMutableList() ?: return@launch
                            val revertIndex = revertList.indexOfFirst { it.id == classId }
                            if (revertIndex != -1) {
                                revertList[revertIndex] = revertList[revertIndex].copy(isLoading = false)
                                _gymClasses.value = revertList
                            }
                            
                            // Notificar a la UI
                            _errorEvents.emit("Error de conexión: No se pudo enviar la reserva.")
                        }
                    }
                }
            }
        }
    }

    /**
     * Reserva una clase por nombre (usado por el asistente de voz).
     * Busca la clase por nombre (case-insensitive) y envía Webhook.
     *
     * @return La GymClass sobre la cual se disparó el webhook, o null si no se pudo.
     */
    suspend fun reserveClassByName(className: String): GymClass? {
        val currentList = _gymClasses.value?.toMutableList() ?: return null
        val index = currentList.indexOfFirst {
            it.name.equals(className, ignoreCase = true)
        }

        if (index == -1) return null

        val gymClass = currentList[index]
        if (gymClass.isReserved || gymClass.availableSlots <= 0 || gymClass.isLoading) return null

        // Mostrar estado de carga (el asistente hablará asumiendo que procesa)
        currentList[index] = gymClass.copy(isLoading = true)
        _gymClasses.postValue(currentList)

        // Petición Webhook
        if (userId.isNotEmpty()) {
            try {
                reservationRepository.reserveClassViaWebhook(userId, gymClass)
                android.util.Log.d("Webhook", "Reserva (voz) enviada exitosamente")
                
                // Éxito: Quitamos carga
                val updatedList = _gymClasses.value?.toMutableList() ?: return gymClass
                val updatedIndex = updatedList.indexOfFirst { it.id == gymClass.id }
                if (updatedIndex != -1) {
                    updatedList[updatedIndex] = updatedList[updatedIndex].copy(isLoading = false)
                    _gymClasses.postValue(updatedList)
                }
                
            } catch (e: Exception) { 
                android.util.Log.e("Webhook", "Error (voz) al guardar reserva: ${e.message}", e)
                
                // Revertir carga
                val revertList = _gymClasses.value?.toMutableList()
                if (revertList != null) {
                    val revertIndex = revertList.indexOfFirst { it.id == gymClass.id }
                    if (revertIndex != -1) {
                        revertList[revertIndex] = revertList[revertIndex].copy(isLoading = false)
                        _gymClasses.postValue(revertList)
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
                            knownReservationIds.remove(classId)
                            ClassReminderScheduler.cancelReminder(getApplication(), classId)
                            _notificationEvents.emit(
                                NotificationEvent.Cancelled(classId, gymClass.name)
                            )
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
                knownReservationIds.remove(gymClass.id)
                ClassReminderScheduler.cancelReminder(getApplication(), gymClass.id)
                _notificationEvents.emit(
                    NotificationEvent.Cancelled(gymClass.id, gymClass.name)
                )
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
            "• ${gymClass.name} — ${com.example.myapplication.utils.DateFormatter.formatToDayTime(gymClass.startTime)} (${gymClass.instructor})"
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
            "• ${gymClass.name} — ${com.example.myapplication.utils.DateFormatter.formatToDayTime(gymClass.startTime)} (${gymClass.instructor}) [$status]"
        }
    }

    /** Limpia el último evento de clase reservada */
    fun clearLastReservedClass() {
        _lastReservedClass.value = null
    }

    /**
     * Actualiza la información personal, biométrica y de contacto del usuario en Firestore.
     * Si el nombre visible cambió, también sincroniza el perfil en Firebase Auth.
     *
     * @param displayName Nombre visible del usuario
     * @param weight Peso corporal en kilogramos
     * @param height Estatura en centímetros
     * @param fitnessGoal Objetivo fitness principal
     * @param emergencyContact Nombre y teléfono de contacto de emergencia
     * @param onResult Callback invocado al finalizar con el resultado booleano y mensaje de error opcional
     */
    fun updateProfileDetails(
        displayName: String,
        weight: Double,
        height: Double,
        fitnessGoal: String,
        emergencyContact: String,
        onResult: (Boolean, String?) -> Unit
    ) {
        if (userId.isEmpty()) {
            onResult(false, "No hay una sesión de usuario activa")
            return
        }

        viewModelScope.launch {
            try {
                val result = userRepository.updateProfileDetails(
                    uid = userId,
                    displayName = displayName,
                    weight = weight,
                    height = height,
                    fitnessGoal = fitnessGoal,
                    emergencyContact = emergencyContact
                )

                if (result.isSuccess) {
                    // Si el nombre cambió, sincronizar también en Firebase Auth
                    if (displayName.isNotEmpty() && displayName != currentUser?.displayName) {
                        val profileUpdates = userProfileChangeRequest {
                            this.displayName = displayName
                        }
                        currentUser?.updateProfile(profileUpdates)
                    }
                    onResult(true, null)
                } else {
                    val errorMsg = result.exceptionOrNull()?.message ?: "Error al actualizar perfil"
                    onResult(false, errorMsg)
                }
            } catch (e: Exception) {
                onResult(false, e.message ?: "Error inesperado al guardar datos")
            }
        }
    }

    companion object {
        /** Tiempo máximo que se muestran los skeletons si Firestore no responde. */
        private const val LOADING_TIMEOUT_MS = 8_000L
    }
}
