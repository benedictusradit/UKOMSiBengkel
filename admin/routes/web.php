<?php

use App\Http\Controllers\AdminAuthController;
use App\Http\Controllers\AdminManageController;
use App\Http\Controllers\AdminPageController;
use App\Http\Controllers\BookingController;
use App\Http\Controllers\DashboardController;
use App\Http\Controllers\TransactionController;
use Illuminate\Support\Facades\Route;

Route::redirect('/', '/admin/dashboard');

Route::middleware('guest')->group(function () {
    Route::get('/admin/login', [AdminAuthController::class, 'create'])->name('admin.login');
    Route::post('/admin/login', [AdminAuthController::class, 'store'])->middleware('throttle:5,1')->name('admin.login.store');
});

Route::middleware(['auth', 'admin'])->prefix('admin')->name('admin.')->group(function () {
    Route::post('/logout', [AdminAuthController::class, 'destroy'])->name('logout');
    Route::get('/dashboard', DashboardController::class)->name('dashboard');
    Route::get('/dashboard/export', [DashboardController::class, 'export'])->name('dashboard.export');
    Route::redirect('/history', '/admin/bookings?status=selesai');
    Route::redirect('/vehicles', '/admin/customers');
    Route::redirect('/reviews', '/admin/bookings');
    Route::redirect('/reports', '/admin/dashboard');
    Route::get('/bookings/export', [BookingController::class, 'export'])->name('bookings.export');
    Route::get('/bookings', [BookingController::class, 'index'])->name('bookings.index');
    Route::get('/bookings/{booking}', [BookingController::class, 'show'])->name('bookings.show');
    Route::patch('/bookings/{booking}', [BookingController::class, 'update'])->name('bookings.update');
    Route::get('/transactions/export', [TransactionController::class, 'export'])->name('transactions.export');
    Route::get('/transactions', [TransactionController::class, 'index'])->name('transactions.index');
    Route::get('/customers/{user}', [AdminPageController::class, 'customer'])->name('customers.show');
    Route::delete('/customers/{user}', [AdminPageController::class, 'destroyCustomer'])->name('customers.destroy');
    Route::get('/{page}', [AdminPageController::class, 'index'])->whereIn('page', ['customers', 'services', 'promos', 'settings'])->name('page');
    Route::post('/services', [AdminManageController::class, 'storeService'])->name('services.store');
    Route::put('/services/{service}', [AdminManageController::class, 'updateService'])->name('services.update');
    Route::patch('/services/{service}/toggle', [AdminManageController::class, 'toggleService'])->name('services.toggle');
    Route::post('/promos', [AdminManageController::class, 'storePromo'])->name('promos.store');
    Route::put('/promos/{promo}', [AdminManageController::class, 'updatePromo'])->name('promos.update');
    Route::patch('/promos/{promo}/toggle', [AdminManageController::class, 'togglePromo'])->name('promos.toggle');
    Route::delete('/promos/{promo}', [AdminManageController::class, 'destroyPromo'])->name('promos.destroy');
    Route::put('/settings', [AdminManageController::class, 'updateSettings'])->name('settings.update');
    Route::put('/settings/password', [AdminManageController::class, 'updatePassword'])->name('settings.password');
});
