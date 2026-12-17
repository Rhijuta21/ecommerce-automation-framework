<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <title>QA Test Gateway — Simulated Payment</title>
    <style>
        body { font-family: sans-serif; max-width: 480px; margin: 80px auto; text-align: center; }
        .banner { background: #fff3cd; border: 1px solid #ffe69c; padding: 12px; border-radius: 6px; margin-bottom: 24px; }
        .amount { font-size: 28px; font-weight: bold; margin: 16px 0; }
        button { font-size: 16px; padding: 12px 24px; margin: 8px; border-radius: 6px; border: none; cursor: pointer; }
        .approve { background: #198754; color: white; }
        .decline { background: #dc3545; color: white; }
    </style>
</head>
<body>
    <div class="banner">
        This is a simulated test gateway. No real payment provider or financial
        credentials are involved -- it exists purely so automated tests can
        deterministically choose success or failure.
    </div>

    <h1>QA Test Gateway</h1>
    <p>Amount due</p>
    <div class="amount">{{ $amount }}</div>

    <form method="POST" action="{{ route('qa.test-gateway.success') }}" style="display:inline;">
        @csrf
        <input type="hidden" name="cart_id" value="{{ $cartId }}">
        <button type="submit" class="approve" data-testid="test-gateway-approve">Approve Payment</button>
    </form>

    <form method="POST" action="{{ route('qa.test-gateway.cancel') }}" style="display:inline;">
        @csrf
        <input type="hidden" name="cart_id" value="{{ $cartId }}">
        <button type="submit" class="decline" data-testid="test-gateway-decline">Decline Payment</button>
    </form>
</body>
</html>
