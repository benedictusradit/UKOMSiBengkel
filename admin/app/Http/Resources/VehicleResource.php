<?php

namespace App\Http\Resources;

use Illuminate\Http\Resources\Json\JsonResource;

class VehicleResource extends JsonResource
{
    public function toArray($request): array
    {
        return [
            'id' => $this->id,
            'brand' => $this->brand,
            'model' => $this->model,
            'year' => (int) $this->year,
            'license_plate' => $this->license_plate,
            'plate_normalized' => $this->plate_normalized,
            'category' => $this->category,
            'is_default' => (bool) $this->is_default,
        ];
    }
}
