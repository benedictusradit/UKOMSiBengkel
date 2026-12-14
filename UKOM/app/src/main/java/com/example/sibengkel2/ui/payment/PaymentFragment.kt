package com.example.sibengkel2.ui.payment

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AlertDialog
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavOptions
import androidx.navigation.fragment.findNavController
import com.example.sibengkel2.BuildConfig
import com.example.sibengkel2.R
import com.example.sibengkel2.data.BengkelConfig
import com.example.sibengkel2.data.PaymentChannel
import com.example.sibengkel2.data.PaymentGateways
import com.example.sibengkel2.data.PaymentInfo
import com.example.sibengkel2.data.PaymentStatus
import com.example.sibengkel2.databinding.FragmentPaymentBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

class PaymentFragment : Fragment() {
    private var _binding: FragmentPaymentBinding? = null
    private val binding get() = _binding!!
    private val handler = Handler(Looper.getMainLooper())
    private val imageClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }
    private var paymentInfo: PaymentInfo? = null
    private var timerRunnable: Runnable? = null
    private var expiryDialogShown = false
    private var retryPending = false
    private var statusPollingJob: Job? = null
    private var qrImageJob: Job? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentPaymentBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val args = requireArguments()
        retryPending = args.getBoolean(ARG_RETRY) && savedInstanceState == null
        binding.paymentBookingCode.text = "Kode booking: ${args.getString(ARG_BOOKING_CODE).orEmpty()}"
        binding.paymentVehicle.text = "Kendaraan: ${args.getString(ARG_VEHICLE).orEmpty()}"
        binding.paymentService.text = "Layanan: ${args.getString(ARG_SERVICE).orEmpty()}"
        binding.paymentSchedule.text = "Jadwal: ${args.getString(ARG_SCHEDULE).orEmpty()}"
        val amount = args.getLong(ARG_AMOUNT)
        val normalAmount = args.getLong(ARG_NORMAL_AMOUNT, amount + args.getLong(ARG_DISCOUNT))
        val discount = args.getLong(ARG_DISCOUNT)
        binding.paymentEstimate.text = "Total estimasi: ${BengkelConfig.formatRupiah(normalAmount)}"
        binding.paymentDiscount.visibility = if (discount > 0) View.VISIBLE else View.GONE
        binding.paymentDiscount.text = "Potongan promo: -${BengkelConfig.formatRupiah(discount)}"
        binding.paymentTotal.text = "Total yang dibayar\n${BengkelConfig.formatRupiah(amount)}"
        binding.paymentSimulationChip.visibility =
            if (BuildConfig.PAYMENT_SIMULATION) View.VISIBLE else View.GONE

        binding.paymentBackButton.setOnClickListener { confirmExit() }
        binding.payLaterButton.setOnClickListener { openHistory() }
        binding.payNowButton.setOnClickListener {
            val info = paymentInfo ?: return@setOnClickListener
            if (BuildConfig.PAYMENT_SIMULATION) {
                findNavController().navigate(
                    R.id.paymentMethodsFragment,
                    paymentRouteArgs(requireArguments(), info)
                )
            } else if (info.detail?.isInApp == true) {
                refreshPaymentStatus()
            } else {
                openMidtransCheckout(info)
            }
        }
        binding.copyPaymentCodeButton.setOnClickListener { copyPaymentCode() }
        binding.openPaymentDeeplinkButton.setOnClickListener { openPaymentDeeplink() }
        binding.retryPaymentSetupButton.setOnClickListener { preparePayment() }
        requireActivity().onBackPressedDispatcher.addCallback(
            viewLifecycleOwner,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() = confirmExit()
            }
        )
        preparePayment()
    }

    private fun preparePayment() {
        if (_binding == null) return
        val retry = retryPending
        retryPending = false
        binding.paymentErrorPanel.visibility = View.GONE
        binding.paymentLoading.visibility = View.VISIBLE
        binding.paymentScrollView.visibility = View.GONE
        binding.payNowButton.isEnabled = false
        binding.payLaterButton.isEnabled = false
        viewLifecycleOwner.lifecycleScope.launch {
            val args = requireArguments()
            try {
                val info = if (retry) {
                    PaymentGateways.current.retryPayment(args.getString(ARG_BOOKING_ID).orEmpty())
                } else {
                    PaymentGateways.current.createPayment(
                        bookingId = args.getString(ARG_BOOKING_ID).orEmpty(),
                        amount = args.getLong(ARG_AMOUNT),
                        discountAmount = args.getLong(ARG_DISCOUNT),
                        preferredChannel = args.getString(ARG_PREFERRED_CHANNEL)
                            ?.let { name -> PaymentChannel.values().firstOrNull { it.name == name } }
                    )
                }
                if (_binding == null) return@launch
                paymentInfo = info
                binding.paymentLoading.visibility = View.GONE
                binding.paymentScrollView.visibility = View.VISIBLE
                binding.payLaterButton.isEnabled = true
                if (info.status != PaymentStatus.MENUNGGU) {
                    openResult(info)
                } else {
                    binding.payNowButton.isEnabled = true
                    renderPaymentInstruction(info)
                    startCountdown(info.expiresAtMillis)
                    startAutoStatusPolling()
                }
            } catch (error: NotImplementedError) {
                showPaymentError(error.message ?: "Menunggu endpoint pembayaran di server")
            } catch (error: IllegalStateException) {
                showPaymentError(error.message ?: "Pembayaran belum dapat disiapkan.")
            } catch (error: IllegalArgumentException) {
                showPaymentError(error.message ?: "Data pembayaran tidak valid.")
            }
        }
    }

    /**
     * Menampilkan instruksi pembayaran Midtrans Core API di dalam aplikasi:
     * QRIS dirender sebagai gambar QR, Virtual Account sebagai nomor yang bisa disalin.
     */
    private fun renderPaymentInstruction(info: PaymentInfo) {
        if (_binding == null) return
        val detail = info.detail
        if (detail == null || !detail.isInApp) {
            binding.paymentInstructionCard.visibility = View.GONE
            binding.payNowButton.text = "Bayar Sekarang"
            return
        }

        binding.paymentInstructionCard.visibility = View.VISIBLE
        binding.payNowButton.text = "Cek Status Pembayaran"
        binding.paymentInstructionAmount.text =
            "Total ${BengkelConfig.formatRupiah(info.amount)} - bayar tepat sesuai nominal ini."
        binding.paymentQrContainer.visibility = View.GONE
        binding.paymentVaContainer.visibility = View.GONE
        binding.paymentMandiriContainer.visibility = View.GONE
        binding.paymentCstoreContainer.visibility = View.GONE
        binding.copyPaymentCodeButton.visibility = View.GONE
        binding.openPaymentDeeplinkButton.visibility = View.GONE

        when {
            detail.isQris -> {
                binding.paymentInstructionTitle.text = "Scan QRIS untuk membayar"
                binding.paymentQrContainer.visibility = View.VISIBLE
                binding.paymentInstructionSteps.text =
                    "Buka aplikasi e-wallet atau m-banking yang mendukung QRIS (GoPay, OVO, " +
                        "DANA, ShopeePay, BCA mobile, dan lainnya), lalu pindai kode di atas."
                loadQrImage(detail.qrImageUrl)
            }
            detail.isVirtualAccount -> {
                val bank = bankLabel(detail.bank)
                binding.paymentInstructionTitle.text = "Virtual Account $bank"
                binding.paymentVaContainer.visibility = View.VISIBLE
                binding.paymentVaNumber.text = detail.vaNumber.orEmpty()
                binding.copyPaymentCodeButton.visibility = View.VISIBLE
                binding.paymentInstructionSteps.text =
                    "Buka aplikasi $bank, pilih Transfer ke Virtual Account, lalu masukkan " +
                        "nomor di atas. Pembayaran diverifikasi otomatis oleh sistem."
            }
            detail.isShopeePay -> {
                binding.paymentInstructionTitle.text = "Bayar dengan ShopeePay"
                binding.openPaymentDeeplinkButton.visibility = View.VISIBLE
                binding.paymentInstructionSteps.text =
                    "Ketuk tombol Buka ShopeePay, lalu selesaikan pembayaran di aplikasi ShopeePay. " +
                        "Setelah selesai, kembali ke halaman ini; status diperbarui otomatis."
            }
            detail.isCstore -> {
                val store = storeLabel(detail.store)
                binding.paymentInstructionTitle.text = "Bayar di $store"
                binding.paymentCstoreContainer.visibility = View.VISIBLE
                binding.paymentCstoreStore.text = "Kode pembayaran $store"
                binding.paymentCstoreCode.text = detail.paymentCode.orEmpty()
                binding.copyPaymentCodeButton.visibility = View.VISIBLE
                binding.paymentInstructionSteps.text =
                    "Tunjukkan kode di atas ke kasir $store, lalu bayar tepat sesuai nominal. " +
                        "Simpan struk sebagai bukti. Pembayaran diverifikasi otomatis oleh sistem."
            }
            else -> {
                binding.paymentInstructionTitle.text = "Mandiri Bill Payment"
                binding.paymentMandiriContainer.visibility = View.VISIBLE
                binding.paymentBillerCode.text = detail.billerCode.orEmpty()
                binding.paymentBillKey.text = detail.billKey.orEmpty()
                binding.copyPaymentCodeButton.visibility = View.VISIBLE
                binding.paymentInstructionSteps.text =
                    "Buka Livin' by Mandiri atau ATM Mandiri, pilih Bayar > Multipayment, " +
                        "lalu masukkan Kode Biller dan Nomor Bill Key di atas."
            }
        }
    }

    private fun loadQrImage(url: String?) {
        if (_binding == null) return
        qrImageJob?.cancel()
        binding.paymentQrImage.setImageDrawable(null)
        binding.paymentQrError.visibility = View.GONE
        if (url.isNullOrBlank()) {
            binding.paymentQrProgress.visibility = View.GONE
            binding.paymentQrError.visibility = View.VISIBLE
            return
        }
        binding.paymentQrProgress.visibility = View.VISIBLE
        qrImageJob = viewLifecycleOwner.lifecycleScope.launch {
            val bitmap = withContext(Dispatchers.IO) {
                runCatching {
                    imageClient.newCall(Request.Builder().url(url).get().build())
                        .execute()
                        .use { response ->
                            if (!response.isSuccessful) return@use null
                            response.body?.byteStream()?.use { stream ->
                                BitmapFactory.decodeStream(stream)
                            }
                        }
                }.getOrNull()
            }
            if (_binding == null) return@launch
            binding.paymentQrProgress.visibility = View.GONE
            if (bitmap == null) {
                binding.paymentQrError.visibility = View.VISIBLE
            } else {
                binding.paymentQrImage.setImageBitmap(bitmap)
            }
        }
    }

    private fun bankLabel(bank: String?): String = when (bank?.lowercase()) {
        "bca" -> "BCA"
        "bni" -> "BNI"
        "bri" -> "BRI"
        "permata" -> "Permata"
        "mandiri" -> "Mandiri"
        else -> "Bank"
    }

    private fun storeLabel(store: String?): String = when (store?.lowercase()) {
        "alfamart" -> "Alfamart"
        "indomaret" -> "Indomaret"
        else -> "Gerai"
    }

    private fun openPaymentDeeplink() {
        val url = paymentInfo?.detail?.deeplink
        if (url.isNullOrBlank()) {
            Toast.makeText(requireContext(), "Tautan pembayaran belum tersedia.", Toast.LENGTH_SHORT)
                .show()
            return
        }
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
            .onFailure {
                Toast.makeText(
                    requireContext(),
                    "Tidak dapat membuka aplikasi pembayaran.",
                    Toast.LENGTH_SHORT
                ).show()
            }
    }

    private fun copyPaymentCode() {
        val detail = paymentInfo?.detail ?: return
        val value = when {
            detail.isVirtualAccount -> detail.vaNumber
            detail.isMandiriBill -> detail.billKey
            detail.isCstore -> detail.paymentCode
            else -> null
        }
        if (value.isNullOrBlank()) return
        val clipboard =
            requireContext().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("Nomor pembayaran", value))
        Toast.makeText(requireContext(), "Nomor pembayaran disalin", Toast.LENGTH_SHORT).show()
    }

    /** Memeriksa status berkala selama instruksi pembayaran tampil. */
    private fun startAutoStatusPolling() {
        if (paymentInfo?.detail?.isInApp != true) return
        if (statusPollingJob?.isActive == true) return
        statusPollingJob = viewLifecycleOwner.lifecycleScope.launch {
            while (_binding != null && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                val current = paymentInfo ?: return@launch
                if (current.status != PaymentStatus.MENUNGGU) return@launch
                delay(AUTO_STATUS_INTERVAL_MILLIS)
                if (_binding == null || !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                    return@launch
                }
                val latest = try {
                    PaymentGateways.current.getPaymentStatus(current.bookingId)
                } catch (_: IllegalStateException) {
                    continue
                }
                if (_binding == null) return@launch
                paymentInfo = latest
                if (latest.status != PaymentStatus.MENUNGGU) {
                    stopCountdown()
                    openResult(latest)
                    return@launch
                }
                if (latest.expiresAtMillis != current.expiresAtMillis) {
                    startCountdown(latest.expiresAtMillis)
                }
            }
        }
    }

    private fun showPaymentError(message: String) {
        if (_binding == null) return
        binding.paymentLoading.visibility = View.GONE
        binding.paymentScrollView.visibility = View.GONE
        binding.paymentErrorPanel.visibility = View.VISIBLE
        binding.paymentErrorText.text = message
        binding.payLaterButton.isEnabled = true
    }

    private fun openMidtransCheckout(info: PaymentInfo) {
        val url = info.redirectUrl
        if (url.isNullOrBlank()) {
            showPaymentError("Tautan pembayaran Midtrans tidak tersedia. Coba muat ulang pembayaran.")
            return
        }
        val args = paymentRouteArgs(requireArguments(), info).apply {
            putString("checkout_url", url)
            putString("checkout_method", info.method)
        }
        findNavController().navigate(R.id.snapCheckoutFragment, args)
    }

    private fun startCountdown(expiresAtMillis: Long?) {
        stopCountdown()
        if (expiresAtMillis == null) {
            binding.paymentCountdown.text = "Batas waktu pembayaran belum tersedia"
            return
        }
        val runnable = object : Runnable {
            override fun run() {
                if (_binding == null) return
                val remaining = expiresAtMillis - System.currentTimeMillis()
                if (remaining <= 0L) {
                    binding.paymentCountdown.text = "Waktu pembayaran habis"
                    binding.payNowButton.isEnabled = false
                    showExpiryDialog()
                    return
                }
                val totalSeconds = remaining / 1000L
                val minutes = totalSeconds / 60L
                val seconds = totalSeconds % 60L
                binding.paymentCountdown.text =
                    "Selesaikan pembayaran dalam %02d:%02d".format(minutes, seconds)
                val color = requireContext().getColor(
                    if (remaining < FIVE_MINUTES_MILLIS) R.color.danger else R.color.primary_dark
                )
                binding.paymentCountdown.setTextColor(color)
                handler.postDelayed(this, 1000L)
            }
        }
        timerRunnable = runnable
        runnable.run()
    }

    private fun showExpiryDialog() {
        if (expiryDialogShown || _binding == null) return
        expiryDialogShown = true
        AlertDialog.Builder(requireContext())
            .setTitle("Waktu pembayaran habis")
            .setMessage("Batas waktu pembayaran telah berakhir. Anda dapat melihat status booking di Riwayat.")
            .setCancelable(false)
            .setPositiveButton("Ke Riwayat") { _, _ -> openHistory() }
            .show()
    }

    private fun confirmExit() {
        if (_binding == null) return
        AlertDialog.Builder(requireContext())
            .setTitle("Keluar dari pembayaran?")
            .setMessage("Booking tetap tersimpan dan dapat dibayar dari Riwayat sebelum batas waktu.")
            .setPositiveButton("Keluar") { _, _ -> openHistory() }
            .setNegativeButton("Lanjutkan Pembayaran", null)
            .show()
    }

    private fun openResult(info: PaymentInfo) {
        findNavController().navigate(
            R.id.paymentResultFragment,
            paymentRouteArgs(requireArguments(), info).apply {
                putString(ARG_PAYMENT_STATUS, info.status.name)
                putLong(ARG_EXPIRES_AT, info.expiresAtMillis ?: 0L)
            }
        )
    }

    private fun openHistory() {
        if (_binding == null) return
        val options = NavOptions.Builder()
            .setPopUpTo(R.id.paymentFragment, true)
            .build()
        findNavController().navigate(R.id.navigation_history, null, options)
    }

    private fun stopCountdown() {
        timerRunnable?.let(handler::removeCallbacks)
        timerRunnable = null
    }

    override fun onResume() {
        super.onResume()
        if (paymentInfo != null) {
            refreshPaymentStatus(silent = true)
            startAutoStatusPolling()
        }
    }

    private fun refreshPaymentStatus(silent: Boolean = false) {
        val current = paymentInfo ?: return
        if (_binding == null) return
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val latest = PaymentGateways.current.getPaymentStatus(current.bookingId)
                if (_binding == null) return@launch
                paymentInfo = latest
                when (latest.status) {
                    PaymentStatus.MENUNGGU -> {
                        renderPaymentInstruction(latest)
                        startCountdown(latest.expiresAtMillis)
                        if (!silent) {
                            Toast.makeText(
                                requireContext(),
                                "Pembayaran belum diterima. Selesaikan sesuai instruksi.",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                    PaymentStatus.KEDALUWARSA -> {
                        stopCountdown()
                        binding.paymentCountdown.text = "Waktu pembayaran habis"
                        binding.payNowButton.isEnabled = false
                        showExpiryDialog()
                    }
                    else -> {
                        stopCountdown()
                        openResult(latest)
                    }
                }
            } catch (error: NotImplementedError) {
                if (!silent) showPaymentError(error.message ?: "Menunggu endpoint pembayaran di server")
            } catch (error: IllegalStateException) {
                val message = error.message ?: "Status pembayaran tidak dapat dimuat."
                if (silent) return@launch
                if (paymentInfo?.detail?.isInApp == true) {
                    Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
                } else {
                    showPaymentError(message)
                }
            }
        }
    }

    override fun onPause() {
        stopCountdown()
        statusPollingJob?.cancel()
        statusPollingJob = null
        super.onPause()
    }

    override fun onDestroyView() {
        stopCountdown()
        statusPollingJob?.cancel()
        statusPollingJob = null
        qrImageJob?.cancel()
        qrImageJob = null
        super.onDestroyView()
        _binding = null
    }

    private companion object {
        const val ARG_BOOKING_ID = "booking_id"
        const val ARG_BOOKING_CODE = "booking_code"
        const val ARG_VEHICLE = "vehicle"
        const val ARG_SERVICE = "service"
        const val ARG_SCHEDULE = "schedule"
        const val ARG_AMOUNT = "amount"
        const val ARG_NORMAL_AMOUNT = "normal_amount"
        const val ARG_DISCOUNT = "discount"
        const val ARG_PROMO = "promo"
        const val ARG_PREFERRED_CHANNEL = "preferred_channel"
        const val ARG_RETRY = "retry"
        const val ARG_PAYMENT_STATUS = "payment_status"
        const val ARG_EXPIRES_AT = "expires_at"
        const val FIVE_MINUTES_MILLIS = 5 * 60 * 1000L
        const val AUTO_STATUS_INTERVAL_MILLIS = 5_000L
    }
}

internal fun paymentRouteArgs(source: Bundle, info: PaymentInfo? = null): Bundle =
    bundleOf(
        "booking_id" to source.getString("booking_id").orEmpty(),
        "booking_code" to source.getString("booking_code").orEmpty(),
        "vehicle" to source.getString("vehicle").orEmpty(),
        "service" to source.getString("service").orEmpty(),
        "schedule" to source.getString("schedule").orEmpty(),
        "amount" to (info?.amount ?: source.getLong("amount")),
        "discount" to (info?.discountAmount ?: source.getLong("discount")),
        "normal_amount" to source.getLong(
            "normal_amount",
            source.getLong("amount") + source.getLong("discount")
        ),
        "promo" to source.getString("promo").orEmpty(),
        "preferred_channel" to source.getString("preferred_channel").orEmpty(),
        "expires_at" to (info?.expiresAtMillis ?: source.getLong("expires_at"))
    )
