package com.example.sibengkel2.ui.payment

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavOptions
import androidx.navigation.fragment.findNavController
import com.example.sibengkel2.BuildConfig
import com.example.sibengkel2.R
import com.example.sibengkel2.data.PaymentGateways
import com.example.sibengkel2.data.PaymentStatus
import com.example.sibengkel2.databinding.FragmentPaymentMethodsBinding
import com.google.android.material.card.MaterialCardView
import kotlinx.coroutines.launch

class PaymentMethodsFragment : Fragment() {
    private var _binding: FragmentPaymentMethodsBinding? = null
    private val binding get() = _binding!!
    private var options: List<String> = emptyList()
    private var selectedOption: String? = null
    private var isProcessing = false
    private val handler = Handler(Looper.getMainLooper())
    private var expiryRunnable: Runnable? = null
    private var expiryDialogShown = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentPaymentMethodsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.simulationPanel.visibility =
            if (BuildConfig.PAYMENT_SIMULATION) View.VISIBLE else View.GONE
        binding.methodsBackButton.setOnClickListener { findNavController().navigateUp() }
        binding.retryPaymentOptionsButton.setOnClickListener { loadOptions() }
        binding.simulateSuccessButton.setOnClickListener { simulate(PaymentStatus.LUNAS) }
        binding.simulateFailureButton.setOnClickListener { simulate(PaymentStatus.GAGAL) }
        binding.simulateWaitingButton.setOnClickListener { simulate(PaymentStatus.MENUNGGU) }
        loadOptions()
    }

    override fun onResume() {
        super.onResume()
        checkExpiry()
    }

    override fun onPause() {
        stopExpiryCheck()
        super.onPause()
    }

    private fun loadOptions() {
        if (_binding == null) return
        binding.paymentMethodError.visibility = View.GONE
        binding.retryPaymentOptionsButton.visibility = View.GONE
        binding.paymentMethodLoading.visibility = View.VISIBLE
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                options = PaymentGateways.current.getPaymentOptions(
                    requireArguments().getString(ARG_BOOKING_ID).orEmpty()
                )
                if (_binding == null) return@launch
                selectedOption = selectedOption?.takeIf { it in options } ?: options.firstOrNull()
                binding.paymentMethodLoading.visibility = View.GONE
                renderOptions()
            } catch (error: NotImplementedError) {
                showError(error.message ?: "Menunggu endpoint pembayaran di server")
            } catch (error: IllegalStateException) {
                showError(error.message ?: "Cara pembayaran tidak dapat dimuat.")
            } catch (error: IllegalArgumentException) {
                showError(error.message ?: "Data booking tidak valid.")
            }
        }
    }

    private fun renderOptions() {
        val container = binding.paymentOptionsContainer
        container.removeAllViews()
        options.forEach { option ->
            val selected = option == selectedOption
            val card = MaterialCardView(requireContext()).apply {
                radius = dp(16).toFloat()
                cardElevation = 0f
                setCardBackgroundColor(requireContext().getColor(R.color.surface))
                strokeWidth = dp(if (selected) 2 else 1)
                setStrokeColor(
                    requireContext().getColor(
                        if (selected) R.color.primary else R.color.outline_variant
                    )
                )
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    if (!isProcessing) {
                        selectedOption = option
                        renderOptions()
                    }
                }
            }
            val row = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
                setPadding(dp(16), dp(12), dp(16), dp(12))
                minimumHeight = dp(64)
            }
            val label = TextView(requireContext()).apply {
                text = option
                textSize = 16f
                setTextColor(requireContext().getColor(R.color.on_surface))
                setTypeface(null, android.graphics.Typeface.BOLD)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            val check = TextView(requireContext()).apply {
                text = if (selected) "✓" else ""
                textSize = 22f
                setTextColor(requireContext().getColor(R.color.primary))
                setTypeface(null, android.graphics.Typeface.BOLD)
            }
            row.addView(label)
            row.addView(check)
            card.addView(row)
            container.addView(
                card,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(8) }
            )
        }
    }

    private fun simulate(status: PaymentStatus) {
        val method = selectedOption ?: run {
            showError("Pilih cara pembayaran terlebih dahulu.")
            return
        }
        if (!BuildConfig.PAYMENT_SIMULATION || isProcessing) return
        isProcessing = true
        setSimulationButtonsEnabled(false)
        binding.paymentMethodError.visibility = View.GONE
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val info = PaymentGateways.current.simulateResult(
                    bookingId = requireArguments().getString(ARG_BOOKING_ID).orEmpty(),
                    status = status,
                    method = method
                )
                if (_binding == null) return@launch
                val resultArgs = paymentRouteArgs(requireArguments(), info).apply {
                    putString(ARG_PAYMENT_STATUS, info.status.name)
                    putLong(ARG_EXPIRES_AT, info.expiresAtMillis ?: 0L)
                }
                findNavController().navigate(R.id.paymentResultFragment, resultArgs)
            } catch (error: NotImplementedError) {
                showError(error.message ?: "Menunggu endpoint pembayaran di server")
                setSimulationButtonsEnabled(true)
                isProcessing = false
            } catch (error: IllegalStateException) {
                if (error.message?.contains("habis", ignoreCase = true) == true) {
                    showExpiryDialog()
                } else {
                    showError(error.message ?: "Status simulasi tidak dapat disimpan.")
                }
                setSimulationButtonsEnabled(true)
                isProcessing = false
            } catch (error: IllegalArgumentException) {
                showError(error.message ?: "Status simulasi tidak valid.")
                setSimulationButtonsEnabled(true)
                isProcessing = false
            }
        }
    }

    private fun showError(message: String) {
        if (_binding == null) return
        binding.paymentMethodLoading.visibility = View.GONE
        binding.paymentMethodError.visibility = View.VISIBLE
        binding.paymentMethodError.text = message
        binding.retryPaymentOptionsButton.visibility = View.VISIBLE
    }

    private fun setSimulationButtonsEnabled(enabled: Boolean) {
        binding.simulateSuccessButton.isEnabled = enabled
        binding.simulateFailureButton.isEnabled = enabled
        binding.simulateWaitingButton.isEnabled = enabled
    }

    private fun checkExpiry() {
        stopExpiryCheck()
        val expiresAt = requireArguments().getLong(ARG_EXPIRES_AT)
        if (expiresAt <= 0L) return
        val runnable = object : Runnable {
            override fun run() {
                if (_binding == null) return
                if (expiresAt <= System.currentTimeMillis()) {
                    showExpiryDialog()
                } else {
                    handler.postDelayed(this, 1000L)
                }
            }
        }
        expiryRunnable = runnable
        runnable.run()
    }

    private fun showExpiryDialog() {
        if (_binding == null || expiryDialogShown) return
        expiryDialogShown = true
        AlertDialog.Builder(requireContext())
            .setTitle("Waktu pembayaran habis")
            .setMessage("Batas waktu pembayaran telah berakhir. Anda dapat melihat status booking di Riwayat.")
            .setCancelable(false)
            .setPositiveButton("Ke Riwayat") { _, _ ->
                val options = NavOptions.Builder()
                    .setPopUpTo(R.id.paymentFragment, true)
                    .build()
                findNavController().navigate(R.id.navigation_history, null, options)
            }
            .show()
    }

    private fun stopExpiryCheck() {
        expiryRunnable?.let(handler::removeCallbacks)
        expiryRunnable = null
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDestroyView() {
        stopExpiryCheck()
        super.onDestroyView()
        _binding = null
    }

    private companion object {
        const val ARG_BOOKING_ID = "booking_id"
        const val ARG_EXPIRES_AT = "expires_at"
        const val ARG_PAYMENT_STATUS = "payment_status"
    }
}
