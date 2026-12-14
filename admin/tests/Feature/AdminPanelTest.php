<?php

namespace Tests\Feature;

use App\Enums\BookingStatus;
use App\Models\Booking;
use App\Models\Promo;
use App\Models\Review;
use App\Models\Service;
use App\Models\User;
use App\Models\Vehicle;
use App\Services\BookingService;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Validation\ValidationException;
use Tests\TestCase;

class AdminPanelTest extends TestCase
{
    use RefreshDatabase;

    public function test_dashboard_requires_an_admin_account(): void
    {
        $this->get('/admin/dashboard')->assertRedirect(route('admin.login'));

        $customer = User::create(['name' => 'Pelanggan Uji', 'email' => 'customer@example.com', 'password' => 'password', 'role' => 'customer']);
        $this->actingAs($customer)->get('/admin/dashboard')->assertForbidden();
        $this->assertGuest();
    }

    public function test_only_admins_can_sign_in_to_admin_panel(): void
    {
        User::create(['name' => 'Pelanggan Uji', 'email' => 'customer@example.com', 'password' => 'password', 'role' => 'customer']);
        $this->post('/admin/login', ['email' => 'customer@example.com', 'password' => 'password'])
            ->assertSessionHasErrors(['email' => 'Akun ini tidak memiliki akses admin.']);
        $this->assertGuest();

        $admin = User::create(['name' => 'Admin Uji', 'email' => 'admin@example.com', 'password' => 'password', 'role' => 'admin']);
        $this->post('/admin/login', ['email' => 'admin@example.com', 'password' => 'password'])
            ->assertRedirect(route('admin.dashboard'));
        $this->assertAuthenticatedAs($admin);
    }

    public function test_booking_status_cannot_skip_a_step_and_cancellation_requires_a_reason(): void
    {
        [$admin, $booking] = $this->makeBooking();
        $this->actingAs($admin);

        $this->patchJson(route('admin.bookings.update', $booking), ['next_status' => 'sedang_servis'])->assertUnprocessable();
        $this->patchJson(route('admin.bookings.update', $booking), ['next_status' => 'dibatalkan'])->assertUnprocessable();
        $this->assertSame('menunggu', $booking->fresh()->status);
    }

    public function test_booking_can_be_completed_through_valid_transitions_and_is_logged(): void
    {
        [$admin, $booking] = $this->makeBooking();
        $this->actingAs($admin);

        $this->patch(route('admin.bookings.update', $booking), ['next_status' => 'dikonfirmasi'])->assertSessionHas('success');
        $this->patch(route('admin.bookings.update', $booking), ['next_status' => 'sedang_servis'])->assertSessionHas('success');
        $this->patch(route('admin.bookings.update', $booking), ['next_status' => 'selesai', 'final_total' => 125000, 'admin_notes' => 'Selesai'])->assertSessionHas('success');

        $this->assertSame('selesai', $booking->fresh()->status);
        $this->assertSame(125000, $booking->fresh()->final_total);
        $this->assertNotNull($booking->fresh()->completed_at);
        $this->assertDatabaseCount('booking_status_logs', 3);
    }

    public function test_promo_discount_is_capped_and_booking_rules_reject_an_active_vehicle(): void
    {
        [, $booking] = $this->makeBooking();
        $service = $booking->service;
        $promo = Promo::create([
            'title' => 'Diskon servis', 'discount_type' => 'percent', 'discount_value' => 20,
            'service_id' => $service->id, 'starts_at' => now()->subDay(), 'ends_at' => now()->addDay(), 'is_active' => true,
        ]);
        $bookingService = app(BookingService::class);

        $this->assertSame(['discount_amount' => 13000, 'estimated_total' => 52000], $bookingService->calculatePromo($promo, $service));
        $this->expectException(ValidationException::class);
        $bookingService->assertSlotAvailable($booking->vehicle, today()->toDateString(), '10:00');
    }

    public function test_service_price_changes_do_not_rewrite_a_booking_snapshot(): void
    {
        [$admin, $booking] = $this->makeBooking();
        $service = $booking->service;

        $this->actingAs($admin)->put(route('admin.services.update', $service), [
            'name' => $service->name,
            'description' => 'Harga diperbarui',
            'vehicle_category' => 'motor',
            'price' => 95000,
            'sort_order' => 1,
        ])->assertSessionHas('success');

        $this->assertSame(95000, $service->fresh()->price);
        $this->assertSame(65000, $booking->fresh()->normal_price);
        $this->assertSame(65000, $booking->fresh()->estimated_total);
    }

    public function test_promo_percentage_cannot_exceed_one_hundred(): void
    {
        $admin = User::create(['name' => 'Admin Uji', 'email' => 'admin@example.com', 'password' => 'password', 'role' => 'admin']);

        $this->actingAs($admin)->post(route('admin.promos.store'), [
            'title' => 'Diskon tidak valid',
            'discount_type' => 'percent',
            'discount_value' => 101,
            'starts_at' => now()->subDay()->format('Y-m-d H:i:s'),
            'ends_at' => now()->addDay()->format('Y-m-d H:i:s'),
            'is_active' => 1,
        ])->assertSessionHasErrors('discount_value');

        $this->assertDatabaseCount('promos', 0);
    }

    public function test_booking_csv_has_a_utf8_bom_and_uses_the_active_filters(): void
    {
        [$admin, $booking] = $this->makeBooking();
        $booking->update(['status' => BookingStatus::Selesai->value, 'final_total' => 65000, 'completed_at' => now()]);

        $response = $this->actingAs($admin)->get(route('admin.bookings.export', [
            'status' => BookingStatus::Selesai->value,
            'q' => $booking->booking_code,
        ]));

        $response->assertDownload('booking.csv');
        $this->assertStringStartsWith("\xEF\xBB\xBF", $response->streamedContent());
        $this->assertStringContainsString($booking->booking_code, $response->streamedContent());
        $this->assertStringContainsString('Selesai', $response->streamedContent());
    }

    public function test_legacy_pages_redirect_to_the_merged_pages(): void
    {
        $admin = User::create(['name' => 'Admin Uji', 'email' => 'admin@example.com', 'password' => 'password', 'role' => 'admin']);
        $this->actingAs($admin);

        $this->get('/admin/history')->assertRedirect('/admin/bookings?status=selesai');
        $this->get('/admin/vehicles')->assertRedirect('/admin/customers');
        $this->get('/admin/reviews')->assertRedirect('/admin/bookings');
        $this->get('/admin/reports')->assertRedirect('/admin/dashboard');
    }

    public function test_dashboard_period_filter_updates_summary_and_exports_report(): void
    {
        [$admin, $booking] = $this->makeBooking();
        $booking->update([
            'status' => BookingStatus::Selesai->value,
            'final_total' => 80000,
            'completed_at' => now(),
        ]);
        Review::create(['booking_id' => $booking->id, 'user_id' => $booking->user_id, 'rating' => 5, 'comment' => 'Bagus']);

        $response = $this->actingAs($admin)->get(route('admin.dashboard', ['period' => 'hari_ini']));
        $response->assertOk()->assertViewHas('stats', function (array $stats): bool {
            return $stats['total'] === 1
                && $stats['completed'] === 1
                && $stats['revenue'] === 80000
                && $stats['rating'] === 5.0
                && $stats['review_count'] === 1;
        });

        $export = $this->get(route('admin.dashboard.export', ['period' => 'hari_ini']));
        $export->assertDownload('laporan-bengkel.csv');
        $this->assertStringStartsWith("\xEF\xBB\xBF", $export->streamedContent());
        $this->assertStringContainsString('80000', $export->streamedContent());
    }

    public function test_booking_tabs_show_reviews_and_customer_search_includes_vehicle_data(): void
    {
        [$admin, $booking] = $this->makeBooking();
        Review::create(['booking_id' => $booking->id, 'user_id' => $booking->user_id, 'rating' => 4, 'comment' => 'Cepat']);
        $this->actingAs($admin);

        $this->get(route('admin.bookings.index', ['status' => BookingStatus::Menunggu->value]))
            ->assertOk()
            ->assertSee('4/5')
            ->assertSee('Semua');
        $this->get(route('admin.bookings.show', $booking))
            ->assertOk()
            ->assertSee('Ulasan Customer')
            ->assertSee('Cepat');
        $this->get(route('admin.page', ['page' => 'customers', 'q' => 'B1234ABC']))
            ->assertOk()
            ->assertSee('Pelanggan Uji')
            ->assertSee('B 1234 ABC');
    }

    public function test_customer_detail_page_opens_and_the_account_can_be_deleted(): void
    {
        [$admin, $booking] = $this->makeBooking();
        $customer = $booking->user;
        $this->actingAs($admin);

        $this->get(route('admin.customers.show', $customer))
            ->assertOk()
            ->assertSee('Pelanggan Uji')
            ->assertSee('B 1234 ABC')
            ->assertSee('Hapus akun');

        $this->delete(route('admin.customers.destroy', $customer))
            ->assertRedirect(route('admin.page', ['page' => 'customers']))
            ->assertSessionHas('success');

        $this->assertDatabaseMissing('users', ['id' => $customer->id]);
        $this->assertDatabaseMissing('vehicles', ['user_id' => $customer->id]);
        $this->assertDatabaseMissing('bookings', ['user_id' => $customer->id]);
        $this->assertDatabaseHas('users', ['id' => $admin->id]);
    }

    public function test_admin_accounts_cannot_be_deleted_from_the_customer_page(): void
    {
        [$admin] = $this->makeBooking();

        $this->actingAs($admin)
            ->delete(route('admin.customers.destroy', $admin))
            ->assertNotFound();

        $this->assertDatabaseHas('users', ['id' => $admin->id]);
    }

    public function test_new_booking_for_a_future_schedule_counts_as_an_incoming_booking(): void
    {
        [$admin, $booking] = $this->makeBooking();
        $booking->update(['scheduled_date' => today()->addDays(10)]);

        $response = $this->actingAs($admin)->get(route('admin.dashboard', ['period' => 'hari_ini']));

        $response->assertOk()->assertViewHas('stats', fn (array $stats): bool => $stats['waiting'] === 1 && $stats['total'] === 1);
        $response->assertViewHas('serviceTotals', fn ($rows): bool => (int) $rows->first()->total === 1 && (int) $rows->first()->selesai === 0);
        $response->assertViewHas('schedule', fn ($rows): bool => $rows->isEmpty());
    }

    public function test_completed_booking_counts_on_the_day_it_finished_even_if_scheduled_earlier(): void
    {
        [$admin, $booking] = $this->makeBooking();
        Booking::whereKey($booking->id)->update(['created_at' => now()->subDays(20)]);
        $booking->update([
            'scheduled_date' => today()->subDays(20),
            'status' => BookingStatus::Selesai->value,
            'final_total' => 90000,
            'completed_at' => now(),
        ]);

        $response = $this->actingAs($admin)->get(route('admin.dashboard', ['period' => 'hari_ini']));

        $response->assertOk()->assertViewHas('stats', fn (array $stats): bool => $stats['completed'] === 1
            && $stats['revenue'] === 90000
            && $stats['total'] === 0);
    }

    public function test_today_schedule_uses_the_current_date_and_includes_waiting_bookings(): void
    {
        [$admin, $booking] = $this->makeBooking();
        $this->createBookingFor($booking->user, ['scheduled_time' => '13:00']);
        $tomorrow = $this->createBookingFor($booking->user, ['scheduled_date' => today()->addDay()]);
        $this->createBookingFor($booking->user, [
            'scheduled_time' => '14:00',
            'status' => BookingStatus::Dibatalkan->value,
            'cancel_reason' => 'Uji',
            'cancelled_at' => now(),
        ]);

        $response = $this->actingAs($admin)->get(route('admin.dashboard', ['period' => 'hari_ini']));

        $response->assertOk()->assertViewHas('schedule', fn ($rows): bool => $rows->count() === 2
            && $rows->pluck('id')->doesntContain($tomorrow->id));
    }
    private function createBookingFor(User $customer, array $attributes = []): Booking
    {
        $vehicle = Vehicle::query()->where('user_id', $customer->id)->firstOrFail();
        $service = Service::query()->firstOrFail();

        return Booking::create(array_merge([
            'booking_code' => 'SB-'.now()->format('Ymd').'-'.str_pad((string) (Booking::query()->count() + 1), 3, '0', STR_PAD_LEFT),
            'user_id' => $customer->id,
            'vehicle_id' => $vehicle->id,
            'vehicle_snapshot' => ['brand' => $vehicle->brand, 'model' => $vehicle->model, 'year' => $vehicle->year, 'plate' => $vehicle->license_plate, 'category' => $vehicle->category],
            'service_id' => $service->id,
            'service_name' => $service->name,
            'scheduled_date' => today(),
            'scheduled_time' => '11:00',
            'normal_price' => 65000,
            'discount_amount' => 0,
            'estimated_total' => 65000,
            'status' => BookingStatus::Menunggu->value,
        ], $attributes));
    }
    private function makeBooking(): array
    {
        $admin = User::create(['name' => 'Admin Uji', 'email' => 'admin@example.com', 'password' => 'password', 'role' => 'admin']);
        $customer = User::create(['name' => 'Pelanggan Uji', 'email' => 'customer@example.com', 'password' => 'password', 'role' => 'customer']);
        $vehicle = Vehicle::create(['user_id' => $customer->id, 'brand' => 'Honda', 'model' => 'Vario', 'year' => 2022, 'license_plate' => 'B 1234 ABC', 'plate_normalized' => 'B1234ABC', 'category' => 'motor']);
        $service = Service::create(['name' => 'Servis Berkala', 'vehicle_category' => 'motor', 'price' => 65000, 'is_active' => true, 'sort_order' => 1]);
        $booking = Booking::create([
            'booking_code' => 'SB-20261116-001', 'user_id' => $customer->id, 'vehicle_id' => $vehicle->id,
            'vehicle_snapshot' => ['brand' => 'Honda', 'model' => 'Vario', 'year' => 2022, 'plate' => 'B 1234 ABC', 'category' => 'motor'],
            'service_id' => $service->id, 'service_name' => $service->name, 'scheduled_date' => today(), 'scheduled_time' => '10:00',
            'normal_price' => 65000, 'discount_amount' => 0, 'estimated_total' => 65000, 'status' => 'menunggu',
        ]);

        return [$admin, $booking];
    }
}
