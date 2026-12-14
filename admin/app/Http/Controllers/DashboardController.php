<?php

namespace App\Http\Controllers;

use App\Enums\BookingStatus;
use App\Models\Booking;
use App\Models\Review;
use App\Models\Service;
use Carbon\Carbon;
use Carbon\CarbonPeriod;
use Illuminate\Http\Request;
use Illuminate\Support\Collection;
use Illuminate\Support\Facades\DB;
use Illuminate\Validation\Rule;
use Illuminate\View\View;
use Symfony\Component\HttpFoundation\StreamedResponse;

class DashboardController extends Controller
{
    public function __invoke(Request $request): View
    {
        [$from, $to, $period] = $this->period($request);

        // "Booking masuk" dihitung dari waktu booking dibuat, bukan tanggal servis,
        // supaya booking untuk tanggal mendatang tetap menambah angka di dashboard.
        $created = Booking::query()->whereBetween('created_at', [$from, $to]);
        $completed = $this->completedBookings($from, $to);
        $daily = $this->dailyRevenue($completed, $from, $to);

        // Servis per layanan: semua booking yang masuk pada periode ini (tanpa yang dibatalkan),
        // sekaligus jumlah yang sudah selesai.
        $serviceTotals = (clone $created)
            ->where('status', '!=', BookingStatus::Dibatalkan->value)
            ->selectRaw(
                'service_name, count(*) as total, sum(case when status = ? then 1 else 0 end) as selesai',
                [BookingStatus::Selesai->value]
            )
            ->groupBy('service_name')
            ->orderByDesc('total')
            ->get();

        $totalRevenue = (int) (clone $completed)->sum('final_total');
        $completedCount = (clone $completed)->count();

        $ratings = Review::query()
            ->whereHas('booking', fn ($query) => $query->whereBetween('completed_at', [$from, $to]))
            ->selectRaw('count(*) as total, avg(rating) as average')
            ->first();

        $stats = [
            'waiting' => (clone $created)->where('status', BookingStatus::Menunggu->value)->count(),
            'progress' => Booking::query()->where('status', BookingStatus::SedangServis->value)->count(),
            'completed' => $completedCount,
            'total' => (clone $created)->count(),
            'cancelled' => Booking::query()
                ->where('status', BookingStatus::Dibatalkan->value)
                ->where(function ($query) use ($from, $to): void {
                    $query->whereBetween('cancelled_at', [$from, $to])
                        ->orWhere(fn ($sub) => $sub->whereNull('cancelled_at')->whereBetween('created_at', [$from, $to]));
                })
                ->count(),
            'revenue' => $totalRevenue,
            'average' => $completedCount > 0 ? $totalRevenue / $completedCount : 0,
            'rating' => (float) ($ratings->average ?? 0),
            'review_count' => (int) ($ratings->total ?? 0),
        ];

        $popularServices = Service::query()
            ->withCount(['bookings as completed_count' => fn ($query) => $query
                ->whereBetween('created_at', [$from, $to])
                ->where('status', '!=', BookingStatus::Dibatalkan->value)])
            ->orderByDesc('completed_count')
            ->limit(5)
            ->get();

        $latest = Booking::with(['user', 'vehicle'])
            ->whereIn('status', BookingStatus::activeValues())
            ->latest()
            ->limit(5)
            ->get();

        // Jadwal hari ini memakai tanggal sistem (zona waktu aplikasi) dan tetap tampil
        // untuk booking yang belum dikonfirmasi, selama belum dibatalkan.
        $schedule = Booking::with(['user', 'vehicle'])
            ->whereDate('scheduled_date', today())
            ->where('status', '!=', BookingStatus::Dibatalkan->value)
            ->orderBy('scheduled_time')
            ->get();

        return view('admin.dashboard', compact(
            'stats',
            'daily',
            'popularServices',
            'serviceTotals',
            'latest',
            'schedule',
            'from',
            'to',
            'period',
        ));
    }

    public function export(Request $request): StreamedResponse
    {
        [$from, $to] = $this->period($request);
        $daily = $this->dailyRevenue($this->completedBookings($from, $to), $from, $to);

        return response()->streamDownload(function () use ($daily): void {
            $output = fopen('php://output', 'w');
            fwrite($output, "\xEF\xBB\xBF");
            fputcsv($output, ['Tanggal', 'Jumlah servis selesai', 'Pendapatan']);
            foreach ($daily as $row) {
                fputcsv($output, [Carbon::parse($row['date'])->translatedFormat('d M Y'), $row['total'], $row['revenue']]);
            }
            fclose($output);
        }, 'laporan-bengkel.csv', ['Content-Type' => 'text/csv; charset=UTF-8']);
    }

    private function period(Request $request): array
    {
        $request->validate([
            'period' => ['nullable', Rule::in(['hari_ini', 'tujuh_hari', 'bulan_ini', 'bulan_lalu', 'rentang'])],
            'from' => ['nullable', 'required_if:period,rentang', 'date'],
            'to' => ['nullable', 'required_if:period,rentang', 'date', 'after_or_equal:from'],
        ], [
            'from.required_if' => 'Tanggal mulai wajib dipilih untuk rentang tanggal.',
            'to.required_if' => 'Tanggal akhir wajib dipilih untuk rentang tanggal.',
            'to.after_or_equal' => 'Tanggal akhir tidak boleh lebih awal dari tanggal mulai.',
        ]);

        $period = $request->input('period', 'tujuh_hari');
        [$from, $to] = match ($period) {
            'hari_ini' => [today(), today()],
            'bulan_ini' => [now()->startOfMonth()->startOfDay(), today()],
            'bulan_lalu' => [now()->subMonthNoOverflow()->startOfMonth()->startOfDay(), now()->subMonthNoOverflow()->endOfMonth()->startOfDay()],
            'rentang' => [Carbon::parse($request->input('from'))->startOfDay(), Carbon::parse($request->input('to'))->startOfDay()],
            default => [today()->subDays(6), today()],
        };

        return [$from->copy()->startOfDay(), $to->copy()->endOfDay(), $period];
    }

    private function completedBookings(Carbon $from, Carbon $to)
    {
        return Booking::query()
            ->where('status', BookingStatus::Selesai->value)
            ->whereBetween('completed_at', [$from, $to]);
    }

    private function dailyRevenue($completed, Carbon $from, Carbon $to): Collection
    {
        $rows = (clone $completed)
            ->selectRaw('DATE(completed_at) as date, count(*) as total, sum(final_total) as revenue')
            ->groupBy(DB::raw('DATE(completed_at)'))
            ->orderBy('date')
            ->get()
            ->keyBy('date');

        return collect(CarbonPeriod::create($from->toDateString(), $to->toDateString()))
            ->map(function (Carbon $date) use ($rows): array {
                $row = $rows->get($date->toDateString());

                return [
                    'date' => $date->toDateString(),
                    'label' => $date->translatedFormat('d M'),
                    'total' => (int) ($row->total ?? 0),
                    'revenue' => (int) ($row->revenue ?? 0),
                ];
            });
    }
}
