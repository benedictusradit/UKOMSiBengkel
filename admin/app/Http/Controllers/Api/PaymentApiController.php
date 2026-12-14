<?php

namespace App\Http\Controllers\Api;

use App\Http\Controllers\Controller;
use App\Models\Booking;
use App\Models\BookingPayment;
use App\Services\MidtransPaymentService;
use Illuminate\Http\Client\ConnectionException;
use Illuminate\Http\Request;
use Illuminate\Validation\Rule;
use RuntimeException;

class PaymentApiController extends Controller
{
    public function options(MidtransPaymentService $payments)
    {
        return response()->json(['data' => $payments->activeChannels()]);
    }

    public function store(Request $request, Booking $booking, MidtransPaymentService $payments)
    {
        $this->assertOwner($request, $booking);
        $data = $request->validate([
            'preferred_channel' => ['required', 'string', Rule::in($payments->activeChannels())],
        ]);

        try {
            return response()->json(['data' => $this->serialize(
                $payments->create($booking->load('user'), $data['preferred_channel'])
            )], 201);
        } catch (ConnectionException) {
            return response()->json(['message' => 'Midtrans tidak dapat dijangkau. Coba lagi.', 'errors' => []], 502);
        } catch (RuntimeException $error) {
            return response()->json(['message' => $error->getMessage(), 'errors' => []], 422);
        }
    }

    public function show(Request $request, Booking $booking, MidtransPaymentService $payments)
    {
        $this->assertOwner($request, $booking);
        $payment = $booking->payments()->latest('id')->first();
        if (! $payment) {
            return response()->json(['message' => 'Data pembayaran tidak ditemukan.', 'errors' => []], 404);
        }

        try {
            return response()->json(['data' => $this->serialize($payments->refresh($payment))]);
        } catch (ConnectionException) {
            return response()->json(['message' => 'Status pembayaran belum dapat diperiksa. Coba lagi.', 'errors' => []], 502);
        } catch (RuntimeException $error) {
            return response()->json(['message' => $error->getMessage(), 'errors' => []], 502);
        }
    }

    public function retry(Request $request, Booking $booking, MidtransPaymentService $payments)
    {
        $this->assertOwner($request, $booking);
        $previous = $booking->payments()->latest('id')->first();
        if (! $previous) {
            return response()->json(['message' => 'Data pembayaran tidak ditemukan.', 'errors' => []], 404);
        }

        try {
            return response()->json(['data' => $this->serialize(
                $payments->create($booking->load('user'), $previous->channel)
            )], 201);
        } catch (ConnectionException) {
            return response()->json(['message' => 'Midtrans tidak dapat dijangkau. Coba lagi.', 'errors' => []], 502);
        } catch (RuntimeException $error) {
            return response()->json(['message' => $error->getMessage(), 'errors' => []], 422);
        }
    }

    public function notification(Request $request, MidtransPaymentService $payments)
    {
        try {
            $payments->acceptNotification($request->all());
        } catch (RuntimeException $error) {
            return response()->json(['message' => $error->getMessage()], 403);
        }

        return response()->json(['message' => 'Notification accepted.']);
    }

    private function assertOwner(Request $request, Booking $booking): void
    {
        abort_unless($booking->user_id === $request->user()->id, 403, 'Booking tidak dimiliki akun ini.');
    }

    private function serialize(BookingPayment $payment): array
    {
        return [
            'booking_id' => (string) $payment->booking_id,
            'method' => $payment->channel,
            'status' => $payment->status,
            'amount' => (int) $payment->amount,
            'discount_amount' => (int) $payment->booking->discount_amount,
            'expires_at' => $payment->expires_at?->toIso8601String(),
            'redirect_url' => $payment->redirect_url,
            // Detail Core API (QRIS / Virtual Account) untuk dirender di aplikasi.
            'payment_detail' => $payment->payment_detail,
        ];
    }
}
