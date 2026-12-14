<?php

namespace Tests\Feature;

use App\Enums\BookingStatus;
use App\Mail\EmailVerificationOtpMail;
use App\Models\Booking;
use App\Models\Promo;
use App\Models\Review;
use App\Models\Service;
use App\Models\Setting;
use App\Models\User;
use App\Models\Vehicle;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\Hash;
use Illuminate\Support\Facades\Http;
use Illuminate\Support\Facades\Mail;
use Laravel\Sanctum\Sanctum;
use Tests\TestCase;

class ApiFlowTest extends TestCase
{
    use RefreshDatabase;

    protected function setUp(): void
    {
        parent::setUp();
        Setting::updateOrCreate(['key' => 'slot_capacity'], ['value' => '3']);
        Setting::updateOrCreate(['key' => 'slot_interval_minutes'], ['value' => '60']);
        Setting::updateOrCreate(['key' => 'booking_max_days_ahead'], ['value' => '14']);
        Setting::updateOrCreate(['key' => 'open_hours'], ['value' => json_encode([
            'senin' => ['buka'=>'08:00','tutup'=>'17:00','libur'=>false],
            'selasa' => ['buka'=>'08:00','tutup'=>'17:00','libur'=>false],
            'rabu' => ['buka'=>'08:00','tutup'=>'17:00','libur'=>false],
            'kamis' => ['buka'=>'08:00','tutup'=>'17:00','libur'=>false],
            'jumat' => ['buka'=>'08:00','tutup'=>'17:00','libur'=>false],
            'sabtu' => ['buka'=>'08:00','tutup'=>'17:00','libur'=>false],
            'minggu' => ['buka'=>'08:00','tutup'=>'17:00','libur'=>true],
        ])]);
    }

    private function customer(array $attributes = []): User
    {
        return User::factory()->create(array_merge(['role'=>'customer','password'=>Hash::make('Password123!')], $attributes));
    }

    private function vehicle(User $user, array $attributes = []): Vehicle
    {
        return Vehicle::create(array_merge([
            'user_id'=>$user->id,'brand'=>'Honda','model'=>'Vario','year'=>2024,
            'license_plate'=>'B 1234 UJI','plate_normalized'=>'B1234UJI','category'=>'motor','is_default'=>true,
        ], $attributes));
    }

    private function service(array $attributes = []): Service
    {
        return Service::create(array_merge([
            'name'=>'Ganti Oli','description'=>'Oli mesin','vehicle_category'=>'motor','price'=>100000,'is_active'=>true,'sort_order'=>1,
        ], $attributes));
    }

    public function test_register_login_and_protected_route(): void
    {
        config(['services.email_otp.enabled' => false]);
        $this->postJson('/api/auth/register', [
            'name'=>'Uji','email'=>'uji@example.test','phone'=>'0812','password'=>'Password123!','password_confirmation'=>'Password123!',
        ])->assertCreated()->assertJsonStructure(['data'=>['token','user']]);

        $this->postJson('/api/auth/login', ['email'=>'uji@example.test','password'=>'Password123!'])
            ->assertOk()->assertJsonStructure(['data'=>['token','user']]);
        $this->getJson('/api/auth/me')->assertUnauthorized();
    }

    public function test_turnstile_config_exposes_only_the_public_site_key(): void
    {
        config([
            'services.cloudflare_turnstile.site_key' => 'public-site-key',
            'services.cloudflare_turnstile.secret_key' => 'private-secret-key',
            'services.cloudflare_turnstile.hostname' => 'api.sibengkel.com',
        ]);

        $this->getJson('/api/auth/turnstile-config')
            ->assertOk()
            ->assertJsonPath('data.enabled', true)
            ->assertJsonPath('data.site_key', 'public-site-key')
            ->assertJsonPath('data.hostname', 'api.sibengkel.com')
            ->assertJsonMissingPath('data.secret_key');
    }

    public function test_registration_requires_a_valid_turnstile_token_when_configured(): void
    {
        config([
            'services.email_otp.enabled' => false,
            'services.cloudflare_turnstile.site_key' => 'public-site-key',
            'services.cloudflare_turnstile.secret_key' => 'private-secret-key',
        ]);
        Http::fake([
            'https://challenges.cloudflare.com/turnstile/v0/siteverify' => Http::response(['success' => true]),
        ]);
        $registration = [
            'name' => 'Turnstile User',
            'email' => 'turnstile@example.test',
            'phone' => '0812',
            'password' => 'Password123!',
            'password_confirmation' => 'Password123!',
        ];

        $this->postJson('/api/auth/register', $registration)
            ->assertUnprocessable()
            ->assertJsonValidationErrors('captcha_token');

        $this->postJson('/api/auth/register', $registration + ['captcha_token' => 'valid-turnstile-token'])
            ->assertCreated();

        Http::assertSent(fn ($request) => $request->url() === 'https://challenges.cloudflare.com/turnstile/v0/siteverify'
            && $request['secret'] === 'private-secret-key'
            && $request['response'] === 'valid-turnstile-token');
    }

    public function test_registration_rejects_a_turnstile_token_cloudflare_does_not_verify(): void
    {
        config([
            'services.email_otp.enabled' => false,
            'services.cloudflare_turnstile.site_key' => 'public-site-key',
            'services.cloudflare_turnstile.secret_key' => 'private-secret-key',
        ]);
        Http::fake([
            'https://challenges.cloudflare.com/turnstile/v0/siteverify' => Http::response([
                'success' => false,
                'error-codes' => ['invalid-input-response'],
            ]),
        ]);

        $this->postJson('/api/auth/register', [
            'name' => 'Rejected Token',
            'email' => 'rejected@example.test',
            'phone' => '0812',
            'password' => 'Password123!',
            'password_confirmation' => 'Password123!',
            'captcha_token' => 'invalid-turnstile-token',
        ])->assertUnprocessable()->assertJsonValidationErrors('captcha_token');

        $this->assertDatabaseMissing('users', ['email' => 'rejected@example.test']);
    }

    public function test_login_rejects_a_turnstile_token_cloudflare_does_not_verify(): void
    {
        config([
            'services.cloudflare_turnstile.site_key' => 'public-site-key',
            'services.cloudflare_turnstile.secret_key' => 'private-secret-key',
        ]);
        Http::fake([
            'https://challenges.cloudflare.com/turnstile/v0/siteverify' => Http::response([
                'success' => false,
                'error-codes' => ['invalid-input-response'],
            ]),
        ]);

        $this->postJson('/api/auth/login', [
            'email' => 'login@example.test',
            'password' => 'Password123!',
            'captcha_token' => 'invalid-turnstile-token',
        ])->assertUnprocessable()->assertJsonValidationErrors('captcha_token');
    }

    public function test_registration_requires_email_otp_and_verification_issues_a_token(): void
    {
        config(['services.email_otp.enabled' => true]);
        Mail::fake();

        $this->postJson('/api/auth/register', [
            'name'=>'OTP User','email'=>'otp@example.test','phone'=>'0812',
            'password'=>'Password123!','password_confirmation'=>'Password123!',
        ])->assertAccepted()->assertJsonPath('data.otp_required', true);

        $user = User::where('email', 'otp@example.test')->firstOrFail();
        $this->assertNull($user->email_verified_at);
        $this->assertDatabaseHas('email_verification_otps', ['user_id' => $user->id]);
        $this->postJson('/api/auth/login', ['email'=>'otp@example.test','password'=>'Password123!'])
            ->assertUnprocessable()
            ->assertJsonValidationErrors('email');

        $sentCode = null;
        Mail::assertSent(EmailVerificationOtpMail::class, function (EmailVerificationOtpMail $mail) use (&$sentCode) {
            $sentCode = $mail->code;
            return preg_match('/^\d{6}$/', $mail->code) === 1;
        });

        $wrongCode = $sentCode === '000000' ? '000001' : '000000';
        $this->postJson('/api/auth/verify-email', ['email'=>'otp@example.test','code'=>$wrongCode])
            ->assertUnprocessable()
            ->assertJsonValidationErrors('code');

        $this->postJson('/api/auth/verify-email', ['email'=>'otp@example.test','code'=>$sentCode])
            ->assertOk()
            ->assertJsonStructure(['data'=>['token','user']]);
        $this->assertNotNull($user->fresh()->email_verified_at);
        $this->assertDatabaseMissing('email_verification_otps', ['user_id' => $user->id]);
    }

    public function test_unverified_registration_can_resend_otp_after_cooldown(): void
    {
        config(['services.email_otp.enabled' => true]);
        Mail::fake();

        $this->postJson('/api/auth/register', [
            'name'=>'Resend User','email'=>'resend@example.test','phone'=>'0812',
            'password'=>'Password123!','password_confirmation'=>'Password123!',
        ])->assertAccepted();

        $this->postJson('/api/auth/resend-email-otp', ['email'=>'resend@example.test'])
            ->assertStatus(429);

        $this->travel(61)->seconds();
        $this->postJson('/api/auth/resend-email-otp', ['email'=>'resend@example.test'])
            ->assertOk();
        Mail::assertSent(EmailVerificationOtpMail::class, 2);
    }

    public function test_retrying_an_orphaned_unverified_registration_sends_an_otp(): void
    {
        config(['services.email_otp.enabled' => true]);
        Mail::fake();
        $user = $this->customer([
            'name' => 'Pending User',
            'email' => 'pending@example.test',
            'email_verified_at' => null,
        ]);

        $this->postJson('/api/auth/register', [
            'name'=>'Pending User','email'=>'pending@example.test','phone'=>'0812',
            'password'=>'WrongPass1!','password_confirmation'=>'WrongPass1!',
        ])->assertUnprocessable()->assertJsonValidationErrors('password');

        $this->postJson('/api/auth/register', [
            'name'=>'Pending User','email'=>'pending@example.test','phone'=>'0812',
            'password'=>'Password123!','password_confirmation'=>'Password123!',
        ])->assertAccepted()->assertJsonPath('data.otp_required', true);

        $this->assertSame(1, User::where('email', 'pending@example.test')->count());
        $this->assertDatabaseHas('email_verification_otps', ['user_id' => $user->id]);
        Mail::assertSent(EmailVerificationOtpMail::class, 1);
    }

    public function test_duplicate_plate_is_rejected(): void
    {
        $user = $this->customer();
        $this->vehicle($user);
        Sanctum::actingAs($user);
        $this->postJson('/api/vehicles', [
            'brand'=>'Honda','model'=>'Vario','year'=>2024,'license_plate'=>'B-1234 UJI','category'=>'motor',
        ])->assertUnprocessable();
    }

    public function test_active_vehicle_booking_rule_and_server_price(): void
    {
        $user = $this->customer();
        $vehicle = $this->vehicle($user);
        $service = $this->service(['price'=>125000]);
        Promo::create([
            'title'=>'Diskon','code'=>'HEMAT','discount_type'=>'percent','discount_value'=>20,
            'service_id'=>$service->id,'vehicle_category'=>'motor','starts_at'=>now()->subDay(),
            'ends_at'=>now()->addDay(),'is_active'=>true,'is_featured'=>true,'is_selectable'=>true,
        ]);
        Sanctum::actingAs($user);
        $date = now('Asia/Jakarta')->addDay()->format('Y-m-d');
        $response = $this->postJson('/api/bookings', [
            'vehicle_id'=>$vehicle->id,'service_id'=>$service->id,'scheduled_date'=>$date,'scheduled_time'=>'08:00',
            'promo_code'=>'HEMAT','normal_price'=>1,'estimated_total'=>1,
        ]);
        $response->assertCreated()->assertJsonPath('data.normal_price',125000)
            ->assertJsonPath('data.discount_amount',25000)
            ->assertJsonPath('data.estimated_total',100000);

        $this->postJson('/api/bookings', [
            'vehicle_id'=>$vehicle->id,'service_id'=>$service->id,'scheduled_date'=>$date,'scheduled_time'=>'09:00',
        ])->assertStatus(422);
    }

    public function test_booking_code_counter_continues_from_the_same_service_date(): void
    {
        $other = $this->customer(['email'=>'lain@example.test']);
        $otherVehicle = $this->vehicle($other, ['license_plate'=>'B 9999 LA','plate_normalized'=>'B9999LA']);
        $service = $this->service();
        $date = now('Asia/Jakarta')->addDays(2)->format('Y-m-d');
        $dateCode = now('Asia/Jakarta')->addDays(2)->format('Ymd');

        $seeded = Booking::create([
            'booking_code'=>'SB-'.$dateCode.'-001','user_id'=>$other->id,'vehicle_id'=>$otherVehicle->id,
            'vehicle_snapshot'=>[],'service_name'=>'Ganti Oli','scheduled_date'=>$date,'scheduled_time'=>'08:00',
            'normal_price'=>100000,'discount_amount'=>0,'estimated_total'=>100000,'status'=>'selesai',
        ]);
        $seeded->forceFill(['created_at'=>now('Asia/Jakarta')->subDay(),'updated_at'=>now('Asia/Jakarta')->subDay()])->save();

        $user = $this->customer(['email'=>'baru@example.test']);
        $vehicle = $this->vehicle($user, ['license_plate'=>'B 7777 BR','plate_normalized'=>'B7777BR']);
        Sanctum::actingAs($user);

        $this->postJson('/api/bookings', [
            'vehicle_id'=>$vehicle->id,'service_id'=>$service->id,'scheduled_date'=>$date,'scheduled_time'=>'10:00',
        ])->assertCreated()
            ->assertJsonPath('data.booking_code', 'SB-'.$dateCode.'-002');
    }

    public function test_invalid_promo_is_rejected(): void
    {
        $user = $this->customer();
        $vehicle = $this->vehicle($user);
        $service = $this->service();
        Sanctum::actingAs($user);
        $this->postJson('/api/bookings/estimate', [
            'vehicle_id'=>$vehicle->id,'service_id'=>$service->id,'promo_code'=>'TIDAKADA',
        ])->assertUnprocessable();
    }

    public function test_customer_cancel_and_other_user_access_rules(): void
    {
        $owner = $this->customer();
        $other = $this->customer(['email'=>'other@example.test']);
        $vehicle = $this->vehicle($owner);
        $service = $this->service();
        $booking = Booking::create([
            'booking_code'=>'SB-TEST-001','user_id'=>$owner->id,'vehicle_id'=>$vehicle->id,'vehicle_snapshot'=>[],
            'service_id'=>$service->id,'service_name'=>$service->name,'scheduled_date'=>now()->addDay()->format('Y-m-d'),
            'scheduled_time'=>'08:00','normal_price'=>100000,'discount_amount'=>0,'estimated_total'=>100000,
            'status'=>BookingStatus::Menunggu->value,
        ]);
        Sanctum::actingAs($other);
        $this->getJson('/api/bookings/'.$booking->id)->assertForbidden();

        Sanctum::actingAs($owner);
        $this->postJson('/api/bookings/'.$booking->id.'/cancel', ['reason'=>'Berhalangan'])
            ->assertOk()->assertJsonPath('data.cancelled_by','customer');
    }

    public function test_review_only_completed_and_once(): void
    {
        $user = $this->customer();
        $vehicle = $this->vehicle($user);
        $service = $this->service();
        $booking = Booking::create([
            'booking_code'=>'SB-TEST-002','user_id'=>$user->id,'vehicle_id'=>$vehicle->id,'vehicle_snapshot'=>[],
            'service_id'=>$service->id,'service_name'=>$service->name,'scheduled_date'=>now()->subDay()->format('Y-m-d'),
            'scheduled_time'=>'08:00','normal_price'=>100000,'discount_amount'=>0,'estimated_total'=>100000,
            'final_total'=>100000,'status'=>BookingStatus::Selesai->value,
        ]);
        Sanctum::actingAs($user);
        $this->postJson('/api/bookings/'.$booking->id.'/review', ['rating'=>5,'comment'=>'Bagus'])
            ->assertCreated();
        $this->postJson('/api/bookings/'.$booking->id.'/review', ['rating'=>4,'comment'=>'Kedua'])
            ->assertStatus(409);
    }
}
