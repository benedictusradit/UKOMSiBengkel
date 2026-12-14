package com.example.sibengkel2.ui.profile

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.example.sibengkel2.R
import com.example.sibengkel2.data.KategoriKendaraan
import com.example.sibengkel2.data.Kendaraan
import com.example.sibengkel2.data.ApiRepository
import com.example.sibengkel2.data.ApiResult
import com.example.sibengkel2.databinding.FragmentProfileBinding

class ProfileFragment : Fragment() {
    private var _binding: FragmentProfileBinding? = null
    private val binding get() = _binding!!

    private lateinit var vehicleAdapter: VehicleAdapter
    private var vehicles: MutableList<Kendaraan> = mutableListOf()

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentProfileBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.screenHeader.screenSectionLabel.text = "Profil"
        loadData()
        setupRecyclerViews()
        setupClickListeners()
    }

    private fun loadData() {
        val user = ApiRepository.getCurrentUser()
        binding.profileName.text = user?.name?.takeIf { it.isNotBlank() } ?: "Pengguna"
        binding.profileEmail.text = user?.email?.takeIf { it.isNotBlank() } ?: "Email belum tersedia"
        binding.profilePhone.text = user?.phone?.takeIf { it.isNotBlank() } ?: "Nomor HP belum tersedia"
        binding.avatarInitials.text = user?.name
            ?.trim()
            ?.split(Regex("\\s+"))
            ?.filter { it.isNotBlank() }
            ?.take(2)
            ?.joinToString("") { it.first().uppercaseChar().toString() }
            ?.ifBlank { "?" } ?: "?"
        vehicles = ApiRepository.getVehicles().toMutableList()
        binding.profileServiceCount.text =
            ApiRepository.getStats().total.toString()
        binding.profileCompletedCount.text = ApiRepository.getStats().completed.toString()
        binding.profileVehicleCount.text = vehicles.size.toString()
        binding.vehiclesRecyclerView.visibility = if (vehicles.isEmpty()) View.GONE else View.VISIBLE
        binding.vehicleEmptyText.visibility = if (vehicles.isEmpty()) View.VISIBLE else View.GONE
        if (::vehicleAdapter.isInitialized) vehicleAdapter.updateData(vehicles)
    }

    private fun setupRecyclerViews() {
        // Vehicles RecyclerView
        vehicleAdapter = VehicleAdapter(
            vehicles,
            onEditClick = { vehicle -> showEditVehicleDialog(vehicle) },
            onDeleteClick = { vehicle -> showDeleteVehicleDialog(vehicle) }
        )
        binding.vehiclesRecyclerView.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = vehicleAdapter
        }

    }

    private fun setupClickListeners() {
        binding.editProfileButton.setOnClickListener {
            it.performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK)
            showEditProfileDialog()
        }

        binding.addVehicleButton.setOnClickListener {
            it.performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK)
            showAddVehicleDialog()
        }

        // Toggle vehicles section when clicking on the header
        binding.vehiclesSection.setOnClickListener {
            toggleVehiclesSection()
        }

        binding.logoutButton.setOnClickListener {
            it.performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK)
            showLogoutConfirmation()
        }
    }

    private fun showEditProfileDialog() {
        val user = ApiRepository.getCurrentUser()
        val name = EditText(requireContext()).apply { hint = "Nama lengkap"; setText(user?.name.orEmpty()) }
        val email = EditText(requireContext()).apply {
            hint = "Email"
            inputType = android.text.InputType.TYPE_CLASS_TEXT or
                android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
            setText(user?.email.orEmpty())
            isEnabled = false
        }
        val phone = EditText(requireContext()).apply {
            hint = "Nomor HP"
            inputType = android.text.InputType.TYPE_CLASS_PHONE
            setText(user?.phone.orEmpty())
        }
        val fields = dialogFields(name, email, phone)
        val dialog = AlertDialog.Builder(requireContext())
            .setTitle("Edit Profil")
            .setView(fields)
            .setPositiveButton("Simpan", null)
            .setNegativeButton("Batal", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val newName = name.text.toString().trim()
                val newPhone = phone.text.toString().trim()
                if (newName.isBlank() || newPhone.isBlank()) {
                    Toast.makeText(requireContext(), "Semua data wajib diisi", Toast.LENGTH_SHORT).show()
                } else {
                    val saveButton = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                    saveButton.isEnabled = false
                    saveButton.text = "Menyimpan..."
                    viewLifecycleOwner.lifecycleScope.launch {
                        when (val result = ApiRepository.updateProfile(newName, newPhone)) {
                            is ApiResult.Success -> {
                                if (_binding != null) {
                                    loadData()
                                    dialog.dismiss()
                                }
                            }
                            is ApiResult.Error -> if (_binding != null) {
                                Toast.makeText(requireContext(), result.error.message, Toast.LENGTH_LONG).show()
                            }
                            is ApiResult.NetworkError -> if (_binding != null) {
                                Toast.makeText(requireContext(), result.message, Toast.LENGTH_LONG).show()
                            }
                        }
                        if (_binding != null && dialog.isShowing) {
                            saveButton.isEnabled = true
                            saveButton.text = "Simpan"
                        }
                    }
                }
            }
        }
        dialog.show()
    }

    private fun showAddVehicleDialog() {
        showVehicleDialog(null)
    }

    private fun showVehicleDialog(vehicle: Kendaraan?) {
        val (brandField, brand) = vehicleInput("Merek (contoh: Honda)", vehicle?.brand.orEmpty())
        val (modelField, model) = vehicleInput("Nama kendaraan (contoh: Beat)", vehicle?.model.orEmpty())
        val (yearField, year) = vehicleInput(
            "Tahun",
            vehicle?.year.orEmpty(),
            android.text.InputType.TYPE_CLASS_NUMBER
        )
        val (plateField, plate) = vehicleInput("Plat nomor", vehicle?.licensePlate.orEmpty())
        val formError = TextView(requireContext()).apply {
            textSize = 14f
            setTextColor(requireContext().getColor(R.color.error))
            visibility = View.GONE
        }
        val activeBooking = vehicle?.let(ApiRepository::activeBookingFor)
        val plateLockHint = TextView(requireContext()).apply {
            text = "Plat tidak dapat diubah."
            textSize = 12f
            setTextColor(requireContext().getColor(R.color.text_secondary))
            visibility = if (vehicle == null) View.GONE else View.VISIBLE
        }
        if (vehicle != null) plate.isEnabled = false
        var selectedCategory = vehicle?.category ?: KategoriKendaraan.infer(
            brand.text.toString(),
            model.text.toString()
        )
        val categoryButton = android.widget.Button(requireContext()).apply {
            text = "Kategori kendaraan: ${selectedCategory.label}"
            textSize = 16f
            isAllCaps = false
            minHeight = (48 * resources.displayMetrics.density).toInt()
            setOnClickListener {
                val categories = KategoriKendaraan.entries
                val dialog = AlertDialog.Builder(requireContext())
                    .setTitle("Pilih kategori kendaraan")
                    .setSingleChoiceItems(
                        categories.map { it.label }.toTypedArray(),
                        categories.indexOf(selectedCategory)
                    ) { dialog, index ->
                        selectedCategory = categories[index]
                        text = "Kategori kendaraan: ${selectedCategory.label}"
                        dialog.dismiss()
                    }
                    .setNegativeButton("Batal", null)
                    .create()
                dialog.setOnShowListener {
                    dialog.getButton(AlertDialog.BUTTON_NEGATIVE).minHeight =
                        maxOf(dialog.getButton(AlertDialog.BUTTON_NEGATIVE).minHeight, dp(48))
                }
                dialog.show()
            }
        }
        val default = CheckBox(requireContext()).apply {
            text = "Jadikan kendaraan default"
            textSize = 16f
            minHeight = (48 * resources.displayMetrics.density).toInt()
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding((8 * resources.displayMetrics.density).toInt(), 0, 0, 0)
            isChecked = vehicle?.isDefault ?: vehicles.isEmpty()
        }
        val fields = dialogFields(
            formError,
            brandField,
            modelField,
            yearField,
            plateField,
            plateLockHint,
            categoryButton,
            default
        )
        val dialog = AlertDialog.Builder(requireContext())
            .setTitle(if (vehicle == null) "Tambah Kendaraan" else "Edit Kendaraan")
            .setView(fields)
            .setPositiveButton("Simpan", null)
            .setNegativeButton("Batal", null)
            .create()
        dialog.setOnShowListener {
            val saveButton = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            saveButton.minHeight = maxOf(saveButton.minHeight, dp(48))
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).minHeight =
                maxOf(dialog.getButton(AlertDialog.BUTTON_NEGATIVE).minHeight, dp(48))
            saveButton.setOnClickListener {
                val values = listOf(brand, model, year, plate).map { it.text.toString().trim() }
                formError.visibility = View.GONE
                listOf(brandField, modelField, yearField, plateField).forEach { it.error = null }
                val yearValue = values[2].toIntOrNull()
                when {
                    values[0].isBlank() -> brandField.error = "Merek wajib diisi"
                    values[1].isBlank() -> modelField.error = "Nama kendaraan wajib diisi"
                    yearValue == null || yearValue !in 1900..java.util.Calendar.getInstance().get(java.util.Calendar.YEAR) ->
                        yearField.error = "Tahun kendaraan tidak valid"
                    values[3].isBlank() -> plateField.error = "Plat nomor wajib diisi"
                    !com.example.sibengkel2.data.isValidLicensePlate(values[3]) ->
                        plateField.error = "Format plat nomor tidak valid"
                    vehicle == null && vehicles.any {
                        com.example.sibengkel2.data.normalizeLicensePlate(it.licensePlate) ==
                            com.example.sibengkel2.data.normalizeLicensePlate(values[3])
                    } -> plateField.error = "Plat nomor sudah terdaftar"
                    else -> {
                        saveButton.isEnabled = false
                        saveButton.text = "Menyimpan..."
                        viewLifecycleOwner.lifecycleScope.launch {
                            when (val result = ApiRepository.saveVehicle(
                                Kendaraan(
                                    id = vehicle?.id.orEmpty(),
                                    brand = values[0],
                                    model = values[1],
                                    year = values[2],
                                    licensePlate = values[3],
                                    isDefault = default.isChecked,
                                    category = selectedCategory
                                )
                            )) {
                                is ApiResult.Success -> {
                                    if (_binding != null) {
                                        loadData()
                                        Toast.makeText(requireContext(), "Kendaraan berhasil disimpan", Toast.LENGTH_SHORT).show()
                                        dialog.dismiss()
                                    }
                                }
                                is ApiResult.Error -> {
                                    plateField.error = result.error.errors["license_plate"]?.firstOrNull()
                                    brandField.error = result.error.errors["brand"]?.firstOrNull()
                                    modelField.error = result.error.errors["model"]?.firstOrNull()
                                    yearField.error = result.error.errors["year"]?.firstOrNull()
                                    if (result.statusCode == 409 || result.error.errors.isEmpty()) {
                                        formError.text = result.error.message
                                        formError.visibility = View.VISIBLE
                                    }
                                }
                                is ApiResult.NetworkError -> {
                                    formError.text = result.message
                                    formError.visibility = View.VISIBLE
                                }
                            }
                            if (_binding != null && dialog.isShowing) {
                                saveButton.isEnabled = true
                                saveButton.text = "Simpan"
                            }
                        }
                    }
                }
            }
        }
        dialog.show()
    }

    private fun vehicleInput(
        label: String,
        value: String,
        inputType: Int = android.text.InputType.TYPE_CLASS_TEXT
    ): Pair<TextInputLayout, EditText> {
        val editText = TextInputEditText(requireContext()).apply {
            setText(value)
            this.inputType = inputType
        }
        val layout = TextInputLayout(requireContext()).apply {
            hint = label
            addView(
                editText,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )
        }
        return layout to editText
    }

    private fun showEditVehicleDialog(vehicle: Kendaraan) {
        showVehicleDialog(vehicle)
    }

    private fun showDeleteVehicleDialog(vehicle: Kendaraan) {
        if (ApiRepository.activeBookingFor(vehicle) != null) {
            showActiveBookingDeleteDialog()
            return
        }
        val dialog = AlertDialog.Builder(requireContext())
            .setTitle("Hapus Kendaraan")
            .setMessage("Yakin ingin menghapus ${vehicle.brand} ${vehicle.model} (${vehicle.licensePlate})?")
            .setPositiveButton("Hapus") { _, _ ->
                viewLifecycleOwner.lifecycleScope.launch {
                    when (val result = ApiRepository.deleteVehicle(vehicle.id)) {
                        is ApiResult.Success -> {
                            loadData()
                            Toast.makeText(requireContext(), "Kendaraan dihapus", Toast.LENGTH_SHORT).show()
                        }
                        is ApiResult.Error -> {
                            if (result.statusCode == 409) showActiveBookingDeleteDialog()
                            else Toast.makeText(requireContext(), result.error.message, Toast.LENGTH_LONG).show()
                        }
                        is ApiResult.NetworkError -> {
                            Toast.makeText(requireContext(), result.message, Toast.LENGTH_LONG).show()
                        }
                    }
                }
            }
            .setNegativeButton("Batal", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).apply {
                minHeight = maxOf(minHeight, dp(48))
                setTextColor(requireContext().getColor(R.color.danger))
            }
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).minHeight =
                maxOf(dialog.getButton(AlertDialog.BUTTON_NEGATIVE).minHeight, dp(48))
        }
        dialog.show()
    }

    private fun showActiveBookingDeleteDialog() {
        val dialog = AlertDialog.Builder(requireContext())
            .setMessage("Kendaraan ini masih memiliki booking aktif. Hapus setelah servis selesai.")
            .setPositiveButton("Tutup", null)
            .show()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).minHeight =
            maxOf(dialog.getButton(AlertDialog.BUTTON_POSITIVE).minHeight, dp(48))
    }

    private fun toggleVehiclesSection() {
        if (binding.vehiclesRecyclerView.visibility == View.VISIBLE) {
            binding.vehiclesRecyclerView.visibility = View.GONE
            binding.vehiclesSectionLabel.text = "▼ Kendaraan Saya"
        } else {
            binding.vehiclesRecyclerView.visibility = View.VISIBLE
            binding.vehiclesSectionLabel.text = "▲ Kendaraan Saya"
        }
    }

    private fun showLogoutConfirmation() {
        AlertDialog.Builder(requireContext())
            .setTitle("Logout")
            .setMessage("Apakah Anda yakin ingin logout?")
            .setPositiveButton("Ya") { _, _ ->
                viewLifecycleOwner.lifecycleScope.launch {
                    val result = ApiRepository.logout()
                    if (result is ApiResult.Error) {
                        Toast.makeText(requireContext(), result.error.message, Toast.LENGTH_LONG).show()
                    } else if (result is ApiResult.NetworkError) {
                        Toast.makeText(requireContext(), result.message, Toast.LENGTH_LONG).show()
                    }
                    if (_binding != null) findNavController().navigate(R.id.action_profileFragment_to_loginFragment)
                }
            }
            .setNegativeButton("Tidak", null)
            .show()
            .getButton(AlertDialog.BUTTON_POSITIVE)
            .setTextColor(requireContext().getColor(R.color.danger))
    }

    private fun dialogFields(vararg views: View): LinearLayout {
        val density = resources.displayMetrics.density
        return LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((24 * density).toInt(), (8 * density).toInt(), (24 * density).toInt(), 0)
            views.forEach { field ->
                addView(
                    field,
                    LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                            when {
                                field is CheckBox -> (48 * density).toInt()
                                field is TextInputLayout || field is TextView -> ViewGroup.LayoutParams.WRAP_CONTENT
                                else -> (56 * density).toInt()
                            }
                    )
                )
            }
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onResume() {
        super.onResume()
        if (_binding != null) {
            loadData()
            viewLifecycleOwner.lifecycleScope.launch {
                if (ApiRepository.hasToken()) {
                    val results = listOf(
                        ApiRepository.refreshMe(),
                        ApiRepository.fetchVehicles(force = true),
                        ApiRepository.refreshActiveBookings(),
                        ApiRepository.fetchStats()
                    )
                    results.forEach { result ->
                        when (result) {
                            is ApiResult.Error -> if (_binding != null) Toast.makeText(requireContext(), result.error.message, Toast.LENGTH_LONG).show()
                            is ApiResult.NetworkError -> if (_binding != null) Toast.makeText(requireContext(), result.message, Toast.LENGTH_LONG).show()
                            is ApiResult.Success<*> -> Unit
                        }
                    }
                    if (_binding != null) loadData()
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
