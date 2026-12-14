package com.example.sibengkel2.ui.profile

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.example.sibengkel2.data.Kendaraan
import com.example.sibengkel2.databinding.ItemVehicleBinding
import com.example.sibengkel2.ui.common.VehicleIcons

class VehicleAdapter(
    private var vehicles: List<Kendaraan>,
    private val onEditClick: (Kendaraan) -> Unit,
    private val onDeleteClick: (Kendaraan) -> Unit
) : RecyclerView.Adapter<VehicleAdapter.VehicleViewHolder>() {

    inner class VehicleViewHolder(val binding: ItemVehicleBinding) : 
        RecyclerView.ViewHolder(binding.root) {

        init {
            binding.editButton.setOnClickListener {
                it.performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK)
                val position = bindingAdapterPosition
                if (position != RecyclerView.NO_POSITION) {
                    onEditClick(vehicles[position])
                }
            }
            
            binding.deleteButton.setOnClickListener {
                it.performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK)
                val position = bindingAdapterPosition
                if (position != RecyclerView.NO_POSITION) {
                    onDeleteClick(vehicles[position])
                }
            }
        }

        fun bind(vehicle: Kendaraan) {
            binding.vehicleName.text = "${vehicle.brand} ${vehicle.model}"
            binding.vehicleCategory.text = vehicle.category.label
            binding.vehicleCategoryIcon.setImageResource(
                VehicleIcons.forTypeSmall(vehicle.category.label)
            )
            binding.vehicleDetail.text = "Tahun pembuatan: ${vehicle.year}"
            binding.vehiclePlate.text = vehicle.licensePlate.uppercase()
            
            // Show default badge
            binding.defaultBadge.visibility = if (vehicle.isDefault) View.VISIBLE else View.GONE
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VehicleViewHolder {
        val binding = ItemVehicleBinding.inflate(
            LayoutInflater.from(parent.context), 
            parent, 
            false
        )
        return VehicleViewHolder(binding)
    }

    override fun onBindViewHolder(holder: VehicleViewHolder, position: Int) {
        holder.bind(vehicles[position])
    }

    override fun getItemCount() = vehicles.size

    fun updateData(newVehicles: List<Kendaraan>) {
        this.vehicles = newVehicles
        notifyDataSetChanged()
    }
}
