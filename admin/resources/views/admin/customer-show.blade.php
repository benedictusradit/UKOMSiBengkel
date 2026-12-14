@extends('layouts.admin')
@section('title', 'Detail Pelanggan')
@section('breadcrumb', 'Pelanggan')
@section('content')
<div class="page-heading"><div><a href="{{ route('admin.page', ['page' => 'customers']) }}" class="text-secondary small d-inline-block mb-2"><i class="bi bi-arrow-left me-1"></i>Kembali ke pelanggan</a><h1>{{ $user->name }}</h1><p>Pelanggan sejak {{ $user->created_at->translatedFormat('d M Y') }}</p></div><div class="d-flex align-items-center gap-3"><a href="{{ route('admin.transactions.index', ['q' => $user->phone ?: $user->name]) }}" class="btn btn-outline-primary text-nowrap"><i class="bi bi-credit-card-2-front me-1"></i>Transaksi</a><span class="avatar" style="width:48px;height:48px;font-size:18px">{{ mb_strtoupper(mb_substr($user->name, 0, 1)) }}</span></div></div>
<div class="row g-4">
    <div class="col-xl-4">
        <section class="card mb-4"><div class="card-header-clean"><h2 class="card-title">Informasi pelanggan</h2></div><div class="card-body pt-1"><div class="detail-list">
            <div class="detail-row"><span class="detail-label">Nama</span><span class="detail-value">{{ $user->name }}</span></div>
            <div class="detail-row"><span class="detail-label">Email</span><span class="detail-value">{{ $user->email }}</span></div>
            <div class="detail-row"><span class="detail-label">Telepon</span><span class="detail-value">{{ $user->phone ?: '—' }}</span></div>
            <div class="detail-row"><span class="detail-label">Tanggal daftar</span><span class="detail-value">{{ $user->created_at->translatedFormat('d M Y') }}</span></div>
            <div class="detail-row"><span class="detail-label">Servis selesai</span><span class="detail-value">{{ $user->bookings->where('status', \App\Enums\BookingStatus::Selesai->value)->count() }}</span></div>
        </div></div></section>
        <section class="card"><div class="card-header-clean"><h2 class="card-title">Kelola akun</h2></div><div class="card-body pt-1"><p class="text-secondary small mb-3">Menghapus akun akan menghapus kendaraan, booking, pembayaran, dan ulasan pelanggan ini secara permanen.</p><form method="POST" action="{{ route('admin.customers.destroy', $user) }}" onsubmit="return confirm('Hapus akun ini beserta seluruh riwayatnya? Tindakan ini tidak bisa dibatalkan.')">@csrf @method('DELETE')<button type="submit" class="btn btn-outline-danger w-100"><i class="bi bi-trash3 me-1"></i>Hapus akun</button></form></div></section>
    </div>
    <div class="col-xl-8">
        <section class="card mb-4"><div class="card-header-clean"><div><h2 class="card-title">Kendaraan</h2><p class="card-subtitle">{{ $user->vehicles->count() }} kendaraan terdaftar</p></div></div>
            <div class="table-responsive"><table class="table"><thead><tr><th>Merek</th><th>Nama</th><th>Tahun</th><th>Plat</th><th>Kategori</th><th>Servis</th><th>Default</th></tr></thead><tbody>
            @forelse($user->vehicles as $vehicle)<tr><td class="table-main">{{ $vehicle->brand }}</td><td>{{ $vehicle->model }}</td><td>{{ $vehicle->year }}</td><td class="table-code">{{ $vehicle->license_plate }}</td><td><span class="badge rounded-pill text-bg-light">{{ ucfirst($vehicle->category) }}</span></td><td>{{ $vehicle->service_count }}</td><td>@if($vehicle->is_default)<span class="badge rounded-pill text-bg-primary">Default</span>@else<span class="text-secondary">-</span>@endif</td></tr>
            @empty<tr><td colspan="7"><div class="empty-state"><div class="empty-icon"><i class="bi bi-car-front"></i></div><strong>Belum ada kendaraan</strong></div></td></tr>@endforelse
            </tbody></table></div>
        </section>
        <section class="card"><div class="card-header-clean"><div><h2 class="card-title">Riwayat Booking</h2><p class="card-subtitle">Riwayat servis dan jadwal pelanggan.</p></div></div>
            <div class="table-responsive"><table class="table"><thead><tr><th>Kode</th><th>Layanan</th><th>Kendaraan</th><th>Jadwal</th><th>Status</th><th>Rating</th><th></th></tr></thead><tbody>
            @forelse($user->bookings as $booking)<tr><td class="table-code">{{ $booking->booking_code }}</td><td>{{ $booking->service_name }}</td><td>{{ $booking->vehicle?->license_plate ?? data_get($booking->vehicle_snapshot, 'plate', '—') }}</td><td>{{ $booking->scheduled_date->translatedFormat('d M Y') }}<div class="table-meta">{{ substr((string) $booking->scheduled_time, 0, 5) }}</div></td><td><span class="status-badge {{ $booking->status_badge }}">{{ $booking->status_label }}</span></td><td>@if($booking->review)<span class="text-warning">{{ str_repeat('★', $booking->review->rating) }}</span>@else<span class="text-secondary">-</span>@endif</td><td><a href="{{ route('admin.bookings.show', $booking) }}" class="btn btn-light btn-icon" aria-label="Detail booking"><i class="bi bi-arrow-up-right"></i></a></td></tr>
            @empty<tr><td colspan="7"><div class="empty-state"><div class="empty-icon"><i class="bi bi-calendar2-check"></i></div><strong>Belum ada booking</strong></div></td></tr>@endforelse
            </tbody></table></div>
        </section>
    </div>
</div>
@endsection
