<?php

namespace App\Providers;

use Barryvdh\Debugbar\Facades\Debugbar;
use Illuminate\Support\Facades\Artisan;
use Illuminate\Support\Facades\ParallelTesting;
use Illuminate\Support\Facades\Request;
use Illuminate\Support\Facades\Route;
use Illuminate\Support\ServiceProvider;

class AppServiceProvider extends ServiceProvider
{
    /**
     * Register any application services.
     */
    public function register(): void
    {
        $allowedIPs = array_map('trim', explode(',', config('app.debug_allowed_ips', '')));

        $allowedIPs = array_filter($allowedIPs);

        if (empty($allowedIPs)) {
            return;
        }

        if (in_array(Request::ip(), $allowedIPs)) {
            Debugbar::enable();
        } else {
            Debugbar::disable();
        }
    }

    /**
     * Bootstrap any application services.
     */
    public function boot(): void
    {
        ParallelTesting::setUpTestDatabase(function (string $database, int $token) {
            Artisan::call('db:seed');
        });

        $this->registerQaTestGateway();
    }

    /**
     * Registers the QA Test Gateway payment method and its routes. This is
     * additive to Webkul\Payment's own 'payment_methods' config (set via
     * config(), not a config file overwrite), so Cash On Delivery and Money
     * Transfer are entirely unaffected. See ecommerce-automation-framework's
     * docker/bagisto-addons/ for the full source of this addon -- it's kept
     * out of core Bagisto files precisely so it's obvious at a glance which
     * files in this image are test-framework additions, not product code.
     */
    protected function registerQaTestGateway(): void
    {
        config([
            'payment_methods.testgateway' => [
                'code' => 'testgateway',
                'class' => \App\Payment\TestGateway::class,
                'title' => 'QA Test Gateway (Simulated)',
                'description' => 'Deterministic simulated payment for automated testing. Not a real payment provider.',
                'active' => true,
                'generate_invoice' => false,
                'sort' => 9,
            ],
        ]);

        Route::middleware('web')->group(base_path('routes/test-gateway.php'));
    }
}
