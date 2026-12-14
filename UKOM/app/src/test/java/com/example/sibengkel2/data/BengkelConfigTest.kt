package com.example.sibengkel2.data

import org.junit.Assert.assertEquals
import org.junit.Test

class BengkelConfigTest {
    @Test
    fun rupiahFormattingUsesIndonesianThousandsSeparators() {
        assertEquals("Rp 1.200.000", BengkelConfig.formatRupiah(1_200_000L))
    }

    @Test
    fun vehicleCategoryInferenceHandlesKnownCarExamplesAndDefaultsToMotor() {
        assertEquals(KategoriKendaraan.MOTOR, KategoriKendaraan.infer("Honda", "Beat"))
        assertEquals(KategoriKendaraan.MOBIL, KategoriKendaraan.infer("Toyota", "Avanza"))
        assertEquals(KategoriKendaraan.MOTOR, KategoriKendaraan.infer("Merek Baru", "Model Baru"))
    }
}
