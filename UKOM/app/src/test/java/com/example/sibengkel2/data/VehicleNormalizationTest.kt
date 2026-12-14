package com.example.sibengkel2.data

import org.junit.Assert.assertEquals
import org.junit.Test

class VehicleNormalizationTest {
    @Test
    fun licensePlatesIgnorePunctuationWhitespaceAndCase() {
        assertEquals(
            normalizeLicensePlate("b 1234 abc"),
            normalizeLicensePlate("B-1234.ABC")
        )
        assertEquals("B1234ABC", normalizeLicensePlate("B1234ABC"))
        assertEquals(true, isValidLicensePlate("b 1234 abc"))
        assertEquals(false, isValidLicensePlate("12345"))
    }
}
