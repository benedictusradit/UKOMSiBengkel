<?php

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

return new class extends Migration
{
    public function up(): void
    {
        Schema::table('promos', function (Blueprint $table) {
            if (! Schema::hasColumn('promos', 'is_featured')) {
                $table->boolean('is_featured')->default(true);
            }
            if (! Schema::hasColumn('promos', 'is_selectable')) {
                $table->boolean('is_selectable')->default(true);
            }
        });

        Schema::table('bookings', function (Blueprint $table) {
            if (! Schema::hasColumn('bookings', 'cancelled_by')) {
                $table->string('cancelled_by', 20)->nullable();
            }
            if (! Schema::hasColumn('bookings', 'cancelled_at')) {
                $table->timestamp('cancelled_at')->nullable();
            }
        });

        Schema::table('reviews', function (Blueprint $table) {
            $table->unsignedTinyInteger('rating')->nullable()->change();
        });
    }

    public function down(): void
    {
        Schema::table('promos', function (Blueprint $table) {
            $table->dropColumn(['is_featured', 'is_selectable']);
        });
        Schema::table('bookings', function (Blueprint $table) {
            $table->dropColumn(['cancelled_by', 'cancelled_at']);
        });
    }
};
