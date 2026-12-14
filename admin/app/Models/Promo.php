<?php

namespace App\Models;

use Illuminate\Database\Eloquent\Model;

class Promo extends Model
{
    protected $fillable = ['title', 'description', 'code', 'discount_type', 'discount_value', 'service_id', 'vehicle_category', 'starts_at', 'ends_at', 'is_active', 'is_featured', 'is_selectable'];

    protected function casts(): array
    {
        return ['starts_at' => 'datetime', 'ends_at' => 'datetime', 'is_active' => 'boolean', 'is_featured' => 'boolean', 'is_selectable' => 'boolean'];
    }

    public function service()
    {
        return $this->belongsTo(Service::class);
    }

    public function getStatusLabelAttribute(): string
    {
        if (! $this->is_active || $this->ends_at->isPast()) {
            return 'Berakhir';
        }

        return $this->starts_at->isFuture() ? 'Terjadwal' : 'Aktif';
    }
}
