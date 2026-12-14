package com.example.sibengkel2.ui.common

import androidx.annotation.DrawableRes
import com.example.sibengkel2.R

object VehicleIcons {
    @DrawableRes
    fun forType(type: String?): Int {
        val normalized = type?.trim().orEmpty().lowercase()
        if ("mobil" in normalized || "car" in normalized) return R.drawable.ic_vehicle_mobil
        if ("motor" in normalized) return R.drawable.ic_vehicle_motor
        return android.R.drawable.ic_menu_directions
    }

    @DrawableRes
    fun forTypeSmall(type: String?): Int {
        val normalized = type?.trim().orEmpty().lowercase()
        if ("mobil" in normalized || "car" in normalized) return R.drawable.ic_vehicle_mobil_sm
        if ("motor" in normalized) return R.drawable.ic_vehicle_motor_sm
        return android.R.drawable.ic_menu_directions
    }
}
