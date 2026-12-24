# Playwright Fundamentals

Grounded in `playwright-typescript/` -- fixture-based Page Object Model,
cross-browser (Chromium/Firefox/WebKit), plus `api-tests/` for pure
`APIRequestContext` API testing.

---

**Q1. Why does Playwright not need explicit `WebDriverWait`-style waits the way Selenium does?**

Playwright's locators are lazy and auto-retrying by design: `page
.getByRole('button', { name: 'Place Order' }).click()` doesn't resolve an
element at the moment it's written -- the actual lookup, visibility
check, and actionability check (not covered by another element,
receives events, stable position) all happen at the moment `.click()`
executes, retried internally until Playwright's own timeout. This project
still adds explicit `waitFor()` calls in specific places (see Q3) where
"the button exists and is clickable" isn't actually the right condition
to wait for.

**Q2. What's the difference between `page.locator()`, `page.getByRole()`, and `page.getByText()`, and when does this project use each?**

`getByRole` and `getByText` are semantic locators -- they query by what a
user or assistive technology would perceive (an accessible role + name,
or visible text), which is both more resilient to markup churn and
closer to how Bagisto's own templates are structured. `page.locator()`
with a raw CSS/XPath selector is the fallback for cases with no
meaningful role or text, like `[name="billing.first_name"]` in
`CheckoutPage.ts`, where the field name attribute is the only stable
handle. This project defaults to semantic locators and drops to raw
selectors only when semantics don't exist.

**Q3. Give a concrete example from this project of a case where waiting for an element to be *visible* wasn't enough, and what the fix was.**

`CartPage.applyCoupon()`: the "Coupon code applied successfully" toast
fires on the AJAX response, but Vue hasn't necessarily re-rendered the
totals block yet at that exact moment. A naive
`await toast.waitFor()` followed immediately by reading the Grand Total
sometimes read the *pre-discount* total -- a genuine race, not
flakiness. The fix waits for a second, more specific signal that's part
of the same re-render: `await this.page.getByRole('button', { name:
'Remove Coupon' }).first().waitFor()`. Only once that button exists is
the totals block guaranteed to reflect the new discount.

**Q4. What's `.first()` for, and why does this codebase use it so often?**

Bagisto's storefront renders a desktop and a mobile DOM variant of many
elements simultaneously (CSS hides one by viewport). A locator like
`getByText('Grand Total')` legitimately matches two elements, which
Playwright's strict mode treats as an error rather than silently picking
one. `.first()` is the explicit, intentional choice of "yes, I know
there are two, take the first" -- as opposed to a selector being
accidentally too broad.

**Q5. This project uses both `page.request` and a standalone `request.newContext()`. What's the difference, and when does each apply?**

`page.request` (used throughout `playwright-typescript/`'s
`postWithCsrf()` helper) shares the browser page's cookie jar
automatically -- essential when a test needs to submit a backend
endpoint directly while *also* being logged in through the UI in the
same session (the RMA and Cart Rule admin-form workarounds, see doc 04).
A standalone `playwright.request.newContext()` (used throughout
`api-tests/`) has its own independent cookie jar with no browser at
all -- appropriate when the suite's entire point is testing the API in
isolation, including its own session/CSRF lifecycle from scratch.

**Q6. Why did this project set `fullyParallel: false` and `workers: 1` instead of leaving Playwright's default parallelism on?**

The same cross-test race described in doc 01 (Q10) applies identically
here: Playwright's default `fullyParallel: true` with multiple workers
lets two workflow spec files run concurrently against the same backend,
racing on the same shared demo product's stock counter. Playwright's
parallelism model (workers, not threads) made this no safer than TestNG's
-- the hazard is in the application's shared state, not the test
runner's concurrency primitive.

**Q7. What does Playwright's trace viewer give you that a screenshot-on-failure doesn't?**

A screenshot shows one moment; a trace (`trace: 'retain-on-failure'` in
this project's config) is a full timeline -- every action, every
network request/response, a DOM snapshot before and after each step, and
console logs, scrubbable like a video. When this project's Workflow D
test failed intermittently reading "1200.00" instead of "1180.00" after
applying a coupon, the trace (and a live manual reproduction) was what
confirmed the discount genuinely did apply, just not yet by the instant
the assertion read it -- a conclusion a single post-failure screenshot
couldn't have supported on its own.

**Q8. Why does this project prefer `getByRole('button', { name: 'Close modal' })` over pressing Escape to dismiss a modal?**

Escape key dispatch depends on which element currently has focus and
whether the right listener is attached to catch it; under load, that
isn't always reliable in time. The modal shell in this project's target
app (`packages/Webkul/Shop/.../components/modal/index.blade.php`)
renders its own dedicated close button with a stable `aria-label="Close
modal"` regardless of what content is inside it -- a direct, intentional
target beats an indirect keyboard shortcut whenever one is available.

**Q9. How does `api-tests/` establish a CSRF token without a browser, and why is that necessary at all?**

Bagisto's storefront API is session-and-CSRF based, not token-based: a
mutating POST/PUT/DELETE needs the current session's `XSRF-TOKEN` cookie
value echoed back as an `X-XSRF-TOKEN` header (Laravel's
`VerifyCsrfToken` middleware). `fixtures/apiClient.ts`'s
`primeCsrfToken()` makes one plain `GET /` first (the same as a
browser's first page load would, which is what actually sets that
cookie), reads it back via `context.storageState()`, and only then
issues the real mutating call with the header set.

**Q10. What's the actual value of `test.step()` beyond readability in the HTML report?**

Beyond grouping actions for a cleaner trace/report, `test.step()` gives
each named phase of a long end-to-end test (register → add to cart →
checkout → verify DB) its own clearly attributable failure point. When
Workflow D's test failed, the step name immediately in the test output
("Above the minimum, the coupon applies for exactly the configured
discount") told you *which* phase of a six-phase test broke, without
having to re-read the whole test body to locate the failing assertion's
context.
