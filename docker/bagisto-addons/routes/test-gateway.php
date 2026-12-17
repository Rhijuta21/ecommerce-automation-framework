<?php

use App\Http\Controllers\TestGatewayController;
use Illuminate\Support\Facades\Route;

Route::controller(TestGatewayController::class)
    ->middleware(['web'])
    ->prefix('test-gateway')
    ->name('qa.test-gateway.')
    ->group(function () {
        Route::get('redirect', 'redirect')->name('redirect');
        Route::post('success', 'success')->name('success');
        Route::post('cancel', 'cancel')->name('cancel');
    });
