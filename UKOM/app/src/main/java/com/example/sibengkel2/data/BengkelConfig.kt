package com.example.sibengkel2.data

import java.text.NumberFormat
import java.util.Locale

data class LayananBengkel(
    val name: String,
    val estimatedPrices: Map<KategoriKendaraan, Long>,
    val description: String = "",
    val categoryHint: KategoriKendaraan? = null
)

object BengkelConfig {
    const val NAME = "SI BENGKEL"

    fun formatRupiah(amount: Long): String =
        "Rp ${NumberFormat.getIntegerInstance(Locale.forLanguageTag("id-ID")).format(amount)}"
}
