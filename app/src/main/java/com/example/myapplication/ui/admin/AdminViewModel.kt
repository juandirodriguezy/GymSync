package com.example.myapplication.ui.admin

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.myapplication.data.model.GymClass
import com.example.myapplication.data.model.Reservation
import com.example.myapplication.data.model.UserProfile
import com.example.myapplication.data.repository.ClassRepository
import com.example.myapplication.data.repository.ReservationRepository
import com.example.myapplication.data.repository.UserRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Modelo de vista que asocia una reserva con los datos del perfil del alumno inscrito.
 */
data class EnrolledStudent(
    val reservation: Reservation,
    val userProfile: UserProfile?
)

/**
 * ViewModel para el Panel de Administración de GymSync.
 *
 * Gestiona el catálogo de clases (crear, editar, eliminar lógicamente)
 * y la toma de asistencia de los alumnos inscritos por clase.
 */
class AdminViewModel : ViewModel() {

    private val classRepository = ClassRepository()
    private val reservationRepository = ReservationRepository()
    private val userRepository = UserRepository()

    // ── Catálogo de clases activas ──
    private val _classes = MutableLiveData<List<GymClass>>(emptyList())
    val classes: LiveData<List<GymClass>> = _classes

    private val _isLoadingClasses = MutableLiveData(true)
    val isLoadingClasses: LiveData<Boolean> = _isLoadingClasses

    // ── Clase seleccionada para control de asistencia ──
    private val _selectedClass = MutableLiveData<GymClass?>()
    val selectedClass: LiveData<GymClass?> = _selectedClass

    // ── Alumnos inscritos en la clase seleccionada ──
    private val _attendanceList = MutableLiveData<List<EnrolledStudent>>(emptyList())
    val attendanceList: LiveData<List<EnrolledStudent>> = _attendanceList

    private val _isLoadingAttendance = MutableLiveData(false)
    val isLoadingAttendance: LiveData<Boolean> = _isLoadingAttendance

    // ── Mensajes informativos / errores ──
    private val _statusMessage = MutableLiveData<String?>()
    val statusMessage: LiveData<String?> = _statusMessage

    private var classesJob: Job? = null
    private var attendanceJob: Job? = null

    // Cache de perfiles de usuario para evitar múltiples consultas al mismo alumno
    private val userProfileCache = mutableMapOf<String, UserProfile?>()

    init {
        observeClasses()
    }

    /**
     * Escucha en tiempo real todas las clases activas en Firestore.
     */
    private fun observeClasses() {
        classesJob?.cancel()
        classesJob = viewModelScope.launch {
            _isLoadingClasses.value = true
            classRepository.observeActiveClasses()
                .catch { e ->
                    _isLoadingClasses.value = false
                    _statusMessage.value = "Error al cargar clases: ${e.message}"
                }
                .collectLatest { list ->
                    _classes.value = list
                    _isLoadingClasses.value = false

                    // Si la clase seleccionada actualmente fue modificada o eliminada, actualizar la referencia
                    val currentSelected = _selectedClass.value
                    if (currentSelected != null) {
                        val matching = list.firstOrNull { it.id == currentSelected.id }
                        if (matching != null) {
                            _selectedClass.value = matching
                        } else if (!list.any { it.id == currentSelected.id }) {
                            // La clase fue eliminada
                            _selectedClass.value = null
                            _attendanceList.value = emptyList()
                        }
                    }
                }
        }
    }

    /**
     * Selecciona una clase para visualizar y gestionar la asistencia de los alumnos inscritos.
     */
    fun selectClassForAttendance(gymClass: GymClass) {
        _selectedClass.value = gymClass
        observeAttendance(gymClass.id)
    }

    /**
     * Escucha en tiempo real las reservas para la clase especificada y resuelve
     * los nombres y correos de los alumnos desde `users/{userId}`.
     */
    private fun observeAttendance(classId: Int) {
        attendanceJob?.cancel()
        attendanceJob = viewModelScope.launch {
            _isLoadingAttendance.value = true
            reservationRepository.observeReservationsForClass(classId)
                .catch { e ->
                    _isLoadingAttendance.value = false
                    _statusMessage.value = "Error al cargar alumnos: ${e.message}"
                }
                .collectLatest { reservations ->
                    val enrolledList = reservations.map { reservation ->
                        val cachedProfile = userProfileCache[reservation.userId]
                        val profile = if (cachedProfile != null) {
                            cachedProfile
                        } else {
                            val loaded = userRepository.getUserProfile(reservation.userId)
                            userProfileCache[reservation.userId] = loaded
                            loaded
                        }
                        EnrolledStudent(reservation = reservation, userProfile = profile)
                    }
                    _attendanceList.value = enrolledList
                    _isLoadingAttendance.value = false
                }
        }
    }

    /**
     * Crea una nueva clase o actualiza una existente en Firestore.
     *
     * @param name Nombre de la clase.
     * @param instructor Nombre del instructor.
     * @param startTime Fecha y hora de inicio en formato ISO-8601 UTC.
     * @param availableSlots Cupos disponibles.
     * @param existingId ID de la clase si es edición, o null si es creación.
     * @param onResult Callback invocado al terminar con (éxito, mensaje de error opcional).
     */
    fun saveClass(
        name: String,
        instructor: String,
        startTime: String,
        availableSlots: Int,
        existingId: Int? = null,
        onResult: (Boolean, String?) -> Unit
    ) {
        viewModelScope.launch {
            try {
                if (existingId == null) {
                    // Creación: obtener siguiente ID numérico disponible
                    val nextId = classRepository.getNextClassId()
                    val newClass = GymClass(
                        id = nextId,
                        name = name.trim(),
                        startTime = startTime,
                        instructor = instructor.trim(),
                        availableSlots = availableSlots,
                        active = true
                    )
                    val result = classRepository.createClass(newClass)
                    if (result.isSuccess) {
                        onResult(true, null)
                    } else {
                        onResult(false, result.exceptionOrNull()?.message ?: "Error al crear clase")
                    }
                } else {
                    // Edición: conservar ID original e inmutable
                    val updatedClass = GymClass(
                        id = existingId,
                        name = name.trim(),
                        startTime = startTime,
                        instructor = instructor.trim(),
                        availableSlots = availableSlots,
                        active = true
                    )
                    val result = classRepository.updateClass(updatedClass)
                    if (result.isSuccess) {
                        onResult(true, null)
                    } else {
                        onResult(false, result.exceptionOrNull()?.message ?: "Error al actualizar clase")
                    }
                }
            } catch (e: Exception) {
                onResult(false, e.message ?: "Error inesperado al guardar la clase")
            }
        }
    }

    /**
     * Elimina lógicamente una clase (`active = false`) y cancela en cascada
     * todas las reservas activas asociadas a dicha clase.
     */
    fun deleteClass(classId: Int, onResult: (Boolean, String?) -> Unit) {
        viewModelScope.launch {
            try {
                // 1. Borrado lógico en Firestore
                val deleteResult = classRepository.deleteClass(classId)
                if (deleteResult.isFailure) {
                    onResult(false, deleteResult.exceptionOrNull()?.message ?: "Error al desactivar la clase")
                    return@launch
                }

                // 2. Cancelar reservas activas en cascada
                val cancelResult = reservationRepository.cancelActiveReservationsForClass(classId)
                val cancelledCount = cancelResult.getOrDefault(0)

                onResult(true, "Clase eliminada. Se cancelaron $cancelledCount reservas activas.")
            } catch (e: Exception) {
                onResult(false, e.message ?: "Error inesperado al eliminar la clase")
            }
        }
    }

    /**
     * Marca la asistencia de un alumno de forma atómica en Firestore:
     * actualiza el estado de la reserva a `attended` e incrementa
     * las clases asistidas en el perfil del usuario.
     */
    fun markAttendance(student: EnrolledStudent, onResult: (Boolean, String?) -> Unit) {
        viewModelScope.launch {
            try {
                val result = reservationRepository.markAttendance(
                    reservationId = student.reservation.id,
                    userId = student.reservation.userId
                )
                if (result.isSuccess) {
                    onResult(true, null)
                } else {
                    onResult(false, result.exceptionOrNull()?.message ?: "Error al registrar asistencia")
                }
            } catch (e: Exception) {
                onResult(false, e.message ?: "Error inesperado al registrar asistencia")
            }
        }
    }

    /**
     * Limpia el mensaje de estado actual.
     */
    fun clearStatusMessage() {
        _statusMessage.value = null
    }
}
