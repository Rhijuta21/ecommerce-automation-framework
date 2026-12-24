# API Testing

Grounded in `api-tests/` (27 tests against Bagisto's internal storefront
JSON API) and the backend-endpoint submissions embedded in the UI
workflow tests.

---

**Q1. Why build a dedicated `api-tests/` suite at all, when the UI workflow tests already exercise the backend indirectly?**

Speed and precision. A UI test that adds a product to a cart also pays
the cost of rendering a product page, a button click, a toast wait --
seconds of overhead to exercise one validation rule. A direct `POST
/api/checkout/cart` with `quantity: '0'` tests the exact same server-side
rule (`quantity => 'integer|min:1'`) in under a second, and the failure
message points straight at the API layer rather than requiring a
screenshot to rule out a UI-side cause first. The two suites aren't
redundant -- the UI suite proves a real user can complete a workflow
end-to-end; the API suite proves each individual endpoint's contract
holds, including edge cases a UI flow would never naturally reach.

**Q2. How did this project discover Bagisto's internal JSON API without any official API documentation?**

Directly from the Laravel route definitions --
`packages/Webkul/Shop/src/Routes/api.php` lists every API route by name
and HTTP verb, and each controller's `validate()` call documents its own
request contract better than external docs would (exact field names,
types, and rules, verified against the actual running code rather than
a doc that might be stale). This is a generally reusable technique for
any Laravel (or similarly route-file-driven) application with no public
API docs: read the routes file first, then the controller's validation
rules, before writing a single test.

**Q3. What's the difference between testing a true JSON API endpoint and testing a "form endpoint that happens to accept an Accept: application/json header"? Does this project draw that distinction, and why does it matter?**

Yes -- explicitly, in `customer.spec.ts`'s class comment. `/api/customer/login`
is genuinely designed as a JSON API (explicit `response()->json([...],
Response::HTTP_FORBIDDEN)` branches for every failure case). `/customer
/register`, by contrast, is a plain web form controller with no explicit
JSON branch at all -- it's a `redirect()->route(...)` on success
regardless of what `Accept` header is sent. Both are tested the same way
mechanically (`primeCsrfToken()` + POST), but the registration test
confirms success through the database (`customerAccountExists()`)
rather than asserting on a response body shape that was never designed
to be machine-readable in the first place.

**Q4. Walk through why `primeCsrfToken()` makes a `GET /` before every mutating call, rather than once per test file.**

Laravel's CSRF token rotates with the session in ways that make reusing
a stale token across multiple mutating calls within the same test
unreliable -- safer and simpler to re-prime immediately before each
mutating request than to reason about exactly when rotation does or
doesn't happen. The extra round trip costs milliseconds; a flaky 419
CSRF-mismatch failure costs a debugging session.

**Q5. Why does `cart.spec.ts` look up the test product's id via a search query (`GET /api/products?query=tablet`) instead of hardcoding the id?**

Product ids are assigned by whatever order the demo catalog seeder ran
in -- an implementation detail of a specific environment's seed, not a
stable contract. Hardcoding `128` would pass today and fail silently (or
worse, fail against the *wrong* product) after any reseed. Looking it up
by a stable identifier (the SKU, cross-referenced against a name search
since Bagisto's search only indexes product names, not SKUs) ties the
test to what the product *is*, not to an incidental database id.

**Q6. Give an example from this project of a negative test that caught something non-obvious about how an endpoint fails.**

`GET /api/products/{id}/related` for a non-existent product id: the
controller calls `findOrFail()`, and Laravel's default exception handler
converts that `ModelNotFoundException` into a 404 for JSON requests --
not a 200 with an empty `data` array, which would be the "friendlier"
but *wrong* behavior (it would make a client unable to distinguish "this
product exists and genuinely has no related products" from "you asked
about a product that doesn't exist"). The test
(`expect(resp.status()).toBeGreaterThanOrEqual(400)`) exists specifically
to pin that distinction down.

**Q7. What does the `customerAccountExists()` DB cross-check in the registration tests actually protect against that a response-code assertion alone wouldn't?**

A 200 (or a successful redirect) proves the *request* was accepted; it
doesn't prove a database row actually got created, committed, and
visible to a subsequent query -- a test that only checked the HTTP
response could pass even if, say, the create silently failed inside a
try/catch that swallowed the exception. Confirming via a direct `SELECT
COUNT(*) FROM customers WHERE email = ...` closes that gap -- same
principle as the UI workflow tests' heavy use of `database-validation`
for ground-truth checks (see doc 03, Q4).

**Q8. How would you extend this suite to cover authenticated, logged-in-customer-only endpoints (wishlist, saved addresses)?**

Those routes sit behind Laravel's `customer` guard middleware
(`Route::group(['middleware' => ['customer']], ...)` in `api.php`), so
the test would need to actually log in first -- `POST /api/customer
/login` with a registered customer's credentials, using the *same*
`APIRequestContext` so its session cookie carries forward to the
subsequent wishlist/address calls. That's a straightforward extension of
the existing `register()` + login pattern already in `customer.spec.ts`,
not a new mechanism.

**Q9. What would change about this suite's design if the target API were token-based (e.g., a Sanctum personal access token or a JWT) instead of session+CSRF?**

The `primeCsrfToken()` fixture would go away entirely, replaced by a
one-time login call that returns a token, stored and attached as an
`Authorization: Bearer <token>` header on every subsequent request
instead of a per-request CSRF-priming round trip. The test *logic*
(what to assert, which negative cases matter) wouldn't change at all --
only the auth mechanics in the shared fixture, which is exactly why that
mechanism lives in one file (`fixtures/apiClient.ts`) rather than
being reimplemented per test file.

**Q10. Why does `playwright.config.ts` for `api-tests/` have no browser `projects` array at all?**

There's nothing to browse -- every test drives `APIRequestContext`
directly, with zero DOM, zero JavaScript execution, zero rendering.
Omitting `projects` means Playwright uses its single built-in default
project, which is all this suite needs; defining Chromium/Firefox/WebKit
projects here would triple the suite's run time for zero additional
coverage, since none of these tests are browser-dependent in any way.
