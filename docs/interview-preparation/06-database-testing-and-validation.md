# Database Testing & Validation

Grounded in `database-validation/db.ts` and `selenium-java/.../db
/DbHelper.java` -- the ground-truth layer both stacks' workflow tests
assert against.

---

**Q1. What's the principle for deciding whether an assertion belongs in the UI/API layer or the database layer?**

If a real user (or API consumer) could observe it, assert it there
first -- that's what the system is actually supposed to do for someone
using it. The database layer is reserved for things no user-facing
surface exposes at all, or exposes too indirectly to assert on reliably:
exact inventory counters, an RMA's internal status id, whether a
customer account was truly created server-side versus just "the request
didn't error." `db.ts`'s own top comment states this directly: "Tests
should prefer the UI/API for anything a user could actually observe --
this is for ground truth checks behind that."

**Q2. Describe the inventory bug this project found by reading the database directly, and why a UI-only test would never have caught it.**

Bagisto doesn't decrement `product_inventories.qty` when an order is
placed -- that column stays the fixed "total ever stocked" figure
permanently. Placing an order instead increments a *separate*,
per-channel `product_ordered_inventories.qty` counter, and the real
"available to sell" figure the storefront displays is the difference
between the two. A test asserting against the storefront's own displayed
"in stock" text would have been checking the *correct final number*
without ever revealing *which column actually changed* -- which matters
the moment you need to verify something more specific, like "did
canceling this order release exactly the quantity it held, not more,
not less, and not some other product's count."

**Q3. Why does this layer run every query through `docker exec <container> mysql ...` instead of a host-side MySQL client or an ORM?**

The Bagisto image's own database user is granted only for
`127.0.0.1`/`localhost` *as resolved from inside the container* -- a
host-side TCP client's connection gets dropped at the grant-check stage
even though the port is published and reachable. Running through the
container's own `mysql` CLI sidesteps the host-vs-container networking
question entirely, and is also exactly how both local dev and CI reach
the same database (same container, same `docker exec`), so there's no
separate "how does CI do this differently" question to answer later.

**Q3b. What's the actual tradeoff of shelling out to a CLI per query instead of a persistent connection pool?**

Latency per call (a new process spawn per query) and no connection
reuse -- acceptable here because assertions run a handful of times per
test, not in a hot loop, and the alternative (a real JDBC/driver
connection working around the grant restriction, e.g. via an SSH tunnel
or a sidecar proxy) would add real infrastructure for a problem that
doesn't exist at this test suite's actual query volume.

**Q4. Walk through a subtle parsing bug this project hit with raw `mysql -N -B` output, and what the general lesson is.**

`mysql`'s batch/no-column-names mode (`-N -B`) renders a SQL `NULL` value
as the literal text `NULL` in its tab-separated output -- not an empty
string. A guest order's `customer_id` is genuinely `NULL` in the
database, and the naive truthiness check `rawCustomerId ? Number
(rawCustomerId) : null` treated the non-empty string `"NULL"` as truthy,
then ran `Number("NULL")`, producing `NaN` -- not `null`, and not caught
by a `typeof` check either, since `NaN` is still type `number`. The
general lesson: when parsing a tool's text output instead of a typed
API response, the absence-of-value representation is a specific,
tool-defined string you have to check for explicitly, not something
`Boolean()` coercion happens to get right by accident.

**Q5. What is the "available-to-sell" SQL formula this project settled on, and why is it written identically (as a comment) in both the TypeScript and Java versions?**

```sql
SELECT
  COALESCE((SELECT SUM(i.qty) FROM product_inventories i WHERE i.product_id = p.id), 0)
  - COALESCE((SELECT SUM(o.qty) FROM product_ordered_inventories o WHERE o.product_id = p.id), 0)
FROM products p WHERE p.sku = ?
```

It's duplicated across `db.ts` and `DbHelper.java` because the two
stacks share no runtime (doc 03, Q10) -- but the comment explaining
*why* this formula is correct (matching Bagisto's own
`OrderItemRepository::manageInventory()` internally) is written out in
full in both files specifically so a future change to one mirrors
deliberately into the other, rather than one file silently drifting out
of sync with the application's actual behavior.

**Q6. Why does `getOrderGuestInfo()` check for both DB-NULL text patterns, and how would you guard against this class of bug happening again?**

In practice only `'NULL'` (plain text) showed up against this project's
MySQL client version, but the comment notes the backslash-escaped `\N`
form some MySQL client configurations use instead, as a reminder that
the exact sentinel is a property of the *tool*, not a universal
standard. The more durable guard is a single shared "is this NULL"
helper used by every column that can be NULL, rather than re-deriving
the check ad hoc per field (worth doing as a small follow-up refactor,
flagged here rather than silently left as a one-off fix).

**Q7. What's the argument for asserting "stock unchanged" as its own explicit test, rather than only ever asserting the final expected number?**

It encodes an invariant the application's *behavior*, not its current
state, depends on: adding a product to a cart must not allocate
inventory (only placing an order should). A test that only ever checks
"stock went down by exactly 2 after an order" would still pass even if
a regression made *adding to cart* also wrongly decrement stock, as long
as nothing else in that same test path happened to add the same product
to a second cart. `cart.spec.ts`'s "adding a product does not allocate
inventory" test isolates and names that invariant directly, independent
of whatever else is happening to that product's stock in the same test
run.

**Q8. How does this project avoid DB assertions becoming the primary source of truth for *business logic correctness*, as opposed to verifying mechanics?**

By pairing nearly every DB assertion with a UI/API-level assertion of
the same event in the same test -- Workflow E checks the UI's order
status pill ("Completed") *and* the DB's raw inventory counters in the
same test step, rather than using the DB check as a substitute for the
UI one. The DB layer confirms the *mechanism* worked correctly
underneath; it's never the only evidence that the *feature* works for
an actual user.

**Q9. Why sanitize string inputs (`sanitize()` in `DbHelper.java`) in queries that are otherwise built from test-generated, trusted data?**

Defense in depth, cheaply: the data here is generated by this project's
own factories, not attacker-controlled, so SQL injection isn't a live
threat in practice -- but a stray apostrophe in a randomly generated
string (unlikely, but not impossible depending on how a UUID or name
gets formatted) would otherwise produce a malformed query and a
confusing test failure unrelated to the actual assertion. A simple
allow-list regex (`[^a-zA-Z0-9@._-]`) stripped before interpolation
costs nothing and removes an entire class of "why did this query fail"
debugging detour.

**Q10. If this project moved to a non-Dockerized database (a managed cloud MySQL instance, say), what would have to change in this layer?**

Only the connection mechanism inside `query()`/`DbHelper.query()` --
swap `docker exec <container> mysql ...` for a real client connection
(host, port, credentials from environment/secrets), while every
assertion function built on top of `query()` (`getProductStock()`,
`getOrderGuestInfo()`, etc.) stays identical, since they only depend on
`query()` returning rows, not on *how* it got them. That's the direct
payoff of centralizing the connection mechanism behind one function
instead of having every assertion open its own connection.
