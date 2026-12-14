package com.example.sibengkel2.ui.home

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.GridLayoutManager
import com.example.sibengkel2.R
import com.example.sibengkel2.data.Promo
import com.example.sibengkel2.data.ApiRepository
import com.example.sibengkel2.data.ApiResult
import com.example.sibengkel2.databinding.FragmentHomeBinding
import kotlinx.coroutines.launch
import com.example.sibengkel2.ui.common.VehicleIcons

class HomeFragment : Fragment() {
    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!
    private lateinit var promoAdapter: PromoAdapter
    private lateinit var serviceAdapter: ServiceAdapter
    private var homeDataLoading = false
    private var firstLoadDone = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentHomeBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.screenHeader.screenSectionLabel.text = "Home"
        updateGreeting()
        binding.bengkelNameText.text = ApiRepository.workshopName()
        updateActiveVehicle()
        binding.homeVehicleCard.setOnClickListener {
            findNavController().navigate(R.id.navigation_profile)
        }
        binding.homeBookingButton.setOnClickListener {
            openBooking("")
        }
        setupPromos()
        setupServices()
        binding.promoRetryButton.setOnClickListener { loadHomeData(force = true) }
        binding.serviceRetryButton.setOnClickListener { loadHomeData(force = true) }
        binding.homeRefresh.setOnRefreshListener {
            loadHomeData(force = true, silent = true)
        }
    }


    private fun setupPromos() {
        promoAdapter = PromoAdapter(emptyList()) { promo ->
            openBooking(promo.serviceType, promo.title, promo.id)
        }
        binding.promoRecyclerView.layoutManager = LinearLayoutManager(
            requireContext(),
            LinearLayoutManager.HORIZONTAL,
            false
        )
        binding.promoRecyclerView.adapter = promoAdapter
    }

    private fun setupServices() {
        binding.serviceRecyclerView.apply {
            layoutManager = GridLayoutManager(requireContext(), 2)
            serviceAdapter = ServiceAdapter(emptyList()) { service ->
                openBooking(service.name)
            }
            adapter = serviceAdapter
        }
    }

    private fun loadHomeData(force: Boolean = false, silent: Boolean = false) {
        if (homeDataLoading || _binding == null) {
            if (_binding != null) binding.homeRefresh.isRefreshing = false
            return
        }
        homeDataLoading = true
        if (!silent) {
            binding.promoProgress.visibility = View.VISIBLE
            binding.serviceProgress.visibility = View.VISIBLE
        }
        binding.promoRetryButton.visibility = View.GONE
        binding.serviceRetryButton.visibility = View.GONE
        viewLifecycleOwner.lifecycleScope.launch {
            val services = ApiRepository.fetchServices(force = force)
            val promos = ApiRepository.fetchPromos(force = force)
            ApiRepository.fetchWorkshop()
            ApiRepository.fetchVehicles()
            if (_binding == null) {
                homeDataLoading = false
                return@launch
            }
            homeDataLoading = false
            firstLoadDone = true
            binding.homeRefresh.isRefreshing = false
            binding.bengkelNameText.text = ApiRepository.workshopName()
            updateActiveVehicle()
            binding.promoProgress.visibility = View.GONE
            binding.serviceProgress.visibility = View.GONE
            when (services) {
                is ApiResult.Success -> {
                    val rows = ApiRepository.mapServices(services.value)
                    serviceAdapter.updateData(rows)
                    binding.serviceRecyclerView.visibility = if (rows.isEmpty()) View.GONE else View.VISIBLE
                    binding.serviceEmptyText.visibility = if (rows.isEmpty()) View.VISIBLE else View.GONE
                }
                is ApiResult.Error -> showServiceError(services.error.message)
                is ApiResult.NetworkError -> showServiceError(services.message)
            }
            when (promos) {
                is ApiResult.Success -> {
                    val featured = promos.value.map(ApiRepository::mapPromo)
                    promoAdapter.updateData(featured)
                    binding.promoRecyclerView.visibility = if (featured.isEmpty()) View.GONE else View.VISIBLE
                    binding.promoEmptyText.visibility = if (featured.isEmpty()) View.VISIBLE else View.GONE
                }
                is ApiResult.Error -> showPromoError(promos.error.message)
                is ApiResult.NetworkError -> showPromoError(promos.message)
            }
        }
    }

    private fun showServiceError(message: String) {
        binding.serviceRecyclerView.visibility = View.GONE
        binding.serviceEmptyText.visibility = View.VISIBLE
        binding.serviceEmptyText.text = message
        binding.serviceRetryButton.visibility = View.VISIBLE
    }

    private fun showPromoError(message: String) {
        binding.promoRecyclerView.visibility = View.GONE
        binding.promoEmptyText.visibility = View.VISIBLE
        binding.promoEmptyText.text = message
        binding.promoRetryButton.visibility = View.VISIBLE
    }

    private fun openBooking(
        serviceType: String,
        promoTitle: String = "",
        promoId: String = ""
    ) {
        findNavController().navigate(
            R.id.navigation_booking,
            Bundle().apply {
                putString("service_type", serviceType)
                putString("promo_title", promoTitle)
                putString("promo_id", promoId)
            }
        )
    }

    private fun updateGreeting() {
        val name = ApiRepository.getCurrentUser()?.name?.takeIf { it.isNotBlank() } ?: "Pengguna"
        binding.greetingTextView.text = "Halo, $name"
    }

    private fun updateActiveVehicle() {
        val vehicle = ApiRepository.getVehicles().firstOrNull { it.isDefault }
            ?: ApiRepository.getVehicles().firstOrNull()
        if (vehicle == null) {
            binding.activeVehicleName.text = "Belum ada kendaraan"
            binding.activeVehicleDetail.text = "Tambahkan kendaraan di Profil"
            binding.activeVehicleIconContainer.visibility = View.GONE
            return
        }
        binding.activeVehicleName.text = "${vehicle.brand} ${vehicle.model}"
        binding.activeVehicleDetail.text =
            "${vehicle.licensePlate}  •  ${vehicle.category.label}"
        binding.activeVehicleIconContainer.visibility = View.VISIBLE
        binding.activeVehicleIcon.setImageResource(VehicleIcons.forType(vehicle.category.label))
    }

    override fun onResume() {
        super.onResume()
        if (_binding != null) {
            updateGreeting()
            updateActiveVehicle()
            loadHomeData(force = true, silent = firstLoadDone)
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
