# Test Data

This suite deliberately avoids seeding data with raw SQL or direct Eloquent
writes. Bagisto's own Playwright e2e suite (shipped inside the app at
`packages/Webkul/Admin/tests/e2e-pw/`) seeds through the same paths a real
user would: UI-driven customer registration, CSV Data Transfer import for
products. This suite follows the same principle -- test data is created by
calling the real repository/controller actions, so it behaves exactly like
data a human admin or customer created by hand.

## Fixed-identity test data (seeded once, reused by name)

Created by `docker/bagisto-addons/app/Console/Commands/QaSeedTestData.php`,
run via `scripts/ci/bootstrap-bagisto.sh` (idempotent -- safe to re-run).

| Identity | Value | Used by |
|---|---|---|
| Coupon code | `QATESTCOUPON10` (10% off, single-use per customer) | Workflow D (Promotion and Coupon Management) |
| Low-stock product SKU | `el-fitness-watch`, stock fixed at `3` | Workflow E (Inventory and Order Management) |

Both are upserts keyed by a fixed name/SKU, so re-running the seed command
after a test consumes the coupon's single use, or depletes the low-stock
product, puts them back to their starting state.

## Per-run data (generated fresh by each test)

Anything a test creates for itself -- a new customer registration, a guest
checkout email -- is generated at run time with a unique suffix (timestamp or
UUID) by that stack's own factory helper, not read from a static fixture
file:

- Selenium Java: `selenium-java/src/test/java/.../testdata/` (`CustomerFactory`, `AddressFactory`)
- Playwright TypeScript: `playwright-typescript/test-data/` (`customerFactory.ts`, `addressFactory.ts`)

This keeps every test run isolated -- two runs in parallel, or a re-run
after a failure, never collide on a `UNIQUE` constraint (email, SKU, coupon
code) left over from a previous run.

## Existing demo catalog

Bagisto's own demo data (143 products across realistic categories) is used
as-is for anything that doesn't need a specific price, stock level, or
discount behavior -- registration, browsing, search, generic cart/checkout
flows. Only the two fixed identities above exist because a workflow needs a
*specific, deterministic* value (an exact discount percentage, an exact
stock count) that the demo catalog doesn't happen to provide.
