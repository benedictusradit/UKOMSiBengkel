<?php

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

return new class extends Migration
{
    public function up(): void
    {
        Schema::table('booking_payments', function (Blueprint $table) {
            // Detail pembayaran dari Midtrans Core API (QR string, URL gambar QR,
            // nomor virtual account, atau bill key Mandiri) agar aplikasi dapat
            // menampilkan instruksi bayar tanpa membuka browser.
            $table->json('payment_detail')->nullable();
        });
    }

    public function down(): void
    {
        Schema::table('booking_payments', function (Blueprint $table) {
            $table->dropColumn('payment_detail');
        });
    }
};
