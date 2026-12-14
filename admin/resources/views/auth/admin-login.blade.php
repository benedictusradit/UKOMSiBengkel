<!doctype html>
<html lang="id">
<head>
    <meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
    <title>Masuk Admin · SI Bengkel</title>
    <link href="https://cdn.jsdelivr.net/npm/bootstrap@5.3.3/dist/css/bootstrap.min.css" rel="stylesheet">
    <link href="https://cdn.jsdelivr.net/npm/bootstrap-icons@1.11.3/font/bootstrap-icons.min.css" rel="stylesheet">
    <style>
        :root{--primary:#EA580C;--dark:#111827}*{box-sizing:border-box}body{margin:0;min-height:100vh;background:#F3F4F6;font-family:Inter,-apple-system,BlinkMacSystemFont,"Segoe UI",sans-serif;color:#111827}.login-shell{min-height:100vh;display:grid;grid-template-columns:1.05fr .95fr}.login-visual{position:relative;overflow:hidden;background:linear-gradient(145deg,#111827 0%,#1F2937 58%,#7C2D12 145%);color:#fff;padding:56px 9%;display:flex;flex-direction:column;justify-content:space-between}.login-visual:before,.login-visual:after{content:"";position:absolute;border-radius:50%;border:1px solid rgba(255,255,255,.09)}.login-visual:before{width:560px;height:560px;right:-190px;top:10%}.login-visual:after{width:400px;height:400px;right:-110px;top:20%}.brand{display:flex;gap:12px;align-items:center;position:relative;z-index:1}.brand-mark{height:44px;width:44px;display:grid;place-items:center;background:#EA580C;border-radius:14px;font-size:22px}.brand-title{font-weight:850;font-size:17px;letter-spacing:.4px}.brand-label{font-size:10px;color:#9CA3AF;letter-spacing:1.3px}.visual-copy{position:relative;z-index:1;max-width:530px;padding:50px 0}.visual-copy .tag{font-size:12px;font-weight:700;color:#FDBA74;background:rgba(234,88,12,.18);padding:8px 12px;border-radius:999px;display:inline-flex;gap:7px;align-items:center}.visual-copy h1{font-size:clamp(34px,4.2vw,56px);line-height:1.08;letter-spacing:-1.6px;font-weight:850;margin:24px 0 16px}.visual-copy p{font-size:16px;line-height:1.7;color:#D1D5DB;max-width:460px}.visual-foot{position:relative;z-index:1;color:#9CA3AF;font-size:12px}.login-panel{display:grid;place-items:center;padding:32px}.login-card{width:min(430px,100%);background:#fff;border:1px solid #E5E7EB;border-radius:20px;padding:38px;box-shadow:0 18px 55px rgba(17,24,39,.08)}.mobile-brand{display:none}.login-card h2{font-size:25px;font-weight:800;letter-spacing:-.6px;margin:0 0 8px}.login-card .intro{color:#6B7280;font-size:14px;margin-bottom:27px}.form-label{font-size:13px;font-weight:700;color:#374151}.form-control{border:1px solid #D1D5DB;border-radius:10px;min-height:47px;font-size:14px}.form-control:focus{border-color:#FB923C;box-shadow:0 0 0 .2rem rgba(234,88,12,.13)}.input-group-text{background:#fff;border-color:#D1D5DB;border-radius:0 10px 10px 0}.password-input{border-right:0;border-radius:10px 0 0 10px}.btn-login{height:48px;background:#EA580C;color:#fff;border:0;border-radius:10px;font-size:14px;font-weight:750}.btn-login:hover{background:#C2410C;color:#fff}.login-note{font-size:12px;color:#6B7280;text-align:center;margin-top:22px}.alert{border:0;border-radius:10px;font-size:13px}.form-check-input:checked{background-color:#EA580C;border-color:#EA580C}@media(max-width:800px){.login-shell{grid-template-columns:1fr}.login-visual{display:none}.login-panel{padding:22px}.login-card{padding:29px 23px}.mobile-brand{display:flex;align-items:center;gap:10px;margin-bottom:28px}.login-card h2{font-size:23px}}
        .btn-login{color:#111827}.btn-login:hover{color:#fff}
    </style>
</head>
<body>
<div class="login-shell">
    <section class="login-visual">
        <div class="brand"><div class="brand-mark"><i class="bi bi-wrench-adjustable-circle"></i></div><div><div class="brand-title">SI BENGKEL</div><div class="brand-label">ADMIN WORKSPACE</div></div></div>
        <div class="visual-copy"><span class="tag"><i class="bi bi-stars"></i> Pusat kendali bengkel</span><h1>Semua operasional,<br>lebih teratur.</h1><p>Kelola booking, pantau servis, dan berikan pengalaman terbaik bagi setiap pelanggan SI Bengkel.</p></div>
        <div class="visual-foot">© {{ now()->format('Y') }} SI Bengkel · Panel administrasi</div>
    </section>
    <main class="login-panel">
        <div class="login-card">
            <div class="mobile-brand"><div class="brand-mark" style="height:40px;width:40px;border-radius:12px;background:#EA580C;color:#fff;display:grid;place-items:center;font-size:20px"><i class="bi bi-wrench-adjustable-circle"></i></div><strong>SI BENGKEL</strong></div>
            <h2>Selamat datang 👋</h2><p class="intro">Masuk untuk mengelola operasional bengkel Anda.</p>
            @if($errors->any())<div class="alert alert-danger"><i class="bi bi-exclamation-circle me-1"></i>{{ $errors->first() }}</div>@endif
            <form method="POST" action="{{ route('admin.login.store') }}" novalidate>
                @csrf
                <div class="mb-3"><label class="form-label" for="email">Alamat email</label><input id="email" name="email" type="email" class="form-control @error('email') is-invalid @enderror" placeholder="nama@sibengkel.com" value="{{ old('email') }}" autocomplete="username" required autofocus>@error('email')<div class="invalid-feedback">{{ $message }}</div>@enderror</div>
                <div class="mb-3"><label class="form-label" for="password">Kata sandi</label><div class="input-group"><input id="password" name="password" type="password" class="form-control password-input @error('password') is-invalid @enderror" placeholder="Masukkan kata sandi" autocomplete="current-password" required><button class="input-group-text" type="button" id="togglePassword" aria-label="Tampilkan kata sandi"><i class="bi bi-eye"></i></button></div>@error('password')<div class="text-danger mt-1" style="font-size:12px">{{ $message }}</div>@enderror</div>
                <div class="d-flex justify-content-between align-items-center mb-4"><div class="form-check"><input class="form-check-input" id="remember" name="remember" type="checkbox" value="1"><label class="form-check-label text-secondary" for="remember" style="font-size:13px">Ingat saya</label></div><span class="text-secondary" style="font-size:12px">Akses khusus admin</span></div>
                <button class="btn btn-login w-100" type="submit">Masuk ke Dashboard <i class="bi bi-arrow-right ms-1"></i></button>
            </form>
            <div class="login-note"><i class="bi bi-shield-lock me-1"></i> Halaman ini hanya untuk administrator bengkel.</div>
        </div>
    </main>
</div>
<script>document.getElementById('togglePassword').addEventListener('click',function(){const input=document.getElementById('password');const show=input.type==='password';input.type=show?'text':'password';this.innerHTML=show?'<i class="bi bi-eye-slash"></i>':'<i class="bi bi-eye"></i>';this.setAttribute('aria-label',show?'Sembunyikan kata sandi':'Tampilkan kata sandi')});</script>
</body>
</html>
