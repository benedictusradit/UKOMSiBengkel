<?php

namespace App\Http\Controllers\Api;

use App\Enums\BookingStatus;
use App\Http\Controllers\Controller;
use App\Http\Resources\BookingResource;
use App\Models\Booking;
use App\Models\Promo;
use App\Models\Review;
use App\Models\Service;
use App\Models\Vehicle;
use App\Services\BookingService;
use Illuminate\Http\Request;
use Illuminate\Validation\Rule;
use Illuminate\Validation\ValidationException;

class BookingApiController extends Controller
{
    public function estimate(Request $request)
    {
        $data = $request->validate([
            'vehicle_id' => ['required','integer','exists:vehicles,id'],
            'service_id' => ['required','integer','exists:services,id'],
            'promo_id' => ['nullable','integer','exists:promos,id'],
            'promo_code' => ['nullable','string','max:50'],
        ], ['vehicle_id.required' => 'Kendaraan wajib dipilih.', 'service_id.required' => 'Layanan wajib dipilih.']);
        $vehicle = Vehicle::findOrFail($data['vehicle_id']);
        if ($vehicle->user_id !== $request->user()->id) abort(403, 'Kendaraan tidak dimiliki akun ini.');
        $service = Service::where('is_active', true)->findOrFail($data['service_id']);
        if ($service->vehicle_category !== $vehicle->category) {
            throw ValidationException::withMessages(['service_id' => 'Layanan tidak sesuai kategori kendaraan.']);
        }
        $promo = null;
        if (! empty($data['promo_id'])) $promo = Promo::find($data['promo_id']);
        if (! empty($data['promo_code'])) $promo = Promo::whereRaw('LOWER(code) = ?', [strtolower($data['promo_code'])])->first();
        if ((! empty($data['promo_id']) || ! empty($data['promo_code'])) && ! $promo) {
            throw ValidationException::withMessages(['promo' => 'Promo tidak ditemukan.']);
        }
        $pricing = app(BookingService::class)->calculatePromo($promo, $service);
        if ($promo && $promo->vehicle_category !== null && $promo->vehicle_category !== $vehicle->category) {
            throw ValidationException::withMessages(['promo' => 'Promo tidak sesuai kategori kendaraan.']);
        }
        return response()->json(['data' => array_merge($pricing, ['normal_price' => (int) $service->price])]);
    }

    public function store(Request $request, BookingService $service)
    {
        $data = $request->validate([
            'vehicle_id' => ['required','integer','exists:vehicles,id'],
            'service_id' => ['required','integer','exists:services,id'],
            'scheduled_date' => ['required','date_format:Y-m-d'],
            'scheduled_time' => ['required','date_format:H:i'],
            'notes' => ['nullable','string','max:150'],
            'promo_id' => ['nullable','integer','exists:promos,id'],
            'promo_code' => ['nullable','string','max:50'],
        ], [
            'vehicle_id.required' => 'Kendaraan wajib dipilih.',
            'service_id.required' => 'Layanan wajib dipilih.',
            'scheduled_date.required' => 'Tanggal servis wajib diisi.',
            'scheduled_time.required' => 'Jam servis wajib dipilih.',
            'notes.max' => 'Catatan maksimal 150 karakter.',
        ]);
        $booking = $service->createBooking($data, (int) $request->user()->id);
        $booking->load(['review', 'logs.changedBy']);
        return (new BookingResource($booking))->response()->setStatusCode(201);
    }

    public function index(Request $request)
    {
        $filter = $request->validate([
            'status' => ['nullable','in:semua,menunggu,sedang_servis,selesai,dibatalkan,dikonfirmasi'],
            'per_page' => ['nullable','integer','min:1','max:100'],
        ]);
        $map = ['menunggu' => 'menunggu', 'sedang_servis' => 'sedang_servis', 'selesai' => 'selesai', 'dibatalkan' => 'dibatalkan'];
        $query = $request->user()->bookings()->latest('created_at')->with(['review', 'logs.changedBy', 'latestPayment']);
        if (($filter['status'] ?? 'semua') !== 'semua') {
            $query->where('status', $map[$filter['status']] ?? $filter['status']);
        }
        $paginator = $query->paginate((int) ($filter['per_page'] ?? 10));
        return BookingResource::collection($paginator);
    }

    public function show(Request $request, Booking $booking)
    {
        if ($booking->user_id !== $request->user()->id) abort(403, 'Booking tidak dimiliki akun ini.');
        $booking->load(['review', 'logs.changedBy', 'latestPayment']);
        return (new BookingResource($booking))->response();
    }

    public function cancel(Request $request, Booking $booking, BookingService $service)
    {
        $data = $request->validate(['reason' => ['nullable','string','max:1000']], ['reason.max' => 'Alasan maksimal 1000 karakter.']);
        $booking = $service->customerCancel($booking, (int) $request->user()->id, $data['reason'] ?? null);
        $booking->load(['review', 'logs.changedBy']);
        return (new BookingResource($booking))->response();
    }

    public function review(Request $request, Booking $booking)
    {
        if ($booking->user_id !== $request->user()->id) abort(403, 'Booking tidak dimiliki akun ini.');
        if ($booking->status !== BookingStatus::Selesai->value) {
            return response()->json(['message' => 'Hanya booking Selesai yang dapat diberi rating.', 'errors' => []], 409);
        }
        if ($booking->review()->exists()) {
            return response()->json(['message' => 'Booking ini sudah diberi ulasan.', 'errors' => []], 409);
        }
        $data = $request->validate([
            'rating' => ['required','integer','between:1,5'],
            'comment' => ['nullable','string','max:200'],
        ], ['rating.required' => 'Rating wajib diisi.', 'rating.between' => 'Rating harus 1 sampai 5.', 'comment.max' => 'Komentar maksimal 200 karakter.']);
        $review = Review::create(['booking_id' => $booking->id, 'user_id' => $request->user()->id, 'rating' => $data['rating'], 'comment' => $data['comment'] ?? null]);
        return response()->json(['data' => ['id' => $review->id, 'rating' => $review->rating, 'comment' => $review->comment]], 201);
    }

    public function stats(Request $request)
    {
        $total = $request->user()->bookings()->totalService()->count();
        $completed = $request->user()->bookings()->revenue()->count();
        return response()->json(['data' => ['total_servis' => $total, 'servis_selesai' => $completed]]);
    }
}
