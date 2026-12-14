package com.example.sibengkel2.ui.auth

object PasswordPolicy {
    const val MIN_LENGTH = 8

    fun validationError(password: String): String? {
        if (password.isEmpty()) return "Password wajib diisi."
        if (password.length < MIN_LENGTH) return "Password minimal $MIN_LENGTH karakter."

        val missing = mutableListOf<String>()
        if (password.none { it.isUpperCase() }) missing += "huruf besar"
        if (password.none { it.isLowerCase() }) missing += "huruf kecil"
        if (password.none { it.isDigit() }) missing += "angka"
        if (password.all { it.isLetterOrDigit() }) missing += "simbol"

        return if (missing.isEmpty()) {
            null
        } else {
            "Password harus mengandung ${missing.joinToString(", ")}."
        }
    }

    fun isValid(password: String): Boolean = validationError(password) == null
}
