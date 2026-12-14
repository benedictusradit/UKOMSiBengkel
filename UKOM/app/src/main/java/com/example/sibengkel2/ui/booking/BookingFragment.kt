package com.example.sibengkel2.ui.booking

import android.app.DatePickerDialog
import android.os.Bundle
import android.graphics.Typeface
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.BaseAdapter
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.example.sibengkel2.BuildConfig
import com.example.sibengkel2.R
import com.example.sibengkel2.data.BengkelConfig
import com.example.sibengkel2.data.Kendaraan
import com.example.sibengkel2.data.Promo
import com.example.sibengkel2.data.ApiRepository
import com.example.sibengkel2.data.ApiResult
import com.example.sibengkel2.data.PaymentChannel
import com.example.sibengkel2.data.PaymentChannelConfig
import com.example.sibengkel2.data.PaymentGateways
import com.example.sibengkel2.data.PriceEstimateDto
import com.example.sibengkel2.data.ServiceDto
import com.example.sibengkel2.data.SlotDto
import com.example.sibengkel2.data.RiwayatServis
import com.example.sibengkel2.databinding.FragmentBookingBinding
import com.example.sibengkel2.databinding.ItemPaymentChannelBinding
import com.example.sibengkel2.databinding.ItemBookingServiceBinding
import com.example.sibengkel2.databinding.ItemBookingVehicleBinding
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.example.sibengkel2.ui.common.ServiceIcons
import com.example.sibengkel2.ui.common.VehicleIcons

private const val SHOW_PAY_AT_SHOP = false

class BookingFragment : Fragment() {
    private var _binding: FragmentBookingBinding? = null
    private val binding get() = _binding!!
    private var promoTitle: String = ""
    private var pendingPromoId: String? = null
    private var selectedPromo: Promo? = null
    private var selectedVehicle: Kendaraan? = null
    private var selectedService: String = ""
    private var selectedDate: Calendar = Calendar.getInstance()
    private var selectedTime: Pair<Int, Int> = Calendar.getInstance().let {
        it.get(Calendar.HOUR_OF_DAY) to it.get(Calendar.MINUTE)
    }
    private var vehicles: List<Kendaraan> = emptyList()
    private val activeBookings = mutableMapOf<String, RiwayatServis>()
    private var serviceOptions: List<ServiceDto> = emptyList()
    private var promoOptions: List<Promo> = emptyList()
    private var slotOptions: List<SlotDto> = emptyList()
    private var priceEstimate: PriceEstimateDto? = null
    private var estimateJob: Job? = null
    private var dataLoading = false
    private var servicesLoading = false
    private var serviceLoadError: String? = null
    private var promosLoading = false
    private var promoLoadError: String? = null
    private var isOnlinePaymentSelected = !SHOW_PAY_AT_SHOP
    private var selectedChannel = PaymentChannel.QRIS
    private var activePaymentChannels =
        if (BuildConfig.PAYMENT_SIMULATION) PaymentChannelConfig.activeChannels else emptyList()
    private var paymentChannelsLoading = false
    private var paymentChannelsError: String? = null
    private var paymentAccordionExpanded = true
    private var estimateError: String? = null
    private var isEstimateLoading = false
    private var isBookingSubmitting = false

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentBookingBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        isOnlinePaymentSelected = savedInstanceState?.getBoolean(KEY_ONLINE_PAYMENT_SELECTED)
            ?: !SHOW_PAY_AT_SHOP
        selectedChannel = savedInstanceState?.getString(KEY_SELECTED_CHANNEL)
            ?.let { name -> PaymentChannel.values().firstOrNull { it.name == name } }
            ?.takeIf { it in PaymentChannelConfig.activeChannels }
            ?: PaymentChannelConfig.activeChannels.firstOrNull()
            ?: PaymentChannel.QRIS
        paymentAccordionExpanded =
            savedInstanceState?.getBoolean(KEY_PAYMENT_ACCORDION_EXPANDED) ?: true
        binding.paymentMethodSection.visibility = View.VISIBLE
        binding.onlinePaymentCard.visibility = View.VISIBLE
        binding.payAtWorkshopCard.visibility =
            if (SHOW_PAY_AT_SHOP) View.VISIBLE else View.GONE
        arguments?.let {
            promoTitle = it.getString("promo_title").orEmpty()
            selectedService = it.getString("service_type").orEmpty()
            pendingPromoId = it.getString("promo_id")
            selectedPromo = ApiRepository.promoDto(pendingPromoId.orEmpty())
                ?.let(ApiRepository::mapPromo)
                ?: ApiRepository.cachedPromos()?.firstOrNull { promo -> promo.title == promoTitle }
                    ?.let(ApiRepository::mapPromo)
        }
        binding.screenHeader.screenSectionLabel.text = "Booking"
        loadData()
        displayInitialSelections()
        setupClickListeners()
        renderPaymentMethodSelection()
        if (!BuildConfig.PAYMENT_SIMULATION) loadPaymentChannels()
        binding.notesEditText.doAfterTextChanged { updateSummary() }
        updateSummary(requestEstimate = true)
        refreshData()
    }

    private fun loadData() {
        vehicles = ApiRepository.getVehicles()
        activeBookings.clear()
        vehicles.forEach { vehicle ->
            ApiRepository.activeBookingFor(vehicle)?.let {
                activeBookings[vehicle.id] = it
            }
        }
        val previouslySelected = selectedVehicle?.let { current ->
            vehicles.firstOrNull { it.id == current.id && it.id !in activeBookings }
        }
        selectedVehicle = previouslySelected
            ?: vehicles.firstOrNull { it.isDefault && it.id !in activeBookings }
            ?: vehicles.firstOrNull { it.id !in activeBookings }

        if (selectedVehicle != null && serviceOptions.isNotEmpty()) {
            val validServices = serviceOptions.map { it.name }
            if (selectedService.isBlank() || selectedService !in validServices) {
                selectedService = ""
            }
        }

        if (serviceOptions.isNotEmpty() && selectedPromo != null && !promoMatchesCurrentSelection()) {
            selectedPromo = null
            promoTitle = ""
        }
    }

    private fun refreshData() {
        if (dataLoading || _binding == null) return
        dataLoading = true
        promosLoading = true
        promoLoadError = null
        servicesLoading = selectedVehicle != null
        serviceLoadError = null
        renderPromoPicker()
        renderServiceOptions()
        viewLifecycleOwner.lifecycleScope.launch {
            val vehicleResult = ApiRepository.fetchVehicles()
            val bookingResult = ApiRepository.refreshActiveBookings()
            val promoResult = ApiRepository.fetchPromos(force = true)
            if (_binding == null) return@launch
            dataLoading = false
            if (vehicleResult is ApiResult.Success) vehicles = vehicleResult.value
            if (bookingResult is ApiResult.Success) {
                activeBookings.clear()
                vehicles.forEach { v -> ApiRepository.activeBookingFor(v)?.let { activeBookings[v.id] = it } }
            }
            if (promoResult is ApiResult.Success) {
                promoOptions = promoResult.value.filter { it.isSelectable }.map(ApiRepository::mapPromo)
                selectedPromo = pendingPromoId?.let { id ->
                    promoOptions.firstOrNull { it.id == id }
                } ?: selectedPromo ?: promoTitle.takeIf(String::isNotBlank)?.let { title ->
                    promoOptions.firstOrNull { it.title == title }
                }
            } else if (promoResult is ApiResult.Error) {
                promoLoadError = promoResult.error.message
            } else if (promoResult is ApiResult.NetworkError) {
                promoLoadError = promoResult.message
            }
            promosLoading = false
            renderPromoPicker()
            loadData()
            val category = selectedVehicle?.category
            servicesLoading = category != null
            serviceLoadError = null
            renderServiceOptions()
            val serviceResult = category?.let {
                ApiRepository.fetchServices(if (it == com.example.sibengkel2.data.KategoriKendaraan.MOBIL) "mobil" else "motor")
            }
            servicesLoading = false
            if (serviceResult is ApiResult.Success) {
                serviceOptions = serviceResult.value
                if (selectedService !in serviceOptions.map { it.name }) selectedService = ""
                if (selectedPromo != null && !promoMatchesCurrentSelection()) selectedPromo = null
            } else if (serviceResult is ApiResult.Error) {
                serviceLoadError = serviceResult.error.message
            } else if (serviceResult is ApiResult.NetworkError) {
                serviceLoadError = serviceResult.message
            }
            val failed = listOfNotNull(vehicleResult, bookingResult, promoResult, serviceResult)
                .firstOrNull { it is ApiResult.Error || it is ApiResult.NetworkError }
            if (failed != null) {
                val message = when (failed) {
                    is ApiResult.Error -> failed.error.message
                    is ApiResult.NetworkError -> failed.message
                    else -> ""
                }
                Toast.makeText(requireContext(), message, Toast.LENGTH_LONG).show()
            }
            renderVehicleOptions()
            renderServiceOptions()
            updateSummary(requestEstimate = true)
        }
    }

    private fun displayInitialSelections() {
        renderVehicleOptions()
        renderServiceOptions()
        renderPromoPicker()
        val dateFormat = SimpleDateFormat("EEE, d MMM yyyy", Locale.forLanguageTag("id-ID"))
        binding.datePickerButton.text = dateFormat.format(selectedDate.time)
        binding.timePickerButton.text = String.format(
            Locale.getDefault(), "%02d:%02d", selectedTime.first, selectedTime.second
        )
    }

    private fun setupClickListeners() {
        binding.addVehicleBookingButton.setOnClickListener {
            it.performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK)
            findNavController().navigate(R.id.navigation_profile)
        }
        binding.datePickerButton.setOnClickListener {
            it.performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK)
            showDatePicker()
        }
        binding.timePickerButton.setOnClickListener {
            it.performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK)
            showTimePicker()
        }
        binding.confirmBookingButton.setOnClickListener {
            it.performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK)
            confirmBooking()
        }
        binding.payAtWorkshopCard.setOnClickListener {
            isOnlinePaymentSelected = false
            renderPaymentMethodSelection()
            updateSummary()
        }
        binding.onlinePaymentHeader.setOnClickListener {
            isOnlinePaymentSelected = true
            paymentAccordionExpanded = !paymentAccordionExpanded
            renderPaymentMethodSelection()
            updateSummary()
        }
        binding.promoPicker.setOnClickListener {
            it.performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK)
            when {
                promosLoading -> Unit
                promoLoadError != null -> loadPromos()
                else -> showPromoPicker()
            }
        }
        binding.estimateRetryButton.setOnClickListener { updateSummary(requestEstimate = true) }
    }

    private fun renderPaymentMethodSelection() {
        if (_binding == null) return
        binding.paymentMethodAvailability.text =
            if (SHOW_PAY_AT_SHOP) "Online & Bengkel" else "Hanya Online"
        binding.payAtWorkshopCard.strokeColor = requireContext().getColor(
            if (!isOnlinePaymentSelected) R.color.primary else R.color.outline_variant
        )
        binding.payAtWorkshopCard.strokeWidth = dp(if (!isOnlinePaymentSelected) 2 else 1)
        binding.workshopPaymentCheck.visibility =
            if (!isOnlinePaymentSelected && SHOW_PAY_AT_SHOP) View.VISIBLE else View.GONE
        binding.onlinePaymentCard.setCardBackgroundColor(
            requireContext().getColor(
                if (isOnlinePaymentSelected) R.color.payment_selected_surface else R.color.surface
            )
        )
        binding.onlinePaymentCard.strokeColor = requireContext().getColor(
            if (isOnlinePaymentSelected) R.color.primary else R.color.outline_variant
        )
        binding.onlinePaymentCard.strokeWidth = dp(if (isOnlinePaymentSelected) 2 else 1)
        binding.onlinePaymentCheck.visibility =
            if (isOnlinePaymentSelected) View.VISIBLE else View.GONE
        binding.paymentChannelAccordion.visibility =
            if (paymentAccordionExpanded) View.VISIBLE else View.GONE
        binding.paymentAccordionArrow.animate()
            .rotation(if (paymentAccordionExpanded) 180f else 0f)
            .setDuration(180L)
            .start()
        binding.cardPaymentInfoCard.visibility =
            if (selectedChannel == PaymentChannel.CARD && isOnlinePaymentSelected) View.VISIBLE else View.GONE
        renderPaymentChannels()
        renderBookingButton()
    }

    private fun renderPaymentChannels() {
        val container = binding.paymentChannelListContainer
        container.removeAllViews()
        val activeChannels = activePaymentChannels
        if (activeChannels.isEmpty()) {
            container.addView(TextView(requireContext()).apply {
                text = when {
                    paymentChannelsLoading -> "Memuat saluran pembayaran..."
                    paymentChannelsError != null -> "Gagal memuat saluran pembayaran. Ketuk untuk mencoba lagi."
                    else -> "Belum ada saluran pembayaran yang tersedia."
                }
                textSize = 14f
                setTextColor(requireContext().getColor(R.color.text_secondary))
                setPadding(0, dp(8), 0, dp(12))
                isClickable = paymentChannelsError != null
                setOnClickListener {
                    if (paymentChannelsError != null) loadPaymentChannels()
                }
            })
            return
        }
        if (selectedChannel !in activeChannels) selectedChannel = activeChannels.first()

        activeChannels.groupBy { it.group }.forEach { (group, channels) ->
            val groupHeader = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(10), 0, dp(8))
            }
            val groupTitle = TextView(requireContext()).apply {
                text = group.label
                textSize = 14f
                setTextColor(requireContext().getColor(R.color.on_surface))
                setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL))
                layoutParams =
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            groupHeader.addView(groupTitle)
            group.trailingLabel?.let { trailingLabel ->
                groupHeader.addView(TextView(requireContext()).apply {
                    text = trailingLabel
                    textSize = 14f
                    setTextColor(requireContext().getColor(R.color.text_secondary))
                })
            }
            container.addView(
                groupHeader,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            )

            channels.forEach { channel ->
                val selected = channel == selectedChannel
                val row = ItemPaymentChannelBinding.inflate(
                    layoutInflater,
                    container,
                    false
                )
                row.paymentChannelName.text = channel.label
                row.paymentChannelDescription.text = channel.description
                row.paymentChannelIcon.setImageResource(channel.iconRes)
                row.paymentChannelBadge.visibility =
                    if (channel.badge == null) View.GONE else View.VISIBLE
                row.paymentChannelBadge.text = channel.badge.orEmpty()
                row.paymentChannelSelected.visibility =
                    if (selected) View.VISIBLE else View.GONE
                row.paymentChannelCard.setCardBackgroundColor(
                    requireContext().getColor(
                        if (selected) R.color.payment_selected_surface else R.color.surface
                    )
                )
                row.paymentChannelCard.strokeColor = requireContext().getColor(
                    if (selected) R.color.primary else R.color.outline_variant
                )
                row.paymentChannelCard.strokeWidth = dp(if (selected) 2 else 1)
                row.paymentChannelCard.contentDescription =
                    "${channel.label}${if (selected) ", dipilih" else ""}"
                row.paymentChannelCard.setOnClickListener {
                    selectedChannel = channel
                    isOnlinePaymentSelected = true
                    renderPaymentMethodSelection()
                    updateSummary()
                }
                container.addView(row.root)
            }
        }
    }

    private fun renderBookingButton() {
        if (_binding == null) return
        binding.confirmBookingButton.isEnabled =
            !isBookingSubmitting && (!isOnlinePaymentSelected || activePaymentChannels.isNotEmpty())
        binding.confirmBookingButton.text = when {
            isBookingSubmitting -> "Memproses..."
            isOnlinePaymentSelected -> buildString {
                append("Booking & Bayar")
                priceEstimate?.let { append(" ${formatPaymentAmount(it.estimatedTotal)}") }
            }
            else -> "Konfirmasi Booking"
        }
        binding.confirmBookingButton.icon =
            if (isOnlinePaymentSelected) {
                androidx.core.content.ContextCompat.getDrawable(
                    requireContext(),
                    R.drawable.ic_payment_lock
                )
            } else {
                null
            }
    }

    private fun loadPaymentChannels() {
        if (_binding == null || paymentChannelsLoading) return
        paymentChannelsLoading = true
        paymentChannelsError = null
        renderPaymentMethodSelection()
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val available = PaymentGateways.current.getPaymentOptions("")
                    .mapNotNull { name ->
                        PaymentChannel.values().firstOrNull { it.name == name }
                    }
                if (_binding == null) return@launch
                activePaymentChannels = available
                paymentChannelsError = if (available.isEmpty()) {
                    "Belum ada saluran pembayaran yang tersedia."
                } else {
                    null
                }
                if (selectedChannel !in activePaymentChannels) {
                    selectedChannel = activePaymentChannels.firstOrNull() ?: PaymentChannel.QRIS
                }
            } catch (error: NotImplementedError) {
                paymentChannelsError = error.message ?: "Saluran pembayaran belum tersedia."
            } catch (error: IllegalStateException) {
                paymentChannelsError = error.message ?: "Saluran pembayaran tidak dapat dimuat."
            } catch (error: IllegalArgumentException) {
                paymentChannelsError = error.message ?: "Data saluran pembayaran tidak valid."
            } finally {
                if (_binding != null) {
                    paymentChannelsLoading = false
                    renderPaymentMethodSelection()
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean(KEY_ONLINE_PAYMENT_SELECTED, isOnlinePaymentSelected)
        outState.putString(KEY_SELECTED_CHANNEL, selectedChannel.name)
        outState.putBoolean(KEY_PAYMENT_ACCORDION_EXPANDED, paymentAccordionExpanded)
        super.onSaveInstanceState(outState)
    }

    private fun renderVehicleOptions() {
        val container = binding.vehicleOptionsContainer
        container.removeAllViews()
        if (vehicles.isEmpty()) {
            val message = TextView(requireContext()).apply {
                text = "Belum ada kendaraan. Tambahkan kendaraan untuk melanjutkan booking."
                textSize = 14f
                setTextColor(requireContext().getColor(R.color.text_secondary))
                setPadding(dp(14), dp(14), dp(14), dp(14))
                setBackgroundResource(R.drawable.bg_card_modern)
            }
            container.addView(message)
            return
        }

        if (activeBookings.size == vehicles.size) {
            container.addView(TextView(requireContext()).apply {
                text = "Semua kendaraan Anda sedang dalam proses servis."
                textSize = 14f
                setTextColor(requireContext().getColor(R.color.warning))
                setPadding(dp(14), dp(12), dp(14), dp(12))
                setBackgroundResource(R.drawable.bg_card_modern)
            })
        }

        vehicles.forEach { vehicle ->
            val item = ItemBookingVehicleBinding.inflate(layoutInflater, container, false)
            val isSelected = selectedVehicle?.id == vehicle.id
            val activeBooking = activeBookings[vehicle.id]
            item.vehicleOptionName.text = "${vehicle.brand} ${vehicle.model}"
            item.vehicleOptionDetail.text = "${vehicle.licensePlate} • ${vehicle.category.label}"
            item.vehicleOptionIcon.setImageResource(VehicleIcons.forType(vehicle.category.label))
            item.vehicleOptionDefault.visibility = if (vehicle.isDefault) View.VISIBLE else View.GONE
            item.vehicleOptionActive.visibility = if (activeBooking == null) View.GONE else View.VISIBLE
            item.vehicleOptionSelected.visibility = if (isSelected) View.VISIBLE else View.GONE
            item.root.strokeColor = requireContext().getColor(
                if (isSelected) R.color.primary else R.color.outline_variant
            )
            item.root.strokeWidth = dp(if (isSelected) 2 else 1)
            item.root.setCardBackgroundColor(
                requireContext().getColor(
                    if (isSelected) R.color.surface else R.color.surface_variant
                )
            )
            item.root.alpha = if (activeBooking == null) 1f else 0.62f
            item.root.setOnClickListener {
                if (activeBooking != null) {
                    showActiveBookingDialog(vehicle, activeBooking)
                    return@setOnClickListener
                }
                selectedVehicle = vehicle
                val validServices = serviceOptions.map { it.name }
                if (selectedService.isBlank() || selectedService !in validServices) {
                    selectedService = ""
                }
                serviceOptions = emptyList()
                if (selectedPromo != null && !promoMatchesCurrentSelection()) {
                    selectedPromo = null
                    promoTitle = ""
                }
                renderVehicleOptions()
                renderServiceOptions()
                loadServicesForSelectedVehicle()
                updateSummary(requestEstimate = true)
            }
            container.addView(item.root)
        }
    }

    private fun showActiveBookingDialog(vehicle: Kendaraan, booking: RiwayatServis) {
        val date = booking.date.substringBeforeLast(",").trim().ifBlank { booking.date }
        val time = booking.date.substringAfterLast(",", "").trim()
        val dateAndTime = if (time.isBlank()) date else "$date $time"
        val status = when (booking.status) {
            com.example.sibengkel2.data.BookingStatus.PENDING -> "Menunggu Konfirmasi"
            com.example.sibengkel2.data.BookingStatus.CONFIRMED -> "Dikonfirmasi"
            com.example.sibengkel2.data.BookingStatus.IN_PROGRESS -> "Sedang Servis"
            com.example.sibengkel2.data.BookingStatus.COMPLETED -> "Selesai"
            com.example.sibengkel2.data.BookingStatus.CANCELLED -> "Dibatalkan"
            com.example.sibengkel2.data.BookingStatus.UNKNOWN -> "Tidak diketahui"
        }
        val dialog = AlertDialog.Builder(requireContext())
            .setTitle("Booking aktif")
            .setMessage(
                "Kendaraan ${vehicle.brand} ${vehicle.model} (${vehicle.licensePlate}) " +
                    "sudah dibooking (${booking.serviceType}, $dateAndTime, status $status). " +
                    "Anda dapat membooking lagi setelah servis selesai."
            )
            .setPositiveButton("Lihat Booking") { _, _ ->
                findNavController().navigate(R.id.navigation_history)
            }
            .setNegativeButton("Tutup", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).minHeight =
                maxOf(dialog.getButton(AlertDialog.BUTTON_POSITIVE).minHeight, dp(48))
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).minHeight =
                maxOf(dialog.getButton(AlertDialog.BUTTON_NEGATIVE).minHeight, dp(48))
        }
        dialog.show()
    }

    private fun refreshAvailability() {
        refreshData()
    }

    private fun loadServicesForSelectedVehicle() {
        val vehicle = selectedVehicle ?: return
        servicesLoading = true
        serviceLoadError = null
        renderServiceOptions()
        viewLifecycleOwner.lifecycleScope.launch {
            when (val result = ApiRepository.fetchServices(
                if (vehicle.category == com.example.sibengkel2.data.KategoriKendaraan.MOBIL) "mobil" else "motor"
            )) {
                is ApiResult.Success -> {
                    if (_binding == null || selectedVehicle?.id != vehicle.id) return@launch
                    servicesLoading = false
                    serviceOptions = result.value
                    if (selectedService !in serviceOptions.map { it.name }) selectedService = ""
                    if (selectedPromo != null && !promoMatchesCurrentSelection()) selectedPromo = null
                    renderServiceOptions()
                    updateSummary(requestEstimate = true)
                }
                is ApiResult.Error -> if (_binding != null) {
                    servicesLoading = false
                    serviceLoadError = result.error.message
                    renderServiceOptions()
                    Toast.makeText(requireContext(), result.error.message, Toast.LENGTH_LONG).show()
                }
                is ApiResult.NetworkError -> if (_binding != null) {
                    servicesLoading = false
                    serviceLoadError = result.message
                    renderServiceOptions()
                    Toast.makeText(requireContext(), result.message, Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun loadPromos() {
        promosLoading = true
        promoLoadError = null
        renderPromoPicker()
        viewLifecycleOwner.lifecycleScope.launch {
            when (val result = ApiRepository.fetchPromos(force = true)) {
                is ApiResult.Success -> {
                    if (_binding == null) return@launch
                    promoOptions = result.value.filter { it.isSelectable }.map(ApiRepository::mapPromo)
                    selectedPromo = pendingPromoId?.let { id ->
                        promoOptions.firstOrNull { it.id == id }
                    } ?: selectedPromo ?: promoTitle.takeIf(String::isNotBlank)?.let { title ->
                        promoOptions.firstOrNull { it.title == title }
                    }
                    promosLoading = false
                    renderPromoPicker()
                }
                is ApiResult.Error -> if (_binding != null) {
                    promosLoading = false
                    promoLoadError = result.error.message
                    renderPromoPicker()
                    Toast.makeText(requireContext(), result.error.message, Toast.LENGTH_LONG).show()
                }
                is ApiResult.NetworkError -> if (_binding != null) {
                    promosLoading = false
                    promoLoadError = result.message
                    renderPromoPicker()
                    Toast.makeText(requireContext(), result.message, Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun renderPromoPicker() {
        binding.promoPickerText.text = selectedPromo?.let { "${it.title} • ${it.discount}" }
            ?: when {
                promosLoading -> "Memuat promo..."
                promoLoadError != null -> "${promoLoadError}\nCoba Lagi"
                else -> "Pilih promo yang sesuai layanan"
            }
    }

    private fun renderServiceOptions() {
        val container = binding.serviceOptionsContainer
        container.removeAllViews()

        if (selectedVehicle == null) {
            container.addView(TextView(requireContext()).apply {
                text = "Pilih kendaraan terlebih dahulu"
                textSize = 14f
                setTextColor(requireContext().getColor(R.color.text_secondary))
                setPadding(dp(14), dp(14), dp(14), dp(14))
            })
            return
        }

        val services = serviceOptions
        if (servicesLoading || services.isEmpty()) {
            val error = serviceLoadError
            container.addView(TextView(requireContext()).apply {
                text = when {
                    servicesLoading -> "Memuat layanan..."
                    error != null -> "$error\nCoba Lagi"
                    else -> "Tidak ada layanan tersedia untuk kategori kendaraan ini."
                }
                textSize = 14f
                setTextColor(requireContext().getColor(R.color.text_secondary))
                setPadding(dp(14), dp(14), dp(14), dp(14))
                if (error != null) setOnClickListener { loadServicesForSelectedVehicle() }
            })
            return
        }

        services.forEach { service ->
            val item = ItemBookingServiceBinding.inflate(layoutInflater, container, false)
            val isSelected = selectedService == service.name
            item.serviceOptionName.text = service.name
            item.serviceOptionIcon.setImageResource(ServiceIcons.forName(service.name))
            item.serviceOptionPrice.text = "${selectedVehicle!!.category.label} • ${BengkelConfig.formatRupiah(service.price)}"
            item.serviceOptionSelected.visibility = if (isSelected) View.VISIBLE else View.GONE
            item.root.strokeColor = requireContext().getColor(
                if (isSelected) R.color.primary else R.color.outline_variant
            )
            item.root.strokeWidth = dp(if (isSelected) 2 else 1)
            item.root.setCardBackgroundColor(
                requireContext().getColor(
                    if (isSelected) R.color.surface else R.color.surface_variant
                )
            )
            item.root.setOnClickListener {
                selectedService = service.name
                if (selectedPromo != null && !promoMatchesCurrentSelection()) {
                    selectedPromo = null
                    promoTitle = ""
                }
                renderPromoPicker()
                renderServiceOptions()
                updateSummary(requestEstimate = true)
            }
            container.addView(item.root)
        }
    }

    private fun showDatePicker() {
        val now = Calendar.getInstance()
        DatePickerDialog(
            requireContext(),
            { _, year, month, day ->
                selectedDate.set(year, month, day)
                binding.datePickerButton.text = SimpleDateFormat(
                    "EEE, d MMM yyyy", Locale.forLanguageTag("id-ID")
                ).format(selectedDate.time)
                slotOptions = emptyList()
                updateSummary()
                loadSlots()
            },
            selectedDate.get(Calendar.YEAR),
            selectedDate.get(Calendar.MONTH),
            selectedDate.get(Calendar.DAY_OF_MONTH)
        ).apply {
            datePicker.minDate = now.timeInMillis
        }.show()
    }

    private fun loadSlots(openPicker: Boolean = false) {
        val vehicle = selectedVehicle ?: return
        val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(selectedDate.time)
        viewLifecycleOwner.lifecycleScope.launch {
            when (val result = ApiRepository.fetchSlots(date, vehicle.category)) {
                is ApiResult.Success -> {
                    slotOptions = result.value
                    if (openPicker && _binding != null) showSlotPicker()
                }
                is ApiResult.Error -> if (_binding != null) {
                    Toast.makeText(requireContext(), result.error.message, Toast.LENGTH_LONG).show()
                }
                is ApiResult.NetworkError -> if (_binding != null) {
                    Toast.makeText(requireContext(), result.message, Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun showTimePicker() {
        loadSlots(openPicker = true)
    }

    private fun showSlotPicker() {
        if (slotOptions.isEmpty()) {
            Toast.makeText(requireContext(), "Tidak ada slot tersedia untuk tanggal ini.", Toast.LENGTH_LONG).show()
            return
        }
        val options = slotOptions
        val list = android.widget.ListView(requireContext())
        list.adapter = object : BaseAdapter() {
            override fun getCount() = options.size
            override fun getItem(position: Int) = options[position]
            override fun getItemId(position: Int) = position.toLong()
            override fun isEnabled(position: Int) = options[position].available
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val text = (convertView as? TextView) ?: TextView(requireContext()).apply {
                    setPadding(dp(20), dp(14), dp(20), dp(14))
                    textSize = 16f
                }
                val slot = options[position]
                text.text = if (slot.available) slot.time else "${slot.time} • Tidak tersedia"
                text.alpha = if (slot.available) 1f else 0.45f
                return text
            }
        }
        val dialog = AlertDialog.Builder(requireContext())
            .setTitle("Pilih jam")
            .setView(list)
            .setNegativeButton("Batal", null)
            .create()
        list.setOnItemClickListener { _, _, position, _ ->
            val slot = options[position]
            if (slot.available) {
                val parts = slot.time.split(":")
                val hour = parts.getOrNull(0)?.toIntOrNull()
                val minute = parts.getOrNull(1)?.toIntOrNull()
                if (hour != null && minute != null) {
                    selectedTime = hour to minute
                    binding.timePickerButton.text = slot.time
                    updateSummary()
                    dialog.dismiss()
                }
            }
        }
        dialog.show()
    }

    private fun showPromoPicker() {
        if (selectedVehicle == null || selectedService.isBlank()) {
            Toast.makeText(requireContext(), "Pilih kendaraan dan jenis servis terlebih dahulu", Toast.LENGTH_SHORT).show()
            return
        }

        val selectedServiceId = serviceOptions.firstOrNull { it.name == selectedService }?.id
        val selectedCategory = if (selectedVehicle?.category == com.example.sibengkel2.data.KategoriKendaraan.MOBIL) "mobil" else "motor"
        val promos = promoOptions.filter { promo ->
            val dto = ApiRepository.promoDto(promo.id)
            dto != null &&
                (dto.serviceId == null || dto.serviceId == selectedServiceId) &&
                (dto.vehicleCategory == null || dto.vehicleCategory.equals(selectedCategory, true))
        }
        if (promos.isEmpty()) {
            Toast.makeText(requireContext(), "Belum ada promo untuk layanan ini", Toast.LENGTH_SHORT).show()
            return
        }

        val options = listOf("Tanpa promo") + promos.map { "${it.title} — ${it.discount}" }
        AlertDialog.Builder(requireContext())
            .setTitle("Pilih promo")
            .setItems(options.toTypedArray()) { _, index ->
                val chosenPromo = promos.getOrNull(index - 1)
                selectedPromo = chosenPromo
                promoTitle = chosenPromo?.title.orEmpty()
                renderPromoPicker()
                updateSummary(requestEstimate = true)
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun promoMatchesCurrentSelection(): Boolean {
        return selectedVehicle != null &&
            selectedService.isNotBlank() &&
            selectedPromo != null &&
            ApiRepository.promoDto(selectedPromo!!.id)?.let { dto ->
                val selectedId = serviceOptions.firstOrNull { it.name == selectedService }?.id
                (dto.serviceId == null || dto.serviceId == selectedId) &&
                    (dto.vehicleCategory == null || dto.vehicleCategory.equals(
                        if (selectedVehicle?.category == com.example.sibengkel2.data.KategoriKendaraan.MOBIL) "mobil" else "motor",
                        true
                    ))
            } == true
    }

    private fun updateSummary(requestEstimate: Boolean = false) {
        if (requestEstimate) {
            estimateJob?.cancel()
            priceEstimate = null
            estimateError = null
            val vehicle = selectedVehicle
            val service = serviceOptions.firstOrNull { it.name == selectedService }
            isEstimateLoading = vehicle != null && service != null
            if (vehicle != null && service != null) {
                updateSummary()
                estimateJob = viewLifecycleOwner.lifecycleScope.launch {
                    delay(300)
                    when (val result = ApiRepository.estimate(vehicle.id, service.id, selectedPromo)) {
                        is ApiResult.Success -> {
                            priceEstimate = result.value
                            estimateError = null
                            isEstimateLoading = false
                            if (_binding != null) updateSummary()
                        }
                        is ApiResult.Error -> if (_binding != null) {
                            estimateError = result.error.message
                            isEstimateLoading = false
                            updateSummary()
                        }
                        is ApiResult.NetworkError -> if (_binding != null) {
                            estimateError = result.message
                            isEstimateLoading = false
                            updateSummary()
                        }
                    }
                }
            } else {
                isEstimateLoading = false
            }
        }
        val vehicleText = selectedVehicle?.let { "${it.brand} ${it.model} (${it.licensePlate})" } ?: "-"
        val serviceText = selectedService.ifBlank { "-" }
        val dateText = binding.datePickerButton.text?.toString().orEmpty().ifBlank { "-" }
        val timeText = binding.timePickerButton.text?.toString().orEmpty().ifBlank { "-" }
        val notes = binding.notesEditText.text?.toString()?.trim().orEmpty()
        val estimate = priceEstimate

        val container = binding.bookingSummaryContainer
        container.removeAllViews()
        addSummaryRow(container, "Kendaraan", vehicleText, isPlaceholder = vehicleText == "-")
        addSummaryRow(container, "Jenis Servis", serviceText, isPlaceholder = serviceText == "-")
        addSummaryRow(container, "Jadwal", "$dateText, $timeText")
        addSummaryRow(
            container,
            "Metode Bayar",
            if (isOnlinePaymentSelected) selectedChannel.label else "Bayar di Bengkel",
            valueColor = R.color.booking_accent
        )
        if (notes.isNotBlank()) addSummaryRow(container, "Catatan", notes)
        addSummaryDivider(container)

        addSummaryRow(
            container,
            "Harga Layanan",
            estimate?.let { formatPaymentAmount(it.normalPrice) } ?: "-",
            isPlaceholder = estimate == null
        )
        if (selectedPromo != null && (estimate?.discountAmount ?: 0L) > 0L) {
            addSummaryRow(
                container,
                "Promo",
                "-${formatPaymentAmount(estimate!!.discountAmount)}",
                valueColor = R.color.booking_accent
            )
        }
        addSummaryDivider(container)
        addSummaryRow(
            container,
            "Total Pembayaran",
            estimate?.let { formatPaymentAmount(it.estimatedTotal) } ?: "-",
            valueColor = if (estimate == null) R.color.text_secondary else R.color.booking_accent,
            emphasized = true,
            valueSize = 24f
        )

        val note = TextView(requireContext()).apply {
            text = "Total ini adalah estimasi. Jika ada tambahan suku cadang di bengkel, selisihnya dikonfirmasi terlebih dahulu."
            textSize = 14f
            setTextColor(requireContext().getColor(R.color.text_secondary))
            setPadding(0, dp(8), 0, 0)
        }
        container.addView(note)
        binding.estimateLoading.visibility = if (isEstimateLoading) View.VISIBLE else View.GONE
        binding.estimateErrorContainer.visibility =
            if (estimateError == null) View.GONE else View.VISIBLE
        binding.estimateErrorText.text = estimateError.orEmpty()
        renderBookingButton()
    }

    private fun formatPaymentAmount(amount: Long): String =
        BengkelConfig.formatRupiah(amount).replaceFirst("Rp ", "Rp")

    private fun addSummaryRow(
        container: LinearLayout,
        label: String,
        value: String,
        valueColor: Int = R.color.text_primary,
        isPlaceholder: Boolean = false,
        emphasized: Boolean = false,
        valueSize: Float = 15f
    ) {
        val row = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(6), 0, dp(6))
        }
        val labelView = TextView(requireContext()).apply {
            text = label
            textSize = 14f
            setTextColor(
                requireContext().getColor(
                    if (emphasized) R.color.text_primary else R.color.text_secondary
                )
            )
            if (emphasized) {
                setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL))
            }
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val valueView = TextView(requireContext()).apply {
            text = value
            textSize = valueSize
            gravity = Gravity.END
            setTextColor(
                requireContext().getColor(
                    if (isPlaceholder) R.color.text_secondary else valueColor
                )
            )
            if (emphasized) {
                setTypeface(Typeface.create("sans-serif", Typeface.BOLD))
            } else {
                setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL))
            }
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.2f)
        }
        row.addView(labelView)
        row.addView(valueView)
        container.addView(
            row,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )
    }

    private fun addSummaryDivider(container: LinearLayout) {
        val divider = View(requireContext()).apply {
            setBackgroundColor(requireContext().getColor(R.color.booking_summary_divider))
        }
        val params = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            dp(1)
        ).apply {
            topMargin = dp(4)
            bottomMargin = dp(4)
        }
        container.addView(divider, params)
    }

    private fun confirmBooking() {
        if (selectedVehicle == null) {
            Toast.makeText(requireContext(), "Silakan pilih kendaraan", Toast.LENGTH_SHORT).show()
            return
        }
        if (selectedService.isBlank()) {
            Toast.makeText(requireContext(), "Silakan pilih jenis servis", Toast.LENGTH_SHORT).show()
            return
        }

        val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(selectedDate.time)
        val time = String.format(Locale.US, "%02d:%02d", selectedTime.first, selectedTime.second)
        val vehicle = selectedVehicle ?: return
        val serviceType = selectedService
        val service = serviceOptions.firstOrNull { it.name == serviceType }
        if (service == null) {
            Toast.makeText(requireContext(), "Jenis servis belum tersedia. Coba muat ulang.", Toast.LENGTH_LONG).show()
            return
        }
        if (isOnlinePaymentSelected && priceEstimate == null) {
            Toast.makeText(requireContext(), "Estimasi pembayaran belum tersedia. Coba muat ulang.", Toast.LENGTH_LONG).show()
            return
        }
        if (isOnlinePaymentSelected && selectedChannel !in activePaymentChannels) {
            Toast.makeText(requireContext(), "Pilih saluran pembayaran yang tersedia.", Toast.LENGTH_LONG).show()
            return
        }
        isBookingSubmitting = true
        renderBookingButton()
        val notes = binding.notesEditText.text?.toString().orEmpty()
        val promo = selectedPromo
        viewLifecycleOwner.lifecycleScope.launch {
            val result = ApiRepository.createBooking(vehicle, service, date, time, notes, promo)
            if (_binding == null) return@launch
            isBookingSubmitting = false
            renderBookingButton()
            when (result) {
                is ApiResult.Error -> {
                    refreshAvailability()
                    val message = result.error.message
                    if (result.statusCode == 409 || message.contains("booking aktif", true)) {
                        refreshAvailability()
                    }
                    AlertDialog.Builder(requireContext())
                        .setTitle(if (result.statusCode == 409) "Booking tidak dapat dibuat" else "Periksa data booking")
                        .setMessage(message)
                        .setPositiveButton("OK", null)
                        .show()
                }
                is ApiResult.NetworkError -> {
                    AlertDialog.Builder(requireContext())
                        .setTitle("Koneksi bermasalah")
                        .setMessage(result.message)
                        .setPositiveButton("Coba Lagi") { _, _ -> confirmBooking() }
                        .setNegativeButton("Batal", null)
                        .show()
                }
                is ApiResult.Success -> {
                    ApiRepository.refreshActiveBookings()
                    if (isOnlinePaymentSelected) {
                        val booking = result.value
                        val bundle = Bundle().apply {
                            putString("booking_id", booking.id.toString())
                            putString("booking_code", booking.bookingCode)
                            putString("vehicle", vehicle.displayLabel)
                            putString("service", serviceType)
                            putString(
                                "schedule",
                                listOfNotNull(booking.scheduledDate ?: date, booking.scheduledTime ?: time)
                                    .joinToString(", ")
                            )
                            putLong("amount", booking.estimatedTotal)
                            putLong("discount", booking.discountAmount)
                            putString("promo", booking.promoCode.orEmpty())
                            putLong("normal_amount", booking.normalPrice)
                            putString("preferred_channel", selectedChannel.name)
                            putBoolean("start_new", true)
                        }
                        resetBookingForm()
                        findNavController().navigate(R.id.paymentFragment, bundle)
                        return@launch
                    }
                    resetBookingForm()
                    val dialog = AlertDialog.Builder(requireContext())
                        .setTitle("Booking berhasil")
                        .setMessage(
                            "Kode booking ${result.value.bookingCode}\nBooking $serviceType untuk " +
                                "${vehicle.displayLabel} berhasil disimpan ke Riwayat Servis."
                        )
                        .setPositiveButton("Lihat Riwayat") { _, _ ->
                            findNavController().navigate(R.id.navigation_history)
                        }
                        .setNegativeButton("Selesai", null)
                        .create()
                    dialog.setOnShowListener {
                        dialog.getButton(AlertDialog.BUTTON_POSITIVE).minHeight =
                            maxOf(dialog.getButton(AlertDialog.BUTTON_POSITIVE).minHeight, dp(48))
                        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).minHeight =
                            maxOf(dialog.getButton(AlertDialog.BUTTON_NEGATIVE).minHeight, dp(48))
                    }
                    dialog.show()
                }
            }
        }
    }

    private fun resetBookingForm() {
        isOnlinePaymentSelected = !SHOW_PAY_AT_SHOP
        selectedChannel = activePaymentChannels.firstOrNull() ?: PaymentChannel.QRIS
        paymentAccordionExpanded = true
        renderPaymentMethodSelection()
        selectedPromo = null
        promoTitle = ""
        selectedService = ""
        selectedDate = Calendar.getInstance()
        selectedTime = 8 to 0
        priceEstimate = null
        binding.notesEditText.setText("")
        loadData()
        displayInitialSelections()
        updateSummary(requestEstimate = true)
    }

    override fun onResume() {
        super.onResume()
        if (_binding != null) {
            refreshData()
        }
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    override fun onDestroyView() {
        estimateJob?.cancel()
        estimateJob = null
        isBookingSubmitting = false
        dataLoading = false
        servicesLoading = false
        promosLoading = false
        super.onDestroyView()
        _binding = null
    }

    private companion object {
        const val KEY_ONLINE_PAYMENT_SELECTED = "online_payment_selected"
        const val KEY_SELECTED_CHANNEL = "selected_payment_channel"
        const val KEY_PAYMENT_ACCORDION_EXPANDED = "payment_accordion_expanded"
    }
}
