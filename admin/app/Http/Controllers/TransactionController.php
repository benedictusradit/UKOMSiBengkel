<?php

namespace App\Http\Controllers;

use App\Enums\BookingStatus;
use App\Models\Booking;
use Illuminate\Database\Eloquent\Builder;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\DB;
use Illuminate\Validation\Rule;
use Illuminate\View\View;
use Symfony\Component\HttpFoundation\StreamedResponse;

class TransactionController extends Controller
{
    private const STATES = ['semua', 'lunas', 'menunggu', 'belum_bayar', 'gagal'];

    public function index(Request $request): View
    {
        $filters = $this->filters($request);
        $base = $this->baseQuery($filters);

        $counts = ['semua' => (clone $base)->count()];
        foreach (self::STATES as $state) {
            if ($state !== 'semua') {
                $counts[$state] = $this->applyState(clone $base, $state)->count();
            }
        }

        $bookings = $this->applyState(clone $base, $filters['status'])
            ->with(['user', 'paidPayment', 'latestPayment'])
            ->latest('created_at')
            ->latest('id')
            ->paginate(15)
            ->withQueryString();

        $summary = [
            'total' => $counts['semua'],
            'bill' => $this->sumBill(clone $base),
            'paid' => $counts['lunas'],
            'paid_amount' => $this->sumBill($this->applyState(clone $base, 'lunas')),
            'pending' => $counts['menunggu'],
            'unpaid' => $counts['belum_bayar'],
        ];

        return view('admin.transactions', [
            'bookings' => $bookings,
            'counts' => $counts,
            'summary' => $summary,
            'filters' => $filters,
        ]);
    }

    public function export(Request $request): StreamedResponse
    {
        $filters = $this->filters($request);
        $query = $this->applyState($this->baseQuery($filters), $filters['status'])
            ->with(['user', 'paidPayment', 'latestPayment'])
            ->latest('created_at')
            ->latest('id');

        return response()->streamDownload(function () use ($query): void {
            $output = fopen('php://output', 'w');
            fwrite($output, "\xEF\xBB\xBF");
            fputcsv($output, ['Kode Booking', 'Pelanggan', 'Telepon', 'Layanan', 'Kendaraan', 'Total Tagihan', 'Status Pembayaran', 'Metode', 'Order ID', 'Waktu Pembayaran', 'Status Booking', 'Dibuat']);
            foreach ($query->cursor() as $booking) {
                $payment = $booking->paidPayment ?? $booking->latestPayment;
                $paidAt = $booking->paidPayment?->paid_at ?? $booking->paidPayment?->updated_at;
                $row = [
                    $booking->booking_code,
                    $booking->user?->name,
                    $booking->user?->phone,
                    $booking->service_name,
                    data_get($booking->vehicle_snapshot, 'plate', $booking->vehicle?->license_plate),
                    $booking->bill_total,
                    $booking->payment_label,
                    $payment ? str_replace('_', ' ', $payment->channel) : '-',
                    $payment?->order_id,
                    $paidAt?->translatedFormat('d M Y H:i'),
                    $booking->status_label,
                    $booking->created_at->translatedFormat('d M Y H:i'),
                ];
                fputcsv($output, array_map(
                    fn ($value) => is_string($value) && preg_match('/^[=+\-@]/', $value) ? "'".$value : $value,
                    $row,
                ));
            }
            fclose($output);
        }, 'transaksi.csv', ['Content-Type' => 'text/csv; charset=UTF-8']);
    }

    private function filters(Request $request): array
    {
        $data = $request->validate([
            'q' => ['nullable', 'string', 'max:100'],
            'status' => ['nullable', Rule::in(self::STATES)],
            'from' => ['nullable', 'date'],
            'to' => ['nullable', 'date', 'after_or_equal:from'],
        ]);

        return [
            'q' => trim((string) ($data['q'] ?? '')),
            'status' => $data['status'] ?? 'semua',
            'from' => $data['from'] ?? null,
            'to' => $data['to'] ?? null,
        ];
    }

    private function baseQuery(array $filters): Builder
    {
        return Booking::query()
            // Booking batal tidak perlu ditagih, kecuali uangnya sudah masuk (perlu refund).
            ->where(function (Builder $query): void {
                $query->where('status', '!=', BookingStatus::Dibatalkan->value)
                    ->orWhereHas('payments', fn (Builder $payment) => $payment->where('status', 'paid'));
            })
            ->when($filters['from'], fn (Builder $query, string $from) => $query->whereDate('created_at', '>=', $from))
            ->when($filters['to'], fn (Builder $query, string $to) => $query->whereDate('created_at', '<=', $to))
            ->when($filters['q'] !== '', function (Builder $query) use ($filters): void {
                $term = '%'.$filters['q'].'%';
                $query->where(function (Builder $search) use ($term): void {
                    $search->where('booking_code', 'like', $term)
                        ->orWhereHas('user', fn (Builder $user) => $user->where('name', 'like', $term)->orWhere('phone', 'like', $term))
                        ->orWhereHas('payments', fn (Builder $payment) => $payment->where('order_id', 'like', $term)->orWhere('transaction_id', 'like', $term));
                });
            });
    }

    private function applyState(Builder $query, string $state): Builder
    {
        $paid = fn (Builder $payment) => $payment->where('status', 'paid');
        $pending = fn (Builder $payment) => $payment->where('status', 'pending')
            ->where(fn (Builder $inner) => $inner->whereNull('expires_at')->orWhere('expires_at', '>', now()));

        return match ($state) {
            'lunas' => $query->whereHas('payments', $paid),
            'menunggu' => $query->whereDoesntHave('payments', $paid)->whereHas('payments', $pending),
            'belum_bayar' => $query->whereDoesntHave('payments'),
            'gagal' => $query->whereDoesntHave('payments', $paid)
                ->whereDoesntHave('payments', $pending)
                ->whereHas('payments', fn (Builder $payment) => $payment
                    ->whereIn('status', ['failed', 'expired'])
                    ->orWhere(fn (Builder $inner) => $inner->where('status', 'pending')->where('expires_at', '<=', now()))),
            default => $query,
        };
    }

    private function sumBill(Builder $query): int
    {
        return (int) $query->sum(DB::raw('coalesce(final_total, estimated_total)'));
    }
}
