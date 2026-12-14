<?php

namespace App\Http\Controllers\Api;

use App\Http\Controllers\Controller;
use App\Mail\EmailVerificationOtpMail;
use App\Mail\PasswordResetOtpMail;
use App\Models\User;
use App\Services\GoogleTokenVerifier;
use Illuminate\Http\Client\ConnectionException;
use Illuminate\Http\JsonResponse;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\DB;
use Illuminate\Support\Facades\Hash;
use Illuminate\Support\Facades\Http;
use Illuminate\Support\Facades\Mail;
use Illuminate\Validation\Rules\Password;
use Illuminate\Validation\ValidationException;
use Symfony\Component\Mailer\Exception\TransportExceptionInterface;

class AuthApiController extends Controller
{
    public function turnstileConfig(): JsonResponse
    {
        if ($configurationError = $this->turnstileConfigurationError()) {
            return $configurationError;
        }

        return response()->json([
            'data' => [
                'enabled' => $this->turnstileIsEnabled(),
                'site_key' => $this->turnstileIsEnabled()
                    ? config('services.cloudflare_turnstile.site_key')
                    : null,
                'hostname' => $this->turnstileIsEnabled()
                    ? config('services.cloudflare_turnstile.hostname')
                    : null,
            ],
        ]);
    }

    public function register(Request $request)
    {
        if ($configurationError = $this->turnstileConfigurationError()) {
            return $configurationError;
        }

        $data = $request->validate([
            'name' => ['required','string','max:120'],
            'email' => ['required','email','max:255'],
            'phone' => ['required','string','max:30'],
            'password' => ['required','string', Password::min(8)->mixedCase()->numbers()->symbols(),'confirmed'],
            'captcha_token' => $this->turnstileTokenRules(),
        ], [
            'name.required' => 'Nama wajib diisi.',
            'email.unique' => 'Email sudah digunakan.',
            'phone.required' => 'Nomor HP wajib diisi.',
            'password.min' => 'Password minimal 8 karakter.',
            'password.mixed' => 'Password harus mengandung huruf besar dan huruf kecil.',
            'password.numbers' => 'Password harus mengandung angka.',
            'password.symbols' => 'Password harus mengandung simbol.',
            'password.confirmed' => 'Konfirmasi password tidak sama.',
        ]);
        if ($captchaError = $this->verifyTurnstile($data['captcha_token'] ?? null)) {
            return $captchaError;
        }
        $otpEnabled = config('services.email_otp.enabled');
        $existingUser = User::where('email', $data['email'])->first();
        if ($existingUser) {
            if (
                ! $otpEnabled ||
                $existingUser->role !== 'customer' ||
                $existingUser->email_verified_at
            ) {
                throw ValidationException::withMessages(['email' => 'Email sudah digunakan.']);
            }

            if (! Hash::check($data['password'], $existingUser->password)) {
                throw ValidationException::withMessages([
                    'password' => 'Akun ini masih menunggu verifikasi. Gunakan password dari pendaftaran sebelumnya untuk mengirim ulang OTP.',
                ]);
            }

            if ($this->otpResendIsCoolingDown($existingUser)) {
                return response()->json(['message' => 'Tunggu sebelum meminta kode OTP baru.', 'errors' => []], 429);
            }
        }

        try {
            $user = DB::transaction(function () use ($data, $existingUser, $otpEnabled): User {
                $user = $existingUser ?? User::create([
                    'name' => $data['name'],
                    'email' => $data['email'],
                    'phone' => $data['phone'],
                    'password' => Hash::make($data['password']),
                    'role' => 'customer',
                    'email_verified_at' => $otpEnabled ? null : now(),
                ]);

                if ($otpEnabled) {
                    $this->issueEmailOtp($user);
                }

                return $user;
            });
        } catch (TransportExceptionInterface $exception) {
            report($exception);

            return response()->json([
                'message' => 'Kode OTP tidak dapat dikirim. Periksa konfigurasi email lalu coba lagi.',
                'errors' => [],
            ], 503);
        }

        if ($otpEnabled) {
            return response()->json([
                'data' => [
                    'otp_required' => true,
                    'email' => $user->email,
                    'message' => 'Kode OTP telah dikirim ke email Anda.',
                ],
            ], 202);
        }

        $token = $user->createToken('android')->plainTextToken;
        return response()->json(['data' => ['token' => $token, 'user' => $this->safeUser($user)]], 201);
    }

    public function verifyEmail(Request $request)
    {
        if (! config('services.email_otp.enabled')) {
            return response()->json(['message' => 'Verifikasi OTP tidak diaktifkan.', 'errors' => []], 404);
        }

        $data = $request->validate([
            'email' => ['required', 'email', 'max:255'],
            'code' => ['required', 'digits:6'],
        ]);

        $verification = DB::transaction(function () use ($data) {
            $user = User::where('email', $data['email'])->lockForUpdate()->first();
            if (! $user || $user->role !== 'customer' || $user->email_verified_at) {
                return ['status' => 'invalid'];
            }

            $otp = DB::table('email_verification_otps')
                ->where('user_id', $user->id)
                ->lockForUpdate()
                ->first();

            if (! $otp || now()->greaterThanOrEqualTo($otp->expires_at)) {
                if ($otp) {
                    DB::table('email_verification_otps')->where('user_id', $user->id)->delete();
                }

                return ['status' => 'expired'];
            }

            if ($otp->attempts >= config('services.email_otp.max_attempts')) {
                return ['status' => 'attempt_limit'];
            }

            if (! Hash::check($data['code'], $otp->code_hash)) {
                DB::table('email_verification_otps')
                    ->where('user_id', $user->id)
                    ->increment('attempts');

                return ['status' => 'invalid'];
            }

            $user->forceFill(['email_verified_at' => now()])->save();
            DB::table('email_verification_otps')->where('user_id', $user->id)->delete();

            return ['status' => 'verified', 'user_id' => $user->id];
        });

        if ($verification['status'] !== 'verified') {
            $message = match ($verification['status']) {
                'expired' => 'Kode OTP sudah kedaluwarsa. Minta kode baru.',
                'attempt_limit' => 'Terlalu banyak percobaan. Minta kode OTP baru.',
                default => 'Kode OTP atau email tidak sesuai.',
            };

            throw ValidationException::withMessages(['code' => $message]);
        }

        $user = User::findOrFail($verification['user_id']);
        $token = $user->createToken('android')->plainTextToken;

        return response()->json([
            'data' => ['token' => $token, 'user' => $this->safeUser($user)],
        ]);
    }

    public function resendEmailOtp(Request $request)
    {
        if (! config('services.email_otp.enabled')) {
            return response()->json(['message' => 'Verifikasi OTP tidak diaktifkan.', 'errors' => []], 404);
        }

        $data = $request->validate(['email' => ['required', 'email', 'max:255']]);
        $user = User::where('email', $data['email'])
            ->where('role', 'customer')
            ->whereNull('email_verified_at')
            ->first();
        $genericResponse = ['data' => ['message' => 'Jika akun menunggu verifikasi, kode OTP akan dikirim.']];

        if (! $user) {
            return response()->json($genericResponse);
        }

        if ($this->otpResendIsCoolingDown($user)) {
            return response()->json([
                'message' => 'Tunggu sebelum meminta kode OTP baru.',
                'errors' => [],
            ], 429);
        }

        try {
            DB::transaction(function () use ($user): void {
                $this->issueEmailOtp($user);
            });
        } catch (TransportExceptionInterface $exception) {
            report($exception);

            return response()->json([
                'message' => 'Kode OTP tidak dapat dikirim. Periksa konfigurasi email lalu coba lagi.',
                'errors' => [],
            ], 503);
        }

        return response()->json($genericResponse);
    }

    public function forgotPassword(Request $request)
    {
        $data = $request->validate([
            'email' => ['required', 'email', 'max:255'],
        ], [
            'email.required' => 'Email wajib diisi.',
            'email.email' => 'Format email tidak valid.',
        ]);

        $email = mb_strtolower(trim($data['email']));
        $user = User::whereRaw('LOWER(email) = ?', [$email])
            ->where('role', 'customer')
            ->first();

        $genericResponse = [
            'data' => ['message' => 'Jika email terdaftar, kode reset password telah dikirim.'],
        ];

        if (! $user || $this->passwordResetIsCoolingDown($user)) {
            return response()->json($genericResponse);
        }

        try {
            DB::transaction(function () use ($user): void {
                $this->issuePasswordResetOtp($user);
            });
        } catch (TransportExceptionInterface $exception) {
            report($exception);

            return response()->json([
                'message' => 'Kode reset password tidak dapat dikirim. Periksa konfigurasi email lalu coba lagi.',
                'errors' => [],
            ], 503);
        }

        return response()->json($genericResponse);
    }

    public function resetPassword(Request $request)
    {
        $data = $request->validate([
            'email' => ['required', 'email', 'max:255'],
            'code' => ['required', 'digits:6'],
            'password' => ['required', 'string', Password::min(8)->mixedCase()->numbers()->symbols(), 'confirmed'],
        ], [
            'email.required' => 'Email wajib diisi.',
            'email.email' => 'Format email tidak valid.',
            'code.required' => 'Kode reset password wajib diisi.',
            'code.digits' => 'Kode reset password harus 6 digit.',
            'password.min' => 'Password minimal 8 karakter.',
            'password.mixed' => 'Password harus mengandung huruf besar dan huruf kecil.',
            'password.numbers' => 'Password harus mengandung angka.',
            'password.symbols' => 'Password harus mengandung simbol.',
            'password.confirmed' => 'Konfirmasi password tidak sama.',
        ]);

        $email = mb_strtolower(trim($data['email']));
        $user = User::whereRaw('LOWER(email) = ?', [$email])
            ->where('role', 'customer')
            ->first();

        if (! $user) {
            throw ValidationException::withMessages([
                'code' => 'Kode reset password tidak valid atau sudah kedaluwarsa.',
            ]);
        }

        $status = DB::transaction(function () use ($data, $user): string {
            $otp = DB::table('password_reset_otps')
                ->where('user_id', $user->id)
                ->lockForUpdate()
                ->first();

            if (! $otp || now()->greaterThanOrEqualTo($otp->expires_at)) {
                if ($otp) {
                    DB::table('password_reset_otps')->where('user_id', $user->id)->delete();
                }

                return 'expired';
            }

            if ($otp->attempts >= config('services.email_otp.max_attempts')) {
                return 'attempt_limit';
            }

            if (! Hash::check($data['code'], $otp->code_hash)) {
                DB::table('password_reset_otps')
                    ->where('user_id', $user->id)
                    ->increment('attempts');

                return 'invalid';
            }

            $user->forceFill([
                'password' => Hash::make($data['password']),
                'email_verified_at' => $user->email_verified_at ?? now(),
            ])->save();
            $user->tokens()->delete();
            DB::table('password_reset_otps')->where('user_id', $user->id)->delete();

            return 'reset';
        });

        if ($status !== 'reset') {
            $message = match ($status) {
                'expired' => 'Kode reset password sudah kedaluwarsa. Minta kode baru.',
                'attempt_limit' => 'Terlalu banyak percobaan. Minta kode reset password baru.',
                default => 'Kode reset password tidak valid.',
            };

            throw ValidationException::withMessages(['code' => $message]);
        }

        $user->refresh();
        $token = $user->createToken('android')->plainTextToken;

        return response()->json([
            'data' => ['token' => $token, 'user' => $this->safeUser($user)],
        ]);
    }

    public function login(Request $request)
    {
        if ($configurationError = $this->turnstileConfigurationError()) {
            return $configurationError;
        }

        $data = $request->validate([
            'email' => ['required','email'],
            'password' => ['required','string'],
            'captcha_token' => $this->turnstileTokenRules(),
        ], [
            'email.required' => 'Email wajib diisi.',
            'password.required' => 'Password wajib diisi.',
        ]);
        if ($captchaError = $this->verifyTurnstile($data['captcha_token'] ?? null)) {
            return $captchaError;
        }
        $user = User::where('email', $data['email'])->first();
        if (! $user || $user->role !== 'customer' || ! Hash::check($data['password'], $user->password)) {
            throw ValidationException::withMessages(['email' => 'Email atau password salah.']);
        }
        if (config('services.email_otp.enabled') && ! $user->email_verified_at) {
            throw ValidationException::withMessages(['email' => 'Email belum diverifikasi. Silakan masukkan kode OTP.']);
        }
        $token = $user->createToken('android')->plainTextToken;
        return response()->json(['data' => ['token' => $token, 'user' => $this->safeUser($user)]]);
    }

    public function googleLogin(Request $request, GoogleTokenVerifier $verifier)
    {
        if ($configurationError = $this->turnstileConfigurationError()) {
            return $configurationError;
        }

        $data = $request->validate([
            'id_token' => ['required', 'string'],
            'captcha_token' => $this->turnstileTokenRules(),
        ], ['id_token.required' => 'Token Google wajib dikirim.']);
        if ($captchaError = $this->verifyTurnstile($data['captcha_token'] ?? null)) {
            return $captchaError;
        }

        $claims = $verifier->verify($data['id_token']);
        $googleId = (string) $claims['sub'];
        $email = mb_strtolower(trim((string) $claims['email']));
        $name = trim((string) ($claims['name'] ?? ''));
        if ($name === '') {
            $name = (string) strstr($email, '@', true);
        }

        $user = User::where('google_id', $googleId)->first();

        if (! $user) {
            $user = User::whereRaw('LOWER(email) = ?', [$email])->first();

            if ($user) {
                if ($user->role !== 'customer') {
                    throw ValidationException::withMessages([
                        'email' => 'Akun ini bukan akun pelanggan.',
                    ]);
                }

                if ($user->google_id && $user->google_id !== $googleId) {
                    throw ValidationException::withMessages([
                        'email' => 'Email ini sudah terhubung dengan akun Google lain.',
                    ]);
                }

                $user->forceFill([
                    'google_id' => $googleId,
                    'email_verified_at' => $user->email_verified_at ?? now(),
                ])->save();
            } else {
                $user = User::create([
                    'name' => mb_substr($name, 0, 120),
                    'email' => $email,
                    'google_id' => $googleId,
                    'phone' => null,
                    'password' => null,
                    'role' => 'customer',
                ]);

                $user->forceFill(['email_verified_at' => now()])->save();
            }
        }

        if ($user->role !== 'customer') {
            throw ValidationException::withMessages([
                'email' => 'Akun ini bukan akun pelanggan.',
            ]);
        }

        if ($user->email_verified_at === null) {
            $user->forceFill(['email_verified_at' => now()])->save();
        }

        $token = $user->createToken('android')->plainTextToken;

        return response()->json([
            'data' => ['token' => $token, 'user' => $this->safeUser($user)],
        ]);
    }

    public function logout(Request $request)
    {
        $request->user()->currentAccessToken()->delete();
        return response()->json(['data' => ['message' => 'Berhasil logout.']]);
    }

    public function me(Request $request)
    {
        return response()->json(['data' => $this->safeUser($request->user())]);
    }

    public function updateProfile(Request $request)
    {
        $data = $request->validate([
            'name' => ['required','string','max:120'],
            'phone' => ['required','string','max:30'],
        ], ['name.required' => 'Nama wajib diisi.', 'phone.required' => 'Nomor HP wajib diisi.']);
        $request->user()->update($data);
        return response()->json(['data' => $this->safeUser($request->user()->fresh())]);
    }

    public function changePassword(Request $request)
    {
        $data = $request->validate([
            'current_password' => ['required','current_password'],
            'password' => ['required','string','min:8','confirmed'],
        ], [
            'current_password.current_password' => 'Password saat ini tidak sesuai.',
            'password.min' => 'Password baru minimal 8 karakter.',
            'password.confirmed' => 'Konfirmasi password tidak sama.',
        ]);
        $request->user()->update(['password' => Hash::make($data['password'])]);
        return response()->json(['data' => ['message' => 'Password berhasil diubah.']]);
    }

    private function safeUser(User $user): array
    {
        return ['id' => $user->id, 'name' => $user->name, 'email' => $user->email, 'phone' => $user->phone, 'role' => $user->role];
    }

    private function turnstileIsEnabled(): bool
    {
        return filled(config('services.cloudflare_turnstile.site_key'))
            && filled(config('services.cloudflare_turnstile.secret_key'));
    }

    private function turnstileConfigurationError(): ?JsonResponse
    {
        $siteKey = filled(config('services.cloudflare_turnstile.site_key'));
        $secretKey = filled(config('services.cloudflare_turnstile.secret_key'));
        if ($siteKey !== $secretKey) {
            return response()->json([
                'message' => 'Konfigurasi Cloudflare Turnstile belum lengkap.',
                'errors' => [],
            ], 503);
        }

        return null;
    }

    private function turnstileTokenRules(): array
    {
        return $this->turnstileIsEnabled()
            ? ['required', 'string', 'max:2048']
            : ['nullable', 'string', 'max:2048'];
    }

    private function verifyTurnstile(?string $token): ?JsonResponse
    {
        if (! $this->turnstileIsEnabled()) {
            return null;
        }

        try {
            $response = Http::asForm()
                ->timeout(8)
                ->post('https://challenges.cloudflare.com/turnstile/v0/siteverify', [
                    'secret' => config('services.cloudflare_turnstile.secret_key'),
                    'response' => $token,
                ]);
        } catch (ConnectionException $exception) {
            report($exception);

            return response()->json([
                'message' => 'Verifikasi Cloudflare sedang tidak tersedia. Coba lagi.',
                'errors' => [],
            ], 503);
        }

        if (! $response->successful()) {
            report(new \RuntimeException(
                'Cloudflare Turnstile Siteverify returned HTTP '.$response->status().'.'
            ));

            return response()->json([
                'message' => 'Verifikasi Cloudflare sedang tidak tersedia. Coba lagi.',
                'errors' => [],
            ], 503);
        }

        if (! $response->json('success')) {
            throw ValidationException::withMessages([
                'captcha_token' => 'Verifikasi Cloudflare gagal atau kedaluwarsa. Coba lagi.',
            ]);
        }

        return null;
    }

    private function issuePasswordResetOtp(User $user): void
    {
        $code = str_pad((string) random_int(0, 999999), 6, '0', STR_PAD_LEFT);
        $now = now();

        DB::table('password_reset_otps')->updateOrInsert(
            ['user_id' => $user->id],
            [
                'code_hash' => Hash::make($code),
                'attempts' => 0,
                'expires_at' => $now->copy()->addMinutes(config('services.email_otp.expires_minutes')),
                'last_sent_at' => $now,
                'created_at' => $now,
                'updated_at' => $now,
            ]
        );

        Mail::to($user->email)->send(new PasswordResetOtpMail($code));
    }

    private function passwordResetIsCoolingDown(User $user): bool
    {
        $otp = DB::table('password_reset_otps')->where('user_id', $user->id)->first();
        if (! $otp) {
            return false;
        }

        return now()->lessThan((new \DateTimeImmutable($otp->last_sent_at))->modify(
            '+'.config('services.email_otp.resend_seconds').' seconds'
        ));
    }

    private function issueEmailOtp(User $user): void
    {
        $code = str_pad((string) random_int(0, 999999), 6, '0', STR_PAD_LEFT);
        $now = now();

        DB::table('email_verification_otps')->updateOrInsert(
            ['user_id' => $user->id],
            [
                'code_hash' => Hash::make($code),
                'attempts' => 0,
                'expires_at' => $now->copy()->addMinutes(config('services.email_otp.expires_minutes')),
                'last_sent_at' => $now,
                'created_at' => $now,
                'updated_at' => $now,
            ]
        );

        Mail::to($user->email)->send(new EmailVerificationOtpMail($code));
    }

    private function otpResendIsCoolingDown(User $user): bool
    {
        $otp = DB::table('email_verification_otps')->where('user_id', $user->id)->first();
        if (! $otp) {
            return false;
        }

        return now()->lessThan((new \DateTimeImmutable($otp->last_sent_at))->modify(
            '+'.config('services.email_otp.resend_seconds').' seconds'
        ));
    }
}
