package com.example.sibengkel2.data

import android.content.Context
import android.util.Log
import com.example.sibengkel2.BuildConfig
import java.io.IOException
import java.util.Locale
import retrofit2.Response

object ApiRepository {
    private const val PROMO_CACHE_MILLIS = 20_000L
    @Volatile private var currentUser: UserProfile? = null
    @Volatile private var vehicleCache: List<Kendaraan> = emptyList()
    @Volatile private var bookingCache: List<RiwayatServis> = emptyList()
    @Volatile private var servicesCache: List<ServiceDto>? = null
    @Volatile private var promosCache: List<PromoDto>? = null
    @Volatile private var lastStats: ServiceStats? = null
    @Volatile private var workshopCache: WorkshopDto? = null
    @Volatile private var homeDataFetchedAt: Long = 0L
    @Volatile private var promosFetchedAt: Long = 0L
    @Volatile private var serviceCategoryCache: MutableMap<String, List<ServiceDto>> = mutableMapOf()
    @Volatile private var vehiclesFetched: Boolean = false
    @Volatile private var vehiclesFetchedAt: Long = 0L

    fun initialize(context: Context) {
        TokenStore.initialize(context.applicationContext)
        if (BuildConfig.DEBUG) Log.i("SiBengkelNet", "BASE_URL = ${BuildConfig.BASE_URL}")
        context.applicationContext
            .getSharedPreferences("sibengkel_local_data", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .apply()
    }

    fun mapBooking(dto: BookingDto): RiwayatServis = dto.toHistory()

    fun hasToken(): Boolean = !TokenStore.get().isNullOrBlank()
    fun getCurrentUser(): UserProfile? = currentUser?.copy(vehicles = vehicleCache)
    fun getVehicles(): List<Kendaraan> = vehicleCache
    fun getBookings(): List<RiwayatServis> = bookingCache
    fun getStats(): ServiceStats = lastStats ?: ServiceStats()
    fun cachedServices(): List<ServiceDto>? = servicesCache
    fun cachedPromos(): List<PromoDto>? = promosCache
    fun workshopName(): String = workshopCache?.name?.takeIf(String::isNotBlank) ?: BengkelConfig.NAME
    fun workshopAddress(): String = workshopCache?.address.orEmpty()

    fun mapServices(rows: List<ServiceDto>): List<LayananBengkel> =
        rows.groupBy { it.name }.map { (name, sameName) ->
            LayananBengkel(
                name = name,
                estimatedPrices = sameName.associate {
                    (if (it.vehicleCategory.equals("mobil", true)) KategoriKendaraan.MOBIL else KategoriKendaraan.MOTOR) to it.price
                },
                description = sameName.firstNotNullOfOrNull { it.description }.orEmpty()
            )
        }

    fun mapPromo(row: PromoDto): Promo {
        val serviceName = servicesCache?.firstOrNull { it.id == row.serviceId }?.name.orEmpty()
        val discount = if (row.discountType == "percent") "${row.discountValue}%" else BengkelConfig.formatRupiah(row.discountValue)
        val validUntil = row.endsAt?.substringBefore('T').orEmpty()
        val percent = if (row.discountType == "percent") row.discountValue.toInt() else 0
        val nominal = if (row.discountType == "nominal") row.discountValue else 0L
        return Promo(row.id.toString(), row.title, row.description.orEmpty(), discount, validUntil, serviceName, percent, nominal, row.vehicleCategory)
    }

    fun promoIdForApi(promo: Promo?): Long? = promo?.id?.toLongOrNull()
    fun promoCodeForApi(promo: Promo?): String? = promo?.let { row ->
        promosCache?.firstOrNull { it.id.toString() == row.id }?.code?.takeIf(String::isNotBlank)
    }
    fun promoDto(id: String): PromoDto? = promosCache?.firstOrNull { it.id.toString() == id }

    suspend fun fetchSlots(date: String, category: KategoriKendaraan): ApiResult<List<SlotDto>> =
        request { ApiClient.service.slots(date, if (category == KategoriKendaraan.MOBIL) "mobil" else "motor") }

    suspend fun estimate(
        vehicleId: String,
        serviceId: Long,
        promo: Promo?
    ): ApiResult<PriceEstimateDto> {
        val numericVehicle = vehicleId.toLongOrNull()
            ?: return ApiResult.Error(422, ApiError("Kendaraan tidak valid."))
        val promoDto = promo?.let { promoDto(it.id) }
        return request {
            ApiClient.service.estimate(
                EstimateRequestDto(
                    vehicleId = numericVehicle,
                    serviceId = serviceId,
                    promoId = promoDto?.id?.takeIf { promoDto.code.isNullOrBlank() },
                    promoCode = promoDto?.code?.takeIf(String::isNotBlank)
                )
            )
        }
    }

    suspend fun getPaymentOptions(): ApiResult<List<String>> =
        request { ApiClient.service.paymentOptions() }

    suspend fun createPayment(bookingId: String, preferredChannel: String): ApiResult<PaymentDto> {
        val numericId = bookingId.toLongOrNull()
            ?: return ApiResult.Error(422, ApiError("Booking tidak valid."))
        return request {
            ApiClient.service.createPayment(
                numericId,
                CreatePaymentRequestDto(preferredChannel)
            )
        }
    }

    suspend fun getPaymentStatus(bookingId: String): ApiResult<PaymentDto> {
        val numericId = bookingId.toLongOrNull()
            ?: return ApiResult.Error(422, ApiError("Booking tidak valid."))
        return request { ApiClient.service.payment(numericId) }
    }

    suspend fun retryPayment(bookingId: String): ApiResult<PaymentDto> {
        val numericId = bookingId.toLongOrNull()
            ?: return ApiResult.Error(422, ApiError("Booking tidak valid."))
        return request { ApiClient.service.retryPayment(numericId) }
    }

    suspend fun createBooking(
        vehicle: Kendaraan,
        service: ServiceDto,
        date: String,
        time: String,
        notes: String,
        promo: Promo?
    ): ApiResult<BookingDto> {
        val vehicleId = vehicle.id.toLongOrNull()
            ?: return ApiResult.Error(422, ApiError("Kendaraan tidak valid."))
        val promoDto = promo?.let { promoDto(it.id) }
        val result = request {
            ApiClient.service.createBooking(
                BookingRequestDto(
                    vehicleId = vehicleId,
                    serviceId = service.id,
                    scheduledDate = date,
                    scheduledTime = time,
                    notes = notes.take(150).ifBlank { null },
                    promoId = promoDto?.id?.takeIf { promoDto.code.isNullOrBlank() },
                    promoCode = promoDto?.code?.takeIf(String::isNotBlank)
                )
            )
        }
        if (result is ApiResult.Success) {
            bookingCache = listOf(result.value.toHistory()) + bookingCache
        }
        return result
    }

    suspend fun fetchWorkshop(force: Boolean = false): ApiResult<WorkshopDto> {
        workshopCache?.takeIf { !force }?.let { return ApiResult.Success(it) }
        val result = request { ApiClient.service.workshop() }
        if (result is ApiResult.Success) workshopCache = result.value
        return result
    }

    suspend fun getTurnstileConfig(): ApiResult<TurnstileConfigDto> =
        request { ApiClient.service.turnstileConfig() }

    suspend fun login(
        email: String,
        password: String,
        captchaToken: String?
    ): ApiResult<UserProfile> =
        authenticate {
            ApiClient.service.login(
                LoginRequestDto(email.trim(), password, captchaToken)
            )
        }

    suspend fun loginWithGoogle(idToken: String, captchaToken: String?): ApiResult<UserProfile> =
        authenticate { ApiClient.service.googleLogin(GoogleLoginRequestDto(idToken, captchaToken)) }

    suspend fun register(
        name: String,
        email: String,
        phone: String,
        password: String,
        captchaToken: String?
    ): ApiResult<RegistrationResult> {
        val result = request {
            ApiClient.service.register(
                RegisterRequestDto(
                    name.trim(), email.trim(), phone.trim(), password, password, captchaToken
                )
            )
        }
        if (result !is ApiResult.Success) return result.cast()
        val data = result.value
        if (data.otpRequired) {
            val emailAddress = data.email
                ?: return ApiResult.Error(500, ApiError("Respons verifikasi email tidak lengkap."))
            return ApiResult.Success(RegistrationResult.OtpRequired(emailAddress))
        }
        if (data.token.isNullOrBlank() || data.user == null) {
            return ApiResult.Error(500, ApiError("Respons pendaftaran tidak lengkap."))
        }
        TokenStore.save(data.token)
        return when (val profile = refreshMe()) {
            is ApiResult.Success -> ApiResult.Success(RegistrationResult.Authenticated(profile.value))
            is ApiResult.Error -> profile
            is ApiResult.NetworkError -> profile
        }
    }

    suspend fun verifyEmail(email: String, code: String): ApiResult<UserProfile> =
        authenticate { ApiClient.service.verifyEmail(VerifyEmailRequestDto(email.trim(), code.trim())) }

    suspend fun resendEmailOtp(email: String): ApiResult<MessageDto> =
        request { ApiClient.service.resendEmailOtp(ResendEmailOtpRequestDto(email.trim())) }

    suspend fun forgotPassword(email: String): ApiResult<MessageDto> =
        request { ApiClient.service.forgotPassword(ForgotPasswordRequestDto(email.trim())) }

    suspend fun resetPassword(email: String, code: String, password: String): ApiResult<UserProfile> =
        authenticate {
            ApiClient.service.resetPassword(
                ResetPasswordRequestDto(email.trim(), code.trim(), password, password)
            )
        }

    private suspend fun authenticate(
        call: suspend () -> Response<ApiEnvelope<AuthDataDto>>
    ): ApiResult<UserProfile> {
        val auth = request(call)
        if (auth !is ApiResult.Success) return auth.cast()
        TokenStore.save(auth.value.token)
        return refreshMe()
    }

    suspend fun refreshMe(): ApiResult<UserProfile> {
        val result = request { ApiClient.service.me() }
        if (result is ApiResult.Success) {
            currentUser = result.value.toProfile()
            return ApiResult.Success(checkNotNull(currentUser))
        }
        return result.cast()
    }

    suspend fun updateProfile(name: String, phone: String): ApiResult<UserProfile> {
        val result = request { ApiClient.service.updateProfile(ProfileRequestDto(name.trim(), phone.trim())) }
        if (result is ApiResult.Success) {
            currentUser = result.value.toProfile()
            return ApiResult.Success(checkNotNull(currentUser))
        }
        return result.cast()
    }

    suspend fun changePassword(current: String, replacement: String): ApiResult<MessageDto> =
        request {
            ApiClient.service.updatePassword(
                PasswordRequestDto(current, replacement, replacement)
            )
        }

    suspend fun logout(): ApiResult<MessageDto> {
        val result = request { ApiClient.service.logout() }
        clearSession()
        return result
    }

    fun clearSession() {
        TokenStore.clear()
        currentUser = null
        vehicleCache = emptyList()
        bookingCache = emptyList()
        servicesCache = null
        promosCache = null
        lastStats = null
        workshopCache = null
        vehiclesFetched = false
        vehiclesFetchedAt = 0L
        homeDataFetchedAt = 0L
        promosFetchedAt = 0L
        serviceCategoryCache.clear()
    }

    suspend fun fetchServices(category: String? = null, force: Boolean = false): ApiResult<List<ServiceDto>> {
        if (category != null && !force && System.currentTimeMillis() - homeDataFetchedAt < 120_000L) {
            servicesCache?.let { rows ->
                return ApiResult.Success(rows.filter { it.vehicleCategory.equals(category, true) })
            }
            serviceCategoryCache[category]?.let { return ApiResult.Success(it) }
        }
        if (category == null && !force && System.currentTimeMillis() - homeDataFetchedAt < 120_000L) {
            servicesCache?.let { return ApiResult.Success(it) }
        }
        val result = request { ApiClient.service.services(category) }
        if (result is ApiResult.Success && category == null) {
            servicesCache = result.value
            homeDataFetchedAt = System.currentTimeMillis()
        } else if (result is ApiResult.Success && category != null) {
            serviceCategoryCache[category] = result.value
        }
        return result
    }

    suspend fun fetchPromos(force: Boolean = false): ApiResult<List<PromoDto>> {
        if (!force && System.currentTimeMillis() - promosFetchedAt < PROMO_CACHE_MILLIS) {
            promosCache?.let { return ApiResult.Success(it) }
        }
        val result = request { ApiClient.service.promos() }
        if (result is ApiResult.Success) {
            promosCache = result.value
            promosFetchedAt = System.currentTimeMillis()
        }
        return result
    }

    suspend fun fetchVehicles(force: Boolean = false): ApiResult<List<Kendaraan>> {
        if (!force && vehiclesFetched && System.currentTimeMillis() - vehiclesFetchedAt < 30_000L) {
            return ApiResult.Success(vehicleCache)
        }
        val result = request { ApiClient.service.vehicles() }
        if (result is ApiResult.Success) {
            vehicleCache = result.value.map { it.toVehicle() }
            vehiclesFetched = true
            vehiclesFetchedAt = System.currentTimeMillis()
            currentUser = currentUser?.copy(vehicles = vehicleCache)
            return ApiResult.Success(vehicleCache)
        }
        return result.cast()
    }

    suspend fun saveVehicle(vehicle: Kendaraan): ApiResult<Kendaraan> {
        val brand = vehicle.brand.trim().replace(Regex("\\s+"), " ")
        val model = vehicle.model.trim().replace(Regex("\\s+"), " ")
        val year = vehicle.year.trim().toIntOrNull()
        val plate = vehicle.licensePlate.trim().replace(Regex("\\s+"), " ").uppercase(Locale.ROOT)
        val errors = mutableMapOf<String, List<String>>()
        if (brand.isBlank()) errors["brand"] = listOf("Merek wajib diisi.")
        if (model.isBlank()) errors["model"] = listOf("Nama kendaraan wajib diisi.")
        if (year == null || year !in 1900..java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)) {
            errors["year"] = listOf("Tahun kendaraan tidak valid.")
        }
        if (plate.isBlank() || !isValidLicensePlate(plate)) errors["license_plate"] = listOf("Format plat nomor tidak valid.")
        if (errors.isNotEmpty()) return ApiResult.Error(422, ApiError("Periksa kembali data kendaraan.", errors))

        val existing = vehicleCache.firstOrNull { it.id == vehicle.id }
        if (vehicleCache.any {
                it.id != vehicle.id &&
                normalizeLicensePlate(it.licensePlate) == normalizeLicensePlate(plate)
            }
        ) {
            return ApiResult.Error(422, ApiError("Plat kendaraan sudah digunakan.", mapOf("license_plate" to listOf("Plat kendaraan sudah digunakan."))))
        }
        if (existing != null && existing.licensePlate != plate && activeBookingFor(existing) != null) {
            return ApiResult.Error(409, ApiError("Plat nomor kendaraan tidak dapat diubah.", mapOf("license_plate" to listOf("Plat nomor kendaraan tidak dapat diubah."))))
        }
        val category = if (vehicle.category == KategoriKendaraan.MOBIL) "mobil" else "motor"
        val body = VehicleRequestDto(
            brand = brand, model = model, year = year!!,
            licensePlate = if (existing?.licensePlate != plate) plate else null,
            category = category,
            isDefault = vehicle.isDefault || vehicleCache.isEmpty()
        )
        val result = if (existing == null) {
            request { ApiClient.service.createVehicle(body) }
        } else {
            request { ApiClient.service.updateVehicle(existing.id.toLong(), body) }
        }
        if (result is ApiResult.Success) {
            val saved = result.value.toVehicle()
            fetchVehicles(force = true)
            return ApiResult.Success(saved)
        }
        return result.cast()
    }

    suspend fun deleteVehicle(id: String): ApiResult<MessageDto> {
        val result = id.toLongOrNull()?.let { numericId ->
            request { ApiClient.service.deleteVehicle(numericId) }
        } ?: ApiResult.Error(422, ApiError("Kendaraan tidak valid."))
        if (result is ApiResult.Success) fetchVehicles(force = true)
        return result
    }

    suspend fun setDefaultVehicle(id: String): ApiResult<Kendaraan> {
        val numericId = id.toLongOrNull()
            ?: return ApiResult.Error(422, ApiError("Kendaraan tidak valid."))
        val result = request { ApiClient.service.setDefaultVehicle(numericId) }
        if (result is ApiResult.Success) {
            fetchVehicles(force = true)
            return ApiResult.Success(result.value.toVehicle())
        }
        return result.cast()
    }

    suspend fun refreshActiveBookings(): ApiResult<List<RiwayatServis>> =
        fetchBookings(status = "semua", page = 1, perPage = 100, force = true)

    fun activeBookingFor(vehicle: Kendaraan): RiwayatServis? =
        bookingCache.firstOrNull {
            it.status in setOf(BookingStatus.PENDING, BookingStatus.CONFIRMED, BookingStatus.IN_PROGRESS) &&
                normalizeLicensePlate(it.vehiclePlate) == normalizeLicensePlate(vehicle.licensePlate)
        }

    suspend fun fetchStats(): ApiResult<ServiceStats> {
        val result = request { ApiClient.service.stats() }
        if (result is ApiResult.Success) {
            lastStats = ServiceStats(result.value.totalServis, result.value.servisSelesai)
            return ApiResult.Success(checkNotNull(lastStats))
        }
        return result.cast()
    }

    suspend fun fetchBookings(
        status: String = "semua",
        page: Int = 1,
        perPage: Int = 10,
        force: Boolean = false
    ): ApiResult<List<RiwayatServis>> {
        if (!force && status == "semua" && page == 1 && bookingCache.isNotEmpty()) {
            return ApiResult.Success(bookingCache)
        }
        val result = fetchBookingPage(status, page, perPage, force)
        return when (result) {
            is ApiResult.Success -> ApiResult.Success(result.value.items)
            is ApiResult.Error -> result
            is ApiResult.NetworkError -> result
        }
    }

    suspend fun fetchBookingPage(
        status: String = "semua",
        page: Int = 1,
        perPage: Int = 10,
        force: Boolean = false
    ): ApiResult<BookingPage> {
        if (!force && status == "semua" && page == 1 && bookingCache.isNotEmpty()) {
            return ApiResult.Success(BookingPage(bookingCache, 1, 1))
        }
        return try {
            val response = ApiClient.service.bookings(status, page, perPage)
            if (!response.isSuccessful) {
                ApiResult.Error(response.code(), ApiClient.errorFrom(response.errorBody()?.string()))
            } else {
                val body = response.body()
                val items = body?.data.orEmpty().map { it.toHistory() }
                val current = body?.meta?.currentPage ?: page
                val last = body?.meta?.lastPage ?: current
                if (status == "semua") {
                    bookingCache = if (page == 1) items else (bookingCache + items).distinctBy { it.id }
                }
                ApiResult.Success(BookingPage(items, current, last))
            }
        } catch (_: IOException) {
            ApiResult.NetworkError()
        }
    }

    suspend fun fetchBookingDetail(id: String): ApiResult<BookingDto> {
        val numericId = id.toLongOrNull() ?: return ApiResult.Error(404, ApiError("Booking tidak ditemukan."))
        return request { ApiClient.service.booking(numericId) }
    }

    suspend fun cancelBooking(id: String, reason: String? = null): ApiResult<BookingDto> {
        val numericId = id.toLongOrNull() ?: return ApiResult.Error(404, ApiError("Booking tidak ditemukan."))
        val result = request { ApiClient.service.cancelBooking(numericId, CancelRequestDto(reason)) }
        if (result is ApiResult.Success) {
            val updated = result.value.toHistory()
            bookingCache = bookingCache.map { if (it.id == updated.id) updated else it }
        }
        return result
    }

    suspend fun reviewBooking(id: String, rating: Int, comment: String? = null): ApiResult<ReviewDto> {
        val numericId = id.toLongOrNull() ?: return ApiResult.Error(404, ApiError("Booking tidak ditemukan."))
        val result = request { ApiClient.service.reviewBooking(numericId, ReviewRequestDto(rating, comment)) }
        if (result is ApiResult.Success) {
            bookingCache = bookingCache.map { if (it.id == id) it.copy(rating = result.value.rating) else it }
        }
        return result
    }

    private suspend fun <T> request(
        call: suspend () -> Response<ApiEnvelope<T>>
    ): ApiResult<T> {
        return try {
            val response = call()
            if (response.isSuccessful) {
                response.body()?.data?.let { ApiResult.Success(it) }
                    ?: ApiResult.Error(response.code(), ApiError("Respons server kosong."))
            } else {
                ApiResult.Error(response.code(), ApiClient.errorFrom(response.errorBody()?.string()))
            }
        } catch (_: IOException) {
            ApiResult.NetworkError()
        }
    }

    private fun UserDto.toProfile() = UserProfile(
        id = id.toString(),
        name = name,
        email = email,
        phone = phone.orEmpty(),
        photoUrl = "",
        vehicles = vehicleCache
    )

    private fun VehicleDto.toVehicle() = Kendaraan(
        id = id.toString(),
        brand = brand,
        model = model,
        year = year.toString(),
        licensePlate = licensePlate,
        isDefault = isDefault,
        category = if (category.equals("mobil", true)) KategoriKendaraan.MOBIL else KategoriKendaraan.MOTOR
    )

    private fun BookingDto.toHistory(): RiwayatServis {
        val snapshot = vehicle
        val statusType = when (status.lowercase(Locale.ROOT)) {
            "menunggu" -> BookingStatus.PENDING
            "dikonfirmasi" -> BookingStatus.CONFIRMED
            "sedang_servis" -> BookingStatus.IN_PROGRESS
            "selesai" -> BookingStatus.COMPLETED
            "dibatalkan" -> BookingStatus.CANCELLED
            else -> BookingStatus.UNKNOWN
        }
        val category = if (snapshot?.category.equals("mobil", true)) KategoriKendaraan.MOBIL else KategoriKendaraan.MOTOR
        val date = listOfNotNull(scheduledDate, scheduledTime).joinToString(", ")
        return RiwayatServis(
            id = id.toString(),
            bookingId = id.toString(),
            bengkelName = workshopName(),
            bengkelAddress = workshopAddress(),
            serviceType = serviceName.orEmpty(),
            date = date,
            vehicleName = "${snapshot?.brand.orEmpty()} ${snapshot?.model.orEmpty()} - ${snapshot?.year ?: ""} | ${snapshot?.plate.orEmpty()}",
            totalBiaya = finalTotal ?: estimatedTotal,
            status = statusType,
            rating = review?.rating,
            createdAt = id,
            vehicleCategory = category,
            notes = notes.orEmpty(),
            promoTitle = promoCode,
            vehicleBrand = snapshot?.brand.orEmpty(),
            vehicleModel = snapshot?.model.orEmpty(),
            vehicleYear = snapshot?.year?.toString().orEmpty(),
            vehiclePlate = snapshot?.plate.orEmpty(),
            paymentStatus = payment?.status
        )
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T> ApiResult<*>.cast(): ApiResult<T> = this as ApiResult<T>
}
