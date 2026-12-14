<?php

namespace App\Http\Controllers;

use App\Enums\BookingStatus;
use App\Models\Booking;
use App\Services\BookingService;
use Illuminate\Database\Eloquent\Builder;
use Illuminate\Http\Request;
use Illuminate\Validation\Rule;
use Illuminate\View\View;
use Symfony\Component\HttpFoundation\StreamedResponse;

class BookingController extends Controller
{
    public function index(Request $request): View
    {
        $filters = $request->validate([
            'q' => ['nullable', 'string', 'max:100'],
            'status' => ['nullable', Rule::in(['semua', ...array_map(fn (BookingStatus $status) => $status->value, BookingStatus::cases())])],
            'from' => ['nullable', 'date'],
            'to' => ['nullable', 'date', 'after_or_equal:from'],
        ]);

        $filtered = $this->filteredBookings($request);
        $statusCounts = (clone $filtered)
            ->selectRaw('status, count(*) as total')
            ->groupBy('status')
            ->pluck('total', 'status');
        $counts = collect(BookingStatus::cases())
            ->mapWithKeys(fn (BookingStatus $status) => [$status->value => (int) $statusCounts->get($status->value, 0)]);
        $counts->put('semua', $counts->sum());

        $status = $filters['status'] ?? 'semua';
        $bookings = (clone $filtered)
            ->when($status !== 'semua', fn (Builder $query) => $query->where('status', $status))
            ->with(['user', 'vehicle', 'service', 'review'])
            ->latest('scheduled_date')
            ->latest('scheduled_time')
            ->paginate(10)
            ->withQueryString();

        return view('admin.page', [
            'page' => 'bookings',
            'title' => 'Booking',
            'subtitle' => 'Pantau jadwal, proses servis, dan ulasan pelanggan.',
            'bookings' => $bookings,
            'counts' => $counts,
        ]);
    }

    public function export(Request $request): StreamedResponse
    {
        $request->validate([
            'q' => ['nullable', 'string', 'max:100'],
            'status' => ['nullable', Rule::in(['semua', ...array_map(fn (BookingStatus $status) => $status->value, BookingStatus::cases())])],
            'from' => ['nullable', 'date'],
            'to' => ['nullable', 'date', 'after_or_equal:from'],
        ]);

        $status = $request->input('status', 'semua');
        $query = $this->filteredBookings($request)
            ->when($status !== 'semua', fn (Builder $builder) => $builder->where('status', $status))
            ->with(['user', 'vehicle', 'review'])
            ->latest('scheduled_date')
            ->latest('scheduled_time');

        return response()->streamDownload(function () use ($query): void {
            $output = fopen('php://output', 'w');
            fwrite($output, "\xEF\xBB\xBF");
            fputcsv($output, ['Kode Booking', 'Pelanggan', 'Telepon', 'Kendaraan', 'Layanan', 'Tanggal', 'Jam', 'Status', 'Rating', 'Total', 'Catatan']);
            foreach ($query->cursor() as $booking) {
                $date = $booking->status === BookingStatus::Selesai->value && $booking->completed_at
                    ? $booking->completed_at->translatedFormat('d M Y')
                    : $booking->scheduled_date->translatedFormat('d M Y');
                $note = match ($booking->status) {
                    BookingStatus::Selesai->value => $booking->completed_at?->translatedFormat('d M Y') ?? '',
                    BookingStatus::Dibatalkan->value => $booking->cancel_reason,
                    default => '',
                };
                $row = [
                    $booking->booking_code,
                    $booking->user?->name,
                    $booking->user?->phone,
                    data_get($booking->vehicle_snapshot, 'plate', $booking->vehicle?->license_plate),
                    $booking->service_name,
                    $date,
                    substr((string) $booking->scheduled_time, 0, 5),
                    $booking->status_label,
                    $booking->review?->rating ?? '-',
                    $booking->final_total ?? $booking->estimated_total,
                    $note,
                ];
                fputcsv($output, array_map(
                    fn ($value) => is_string($value) && preg_match('/^[=+\-@]/', $value) ? "'".$value : $value,
                    $row,
                ));
            }
            fclose($output);
        }, 'booking.csv', ['Content-Type' => 'text/csv; charset=UTF-8']);
    }

    public function show(Booking $booking): View
    {
        $booking->load(['user', 'vehicle', 'service', 'logs.changedBy', 'review', 'payments' => fn ($payments) => $payments->latest()]);

        return view('admin.booking-show', compact('booking'));
    }

    public function update(Request $request, Booking $booking, BookingService $service)
    {
        $data = $request->validate([
            'next_status' => ['required', Rule::in([BookingStatus::Dikonfirmasi->value, BookingStatus::SedangServis->value, BookingStatus::Selesai->value, BookingStatus::Dibatalkan->value])],
            'cancel_reason' => ['required_if:next_status,'.BookingStatus::Dibatalkan->value, 'nullable', 'string', 'max:1000'],
            'final_total' => ['required_if:next_status,'.BookingStatus::Selesai->value, 'nullable', 'integer', 'min:1'],
            'admin_notes' => ['nullable', 'string', 'max:2000'],
        ], [
            'cancel_reason.required_if' => 'Alasan pembatalan wajib diisi.',
            'final_total.required_if' => 'Total biaya akhir wajib diisi.',
            'final_total.min' => 'Total biaya akhir harus lebih dari 0.',
        ]);

        $service->transition($booking, BookingStatus::from($data['next_status']), (int) $request->user()->id, $data);

        return back()->with('success', 'Status booking berhasil diperbarui.');
    }

    private function filteredBookings(Request $request): Builder
    {
        return Booking::query()
            ->when($request->filled('from'), fn (Builder $query) => $query->whereDate('scheduled_date', '>=', $request->date('from')))
            ->when($request->filled('to'), fn (Builder $query) => $query->whereDate('scheduled_date', '<=', $request->date('to')))
            ->when($request->filled('q'), function (Builder $query) use ($request): void {
                $term = '%'.$request->string('q').'%';
                $query->where(function (Builder $search) use ($term): void {
                    $search->where('booking_code', 'like', $term)
                        ->orWhereHas('user', fn (Builder $user) => $user->where('name', 'like', $term)->orWhere('phone', 'like', $term))
                        ->orWhereHas('vehicle', fn (Builder $vehicle) => $vehicle->where('license_plate', 'like', $term));
                });
            });
    }
}
