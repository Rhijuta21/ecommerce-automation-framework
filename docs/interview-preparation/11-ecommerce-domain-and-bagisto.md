# E-commerce Domain Knowledge & Bagisto Internals

Grounded in the six workflows this project automated (A: Registration to
Delivery, B: Failed Payment and Recovery, C: Return and Refund, D:
Promotion and Coupon Management, E: Inventory and Order Management, F:
Guest Checkout) and Bagisto's actual source.

---

**Q1. Why was Bagisto selected as the target application for this project over alternatives?**

Stable, actively maintained, MIT-licensed, self-hosted, and -- critically
for an automation project meant to exercise *full* commerce workflows,
not just browsing -- it supports the complete order lifecycle out of
the box: real checkout, real payment-method extensibility, real order
management/shipping/invoicing, a real RMA (returns) module, and a real
promotions engine. Several alternatives considered were either
browse-only demo catalogs with no real checkout, or required a paid
license/hosted-SaaS model incompatible with a free, fully self-hosted,
inspectable-source target.

**Q2. Explain Bagisto's order status model, and specifically why Workflow A treats "Completed" as the delivery-confirmation signal rather than looking for a "Delivered" status.**

Bagisto's default statuses are Pending → Processing → Completed/Closed,
with no separate "Delivered" state at all. Creating a shipment that
covers the entire order is what transitions status from Processing to
Completed -- there's no further "mark as delivered" step the admin takes
afterward. Workflow A's test treats reaching "Completed" as the
delivery-confirmation signal precisely because that status transition
*is* what "delivered" means in this application's actual state machine,
not an approximation of it.

**Q3. Explain the RMA (returns) eligibility model this project had to understand before Workflow C could even place a returnable order.**

An order item is only RMA-eligible if, *at the time the order was
placed*, its product had `allow_rma=1` and a valid `rma_rule_id`
pointing to an active return rule with a configured return-period window
-- eligibility is a snapshot taken at order time, not something
recalculated later from the product's current state. Bagisto's demo
catalog ships with neither set on any product and no RMA rule defined at
all, so every demo order is permanently ineligible for return regardless
of its age or status until a rule is created and a product is flagged --
which is why `QaSeedTestData.php`'s RMA seeding has to run *before*
Workflow C's order is placed, not just before the return request step.

**Q4. Walk through Bagisto's RMA status lifecycle and the single admin action that both refunds and closes an order.**

The lifecycle (Pending → Accept → Awaiting → Dispatched Package →
Received Package → Solved, with Declined/Canceled branches available at
various points) looks like it should have a distinct "process the
refund" step somewhere in the middle. It doesn't -- the single admin
action of marking an RMA "Received Package" is what both creates the
actual refund transaction *and* closes the order in the same operation.
There's no separate "now issue the refund" button to click afterward,
which is a real, non-obvious detail only found by reading the
`RMARepository`/order-status-update code directly rather than assuming
the status names map one-to-one onto separate admin actions.

**Q5. What's the actual inventory accounting model Bagisto uses, and why does it matter for correctly testing Workflow E (Inventory and Order Management)?**

Placing an order does not decrement `product_inventories.qty` -- that
column stays a fixed "total ever stocked" figure. It instead increments
a separate, per-sales-channel `product_ordered_inventories.qty` counter,
and "available to sell" (what the storefront actually shows as in
stock) is the *difference* between the two. Testing cancellation
correctly depends on understanding this: canceling an order calls
`returnQtyToProductInventory()`, which decrements the *ordered* counter
back down -- it never touches the original stocked-total column at all.
A test that only checked the stocked-total column would see no change
on either order placement or cancellation and wrongly conclude neither
action did anything to inventory.

**Q6. Why can an invoiced order never be canceled in Bagisto, and how did this project discover that rule (and then design around it) for Workflow E?**

`OrderItem::getQtyToCancelAttribute()` computes cancelable quantity as
`qty_ordered - qty_canceled - qty_invoiced` -- once an item is fully
invoiced, that figure is zero regardless of any "force" flag passed to
the cancel call, by design: Bagisto doesn't let you cancel units you've
already recorded as billed. This project's custom "QA Test Gateway"
payment method auto-invoices on approval (simulating an online gateway
that captures payment immediately), which meant orders paid through it
could *never* be canceled -- not a bug, but a direct consequence of
choosing an online-gateway-style payment flow. Workflow E's cancellation
scenario deliberately uses Cash On Delivery instead, which leaves an
order genuinely uninvoiced (Pending) and therefore reachable through the
real admin Cancel action, the same one a genuinely un-invoiced real
order would use.

**Q7. Explain Bagisto's Cart Rule (coupon) condition model: what attributes can a condition check, and what's the subtle naming collision this project found in the admin UI?**

Conditions compare an attribute (e.g., `cart|base_sub_total` for the
whole cart's subtotal, or `cart_item|base_total` for a single line
item) against a value using a comparison operator (`==`, `!=`, `>=`,
`<=`, `>`, `<`), combined via `condition_type` (1 = All, 2 = Any). The
naming collision: both the cart-level and line-item-level subtotal
attributes display as the identical label "Subtotal" in the admin UI's
condition-attribute dropdown -- indistinguishable by the label text
alone, only distinguishable by the underlying attribute code, which this
project had to discover via live DOM inspection (`browser_evaluate`
against the real admin form) rather than from any visible UI affordance.

**Q8. What's the difference between guest checkout being disabled at the "global setting" level versus the "per-product" level, and why does that two-layer design make sense from a merchant's perspective even though it complicated testing?**

The global `sales.checkout.shopping_cart.allow_guest_checkout` setting
is a store-wide policy switch; the per-product `guest_checkout` boolean
(checked in `Cart::requiresSignInToCheckout()`, independent of the
global setting) lets a merchant require an account for *specific*
products even when guest checkout is otherwise allowed store-wide --
plausible for age-restricted items, warranty-registration-required
products, or anything a merchant wants tied to a real customer record
regardless of general store policy. From a testing perspective it meant
the demo catalog's products (all defaulting to `guest_checkout=0`)
blocked every guest checkout attempt regardless of the global setting,
until that attribute was explicitly seeded per product.

**Q9. What distinguishes Bagisto's "guest order" record from a regular customer order at the database level, and why does Workflow F assert on that distinction directly rather than just on "the order succeeded"?**

A guest order has `is_guest=1`, `customer_id=NULL`, and a `customer_email`
populated directly on the order row itself (rather than joined from a
`customers` table row) -- genuinely no account exists behind it. Workflow
F asserts on all three directly, plus a negative check that no row in
`customers` exists for that email at all, because "the order succeeded"
alone wouldn't distinguish a true guest checkout from a flow that
silently auto-created a hidden account behind the scenes -- a real
privacy/behavior distinction a merchant (and a real shopper) would care
about, not just an implementation detail.

**Q10. Bagisto ships with Cash On Delivery and Money Transfer as built-in offline payment methods alongside integrations for several real gateways (Stripe, PayPal, Razorpay, PayU, PhonePe, PayGlocal). Why did this project build a custom "QA Test Gateway" plugin instead of using one of the existing ones for testing?**

A real gateway integration either requires live, real credentials (ruled
out directly by this project's own standing constraint: never use real
payment gateways or actual financial credentials) or, for most of them,
redirects to an actual external domain mid-test, which is slow, flaky
against a third party's test-mode uptime, and not fully within this
project's control to make deterministic. A custom plugin
(`docker/bagisto-addons/app/Payment/TestGateway.php`) registered through
Bagisto's own payment-method extension points gives deterministic,
same-origin, instant approve/decline outcomes -- genuinely exercising
Bagisto's real payment-method abstraction and order-status transitions,
just without any of a real gateway's external dependency or cost.
