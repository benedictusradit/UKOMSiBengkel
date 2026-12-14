package com.example.sibengkel2.ui.payment

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavOptions
import androidx.navigation.fragment.findNavController
import com.example.sibengkel2.R
import com.example.sibengkel2.data.PaymentChannel
import com.example.sibengkel2.data.PaymentGateways
import com.example.sibengkel2.data.PaymentInfo
import com.example.sibengkel2.data.PaymentStatus
import com.example.sibengkel2.databinding.FragmentSnapCheckoutBinding
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Menampilkan halaman pembayaran Midtrans Snap (GoPay, OVO, DANA) di dalam
 * aplikasi lewat WebView, sehingga pelanggan tidak dilempar ke Chrome.
 */
class SnapCheckoutFragment : Fragment() {
    private var _binding: FragmentSnapCheckoutBinding? = null
    private val binding get() = _binding!!
    private var statusJob: Job? = null
    private var finished = false
    private var finishedAtMillis = 0L

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentSnapCheckoutBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val args = requireArguments()
        val url = args.getString(ARG_CHECKOUT_URL).orEmpty()
        val method = args.getString(ARG_CHECKOUT_METHOD).orEmpty()
        val channelLabel = PaymentChannel.values().firstOrNull { it.name == method }?.label ?: method
        binding.snapTitle.text = if (method.isBlank()) "Pembayaran" else "Bayar $channelLabel"
        binding.snapRetryButton.setOnClickListener {
            binding.snapErrorPanel.visibility = View.GONE
            binding.snapWebView.visibility = View.VISIBLE
            binding.snapWebView.reload()
        }

        if (url.isBlank()) {
            showError("Tautan pembayaran Midtrans tidak tersedia.")
            return
        }
        setupWebView()
        binding.snapWebView.loadUrl(url)
        startStatusPolling()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWebView() {
        val webView = binding.snapWebView
        with(webView.settings) {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            cacheMode = WebSettings.LOAD_NO_CACHE
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            useWideViewPort = true
            loadWithOverviewMode = true
            setSupportMultipleWindows(false)
            javaScriptCanOpenWindowsAutomatically = true
        }
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true)
        webView.webChromeClient = WebChromeClient()
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?
            ): Boolean {
                val target = request?.url ?: return false
                return handleNavigation(target)
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                if (_binding == null) return
                binding.snapProgress.visibility = View.VISIBLE
                binding.snapErrorPanel.visibility = View.GONE
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                if (_binding == null) return
                binding.snapProgress.visibility = View.GONE
                if (isFinishUrl(url)) markFinished()
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?
            ) {
                if (request?.isForMainFrame != true) return
                showError(error?.description?.toString() ?: "Halaman pembayaran gagal dimuat.")
            }
        }
    }

    /** URL http(s) dibuka di WebView; skema aplikasi lain diteruskan ke aplikasinya. */
    private fun handleNavigation(uri: Uri): Boolean {
        val scheme = uri.scheme?.lowercase().orEmpty()
        if (scheme == "http" || scheme == "https") {
            if (isFinishUrl(uri.toString())) {
                markFinished()
                return true
            }
            return false
        }
        if (scheme == "about" || scheme == "javascript" || scheme == "data") return false

        val intent = if (scheme == "intent") {
            runCatching { Intent.parseUri(uri.toString(), Intent.URI_INTENT_SCHEME) }.getOrNull()
        } else {
            Intent(Intent.ACTION_VIEW, uri)
        }
        if (intent == null) return true
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            requireContext().startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(
                requireContext(),
                "Aplikasi pembayaran tidak terpasang. Pilih kanal lain atau pasang aplikasinya.",
                Toast.LENGTH_LONG
            ).show()
            true
        } catch (_: SecurityException) {
            true
        }
    }

    private fun isFinishUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val lower = url.lowercase()
        return lower.contains("/finish") ||
            lower.contains("status_code=") ||
            lower.contains("transaction_status=")
    }

    /** Halaman Snap sudah selesai; tunggu konfirmasi server sebelum pindah layar. */
    private fun markFinished() {
        if (_binding == null || finished) return
        finished = true
        finishedAtMillis = System.currentTimeMillis()
        binding.snapWebView.visibility = View.GONE
        binding.snapCheckingPanel.visibility = View.VISIBLE
        binding.snapCheckingText.text = "Memeriksa status pembayaran..."
    }

    private fun startStatusPolling() {
        if (statusJob?.isActive == true) return
        statusJob = viewLifecycleOwner.lifecycleScope.launch {
            while (isActive && _binding != null) {
                if (!isResumed) {
                    delay(1_000L)
                    continue
                }
                val bookingId = requireArguments().getString(ARG_BOOKING_ID).orEmpty()
                val latest: PaymentInfo? = try {
                    PaymentGateways.current.getPaymentStatus(bookingId)
                } catch (_: NotImplementedError) {
                    null
                } catch (_: IllegalStateException) {
                    null
                }
                if (finished && finishedAtMillis > 0L &&
                    System.currentTimeMillis() - finishedAtMillis > PENDING_HINT_MILLIS
                ) {
                    binding.snapCheckingText.text =
                        "Pembayaran belum terkonfirmasi. Tekan kembali untuk memeriksa status."
                }
                if (latest != null && latest.status != PaymentStatus.MENUNGGU) {
                    openResult(latest)
                    return@launch
                }
                delay(STATUS_INTERVAL_MILLIS)
            }
        }
    }

    private fun openResult(info: PaymentInfo) {
        statusJob?.cancel()
        statusJob = null
        val args = paymentRouteArgs(requireArguments(), info).apply {
            putString(ARG_PAYMENT_STATUS, info.status.name)
            putLong(ARG_EXPIRES_AT, info.expiresAtMillis ?: 0L)
        }
        val options = NavOptions.Builder()
            .setPopUpTo(R.id.paymentFragment, true)
            .build()
        findNavController().navigate(R.id.paymentResultFragment, args, options)
    }

    private fun leaveCheckout() {
        if (_binding == null) return
        AlertDialog.Builder(requireContext())
            .setTitle("Keluar dari pembayaran?")
            .setMessage(
                "Pembayaran yang sudah dibuat tetap berlaku sampai batas waktunya. " +
                    "Anda bisa melanjutkannya dari menu Riwayat."
            )
            .setPositiveButton("Keluar") { _, _ -> findNavController().popBackStack() }
            .setNegativeButton("Lanjut Bayar", null)
            .show()
    }

    private fun showError(message: String) {
        if (_binding == null) return
        binding.snapProgress.visibility = View.GONE
        binding.snapWebView.visibility = View.GONE
        binding.snapErrorPanel.visibility = View.VISIBLE
        binding.snapErrorText.text = message
    }

    override fun onDestroyView() {
        statusJob?.cancel()
        statusJob = null
        binding.snapWebView.stopLoading()
        binding.snapWebView.loadUrl("about:blank")
        binding.snapWebView.destroy()
        super.onDestroyView()
        _binding = null
    }

    private companion object {
        const val ARG_CHECKOUT_URL = "checkout_url"
        const val ARG_CHECKOUT_METHOD = "checkout_method"
        const val ARG_BOOKING_ID = "booking_id"
        const val ARG_PAYMENT_STATUS = "payment_status"
        const val ARG_EXPIRES_AT = "expires_at"
        const val STATUS_INTERVAL_MILLIS = 3_000L
        const val PENDING_HINT_MILLIS = 45_000L
    }
}
