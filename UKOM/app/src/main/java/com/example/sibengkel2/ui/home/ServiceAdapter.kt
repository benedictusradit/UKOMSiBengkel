package com.example.sibengkel2.ui.home

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.example.sibengkel2.data.BengkelConfig
import com.example.sibengkel2.data.LayananBengkel
import com.example.sibengkel2.databinding.ItemServiceBinding
import com.example.sibengkel2.ui.common.ServiceIcons

class ServiceAdapter(
    private var services: List<LayananBengkel>,
    private val onClick: (LayananBengkel) -> Unit
) : RecyclerView.Adapter<ServiceAdapter.ServiceViewHolder>() {

    inner class ServiceViewHolder(
        private val binding: ItemServiceBinding
    ) : RecyclerView.ViewHolder(binding.root) {
        init {
            binding.root.setOnClickListener {
                val position = bindingAdapterPosition
                if (position != RecyclerView.NO_POSITION) onClick(services[position])
            }
        }

        fun bind(service: LayananBengkel) {
            binding.serviceName.text = service.name
            binding.serviceIcon.setImageResource(ServiceIcons.forName(service.name))
            val startingPrice = service.estimatedPrices.values.minOrNull()
            binding.servicePrice.text = startingPrice?.let {
                "Mulai ${BengkelConfig.formatRupiah(it)}"
            } ?: "Estimasi belum tersedia"
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ServiceViewHolder {
        return ServiceViewHolder(
            ItemServiceBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        )
    }

    override fun onBindViewHolder(holder: ServiceViewHolder, position: Int) {
        holder.bind(services[position])
    }

    override fun getItemCount(): Int = services.size

    fun updateData(newServices: List<LayananBengkel>) {
        services = newServices
        notifyDataSetChanged()
    }
}
