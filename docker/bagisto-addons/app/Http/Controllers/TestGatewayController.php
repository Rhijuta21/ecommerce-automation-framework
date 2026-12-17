<?php

namespace App\Http\Controllers;

use Illuminate\Http\RedirectResponse;
use Illuminate\View\View;
use Webkul\Checkout\Facades\Cart;
use Webkul\Checkout\Repositories\CartRepository;
use Webkul\Sales\Models\Order;
use Webkul\Sales\Repositories\InvoiceRepository;
use Webkul\Sales\Repositories\OrderRepository;
use Webkul\Sales\Repositories\OrderTransactionRepository;
use Webkul\Sales\Transformers\OrderResource;

/**
 * Stands in for an external hosted-checkout page (the same role Stripe's
 * own hosted checkout plays for the Stripe payment method), so the
 * Approve/Decline decision -- and everything downstream of it -- can be
 * driven and asserted on deterministically from a test, with zero outbound
 * network calls and zero real financial credentials.
 */
class TestGatewayController extends Controller
{
    public function __construct(
        protected CartRepository $cartRepository,
        protected OrderRepository $orderRepository,
        protected OrderTransactionRepository $orderTransactionRepository,
        protected InvoiceRepository $invoiceRepository,
    ) {}

    /**
     * The simulated gateway's own hosted page -- what redirect() on a real
     * gateway integration would normally send the browser off-site to see.
     */
    public function redirect(): View|RedirectResponse
    {
        $cart = Cart::getCart();

        if (! $cart) {
            session()->flash('error', trans('shop::app.checkout.cart.cart-not-found'));

            return redirect()->route('shop.checkout.cart.index');
        }

        return view('test-gateway.pay', [
            'cartId' => $cart->id,
            'amount' => core()->formatBasePrice($cart->base_grand_total),
        ]);
    }

    /**
     * The customer approved the simulated charge -- place the order from
     * the cart, the same way Stripe's success() does for a real payment
     * confirmed back from the gateway.
     */
    public function success(): RedirectResponse
    {
        $cartId = (int) request()->input('cart_id');

        $cart = $cartId ? $this->cartRepository->find($cartId) : null;

        if (! $cart || ! $cart->is_active) {
            session()->flash('error', trans('shop::app.checkout.cart.cart-not-found'));

            return redirect()->route('shop.checkout.cart.index');
        }

        Cart::setCart($cart);
        Cart::collectTotals();
        $cart = Cart::getCart();

        $data = (new OrderResource($cart))->jsonSerialize();

        $data['payment']['additional'] = [
            'testgateway_simulated' => true,
            'testgateway_decision' => 'approved',
        ];

        $order = $this->orderRepository->create($data);

        $this->orderRepository->update(['status' => Order::STATUS_PROCESSING], $order->id);

        if ($order->canInvoice()) {
            $invoiceData = ['order_id' => $order->id];

            foreach ($order->items as $item) {
                $invoiceData['invoice']['items'][$item->id] = $item->qty_to_invoice;
            }

            $invoice = $this->invoiceRepository->create($invoiceData);

            $this->orderTransactionRepository->create([
                'transaction_id' => 'qa-test-gateway-'.$order->id,
                'status' => 'approved',
                'type' => 'testgateway',
                'payment_method' => 'testgateway',
                'order_id' => $order->id,
                'invoice_id' => $invoice->id,
                'amount' => $order->base_grand_total,
                'data' => json_encode(['simulated' => true]),
            ]);
        }

        Cart::deActivateCart();

        session()->flash('order_id', $order->id);
        session()->flash('success', trans('shop::app.checkout.onepage.order-placed-successfully'));

        return redirect()->route('shop.checkout.onepage.success');
    }

    /**
     * The customer declined the simulated charge -- deliberately the
     * mirror image of success(): no order is created and the cart is left
     * exactly as it was, so the same cart can be retried with a different
     * decision (the core assertion of the Failed Payment and Recovery
     * workflow).
     */
    public function cancel(): RedirectResponse
    {
        session()->flash('error', 'Payment was declined. Your cart has been kept so you can try again.');

        return redirect()->route('shop.checkout.cart.index');
    }
}
