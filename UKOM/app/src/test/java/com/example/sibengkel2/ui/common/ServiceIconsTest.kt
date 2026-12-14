package com.example.sibengkel2.ui.common

import com.example.sibengkel2.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class ServiceIconsTest {
    @Test
    fun mapsSeederServiceNames() {
        assertEquals(android.R.drawable.ic_menu_manage, ServiceIcons.forName("Servis Berkala"))
        assertEquals(R.drawable.ic_service_filter, ServiceIcons.forName("Ganti Oli + Filter"))
        assertEquals(R.drawable.ic_service_busi, ServiceIcons.forName("Tune Up dan Injeksi"))
        assertEquals(R.drawable.ic_service_ban, ServiceIcons.forName("Ganti Ban"))
        assertEquals(R.drawable.ic_service_rem, ServiceIcons.forName("Servis Rem"))
        assertEquals(R.drawable.ic_service_rem, ServiceIcons.forName("Cek Rem dan Suspensi"))
        assertEquals(R.drawable.ic_service_gardan, ServiceIcons.forName("Ganti Oli Mesin dan Gardan"))
    }

    @Test
    fun trimsAndIgnoresCaseForBan() {
        assertEquals(R.drawable.ic_service_ban, ServiceIcons.forName("ganti ban"))
        assertEquals(R.drawable.ic_service_ban, ServiceIcons.forName("GANTI BAN"))
        assertEquals(R.drawable.ic_service_ban, ServiceIcons.forName(" Ganti Ban "))
    }

    @Test
    fun fallbackIsNotOneOfNewIcons() {
        val fallback = ServiceIcons.forName("layanan lain")
        assertNotEquals(R.drawable.ic_service_oli, fallback)
        assertNotEquals(R.drawable.ic_service_busi, fallback)
        assertNotEquals(R.drawable.ic_service_rem, fallback)
        assertNotEquals(R.drawable.ic_service_ban, fallback)
        assertNotEquals(R.drawable.ic_service_filter, fallback)
        assertNotEquals(R.drawable.ic_service_gardan, fallback)
    }
}
