<?php

namespace App\Http\Controllers\Api;

use App\Http\Controllers\Controller;
use App\Http\Resources\VehicleResource;
use App\Models\Booking;
use App\Models\Vehicle;
use App\Enums\BookingStatus;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\DB;
use Illuminate\Validation\ValidationException;

class VehicleApiController extends Controller
{
    public function index(Request $request)
    {
        return VehicleResource::collection($request->user()->vehicles()->orderByDesc('is_default')->latest()->get());
    }

    public function store(Request $request)
    {
        $data = $request->validate([
            'brand' => ['required','string','max:120'],
            'model' => ['required','string','max:120'],
            'year' => ['required','integer','min:1900','max:2100'],
            'license_plate' => ['required','string','max:30'],
            'category' => ['required','in:motor,mobil'],
            'is_default' => ['sometimes','boolean'],
        ], ['brand.required' => 'Merek wajib diisi.', 'model.required' => 'Nama kendaraan wajib diisi.', 'license_plate.required' => 'Plat nomor wajib diisi.']);
        $normalized = preg_replace('/[^A-Z0-9]/', '', strtoupper($data['license_plate']));
        if ($request->user()->vehicles()->where('plate_normalized', $normalized)->exists()) {
            throw ValidationException::withMessages(['license_plate' => 'Plat kendaraan sudah digunakan.']);
        }
        $duplicate = $request->user()->vehicles()->where([
            'brand' => $data['brand'], 'model' => $data['model'], 'year' => $data['year'],
            'license_plate' => $data['license_plate'],
        ]);
        if ($duplicate->exists()) {
            throw ValidationException::withMessages(['license_plate' => 'Data kendaraan yang sama sudah ada.']);
        }
        $vehicle = DB::transaction(function () use ($request, $data, $normalized) {
            if (! $request->user()->vehicles()->exists()) {
                $data['is_default'] = true;
            } elseif ($request->boolean('is_default')) {
                $request->user()->vehicles()->update(['is_default' => false]);
            }
            return $request->user()->vehicles()->create(array_merge($data, ['plate_normalized' => $normalized, 'is_default' => $data['is_default'] ?? false]));
        });
        return (new VehicleResource($vehicle))->response()->setStatusCode(201);
    }

    public function update(Request $request, Vehicle $vehicle)
    {
        if ($vehicle->user_id !== $request->user()->id) abort(403, 'Kendaraan tidak dimiliki akun ini.');
        $data = $request->validate([
            'brand' => ['sometimes','string','max:120'],
            'model' => ['sometimes','string','max:120'],
            'year' => ['sometimes','integer','min:1900','max:2100'],
            'category' => ['sometimes','in:motor,mobil'],
            'is_default' => ['sometimes','boolean'],
        ]);
        if ($request->has('license_plate')) {
            throw ValidationException::withMessages(['license_plate' => 'Plat nomor kendaraan tidak dapat diubah.']);
        }
        if (! empty($data['is_default']) && $data['is_default']) {
            $request->user()->vehicles()->update(['is_default' => false]);
        }
        $vehicle->update($data);
        return (new VehicleResource($vehicle->fresh()))->response();
    }

    public function destroy(Request $request, Vehicle $vehicle)
    {
        if ($vehicle->user_id !== $request->user()->id) abort(403, 'Kendaraan tidak dimiliki akun ini.');
        if ($vehicle->bookings()->whereIn('status', BookingStatus::activeValues())->exists()) {
            return response()->json(['message' => 'Kendaraan dengan booking aktif tidak dapat dihapus.', 'errors' => []], 409);
        }
        DB::transaction(function () use ($request, $vehicle) {
            $wasDefault = $vehicle->is_default;
            $vehicle->delete();
            if ($wasDefault) {
                $replacement = $request->user()->vehicles()->oldest()->first();
                if ($replacement) $replacement->update(['is_default' => true]);
            }
        });
        return response()->json(['data' => ['message' => 'Kendaraan berhasil dihapus.']]);
    }

    public function setDefault(Request $request, Vehicle $vehicle)
    {
        if ($vehicle->user_id !== $request->user()->id) abort(403, 'Kendaraan tidak dimiliki akun ini.');
        DB::transaction(function () use ($request, $vehicle) {
            $request->user()->vehicles()->update(['is_default' => false]);
            $vehicle->update(['is_default' => true]);
        });
        return (new VehicleResource($vehicle->fresh()))->response();
    }
}
