<?php

namespace App\Http\Controllers;

use App\Enums\BookingStatus;
use App\Models\Promo;
use App\Models\Service;
use App\Models\User;
use Illuminate\Database\Eloquent\Builder;
use Illuminate\Http\RedirectResponse;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\DB;
use Illuminate\View\View;

class AdminPageController extends Controller
{
    public function index(Request $request, string $page): View
    {
        abort_unless(in_array($page, ['customers', 'services', 'promos', 'settings'], true), 404);
        $request->validate(['q' => ['nullable', 'string', 'max:100']]);
        $titles = [
            'customers' => ['Pelanggan', 'Kelola data pelanggan, kendaraan, dan riwayat booking.'],
            'services' => ['Layanan & Harga', 'Atur jenis layanan dan harga servis.'],
            'promos' => ['Promo', 'Kelola diskon dan promo bengkel.'],
            'settings' => ['Pengaturan', 'Profil, operasional, dan akses akun.'],
        ];
        [$title, $subtitle] = $titles[$page];
        $data = ['page' => $page, 'title' => $title, 'subtitle' => $subtitle];
        $term = trim((string) $request->query('q', ''));

        if ($page === 'customers') {
            $query = User::query()
                ->where('role', 'customer')
                ->with(['vehicles' => fn ($vehicles) => $vehicles->orderByDesc('is_default')->orderBy('license_plate')])
                ->withCount('vehicles')
                ->withCount(['bookings as service_count' => fn (Builder $bookings) => $bookings->totalService()]);

            if ($term !== '') {
                $normalizedTerm = preg_replace('/[^A-Z0-9]/', '', strtoupper($term));
                $query->where(function (Builder $search) use ($term, $normalizedTerm): void {
                    $search->where('name', 'like', "%$term%")
                        ->orWhere('email', 'like', "%$term%")
                        ->orWhere('phone', 'like', "%$term%")
                        ->orWhereHas('vehicles', function ($vehicles) use ($term, $normalizedTerm): void {
                            $vehicles->where('license_plate', 'like', "%$term%")
                                ->orWhere('brand', 'like', "%$term%")
                                ->orWhere('model', 'like', "%$term%");
                            if ($normalizedTerm !== '') {
                                $vehicles->orWhere('plate_normalized', 'like', "%$normalizedTerm%");
                            }
                        });
                });
            }

            $data['rows'] = $query->latest()->paginate(10)->withQueryString();
        } elseif ($page === 'services') {
            $data['rows'] = Service::withCount('bookings')->orderBy('vehicle_category')->orderBy('sort_order')->paginate(20)->withQueryString();
        } elseif ($page === 'promos') {
            $data['rows'] = Promo::with('service')->latest()->paginate(10)->withQueryString();
            $data['services'] = Service::orderBy('name')->get();
        } elseif ($page === 'settings') {
            $data['hours'] = json_decode((string) setting('open_hours', '{}'), true) ?: [];
        }

        return view('admin.page', $data);
    }

    public function customer(User $user): View
    {
        abort_unless($user->role === 'customer', 404);
        $user->load([
            'vehicles' => fn ($vehicles) => $vehicles
                ->withCount(['bookings as service_count' => fn (Builder $bookings) => $bookings->totalService()])
                ->orderByDesc('is_default')
                ->orderBy('license_plate'),
            'bookings' => fn ($bookings) => $bookings->latest()->with(['vehicle', 'review']),
        ]);

        return view('admin.customer-show', compact('user'));
    }

    public function destroyCustomer(User $user): RedirectResponse
    {
        abort_unless($user->role === 'customer', 404);

        $name = $user->name;

        DB::transaction(function () use ($user): void {
            $user->tokens()->delete();
            $user->bookings()->delete();
            $user->delete();
        });

        return redirect()
            ->route('admin.page', ['page' => 'customers'])
            ->with('success', 'Akun pelanggan '.$name.' berhasil dihapus.');
    }
}
