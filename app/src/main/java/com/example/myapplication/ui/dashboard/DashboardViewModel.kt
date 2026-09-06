package com.example.myapplication.ui.dashboard

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.map
import com.example.myapplication.data.model.GymClass
import com.example.myapplication.data.model.Membership

/**
 * ViewModel compartido del Dashboard.
 * Se usa como SharedViewModel (scoped a la Activity) para que
 * DashboardFragment y ReservationsFragment compartan los mismos datos.
 *
 * En fases futuras, aquí se inyectará un Repository que conecte a Firebase/Room.
 */
class DashboardViewModel : ViewModel() {

    /** Nombre del usuario simulado */
    val userName: String = "Juan"

    private val _gymClasses = MutableLiveData<List<GymClass>>()
    val gymClasses: LiveData<List<GymClass>> = _gymClasses

    /** Lista derivada: solo las clases que el usuario ha reservado */
    val reservedClasses: LiveData<List<GymClass>> = _gymClasses.map { classes ->
        classes.filter { it.isReserved }
    }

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
                availableSlots = 5
            ),
            GymClass(
                id = 2,
                name = "CrossFit",
                schedule = "Mar-Jue 6:30 PM",
                instructor = "Ana Martínez",
                availableSlots = 3
            ),
            GymClass(
                id = 3,
                name = "Yoga",
                schedule = "Lun-Mié 8:00 AM",
                instructor = "Laura García",
                availableSlots = 8
            ),
            GymClass(
                id = 4,
                name = "Zumba",
                schedule = "Mar-Jue-Sáb 5:00 PM",
                instructor = "Pedro Ruiz",
                availableSlots = 2
            ),
            GymClass(
                id = 5,
                name = "Pilates",
                schedule = "Lun-Vie 9:00 AM",
                instructor = "María Torres",
                availableSlots = 6
            )
        )

        _membership.value = Membership(
            planName = "Plan Premium",
            isActive = true,
            expirationDate = "15 de Diciembre, 2026"
        )
    }

    /**
     * Simula la reserva de una clase.
     * @return El nombre de la clase reservada, o cadena vacía si no se pudo reservar.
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
     * @return El nombre de la clase cancelada, o cadena vacía si no se pudo cancelar.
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
