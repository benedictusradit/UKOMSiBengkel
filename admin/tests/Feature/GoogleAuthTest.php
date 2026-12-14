<?php

namespace Tests\Feature;

use App\Models\User;
use App\Services\GoogleTokenVerifier;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\Hash;
use Illuminate\Validation\ValidationException;
use Tests\TestCase;

class GoogleAuthTest extends TestCase
{
    use RefreshDatabase;

    private function claims(array $overrides = []): array
    {
        return array_merge([
            'sub' => 'google-sub-123',
            'email' => 'google.user@example.test',
            'email_verified' => true,
            'name' => 'Google User',
            'aud' => 'test-web-client-id',
            'iss' => 'https://accounts.google.com',
        ], $overrides);
    }

    private function mockVerifier(array $claims): void
    {
        $this->mock(GoogleTokenVerifier::class, function ($mock) use ($claims): void {
            $mock->shouldReceive('verify')
                ->once()
                ->with('valid-google-token')
                ->andReturn($claims);
        });
    }

    public function test_google_login_creates_a_customer_account_and_returns_a_token(): void
    {
        $this->mockVerifier($this->claims());

        $this->postJson('/api/auth/google', ['id_token' => 'valid-google-token'])
            ->assertOk()
            ->assertJsonStructure(['data' => ['token', 'user' => ['id', 'name', 'email', 'role']]])
            ->assertJsonPath('data.user.email', 'google.user@example.test')
            ->assertJsonPath('data.user.role', 'customer');

        $user = User::where('email', 'google.user@example.test')->firstOrFail();
        $this->assertSame('google-sub-123', $user->google_id);
        $this->assertNull($user->password);
        $this->assertNotNull($user->email_verified_at);
        $this->assertDatabaseCount('users', 1);
    }

    public function test_google_login_links_an_existing_customer_by_email(): void
    {
        $existing = User::factory()->create([
            'name' => 'Existing Customer',
            'email' => 'google.user@example.test',
            'role' => 'customer',
            'password' => Hash::make('password123'),
            'email_verified_at' => null,
        ]);

        $this->mockVerifier($this->claims());

        $this->postJson('/api/auth/google', ['id_token' => 'valid-google-token'])
            ->assertOk()
            ->assertJsonPath('data.user.id', $existing->id);

        $existing->refresh();
        $this->assertSame('google-sub-123', $existing->google_id);
        $this->assertNotNull($existing->email_verified_at);
        $this->assertSame(1, User::count());
    }

    public function test_google_login_rejects_an_admin_account(): void
    {
        $admin = User::factory()->create([
            'email' => 'google.user@example.test',
            'role' => 'admin',
        ]);

        $this->mockVerifier($this->claims());

        $this->postJson('/api/auth/google', ['id_token' => 'valid-google-token'])
            ->assertUnprocessable()
            ->assertJsonValidationErrors('email');

        $this->assertNull($admin->fresh()->google_id);
    }

    public function test_google_login_rejects_an_invalid_token(): void
    {
        $this->mock(GoogleTokenVerifier::class, function ($mock): void {
            $mock->shouldReceive('verify')
                ->once()
                ->andThrow(ValidationException::withMessages([
                    'id_token' => 'Token Google tidak valid. Silakan coba lagi.',
                ]));
        });

        $this->postJson('/api/auth/google', ['id_token' => 'bad-token'])
            ->assertUnprocessable()
            ->assertJsonValidationErrors('id_token');

        $this->assertDatabaseCount('users', 0);
    }

    public function test_google_login_requires_an_id_token(): void
    {
        $this->postJson('/api/auth/google', [])
            ->assertUnprocessable()
            ->assertJsonValidationErrors('id_token');
    }
}
