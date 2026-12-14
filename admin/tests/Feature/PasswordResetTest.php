<?php

namespace Tests\Feature;

use App\Mail\PasswordResetOtpMail;
use App\Models\User;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\Hash;
use Illuminate\Support\Facades\Mail;
use Tests\TestCase;

class PasswordResetTest extends TestCase
{
    use RefreshDatabase;

    private function customer(array $attributes = []): User
    {
        return User::factory()->create(array_merge([
            'role' => 'customer',
            'password' => Hash::make('Password123!'),
        ], $attributes));
    }

    private function requestCode(string $email): string
    {
        $this->postJson('/api/auth/forgot-password', ['email' => $email])->assertOk();

        $code = null;
        Mail::assertSent(PasswordResetOtpMail::class, function (PasswordResetOtpMail $mail) use (&$code) {
            $code = $mail->code;

            return preg_match('/^\d{6}$/', $mail->code) === 1;
        });

        return (string) $code;
    }

    public function test_forgot_password_sends_code_to_existing_customer(): void
    {
        Mail::fake();
        $user = $this->customer(['email' => 'reset@example.test']);

        $this->postJson('/api/auth/forgot-password', ['email' => 'RESET@example.test'])
            ->assertOk()
            ->assertJsonPath('data.message', 'Jika email terdaftar, kode reset password telah dikirim.');

        $this->assertDatabaseHas('password_reset_otps', ['user_id' => $user->id]);
        Mail::assertSent(PasswordResetOtpMail::class, 1);
    }

    public function test_forgot_password_does_not_reveal_unknown_or_admin_accounts(): void
    {
        Mail::fake();
        $admin = User::factory()->create([
            'role' => 'admin',
            'email' => 'admin-reset@example.test',
            'password' => Hash::make('Password123!'),
        ]);

        $this->postJson('/api/auth/forgot-password', ['email' => 'missing@example.test'])
            ->assertOk()
            ->assertJsonPath('data.message', 'Jika email terdaftar, kode reset password telah dikirim.');

        $this->postJson('/api/auth/forgot-password', ['email' => $admin->email])
            ->assertOk();

        Mail::assertNothingSent();
        $this->assertDatabaseCount('password_reset_otps', 0);
    }

    public function test_reset_password_with_valid_code_updates_password_and_returns_new_token(): void
    {
        Mail::fake();
        $user = $this->customer([
            'email' => 'reset-success@example.test',
            'email_verified_at' => null,
        ]);
        $user->createToken('android');
        $this->assertDatabaseCount('personal_access_tokens', 1);

        $code = $this->requestCode($user->email);

        $this->postJson('/api/auth/reset-password', [
            'email' => $user->email,
            'code' => $code,
            'password' => 'NewPassword1!',
            'password_confirmation' => 'NewPassword1!',
        ])->assertOk()->assertJsonStructure(['data' => ['token', 'user']]);

        $this->assertTrue(Hash::check('NewPassword1!', $user->fresh()->password));
        $this->assertNotNull($user->fresh()->email_verified_at);
        $this->assertDatabaseMissing('password_reset_otps', ['user_id' => $user->id]);
        $this->assertDatabaseCount('personal_access_tokens', 1);

        $this->postJson('/api/auth/reset-password', [
            'email' => $user->email,
            'code' => $code,
            'password' => 'AnotherPass1!',
            'password_confirmation' => 'AnotherPass1!',
        ])->assertUnprocessable()->assertJsonValidationErrors('code');
    }

    public function test_reset_password_rejects_wrong_code_and_counts_attempt(): void
    {
        Mail::fake();
        $user = $this->customer(['email' => 'reset-wrong@example.test']);
        $code = $this->requestCode($user->email);
        $wrong = $code === '000000' ? '000001' : '000000';

        $this->postJson('/api/auth/reset-password', [
            'email' => $user->email,
            'code' => $wrong,
            'password' => 'NewPassword1!',
            'password_confirmation' => 'NewPassword1!',
        ])->assertUnprocessable()->assertJsonValidationErrors('code');

        $this->assertDatabaseHas('password_reset_otps', ['user_id' => $user->id, 'attempts' => 1]);
        $this->assertTrue(Hash::check('Password123!', $user->fresh()->password));
    }

    public function test_reset_password_rejects_expired_code(): void
    {
        Mail::fake();
        $user = $this->customer(['email' => 'reset-expired@example.test']);
        $code = $this->requestCode($user->email);

        $this->travel(11)->minutes();

        $this->postJson('/api/auth/reset-password', [
            'email' => $user->email,
            'code' => $code,
            'password' => 'NewPassword1!',
            'password_confirmation' => 'NewPassword1!',
        ])->assertUnprocessable()->assertJsonValidationErrors('code');

        $this->assertDatabaseMissing('password_reset_otps', ['user_id' => $user->id]);
        $this->assertTrue(Hash::check('Password123!', $user->fresh()->password));
    }

    public function test_reset_password_requires_a_strong_password(): void
    {
        Mail::fake();
        $user = $this->customer(['email' => 'reset-weak@example.test']);
        $code = $this->requestCode($user->email);

        $this->postJson('/api/auth/reset-password', [
            'email' => $user->email,
            'code' => $code,
            'password' => 'password123',
            'password_confirmation' => 'password123',
        ])->assertUnprocessable()->assertJsonValidationErrors('password');

        $this->assertTrue(Hash::check('Password123!', $user->fresh()->password));
    }

    public function test_registration_requires_a_strong_password(): void
    {
        config(['services.email_otp.enabled' => false]);

        $this->postJson('/api/auth/register', [
            'name' => 'Weak Password',
            'email' => 'weak-register@example.test',
            'phone' => '0812',
            'password' => 'password123',
            'password_confirmation' => 'password123',
        ])->assertUnprocessable()->assertJsonValidationErrors('password');
    }
}
