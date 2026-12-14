package com.example.sibengkel2.data

import com.google.gson.annotations.SerializedName

data class ApiEnvelope<T>(val data: T?, val meta: ApiMeta? = null, val message: String? = null)
data class ApiMeta(
    @SerializedName("current_page") val currentPage: Int = 1,
    @SerializedName("last_page") val lastPage: Int = 1,
    @SerializedName("per_page") val perPage: Int = 10,
    val total: Int = 0
)
data class ApiErrorBody(val message: String? = null, val errors: Map<String, List<String>>? = null)
data class ApiError(val message: String, val errors: Map<String, List<String>> = emptyMap())

sealed interface ApiResult<out T> {
    data class Success<T>(val value: T) : ApiResult<T>
    data class Error(val statusCode: Int, val error: ApiError) : ApiResult<Nothing>
    data class NetworkError(val message: String = CONNECTION_ERROR) : ApiResult<Nothing>

    companion object {
        const val CONNECTION_ERROR =
            "Tidak dapat terhubung ke server. Periksa koneksi dan coba lagi."
    }
}

data class UserDto(val id: Long, val name: String, val email: String, val phone: String?, val role: String?)
data class AuthDataDto(val token: String, val user: UserDto)
data class TurnstileConfigDto(
    val enabled: Boolean,
    @SerializedName("site_key") val siteKey: String?,
    val hostname: String?
)
data class RegisterDataDto(
    @SerializedName("otp_required") val otpRequired: Boolean = false,
    val email: String? = null,
    val message: String? = null,
    val token: String? = null,
    val user: UserDto? = null
)
sealed interface RegistrationResult {
    data class OtpRequired(val email: String) : RegistrationResult
    data class Authenticated(val user: UserProfile) : RegistrationResult
}
data class RegisterRequestDto(
    val name: String,
    val email: String,
    val phone: String,
    val password: String,
    @SerializedName("password_confirmation") val passwordConfirmation: String,
    @SerializedName("captcha_token") val captchaToken: String?
)
data class LoginRequestDto(
    val email: String,
    val password: String,
    @SerializedName("captcha_token") val captchaToken: String?
)
data class GoogleLoginRequestDto(
    @SerializedName("id_token") val idToken: String,
    @SerializedName("captcha_token") val captchaToken: String?
)
data class VerifyEmailRequestDto(val email: String, val code: String)
data class ResendEmailOtpRequestDto(val email: String)
data class ForgotPasswordRequestDto(val email: String)
data class ResetPasswordRequestDto(
    val email: String,
    val code: String,
    val password: String,
    @SerializedName("password_confirmation") val passwordConfirmation: String
)
data class ProfileRequestDto(val name: String, val phone: String)
data class PasswordRequestDto(@SerializedName("current_password") val currentPassword: String, val password: String, @SerializedName("password_confirmation") val passwordConfirmation: String)
data class MessageDto(val message: String)

data class ServiceDto(
    val id: Long,
    val name: String,
    val description: String?,
    @SerializedName("vehicle_category") val vehicleCategory: String,
    val price: Long,
    @SerializedName("starting_price") val startingPrice: Long,
    @SerializedName("is_active") val isActive: Boolean
)
data class PromoDto(
    val id: Long,
    val title: String,
    val description: String?,
    val code: String?,
    @SerializedName("discount_type") val discountType: String,
    @SerializedName("discount_value") val discountValue: Long,
    @SerializedName("service_id") val serviceId: Long?,
    @SerializedName("vehicle_category") val vehicleCategory: String?,
    @SerializedName("starts_at") val startsAt: String?,
    @SerializedName("ends_at") val endsAt: String?,
    @SerializedName("is_featured") val isFeatured: Boolean,
    @SerializedName("is_selectable") val isSelectable: Boolean
)
data class WorkshopDto(
    val name: String?,
    val address: String?,
    val phone: String?,
    val whatsapp: String?,
    @SerializedName("open_hours") val openHours: Map<String, OpenHourDto>?,
    @SerializedName("slot_interval_minutes") val slotIntervalMinutes: Int?,
    @SerializedName("slot_capacity") val slotCapacity: Int?,
    @SerializedName("booking_max_days_ahead") val bookingMaxDaysAhead: Int?
)
data class OpenHourDto(val buka: String?, val tutup: String?, val libur: Boolean = false)
data class SlotDto(val time: String, val available: Boolean, @SerializedName("remaining_capacity") val remainingCapacity: Int)
data class VehicleDto(
    val id: Long,
    val brand: String,
    val model: String,
    val year: Int,
    @SerializedName("license_plate") val licensePlate: String,
    @SerializedName("plate_normalized") val plateNormalized: String?,
    val category: String,
    @SerializedName("is_default") val isDefault: Boolean
)
data class VehicleRequestDto(
    val brand: String,
    val model: String,
    val year: Int,
    @SerializedName("license_plate") val licensePlate: String? = null,
    val category: String,
    @SerializedName("is_default") val isDefault: Boolean
)
data class EstimateRequestDto(
    @SerializedName("vehicle_id") val vehicleId: Long,
    @SerializedName("service_id") val serviceId: Long,
    @SerializedName("promo_id") val promoId: Long? = null,
    @SerializedName("promo_code") val promoCode: String? = null
)
data class PriceEstimateDto(
    @SerializedName("normal_price") val normalPrice: Long,
    @SerializedName("discount_amount") val discountAmount: Long,
    @SerializedName("estimated_total") val estimatedTotal: Long
)
data class BookingRequestDto(
    @SerializedName("vehicle_id") val vehicleId: Long,
    @SerializedName("service_id") val serviceId: Long,
    @SerializedName("scheduled_date") val scheduledDate: String,
    @SerializedName("scheduled_time") val scheduledTime: String,
    val notes: String? = null,
    @SerializedName("promo_id") val promoId: Long? = null,
    @SerializedName("promo_code") val promoCode: String? = null
)
data class CancelRequestDto(val reason: String? = null)
data class ReviewRequestDto(val rating: Int, val comment: String? = null)
data class CreatePaymentRequestDto(@SerializedName("preferred_channel") val preferredChannel: String)
data class PaymentDto(
    @SerializedName("booking_id") val bookingId: String,
    val method: String,
    val status: String,
    val amount: Long,
    @SerializedName("discount_amount") val discountAmount: Long,
    @SerializedName("expires_at") val expiresAt: String?,
    @SerializedName("redirect_url") val redirectUrl: String?,
    @SerializedName("payment_detail") val paymentDetail: PaymentDetailDto? = null
)

// Detail Midtrans Core API: QRIS (URL gambar QR) atau Virtual Account.
data class PaymentDetailDto(
    val type: String?,
    val bank: String?,
    val acquirer: String?,
    @SerializedName("qr_string") val qrString: String?,
    @SerializedName("qr_image_url") val qrImageUrl: String?,
    @SerializedName("va_number") val vaNumber: String?,
    @SerializedName("bill_key") val billKey: String?,
    @SerializedName("biller_code") val billerCode: String?,
    val store: String? = null,
    @SerializedName("payment_code") val paymentCode: String? = null,
    val deeplink: String? = null
)
data class BookingDto(
    val id: Long,
    @SerializedName("booking_code") val bookingCode: String,
    @SerializedName("scheduled_date") val scheduledDate: String?,
    @SerializedName("scheduled_time") val scheduledTime: String?,
    val status: String,
    @SerializedName("status_label") val statusLabel: String?,
    val notes: String?,
    val vehicle: VehicleSnapshotDto?,
    @SerializedName("service_name") val serviceName: String?,
    @SerializedName("promo_code") val promoCode: String?,
    @SerializedName("normal_price") val normalPrice: Long,
    @SerializedName("discount_amount") val discountAmount: Long,
    @SerializedName("estimated_total") val estimatedTotal: Long,
    @SerializedName("final_total") val finalTotal: Long?,
    @SerializedName("cancelled_by") val cancelledBy: String?,
    @SerializedName("cancel_reason") val cancelReason: String?,
    val review: ReviewDto?,
    val timeline: List<TimelineDto>?,
    val payment: BookingPaymentDto? = null
)
data class BookingPaymentDto(
    val method: String,
    val status: String,
    val amount: Long,
    @SerializedName("expires_at") val expiresAt: String?
)
data class VehicleSnapshotDto(val brand: String?, val model: String?, val year: Int?, val plate: String?, val category: String?, @SerializedName("is_default") val isDefault: Boolean?)
data class ReviewDto(val rating: Int, val comment: String?)
data class TimelineDto(@SerializedName("to_status") val toStatus: String?, val note: String?, @SerializedName("created_at") val createdAt: String?)
data class StatsDto(@SerializedName("total_servis") val totalServis: Int, @SerializedName("servis_selesai") val servisSelesai: Int)
data class BookingPage(
    val items: List<RiwayatServis>,
    val currentPage: Int,
    val lastPage: Int
)

