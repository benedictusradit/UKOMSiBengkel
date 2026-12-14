<?php

namespace Database\Seeders;

use App\Enums\BookingStatus;
use App\Models\Booking;
use App\Models\BookingStatusLog;
use App\Models\Promo;
use App\Models\Review;
use App\Models\Service;
use App\Models\Setting;
use App\Models\User;
use App\Models\Vehicle;
use Illuminate\Database\Seeder;
use Illuminate\Support\Facades\Hash;

class DatabaseSeeder extends Seeder
{
    public function run(): void
    {
        $adminPassword = env('ADMIN_PASSWORD');
        $customerPassword = env('DEMO_CUSTOMER_PASSWORD');
        if (blank($adminPassword) || blank($customerPassword)) {
            throw new \RuntimeException('Isi ADMIN_PASSWORD dan DEMO_CUSTOMER_PASSWORD pada file .env sebelum menjalankan seeder.');
        }

        $admin = User::updateOrCreate(['email' => env('ADMIN_EMAIL', 'admin@sibengkel.com')], [
            'name' => 'Admin SI Bengkel',
            'phone' => '081234567890',
            'password' => Hash::make($adminPassword),
            'role' => 'admin',
        ]);

        $customers = collect([
            ['Customer Uji', 'uji@sibengkel.test', '081234599999'],
            ['Dina Putri', 'dina@example.com', '081234500001'],
            ['Rizky Pratama', 'rizky@example.com', '081234500002'],
            ['Siti Rahma', 'siti@example.com', '081234500003'],
            ['Budi Santoso', 'budi@example.com', '081234500004'],
            ['Maya Lestari', 'maya@example.com', '081234500005'],
        ])->map(fn ($data) => User::updateOrCreate(['email' => $data[1]], [
            'name' => $data[0], 'phone' => $data[2], 'password' => Hash::make($customerPassword), 'role' => 'customer',
        ]));

        $vehicles = collect();
        $vehicleData = [
            ['Honda', 'Vario 160', 2023, 'B 1234 SBG', 'motor'],
            ['Toyota', 'Avanza', 2021, 'B 5678 SBG', 'mobil'],
            ['Yamaha', 'NMAX', 2022, 'D 4321 ABC', 'motor'],
            ['Honda', 'Beat', 2020, 'F 8877 XYZ', 'motor'],
            ['Mitsubishi', 'Xpander', 2022, 'B 2233 KLM', 'mobil'],
            ['Suzuki', 'Ertiga', 2020, 'B 6677 JKL', 'mobil'],
            ['Yamaha', 'Aerox', 2024, 'D 1199 PQR', 'motor'],
            ['Daihatsu', 'Ayla', 2021, 'F 5566 DEF', 'mobil'],
            ['Honda', 'PCX 160', 2023, 'B 7788 TUV', 'motor'],
            ['Toyota', 'Yaris', 2019, 'D 2244 GHI', 'mobil'],
        ];
        foreach ($vehicleData as $index => [$brand, $model, $year, $plate, $category]) {
            $owner = $customers[$index % $customers->count()];
            $vehicles->push(Vehicle::updateOrCreate(
                ['user_id' => $owner->id, 'plate_normalized' => preg_replace('/[^A-Z0-9]/', '', strtoupper($plate))],
                ['brand' => $brand, 'model' => $model, 'year' => $year, 'license_plate' => $plate, 'category' => $category, 'is_default' => true],
            ));
        }

        $uji = $customers->firstWhere('email', 'uji@sibengkel.test');
        foreach ([['Honda','Scoopy',2024,'B 1001 UJI','motor'],['Toyota','Innova',2022,'B 1002 UJI','mobil']] as [$brand,$model,$year,$plate,$category]) {
            Vehicle::updateOrCreate(
                ['user_id' => $uji->id, 'plate_normalized' => preg_replace('/[^A-Z0-9]/', '', strtoupper($plate))],
                ['brand'=>$brand,'model'=>$model,'year'=>$year,'license_plate'=>$plate,'category'=>$category,'is_default'=>$category==='motor'],
            );
        }

        $serviceRows = [
            ['Servis Berkala', 'Pemeriksaan dan perawatan berkala kendaraan.', 'motor', 65000],
            ['Ganti Oli + Filter', 'Penggantian oli dan filter mesin.', 'motor', 75000],
            ['Tune Up dan Injeksi', 'Penyetelan performa dan sistem injeksi.', 'motor', 150000],
            ['Servis Rem', 'Pemeriksaan dan perawatan sistem pengereman.', 'motor', 100000],
            ['Ganti Ban', 'Penggantian ban kendaraan.', 'motor', 250000],
            ['Servis Berkala', 'Pemeriksaan dan perawatan berkala kendaraan.', 'mobil', 450000],
            ['Ganti Oli Mesin dan Gardan', 'Penggantian oli mesin dan gardan.', 'mobil', 350000],
            ['Tune Up dan Injeksi', 'Penyetelan performa dan sistem injeksi.', 'mobil', 600000],
            ['Cek Rem dan Suspensi', 'Pemeriksaan sistem rem dan suspensi.', 'mobil', 400000],
            ['Ganti Ban', 'Penggantian ban kendaraan.', 'mobil', 1200000],
        ];
        $services = collect();
        foreach ($serviceRows as $order => [$name, $description, $category, $price]) {
            $services->push(Service::updateOrCreate(
                ['name' => $name, 'vehicle_category' => $category],
                ['description' => $description, 'price' => $price, 'is_active' => true, 'sort_order' => $order],
            ));
        }

        $oilService = $services->firstWhere('name', 'Ganti Oli + Filter');
        $brakeService = $services->firstWhere('name', 'Cek Rem dan Suspensi');
        Promo::updateOrCreate(['code' => 'OLI20'], [
            'title' => 'Diskon 20% Ganti Oli', 'description' => 'Potongan khusus untuk layanan ganti oli.',
            'discount_type' => 'percent', 'discount_value' => 20, 'service_id' => $oilService->id,
            'vehicle_category' => null, 'starts_at' => now()->subDays(7), 'ends_at' => now()->addDays(30), 'is_active' => true, 'is_featured' => true, 'is_selectable' => true,
        ]);
        Promo::updateOrCreate(['code' => 'CEKREM'], [
            'title' => 'Gratis Cek Rem', 'description' => 'Potongan biaya pemeriksaan rem.',
            'discount_type' => 'nominal', 'discount_value' => $brakeService->price, 'service_id' => $brakeService->id,
            'vehicle_category' => null, 'starts_at' => now()->subDays(2), 'ends_at' => now()->addDays(14), 'is_active' => true, 'is_featured' => false, 'is_selectable' => true,
        ]);

        $daysAgo = [0, 0, 0, 4, 6, 8, 11, 14, 17, 20, 24, 28];
        $statuses = [
            BookingStatus::Menunggu->value, BookingStatus::Dikonfirmasi->value, BookingStatus::SedangServis->value,
            BookingStatus::Selesai->value, BookingStatus::Selesai->value, BookingStatus::Dibatalkan->value,
            BookingStatus::Selesai->value, BookingStatus::Menunggu->value, BookingStatus::Dikonfirmasi->value,
            BookingStatus::Selesai->value, BookingStatus::Dibatalkan->value, BookingStatus::Selesai->value,
        ];
        $activeVehicleIndexes = [0, 1, 2, 3, 4];
        $dailySequences = [];
        foreach ($daysAgo as $index => $ago) {
            $vehicle = $vehicles[$index < 5 ? $activeVehicleIndexes[$index] : ($index % $vehicles->count())];
            $customer = $vehicle->user;
            $service = $services->first(fn ($item) => $item->vehicle_category === $vehicle->category && $item->name === 'Servis Berkala');
            $status = $statuses[$index];
            $dateCode = today()->subDays($ago)->format('Ymd');
            $dailySequences[$dateCode] = ($dailySequences[$dateCode] ?? 0) + 1;
            $code = 'SB-'.$dateCode.'-'.str_pad((string) $dailySequences[$dateCode], 3, '0', STR_PAD_LEFT);
            $booking = Booking::updateOrCreate(['booking_code' => $code], [
                'user_id' => $customer->id, 'vehicle_id' => $vehicle->id,
                'vehicle_snapshot' => ['brand' => $vehicle->brand, 'model' => $vehicle->model, 'year' => $vehicle->year, 'plate' => $vehicle->license_plate, 'category' => $vehicle->category],
                'service_id' => $service->id, 'service_name' => $service->name,
                'scheduled_date' => today()->subDays($ago), 'scheduled_time' => sprintf('%02d:00:00', 8 + ($index % 8)),
                'notes' => $index % 2 === 0 ? 'Mohon diperiksa kondisi kendaraan.' : null,
                'promo_id' => null, 'promo_code' => null, 'normal_price' => $service->price,
                'discount_amount' => 0, 'estimated_total' => $service->price,
                'final_total' => $status === BookingStatus::Selesai->value ? $service->price : null,
                'status' => $status, 'admin_notes' => $status === BookingStatus::Selesai->value ? 'Servis selesai dengan baik.' : null,
                'cancel_reason' => $status === BookingStatus::Dibatalkan->value ? 'Jadwal pelanggan berubah.' : null,
                'cancelled_by' => $status === BookingStatus::Dibatalkan->value ? 'admin' : null,
                'cancelled_at' => $status === BookingStatus::Dibatalkan->value ? now()->subDays($ago) : null,
                'completed_at' => $status === BookingStatus::Selesai->value ? now()->subDays($ago)->setTime(16, 0) : null,
            ]);
            $statusSteps = match ($status) {
                BookingStatus::Selesai->value => [BookingStatus::Menunggu->value, BookingStatus::Dikonfirmasi->value, BookingStatus::SedangServis->value, BookingStatus::Selesai->value],
                BookingStatus::Dibatalkan->value => [BookingStatus::Menunggu->value, BookingStatus::Dibatalkan->value],
                BookingStatus::Dikonfirmasi->value => [BookingStatus::Menunggu->value, BookingStatus::Dikonfirmasi->value],
                BookingStatus::SedangServis->value => [BookingStatus::Menunggu->value, BookingStatus::Dikonfirmasi->value, BookingStatus::SedangServis->value],
                default => [BookingStatus::Menunggu->value],
            };
            $previous = null;
            foreach ($statusSteps as $stepIndex => $step) {
                BookingStatusLog::updateOrCreate(
                    ['booking_id' => $booking->id, 'to_status' => $step],
                    ['from_status' => $previous, 'changed_by' => $admin->id, 'note' => $stepIndex === count($statusSteps) - 1 ? ($step === BookingStatus::Dibatalkan->value ? $booking->cancel_reason : 'Data demo') : null, 'created_at' => now()->subDays($ago)->addMinutes($stepIndex * 12)],
                );
                $previous = $step;
            }
            if ($status === BookingStatus::Selesai->value) {
                Review::updateOrCreate(['booking_id' => $booking->id], [
                    'user_id' => $customer->id, 'rating' => 4 + ($index % 2),
                    'comment' => 'Pelayanan ramah dan proses servis cepat.',
                ]);
            }
        }

        $hours = [];
        foreach (['senin', 'selasa', 'rabu', 'kamis', 'jumat', 'sabtu', 'minggu'] as $day) {
            $hours[$day] = ['buka' => '08:00', 'tutup' => '17:00', 'libur' => $day === 'minggu'];
        }
        $defaults = [
            'shop_name' => 'SI BENGKEL', 'address' => '[ISI ALAMAT BENGKEL]',
            'phone' => '[ISI NOMOR TELEPON]', 'whatsapp' => '[ISI NOMOR WHATSAPP]',
            'open_hours' => json_encode($hours), 'slot_interval_minutes' => '60',
            'slot_capacity' => '3', 'booking_max_days_ahead' => '14',
        ];
        foreach ($defaults as $key => $value) {
            Setting::updateOrCreate(['key' => $key], ['value' => $value]);
        }
    }
}
