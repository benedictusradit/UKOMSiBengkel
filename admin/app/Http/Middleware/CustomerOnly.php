<?php

namespace App\Http\Middleware;

use Closure;
use Illuminate\Http\Request;

class CustomerOnly
{
    public function handle(Request $request, Closure $next)
    {
        if (! $request->user() || $request->user()->role !== 'customer') {
            return response()->json(['message' => 'Endpoint ini khusus akun customer.', 'errors' => []], 403);
        }
        return $next($request);
    }
}
