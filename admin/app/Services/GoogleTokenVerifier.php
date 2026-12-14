<?php

namespace App\Services;

use Firebase\JWT\ExpiredException;
use Firebase\JWT\JWK;
use Firebase\JWT\JWT;
use Firebase\JWT\Key;
use Illuminate\Support\Facades\Cache;
use Illuminate\Support\Facades\Http;
use Illuminate\Validation\ValidationException;
use Throwable;

class GoogleTokenVerifier
{
    private const CERTS_URL = 'https://www.googleapis.com/oauth2/v3/certs';

    private const CACHE_KEY = 'google_oauth_jwks';

    /**
     * Verify a Google ID token and return its claims.
     *
     * @return array<string, mixed>
     */
    public function verify(string $idToken): array
    {
        $clientId = config('services.google.client_id');

        if (! is_string($clientId) || $clientId === '') {
            throw ValidationException::withMessages([
                'id_token' => 'Login Google belum dikonfigurasi di server.',
            ]);
        }

        try {
            $claims = (array) JWT::decode($idToken, $this->keys());
        } catch (ExpiredException) {
            throw ValidationException::withMessages([
                'id_token' => 'Sesi Google sudah kedaluwarsa. Silakan coba lagi.',
            ]);
        } catch (ValidationException $exception) {
            throw $exception;
        } catch (Throwable) {
            // Google rotates its signing keys. Refresh once if the token's key is unknown.
            try {
                $claims = (array) JWT::decode($idToken, $this->keys(true));
            } catch (ExpiredException) {
                throw ValidationException::withMessages([
                    'id_token' => 'Sesi Google sudah kedaluwarsa. Silakan coba lagi.',
                ]);
            } catch (Throwable) {
                throw ValidationException::withMessages([
                    'id_token' => 'Token Google tidak valid. Silakan coba lagi.',
                ]);
            }
        }

        $issuers = ['https://accounts.google.com', 'accounts.google.com'];

        if (($claims['aud'] ?? null) !== $clientId) {
            throw ValidationException::withMessages([
                'id_token' => 'Token Google tidak ditujukan untuk aplikasi ini.',
            ]);
        }

        if (! in_array($claims['iss'] ?? null, $issuers, true)) {
            throw ValidationException::withMessages([
                'id_token' => 'Penerbit token Google tidak dikenal.',
            ]);
        }

        if (! filter_var($claims['email_verified'] ?? false, FILTER_VALIDATE_BOOLEAN)) {
            throw ValidationException::withMessages([
                'id_token' => 'Email Google belum terverifikasi.',
            ]);
        }

        if (empty($claims['sub']) || empty($claims['email'])) {
            throw ValidationException::withMessages([
                'id_token' => 'Data akun Google tidak lengkap.',
            ]);
        }

        return $claims;
    }

    /**
     * @return array<string, Key>
     */
    private function keys(bool $forceRefresh = false): array
    {
        if ($forceRefresh) {
            Cache::forget(self::CACHE_KEY);
        }

        try {
            $jwks = Cache::remember(self::CACHE_KEY, now()->addHour(), function (): array {
                $response = Http::timeout(10)->acceptJson()->get(self::CERTS_URL);

                if (! $response->successful() || ! is_array($response->json('keys'))) {
                    throw new \RuntimeException('Unable to fetch Google signing keys.');
                }

                return $response->json();
            });
        } catch (Throwable) {
            throw ValidationException::withMessages([
                'id_token' => 'Layanan Google tidak dapat dihubungi. Coba lagi.',
            ]);
        }

        try {
            return JWK::parseKeySet($jwks);
        } catch (Throwable) {
            Cache::forget(self::CACHE_KEY);

            throw ValidationException::withMessages([
                'id_token' => 'Kunci verifikasi Google tidak dapat dibaca.',
            ]);
        }
    }
}
