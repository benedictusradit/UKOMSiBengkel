package com.example.sibengkel2.data

import org.junit.Assert.assertEquals
import org.junit.Test

class RiwayatPaymentStatusTest {
    private fun booking(status: BookingStatus, paymentStatus: String?) = RiwayatServis(
        id = "1",
        bookingId = "1",
        bengkelName = "SiBengkel",
        bengkelAddress = "Jl. Contoh",
        serviceType = "Servis Berkala",
        date = "2026-12-01, 10:00",
        vehicleName = "Honda Beat - 2020 | B 1234 CD",
        totalBiaya = 65_000L,
        status = status,
        paymentStatus = paymentStatus
    )

    @Test
    fun completedServiceIsShownAsLunas() {
        assertEquals("Lunas", booking(BookingStatus.COMPLETED, "pending").paymentLabel)
        assertEquals("Lunas", booking(BookingStatus.COMPLETED, null).paymentLabel)
    }

    @Test
    fun paidPaymentIsShownAsLunas() {
        assertEquals("Lunas", booking(BookingStatus.CONFIRMED, "paid").paymentLabel)
    }

    @Test
    fun pendingPaymentIsShownAsWaiting() {
        assertEquals("Menunggu Pembayaran", booking(BookingStatus.PENDING, "pending").paymentLabel)
    }

    @Test
    fun unpaidBookingIsShownAsBelumLunas() {
        assertEquals("Belum Lunas", booking(BookingStatus.IN_PROGRESS, "expired").paymentLabel)
        assertEquals("Belum Lunas", booking(BookingStatus.CONFIRMED, null).paymentLabel)
    }
}
