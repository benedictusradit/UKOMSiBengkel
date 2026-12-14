<?php

namespace App\Http\Controllers;

use App\Models\Promo;
use App\Models\Service;
use App\Models\Setting;
use Illuminate\Http\RedirectResponse;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\Hash;
use Illuminate\Validation\Rule;
use Illuminate\Validation\ValidationException;

class AdminManageController extends Controller
{
    public function storeService(Request $request): RedirectResponse
    {
        $data = $this->serviceData($request);
        Service::create($data);

        return back()->with('success', 'Layanan berhasil ditambahkan.');
    }

    public function updateService(Request $request, Service $service): RedirectResponse
    {
        $service->update($this->serviceData($request));

        return back()->with('success', 'Layanan berhasil diperbarui.');
    }

    public function toggleService(Service $service): RedirectResponse
    {
        $service->update(['is_active' => ! $service->is_active]);

        return back()->with('success', 'Status layanan berhasil diperbarui.');
    }

    private function serviceData(Request $request): array
    {
        return $request->validate([
            'name' => ['required', 'string', 'max:120'],
            'description' => ['nullable', 'string', 'max:2000'],
            'vehicle_category' => ['required', Rule::in(['motor', 'mobil'])],
            'price' => ['required', 'integer', 'min:1'],
            'sort_order' => ['required', 'integer', 'min:0', 'max:999'],
        ], [
            'name.required' => 'Nama layanan wajib diisi.',
            'vehicle_category.required' => 'Kategori kendaraan wajib dipilih.',
            'price.required' => 'Harga layanan wajib diisi.',
            'price.min' => 'Harga layanan harus lebih dari 0.',
        ]);
    }

    public function storePromo(Request $request): RedirectResponse
    {
        Promo::create($this->promoData($request));

        return back()->with('success', 'Promo berhasil ditambahkan.');
    }

    public function updatePromo(Request $request, Promo $promo): RedirectResponse
    {
        $promo->update($this->promoData($request, $promo));

        return back()->with('success', 'Promo berhasil diperbarui.');
    }

    public function togglePromo(Promo $promo): RedirectResponse
    {
        $promo->update(['is_active' => ! $promo->is_active]);

        return back()->with('success', 'Status promo berhasil diperbarui.');
    }

    public function destroyPromo(Promo $promo): RedirectResponse
    {
        $promo->delete();

        return back()->with('success', 'Promo berhasil dihapus.');
    }

    private function promoData(Request $request, ?Promo $promo = null): array
    {
        $data = $request->validate([
            'title' => ['required', 'string', 'max:160'],
            'description' => ['nullable', 'string', 'max:2000'],
            'code' => ['nullable', 'string', 'max:50', Rule::unique('promos', 'code')->ignore($promo?->id)],
            'discount_type' => ['required', Rule::in(['percent', 'nominal'])],
            'discount_value' => ['required', 'integer', 'min:1'],
            'service_id' => ['nullable', 'exists:services,id'],
            'vehicle_category' => ['nullable', Rule::in(['motor', 'mobil'])],
            'starts_at' => ['required', 'date'],
            'ends_at' => ['required', 'date', 'after_or_equal:starts_at'],
            'is_active' => ['nullable', 'boolean'],
            'is_featured' => ['nullable', 'boolean'],
            'is_selectable' => ['nullable', 'boolean'],
        ], [
            'title.required' => 'Judul promo wajib diisi.',
            'discount_value.required' => 'Nilai potongan wajib diisi.',
            'discount_value.min' => 'Nilai potongan harus lebih dari 0.',
            'code.unique' => 'Kode promo sudah digunakan.',
            'ends_at.after_or_equal' => 'Tanggal berakhir tidak boleh lebih awal dari tanggal mulai.',
        ]);

        if ($data['discount_type'] === 'percent' && $data['discount_value'] > 100) {
            throw ValidationException::withMessages(['discount_value' => 'Persentase diskon harus antara 1 sampai 100.']);
        }

        $data['is_active'] = $request->boolean('is_active');
        $data['is_featured'] = $request->boolean('is_featured');
        $data['is_selectable'] = $request->boolean('is_selectable');

        return $data;
    }

    public function updateSettings(Request $request): RedirectResponse
    {
        $data = $request->validate([
            'shop_name' => ['required', 'string', 'max:120'],
            'address' => ['nullable', 'string', 'max:500'],
            'phone' => ['nullable', 'string', 'max:30'],
            'whatsapp' => ['nullable', 'string', 'max:30'],
            'slot_interval_minutes' => ['required', 'integer', Rule::in([30, 60])],
            'slot_capacity' => ['required', 'integer', 'min:1', 'max:100'],
            'booking_max_days_ahead' => ['required', 'integer', 'min:1', 'max:365'],
            'open_hours' => ['required', 'array'],
            'open_hours.*.buka' => ['nullable', 'date_format:H:i'],
            'open_hours.*.tutup' => ['nullable', 'date_format:H:i'],
            'open_hours.*.libur' => ['nullable', 'boolean'],
        ]);

        foreach (['shop_name', 'address', 'phone', 'whatsapp', 'slot_interval_minutes', 'slot_capacity', 'booking_max_days_ahead'] as $key) {
            Setting::updateOrCreate(['key' => $key], ['value' => (string) $data[$key]]);
        }
        $hours = [];
        foreach (['senin', 'selasa', 'rabu', 'kamis', 'jumat', 'sabtu', 'minggu'] as $day) {
            $hours[$day] = [
                'buka' => $data['open_hours'][$day]['buka'] ?? '08:00',
                'tutup' => $data['open_hours'][$day]['tutup'] ?? '17:00',
                'libur' => $request->boolean("open_hours.$day.libur"),
            ];
        }
        Setting::updateOrCreate(['key' => 'open_hours'], ['value' => json_encode($hours, JSON_THROW_ON_ERROR)]);

        return back()->with('success', 'Pengaturan bengkel berhasil disimpan.');
    }

    public function updatePassword(Request $request): RedirectResponse
    {
        $data = $request->validate([
            'current_password' => ['required', 'current_password'],
            'password' => ['required', 'string', 'min:8', 'confirmed'],
        ], [
            'current_password.current_password' => 'Kata sandi saat ini tidak sesuai.',
            'password.min' => 'Kata sandi baru minimal 8 karakter.',
            'password.confirmed' => 'Konfirmasi kata sandi tidak sama.',
        ]);

        $request->user()->update(['password' => Hash::make($data['password'])]);

        return back()->with('success', 'Kata sandi berhasil diganti.');
    }
}
