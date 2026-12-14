<?php

namespace App\Services;

use App\Models\Booking;
use App\Models\BookingPayment;
use Illuminate\Support\Facades\Http;
use Illuminate\Support\Str;
use RuntimeException;

class MidtransPaymentService
{
    private const CHANNELS = [
        'QRIS' => ['qris'],
        'BCA_VA' => ['bca_va'],
        'MANDIRI_VA' => ['echannel'],
        'BRI_VA' => ['bri_va'],
        'BNI_VA' => ['bni_va'],
        'PERMATA_VA' => ['permata_va'],
        'GOPAY' => ['gopay'],
        'OVO' => ['ovo'],
        'DANA' => ['dana'],
        'SHOPEEPAY' => ['shopeepay'],
        'ALFAMART' => ['alfamart'],
        'INDOMARET' => ['indomaret'],
        'SHOPEEPAY' => ['shopeepay'],
        'LINKAJA' => ['linkaja'],
        'CARD' => ['credit_card'],
    ];

    /**
     * Saluran yang diproses lewat Midtrans Core API (POST /v2/charge) sehingga
     * detail pembayaran dapat ditampilkan langsung di dalam aplikasi Android,
     * tanpa membuka halaman Snap di browser: QR, nomor Virtual Account, atau
     * kode pembayaran gerai (Alfamart/Indomaret), atau tautan ShopeePay.
     */
    private const CORE_API_CHANNELS = [
        'QRIS',
        'BCA_VA',
        'BNI_VA',
        'BRI_VA',
        'PERMATA_VA',
        'MANDIRI_VA',
        'SHOPEEPAY',
        'ALFAMART',
        'INDOMARET',
    ];

    private const VA_BANKS = [
        'BCA_VA' => 'bca',
        'BNI_VA' => 'bni',
        'BRI_VA' => 'bri',
        'PERMATA_VA' => 'permata',
    ];

    private const EXPIRY_MINUTES = 30;

    public function activeChannels(): array
    {
        return array_values(array_filter(
            config('services.midtrans.active_channels', []),
            fn (string $channel) => array_key_exists($channel, self::CHANNELS)
        ));
    }

    public function create(Booking $booking, string $channel): BookingPayment
    {
        $this->assertConfigured();
        if (! in_array($channel, $this->activeChannels(), true)) {
            throw new RuntimeException('Saluran pembayaran ini tidak tersedia.');
        }
        if ($booking->status === 'dibatalkan' || $booking->status === 'selesai') {
            throw new RuntimeException('Booking ini tidak dapat dibayar.');
        }

        $existing = $booking->payments()->latest('id')->first();
        if ($existing?->status === 'pending' &&
            ($existing->expires_at === null || $existing->expires_at->isFuture())) {
            if ($existing->channel !== $channel) {
                throw new RuntimeException('Pembayaran masih berlangsung dengan metode sebelumnya.');
            }

            return $existing;
        }
        if ($existing?->status === 'paid') {
            throw new RuntimeException('Booking ini sudah dibayar.');
        }

        $orderId = 'SB-'.$booking->id.'-'.Str::lower(Str::random(16));
        $expiresAt = now()->addMinutes(self::EXPIRY_MINUTES);
        $amount = (int) $booking->estimated_total;
        $user = $booking->user;

        if (in_array($channel, self::CORE_API_CHANNELS, true)) {
            $detail = $this->chargeCore($channel, $orderId, $amount, $user);
            $redirectUrl = null;
        } else {
            $detail = null;
            $redirectUrl = $this->createSnapTransaction($channel, $orderId, $amount, $user);
        }

        return $booking->payments()->create([
            'order_id' => $orderId,
            'channel' => $channel,
            'status' => 'pending',
            'amount' => $amount,
            'expires_at' => $expiresAt,
            'redirect_url' => $redirectUrl,
            'payment_detail' => $detail,
        ]);
    }

    public function refresh(BookingPayment $payment): BookingPayment
    {
        $this->assertConfigured();
        if ($payment->status !== 'pending') {
            return $payment;
        }

        $response = Http::withBasicAuth(config('services.midtrans.server_key'), '')
            ->acceptJson()
            ->timeout(20)
            ->get($this->apiBaseUrl().'/v2/'.rawurlencode($payment->order_id).'/status');

        if ($response->status() === 404) {
            throw new RuntimeException('Transaksi pembayaran tidak ditemukan di Midtrans.');
        }
        if (! $response->successful()) {
            throw new RuntimeException('Status pembayaran belum dapat diperiksa ke Midtrans.');
        }

        $data = $response->json();
        if (($data['order_id'] ?? null) !== $payment->order_id ||
            ! $this->amountMatches($data['gross_amount'] ?? null, $payment->amount)) {
            throw new RuntimeException('Data transaksi dari Midtrans tidak cocok dengan booking.');
        }

        return $this->applyStatus($payment, $data);
    }

    public function acceptNotification(array $data): void
    {
        $this->assertConfigured();
        $payment = BookingPayment::query()->where('order_id', $data['order_id'] ?? '')->first();
        if (! $payment) {
            throw new RuntimeException('Transaksi pembayaran tidak ditemukan.');
        }

        $serverKey = (string) config('services.midtrans.server_key');
        $expected = hash(
            'sha512',
            ($data['order_id'] ?? '')
                .($data['status_code'] ?? '')
                .($data['gross_amount'] ?? '')
                .$serverKey
        );
        if (! hash_equals($expected, (string) ($data['signature_key'] ?? ''))) {
            throw new RuntimeException('Signature not valid.');
        }
        if (! $this->amountMatches($data['gross_amount'] ?? null, $payment->amount)) {
            throw new RuntimeException('Nominal transaksi tidak cocok.');
        }

        $this->applyStatus($payment, $data);
    }

    /**
     * Membuat transaksi Midtrans Core API dan mengembalikan detail yang bisa
     * dirender aplikasi: QRIS (URL gambar QR) atau Virtual Account (nomor VA).
     */
    private function chargeCore(string $channel, string $orderId, int $amount, $user): array
    {
        $payload = [
            'transaction_details' => [
                'order_id' => $orderId,
                'gross_amount' => $amount,
            ],
            'custom_expiry' => [
                'order_time' => now()->format('Y-m-d H:i:s O'),
                'expiry_duration' => self::EXPIRY_MINUTES,
                'unit' => 'minute',
            ],
            'customer_details' => $this->customerDetails($user),
        ] + $this->corePayload($channel);

        $response = Http::withBasicAuth(config('services.midtrans.server_key'), '')
            ->acceptJson()
            ->timeout(20)
            ->post($this->apiBaseUrl().'/v2/charge', $payload);

        $data = $response->json();
        $statusCode = (string) (is_array($data) ? ($data['status_code'] ?? '') : '');
        if (! $response->successful() || ! in_array($statusCode, ['200', '201'], true)) {
            throw new RuntimeException($this->errorMessage(
                $data,
                'Midtrans menolak transaksi. Pastikan metode pembayaran sudah aktif di akun Midtrans.'
            ));
        }

        return $this->coreDetail($channel, is_array($data) ? $data : []);
    }

    private function corePayload(string $channel): array
    {
        return match ($channel) {
            'QRIS' => [
                'payment_type' => 'qris',
                'qris' => ['acquirer' => config('services.midtrans.qris_acquirer', 'gopay')],
            ],
            'MANDIRI_VA' => [
                'payment_type' => 'echannel',
                'echannel' => [
                    'bill_info1' => 'Pembayaran booking',
                    'bill_info2' => 'SiBengkel',
                ],
            ],
            'SHOPEEPAY' => [
                'payment_type' => 'shopeepay',
                'shopeepay' => ['callback_url' => url('/payment/finish')],
            ],
            'ALFAMART', 'INDOMARET' => [
                'payment_type' => 'cstore',
                'cstore' => [
                    'store' => self::CHANNELS[$channel][0],
                    'message' => 'Pembayaran booking SiBengkel',
                ],
            ],
            default => [
                'payment_type' => 'bank_transfer',
                'bank_transfer' => ['bank' => self::VA_BANKS[$channel]],
            ],
        };
    }

    private function coreDetail(string $channel, array $data): array
    {
        if ($channel === 'QRIS') {
            $detail = [
                'type' => 'qris',
                'acquirer' => $data['acquirer'] ?? config('services.midtrans.qris_acquirer', 'gopay'),
                'qr_image_url' => $this->actionUrl($data, 'generate-qr-code-v2')
                    ?? $this->actionUrl($data, 'generate-qr-code'),
                'qr_string' => $data['qr_string'] ?? null,
            ];
            if (blank($detail['qr_image_url']) && blank($detail['qr_string'])) {
                throw new RuntimeException('Midtrans tidak mengirim kode QR pembayaran.');
            }

            return $detail;
        }

        if ($channel === 'SHOPEEPAY') {
            $detail = [
                'type' => 'shopeepay',
                'deeplink' => $this->actionUrl($data, 'deeplink-redirect'),
                'expires_at' => $data['expiry_time'] ?? null,
            ];
            if (blank($detail['deeplink'])) {
                throw new RuntimeException('Midtrans tidak mengirim tautan pembayaran ShopeePay.');
            }

            return $detail;
        }

        if (in_array($channel, ['ALFAMART', 'INDOMARET'], true)) {
            $detail = [
                'type' => 'cstore',
                'store' => self::CHANNELS[$channel][0],
                'payment_code' => $data['payment_code'] ?? null,
            ];
            if (blank($detail['payment_code'])) {
                throw new RuntimeException('Midtrans tidak mengirim kode pembayaran gerai.');
            }

            return $detail;
        }

        if ($channel === 'MANDIRI_VA') {
            $detail = [
                'type' => 'echannel',
                'bank' => 'mandiri',
                'bill_key' => $data['bill_key'] ?? null,
                'biller_code' => $data['biller_code'] ?? null,
            ];
            if (blank($detail['bill_key']) || blank($detail['biller_code'])) {
                throw new RuntimeException('Midtrans tidak mengirim nomor pembayaran Mandiri.');
            }

            return $detail;
        }

        $va = $data['va_numbers'][0] ?? [];
        $detail = [
            'type' => 'va',
            'bank' => $va['bank'] ?? self::VA_BANKS[$channel],
            // Permata mengirim nomornya di field permata_va_number, bank lain di va_numbers.
            'va_number' => $va['va_number'] ?? ($data['permata_va_number'] ?? null),
        ];
        if (blank($detail['va_number'])) {
            throw new RuntimeException('Midtrans tidak mengirim nomor Virtual Account.');
        }

        return $detail;
    }

    private function createSnapTransaction(string $channel, string $orderId, int $amount, $user): string
    {
        $response = Http::withBasicAuth(config('services.midtrans.server_key'), '')
            ->acceptJson()
            ->timeout(20)
            ->post($this->baseUrl().'/snap/v1/transactions', [
                'transaction_details' => [
                    'order_id' => $orderId,
                    'gross_amount' => $amount,
                ],
                'enabled_payments' => self::CHANNELS[$channel],
                'expiry' => [
                    'start_time' => now()->format('Y-m-d H:i:s O'),
                    'unit' => 'minute',
                    'duration' => self::EXPIRY_MINUTES,
                ],
                'credit_card' => ['secure' => true],
                'customer_details' => $this->customerDetails($user),
            ]);

        if (! $response->successful() || ! $response->json('redirect_url')) {
            throw new RuntimeException($this->errorMessage(
                $response->json(),
                'Midtrans tidak dapat membuat transaksi. Periksa konfigurasi dan saluran pembayaran.'
            ));
        }

        return (string) $response->json('redirect_url');
    }

    private function customerDetails($user): array
    {
        return array_filter([
            'first_name' => $user->name,
            'email' => $user->email,
            'phone' => $user->phone,
        ], fn ($value) => $value !== null && $value !== '');
    }

    private function actionUrl(array $data, string $name): ?string
    {
        foreach ((array) ($data['actions'] ?? []) as $action) {
            if (($action['name'] ?? null) === $name && ! empty($action['url'])) {
                return (string) $action['url'];
            }
        }

        return null;
    }

    private function errorMessage(mixed $data, string $fallback): string
    {
        if (! is_array($data)) {
            return $fallback;
        }

        $candidates = [$data['error_messages'][0] ?? null, $data['status_message'] ?? null];
        foreach ($candidates as $candidate) {
            if (is_string($candidate) && trim($candidate) !== '') {
                return $candidate;
            }
        }

        return $fallback;
    }

    private function applyStatus(BookingPayment $payment, array $data): BookingPayment
    {
        $status = match ($data['transaction_status'] ?? '') {
            'settlement' => 'paid',
            'capture' => ($data['fraud_status'] ?? 'accept') === 'accept' ? 'paid' : 'pending',
            'pending' => 'pending',
            'deny', 'cancel' => 'failed',
            'expire' => 'expired',
            'refund' => 'refunded',
            'partial_refund', 'chargeback' => 'refund_required',
            default => $payment->status,
        };

        if ($payment->status === 'paid' && ! in_array($status, ['refunded', 'refund_required'], true)) {
            return $payment;
        }

        $payment->status = $status;
        $payment->transaction_id = $data['transaction_id'] ?? $payment->transaction_id;
        if ($status === 'paid') {
            $payment->paid_at ??= now();
        }
        if (! empty($data['expiry_time'])) {
            $payment->expires_at = $data['expiry_time'];
        }
        $payment->save();

        return $payment;
    }

    private function amountMatches(mixed $grossAmount, int $amount): bool
    {
        return is_numeric($grossAmount) && (float) $grossAmount === (float) $amount;
    }

    private function assertConfigured(): void
    {
        if (blank(config('services.midtrans.server_key'))) {
            throw new RuntimeException('Konfigurasi Midtrans belum lengkap di server.');
        }
    }

    private function baseUrl(): string
    {
        return rtrim((string) config('services.midtrans.base_url'), '/');
    }

    private function apiBaseUrl(): string
    {
        return rtrim((string) config('services.midtrans.api_base_url'), '/');
    }
}
