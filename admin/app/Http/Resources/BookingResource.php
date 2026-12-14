<?php

namespace App\Http\Resources;

use App\Enums\BookingStatus;
use Illuminate\Http\Resources\Json\JsonResource;

class BookingResource extends JsonResource
{
    public function toArray($request): array
    {
        $status = BookingStatus::from($this->status);
        $timeline = $this->relationLoaded('logs') ? $this->logs->map(fn ($log) => [
            'from_status' => $log->from_status,
            'to_status' => $log->to_status,
            'status_label' => $log->to_status ? BookingStatus::tryFrom($log->to_status)?->label() : null,
            'changed_by' => $log->changedBy?->name,
            'note' => $log->note,
            'created_at' => $log->created_at?->toIso8601String(),
        ]) : null;

        return [
            'id' => $this->id,
            'booking_code' => $this->booking_code,
            'scheduled_date' => $this->scheduled_date?->format('Y-m-d'),
            'scheduled_time' => substr((string) $this->scheduled_time, 0, 5),
            'status' => $this->status,
            'status_label' => $status->label(),
            'notes' => $this->notes,
            'vehicle' => $this->vehicle_snapshot,
            'service_name' => $this->service_name,
            'promo_code' => $this->promo_code,
            'normal_price' => (int) $this->normal_price,
            'discount_amount' => (int) $this->discount_amount,
            'estimated_total' => (int) $this->estimated_total,
            'final_total' => $this->final_total === null ? null : (int) $this->final_total,
            'payment' => $this->whenLoaded('latestPayment', fn () => $this->latestPayment ? [
                'method' => $this->latestPayment->channel,
                'status' => $this->latestPayment->status,
                'amount' => (int) $this->latestPayment->amount,
                'expires_at' => $this->latestPayment->expires_at?->toIso8601String(),
            ] : null),
            'cancelled_by' => $this->cancelled_by,
            'cancelled_at' => $this->cancelled_at?->toIso8601String(),
            'cancel_reason' => $this->cancel_reason,
            'completed_at' => $this->completed_at?->toIso8601String(),
            'review' => $this->relationLoaded('review') && $this->review ? [
                'rating' => (int) $this->review->rating,
                'comment' => $this->review->comment,
                'created_at' => $this->review->created_at?->toIso8601String(),
            ] : null,
            'timeline' => $timeline,
        ];
    }
}
