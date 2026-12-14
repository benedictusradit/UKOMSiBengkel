package com.example.sibengkel2.ui.history

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.sibengkel2.R
import com.example.sibengkel2.data.BookingStatus
import com.example.sibengkel2.data.ApiRepository
import com.example.sibengkel2.data.ApiResult
import com.example.sibengkel2.data.BengkelConfig
import com.example.sibengkel2.data.RiwayatServis
import com.example.sibengkel2.databinding.FragmentHistoryBinding
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class HistoryFragment : Fragment() {
    private var _binding: FragmentHistoryBinding? = null
    private val binding get() = _binding!!
    private lateinit var historyAdapter: HistoryDetailAdapter
    private var riwayatList: List<RiwayatServis> = emptyList()
    private var activeFilter = HistoryFilter.ALL
    private var currentPage = 1
    private var lastPage = 1
    private var isLoading = false
    private var historyLoadJob: Job? = null
    private var historyError: String? = null

    private enum class HistoryFilter { ALL, COMPLETED, ONGOING }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentHistoryBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.screenHeader.screenSectionLabel.text = "Riwayat"
        setupRecyclerView()
        binding.historySwipeRefresh.setOnRefreshListener { loadHistory(refresh = true) }
        binding.historyScrollView.setOnScrollChangeListener { _, _, scrollY, _, _ ->
            val content = binding.historyScrollView.getChildAt(0)
            if (!isLoading && currentPage < lastPage &&
                scrollY + binding.historyScrollView.height >= content.height - dp(120)
            ) {
                loadHistory(refresh = false)
            }
        }
        binding.filterAllButton.setOnClickListener { setFilter(HistoryFilter.ALL) }
        binding.filterCompletedButton.setOnClickListener { setFilter(HistoryFilter.COMPLETED) }
        binding.filterOngoingButton.setOnClickListener { setFilter(HistoryFilter.ONGOING) }
        binding.historyEmptyBookingButton.setOnClickListener {
            if (historyError != null) loadHistory(refresh = true)
            else findNavController().navigate(R.id.navigation_booking)
        }
        setFilter(HistoryFilter.ALL)
    }

    private fun refreshHistory() {
        val stats = ApiRepository.getStats()
        binding.historyTotalCount.text = stats.total.toString()
        binding.historyCompletedCount.text = stats.completed.toString()
        val visibleItems = filteredItems()
        binding.historyRecyclerView.visibility = if (visibleItems.isEmpty()) View.GONE else View.VISIBLE
        binding.emptyStateText.visibility = if (visibleItems.isEmpty()) View.VISIBLE else View.GONE
        val (title, description, showBookingButton) = when (activeFilter) {
            HistoryFilter.ALL -> Triple(
                "Belum ada riwayat servis",
                "Booking servis pertama Anda!",
                true
            )
            HistoryFilter.COMPLETED -> Triple(
                "Belum ada servis yang selesai",
                "Servis yang sudah selesai akan tampil di sini.",
                false
            )
            HistoryFilter.ONGOING -> Triple(
                "Tidak ada servis yang sedang berjalan",
                "Servis yang sedang dikerjakan akan tampil di sini.",
                false
            )
        }
        val error = historyError
        binding.historyEmptyTitle.text = error?.let { "Tidak dapat memuat riwayat" } ?: title
        binding.historyEmptyDescription.text = error ?: description
        binding.historyEmptyBookingButton.text = if (error == null) "Booking Sekarang" else "Coba Lagi"
        binding.historyEmptyButtonRow.visibility = if (showBookingButton || error != null) View.VISIBLE else View.GONE
        if (::historyAdapter.isInitialized) historyAdapter.updateData(visibleItems)
    }

    private fun setupRecyclerView() {
        historyAdapter = HistoryDetailAdapter(
            filteredItems(),
            onItemClick = ::loadDetail,
            onRateClick = ::showRatingDialog
        )
        binding.historyRecyclerView.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = historyAdapter
        }
    }

    private fun loadHistory(refresh: Boolean) {
            if (_binding == null) return
            if (isLoading) {
                if (!refresh) return
                historyLoadJob?.cancel()
                isLoading = false
            }
            if (refresh) {
                currentPage = 1
                lastPage = 1
                historyError = null
                riwayatList = emptyList()
            }
            val page = if (refresh) 1 else currentPage + 1
            val status = when (activeFilter) {
                HistoryFilter.ALL -> "semua"
                HistoryFilter.COMPLETED -> "selesai"
                HistoryFilter.ONGOING -> "semua"
            }
            isLoading = true
            binding.historySwipeRefresh.isRefreshing = refresh
            historyLoadJob = viewLifecycleOwner.lifecycleScope.launch {
                val result = ApiRepository.fetchBookingPage(status, page, 10, force = true)
                if (_binding == null) return@launch
                isLoading = false
                binding.historySwipeRefresh.isRefreshing = false
                when (result) {
                    is ApiResult.Success -> {
                        currentPage = result.value.currentPage
                        lastPage = result.value.lastPage
                        riwayatList = if (refresh) result.value.items else riwayatList + result.value.items
                        historyError = null
                        if (refresh) {
                            when (val stats = ApiRepository.fetchStats()) {
                                is ApiResult.Success -> Unit
                                is ApiResult.Error -> Toast.makeText(requireContext(), stats.error.message, Toast.LENGTH_LONG).show()
                                is ApiResult.NetworkError -> Toast.makeText(requireContext(), stats.message, Toast.LENGTH_LONG).show()
                            }
                        }
                        refreshHistory()
                    }
                    is ApiResult.Error -> {
                        historyError = result.error.message
                        refreshHistory()
                    }
                    is ApiResult.NetworkError -> {
                        historyError = result.message
                        refreshHistory()
                    }
                }
            }
        }

    private fun loadDetail(booking: RiwayatServis) {
            viewLifecycleOwner.lifecycleScope.launch {
                when (val result = ApiRepository.fetchBookingDetail(booking.id)) {
                    is ApiResult.Success -> {
                        val dto = result.value
                        val row = booking.copy(
                            rating = dto.review?.rating,
                            totalBiaya = dto.finalTotal ?: dto.estimatedTotal,
                            status = ApiRepository.mapBooking(dto).status,
                            date = ApiRepository.mapBooking(dto).date,
                            notes = dto.notes.orEmpty(),
                            paymentStatus = dto.payment?.status
                        )
                        if (_binding != null) showDetailDialog(row)
                    }
                    is ApiResult.Error -> if (_binding != null) Toast.makeText(requireContext(), result.error.message, Toast.LENGTH_LONG).show()
                    is ApiResult.NetworkError -> if (_binding != null) Toast.makeText(requireContext(), result.message, Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun showDetailDialog(riwayat: RiwayatServis) {
        val statusText = when (riwayat.status) {
            BookingStatus.PENDING -> "Menunggu Konfirmasi"
            BookingStatus.CONFIRMED -> "Dikonfirmasi"
            BookingStatus.IN_PROGRESS -> "Sedang Servis"
            BookingStatus.COMPLETED -> "Selesai"
            BookingStatus.CANCELLED -> "Dibatalkan"
            BookingStatus.UNKNOWN -> "Status tidak diketahui"
        }
        val detailLines = buildList {
            add("Kendaraan: ${riwayat.vehicleName}")
            add("Servis: ${riwayat.serviceType}")
            add("Tanggal: ${riwayat.date}")
            add(
                "Total Biaya: " +
                    (riwayat.totalBiaya?.let(BengkelConfig::formatRupiah) ?: "Estimasi belum tersedia")
            )
            if (riwayat.status != BookingStatus.CANCELLED && riwayat.status != BookingStatus.UNKNOWN) {
                add("Pembayaran: ${riwayat.paymentLabel}")
            }
            riwayat.notes.takeIf { it.isNotBlank() }?.let { add("Catatan: $it") }
            riwayat.promoTitle?.let { add("Promo: $it") }
            add("")
            add("Status: $statusText")
        }
        val message = detailLines.joinToString("\n")

        val builder = AlertDialog.Builder(requireContext())
            .setTitle("Detail Servis")
            .setMessage(message)
        if (riwayat.status == BookingStatus.PENDING) {
            builder
                .setPositiveButton("Batalkan Booking") { _, _ ->
                    showCancelBookingConfirmation(riwayat)
                }
                .setNegativeButton("Tutup", null)
        } else {
            builder.setPositiveButton("OK", null)
        }
        if (riwayat.status == BookingStatus.COMPLETED && riwayat.rating == null) {
            builder.setNeutralButton("Beri Rating") { _, _ -> showRatingDialog(riwayat) }
        }
        val dialog = builder.create()
        dialog.setOnShowListener {
            listOf(
                AlertDialog.BUTTON_POSITIVE,
                AlertDialog.BUTTON_NEGATIVE,
                AlertDialog.BUTTON_NEUTRAL
            ).forEach { buttonType ->
                dialog.getButton(buttonType)?.let { button ->
                    button.minHeight = maxOf(
                        button.minHeight,
                        (48 * resources.displayMetrics.density).toInt()
                    )
                }
            }
        }
        dialog.show()
    }

    private fun showCancelBookingConfirmation(booking: RiwayatServis) {
        val dialog = AlertDialog.Builder(requireContext())
            .setTitle("Batalkan booking?")
            .setMessage("Booking ini akan dibatalkan dan kendaraan dapat dibooking kembali.")
            .setPositiveButton("Ya, Batalkan") { _, _ ->
                viewLifecycleOwner.lifecycleScope.launch {
                    when (val result = ApiRepository.cancelBooking(booking.id)) {
                        is ApiResult.Success -> {
                            Toast.makeText(requireContext(), "Booking berhasil dibatalkan", Toast.LENGTH_SHORT).show()
                            loadHistory(refresh = true)
                        }
                        is ApiResult.Error -> Toast.makeText(requireContext(), result.error.message, Toast.LENGTH_LONG).show()
                        is ApiResult.NetworkError -> Toast.makeText(requireContext(), result.message, Toast.LENGTH_LONG).show()
                    }
                }
            }
            .setNegativeButton("Kembali", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).minHeight =
                maxOf(dialog.getButton(AlertDialog.BUTTON_POSITIVE).minHeight, dp(48))
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).minHeight =
                maxOf(dialog.getButton(AlertDialog.BUTTON_NEGATIVE).minHeight, dp(48))
        }
        dialog.show()
    }

    private fun showRatingDialog(riwayat: RiwayatServis) {
        val ratings = arrayOf("1 bintang", "2 bintang", "3 bintang", "4 bintang", "5 bintang")
        AlertDialog.Builder(requireContext())
            .setTitle("Beri Rating untuk ${ApiRepository.workshopName()}")
            .setItems(ratings) { _, which ->
                viewLifecycleOwner.lifecycleScope.launch {
                    when (val result = ApiRepository.reviewBooking(riwayat.id, which + 1)) {
                        is ApiResult.Success -> {
                            Toast.makeText(requireContext(), "Terima kasih, rating Anda tersimpan", Toast.LENGTH_SHORT).show()
                            loadHistory(refresh = true)
                        }
                        is ApiResult.Error -> Toast.makeText(requireContext(), result.error.message, Toast.LENGTH_LONG).show()
                        is ApiResult.NetworkError -> Toast.makeText(requireContext(), result.message, Toast.LENGTH_LONG).show()
                    }
                }
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun filteredItems(): List<RiwayatServis> = when (activeFilter) {
        HistoryFilter.ALL -> riwayatList
        HistoryFilter.COMPLETED -> riwayatList.filter { it.status == BookingStatus.COMPLETED }
        HistoryFilter.ONGOING -> riwayatList.filter {
            it.status == BookingStatus.PENDING ||
                it.status == BookingStatus.CONFIRMED ||
                it.status == BookingStatus.IN_PROGRESS
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun setFilter(filter: HistoryFilter) {
        if (filter != activeFilter) {
            historyLoadJob?.cancel()
            isLoading = false
            binding.historySwipeRefresh.isRefreshing = false
        }
        activeFilter = filter
        val activeButton = when (filter) {
            HistoryFilter.ALL -> binding.filterAllButton
            HistoryFilter.COMPLETED -> binding.filterCompletedButton
            HistoryFilter.ONGOING -> binding.filterOngoingButton
        }
        listOf(binding.filterAllButton, binding.filterCompletedButton, binding.filterOngoingButton)
            .forEach { button ->
                button.backgroundTintList = android.content.res.ColorStateList.valueOf(
                    if (button == activeButton) requireContext().getColor(R.color.primary_600)
                    else android.graphics.Color.TRANSPARENT
                )
                button.setTextColor(
                    if (button == activeButton) requireContext().getColor(R.color.secondary_dark)
                    else requireContext().getColor(R.color.on_surface)
                )
            }
        loadHistory(refresh = true)
    }

    override fun onResume() {
        super.onResume()
        if (_binding != null) loadHistory(refresh = true)
    }

    override fun onDestroyView() {
        historyLoadJob?.cancel()
        super.onDestroyView()
        _binding = null
    }
}
