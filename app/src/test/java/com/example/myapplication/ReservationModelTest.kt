package com.example.myapplication

import com.example.myapplication.data.model.Reservation
import org.junit.Assert.*
import org.junit.Test

/**
 * Pruebas unitarias para el modelo [Reservation].
 * Valida la construcción de IDs deterministas (requeridos por las reglas de seguridad de Firestore),
 * los predicados de estado y la serialización a Map para Firestore.
 */
class ReservationModelTest {

    @Test
    fun buildId_constructsDeterministicUserIdClassIdFormat() {
        val userId = "usr_client_999"
        val classId = 42

        val expectedId = "usr_client_999_42"
        val actualId = Reservation.buildId(userId, classId)

        assertEquals("El ID determinista debe ser {userId}_{classId}", expectedId, actualId)
    }

    @Test
    fun isAttended_returnsTrueOnlyWhenStatusIsAttended() {
        val attendedReservation = Reservation(status = Reservation.STATUS_ATTENDED)
        assertTrue(attendedReservation.isAttended)

        val activeReservation = Reservation(status = Reservation.STATUS_ACTIVE)
        assertFalse(activeReservation.isAttended)

        val cancelledReservation = Reservation(status = Reservation.STATUS_CANCELLED)
        assertFalse(cancelledReservation.isAttended)
    }

    @Test
    fun isCancelled_returnsTrueOnlyWhenStatusIsCancelled() {
        val cancelledReservation = Reservation(status = Reservation.STATUS_CANCELLED)
        assertTrue(cancelledReservation.isCancelled)

        val activeReservation = Reservation(status = Reservation.STATUS_ACTIVE)
        assertFalse(activeReservation.isCancelled)
    }

    @Test
    fun isCancelledByAdmin_returnsTrueOnlyWhenCancelledByAdmin() {
        val adminCancelled = Reservation(cancelledBy = Reservation.CANCELLED_BY_ADMIN)
        assertTrue(adminCancelled.isCancelledByAdmin)

        val userCancelled = Reservation(cancelledBy = "user")
        assertFalse(userCancelled.isCancelledByAdmin)

        val emptyCancelled = Reservation(cancelledBy = "")
        assertFalse(emptyCancelled.isCancelledByAdmin)
    }

    @Test
    fun toMap_serializesCoreFieldsCorrectly() {
        val reservation = Reservation(
            userId = "usr_100",
            classId = 5,
            className = "Crossfit Intenso",
            instructor = "Carlos Trainer",
            startTime = "2026-10-14T10:00:00Z",
            status = Reservation.STATUS_ACTIVE
        )

        val map = reservation.toMap()

        assertEquals("usr_100", map["userId"])
        assertEquals(5, map["classId"])
        assertEquals("Crossfit Intenso", map["className"])
        assertEquals("Carlos Trainer", map["instructor"])
        assertEquals("2026-10-14T10:00:00Z", map["startTime"])
        assertEquals(Reservation.STATUS_ACTIVE, map["status"])
        assertFalse("No debe contener cancelledBy si está vacío", map.containsKey("cancelledBy"))
        assertFalse("No debe contener attendedAt si es null", map.containsKey("attendedAt"))
    }

    @Test
    fun toMap_includesCancelledByWhenSpecified() {
        val reservation = Reservation(
            userId = "usr_100",
            classId = 5,
            status = Reservation.STATUS_CANCELLED,
            cancelledBy = Reservation.CANCELLED_BY_ADMIN
        )

        val map = reservation.toMap()
        assertEquals(Reservation.CANCELLED_BY_ADMIN, map["cancelledBy"])
    }
}
