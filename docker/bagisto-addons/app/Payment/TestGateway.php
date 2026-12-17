<?php

namespace App\Payment;

use Webkul\Payment\Payment\Payment;

/**
 * QA Test Gateway -- a fully simulated, self-contained payment method for
 * deterministic automated testing. Never a real gateway, never real
 * financial credentials: it mirrors the exact redirect -> success/cancel
 * pattern Bagisto's own Stripe integration uses (see
 * packages/Webkul/Stripe/src/Http/Controllers/StripeController.php), just
 * with an in-app "fake gateway" page standing in for the external one, so
 * both the success and the decline path can be driven and asserted on
 * without any outbound network call.
 */
class TestGateway extends Payment
{
    protected $code = 'testgateway';

    public function getRedirectUrl()
    {
        return route('qa.test-gateway.redirect');
    }

    public function isAvailable()
    {
        // Always on: this is a QA-only simulated gateway, not gated behind
        // the DB-backed system config real payment methods use.
        return true;
    }
}
