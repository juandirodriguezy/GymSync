package com.example.myapplication.ui.dashboard

import androidx.lifecycle.LiveData
import androidx.lifecycle.MediatorLiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.map
import com.example.myapplication.data.model.GymClass
import com.example.myapplication.data.model.Membership
import com.google.firebase.auth.FirebaseAuth

/**
 * ViewModel compartido (scoped a la Activity).
 * Gestiona las clases del gimnasio, membresía, horario por día,
 * y datos del perfil. Los datos del usuario vienen de Firebase Auth.
 */
class DashboardViewModel : ViewModel() {

    // ── Datos del usuario (desde Firebase Auth) ──
    private val currentUser = FirebaseAuth.getInstance().currentUser
    val userName: String = currentUser?.displayName?.split(" ")?.firstOrNull() ?: "Usuario"
    val userFullName: String = currentUser?.displayName ?: "Usuario"
    val userEmail: String = currentUser?.email ?: ""
    val classesThisMonth: Int = 12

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

    init {
        loadDummyData()
    }

    /**
     * Carga datos quemados en listas estáticas.
     * Simula lo que en el futuro vendría de un repositorio remoto/local.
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

    /** Cambia el día seleccionado en la pantalla de Horario */
    fun selectDay(day: String) {
        _selectedDay.value = day
    }

    /**
     * Simula la reserva de una clase.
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
                return gymClass.name
            }
        }
        return ""
    }

    /**
     * Cancela una reserva existente y restaura el cupo.
     * @return El nombre de la clase cancelada, o cadena vacía si no se pudo.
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
                return gymClass.name
            }
        }
        return ""
    }
}
