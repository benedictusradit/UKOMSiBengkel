# Kontrak API SI Bengkel

Base URL: `http://10.0.2.2:8000/api`
Semua field JSON memakai `snake_case`, integer rupiah, dan waktu zona `Asia/Jakarta`.
Sukses: `{"data": ...}`. Daftar paginasi: `{"data": [...], "meta": {...}}`.
Error: `{"message":"...","errors":{"field":["..."]}}`.

Kode status: 200, 201, 202, 401, 403, 404, 409, 422, 429, 502, 503.

## Auth

### GET /auth/turnstile-config
Publik. Mengembalikan `enabled`, `site_key`, dan `hostname` publik untuk widget Cloudflare Turnstile. Secret Key tidak pernah dikirim ke aplikasi. `hostname` default-nya `api.sibengkel.com` dan dapat diubah lewat `CLOUDFLARE_TURNSTILE_HOSTNAME`. Jika Site Key dan Secret Key belum dipasang, Turnstile nonaktif; jika hanya salah satunya terpasang, endpoint mengembalikan 503.

Untuk mengaktifkan, buat widget Turnstile di Cloudflare Dashboard, daftarkan hostname domain API yang dipakai aplikasi, lalu isi `CLOUDFLARE_TURNSTILE_SITE_KEY` dan `CLOUDFLARE_TURNSTILE_SECRET_KEY` di environment Laravel. Setelah mengubah environment, jalankan `php artisan config:clear` (atau rebuild config cache). Jangan pernah menaruh Secret Key di aplikasi Android.

Untuk pengujian lokal cepat saja, Cloudflare menyediakan pasangan key resmi yang selalu lolos: Site Key `1x00000000000000000000AA` dan Secret Key `1x0000000000000000000000000000000AA`. Jangan gunakan key pengujian di produksi.

### POST /auth/register
Publik, dibatasi 10 request/menit/IP. Saat `OTP_ENABLED=true`, membuat akun belum terverifikasi dan mengirim OTP email. Saat dinonaktifkan, perilaku lama (langsung aktif dan mendapat token) dipakai.
Request:
```json
{"name":"Pelanggan Uji","email":"baru@sibengkel.test","phone":"08123456789","password":"password123","password_confirmation":"password123","captcha_token":"<token Turnstile>"}
```
`captcha_token` wajib ketika Turnstile dikonfigurasi. Server memvalidasi token ke Cloudflare Siteverify sebelum membuat akun.
Response 202 saat OTP aktif:
```json
{"data":{"otp_required":true,"email":"baru@sibengkel.test","message":"Kode OTP telah dikirim ke email Anda."}}
```

Response 201 saat OTP nonaktif:
```json
{"data":{"token":"1|...","user":{"id":1,"name":"Pelanggan Uji","email":"baru@sibengkel.test","phone":"08123456789","role":"customer"}}}
```

### POST /auth/login
Publik, hanya customer, dibatasi 10 request/menit/IP.
Request `{"email":"uji@sibengkel.test","password":"PasswordUji123!","captcha_token":"<token Turnstile>"}`.
Response `{"data":{"token":"1|...","user":{...}}}`.

### POST /auth/google
Publik, dibatasi 10 request/menit/IP. Memerlukan `id_token` Google dan, saat Turnstile aktif, `captcha_token`.

### POST /auth/logout
Bearer token. Menghapus token aktif. Response 200 `{"data":{"message":"Berhasil logout."}}`.

### GET /auth/me
Bearer token. Response 200 berisi data diri customer.

### PUT /auth/profile
Body `{"name":"Nama Baru","phone":"08123456789"}`.

### PUT /auth/password
Body `{"current_password":"PasswordUji123!","password":"PasswordBaru123!","password_confirmation":"PasswordBaru123!"}`.

### POST /auth/verify-email
Publik, dibatasi 10 request/menit/IP. Request `{"email":"baru@sibengkel.test","code":"123456"}`. OTP 6 digit berlaku 10 menit dan maksimal 5 percobaan. Sukses 200 mengembalikan token dan user seperti login.

### POST /auth/resend-email-otp
Publik, dibatasi 5 request/menit/IP. Request `{"email":"baru@sibengkel.test"}`. Kode baru dapat diminta setiap 60 detik.

Saat OTP aktif, akun yang belum diverifikasi tidak dapat login. Aktifkan dengan `OTP_ENABLED=true`; `.env.example` tetap memakai `false` agar server lain tidak berubah otomatis.

## Publik

### GET /services?kategori=motor
Tanpa autentikasi. `kategori` opsional `motor|mobil`. Response berisi `id`, `name`, `description`, `vehicle_category`, `price`, `starting_price`, `is_active`.

### GET /promos
Tanpa autentikasi. Hanya promo aktif dalam periode. Setiap item mencakup `is_featured` dan `is_selectable`.

### GET /workshop
Response berisi nama, alamat, telepon, WhatsApp, jam operasional, interval slot, kapasitas, dan maksimal hari ke depan.

### GET /slots?tanggal=2026-11-25&kategori=motor
Tanpa autentikasi. Response 200 `{"data":[{"time":"08:00","available":true,"remaining_capacity":3}]}`. Hari libur menghasilkan `{"data":[],"message":"Bengkel libur pada tanggal tersebut."}`.

## Kendaraan

Semua endpoint kendaraan memakai Bearer token customer.

- `GET /vehicles`
- `POST /vehicles`: `{"brand":"Honda","model":"Vario","year":2024,"license_plate":"B 1234 XYZ","category":"motor","is_default":true}`
- `PUT /vehicles/{id}`: ubah merek/nama/tahun/kategori/default. Plat tidak dapat diubah.
- `DELETE /vehicles/{id}`: ditolak 409 bila kendaraan masih punya booking aktif.
- `PATCH /vehicles/{id}/default`

## Booking

Semua endpoint booking memakai Bearer token customer.

### POST /bookings/estimate
Request `{"vehicle_id":1,"service_id":1,"promo_id":null,"promo_code":"OLI20"}`.
Response `{"data":{"normal_price":75000,"discount_amount":15000,"estimated_total":60000}}`.

### POST /bookings
Request:
```json
{"vehicle_id":1,"service_id":1,"scheduled_date":"2026-11-25","scheduled_time":"08:00","notes":"Suara mesin kasar","promo_id":null,"promo_code":"OLI20"}
```
Response 201 berisi detail booking. Harga dan promo dihitung server. 409: kendaraan punya booking aktif atau slot penuh. 422: jadwal di luar jam buka/tanggal lewat/maksimum hari.

### GET /bookings?status=semua&per_page=10
`status`: `semua`, `menunggu`, `dikonfirmasi`, `sedang_servis`, `selesai`, `dibatalkan`. Urutan terbaru. Response paginasi.

### GET /bookings/{id}
Berisi detail, garis waktu status, kendaraan, biaya, pembatalan, dan ulasan. 403 bila bukan milik customer.
Jika pembayaran pernah dibuat, respons juga memuat `payment` berisi `method`, `status`, `amount`, dan `expires_at`. Nilainya tidak dibuat untuk booking tanpa transaksi pembayaran.

## Pembayaran Midtrans

Semua endpoint pembayaran pelanggan memakai Bearer token. Kunci server hanya digunakan Laravel; jangan masukkan ke aplikasi Android. Sandbox aktif secara default melalui `MIDTRANS_IS_PRODUCTION=false`.

### GET /payments/options
Mengembalikan daftar nama `PaymentChannel` yang dikonfigurasi pada `MIDTRANS_ACTIVE_CHANNELS`, contohnya `["QRIS","BCA_VA","GOPAY"]`.

### POST /bookings/{id}/payments
Request `{"preferred_channel":"QRIS"}`. Kanal harus ada dalam konfigurasi aktif. Nominal selalu diambil dari `bookings.estimated_total`, bukan dari data nominal yang dikirim aplikasi. Masa transaksi disetel 30 menit.

Respons 201 berisi `booking_id`, `method`, `status`, `amount`, `discount_amount`, `expires_at`, `redirect_url`, dan `payment_detail`. Ada dua jalur transaksi:

- `QRIS`, `BCA_VA`, `BNI_VA`, `BRI_VA`, `PERMATA_VA`, `MANDIRI_VA`, `ALFAMART`, `INDOMARET`, `SHOPEEPAY` dibuat lewat **Core API** (`POST /v2/charge`). `redirect_url` bernilai `null` dan `payment_detail` berisi data yang dirender langsung oleh aplikasi:
  - QRIS: `{"type":"qris","acquirer":"gopay","qr_image_url":"https://api.sandbox.midtrans.com/.../qr-code","qr_string":"000201..."}`
  - Virtual Account: `{"type":"va","bank":"bca","va_number":"812785002530231"}`
  - Mandiri Bill: `{"type":"echannel","bank":"mandiri","bill_key":"778347787706","biller_code":"70012"}`
  - Gerai (Alfamart/Indomaret): `{"type":"cstore","store":"alfamart","payment_code":"1234567890123456"}`. Aplikasi menampilkan kode pembayaran yang dibayarkan tunai di kasir gerai.
  - ShopeePay: `{"type":"shopeepay","deeplink":"https://simulator.sandbox.midtrans.com/shopeepay/deeplink/..."}`. Aplikasi menampilkan tombol Buka ShopeePay yang membuka aplikasi/tautan pembayaran ShopeePay.
- `GOPAY`, `OVO`, `DANA`, `CARD` dibuat lewat **Snap**. `payment_detail` bernilai `null` dan aplikasi Android menampilkan `redirect_url` pada WebView internal (bukan Chrome), lalu kembali otomatis setelah pembayaran dikonfirmasi.

Catatan: `OVO` dan `DANA` memakai `enabled_payments` masing-masing (`ovo`, `dana`) pada Snap sehingga keduanya punya opsi sendiri di aplikasi.

Contoh `MIDTRANS_ACTIVE_CHANNELS` yang dipakai aplikasi: `QRIS,BCA_VA,BNI_VA,BRI_VA,PERMATA_VA,MANDIRI_VA,GOPAY,OVO,DANA,SHOPEEPAY,ALFAMART,INDOMARET`. Menambah kanal baru cukup dengan menambahkan namanya pada daftar tersebut; kanal lama tetap tersedia.

Core API pada Sandbox langsung aktif. Untuk Production, ajukan aktivasi Core API ke Midtrans lebih dulu, lalu pastikan setiap kanal pada `MIDTRANS_ACTIVE_CHANNELS` sudah aktif di dashboard Midtrans.

### GET /bookings/{id}/payments
Mengambil status transaksi terakhir dari Midtrans Core API (atau status lokal jika transaksi Snap belum dimulai). Host Core API berbeda dari host Snap checkout. Pelanggan hanya dapat membaca pembayaran milik booking sendiri.

### POST /bookings/{id}/payments/retry
Membuat ulang checkout dengan kanal transaksi terakhir setelah transaksi sebelumnya gagal atau kedaluwarsa.

Status yang disimpan: `pending`, `paid`, `failed`, `expired`, `refund_required`, `refunded`.

### POST /payments/midtrans/notification
Endpoint callback Midtrans tanpa Bearer token. Signature dan gross amount diverifikasi menggunakan server key sebelum status lokal diubah. Pasang URL publik HTTPS ini di pengaturan notifikasi Midtrans: `https://<domain-server>/api/payments/midtrans/notification`.

Setelah mengisi `MIDTRANS_SERVER_KEY` di `.env`, jalankan migrasi `php artisan migrate`. Atur `MIDTRANS_ACTIVE_CHANNELS` agar hanya memuat metode yang sudah diaktifkan pada akun Midtrans, menggunakan nama enum di atas.

### POST /bookings/{id}/cancel
Request `{"reason":"Ada jadwal lain"}`. Hanya `Menunggu Konfirmasi`, else 409.

### POST /bookings/{id}/review
Request `{"rating":5,"comment":"Pelayanan sangat baik"}`. Hanya booking Selesai milik sendiri. 409 bila sudah ulas.

## Statistik

### GET /stats
Response:
```json
{"data":{"total_servis":12,"servis_selesai":8}}
```
`total_servis` menghitung semua booking kecuali Dibatalkan; `servis_selesai` menghitung status Selesai.
