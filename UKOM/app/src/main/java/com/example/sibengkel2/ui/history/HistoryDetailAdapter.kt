package com.example.sibengkel2.ui.history

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.example.sibengkel2.R
import com.example.sibengkel2.data.BookingStatus
import com.example.sibengkel2.data.RiwayatServis
import com.example.sibengkel2.databinding.ItemHistoryBinding
import com.example.sibengkel2.ui.common.VehicleIcons

class HistoryDetailAdapter(
    private var items: List<RiwayatServis>,
    private val onItemClick: (RiwayatServis) -> Unit,
    private val onRateClick: (RiwayatServis) -> Unit
) : RecyclerView.Adapter<HistoryDetailAdapter.HistoryViewHolder>() {

    inner class HistoryViewHolder(val binding: ItemHistoryBinding) : 
        RecyclerView.ViewHolder(binding.root) {

        init {
            binding.root.setOnClickListener {
                val position = bindingAdapterPosition
                if (position != RecyclerView.NO_POSITION) {
                    onItemClick(items[position])
                }
            }
            
            binding.rateButton.setOnClickListener {
                it.performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK)
                val position = bindingAdapterPosition
                if (position != RecyclerView.NO_POSITION) {
                    onRateClick(items[position])
                }
            }
        }

        fun bind(riwayat: RiwayatServis) {
            binding.historyTitle.text = riwayat.serviceType
            binding.historyDate.text = riwayat.date
            binding.historyVehicle.text = riwayat.vehicleName
            binding.historyVehicleIcon.setImageResource(
                VehicleIcons.forTypeSmall(riwayat.vehicleCategory.label)
            )
            binding.historyCostLabel.text =
                if (riwayat.status == BookingStatus.IN_PROGRESS) "Estimasi" else "Total Biaya"
            binding.historyCost.text = riwayat.totalBiaya?.let {
                com.example.sibengkel2.data.BengkelConfig.formatRupiah(it)
            } ?: "Estimasi belum tersedia"

            val paymentVisible =
                riwayat.status != BookingStatus.CANCELLED && riwayat.status != BookingStatus.UNKNOWN
            binding.historyPaymentMethod.visibility = if (paymentVisible) View.VISIBLE else View.GONE
            binding.historyPaymentMethod.text = "Pembayaran: ${riwayat.paymentLabel}"

            // Status
            val (statusText, statusTextColor, statusBackgroundColor) = when (riwayat.status) {
                BookingStatus.PENDING -> Triple(
                    "Menunggu Konfirmasi",
                    R.color.status_pending_text,
                    R.color.status_pending_background
                )
                BookingStatus.CONFIRMED -> Triple(
                    "Dikonfirmasi",
                    R.color.status_confirmed_text,
                    R.color.status_confirmed_background
                )
                BookingStatus.IN_PROGRESS -> Triple(
                    "Sedang Servis",
                    R.color.status_in_progress_text,
                    R.color.status_in_progress_background
                )
                BookingStatus.COMPLETED -> Triple(
                    "Selesai",
                    R.color.status_completed_text,
                    R.color.status_completed_background
                )
                BookingStatus.CANCELLED -> Triple(
                    "Dibatalkan",
                    R.color.status_cancelled_text,
                    R.color.status_cancelled_background
                )
                BookingStatus.UNKNOWN -> Triple(
                    "Status tidak diketahui",
                    R.color.text_secondary,
                    R.color.surface_variant
                )
            }
            
            binding.historyStatus.text = statusText
            binding.historyStatus.setTextColor(
                ContextCompat.getColor(binding.root.context, statusTextColor)
            )
            binding.historyStatus.backgroundTintList = android.content.res.ColorStateList.valueOf(
                ContextCompat.getColor(binding.root.context, statusBackgroundColor)
            )

            // Show rating button only for completed and not yet rated
            binding.rateButton.visibility = if (riwayat.status == BookingStatus.COMPLETED && riwayat.rating == null) {
                View.VISIBLE
            } else {
                View.GONE
            }

            // Show rating if available
            if (riwayat.rating != null) {
                binding.historyRating.text = "★".repeat(riwayat.rating)
                binding.historyRating.setTextColor(
                    ContextCompat.getColor(binding.root.context, R.color.accent_yellow)
                )
                binding.historyRating.visibility = View.VISIBLE
            } else {
                binding.historyRating.visibility = View.GONE
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): HistoryViewHolder {
        val binding = ItemHistoryBinding.inflate(
            LayoutInflater.from(parent.context), 
            parent, 
            false
        )
        return HistoryViewHolder(binding)
    }

    override fun onBindViewHolder(holder: HistoryViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount() = items.size

    fun updateData(newItems: List<RiwayatServis>) {
        this.items = newItems
        notifyDataSetChanged()
    }
}
