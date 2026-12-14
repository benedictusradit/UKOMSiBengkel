@extends('layouts.admin')
@section('title', 'Transaksi')
@section('breadcrumb', 'Transaksi')
@section('content')
<div class="page-heading">
    <div><h1>Transaksi</h1><p>Riwayat pembayaran pelanggan, termasuk booking yang memilih bayar nanti.</p></div>
    <a href="{{ route('admin.transactions.export', request()->query()) }}" class="btn btn-outline-primary text-nowrap"><i class="bi bi-download me-1"></i>Ekspor CSV</a>
</div>

<div class="row g-3 mb-4">
    <div class="col-6 col-xl-3"><div class="card stat-card"><div class="stat-top"><span>Total transaksi</span><span class="stat-icon icon-orange"><i class="bi bi-receipt"></i></span></div><div class="stat-value">{{ number_format($summary['total']) }}</div><div class="stat-note">Total tagihan {{ rupiah($summary['bill']) }}</div></div></div>
    <div class="col-6 col-xl-3"><div class="card stat-card"><div class="stat-top"><span>Sudah dibayar</span><span class="stat-icon icon-green"><i class="bi bi-wallet2"></i></span></div><div class="stat-value">{{ number_format($summary['paid']) }}</div><div class="stat-note">{{ rupiah($summary['paid_amount']) }} diterima</div></div></div>
    <div class="col-6 col-xl-3"><div class="card stat-card"><div class="stat-top"><span>Menunggu pembayaran</span><span class="stat-icon icon-amber"><i class="bi bi-hourglass-split"></i></span></div><div class="stat-value">{{ number_format($summary['pending']) }}</div><div class="stat-note">Pembayaran belum diselesaikan</div></div></div>
    <div class="col-6 col-xl-3"><div class="card stat-card"><div class="stat-top"><span>Belum dibayar</span><span class="stat-icon icon-blue"><i class="bi bi-clock-history"></i></span></div><div class="stat-value">{{ number_format($summary['unpaid']) }}</div><div class="stat-note">Customer memilih bayar nanti</div></div></div>
</div>

<section class="card mb-4">
    <form class="filter-bar" method="GET" action="{{ route('admin.transactions.index') }}">
        <div class="search-wrap"><i class="bi bi-search"></i><input name="q" value="{{ $filters['q'] }}" class="form-control" placeholder="Cari kode booking, nama, atau order ID"></div>
        <input type="date" name="from" class="form-control" value="{{ $filters['from'] }}" aria-label="Tanggal mulai">
        <input type="date" name="to" class="form-control" value="{{ $filters['to'] }}" aria-label="Tanggal akhir">
        <button class="btn btn-light" type="submit"><i class="bi bi-funnel me-1"></i>Filter</button>
        <a href="{{ route('admin.transactions.index') }}" class="btn btn-light text-nowrap" title="Reset filter"><i class="bi bi-arrow-counterclockwise"></i></a>
    </form>
    <div class="px-3 pt-3">
        <ul class="nav nav-pills flex-nowrap overflow-auto gap-2" aria-label="Filter status pembayaran">
            @foreach([['semua', 'Semua'], ['belum_bayar', 'Belum dibayar'], ['menunggu', 'Menunggu'], ['lunas', 'Lunas'], ['gagal', 'Gagal / Kedaluwarsa']] as [$value, $label])
                <li class="nav-item"><a class="nav-link text-nowrap {{ $filters['status'] === $value ? 'active' : '' }}" href="{{ route('admin.transactions.index', array_merge(request()->query(), ['status' => $value, 'page' => null])) }}">{{ $label }} <span class="badge rounded-pill text-bg-light ms-1">{{ $counts[$value] }}</span></a></li>
            @endforeach
        </ul>
    </div>
    <div class="table-responsive mt-3"><table class="table"><thead><tr><th>Kode booking</th><th>Pelanggan</th><th>Layanan</th><th>Total tagihan</th><th>Pembayaran</th><th>Dibayar</th><th>Status booking</th><th></th></tr></thead><tbody>
    @forelse($bookings as $booking)
        @php($payment = $booking->paidPayment ?? $booking->latestPayment)
        @php($paidAt = $booking->paidPayment?->paid_at ?? $booking->paidPayment?->updated_at)
        <tr>
            <td><a class="table-code" href="{{ route('admin.bookings.show', $booking) }}">{{ $booking->booking_code }}</a><div class="table-meta">{{ $booking->created_at->translatedFormat('d M Y, H:i') }} WIB</div></td>
            <td><div class="table-main">{{ $booking->user->name }}</div><div class="table-meta">{{ $booking->user->phone ?: $booking->user->email }}</div></td>
            <td><div class="table-main">{{ $booking->service_name }}</div><div class="table-meta">{{ trim(data_get($booking->vehicle_snapshot, 'brand', '').' '.data_get($booking->vehicle_snapshot, 'model', '')) }} · {{ data_get($booking->vehicle_snapshot, 'plate', '—') }}</div></td>
            <td class="fw-semibold">{{ rupiah($booking->bill_total) }}</td>
            <td><span class="status-badge {{ $booking->payment_badge }}">{{ $booking->payment_label }}</span>
                @if($payment)
                    <div class="table-meta text-break">{{ str_replace('_', ' ', $payment->channel) }} &middot; {{ $payment->order_id }}</div>
                    @if($booking->payment_state === 'pending' && $payment->expires_at)<div class="table-meta">Bayar sebelum {{ $payment->expires_at->translatedFormat('d M, H:i') }} WIB</div>@endif
                @else
                    <div class="table-meta">Customer memilih bayar nanti</div>
                @endif
            </td>
            <td class="text-nowrap">{{ $paidAt ? $paidAt->translatedFormat('d M Y') : '—' }}<div class="table-meta">{{ $paidAt ? $paidAt->translatedFormat('H:i').' WIB' : 'belum dibayar' }}</div></td>
            <td><span class="status-badge {{ $booking->status_badge }}">{{ $booking->status_label }}</span></td>
            <td><a class="btn btn-light btn-icon" href="{{ route('admin.bookings.show', $booking) }}" aria-label="Detail transaksi"><i class="bi bi-arrow-up-right"></i></a></td>
        </tr>
    @empty
        <tr><td colspan="8"><div class="empty-state"><div class="empty-icon"><i class="bi bi-credit-card-2-front"></i></div><strong>Tidak ada transaksi ditemukan</strong><div class="mt-1">Coba ubah filter atau kata kunci Anda.</div></div></td></tr>
    @endforelse
    </tbody></table></div>
    @if($bookings->hasPages())<div class="d-flex justify-content-between align-items-center gap-3 p-3 border-top"><span class="text-secondary small">Menampilkan {{ $bookings->firstItem() }}–{{ $bookings->lastItem() }} dari {{ $bookings->total() }} data</span>{{ $bookings->links() }}</div>@endif
</section>
@endsection
