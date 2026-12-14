<!doctype html>
<html lang="id">
<head>
    <meta charset="utf-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <meta name="csrf-token" content="{{ csrf_token() }}">
    <title>@yield('title', 'Admin') · {{ setting('shop_name', 'SI BENGKEL') }}</title>
    <link href="https://cdn.jsdelivr.net/npm/bootstrap@5.3.3/dist/css/bootstrap.min.css" rel="stylesheet">
    <link href="https://cdn.jsdelivr.net/npm/bootstrap-icons@1.11.3/font/bootstrap-icons.min.css" rel="stylesheet">
    <style>
        :root{--primary:#EA580C;--primary-dark:#C2410C;--primary-light:#FFEDD5;--sidebar:#111827;--ink:#111827;--muted:#6B7280;--canvas:#F3F4F6;--line:#E5E7EB;--white:#fff;--radius:16px}
        *{box-sizing:border-box}body{margin:0;background:var(--canvas);color:var(--ink);font-family:Inter,-apple-system,BlinkMacSystemFont,"Segoe UI",sans-serif;font-size:14px;min-width:320px}
        a{color:inherit;text-decoration:none}.admin-shell{min-height:100vh}.sidebar{width:260px;position:fixed;inset:0 auto 0 0;background:var(--sidebar);color:#F9FAFB;padding:23px 15px;z-index:1040;display:flex;flex-direction:column;transition:transform .25s ease}
        .brand{display:flex;align-items:center;gap:12px;padding:4px 10px 24px}.brand-mark{width:42px;height:42px;flex:0 0 42px;display:grid;place-items:center}.brand-mark img{width:42px;height:42px;display:block}.brand-name{font-weight:800;font-size:16px;letter-spacing:.3px}.brand-caption{font-size:11px;color:#9CA3AF;margin-top:2px}
        .nav-label{padding:9px 12px 7px;text-transform:uppercase;letter-spacing:1px;color:#6B7280;font-size:10px;font-weight:800}.side-nav{display:grid;gap:4px}.side-link{min-height:42px;padding:0 12px;border-radius:10px;display:flex;align-items:center;gap:12px;color:#D1D5DB;font-weight:600;transition:background .15s,color .15s}.side-link i{width:19px;font-size:17px;text-align:center}.side-link:hover{background:#1F2937;color:#fff}.side-link.active{background:var(--primary);color:var(--ink)}.side-link .count{margin-left:auto;background:#fff;color:var(--primary-dark);font-size:11px;font-weight:800;border-radius:999px;min-width:21px;padding:2px 6px;text-align:center}
        .sidebar-footer{margin-top:auto;border-top:1px solid #293241;padding:14px 5px 0}.sidebar-overlay{display:none}
        .main-wrap{margin-left:260px;min-height:100vh}.topbar{height:76px;background:#fff;border-bottom:1px solid var(--line);display:flex;align-items:center;justify-content:space-between;padding:0 32px;position:sticky;top:0;z-index:1020}.topbar-left,.topbar-right{display:flex;align-items:center;gap:15px}.page-eyebrow{font-size:12px;color:var(--muted)}.topbar-date{color:var(--muted);font-size:13px}.avatar{height:38px;width:38px;border-radius:12px;background:var(--primary-light);color:var(--primary-dark);font-weight:800;display:grid;place-items:center}.admin-name{font-size:13px;font-weight:700}.admin-role{font-size:11px;color:var(--muted);margin-top:1px}.content{max-width:1600px;margin:0 auto;padding:30px 32px 48px}.page-heading{display:flex;justify-content:space-between;align-items:flex-start;gap:20px;margin-bottom:24px}.page-heading h1{font-size:25px;font-weight:800;letter-spacing:-.6px;margin:0 0 7px}.page-heading p{margin:0;color:var(--muted);font-size:14px}.page-date{display:inline-flex;align-items:center;gap:8px;color:#4B5563;background:#fff;border:1px solid var(--line);padding:10px 13px;border-radius:11px;font-weight:600}
        .card{border:1px solid #ECEEF1;border-radius:var(--radius);box-shadow:0 3px 14px rgba(17,24,39,.035);background:#fff}.card-header-clean{display:flex;justify-content:space-between;align-items:center;padding:19px 21px 13px}.card-title{font-size:15px;font-weight:750;margin:0}.card-subtitle{color:var(--muted);font-size:12px;margin:4px 0 0}.card-body{padding:18px 21px 21px}.stat-card{padding:19px;min-height:130px;position:relative;overflow:hidden}.stat-top{display:flex;align-items:center;justify-content:space-between;color:var(--muted);font-weight:600;font-size:13px}.stat-icon{width:38px;height:38px;border-radius:12px;display:grid;place-items:center;font-size:18px}.stat-value{font-size:25px;letter-spacing:-.6px;font-weight:800;margin-top:14px;line-height:1.15}.stat-note{font-size:11px;color:var(--muted);margin-top:6px}.icon-orange{background:#FFF1E9;color:var(--primary)}.icon-blue{background:#EAF2FF;color:#2563EB}.icon-green{background:#EAF8EF;color:#16803C}.icon-purple{background:#F2ECFF;color:#7C3AED}.icon-amber{background:#FFF7DF;color:#B45309}
        .btn{font-size:14px;font-weight:650;border-radius:9px;padding:9px 13px}.btn-primary{background:var(--primary);border-color:var(--primary);color:var(--ink)}.btn-primary:hover,.btn-primary:focus{background:var(--primary-dark);border-color:var(--primary-dark);color:#fff}.btn-outline-primary{color:var(--primary-dark);border-color:#FDBA74}.btn-outline-primary:hover{background:var(--primary-dark);border-color:var(--primary-dark);color:#fff}.btn-light{border:1px solid var(--line);background:#fff}.btn-icon{width:37px;height:37px;display:inline-grid;place-items:center;padding:0}
        .table{margin:0;vertical-align:middle}.table thead th{background:#F9FAFB;color:#6B7280;text-transform:uppercase;font-size:10px;letter-spacing:.65px;font-weight:800;border-bottom:1px solid var(--line);padding:12px 15px;white-space:nowrap}.table tbody td{padding:13px 15px;border-color:#F0F1F3;font-size:13px}.table tbody tr:last-child td{border-bottom:0}.table-responsive{border-radius:0 0 var(--radius) var(--radius)}.table-code{font-weight:800;color:#374151}.table-main{font-weight:700;color:#1F2937}.table-meta{font-size:11px;color:var(--muted);margin-top:3px}.status-badge{display:inline-flex;align-items:center;white-space:nowrap;border-radius:99px;padding:5px 9px;font-size:11px;font-weight:750}.status-badge:before{content:"";width:6px;height:6px;border-radius:50%;background:currentColor;margin-right:6px}.status-badge.waiting{background:#FEF3C7;color:#92400E}.status-badge.confirmed{background:#DBEAFE;color:#1D4ED8}.status-badge.in-progress{background:#FFEDD5;color:#C2410C}.status-badge.completed{background:#DCFCE7;color:#166534}.status-badge.cancelled{background:#FEE2E2;color:#991B1B}.status-badge.paid{background:#DCFCE7;color:#166534}.status-badge.unpaid{background:#F3F4F6;color:#374151}.status-badge.failed{background:#FEE2E2;color:#991B1B}
        .filter-bar{display:flex;align-items:center;gap:9px;flex-wrap:wrap;padding:16px 20px;border-bottom:1px solid #F0F1F3}.form-control,.form-select{border:1px solid #D1D5DB;border-radius:9px;min-height:40px;font-size:13px}.form-control:focus,.form-select:focus{border-color:#FB923C;box-shadow:0 0 0 .2rem rgba(234,88,12,.12)}.search-wrap{position:relative;min-width:230px;flex:1;max-width:370px}.search-wrap i{position:absolute;left:12px;top:12px;color:#9CA3AF}.search-wrap input{padding-left:36px}.empty-state{text-align:center;padding:44px 20px;color:var(--muted)}.empty-icon{width:52px;height:52px;border-radius:16px;background:#F3F4F6;color:#9CA3AF;display:grid;place-items:center;font-size:23px;margin:0 auto 12px}        .pagination{margin:0}.page-link{color:#4B5563;font-size:13px}.active>.page-link,.page-link.active{background:var(--primary);border-color:var(--primary);color:var(--ink)}
        .alert{border-radius:11px;border:0;font-size:14px}.alert-success{background:#DCFCE7;color:#166534}.alert-danger{background:#FEE2E2;color:#991B1B}.form-label{font-size:13px;font-weight:700;color:#374151}.form-text{font-size:11px}.invalid-feedback{font-size:12px}.modal-content{border:0;border-radius:16px}.modal-header,.modal-footer{border-color:#F0F1F3}.modal-title{font-weight:750}.detail-list{display:grid;gap:0}.detail-row{display:flex;justify-content:space-between;gap:18px;padding:13px 0;border-bottom:1px solid #F0F1F3}.detail-row:last-child{border-bottom:0}.detail-label{color:var(--muted);font-size:13px}.detail-value{text-align:right;font-size:13px;font-weight:650}.timeline{position:relative;padding-left:22px}.timeline:before{content:"";position:absolute;left:5px;top:5px;bottom:8px;width:2px;background:#E5E7EB}.timeline-item{position:relative;padding:0 0 21px}.timeline-item:before{content:"";position:absolute;left:-21px;top:4px;width:10px;height:10px;border-radius:50%;background:var(--primary);border:2px solid #FFEDD5}.timeline-item:last-child{padding-bottom:0}
        .mobile-toggle{display:none}
        @media(max-width:1199px){.content{padding:25px 22px 40px}.topbar{padding:0 22px}.sidebar{width:244px}.main-wrap{margin-left:244px}}
        @media(max-width:767px){.sidebar{transform:translateX(-100%);width:270px}.sidebar.open{transform:translateX(0)}.sidebar-overlay.show{display:block;position:fixed;inset:0;background:rgba(17,24,39,.48);z-index:1030}.main-wrap{margin-left:0}.topbar{height:65px;padding:0 16px}.mobile-toggle{display:inline-grid}.content{padding:23px 15px 34px}.page-heading{margin-bottom:19px}.page-heading h1{font-size:22px}.page-date,.admin-info{display:none}.stat-card{min-height:116px;padding:15px}.stat-value{font-size:22px}.card-header-clean{padding:16px}.card-body{padding:15px}.filter-bar{padding:14px}.search-wrap{max-width:none;min-width:100%}.filter-bar .form-select,.filter-bar input[type=date]{flex:1;min-width:140px}.table thead th,.table tbody td{padding-left:12px;padding-right:12px}.topbar-right{gap:9px}}
    </style>
    @stack('head')
</head>
<body>
<div class="admin-shell">
    <aside class="sidebar" id="adminSidebar">
        <a class="brand" href="{{ route('admin.dashboard') }}">
            <span class="brand-mark"><img src="{{ asset('images/logo-roda.png') }}" alt="Logo {{ setting('shop_name', 'SI BENGKEL') }}" width="42" height="42"></span>
            <span><span class="brand-name">{{ setting('shop_name', 'SI BENGKEL') }}</span><span class="brand-caption d-block">ADMIN WORKSPACE</span></span>
        </a>
        <nav class="side-nav">
            <a href="{{ route('admin.dashboard') }}" class="side-link {{ request()->routeIs('admin.dashboard') ? 'active' : '' }}"><i class="bi bi-grid-1x2-fill"></i> Dashboard</a>
            <a href="{{ route('admin.bookings.index') }}" class="side-link {{ request()->routeIs('admin.bookings.*') || request()->is('admin/history') || request()->is('admin/reviews') ? 'active' : '' }}"><i class="bi bi-calendar2-check"></i> Booking @if(($waitingCount = \App\Models\Booking::where('status', \App\Enums\BookingStatus::Menunggu->value)->count()) > 0)<span class="count">{{ $waitingCount }}</span>@endif</a>
            <a href="{{ route('admin.transactions.index') }}" class="side-link {{ request()->routeIs('admin.transactions.*') ? 'active' : '' }}"><i class="bi bi-credit-card-2-front"></i> Transaksi</a>
            <a href="{{ route('admin.page', ['page' => 'customers']) }}" class="side-link {{ request()->route('page') === 'customers' || request()->routeIs('admin.customers.*') ? 'active' : '' }}"><i class="bi bi-people"></i> Pelanggan</a>
            <a href="{{ route('admin.page', ['page' => 'services']) }}" class="side-link {{ request()->route('page') === 'services' ? 'active' : '' }}"><i class="bi bi-tools"></i> Layanan & Harga</a>
            <a href="{{ route('admin.page', ['page' => 'promos']) }}" class="side-link {{ request()->route('page') === 'promos' ? 'active' : '' }}"><i class="bi bi-ticket-perforated"></i> Promo</a>
            <a href="{{ route('admin.page', ['page' => 'settings']) }}" class="side-link {{ request()->route('page') === 'settings' ? 'active' : '' }}"><i class="bi bi-gear"></i> Pengaturan</a>
        </nav>
        <div class="sidebar-footer">
            <div class="d-flex align-items-center gap-2 px-2">
                <span class="avatar" style="width:34px;height:34px">{{ mb_strtoupper(mb_substr(auth()->user()->name, 0, 1)) }}</span>
                <span class="flex-grow-1 overflow-hidden"><span class="d-block text-truncate fw-semibold" style="font-size:12px">{{ auth()->user()->name }}</span><span class="d-block text-secondary" style="font-size:11px">Administrator</span></span>
                <form method="POST" action="{{ route('admin.logout') }}" onsubmit="return confirm('Yakin ingin keluar dari panel admin?')">@csrf<button class="btn btn-link text-secondary p-1" title="Keluar"><i class="bi bi-box-arrow-right fs-5"></i></button></form>
            </div>
        </div>
    </aside>
    <div class="sidebar-overlay" id="sidebarOverlay"></div>
    <div class="main-wrap">
        <header class="topbar">
            <div class="topbar-left">
                <button class="btn btn-light btn-icon mobile-toggle" id="sidebarToggle" aria-label="Buka menu"><i class="bi bi-list fs-5"></i></button>
                <span class="page-eyebrow d-none d-sm-inline">Workspace <i class="bi bi-chevron-right mx-1"></i> <strong class="text-dark">@yield('breadcrumb', 'Admin')</strong></span>
            </div>
            <div class="topbar-right">
                <span class="topbar-date"><i class="bi bi-calendar3 me-1"></i>{{ now()->translatedFormat('l, d M Y') }}</span>
                <div class="avatar">{{ mb_strtoupper(mb_substr(auth()->user()->name, 0, 1)) }}</div>
                <div class="admin-info"><div class="admin-name">{{ auth()->user()->name }}</div><div class="admin-role">Administrator</div></div>
            </div>
        </header>
        <main class="content">
            @if(session('success'))<div class="alert alert-success d-flex align-items-center gap-2 mb-4"><i class="bi bi-check-circle-fill"></i><span>{{ session('success') }}</span></div>@endif
            @if($errors->any())<div class="alert alert-danger d-flex align-items-start gap-2 mb-4"><i class="bi bi-exclamation-circle-fill mt-1"></i><div><strong>Periksa kembali data Anda.</strong><ul class="mb-0 mt-1 ps-3">@foreach($errors->all() as $error)<li>{{ $error }}</li>@endforeach</ul></div></div>@endif
            @yield('content')
        </main>
    </div>
</div>
<script src="https://cdn.jsdelivr.net/npm/bootstrap@5.3.3/dist/js/bootstrap.bundle.min.js"></script>
<script>
(()=>{const sidebar=document.getElementById('adminSidebar'),overlay=document.getElementById('sidebarOverlay');const close=()=>{sidebar?.classList.remove('open');overlay?.classList.remove('show')};document.getElementById('sidebarToggle')?.addEventListener('click',()=>{sidebar.classList.toggle('open');overlay.classList.toggle('show')});overlay?.addEventListener('click',close);window.addEventListener('resize',()=>{if(innerWidth>767)close()})})();
(()=>{const errors=@json($errors->messages());for(const [field,messages] of Object.entries(errors)){const htmlName=field.replace(/\.(\w+)/g,'[$1]');const control=[...document.querySelectorAll('input[name],select[name],textarea[name]')].find(element=>element.name===field||element.name===htmlName);if(!control)continue;control.classList.add('is-invalid');const feedback=document.createElement('div');feedback.className='invalid-feedback d-block';feedback.textContent=messages[0];const target=control.parentElement?.classList.contains('input-group')?control.parentElement:control;target.insertAdjacentElement('afterend',feedback)}})();
</script>
@stack('scripts')
</body>
</html>
