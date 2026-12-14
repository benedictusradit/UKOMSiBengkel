<?php

namespace Tests\Feature;

use App\Models\Booking;
use App\Models\BookingPayment;
use App\Models\User;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Http\Client\Request;
use Illuminate\Support\Facades\Http;
use Laravel\Sanctum\Sanctum;
use Tests\TestCase;

class PaymentApiTest extends TestCase
{
    use RefreshDatabase;

    private function booking(User $user, array $attributes = []): Booking
    {
        return Booking::create(array_merge([
            'booking_code' => 'SB-TEST-100',
            'user_id' => $user->id,
            'vehicle_snapshot' => [],
            'service_name' => 'Servis',
            'scheduled_date' => now()->addDay()->toDateString(),
            'scheduled_time' => '08:00',
            'normal_price' => 150000,
            'discount_amount' => 25000,
            'estimated_total' => 125000,
            'status' => 'menunggu',
        ], $attributes));
    }

    private function midtransConfig(array $channels): void
    {
        config([
            'services.midtrans.server_key' => 'SB-test-server-key',
            'services.midtrans.base_url' => 'https://app.sandbox.midtrans.com',
            'services.midtrans.api_base_url' => 'https://api.sandbox.midtrans.com',
            'services.midtrans.active_channels' => $channels,
        ]);
    }

    public function test_create_qris_payment_charges_core_api_and_returns_qr_detail(): void
    {
        $user = User::factory()->create(['role' => 'customer']);
        $booking = $this->booking($user);
        Sanctum::actingAs($user);
        $this->midtransConfig(['QRIS']);
        Http::fake([
            'https://api.sandbox.midtrans.com/v2/charge' => Http::response([
                'status_code' => '201',
                'status_message' => 'QRIS transaction is created',
                'transaction_id' => 'qris-transaction',
                'gross_amount' => '125000.00',
                'payment_type' => 'qris',
                'transaction_status' => 'pending',
                'acquirer' => 'gopay',
                'actions' => [[
                    'name' => 'generate-qr-code',
                    'method' => 'GET',
                    'url' => 'https://api.sandbox.midtrans.com/v2/qris/qris-transaction/qr-code',
                ]],
            ], 201),
        ]);

        $this->postJson('/api/bookings/'.$booking->id.'/payments', [
            'preferred_channel' => 'QRIS',
            'amount' => 1,
        ])->assertCreated()
            ->assertJsonPath('data.amount', 125000)
            ->assertJsonPath('data.method', 'QRIS')
            ->assertJsonPath('data.status', 'pending')
            ->assertJsonPath('data.redirect_url', null)
            ->assertJsonPath('data.payment_detail.type', 'qris')
            ->assertJsonPath(
                'data.payment_detail.qr_image_url',
                'https://api.sandbox.midtrans.com/v2/qris/qris-transaction/qr-code'
            );

        $this->assertDatabaseHas('booking_payments', [
            'booking_id' => $booking->id,
            'amount' => 125000,
            'channel' => 'QRIS',
            'status' => 'pending',
            'redirect_url' => null,
        ]);
        Http::assertSent(fn (Request $request) => $request->url() === 'https://api.sandbox.midtrans.com/v2/charge'
            && $request['payment_type'] === 'qris'
            && $request['transaction_details']['gross_amount'] === 125000
            && $request['custom_expiry']['expiry_duration'] === 30
            && $request['custom_expiry']['unit'] === 'minute'
        );
    }

    public function test_create_virtual_account_payment_returns_va_number(): void
    {
        $user = User::factory()->create(['role' => 'customer']);
        $booking = $this->booking($user);
        Sanctum::actingAs($user);
        $this->midtransConfig(['BCA_VA']);
        Http::fake([
            'https://api.sandbox.midtrans.com/v2/charge' => Http::response([
                'status_code' => '201',
                'status_message' => 'Success, Bank Transfer transaction is created',
                'transaction_id' => 'va-transaction',
                'gross_amount' => '125000.00',
                'payment_type' => 'bank_transfer',
                'transaction_status' => 'pending',
                'va_numbers' => [['bank' => 'bca', 'va_number' => '812785002530231']],
            ], 201),
        ]);

        $this->postJson('/api/bookings/'.$booking->id.'/payments', [
            'preferred_channel' => 'BCA_VA',
        ])->assertCreated()
            ->assertJsonPath('data.redirect_url', null)
            ->assertJsonPath('data.payment_detail.type', 'va')
            ->assertJsonPath('data.payment_detail.bank', 'bca')
            ->assertJsonPath('data.payment_detail.va_number', '812785002530231');

        Http::assertSent(fn (Request $request) => $request['payment_type'] === 'bank_transfer'
            && $request['bank_transfer']['bank'] === 'bca'
        );
    }

    public function test_core_api_rejection_surfaces_midtrans_message(): void
    {
        $user = User::factory()->create(['role' => 'customer']);
        $booking = $this->booking($user);
        Sanctum::actingAs($user);
        $this->midtransConfig(['QRIS']);
        Http::fake([
            'https://api.sandbox.midtrans.com/v2/charge' => Http::response([
                'status_code' => '402',
                'status_message' => 'Payment channel is not activated.',
            ], 402),
        ]);

        $this->postJson('/api/bookings/'.$booking->id.'/payments', [
            'preferred_channel' => 'QRIS',
        ])->assertStatus(422)
            ->assertJsonPath('message', 'Payment channel is not activated.');

        $this->assertDatabaseCount('booking_payments', 0);
    }

    public function test_snap_channel_uses_server_booking_amount_and_selected_channel(): void
    {
        $user = User::factory()->create(['role' => 'customer']);
        $booking = $this->booking($user);
        Sanctum::actingAs($user);
        $this->midtransConfig(['GOPAY']);
        Http::fake([
            'https://app.sandbox.midtrans.com/snap/v1/transactions' => Http::response([
                'token' => 'snap-token-for-test',
                'redirect_url' => 'https://app.sandbox.midtrans.com/snap/v2/vtweb/test-token',
            ], 201),
        ]);

        $this->postJson('/api/bookings/'.$booking->id.'/payments', [
            'preferred_channel' => 'GOPAY',
            'amount' => 1,
        ])->assertCreated()
            ->assertJsonPath('data.amount', 125000)
            ->assertJsonPath('data.method', 'GOPAY')
            ->assertJsonPath('data.status', 'pending')
            ->assertJsonPath('data.payment_detail', null)
            ->assertJsonPath('data.redirect_url', 'https://app.sandbox.midtrans.com/snap/v2/vtweb/test-token');

        $this->assertDatabaseHas('booking_payments', [
            'booking_id' => $booking->id,
            'amount' => 125000,
            'channel' => 'GOPAY',
            'status' => 'pending',
        ]);
        Http::assertSent(fn (Request $request) => $request->url() === 'https://app.sandbox.midtrans.com/snap/v1/transactions'
            && $request['transaction_details']['gross_amount'] === 125000
            && $request['enabled_payments'] === ['gopay']
        );
    }

    public function test_shopeepay_payment_returns_in_app_deeplink(): void
    {
        $user = User::factory()->create(['role' => 'customer']);
        $booking = $this->booking($user);
        Sanctum::actingAs($user);
        $this->midtransConfig(['SHOPEEPAY']);
        Http::fake([
            'https://api.sandbox.midtrans.com/v2/charge' => Http::response([
                'status_code' => '201',
                'status_message' => 'Shopeepay transaction is created',
                'transaction_id' => 'shopeepay-transaction',
                'gross_amount' => '125000.00',
                'payment_type' => 'shopeepay',
                'transaction_status' => 'pending',
                'expiry_time' => '2026-12-01 10:00:00',
                'actions' => [[
                    'name' => 'deeplink-redirect',
                    'method' => 'GET',
                    'url' => 'https://simulator.sandbox.midtrans.com/shopeepay/deeplink/abc',
                ]],
            ], 201),
        ]);

        $this->postJson('/api/bookings/'.$booking->id.'/payments', [
            'preferred_channel' => 'SHOPEEPAY',
        ])->assertCreated()
            ->assertJsonPath('data.redirect_url', null)
            ->assertJsonPath('data.payment_detail.type', 'shopeepay')
            ->assertJsonPath('data.payment_detail.deeplink', 'https://simulator.sandbox.midtrans.com/shopeepay/deeplink/abc');

        Http::assertSent(fn (Request $request) => $request['payment_type'] === 'shopeepay'
            && str_starts_with((string) $request['shopeepay']['callback_url'], 'http')
        );
    }

    public function test_shopeepay_without_deeplink_is_rejected(): void
    {
        $user = User::factory()->create(['role' => 'customer']);
        $booking = $this->booking($user);
        Sanctum::actingAs($user);
        $this->midtransConfig(['SHOPEEPAY']);
        Http::fake([
            'https://api.sandbox.midtrans.com/v2/charge' => Http::response([
                'status_code' => '201',
                'status_message' => 'Shopeepay transaction is created',
                'gross_amount' => '125000.00',
                'payment_type' => 'shopeepay',
                'transaction_status' => 'pending',
                'actions' => [],
            ], 201),
        ]);

        $this->postJson('/api/bookings/'.$booking->id.'/payments', [
            'preferred_channel' => 'SHOPEEPAY',
        ])->assertStatus(422)
            ->assertJsonPath('message', 'Midtrans tidak mengirim tautan pembayaran ShopeePay.');

        $this->assertDatabaseCount('booking_payments', 0);
    }

    public function test_dana_channel_uses_snap_enabled_payments(): void
    {
        $user = User::factory()->create(['role' => 'customer']);
        $booking = $this->booking($user);
        Sanctum::actingAs($user);
        $this->midtransConfig(['OVO', 'DANA']);
        Http::fake([
            'https://app.sandbox.midtrans.com/snap/v1/transactions' => Http::response([
                'token' => 'snap-token-dana',
                'redirect_url' => 'https://app.sandbox.midtrans.com/snap/v4/redirection/snap-token-dana',
            ], 201),
        ]);

        $this->postJson('/api/bookings/'.$booking->id.'/payments', [
            'preferred_channel' => 'DANA',
        ])->assertCreated()
            ->assertJsonPath('data.method', 'DANA')
            ->assertJsonPath('data.payment_detail', null)
            ->assertJsonPath('data.redirect_url', 'https://app.sandbox.midtrans.com/snap/v4/redirection/snap-token-dana');

        Http::assertSent(fn (Request $request) => $request['enabled_payments'] === ['dana']);
    }

    public function test_create_permata_payment_returns_permata_va_number(): void
    {
        $user = User::factory()->create(['role' => 'customer']);
        $booking = $this->booking($user);
        Sanctum::actingAs($user);
        $this->midtransConfig(['PERMATA_VA']);
        Http::fake([
            'https://api.sandbox.midtrans.com/v2/charge' => Http::response([
                'status_code' => '201',
                'status_message' => 'Success, PERMATA VA transaction is successful',
                'transaction_id' => 'permata-transaction',
                'gross_amount' => '125000.00',
                'payment_type' => 'bank_transfer',
                'transaction_status' => 'pending',
                'permata_va_number' => '3770070101395420',
            ], 201),
        ]);

        $this->postJson('/api/bookings/'.$booking->id.'/payments', [
            'preferred_channel' => 'PERMATA_VA',
        ])->assertCreated()
            ->assertJsonPath('data.redirect_url', null)
            ->assertJsonPath('data.payment_detail.type', 'va')
            ->assertJsonPath('data.payment_detail.bank', 'permata')
            ->assertJsonPath('data.payment_detail.va_number', '3770070101395420');

        Http::assertSent(fn (Request $request) => $request['payment_type'] === 'bank_transfer'
            && $request['bank_transfer']['bank'] === 'permata'
        );
    }

    public function test_notification_requires_a_valid_signature_and_updates_payment_status(): void
    {
        $user = User::factory()->create(['role' => 'customer']);
        $booking = $this->booking($user);
        $payment = BookingPayment::create([
            'booking_id' => $booking->id,
            'order_id' => 'SB-test-order',
            'channel' => 'QRIS',
            'status' => 'pending',
            'amount' => 125000,
        ]);
        $serverKey = 'SB-test-server-key';
        config(['services.midtrans.server_key' => $serverKey]);
        $notification = [
            'order_id' => $payment->order_id,
            'status_code' => '200',
            'gross_amount' => '125000.00',
            'transaction_status' => 'settlement',
            'transaction_id' => 'midtrans-transaction',
        ];
        $notification['signature_key'] = hash(
            'sha512',
            $notification['order_id'].$notification['status_code'].$notification['gross_amount'].$serverKey
        );

        $this->postJson('/api/payments/midtrans/notification', $notification)
            ->assertOk();

        $this->assertDatabaseHas('booking_payments', [
            'id' => $payment->id,
            'status' => 'paid',
            'transaction_id' => 'midtrans-transaction',
        ]);
    }

    public function test_customer_cannot_create_payment_for_another_customers_booking(): void
    {
        $owner = User::factory()->create(['role' => 'customer']);
        $other = User::factory()->create(['role' => 'customer']);
        $booking = $this->booking($owner);
        Sanctum::actingAs($other);
        Http::fake();

        $this->postJson('/api/bookings/'.$booking->id.'/payments', [
            'preferred_channel' => 'QRIS',
        ])->assertForbidden();

        Http::assertNothingSent();
    }

    public function test_payment_status_is_checked_on_the_midtrans_api_host(): void
    {
        $user = User::factory()->create(['role' => 'customer']);
        $booking = $this->booking($user);
        $payment = BookingPayment::create([
            'booking_id' => $booking->id,
            'order_id' => 'SB-pending-order',
            'channel' => 'QRIS',
            'status' => 'pending',
            'amount' => 125000,
            'expires_at' => now()->addMinutes(30),
        ]);
        Sanctum::actingAs($user);
        config([
            'services.midtrans.server_key' => 'SB-test-server-key',
            'services.midtrans.api_base_url' => 'https://api.sandbox.midtrans.com',
        ]);
        Http::fake([
            'https://api.sandbox.midtrans.com/v2/SB-pending-order/status' => Http::response([
                'order_id' => 'SB-pending-order',
                'transaction_status' => 'pending',
                'status_code' => '201',
                'gross_amount' => '125000.00',
            ]),
        ]);

        $this->getJson('/api/bookings/'.$booking->id.'/payments')
            ->assertOk()
            ->assertJsonPath('data.status', 'pending');

        Http::assertSent(fn (Request $request) => $request->url() === 'https://api.sandbox.midtrans.com/v2/SB-pending-order/status'
        );
    }

    public function test_status_query_marks_booking_paid_after_midtrans_settlement(): void
    {
        $user = User::factory()->create(['role' => 'customer']);
        $booking = $this->booking($user);
        $payment = BookingPayment::create([
            'booking_id' => $booking->id,
            'order_id' => 'SB-settled-order',
            'channel' => 'QRIS',
            'status' => 'pending',
            'amount' => 125000,
            'expires_at' => now()->addMinutes(30),
        ]);
        Sanctum::actingAs($user);
        config([
            'services.midtrans.server_key' => 'SB-test-server-key',
            'services.midtrans.api_base_url' => 'https://api.sandbox.midtrans.com',
        ]);
        Http::fake([
            'https://api.sandbox.midtrans.com/v2/SB-settled-order/status' => Http::response([
                'order_id' => 'SB-settled-order',
                'transaction_status' => 'settlement',
                'status_code' => '200',
                'gross_amount' => '125000.00',
                'transaction_id' => 'midtrans-settled-transaction',
            ]),
        ]);

        $this->getJson('/api/bookings/'.$booking->id.'/payments')
            ->assertOk()
            ->assertJsonPath('data.status', 'paid');

        $this->assertDatabaseHas('booking_payments', [
            'id' => $payment->id,
            'status' => 'paid',
            'transaction_id' => 'midtrans-settled-transaction',
        ]);
    }

    public function test_create_alfamart_payment_returns_store_payment_code(): void
    {
        $user = User::factory()->create(['role' => 'customer']);
        $booking = $this->booking($user);
        Sanctum::actingAs($user);
        $this->midtransConfig(['ALFAMART']);
        Http::fake([
            'https://api.sandbox.midtrans.com/v2/charge' => Http::response([
                'status_code' => '201',
                'status_message' => 'Success, cstore transaction is created',
                'transaction_id' => 'alfamart-transaction',
                'gross_amount' => '125000.00',
                'payment_type' => 'cstore',
                'transaction_status' => 'pending',
                'store' => 'alfamart',
                'payment_code' => '1234567890123456',
            ], 201),
        ]);

        $this->postJson('/api/bookings/'.$booking->id.'/payments', [
            'preferred_channel' => 'ALFAMART',
        ])->assertCreated()
            ->assertJsonPath('data.method', 'ALFAMART')
            ->assertJsonPath('data.redirect_url', null)
            ->assertJsonPath('data.payment_detail.type', 'cstore')
            ->assertJsonPath('data.payment_detail.store', 'alfamart')
            ->assertJsonPath('data.payment_detail.payment_code', '1234567890123456');

        Http::assertSent(fn (Request $request) => $request->url() === 'https://api.sandbox.midtrans.com/v2/charge'
            && $request['payment_type'] === 'cstore'
            && $request['cstore']['store'] === 'alfamart'
        );
    }

    public function test_create_indomaret_payment_uses_indomaret_store(): void
    {
        $user = User::factory()->create(['role' => 'customer']);
        $booking = $this->booking($user);
        Sanctum::actingAs($user);
        $this->midtransConfig(['INDOMARET']);
        Http::fake([
            'https://api.sandbox.midtrans.com/v2/charge' => Http::response([
                'status_code' => '201',
                'status_message' => 'Success, cstore transaction is created',
                'transaction_id' => 'indomaret-transaction',
                'gross_amount' => '125000.00',
                'payment_type' => 'cstore',
                'transaction_status' => 'pending',
                'store' => 'indomaret',
                'payment_code' => '8765432109876543',
            ], 201),
        ]);

        $this->postJson('/api/bookings/'.$booking->id.'/payments', [
            'preferred_channel' => 'INDOMARET',
        ])->assertCreated()
            ->assertJsonPath('data.payment_detail.type', 'cstore')
            ->assertJsonPath('data.payment_detail.store', 'indomaret')
            ->assertJsonPath('data.payment_detail.payment_code', '8765432109876543');

        Http::assertSent(fn (Request $request) => $request['payment_type'] === 'cstore'
            && $request['cstore']['store'] === 'indomaret'
        );
    }

    public function test_gerai_channels_are_listed_alongside_the_existing_channels(): void
    {
        Sanctum::actingAs(User::factory()->create(['role' => 'customer']));
        $this->midtransConfig([
            'QRIS', 'BCA_VA', 'BNI_VA', 'BRI_VA', 'PERMATA_VA', 'MANDIRI_VA',
            'GOPAY', 'OVO', 'DANA', 'ALFAMART', 'INDOMARET',
        ]);

        $this->getJson('/api/payments/options')
            ->assertOk()
            ->assertJsonPath('data', [
                'QRIS', 'BCA_VA', 'BNI_VA', 'BRI_VA', 'PERMATA_VA', 'MANDIRI_VA',
                'GOPAY', 'OVO', 'DANA', 'ALFAMART', 'INDOMARET',
            ]);
    }
}
