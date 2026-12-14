package com.example.sibengkel2.data

import java.util.Locale

fun normalizeLicensePlate(value: String): String =
    value.uppercase(Locale.ROOT).filter { it in 'A'..'Z' || it in '0'..'9' }

fun isValidLicensePlate(value: String): Boolean =
    normalizeLicensePlate(value).matches(Regex("^[A-Z]{1,2}[0-9]{1,4}[A-Z]{0,3}$"))

/**
 * Data models untuk aplikasi SiBengkel
 * Mendukung 10 fitur utama aplikasi
 */

// ==================== PROMO ====================
data class Promo(
    val id: String,
    val title: String,
    val description: String,
    val discount: String,
    val validUntil: String,
    val serviceType: String,
    val discountPercent: Int = 0,
    val discountAmount: Long = 0L,
    val vehicleCategory: String? = null
)

// ==================== KENDARAAN ====================
enum class KategoriKendaraan(val label: String) {
    MOTOR("Motor"),
    MOBIL("Mobil");

    companion object {
        fun infer(brand: String, model: String): KategoriKendaraan {
            val normalizedBrand = brand.trim().lowercase(Locale.ROOT)
            val normalizedModel = model.trim().lowercase(Locale.ROOT)
            val carBrands = setOf(
                "toyota", "daihatsu", "mitsubishi", "nissan", "mazda", "hyundai",
                "kia", "wuling", "mercedes", "bmw", "chevrolet", "isuzu", "ford",
                "volkswagen", "lexus", "jeep", "subaru", "peugeot"
            )
            val carModels = setOf(
                "avanza", "xenia", "innova", "fortuner", "pajero", "brio", "jazz",
                "civic", "mobilio", "ertiga", "xl7", "sigra", "ayla", "calya",
                "terios", "rush", "alphard", "sienta", "yaris", "kijang"
            )
            return if (
                normalizedBrand in carBrands ||
                carModels.any { normalizedModel.contains(it) } ||
                normalizedModel.contains("mobil")
            ) {
                MOBIL
            } else {
                MOTOR
            }
        }
    }
}

data class Kendaraan(
    val id: String,
    val brand: String,
    val model: String,
    val year: String,
    val licensePlate: String,
    val isDefault: Boolean = false,
    val category: KategoriKendaraan = KategoriKendaraan.infer(brand, model)
) {
    val displayLabel: String
        get() = "$brand $model - $year | $licensePlate"
}

// ==================== BOOKING ====================
enum class BookingStatus {
    PENDING,
    CONFIRMED,
    IN_PROGRESS,
    COMPLETED,
    CANCELLED,
    UNKNOWN
}

// ==================== RIWAYAT SERVIS ====================
data class RiwayatServis(
    val id: String,
    val bookingId: String,
    val bengkelName: String,
    val bengkelAddress: String,
    val serviceType: String,
    val date: String,
    val vehicleName: String,
    val totalBiaya: Long?,
    val status: BookingStatus,
    val rating: Int? = null, // 1-5 rating yang diberikan user
    val userId: String = "",
    val createdAt: Long = 0L,
    val vehicleCategory: KategoriKendaraan = KategoriKendaraan.MOTOR,
    val notes: String = "",
    val promoTitle: String? = null,
    val vehicleBrand: String = "",
    val vehicleModel: String = "",
    val vehicleYear: String = "",
    val vehiclePlate: String = "",
    val paymentStatus: String? = null
) {
    /** Status pembayaran yang ditampilkan di riwayat: servis selesai berarti sudah lunas. */
    val paymentLabel: String
        get() = when {
            status == BookingStatus.COMPLETED || paymentStatus == "paid" -> "Lunas"
            paymentStatus == "pending" -> "Menunggu Pembayaran"
            else -> "Belum Lunas"
        }
}

data class ServiceStats(
    val total: Int = 0,
    val completed: Int = 0
)

// ==================== REVIEW & RATING ====================
// ==================== USER PROFILE ====================
data class UserProfile(
    val id: String,
    val name: String,
    val email: String,
    val phone: String,
    val photoUrl: String,
    val vehicles: List<Kendaraan>
)
