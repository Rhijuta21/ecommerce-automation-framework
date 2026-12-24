# Page Object Model & Design Patterns

Grounded in `selenium-java/.../pages/`, `playwright-typescript/pages/`,
and the fixture/factory layers around them.

---

**Q1. What's the core contract a page object should expose, and where did this project draw that line?**

A page object's public methods should read like the actions a real user
takes ("add to cart", "proceed to checkout"), returning either the same
page, the next page the action navigates to, or a plain value the test
needs to assert on -- never a raw `WebElement`/`Locator` for the test to
poke at directly. `CheckoutPage.placeOrder()` returning a
`TestGatewayPage` is a direct example: the test doesn't need to know
checkout redirects to a payment gateway page, it just chains
`.placeOrder().approve()`, and the return type documents the navigation.

**Q2. This project has a documented pattern of submitting a form directly to its backend endpoint instead of driving it key-by-key through the UI. When is that legitimate, versus just giving up on UI testing?**

It's legitimate specifically when the *UI interaction itself* isn't what
the test is trying to verify, and that interaction is a heavily
progressive-disclosure Vue component that doesn't react reliably to
synthetic events -- Bagisto's RMA request modal's `resolution_type`
dropdown never fired its own `@change`-driven follow-up XHR in response
to Playwright's/Selenium's `selectOption()`, confirmed by exhaustive XHR
and console logging before concluding it wasn't a locator problem. The
test still exercises the real backend endpoint, the real validation, the
real database write, and verifies the result through the real UI/DB
afterward -- it specifically skips *re-implementing a flaky third-party
Vue component's event wiring* in test code, which isn't the same as
skipping coverage.

**Q3. Where else in this project does that same pattern repeat, and why is that repetition meaningful rather than just more workarounds?**

The admin Cart Rule (coupon) creation form's dynamic condition-row
builder, and the order Cancel action's confirm dialog in a couple of
early iterations -- each time, the justification is identical: a
dynamic, heavily-scripted admin form where the *value under test* is the
backend's behavior, not a third-party form library's JS. Recognizing the
same shape of problem recurring and reaching for the same documented
solution, rather than inventing a bespoke workaround each time, is
itself the point -- it's a named pattern in this codebase
(`RmaApiClient`'s class-level comment is explicitly written to be
pointed at by later code, and later code does point at it) rather than
tribal knowledge.

**Q4. What's Playwright's fixture system actually solving, compared to constructing page objects by hand in every test?**

Dependency injection, scoped to the test. `fixtures/pages.ts`'s
`test.extend<Pages>({...})` means a test function just destructures
`{ page, homePage, cartPage, adminOrdersPage }` as parameters and gets
fully constructed, ready-to-use objects -- `adminOrdersPage` in
particular is wired to its own separate, already-logged-in-as-admin
browser context (`adminPage`), which a test would otherwise need several
lines of setup to build itself, repeated in every test file that needs
an admin action.

**Q5. Why does this project generate test data through factory functions (`CustomerFactory`, `couponFactory`) instead of constructing objects inline in each test?**

Two separable concerns: uniqueness (UUID-suffixed emails/codes, so
re-runs never collide on a unique constraint -- see doc 03, Q9) and a
single place to change what a "default" test customer or coupon looks
like. When the coupon tests needed a `minSubtotal` option added, it went
into `couponFactory`'s/the page object's parameter list once, not into
every call site that happened to construct a coupon.

**Q6. `CartPage`'s `applyCouponExpectingRejection()` doesn't assert on a specific error message. Why not, and is that a weaker test?**

Bagisto's coupon rejection wording varies by the actual reason (below
minimum order, already used, invalid code) and there's no guarantee
that wording is stable across versions or even deterministic phrasing
per reason. The method instead asserts the Grand Total is unchanged --
which is the actual, stack-agnostic thing a real shopper experiences
regardless of *why* a coupon didn't apply. It's a deliberately weaker
assertion in exchange for being correct across more scenarios and more
resilient to copy changes that have nothing to do with the behavior
under test.

**Q7. What does `AdminOrdersPage.waitForOrderStatus()` do that a single status read right after creating a shipment wouldn't?**

The order status pill doesn't update reactively after a shipment is
created, and the container's queue worker runs with a deliberate
`--sleep=3` delay (see `docker/docker-compose.yml`), so a queued
status-recalculation listener can lag several seconds behind the
"Create Shipment" response. `waitForOrderStatus()` reloads and re-checks
on that same cadence instead of tight-polling the same stale response
repeatedly, which would just keep reading "Processing" until the test's
timeout regardless of how many times it asked.

**Q8. This project's `CheckoutPage.fillAddress()` branches on whether a blank form or a saved-address card is showing. Why does that distinction exist, and what real bug did getting it wrong cause?**

A logged-in customer with an existing saved address sees that address
pre-selected on a card with just a "Proceed" button -- no fields to
fill at all -- while a guest (or a customer with no saved address yet)
sees the blank form. Early on, checking for the blank form with a plain,
no-wait `isVisible()` read "not rendered yet" (right after navigation,
before Vue mounts) the same as "genuinely not here, this is the
saved-address path" -- both looked identical to an instantaneous check.
The fix was an explicit, bounded `waitFor({ state: 'visible', timeout:
20_000 })` before deciding which branch applies, so the two genuinely
different states aren't confused by a timing coincidence.

**Q9. Why does `CheckoutPage`'s "confirm proceed" step check that the button is specifically *enabled*, not just visible?**

A guest's own address-form submit button is also labeled "Proceed," and
remains visible-but-disabled for a moment after being clicked, mid
in-flight request, before the page moves on to the Shipping Method step
on its own. A plain `isVisible()` check matched that same transient
disabled button and tried to click it again -- which then hung, because
by the time the click attempt resolved, the button it was looking for
had already been replaced by the next step's DOM. Waiting for *enabled*
specifically, with its own bounded timeout standing in for "this
confirm step doesn't apply here," distinguishes the real second-step
button (which is enabled when a saved-address card genuinely needs
confirming) from the transient ghost of the first button.

**Q10. What's the tradeoff of having `TestGatewayPage` as a distinct page object rather than folding its one action into `CheckoutPage`?**

It names a real, separate step in the checkout flow -- an online payment
gateway's own hosted page, which for a real provider (Stripe, PayPal)
would be a genuinely different origin/domain the test navigates to and
back from. Keeping it distinct, even though this project's "QA Test
Gateway (Simulated)" is a same-origin stand-in, keeps the page object
structure honest about the real system's shape, and means swapping in
coverage of a real gateway later only requires a new page object, not
restructuring `CheckoutPage`.
