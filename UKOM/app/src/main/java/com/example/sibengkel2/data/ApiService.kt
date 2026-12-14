package com.example.sibengkel2.data

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

interface ApiService {
    @GET("auth/turnstile-config") suspend fun turnstileConfig(): Response<ApiEnvelope<TurnstileConfigDto>>
    @POST("auth/register") suspend fun register(@Body body: RegisterRequestDto): Response<ApiEnvelope<RegisterDataDto>>
    @POST("auth/verify-email") suspend fun verifyEmail(@Body body: VerifyEmailRequestDto): Response<ApiEnvelope<AuthDataDto>>
    @POST("auth/resend-email-otp") suspend fun resendEmailOtp(@Body body: ResendEmailOtpRequestDto): Response<ApiEnvelope<MessageDto>>
    @POST("auth/forgot-password") suspend fun forgotPassword(@Body body: ForgotPasswordRequestDto): Response<ApiEnvelope<MessageDto>>
    @POST("auth/reset-password") suspend fun resetPassword(@Body body: ResetPasswordRequestDto): Response<ApiEnvelope<AuthDataDto>>
    @POST("auth/login") suspend fun login(@Body body: LoginRequestDto): Response<ApiEnvelope<AuthDataDto>>
    @POST("auth/google") suspend fun googleLogin(@Body body: GoogleLoginRequestDto): Response<ApiEnvelope<AuthDataDto>>
    @POST("auth/logout") suspend fun logout(): Response<ApiEnvelope<MessageDto>>
    @GET("auth/me") suspend fun me(): Response<ApiEnvelope<UserDto>>
    @PUT("auth/profile") suspend fun updateProfile(@Body body: ProfileRequestDto): Response<ApiEnvelope<UserDto>>
    @PUT("auth/password") suspend fun updatePassword(@Body body: PasswordRequestDto): Response<ApiEnvelope<MessageDto>>

    @GET("services") suspend fun services(@Query("kategori") category: String? = null): Response<ApiEnvelope<List<ServiceDto>>>
    @GET("promos") suspend fun promos(): Response<ApiEnvelope<List<PromoDto>>>
    @GET("workshop") suspend fun workshop(): Response<ApiEnvelope<WorkshopDto>>
    @GET("slots") suspend fun slots(@Query("tanggal") date: String, @Query("kategori") category: String): Response<ApiEnvelope<List<SlotDto>>>

    @GET("vehicles") suspend fun vehicles(): Response<ApiEnvelope<List<VehicleDto>>>
    @POST("vehicles") suspend fun createVehicle(@Body body: VehicleRequestDto): Response<ApiEnvelope<VehicleDto>>
    @PUT("vehicles/{id}") suspend fun updateVehicle(@Path("id") id: Long, @Body body: VehicleRequestDto): Response<ApiEnvelope<VehicleDto>>
    @DELETE("vehicles/{id}") suspend fun deleteVehicle(@Path("id") id: Long): Response<ApiEnvelope<MessageDto>>
    @PATCH("vehicles/{id}/default") suspend fun setDefaultVehicle(@Path("id") id: Long): Response<ApiEnvelope<VehicleDto>>

    @POST("bookings/estimate") suspend fun estimate(@Body body: EstimateRequestDto): Response<ApiEnvelope<PriceEstimateDto>>
    @POST("bookings") suspend fun createBooking(@Body body: BookingRequestDto): Response<ApiEnvelope<BookingDto>>
    @GET("payments/options") suspend fun paymentOptions(): Response<ApiEnvelope<List<String>>>
    @POST("bookings/{id}/payments") suspend fun createPayment(@Path("id") id: Long, @Body body: CreatePaymentRequestDto): Response<ApiEnvelope<PaymentDto>>
    @GET("bookings/{id}/payments") suspend fun payment(@Path("id") id: Long): Response<ApiEnvelope<PaymentDto>>
    @POST("bookings/{id}/payments/retry") suspend fun retryPayment(@Path("id") id: Long): Response<ApiEnvelope<PaymentDto>>
    @GET("bookings") suspend fun bookings(@Query("status") status: String = "semua", @Query("page") page: Int = 1, @Query("per_page") perPage: Int = 10): Response<ApiEnvelope<List<BookingDto>>>
    @GET("bookings/{id}") suspend fun booking(@Path("id") id: Long): Response<ApiEnvelope<BookingDto>>
    @POST("bookings/{id}/cancel") suspend fun cancelBooking(@Path("id") id: Long, @Body body: CancelRequestDto): Response<ApiEnvelope<BookingDto>>
    @POST("bookings/{id}/review") suspend fun reviewBooking(@Path("id") id: Long, @Body body: ReviewRequestDto): Response<ApiEnvelope<ReviewDto>>
    @GET("stats") suspend fun stats(): Response<ApiEnvelope<StatsDto>>
}
