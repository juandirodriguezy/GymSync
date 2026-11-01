package com.example.myapplication

import com.example.myapplication.data.model.BmiCategory
import com.example.myapplication.data.model.UserProfile
import org.junit.Assert.*
import org.junit.Test

/**
 * Pruebas unitarias para [UserProfile].
 * Valida la lógica de dominio: cálculo biométrico de IMC, categorización según la OMS,
 * verificación estricta de roles administrativos y serialización hacia Firestore.
 */
class UserProfileTest {

    @Test
    fun calculateBmi_validWeightAndHeight_calculatesAccurately() {
        val user = UserProfile(weight = 70.0, height = 175.0)
        val bmi = user.calculateBmi()

        assertNotNull("El IMC no debe ser nulo para valores válidos", bmi)
        assertEquals(22.857, bmi!!, 0.01)
    }

    @Test
    fun calculateBmi_zeroOrNegativeValues_returnsNullSafely() {
        val userZeroWeight = UserProfile(weight = 0.0, height = 175.0)
        assertNull(userZeroWeight.calculateBmi())

        val userZeroHeight = UserProfile(weight = 70.0, height = 0.0)
        assertNull(userZeroHeight.calculateBmi())

        val userNegative = UserProfile(weight = -70.0, height = -175.0)
        assertNull(userNegative.calculateBmi())
    }

    @Test
    fun getBmiCategory_classifiesAllStandardRangesCorrectly() {
        // Bajo peso (< 18.5)
        val underweight = UserProfile(weight = 45.0, height = 175.0)
        assertEquals(BmiCategory.UNDERWEIGHT, underweight.getBmiCategory())

        // Normal (18.5 a 24.9)
        val normal = UserProfile(weight = 70.0, height = 175.0)
        assertEquals(BmiCategory.NORMAL, normal.getBmiCategory())

        // Sobrepeso (25.0 a 29.9)
        val overweight = UserProfile(weight = 85.0, height = 175.0)
        assertEquals(BmiCategory.OVERWEIGHT, overweight.getBmiCategory())

        // Obesidad (>= 30.0)
        val obesity = UserProfile(weight = 110.0, height = 175.0)
        assertEquals(BmiCategory.OBESITY, obesity.getBmiCategory())

        // Desconocido (sin datos registrados)
        val unknown = UserProfile(weight = 0.0, height = 0.0)
        assertEquals(BmiCategory.UNKNOWN, unknown.getBmiCategory())
    }

    @Test
    fun isAdmin_validatesRoleCaseInsensitively() {
        val adminLower = UserProfile(role = "admin")
        assertTrue(adminLower.isAdmin)

        val adminUpper = UserProfile(role = "ADMIN")
        assertTrue(adminUpper.isAdmin)

        val adminMixed = UserProfile(role = "Admin")
        assertTrue(adminMixed.isAdmin)

        val client = UserProfile(role = "client")
        assertFalse(client.isAdmin)

        val emptyRole = UserProfile(role = "")
        assertFalse(emptyRole.isAdmin)
    }

    @Test
    fun toMap_containsAllEssentialFirestoreFields() {
        val user = UserProfile(
            uid = "usr_test_123",
            displayName = "Juan Pérez",
            email = "juan@test.com",
            role = "client",
            weight = 75.5,
            height = 180.0
        )
        val map = user.toMap()

        assertEquals("usr_test_123", map["uid"])
        assertEquals("Juan Pérez", map["displayName"])
        assertEquals("juan@test.com", map["email"])
        assertEquals("client", map["role"])
        assertEquals(75.5, map["weight"])
        assertEquals(180.0, map["height"])
        assertTrue(map.containsKey("membershipType"))
        assertTrue(map.containsKey("membershipStatus"))
        assertTrue(map.containsKey("joinDate"))
    }
}
