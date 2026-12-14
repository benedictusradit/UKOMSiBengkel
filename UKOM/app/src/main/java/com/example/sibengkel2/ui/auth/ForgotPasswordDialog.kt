package com.example.sibengkel2.ui.auth

import android.util.Patterns
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.example.sibengkel2.R
import com.example.sibengkel2.data.ApiRepository
import com.example.sibengkel2.data.ApiResult
import com.example.sibengkel2.databinding.DialogForgotPasswordBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch

object ForgotPasswordDialog {
    fun show(fragment: Fragment, initialEmail: String, onReset: () -> Unit) {
        val context = fragment.requireContext()
        val binding = DialogForgotPasswordBinding.inflate(fragment.layoutInflater)
        binding.emailEditText.setText(initialEmail)

        val dialog = MaterialAlertDialogBuilder(context)
            .setTitle(R.string.auth_forgot_password_title)
            .setView(binding.root)
            .setPositiveButton(R.string.auth_save_password, null)
            .setNegativeButton(android.R.string.cancel, null)
            .create()

        dialog.setOnShowListener {
            val saveButton = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            saveButton.isEnabled = false

            binding.sendCodeButton.setOnClickListener {
                val email = binding.emailEditText.text?.toString()?.trim().orEmpty()
                if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                    binding.emailEditText.error = context.getString(R.string.auth_invalid_email)
                    return@setOnClickListener
                }

                binding.sendCodeButton.isEnabled = false
                fragment.viewLifecycleOwner.lifecycleScope.launch {
                    when (val result = ApiRepository.forgotPassword(email)) {
                        is ApiResult.Success -> if (fragment.isAdded && fragment.view != null) {
                            binding.emailEditText.isEnabled = false
                            binding.credentialsGroup.visibility = View.VISIBLE
                            binding.statusText.text = result.value.message
                            binding.statusText.visibility = View.VISIBLE
                            binding.sendCodeButton.text = context.getString(R.string.auth_resend_code)
                            saveButton.isEnabled = true
                            binding.codeEditText.requestFocus()
                        }
                        is ApiResult.Error -> if (fragment.isAdded && fragment.view != null) {
                            binding.emailEditText.error = result.error.errors["email"]?.firstOrNull()
                            showMessage(fragment, result.error.message)
                        }
                        is ApiResult.NetworkError -> if (fragment.isAdded && fragment.view != null) {
                            showMessage(fragment, result.message)
                        }
                    }
                    if (fragment.isAdded && fragment.view != null && dialog.isShowing) {
                        binding.sendCodeButton.isEnabled = true
                    }
                }
            }

            saveButton.setOnClickListener {
                val email = binding.emailEditText.text?.toString()?.trim().orEmpty()
                val code = binding.codeEditText.text?.toString()?.trim().orEmpty()
                val password = binding.newPasswordEditText.text?.toString().orEmpty()
                val confirmation = binding.confirmPasswordEditText.text?.toString().orEmpty()

                binding.emailEditText.error = null
                binding.codeEditText.error = null
                binding.newPasswordEditText.error = null
                binding.confirmPasswordEditText.error = null

                var valid = true
                if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                    binding.emailEditText.error = context.getString(R.string.auth_invalid_email)
                    valid = false
                }
                if (!code.matches(Regex("\\d{6}"))) {
                    binding.codeEditText.error = context.getString(R.string.auth_invalid_code)
                    valid = false
                }
                PasswordPolicy.validationError(password)?.let { message ->
                    binding.newPasswordEditText.error = message
                    valid = false
                }
                if (password != confirmation) {
                    binding.confirmPasswordEditText.error = context.getString(R.string.auth_password_mismatch)
                    valid = false
                }
                if (!valid) return@setOnClickListener

                saveButton.isEnabled = false
                binding.sendCodeButton.isEnabled = false
                fragment.viewLifecycleOwner.lifecycleScope.launch {
                    when (val result = ApiRepository.resetPassword(email, code, password)) {
                        is ApiResult.Success -> {
                            dialog.dismiss()
                            onReset()
                        }
                        is ApiResult.Error -> if (fragment.isAdded && fragment.view != null) {
                            binding.codeEditText.error = result.error.errors["code"]?.firstOrNull()
                            binding.newPasswordEditText.error = result.error.errors["password"]?.firstOrNull()
                            showMessage(fragment, result.error.message)
                        }
                        is ApiResult.NetworkError -> if (fragment.isAdded && fragment.view != null) {
                            showMessage(fragment, result.message)
                        }
                    }
                    if (fragment.isAdded && fragment.view != null && dialog.isShowing) {
                        saveButton.isEnabled = true
                        binding.sendCodeButton.isEnabled = true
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
