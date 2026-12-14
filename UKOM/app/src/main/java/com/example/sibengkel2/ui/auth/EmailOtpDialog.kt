package com.example.sibengkel2.ui.auth

import android.text.InputFilter
import android.text.InputType
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.example.sibengkel2.data.ApiRepository
import com.example.sibengkel2.data.ApiResult
import kotlinx.coroutines.launch

object EmailOtpDialog {
    fun show(fragment: Fragment, email: String, onVerified: () -> Unit) {
        val codeInput = EditText(fragment.requireContext()).apply {
            hint = "Kode OTP 6 digit"
            inputType = InputType.TYPE_CLASS_NUMBER
            filters = arrayOf(InputFilter.LengthFilter(6))
        }
        val dialog = AlertDialog.Builder(fragment.requireContext())
            .setTitle("Verifikasi Email")
            .setMessage("Masukkan kode yang dikirim ke $email")
            .setView(codeInput)
            .setPositiveButton("Verifikasi", null)
            .setNeutralButton("Kirim Ulang", null)
            .setNegativeButton("Nanti", null)
            .create()

        dialog.setOnShowListener {
            val verifyButton = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            val resendButton = dialog.getButton(AlertDialog.BUTTON_NEUTRAL)

            verifyButton.setOnClickListener {
                val code = codeInput.text?.toString().orEmpty()
                if (!code.matches(Regex("\\d{6}"))) {
                    codeInput.error = "Masukkan kode OTP 6 digit"
                    return@setOnClickListener
                }
                verifyButton.isEnabled = false
                resendButton.isEnabled = false
                fragment.viewLifecycleOwner.lifecycleScope.launch {
                    when (val result = ApiRepository.verifyEmail(email, code)) {
                        is ApiResult.Success -> {
                            if (fragment.isAdded && fragment.view != null) {
                                dialog.dismiss()
                                onVerified()
                            }
                        }
                        is ApiResult.Error -> if (fragment.isAdded && fragment.view != null) {
                            codeInput.error = result.error.errors["code"]?.firstOrNull()
                            showMessage(fragment, result.error.message)
                        }
                        is ApiResult.NetworkError -> if (fragment.isAdded && fragment.view != null) {
                            showMessage(fragment, result.message)
                        }
                    }
                    if (fragment.isAdded && fragment.view != null && dialog.isShowing) {
                        verifyButton.isEnabled = true
                        resendButton.isEnabled = true
                    }
                }
            }

            resendButton.setOnClickListener {
                verifyButton.isEnabled = false
                resendButton.isEnabled = false
                fragment.viewLifecycleOwner.lifecycleScope.launch {
                    when (val result = ApiRepository.resendEmailOtp(email)) {
                        is ApiResult.Success -> showMessage(fragment, result.value.message)
                        is ApiResult.Error -> showMessage(fragment, result.error.message)
                        is ApiResult.NetworkError -> showMessage(fragment, result.message)
                    }
                    if (fragment.isAdded && fragment.view != null && dialog.isShowing) {
                        verifyButton.isEnabled = true
                        resendButton.isEnabled = true
                    }
                }
            }
        }
        fragment.viewLifecycleOwner.lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onDestroy(owner: LifecycleOwner) {
                dialog.dismiss()
            }
        })
        dialog.show()
    }

    private fun showMessage(fragment: Fragment, message: String) {
        if (fragment.isAdded && fragment.view != null) {
            Toast.makeText(fragment.requireContext(), message, Toast.LENGTH_LONG).show()
        }
    }
}
