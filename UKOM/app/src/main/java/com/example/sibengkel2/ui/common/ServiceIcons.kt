package com.example.sibengkel2.ui.common

import androidx.annotation.DrawableRes
import com.example.sibengkel2.R

object ServiceIcons {
    private val wholeBan = Regex("\\bban\\b", RegexOption.IGNORE_CASE)
    private val wholeRem = Regex("\\brem\\b", RegexOption.IGNORE_CASE)
    private val wholeOli = Regex("\\boli\\b", RegexOption.IGNORE_CASE)

    @DrawableRes
    fun forName(name: String?): Int {
        val normalized = name?.trim().orEmpty().lowercase()
        if (normalized.isEmpty()) return android.R.drawable.ic_menu_manage
        if ("gardan" in normalized) return R.drawable.ic_service_gardan
        if ("filter" in normalized) return R.drawable.ic_service_filter
        if (wholeBan.containsMatchIn(normalized)) return R.drawable.ic_service_ban
        if (wholeRem.containsMatchIn(normalized) || "suspensi" in normalized) return R.drawable.ic_service_rem
        if ("tune" in normalized || "injeksi" in normalized || "busi" in normalized) return R.drawable.ic_service_busi
        if ("berkala" in normalized) return android.R.drawable.ic_menu_manage
        if (wholeOli.containsMatchIn(normalized)) return R.drawable.ic_service_oli
        return android.R.drawable.ic_menu_manage
    }
}
