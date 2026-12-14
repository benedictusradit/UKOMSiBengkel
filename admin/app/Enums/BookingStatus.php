<?php

namespace App\Enums;

enum BookingStatus: string
{
    case Menunggu = 'menunggu';
    case Dikonfirmasi = 'dikonfirmasi';
    case SedangServis = 'sedang_servis';
    case Selesai = 'selesai';
    case Dibatalkan = 'dibatalkan';

    public function label(): string
    {
        return match ($this) {
            self::Menunggu => 'Menunggu Konfirmasi',
            self::Dikonfirmasi => 'Dikonfirmasi',
            self::SedangServis => 'Sedang Servis',
            self::Selesai => 'Selesai',
            self::Dibatalkan => 'Dibatalkan',
        };
    }

    public function badgeClass(): string
    {
        return match ($this) {
            self::Menunggu => 'waiting',
            self::Dikonfirmasi => 'confirmed',
            self::SedangServis => 'in-progress',
            self::Selesai => 'completed',
            self::Dibatalkan => 'cancelled',
        };
    }

    public function next(): ?self
    {
        return match ($this) {
            self::Menunggu => self::Dikonfirmasi,
            self::Dikonfirmasi => self::SedangServis,
            self::SedangServis => self::Selesai,
            default => null,
        };
    }

    public static function activeValues(): array
    {
        return [self::Menunggu->value, self::Dikonfirmasi->value, self::SedangServis->value];
    }
}
