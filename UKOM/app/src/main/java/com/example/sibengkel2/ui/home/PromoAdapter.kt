package com.example.sibengkel2.ui.home

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.example.sibengkel2.R
import com.example.sibengkel2.data.Promo
import com.example.sibengkel2.databinding.ItemPromoBinding
import com.example.sibengkel2.ui.common.ServiceIcons
import java.text.SimpleDateFormat
import java.util.Locale

class PromoAdapter(
    private var promos: List<Promo>,
    private val onClick: (Promo) -> Unit
) : RecyclerView.Adapter<PromoAdapter.PromoViewHolder>() {

    inner class PromoViewHolder(val binding: ItemPromoBinding) : 
        RecyclerView.ViewHolder(binding.root) {

        init {
            binding.root.setOnClickListener {
                val position = bindingAdapterPosition
                if (position != RecyclerView.NO_POSITION) {
                    binding.root.performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK)
                    onClick(promos[position])
                }
            }
        }
        
        fun bind(promo: Promo) {
            binding.promoTitle.text = promo.title
            binding.promoDesc.text = promo.description
            binding.promoDiscount.text = "HEMAT ${promo.discount}"
            binding.promoServiceIcon.setImageResource(
                if (promo.serviceType.isBlank()) R.drawable.logo_roda else ServiceIcons.forName(promo.serviceType)
            )

            val category = when {
                promo.vehicleCategory.equals("mobil", true) -> "Mobil"
                promo.vehicleCategory.equals("motor", true) -> "Motor"
                else -> ""
            }
            binding.promoCategory.text = category
            binding.promoCategory.visibility = if (category.isBlank()) View.GONE else View.VISIBLE

            val validUntil = formatPromoDate(promo.validUntil)
            binding.promoValidUntil.text = if (validUntil.isBlank()) "" else "s.d. $validUntil"
            binding.promoValidUntil.visibility = if (validUntil.isBlank()) View.GONE else View.VISIBLE
        }

        private fun formatPromoDate(raw: String): String {
            if (raw.isBlank()) return ""
            return try {
                val input = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT)
                val output = SimpleDateFormat("d MMM yyyy", Locale("id", "ID"))
                input.parse(raw)?.let(output::format) ?: raw
            } catch (_: Exception) {
                raw
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PromoViewHolder {
        val binding = ItemPromoBinding.inflate(
            LayoutInflater.from(parent.context), 
            parent, 
            false
        )
        return PromoViewHolder(binding)
    }

    override fun onBindViewHolder(holder: PromoViewHolder, position: Int) {
        holder.bind(promos[position])
    }

    override fun getItemCount() = promos.size

    // Method to update data dynamically
    fun updateData(newPromos: List<Promo>) {
        this.promos = newPromos
        notifyDataSetChanged()
    }
}
