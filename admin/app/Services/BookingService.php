<?php

namespace App\Services;

use App\Enums\BookingStatus;
use App\Models\Booking;
use App\Models\BookingStatusLog;
use App\Models\Promo;
use App\Models\Service;
use App\Models\Vehicle;
use Carbon\Carbon;
use Illuminate\Support\Facades\DB;
use Illuminate\Validation\ValidationException;

class BookingService
{
    public function calculatePromo(?Promo $promo, Service $service): array
    {
        if ($promo === null) {
            return ['discount_amount' => 0, 'estimated_total' => (int) $service->price];
        }
        if (! $promo->is_active || $promo->starts_at->isFuture() || $promo->ends_at->isPast()) {
            throw ValidationException::withMessages(['promo' => 'Promo tidak sedang berlaku.']);
        }
        if ($promo->service_id !== null && $promo->service_id !== $service->id) {
            throw ValidationException::withMessages(['promo' => 'Promo tidak berlaku untuk layanan ini.']);
        }
        if ($promo->vehicle_category !== null && $promo->vehicle_category !== $service->vehicle_category) {
            throw ValidationException::withMessages(['promo' => 'Promo tidak berlaku untuk kategori kendaraan ini.']);
        }
        $discount = $promo->discount_type === 'percent'
            ? (int) floor($service->price * $promo->discount_value / 100)
            : (int) $promo->discount_value;
        $discount = min((int) $service->price, $discount);
        return ['discount_amount' => $discount, 'estimated_total' => (int) $service->price - $discount];
    }

    public function assertSchedule(Vehicle $vehicle, string $date, string $time): void
    {
        $scheduled = Carbon::createFromFormat('Y-m-d H:i', "$date ".substr($time, 0, 5), 'Asia/Jakarta');
        if ($scheduled->lt(now('Asia/Jakarta'))) {
            throw ValidationException::withMessages(['scheduled_date' => 'Tanggal atau jam booking sudah lewat.']);
        }
        $maxDays = (int) setting('booking_max_days_ahead', 14);
        if ($scheduled->gt(now('Asia/Jakarta')->endOfDay()->addDays($maxDays))) {
            throw ValidationException::withMessages(['scheduled_date' => 'Tanggal booking melebihi maksimal hari ke depan.']);
        }
        $hours = json_decode((string) setting('open_hours', '{}'), true) ?: [];
        $dayMap = [1 => 'senin', 2 => 'selasa', 3 => 'rabu', 4 => 'kamis', 5 => 'jumat', 6 => 'sabtu', 7 => 'minggu'];
        $day = $dayMap[$scheduled->dayOfWeekIso];
        $hour = $hours[$day] ?? null;
        if (! $hour || ($hour['libur'] ?? false)) {
            throw ValidationException::withMessages(['scheduled_date' => 'Bengkel libur pada hari tersebut.']);
        }
        $clock = substr($time, 0, 5);
        if ($clock < $hour['buka'] || $clock >= $hour['tutup']) {
            throw ValidationException::withMessages(['scheduled_time' => 'Jam berada di luar jam operasional bengkel.']);
        }
    }

    public function assertSlotAvailable(Vehicle $vehicle, string $date, string $time): void
    {
        if (Booking::query()->where('vehicle_id', $vehicle->id)->active()->exists()) {
            throw ValidationException::withMessages(['vehicle_id' => 'Kendaraan ini sudah memiliki booking aktif.']);
        }
        $capacity = (int) setting('slot_capacity', 3);
        $reserved = Booking::query()->whereDate('scheduled_date', $date)
            ->whereRaw('SUBSTR(scheduled_time, 1, 5) = ?', [substr($time, 0, 5)])
            ->active()->count();
        if ($reserved >= $capacity) {
            throw ValidationException::withMessages(['scheduled_time' => 'Kapasitas booking pada slot ini sudah penuh.']);
        }
    }

    public function createBooking(array $data, int $userId): Booking
    {
        return DB::transaction(function () use ($data, $userId): Booking {
            $vehicle = Vehicle::query()->lockForUpdate()->findOrFail($data['vehicle_id']);
            if ($vehicle->user_id !== $userId) {
                throw ValidationException::withMessages(['vehicle_id' => 'Kendaraan tidak dimiliki akun ini.']);
            }
            $service = Service::query()->where('is_active', true)->lockForUpdate()->findOrFail($data['service_id']);
            if ($service->vehicle_category !== $vehicle->category) {
                throw ValidationException::withMessages(['service_id' => 'Layanan tidak sesuai kategori kendaraan.']);
            }

            $promo = null;
            if (! empty($data['promo_id'])) {
                $promo = Promo::query()->lockForUpdate()->find($data['promo_id']);
            } elseif (! empty($data['promo_code'])) {
                $promo = Promo::query()->lockForUpdate()->whereRaw('LOWER(code) = ?', [strtolower($data['promo_code'])])->first();
            }
            if (! empty($data['promo_id']) || ! empty($data['promo_code'])) {
                if (! $promo) {
                    throw ValidationException::withMessages(['promo' => 'Promo tidak ditemukan.']);
                }
                $this->calculatePromo($promo, $service);
                if ($promo->vehicle_category !== null && $promo->vehicle_category !== $vehicle->category) {
                    throw ValidationException::withMessages(['promo' => 'Promo tidak sesuai kategori kendaraan.']);
                }
            }

            $this->assertSchedule($vehicle, $data['scheduled_date'], $data['scheduled_time']);
            $this->assertSlotAvailable($vehicle, $data['scheduled_date'], $data['scheduled_time']);
            $pricing = $this->calculatePromo($promo, $service);

            $dateCode = Carbon::parse($data['scheduled_date'], 'Asia/Jakarta')->format('Ymd');
            // Nomor urut diambil dari kode terakhir dengan tanggal servis yang sama agar
            // kode tetap unik walau booking dibuat pada hari yang berbeda.
            $codePrefix = 'SB-'.$dateCode.'-';
            $lastNumber = Booking::query()
                ->where('booking_code', 'like', $codePrefix.'%')
                ->lockForUpdate()
                ->pluck('booking_code')
                ->reduce(
                    fn (int $carry, string $code): int => max($carry, (int) substr($code, strlen($codePrefix))),
                    0
                );
            $count = $lastNumber + 1;
            $booking = Booking::create([
                'booking_code' => 'SB-'.$dateCode.'-'.str_pad((string) $count, 3, '0', STR_PAD_LEFT),
                'user_id' => $userId,
                'vehicle_id' => $vehicle->id,
                'vehicle_snapshot' => ['brand' => $vehicle->brand, 'model' => $vehicle->model, 'year' => $vehicle->year, 'plate' => $vehicle->license_plate, 'category' => $vehicle->category, 'is_default' => (bool) $vehicle->is_default],
                'service_id' => $service->id,
                'service_name' => $service->name,
                'scheduled_date' => $data['scheduled_date'],
                'scheduled_time' => substr($data['scheduled_time'], 0, 5).':00',
                'notes' => $data['notes'] ?? null,
                'promo_id' => $promo?->id,
                'promo_code' => $promo?->code,
                'normal_price' => $service->price,
                'discount_amount' => $pricing['discount_amount'],
                'estimated_total' => $pricing['estimated_total'],
                'final_total' => null,
                'status' => BookingStatus::Menunggu->value,
            ]);
            BookingStatusLog::create([
                'booking_id' => $booking->id,
                'from_status' => null,
                'to_status' => BookingStatus::Menunggu->value,
                'changed_by' => $userId,
                'note' => 'Booking dibuat',
                'created_at' => now(),
            ]);
            return $booking;
        });
    }

    public function transition(Booking $booking, BookingStatus $next, int $actorId, array $data = []): Booking
    {
        return DB::transaction(function () use ($booking, $next, $actorId, $data) {
            $booking = Booking::query()->lockForUpdate()->findOrFail($booking->id);
            $current = BookingStatus::from($booking->status);
            if ($next === BookingStatus::Dibatalkan) {
                if (! in_array($current, [BookingStatus::Menunggu, BookingStatus::Dikonfirmasi], true)) {
                    throw ValidationException::withMessages(['status' => 'Booking ini tidak dapat dibatalkan.']);
                }
                if (blank($data['cancel_reason'] ?? null)) {
                    throw ValidationException::withMessages(['cancel_reason' => 'Alasan pembatalan wajib diisi.']);
                }
                $booking->cancel_reason = $data['cancel_reason'];
                $booking->cancelled_by = $data['cancelled_by'] ?? 'admin';
                $booking->cancelled_at = now();
            } elseif ($current->next() !== $next) {
                throw ValidationException::withMessages(['status' => 'Perubahan status tidak sesuai alur booking.']);
            }
            if ($next === BookingStatus::Selesai) {
                $booking->final_total = $data['final_total'] ?? $booking->estimated_total;
                $booking->admin_notes = $data['admin_notes'] ?? null;
                $booking->completed_at = now();
            }
            $booking->status = $next->value;
            $booking->save();
            BookingStatusLog::create([
                'booking_id' => $booking->id,
                'from_status' => $current->value,
                'to_status' => $next->value,
                'changed_by' => $actorId,
                'note' => $data['cancel_reason'] ?? ($data['admin_notes'] ?? null),
                'created_at' => now(),
            ]);
            return $booking;
        });
    }

    public function customerCancel(Booking $booking, int $customerId, ?string $reason): Booking
    {
        if ($booking->user_id !== $customerId) {
            throw ValidationException::withMessages(['booking' => 'Booking tidak dimiliki akun ini.']);
        }
        if ($booking->status !== BookingStatus::Menunggu->value) {
            throw ValidationException::withMessages(['status' => 'Customer hanya dapat membatalkan booking Menunggu Konfirmasi.']);
        }
        return $this->transition($booking, BookingStatus::Dibatalkan, $customerId, [
            'cancel_reason' => $reason ?: 'Dibatalkan oleh customer',
            'cancelled_by' => 'customer',
        ]);
    }
}
