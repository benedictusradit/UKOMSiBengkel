<?php

namespace App\Models;

use Illuminate\Database\Eloquent\Model;

class Service extends Model
{
    protected $fillable = ['name', 'description', 'vehicle_category', 'price', 'is_active', 'sort_order'];

    protected function casts(): array
    {
        return ['is_active' => 'boolean', 'price' => 'integer'];
    }

    public function bookings()
    {
        return $this->hasMany(Booking::class);
    }

    public function getStartingPriceAttribute(): int
    {
        return (int) static::query()
            ->where('is_active', true)
            ->where('name', $this->name)
            ->min('price');
    }
}
