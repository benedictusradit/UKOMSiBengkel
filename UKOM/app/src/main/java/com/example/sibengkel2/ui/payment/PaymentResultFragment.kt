package com.example.sibengkel2.ui.payment

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.OnBackPressedCallback
import androidx.fragment.app.Fragment
import androidx.navigation.NavOptions
import androidx.navigation.fragment.findNavController
import com.example.sibengkel2.BuildConfig
import com.example.sibengkel2.R
import com.example.sibengkel2.data.BengkelConfig
import com.example.sibengkel2.data.PaymentStatus
import com.example.sibengkel2.databinding.FragmentPaymentResultBinding

class PaymentResultFragment : Fragment() {
    private var _binding: FragmentPaymentResultBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentPaymentResultBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val args = requireArguments()
        val status = PaymentStatus.values().firstOrNull {
            it.name == args.getString(ARG_STATUS)
        } ?: PaymentStatus.MENUNGGU
        val expiresAt = args.getLong(ARG_EXPIRES_AT)
        val canRetry = expiresAt > System.currentTimeMillis()
        binding.paymentResultSimulationChip.visibility =
            if (BuildConfig.PAYMENT_SIMULATION) View.VISIBLE else View.GONE
        binding.paymentResultCode.text = "Kode booking: ${args.getString(ARG_BOOKING_CODE).orEmpty()}"
        binding.paymentResultAmount.text =
            "${if (status == PaymentStatus.LUNAS) "Jumlah dibayar" else "Jumlah pembayaran"}: " +
                BengkelConfig.formatRupiah(args.getLong(ARG_AMOUNT))

        when (status) {
            PaymentStatus.LUNAS -> {
                showState(
                    title = "Pembayaran Berhasil",
                    icon = R.drawable.ic_payment_success,
                    color = R.color.payment_success_text,
                    message = "Booking Anda menunggu konfirmasi bengkel.",
                    primary = "Lihat Riwayat",
                    secondary = "Kembali ke Beranda"
                )
                binding.paymentResultPrimaryButton.setOnClickListener { openHistory() }
                binding.paymentResultSecondaryButton.setOnClickListener { openHome() }
            }
            PaymentStatus.MENUNGGU -> {
                if (canRetry) {
                    showState(
                        title = "Menunggu Pembayaran",
                        icon = R.drawable.ic_payment_waiting,
                        color = R.color.payment_warning_text,
                        message = "Selesaikan pembayaran sebelum batas waktu berakhir.",
                        primary = "Bayar Lagi",
                        secondary = "Lihat Riwayat"
                    )
                    binding.paymentResultPrimaryButton.setOnClickListener { retryPayment() }
                    binding.paymentResultSecondaryButton.setOnClickListener { openHistory() }
                } else {
                    showState(
                        title = "Waktu Pembayaran Habis",
                        icon = R.drawable.ic_payment_failure,
                        color = R.color.payment_failure_text,
                        message = "Batas waktu pembayaran telah berakhir. Lihat status booking di Riwayat.",
                        primary = "Lihat Riwayat",
                        secondary = ""
                    )
                    binding.paymentResultPrimaryButton.setOnClickListener { openHistory() }
                }
            }
            PaymentStatus.GAGAL, PaymentStatus.KEDALUWARSA -> {
                val expired = status == PaymentStatus.KEDALUWARSA || !canRetry
                showState(
                    title = if (expired) "Waktu Pembayaran Habis" else "Pembayaran Gagal",
                    icon = R.drawable.ic_payment_failure,
                    color = R.color.payment_failure_text,
                    message = if (expired) {
                        "Batas waktu pembayaran telah berakhir. Lihat status booking di Riwayat."
                    } else {
                        "Pembayaran belum berhasil. Anda dapat mencoba kembali sebelum batas waktu."
                    },
                    primary = if (expired) "Lihat Riwayat" else "Coba Bayar Lagi",
                    secondary = if (expired) "" else "Lihat Riwayat"
                )
                binding.paymentResultPrimaryButton.setOnClickListener {
                    if (expired) openHistory() else retryPayment()
                }
                binding.paymentResultSecondaryButton.setOnClickListener { openHistory() }
                binding.paymentResultSecondaryButton.visibility =
                    if (expired) View.GONE else View.VISIBLE
            }
            else -> {
                showState(
                    title = status.label,
                    icon = R.drawable.ic_payment_waiting,
                    color = R.color.payment_warning_text,
                    message = "Silakan periksa status booking melalui Riwayat.",
                    primary = "Lihat Riwayat",
                    secondary = ""
                )
                binding.paymentResultPrimaryButton.setOnClickListener { openHistory() }
                binding.paymentResultSecondaryButton.visibility = View.GONE
            }
        }
        requireActivity().onBackPressedDispatcher.addCallback(
            viewLifecycleOwner,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() = openHistory()
            }
        )
    }

    private fun showState(
        title: String,
        icon: Int,
        color: Int,
        message: String,
        primary: String,
        secondary: String
    ) {
        binding.paymentResultIcon.setImageResource(icon)
        binding.paymentResultIcon.imageTintList =
            android.content.res.ColorStateList.valueOf(requireContext().getColor(color))
        binding.paymentResultTitle.text = title
        binding.paymentResultMessage.text = message
        binding.paymentResultPrimaryButton.text = primary
        binding.paymentResultSecondaryButton.text = secondary
        binding.paymentResultSecondaryButton.visibility =
            if (secondary.isBlank()) View.GONE else View.VISIBLE
    }

    private fun retryPayment() {
        val retryArgs = paymentRouteArgs(requireArguments()).apply {
            putBoolean(ARG_RETRY, true)
        }
        val options = NavOptions.Builder()
            .setPopUpTo(R.id.paymentFragment, true)
            .build()
        findNavController().navigate(R.id.paymentFragment, retryArgs, options)
    }

    private fun openHistory() {
        val options = NavOptions.Builder()
            .setPopUpTo(R.id.paymentFragment, true)
            .build()
        findNavController().navigate(R.id.navigation_history, null, options)
    }

    private fun openHome() {
        val options = NavOptions.Builder()
            .setPopUpTo(R.id.paymentFragment, true)
            .build()
        findNavController().navigate(R.id.navigation_home, null, options)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private companion object {
        const val ARG_STATUS = "payment_status"
        const val ARG_EXPIRES_AT = "expires_at"
        const val ARG_BOOKING_CODE = "booking_code"
        const val ARG_AMOUNT = "amount"
        const val ARG_RETRY = "retry"
    }
}
