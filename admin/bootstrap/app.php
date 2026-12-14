<?php

use Illuminate\Foundation\Application;
use Illuminate\Foundation\Configuration\Exceptions;
use Illuminate\Foundation\Configuration\Middleware;

return Application::configure(basePath: dirname(__DIR__))
    ->withRouting(
        web: __DIR__.'/../routes/web.php',
        api: __DIR__.'/../routes/api.php',
        commands: __DIR__.'/../routes/console.php',
        health: '/up',
    )
    ->withMiddleware(function (Middleware $middleware): void {
        $middleware->trustProxies(at: '*');
        $middleware->alias([
            'admin' => \App\Http\Middleware\AdminOnly::class,
            'customer' => \App\Http\Middleware\CustomerOnly::class,
        ]);
        $middleware->redirectGuestsTo(fn () => route('admin.login'));
        $middleware->redirectUsersTo(fn () => route('admin.dashboard'));
    })
    ->withExceptions(function (Exceptions $exceptions): void {
        $exceptions->render(function (\Throwable $e, $request) {
            if (! $request->is('api/*')) {
                return null;
            }
            if ($e instanceof \Illuminate\Auth\AuthenticationException) {
                return response()->json(['message' => 'Autentikasi diperlukan.', 'errors' => []], 401);
            }
            if ($e instanceof \Illuminate\Validation\ValidationException) {
                return response()->json(['message' => 'Data yang dikirim tidak valid.', 'errors' => $e->errors()], 422);
            }
            if ($e instanceof \Symfony\Component\HttpKernel\Exception\NotFoundHttpException
                || $e instanceof \Illuminate\Database\Eloquent\ModelNotFoundException) {
                return response()->json(['message' => 'Data tidak ditemukan.', 'errors' => []], 404);
            }
            if ($e instanceof \Symfony\Component\HttpKernel\Exception\HttpException) {
                return response()->json(['message' => $e->getMessage() ?: 'Permintaan tidak dapat diproses.', 'errors' => []], $e->getStatusCode());
            }
            report($e);
            return response()->json(['message' => 'Terjadi kesalahan pada server.', 'errors' => []], 500);
        });
    })->create();
