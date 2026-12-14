package com.example.sibengkel2.ui.common

import com.example.sibengkel2.R
import org.junit.Assert.assertEquals
import org.junit.Test

class VehicleIconsTest {
    @Test
    fun mapsVehicleTypes() {
        assertEquals(R.drawable.ic_vehicle_motor, VehicleIcons.forType("Motor"))
        assertEquals(R.drawable.ic_vehicle_motor, VehicleIcons.forType("motor"))
        assertEquals(R.drawable.ic_vehicle_mobil, VehicleIcons.forType("Mobil"))
        assertEquals(R.drawable.ic_vehicle_mobil_sm, VehicleIcons.forTypeSmall("car"))
    }

    @Test
    fun unknownTypeUsesFallback() {
        assertEquals(android.R.drawable.ic_menu_directions, VehicleIcons.forType(null))
        assertEquals(android.R.drawable.ic_menu_directions, VehicleIcons.forTypeSmall(""))
    }
}
