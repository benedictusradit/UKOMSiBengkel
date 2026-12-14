<?php

namespace App\Models;

use App\Enums\BookingStatus;
use Illuminate\Database\Eloquent\Model;

class Booking extends Model
{
    protected $fillable = ['booking_code', 'user_id', 'vehicle_id', 'vehicle_snapshot', 'service_id', 'service_name', 'scheduled_date', 'scheduled_time', 'notes', 'promo_id', 'promo_code', 'normal_price', 'discount_amount', 'estimated_total', 'final_total', 'status', 'admin_notes', 'cancel_reason', 'cancelled_by', 'cancelled_at', 'completed_at'];

    protected function casts(): array
    {
        return ['vehicle_snapshot' => 'array', 'scheduled_date' => 'date', 'cancelled_at' => 'datetime', 'completed_at' => 'datetime'];
    }

    public function user()
    {
        return $this->belongsTo(User::class);
    }

    public function vehicle()
    {
        return $this->belongsTo(Vehicle::class);
    }

    public function service()
    {
        return $this->belongsTo(Service::class);
    }

    public function logs()
    {
        return $this->hasMany(BookingStatusLog::class)->latest('created_at');
    }

    public function review()
    {
        return $this->hasOne(Review::class);
    }

    public function payments()
    {
        return $this->hasMany(BookingPayment::class);
    }

    public function latestPayment()
    {
        return $this->hasOne(BookingPayment::class)->latestOfMany();
    }

    public function paidPayment()
    {
        return $this->hasOne(BookingPayment::class)->where('status', 'paid')->latestOfMany();
    }
    public function getStatusLabelAttribute(): string
    {
        return BookingStatus::from($this->status)->label();
    }

    public function getStatusBadgeAttribute(): string
    {
        return BookingStatus::from($this->status)->badgeClass();
    }

    public function getBillTotalAttribute(): int
    {
        return (int) ($this->final_total ?? $this->estimated_total);
    }

    public function getPaymentStateAttribute(): string
    {
        if ($this->paidPayment) {
            return 'paid';
        }

        $payment = $this->latestPayment;

        if (! $payment) {
            return 'unpaid';
        }

        if ($payment->status === 'pending') {
            return $payment->expires_at === null || $payment->expires_at->isFuture() ? 'pending' : 'expired';
        }

        return $payment->status === 'expired' ? 'expired' : 'failed';
    }

    public function getPaymentLabelAttribute(): string
    {
        return match ($this->payment_state) {
            'paid' => 'Lunas',
            'pending' => 'Menunggu pembayaran',
            'expired' => 'Kedaluwarsa',
            'failed' => 'Gagal',
            default => 'Belum dibayar',
        };
    }

    public function getPaymentBadgeAttribute(): string
    {
        return match ($this->payment_state) {
            'paid' => 'paid',
            'pending' => 'waiting',
            'expired', 'failed' => 'failed',
            default => 'unpaid',
        };
    }
    public function scopeActive($query)
    {
        return $query->whereIn('status', BookingStatus::activeValues());
    }

    public function scopeTotalService($query)
    {
        return $query->where('status', '!=', BookingStatus::Dibatalkan->value);
    }

    public function scopeRevenue($query)
    {
        return $query->where('status', BookingStatus::Selesai->value);
    }
}
