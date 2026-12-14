@extends('layouts.admin')
@section('title', 'Dashboard')
@section('breadcrumb', 'Dashboard')
@section('content')
<div class="page-heading">
    <div><h1>Dashboard</h1><p>Ringkasan aktivitas bengkel untuk periode terpilih.</p></div>
    <div class="page-date"><i class="bi bi-calendar3"></i>{{ now()->translatedFormat('l, d M Y') }}</div>
</div>

<form class="card filter-bar mb-4" method="GET" action="{{ route('admin.dashboard') }}" id="dashboardFilter">
    <div><label class="form-label mb-1" for="dashboardPeriod">Periode</label><select class="form-select" name="period" id="dashboardPeriod">
        <option value="hari_ini" @selected($period === 'hari_ini')>Hari Ini</option>
        <option value="tujuh_hari" @selected($period === 'tujuh_hari')>7 Hari</option>
        <option value="bulan_ini" @selected($period === 'bulan_ini')>Bulan Ini</option>
        <option value="bulan_lalu" @selected($period === 'bulan_lalu')>Bulan Lalu</option>
        <option value="rentang" @selected($period === 'rentang')>Rentang Tanggal</option>
    </select></div>
    <div><label class="form-label mb-1" for="dashboardFrom">Dari tanggal</label><input class="form-control dashboard-date" id="dashboardFrom" type="date" name="from" value="{{ $from->toDateString() }}"></div>
    <div><label class="form-label mb-1" for="dashboardTo">Sampai tanggal</label><input class="form-control dashboard-date" id="dashboardTo" type="date" name="to" value="{{ $to->toDateString() }}"></div>
    <button class="btn btn-primary align-self-end"><i class="bi bi-funnel me-1"></i>Tampilkan</button>
    <a class="btn btn-outline-primary align-self-end text-nowrap" href="{{ route('admin.dashboard.export', ['period' => $period, 'from' => $from->toDateString(), 'to' => $to->toDateString()]) }}"><i class="bi bi-download me-1"></i>Ekspor Laporan (CSV)</a>
</form>

<div class="row g-3 mb-4">
    <div class="col-6 col-xl-3"><div class="card stat-card"><div class="stat-top"><span>Booking baru</span><span class="stat-icon icon-orange"><i class="bi bi-inbox"></i></span></div><div class="stat-value">{{ number_format($stats['waiting']) }}</div><div class="stat-note">Menunggu konfirmasi · periode ini</div></div></div>
    <div class="col-6 col-xl-3"><div class="card stat-card"><div class="stat-top"><span>Sedang servis</span><span class="stat-icon icon-blue"><i class="bi bi-tools"></i></span></div><div class="stat-value">{{ number_format($stats['progress']) }}</div><div class="stat-note">Sedang dikerjakan saat ini</div></div></div>
    <div class="col-6 col-xl-3"><div class="card stat-card"><div class="stat-top"><span>Booking selesai</span><span class="stat-icon icon-green"><i class="bi bi-check2-circle"></i></span></div><div class="stat-value">{{ number_format($stats['completed']) }}</div><div class="stat-note">Selesai pada periode ini</div></div></div>
    <div class="col-6 col-xl-3"><div class="card stat-card"><div class="stat-top"><span>Total booking</span><span class="stat-icon icon-purple"><i class="bi bi-calendar2-check"></i></span></div><div class="stat-value">{{ number_format($stats['total']) }}</div><div class="stat-note">Booking masuk pada periode ini</div></div></div>
    <div class="col-6 col-xl-3"><div class="card stat-card"><div class="stat-top"><span>Dibatalkan</span><span class="stat-icon icon-amber"><i class="bi bi-x-circle"></i></span></div><div class="stat-value">{{ number_format($stats['cancelled']) }}</div><div class="stat-note">Dibatalkan pada periode ini</div></div></div>
    <div class="col-6 col-xl-3"><div class="card stat-card"><div class="stat-top"><span>Pendapatan</span><span class="stat-icon icon-green"><i class="bi bi-wallet2"></i></span></div><div class="stat-value" style="font-size:21px">{{ rupiah($stats['revenue']) }}</div><div class="stat-note">Dari servis yang selesai</div></div></div>
    <div class="col-6 col-xl-3"><div class="card stat-card"><div class="stat-top"><span>Rata-rata servis</span><span class="stat-icon icon-blue"><i class="bi bi-receipt"></i></span></div><div class="stat-value" style="font-size:21px">{{ rupiah($stats['average']) }}</div><div class="stat-note">Nilai per servis selesai</div></div></div>
    <div class="col-6 col-xl-3"><div class="card stat-card"><div class="stat-top"><span>Rata-rata Rating</span><span class="stat-icon icon-amber"><i class="bi bi-star-fill"></i></span></div><div class="stat-value">{{ number_format($stats['rating'], 1) }} <span class="text-warning fs-5">★</span></div><div class="stat-note">{{ number_format($stats['review_count']) }} ulasan pada periode ini</div></div></div>
</div>

<div class="row g-3 mb-4">
    <div class="col-12 col-xl-8"><section class="card h-100"><div class="card-header-clean"><div><h2 class="card-title">Pendapatan</h2><p class="card-subtitle">Servis selesai per hari pada periode terpilih</p></div></div><div class="card-body pt-1"><div style="height:260px"><canvas id="revenueChart" aria-label="Grafik pendapatan per hari"></canvas></div></div></section></div>
    <div class="col-12 col-xl-4"><section class="card h-100"><div class="card-header-clean"><div><h2 class="card-title">Layanan terlaris</h2><p class="card-subtitle">Jumlah booking pada periode terpilih</p></div><i class="bi bi-three-dots text-secondary"></i></div><div class="card-body pt-1"><div style="height:260px"><canvas id="serviceChart" aria-label="Grafik layanan terlaris"></canvas></div></div></section></div>
</div>

<div class="row g-3 mb-4">
    <div class="col-12 col-xl-7"><section class="card h-100"><div class="card-header-clean"><div><h2 class="card-title">Pendapatan per Hari</h2><p class="card-subtitle">Ringkasan pemasukan servis selesai.</p></div></div>
        <div class="table-responsive"><table class="table"><thead><tr><th>Tanggal</th><th>Servis selesai</th><th>Pendapatan</th></tr></thead><tbody>
        @forelse($daily->where('total', '>', 0) as $row)<tr><td>{{ \Illuminate\Support\Carbon::parse($row['date'])->translatedFormat('l, d M Y') }}</td><td>{{ $row['total'] }}</td><td class="fw-semibold">{{ rupiah($row['revenue']) }}</td></tr>
        @empty<tr><td colspan="3"><div class="empty-state"><div class="empty-icon"><i class="bi bi-bar-chart"></i></div><strong>Belum ada pendapatan</strong><div class="mt-1">Pilih periode lain untuk melihat data.</div></div></td></tr>@endforelse
        </tbody></table></div></section></div>
    <div class="col-12 col-xl-5"><section class="card h-100"><div class="card-header-clean"><div><h2 class="card-title">Servis per Layanan</h2><p class="card-subtitle">Booking masuk per layanan pada periode ini.</p></div></div>
        <div class="table-responsive"><table class="table"><thead><tr><th>Layanan</th><th>Booking</th><th>Selesai</th></tr></thead><tbody>
        @forelse($serviceTotals as $row)<tr><td>{{ $row->service_name }}</td><td class="fw-semibold">{{ $row->total }}</td><td>{{ $row->selesai }}</td></tr>
        @empty<tr><td colspan="3"><div class="empty-state"><div class="empty-icon"><i class="bi bi-tools"></i></div><strong>Belum ada booking pada periode ini</strong></div></td></tr>@endforelse
        </tbody></table></div></section></div>
</div>

<div class="row g-3">
    <div class="col-12 col-xl-8"><section class="card"><div class="card-header-clean"><div><h2 class="card-title">Booking perlu tindakan</h2><p class="card-subtitle">Booking aktif terbaru yang perlu ditangani.</p></div><a href="{{ route('admin.bookings.index') }}" class="btn btn-outline-primary btn-sm">Lihat semua <i class="bi bi-arrow-right ms-1"></i></a></div>
        <div class="table-responsive"><table class="table"><thead><tr><th>Booking</th><th>Pelanggan</th><th>Layanan</th><th>Jadwal</th><th>Status</th><th></th></tr></thead><tbody>
        @forelse($latest as $booking)<tr><td><a class="table-code" href="{{ route('admin.bookings.show', $booking) }}">{{ $booking->booking_code }}</a><div class="table-meta">{{ data_get($booking->vehicle_snapshot, 'plate', '-') }}</div></td><td><div class="table-main">{{ $booking->user->name }}</div><div class="table-meta">{{ $booking->user->phone ?: 'Nomor belum tersedia' }}</div></td><td>{{ $booking->service_name }}</td><td><div class="table-main">{{ $booking->scheduled_date->translatedFormat('d M Y') }}</div><div class="table-meta">{{ substr((string) $booking->scheduled_time, 0, 5) }} WIB</div></td><td><span class="status-badge {{ $booking->status_badge }}">{{ $booking->status_label }}</span></td><td><a class="btn btn-light btn-icon" href="{{ route('admin.bookings.show', $booking) }}" aria-label="Lihat booking"><i class="bi bi-arrow-up-right"></i></a></td></tr>
        @empty<tr><td colspan="6"><div class="empty-state"><div class="empty-icon"><i class="bi bi-inbox"></i></div><strong>Tidak ada booking aktif</strong><div class="mt-1">Booking baru akan muncul di sini.</div></div></td></tr>@endforelse
        </tbody></table></div></section></div>
    <div class="col-12 col-xl-4"><section class="card h-100"><div class="card-header-clean"><div><h2 class="card-title">Jadwal hari ini</h2><p class="card-subtitle">{{ $schedule->count() }} kendaraan terjadwal</p></div><i class="bi bi-calendar2-week text-secondary"></i></div><div class="card-body pt-2">
        @forelse($schedule as $booking)<a href="{{ route('admin.bookings.show', $booking) }}" class="d-flex gap-3 py-3 border-bottom"><span class="fw-bold text-nowrap" style="color:var(--primary)">{{ substr((string) $booking->scheduled_time, 0, 5) }}</span><span class="flex-grow-1"><span class="table-main d-block">{{ $booking->user->name }}</span><span class="table-meta">{{ $booking->service_name }} · {{ $booking->vehicle?->license_plate ?? '-' }} &middot; {{ $booking->status_label }}</span></span><i class="bi bi-chevron-right text-secondary align-self-center"></i></a>
        @empty<div class="empty-state px-0"><div class="empty-icon"><i class="bi bi-calendar2-check"></i></div><strong>Belum ada jadwal</strong><div class="mt-1">Jadwal servis hari ini akan tampil di sini.</div></div>@endforelse
    </div></section></div>
</div>
@endsection
@push('scripts')
<script src="https://cdn.jsdelivr.net/npm/chart.js@4.4.7/dist/chart.umd.min.js"></script>
<script>
document.querySelectorAll('.dashboard-date').forEach(input=>input.addEventListener('change',()=>document.getElementById('dashboardPeriod').value='rentang'));
const revenueRows=@json($daily);const serviceRows=@json($popularServices->map(fn($service)=>['name'=>$service->name,'count'=>$service->completed_count]));const gridColor='#EEF0F3';
new Chart(document.getElementById('revenueChart'),{type:'line',data:{labels:revenueRows.map(x=>x.label),datasets:[{data:revenueRows.map(x=>x.revenue),borderColor:'#EA580C',backgroundColor:'rgba(234,88,12,.1)',fill:true,tension:.38,pointRadius:3,pointBackgroundColor:'#EA580C',borderWidth:2}]},options:{responsive:true,maintainAspectRatio:false,plugins:{legend:{display:false},tooltip:{callbacks:{label:(ctx)=>' Rp '+new Intl.NumberFormat('id-ID').format(ctx.raw)}}},scales:{x:{grid:{display:false},border:{display:false},ticks:{color:'#6B7280'}},y:{beginAtZero:true,grid:{color:gridColor},border:{display:false},ticks:{color:'#6B7280',callback:(v)=>v>=1000000?(v/1000000)+' jt':(v/1000)+' rb'}}}}});
new Chart(document.getElementById('serviceChart'),{type:'bar',data:{labels:serviceRows.map(x=>x.name.length>18?x.name.slice(0,18)+'…':x.name),datasets:[{data:serviceRows.map(x=>x.count),backgroundColor:['#EA580C','#FB923C','#FDBA74','#FED7AA','#FFEDD5'],borderRadius:6,maxBarThickness:28}]},options:{indexAxis:'y',responsive:true,maintainAspectRatio:false,plugins:{legend:{display:false}},scales:{x:{beginAtZero:true,ticks:{precision:0,color:'#6B7280'},grid:{color:gridColor},border:{display:false}},y:{grid:{display:false},border:{display:false},ticks:{color:'#4B5563'}}}}});

// Segarkan angka dashboard setelah 90 detik tanpa aktivitas,
// supaya booking baru dari aplikasi langsung terlihat tanpa muat ulang manual.
let lastActivity = Date.now();
['pointerdown', 'keydown', 'change', 'scroll'].forEach((eventName) => {
    document.addEventListener(eventName, () => { lastActivity = Date.now(); }, { passive: true });
});
setInterval(() => {
    if (document.visibilityState === 'visible' && Date.now() - lastActivity > 90000) {
        lastActivity = Date.now();
        window.location.reload();
    }
}, 15000);
</script>
@endpush
