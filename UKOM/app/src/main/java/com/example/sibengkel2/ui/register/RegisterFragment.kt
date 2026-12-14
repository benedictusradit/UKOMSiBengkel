package com.example.sibengkel2.ui.register

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.navigation.fragment.findNavController
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import com.example.sibengkel2.R
import com.example.sibengkel2.data.BengkelConfig
import com.example.sibengkel2.data.ApiRepository
import com.example.sibengkel2.data.ApiResult
import com.example.sibengkel2.databinding.FragmentRegisterBinding
import com.example.sibengkel2.ui.auth.EmailOtpDialog
import com.example.sibengkel2.ui.auth.GoogleSignIn
import com.example.sibengkel2.ui.auth.PasswordPolicy
import com.example.sibengkel2.ui.auth.TurnstileWidget
import android.util.Patterns
import android.widget.Toast

class RegisterFragment : Fragment() {
    private var _binding: FragmentRegisterBinding? = null
    private val binding get() = _binding!!
    private var turnstileWidget: TurnstileWidget? = null
    private var turnstileConfigLoaded = false
    private var turnstileEnabled = false
    private var captchaToken: String? = null

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        _binding = FragmentRegisterBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.bengkelNameTextView.text = BengkelConfig.NAME
        turnstileWidget = TurnstileWidget(
            binding.turnstileWebView,
            onTokenChanged = { token ->
                captchaToken = token
                _binding?.turnstileStatusTextView?.text = if (token.isNullOrBlank()) {
                    "Selesaikan verifikasi Cloudflare."
                } else {
                    "Verifikasi Cloudflare berhasil."
                }
            },
            onError = { code ->
                captchaToken = null
                _binding?.turnstileStatusTextView?.text =
                    "Cloudflare gagal dimuat (kode $code). Periksa koneksi atau hostname widget."
            }
        )
        binding.refreshCaptchaButton.setOnClickListener {
            if (turnstileEnabled) turnstileWidget?.reset() else loadTurnstileConfig()
        }
        loadTurnstileConfig()
        binding.registerButton.setOnClickListener {
            if (!binding.registerButton.isEnabled) return@setOnClickListener
            val name = binding.nameEditText.text?.toString()?.trim().orEmpty()
            val email = binding.emailEditText.text?.toString()?.trim().orEmpty()
            val phone = binding.phoneEditText.text?.toString()?.trim().orEmpty()
            val password = binding.passwordEditText.text?.toString().orEmpty()
            val confirmation = binding.confirmPasswordEditText.text?.toString().orEmpty()

            if (name.isBlank() || email.isBlank() || phone.isBlank() || password.isBlank()) {
                Toast.makeText(requireContext(), "Lengkapi semua data terlebih dahulu", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                Toast.makeText(requireContext(), "Format email tidak valid", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val passwordError = PasswordPolicy.validationError(password)
            if (passwordError != null) {
                binding.passwordEditText.error = passwordError
                Toast.makeText(requireContext(), passwordError, Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (password != confirmation) {
                binding.confirmPasswordEditText.error = "Konfirmasi password tidak sama"
                Toast.makeText(requireContext(), "Konfirmasi password tidak sama", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (!turnstileConfigLoaded) {
                Toast.makeText(requireContext(), "Konfigurasi Cloudflare belum tersedia.", Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            val token = captchaToken
            if (turnstileEnabled && token.isNullOrBlank()) {
                binding.turnstileStatusTextView.text = "Selesaikan verifikasi Cloudflare terlebih dahulu."
                return@setOnClickListener
            }
            binding.registerButton.isEnabled = false
            binding.registerButton.text = "Memuat..."
            viewLifecycleOwner.lifecycleScope.launch {
                when (val result = ApiRepository.register(name, email, phone, password, token)) {
                    is ApiResult.Success -> {
                        when (val registration = result.value) {
                            is com.example.sibengkel2.data.RegistrationResult.Authenticated -> {
                                if (_binding != null) findNavController().navigate(R.id.action_registerFragment_to_homeFragment)
                            }
                            is com.example.sibengkel2.data.RegistrationResult.OtpRequired -> {
                                if (_binding != null) EmailOtpDialog.show(this@RegisterFragment, registration.email) {
                                    findNavController().navigate(R.id.action_registerFragment_to_homeFragment)
                                }
                            }
                        }
                    }
                    is ApiResult.Error -> if (_binding != null) {
                        binding.nameEditText.error = result.error.errors["name"]?.firstOrNull()
                        binding.emailEditText.error = result.error.errors["email"]?.firstOrNull()
                        binding.phoneEditText.error = result.error.errors["phone"]?.firstOrNull()
                        binding.passwordEditText.error = result.error.errors["password"]?.firstOrNull()
                        result.error.errors["captcha_token"]?.firstOrNull()?.let {
                            binding.turnstileStatusTextView.text = it
                        }
                        Toast.makeText(requireContext(), result.error.message, Toast.LENGTH_LONG).show()
                    }
                    is ApiResult.NetworkError -> if (_binding != null) {
                        Toast.makeText(requireContext(), result.message, Toast.LENGTH_LONG).show()
                    }
                }
                _binding?.let {
                    it.registerButton.isEnabled = true
                    it.registerButton.text = "Daftar"
                }
                if (_binding != null && turnstileEnabled) turnstileWidget?.reset()
            }
        }
        binding.googleButton.setOnClickListener {
            if (!binding.googleButton.isEnabled) return@setOnClickListener
            if (!turnstileConfigLoaded) {
                Toast.makeText(requireContext(), "Konfigurasi Cloudflare belum tersedia.", Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            val token = captchaToken
            if (turnstileEnabled && token.isNullOrBlank()) {
                binding.turnstileStatusTextView.text = "Selesaikan verifikasi Cloudflare terlebih dahulu."
                return@setOnClickListener
            }
            binding.googleButton.isEnabled = false
            binding.registerButton.isEnabled = false
            binding.googleButton.text = "Memuat..."
            viewLifecycleOwner.lifecycleScope.launch {
                try {
                    val idToken = GoogleSignIn.requestIdToken(
                        requireActivity() as FragmentActivity,
                        getString(R.string.google_web_client_id)
                    )
                    when (val result = ApiRepository.loginWithGoogle(idToken, token)) {
                        is ApiResult.Success -> {
                            if (_binding != null) {
                                findNavController().navigate(R.id.action_registerFragment_to_homeFragment)
                            }
                        }
                        is ApiResult.Error -> if (_binding != null) {
                            val message = result.error.errors.values.flatten().firstOrNull()
                                ?: result.error.message
                            Toast.makeText(requireContext(), message, Toast.LENGTH_LONG).show()
                        }
                        is ApiResult.NetworkError -> if (_binding != null) {
                            Toast.makeText(requireContext(), result.message, Toast.LENGTH_LONG).show()
                        }
                    }
                } catch (exception: GetCredentialCancellationException) {
                    if (_binding != null) {
                        Toast.makeText(requireContext(), R.string.auth_google_cancelled, Toast.LENGTH_SHORT).show()
                    }
                } catch (exception: NoCredentialException) {
                    if (_binding != null) {
                        Toast.makeText(requireContext(), R.string.auth_google_no_account, Toast.LENGTH_LONG).show()
                    }
                } catch (exception: GetCredentialException) {
                    if (_binding != null) {
                        Toast.makeText(requireContext(), R.string.auth_google_failed, Toast.LENGTH_LONG).show()
                    }
                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: Exception) {
                    if (_binding != null) {
                        Toast.makeText(requireContext(), R.string.auth_google_failed, Toast.LENGTH_LONG).show()
                    }
                } finally {
                    _binding?.let {
                        it.googleButton.isEnabled = true
                        it.registerButton.isEnabled = true
                        it.googleButton.text = getString(R.string.auth_google_register)
                    }
                    if (_binding != null && turnstileEnabled) turnstileWidget?.reset()
                }
            }
        }
        binding.loginText.setOnClickListener {
            findNavController().popBackStack()
        }
    }

    override fun onDestroyView() {
        turnstileWidget?.destroy()
        turnstileWidget = null
        captchaToken = null
        turnstileConfigLoaded = false
        turnstileEnabled = false
        super.onDestroyView()
        _binding = null
    }

    private fun loadTurnstileConfig() {
        val currentBinding = _binding ?: return
        turnstileConfigLoaded = false
        turnstileEnabled = false
        captchaToken = null
        currentBinding.registerButton.isEnabled = false
        currentBinding.googleButton.isEnabled = false
        currentBinding.turnstileStatusTextView.visibility = View.VISIBLE
        currentBinding.turnstileStatusTextView.text = "Memuat konfigurasi Cloudflare..."
        currentBinding.turnstileWebView.visibility = View.GONE
        currentBinding.refreshCaptchaButton.visibility = View.GONE
        viewLifecycleOwner.lifecycleScope.launch {
            when (val result = ApiRepository.getTurnstileConfig()) {
                is ApiResult.Success -> {
                    val config = result.value
                    if (config.enabled && (
                            config.siteKey.isNullOrBlank() ||
                                !TurnstileWidget.isValidHostname(config.hostname)
                            )
                    ) {
                        showTurnstileConfigError("Konfigurasi Site Key atau hostname Cloudflare tidak valid.")
                        return@launch
                    }
                    turnstileConfigLoaded = true
                    turnstileEnabled = config.enabled
                    _binding?.let {
                        if (turnstileEnabled) {
                            it.turnstileStatusTextView.text = "Selesaikan verifikasi Cloudflare."
                            it.turnstileWebView.visibility = View.VISIBLE
                            it.refreshCaptchaButton.visibility = View.VISIBLE
                            turnstileWidget?.render(
                                checkNotNull(config.siteKey),
                                checkNotNull(config.hostname)
                            )
                        } else {
                            it.turnstileStatusTextView.visibility = View.GONE
                        }
                        it.registerButton.isEnabled = true
                        it.googleButton.isEnabled = true
                    }
                }
                is ApiResult.Error -> showTurnstileConfigError(result.error.message)
                is ApiResult.NetworkError -> showTurnstileConfigError(result.message)
            }
        }
    }

    private fun showTurnstileConfigError(message: String) {
        _binding?.let {
            it.turnstileStatusTextView.visibility = View.VISIBLE
            it.turnstileStatusTextView.text = message
            it.refreshCaptchaButton.visibility = View.VISIBLE
            it.refreshCaptchaButton.isEnabled = true
        }
        if (_binding != null) {
            Toast.makeText(requireContext(), message, Toast.LENGTH_LONG).show()
        }
    }
}
