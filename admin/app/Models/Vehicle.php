<?php

namespace App\Models;

use Illuminate\Database\Eloquent\Model;

class Vehicle extends Model
{
    protected $fillable = ['user_id', 'brand', 'model', 'year', 'license_plate', 'plate_normalized', 'category', 'is_default'];

    protected static function booted(): void
    {
        static::saving(function (Vehicle $vehicle): void {
            $vehicle->plate_normalized = preg_replace('/[^A-Z0-9]/', '', strtoupper($vehicle->license_plate));
        });
    }

    public function user()
    {
        return $this->belongsTo(User::class);
    }

    public function bookings()
    {
        return $this->hasMany(Booking::class);
    }
}
