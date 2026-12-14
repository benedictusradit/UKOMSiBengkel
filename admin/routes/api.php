<?php

use App\Http\Controllers\Api\AuthApiController;
use App\Http\Controllers\Api\BookingApiController;
use App\Http\Controllers\Api\PaymentApiController;
use App\Http\Controllers\Api\PublicApiController;
use App\Http\Controllers\Api\VehicleApiController;
use Illuminate\Support\Facades\Route;

Route::get('/auth/turnstile-config', [AuthApiController::class, 'turnstileConfig']);
Route::post('/auth/register', [AuthApiController::class, 'register'])->middleware('throttle:10,1');
Route::post('/auth/verify-email', [AuthApiController::class, 'verifyEmail'])->middleware('throttle:10,1');
Route::post('/auth/resend-email-otp', [AuthApiController::class, 'resendEmailOtp'])->middleware('throttle:5,1');
Route::post('/auth/forgot-password', [AuthApiController::class, 'forgotPassword'])->middleware('throttle:5,1');
Route::post('/auth/reset-password', [AuthApiController::class, 'resetPassword'])->middleware('throttle:10,1');
Route::post('/auth/login', [AuthApiController::class, 'login'])->middleware('throttle:10,1');
Route::post('/auth/google', [AuthApiController::class, 'googleLogin'])->middleware('throttle:10,1');

Route::get('/services', [PublicApiController::class, 'services']);
Route::get('/promos', [PublicApiController::class, 'promos']);
Route::get('/workshop', [PublicApiController::class, 'workshop']);
Route::get('/slots', [PublicApiController::class, 'slots']);
Route::post('/payments/midtrans/notification', [PaymentApiController::class, 'notification'])
    ->middleware('throttle:60,1');

Route::middleware(['auth:sanctum', 'customer'])->group(function () {
    Route::post('/auth/logout', [AuthApiController::class, 'logout']);
    Route::get('/auth/me', [AuthApiController::class, 'me']);
    Route::put('/auth/profile', [AuthApiController::class, 'updateProfile']);
    Route::put('/auth/password', [AuthApiController::class, 'changePassword']);

    Route::get('/vehicles', [VehicleApiController::class, 'index']);
    Route::post('/vehicles', [VehicleApiController::class, 'store']);
    Route::put('/vehicles/{vehicle}', [VehicleApiController::class, 'update']);
    Route::delete('/vehicles/{vehicle}', [VehicleApiController::class, 'destroy']);
    Route::patch('/vehicles/{vehicle}/default', [VehicleApiController::class, 'setDefault']);

    Route::post('/bookings/estimate', [BookingApiController::class, 'estimate']);
    Route::post('/bookings', [BookingApiController::class, 'store']);
    Route::get('/payments/options', [PaymentApiController::class, 'options']);
    Route::post('/bookings/{booking}/payments', [PaymentApiController::class, 'store']);
    Route::get('/bookings/{booking}/payments', [PaymentApiController::class, 'show']);
    Route::post('/bookings/{booking}/payments/retry', [PaymentApiController::class, 'retry']);
    Route::get('/bookings', [BookingApiController::class, 'index']);
    Route::get('/bookings/{booking}', [BookingApiController::class, 'show']);
    Route::post('/bookings/{booking}/cancel', [BookingApiController::class, 'cancel']);
    Route::post('/bookings/{booking}/review', [BookingApiController::class, 'review']);
    Route::get('/stats', [BookingApiController::class, 'stats']);
});
