# Test Data Management

Grounded in `test-data/README.md`'s stated philosophy, the
`CustomerFactory`/`couponFactory` generators, and
`docker/bagisto-addons/.../QaSeedTestData.php`.

---

**Q1. What's the core test-data philosophy this project states up front, and what does it rule out?**

"Never a static fixture file" -- no `customers.json` or similar checked-
in file with hardcoded emails/passwords that every test run reuses. It
rules out the entire class of bugs where a second run of the same test
(locally, in CI, or in a second parallel branch's pipeline) collides
with the first run's leftover data on a unique constraint (Bagisto's
`customers.email`, `cart_rule_coupons.code`), and the entire class of
manual cleanup steps a fixture-file approach would otherwise require
between runs.

**Q2. How does `CustomerFactory.newRegisteredCustomer()` guarantee uniqueness without any coordination between parallel test runs?**

`UUID.randomUUID()` (Java) / `randomUUID()` from Node's `crypto` module
(TypeScript) -- a 128-bit random identifier with a collision probability
low enough to treat as zero for this purpose, generated independently in
each process with no shared counter or database round-trip needed to
avoid collisions. `qa.customer.<uuid-slice>@example.test` is distinct
from every other test run's email essentially by construction, not by
coordination.

**Q3. What's the distinction this project draws between "fixed test data" (seeded once via `QaSeedTestData.php`) and "generated-per-run test data" (factories), and why aren't they the same thing?**

Fixed data is infrastructure the application itself needs to *have* for
certain workflows to be reachable at all -- a coupon that exists, a
product with `allow_rma`/`guest_checkout` enabled, a low-stock product
for boundary testing. It's seeded once, idempotently (every step in
`QaSeedTestData` is an upsert keyed by a fixed code/SKU, safe to re-run),
and shared across every test run. Generated-per-run data is the
*identity* a specific test acts as -- a customer, a coupon code -- which
must be unique precisely because many test runs need their own,
independent instance of it. Conflating the two would mean either
re-seeding fixed infrastructure unnecessarily on every run, or trying to
make fundamentally shared application configuration "unique per test
run," which doesn't make sense for a product attribute.

**Q4. Describe the specific bug `QaSeedTestData.php`'s seed methods had to be hardened against, involving Bagisto's `ProductRepository::update()`.**

`ProductRepository::update()` mirrors a full form submission semantically
-- any boolean attribute *not present* in the update payload is saved as
false, the same way an unchecked HTML checkbox submits nothing at all.
A payload containing only the two attributes actually being changed
(`allow_rma`, `rma_rule_id`) silently unpublished the product the first
time this ran (`status` and `visible_individually` both flipped false,
404-ing its page) and silently disabled inventory tracking on a later
run (`manage_stock` flipped false, so placing an order stopped moving
its `product_ordered_inventories` counter at all). The fix reads back
*every* boolean-type attribute's current value first, then merges the
two actually-intended changes on top, so every other boolean attribute
is explicitly carried through unchanged rather than implicitly zeroed.

**Q5. Why does `seedGuestCheckoutEligibility()` exist as its own method rather than folding its one line into `seedRmaEligibility()`, given they touch the same product?**

Each method encodes one specific, separately-discoverable business rule
this project found by reading the application's source (`allow_rma` +
an active RMA rule for returns eligibility; `guest_checkout` for guest
checkout eligibility, discovered independently while building Workflow F
long after Workflow C's RMA seeding was already written and stable).
Keeping them separate methods, each with its own explaining comment, means
a reader investigating "why is guest checkout seeded here" finds that
specific story without having to parse through an unrelated RMA
explanation bundled into the same function.

**Q6. What makes a seed script "safe to re-run" in this project's sense, and why does that property matter specifically for CI?**

Every operation checks for existing state first and skips or updates
rather than blindly inserting -- `seedCoupon()` checks for an existing
cart rule by name before creating one; the boolean-preserving product
update reads current state before writing. This matters for CI
specifically because `bootstrap-bagisto.sh` runs the seed command on
*every* workflow run against a container that, locally, often already
has that data from a previous run -- a non-idempotent seed script would
either fail on a duplicate-key constraint or silently create a second,
confusing duplicate coupon/rule each time.

**Q7. This project's test-data factories generate plausible-but-fake data (names like "QA Tester<uuid>", emails ending `@example.test`). Why `.test` specifically, and does the exact fake data content matter?**

`.test` is one of the IANA-reserved TLDs specifically carved out for
testing and documentation (alongside `.example`, `.invalid`,
`.localhost`) -- guaranteed never to resolve to a real registered domain,
so there's no risk of a test accidentally emailing a real person or
hitting a real mail server if an SMTP configuration mistake ever routed
outbound instead of to the local Mailpit capture. Beyond that TLD
choice, the exact content of generated names/addresses doesn't matter
functionally -- what matters is that it's valid enough to pass the
application's own validation rules (a real-shaped email, a real country/
state pairing) without being mistakable for genuine PII.

**Q8. How would this test-data strategy need to change for a workflow that needed to test against a *specific*, non-generatable piece of data -- say, a product with a particular historical sales ranking only producible by a long-running background job?**

That's exactly the case fixed/seeded data (not a per-run factory) is
for -- the seed script would need its own method to construct that state
directly (via repository calls or, if the background job's output can't
reasonably be constructed by hand, a controlled trigger of that job
against fixed inputs), run once as part of environment setup rather than
per-test. The per-run factory pattern is specifically for data a test
needs to be *unique*, not for data a test needs to be *specific* --
those are different requirements this project treats with different
mechanisms.

**Q9. Why does Mailpit (not a real SMTP provider, and not mocking the mail client entirely) sit in this project's data/environment design?**

It's the middle ground between "actually send email" (slow, external,
untestable without a real inbox) and "stub out the mail client so no
email is ever really composed" (loses coverage of whether the
application correctly composed and attempted to send a real message,
including its subject/body content). Mailpit captures real SMTP traffic
the application genuinely sends, inspectable via its own web UI and API,
without that traffic ever leaving the Docker network -- order
confirmation and verification emails are tested as real artifacts, not
assumed to have been sent correctly.

**Q10. If this project needed to scale to hundreds of parallel CI jobs against independent environments, what in its current test-data design would need to change first?**

The shared demo product used as an inventory baseline across several
workflows (the root cause of the parallelism bug fixed in doc 01, Q10)
is the first thing that would need to become per-run-unique too, not
just customer/coupon identities -- likely by seeding a dedicated product
per test run (or per workflow) instead of reusing Bagisto's one demo
tablet SKU everywhere. Until then, this suite's correctness depends on
each full run happening against one shared database state at a time,
which is fine for the single-environment CI design it has today but
would be the actual scaling bottleneck for true per-job environment
isolation.
