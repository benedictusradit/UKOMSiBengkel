<?php

namespace Tests\Feature;

use App\Enums\BookingStatus;
use App\Models\Booking;
use App\Models\BookingPayment;
use App\Models\Service;
use App\Models\User;
use App\Models\Vehicle;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Tests\TestCase;

class TransactionAdminTest extends TestCase
{
    use RefreshDatabase;

    public function test_transaction_page_requires_an_admin_account(): void
    {
        $this->get(route('admin.transactions.index'))->assertRedirect(route('admin.login'));

        $customer = $this->customer();
        $this->actingAs($customer)->get(route('admin.transactions.index'))->assertForbidden();
    }

    public function test_pay_later_booking_is_listed_as_unpaid_with_its_bill(): void
    {
        [$admin, $booking] = $this->booking();

        $response = $this->actingAs($admin)->get(route('admin.transactions.index'));

        $response->assertOk()
            ->assertSee($booking->booking_code)
            ->assertSee('Belum dibayar')
            ->assertSee('Customer memilih bayar nanti')
            ->assertViewHas('summary', fn (array $summary): bool => $summary['total'] === 1
                && $summary['unpaid'] === 1
                && $summary['bill'] === 65000);
    }

    public function test_paid_booking_is_listed_as_paid_and_excluded_from_the_unpaid_filter(): void
    {
        [$admin, $booking] = $this->booking();
        $this->payment($booking, ['status' => 'paid', 'channel' => 'QRIS', 'paid_at' => now()]);

        $response = $this->actingAs($admin)->get(route('admin.transactions.index'));

        $response->assertOk()
            ->assertSee('Lunas')
            ->assertSee('QRIS')
            ->assertSee('SB-ORDER-'.$booking->id)
            ->assertViewHas('summary', fn (array $summary): bool => $summary['paid'] === 1
                && $summary['unpaid'] === 0
                && $summary['paid_amount'] === 65000);

        $this->actingAs($admin)->get(route('admin.transactions.index', ['status' => 'belum_bayar']))
            ->assertDontSee($booking->booking_code);
        $this->actingAs($admin)->get(route('admin.transactions.index', ['status' => 'lunas']))
            ->assertSee($booking->booking_code);
    }

    public function test_pending_and_expired_payments_are_grouped_into_the_right_tabs(): void
    {
        [$admin, $pending] = $this->booking();
        $this->payment($pending, ['status' => 'pending', 'channel' => 'BCA_VA', 'expires_at' => now()->addMinutes(20)]);

        [$admin2, $expired] = $this->booking(2);
        $this->payment($expired, ['status' => 'pending', 'channel' => 'GOPAY', 'expires_at' => now()->subHour()]);

        $response = $this->actingAs($admin)->get(route('admin.transactions.index'));

        $response->assertOk()->assertViewHas('counts', fn (array $counts): bool => $counts['semua'] === 2
            && $counts['menunggu'] === 1
            && $counts['gagal'] === 1
            && $counts['belum_bayar'] === 0);

        $this->actingAs($admin)->get(route('admin.transactions.index', ['status' => 'menunggu']))
            ->assertSee($pending->booking_code)
            ->assertDontSee($expired->booking_code);

        $this->actingAs($admin)->get(route('admin.transactions.index', ['status' => 'gagal']))
            ->assertSee($expired->booking_code)
            ->assertDontSee($pending->booking_code);
    }

    public function test_cancelled_booking_without_payment_is_not_counted_as_a_transaction(): void
    {
        [$admin, $booking] = $this->booking();
        $booking->update(['status' => BookingStatus::Dibatalkan->value, 'cancelled_at' => now(), 'cancelled_by' => 'customer', 'cancel_reason' => 'Uji']);

        $this->actingAs($admin)->get(route('admin.transactions.index'))
            ->assertOk()
            ->assertDontSee($booking->booking_code)
            ->assertViewHas('summary', fn (array $summary): bool => $summary['total'] === 0);
    }

    public function test_transaction_export_contains_the_filtered_rows(): void
    {
        [$admin, $booking] = $this->booking();

        $response = $this->actingAs($admin)->get(route('admin.transactions.export'));

        $response->assertOk();
        $csv = $response->streamedContent();
        $this->assertStringContainsString('Kode Booking', $csv);
        $this->assertStringContainsString($booking->booking_code, $csv);
        $this->assertStringContainsString('Belum dibayar', $csv);
    }

    private function customer(): User
    {
        return User::create(['name' => 'Pelanggan Uji', 'email' => 'customer@example.com', 'password' => 'password', 'role' => 'customer']);
    }

    private function booking(int $index = 1): array
    {
        $admin = User::firstOrCreate(
            ['email' => 'admin@example.com'],
            ['name' => 'Admin Uji', 'password' => 'password', 'role' => 'admin']
        );
        $customer = $index === 1 ? $this->customer() : User::create(['name' => 'Pelanggan '.$index, 'email' => 'customer'.$index.'@example.com', 'password' => 'password', 'role' => 'customer']);
        $vehicle = Vehicle::create(['user_id' => $customer->id, 'brand' => 'Honda', 'model' => 'Vario', 'year' => 2022, 'license_plate' => 'B 1234 ABC', 'plate_normalized' => 'B1234ABC', 'category' => 'motor']);
        $service = Service::firstOrCreate(
            ['name' => 'Servis Berkala'],
            ['vehicle_category' => 'motor', 'price' => 65000, 'is_active' => true, 'sort_order' => 1]
        );

        $booking = Booking::create([
            'booking_code' => 'SB-20261130-00'.$index,
            'user_id' => $customer->id,
            'vehicle_id' => $vehicle->id,
            'vehicle_snapshot' => ['brand' => 'Honda', 'model' => 'Vario', 'year' => 2022, 'plate' => 'B 1234 ABC', 'category' => 'motor'],
            'service_id' => $service->id,
            'service_name' => $service->name,
            'scheduled_date' => today()->toDateString(),
            'scheduled_time' => '10:00',
            'normal_price' => 65000,
            'discount_amount' => 0,
            'estimated_total' => 65000,
            'status' => BookingStatus::Menunggu->value,
        ]);

        return [$admin, $booking];
    }

    private function payment(Booking $booking, array $attributes = []): BookingPayment
    {
        return BookingPayment::create(array_merge([
            'booking_id' => $booking->id,
            'order_id' => 'SB-ORDER-'.$booking->id,
            'transaction_id' => 'TRX-'.$booking->id,
            'channel' => 'QRIS',
            'status' => 'pending',
            'amount' => 65000,
            'expires_at' => now()->addMinutes(30),
        ], $attributes));
    }
}
