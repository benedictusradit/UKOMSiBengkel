<?php

namespace App\Http\Controllers\Api;

use App\Models\Booking;
use App\Models\Promo;
use App\Models\Service;
use App\Models\Setting;
use App\Enums\BookingStatus;
use App\Http\Controllers\Controller;
use Carbon\Carbon;
use Illuminate\Http\Request;

class PublicApiController extends Controller
{
    public function services(Request $request)
    {
        $query = Service::query()->where('is_active', true);
        if ($request->filled('kategori')) {
            $query->where('vehicle_category', $request->string('kategori'));
        }
        $rows = $query->orderBy('vehicle_category')->orderBy('sort_order')->get()->map(fn ($service) => [
            'id' => $service->id,
            'name' => $service->name,
            'description' => $service->description,
            'vehicle_category' => $service->vehicle_category,
            'price' => (int) $service->price,
            'starting_price' => $service->starting_price,
            'is_active' => (bool) $service->is_active,
        ]);
        return response()->json(['data' => $rows]);
    }

    public function promos()
    {
        $now = now();
        $rows = Promo::query()->where('is_active', true)->where('starts_at', '<=', $now)->where('ends_at', '>=', $now)
            ->orderByDesc('is_featured')->orderBy('title')->get()->map(fn ($promo) => [
                'id' => $promo->id,
                'title' => $promo->title,
                'description' => $promo->description,
                'code' => $promo->code,
                'discount_type' => $promo->discount_type,
                'discount_value' => (int) $promo->discount_value,
                'service_id' => $promo->service_id,
                'vehicle_category' => $promo->vehicle_category,
                'starts_at' => $promo->starts_at->toIso8601String(),
                'ends_at' => $promo->ends_at->toIso8601String(),
                'is_featured' => (bool) $promo->is_featured,
                'is_selectable' => (bool) $promo->is_selectable,
            ]);
        return response()->json(['data' => $rows]);
    }

    public function workshop()
    {
        $hours = json_decode((string) setting('open_hours', '{}'), true) ?: [];
        return response()->json(['data' => [
            'name' => setting('shop_name', 'SI BENGKEL'),
            'address' => setting('address', ''),
            'phone' => setting('phone', ''),
            'whatsapp' => setting('whatsapp', ''),
            'open_hours' => $hours,
            'slot_interval_minutes' => (int) setting('slot_interval_minutes', 60),
            'slot_capacity' => (int) setting('slot_capacity', 3),
            'booking_max_days_ahead' => (int) setting('booking_max_days_ahead', 14),
        ]]);
    }

    public function slots(Request $request)
    {
        $data = $request->validate([
            'tanggal' => ['required','date'],
            'kategori' => ['required','in:motor,mobil'],
        ], ['tanggal.required' => 'Tanggal wajib diisi.', 'kategori.required' => 'Kategori kendaraan wajib diisi.']);
        $date = Carbon::createFromFormat('Y-m-d', $data['tanggal'], 'Asia/Jakarta')->startOfDay();
        $hours = json_decode((string) setting('open_hours', '{}'), true) ?: [];
        $dayMap = [1 => 'senin', 2 => 'selasa', 3 => 'rabu', 4 => 'kamis', 5 => 'jumat', 6 => 'sabtu', 7 => 'minggu'];
        $hour = $hours[$dayMap[$date->dayOfWeekIso]] ?? null;
        if (! $hour || ($hour['libur'] ?? false)) {
            return response()->json(['data' => [], 'message' => 'Bengkel libur pada tanggal tersebut.']);
        }
        $interval = (int) setting('slot_interval_minutes', 60);
        $capacity = (int) setting('slot_capacity', 3);
        $slots = [];
        $cursor = Carbon::createFromFormat('Y-m-d H:i', $data['tanggal'].' '.($hour['buka'] ?? '08:00'), 'Asia/Jakarta');
        $close = Carbon::createFromFormat('Y-m-d H:i', $data['tanggal'].' '.($hour['tutup'] ?? '17:00'), 'Asia/Jakarta');
        while ($cursor->lt($close)) {
            $time = $cursor->format('H:i');
            $reserved = Booking::whereDate('scheduled_date', $data['tanggal'])
                ->whereRaw('SUBSTR(scheduled_time, 1, 5) = ?', [$time])
                ->whereIn('status', BookingStatus::activeValues())->count();
            $slots[] = [
                'time' => $time,
                'available' => $cursor->gt(now('Asia/Jakarta')) && $reserved < $capacity,
                'remaining_capacity' => max(0, $capacity - $reserved),
            ];
            $cursor->addMinutes($interval);
        }
        return response()->json(['data' => $slots]);
    }
}
