<?php

return [

    /*
    |--------------------------------------------------------------------------
    | Third Party Services
    |--------------------------------------------------------------------------
    |
    | This file is for storing the credentials for third party services such
    | as Mailgun, Postmark, AWS and more. This file provides the de facto
    | location for this type of information, allowing packages to have
    | a conventional file to locate the various service credentials.
    |
    */

    'postmark' => [
        'key' => env('POSTMARK_API_KEY'),
    ],

    'resend' => [
        'key' => env('RESEND_API_KEY'),
    ],

    'ses' => [
        'key' => env('AWS_ACCESS_KEY_ID'),
        'secret' => env('AWS_SECRET_ACCESS_KEY'),
        'region' => env('AWS_DEFAULT_REGION', 'us-east-1'),
    ],

    'slack' => [
        'notifications' => [
            'bot_user_oauth_token' => env('SLACK_BOT_USER_OAUTH_TOKEN'),
            'channel' => env('SLACK_BOT_USER_DEFAULT_CHANNEL'),
        ],
    ],

    'google' => [
        'client_id' => env('GOOGLE_CLIENT_ID'),
    ],

    'cloudflare_turnstile' => [
        'site_key' => env('CLOUDFLARE_TURNSTILE_SITE_KEY'),
        'secret_key' => env('CLOUDFLARE_TURNSTILE_SECRET_KEY'),
        'hostname' => env('CLOUDFLARE_TURNSTILE_HOSTNAME', 'api.sibengkel.com'),
    ],

    'email_otp' => [
        'enabled' => env('OTP_ENABLED', false),
        'expires_minutes' => 10,
        'resend_seconds' => 60,
        'max_attempts' => 5,
    ],

    'midtrans' => [
        'server_key' => env('MIDTRANS_SERVER_KEY'),
        'client_key' => env('MIDTRANS_CLIENT_KEY'),
        'is_production' => env('MIDTRANS_IS_PRODUCTION', false),
        // QRIS, Virtual Account, gerai (Alfamart/Indomaret), dan ShopeePay dibuat
        // lewat Core API sehingga detailnya bisa dirender langsung di aplikasi.
        // Kanal e-wallet lain (GOPAY, OVO, DANA) memakai halaman Snap di WebView.
        // Daftar ini hanya menambah kanal; kanal lama tidak diubah.
        'active_channels' => array_values(array_filter(array_map(
            'trim',
            explode(',', env(
                'MIDTRANS_ACTIVE_CHANNELS',
                'QRIS,BCA_VA,BNI_VA,BRI_VA,PERMATA_VA,MANDIRI_VA,GOPAY,OVO,DANA,SHOPEEPAY,ALFAMART,INDOMARET'
            ))
        ))),
        'qris_acquirer' => env('MIDTRANS_QRIS_ACQUIRER', 'gopay'),
        'base_url' => env('MIDTRANS_IS_PRODUCTION', false)
            ? 'https://app.midtrans.com'
            : 'https://app.sandbox.midtrans.com',
        'api_base_url' => env('MIDTRANS_IS_PRODUCTION', false)
            ? 'https://api.midtrans.com'
            : 'https://api.sandbox.midtrans.com',
    ],

];
