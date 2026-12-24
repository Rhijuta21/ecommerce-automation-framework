# Test Framework Architecture

Grounded in the overall shape of this repo: two independent,
parallel-built stacks (`selenium-java/`, `playwright-typescript/`) sharing
one `database-validation/` module and one `test-data/` philosophy.

---

**Q1. Why does this project maintain two completely separate automation stacks for the same six workflows, instead of picking one?**

Partly a deliberate breadth decision (demonstrating both ecosystems
competently), but it also surfaced real value independent of that goal:
building the same assertion twice, in two different tools, against the
same live application repeatedly caught bugs in the *first* stack's
locators or assumptions when the second stack's equivalent test took a
different path and passed (or failed differently) against the same
backend state. The Grand Total locator bug in Selenium's `CartPage.java`
(an exact `text()='Grand Total'` match that never matched Vue's
whitespace-preserving render) is a good example -- Playwright's
`getByText()` never hit that bug because its matching normalizes
whitespace by default, which is exactly what made the Selenium-side bug
visible as a *difference* between stacks rather than a universal one.

**Q2. What's the role of `BaseTest` in the Selenium stack, and why keep it this thin?**

`BaseTest` owns exactly two things: initializing a fresh `WebDriver` in
`@BeforeMethod` and quitting it (plus capturing a screenshot on failure)
in `@AfterMethod`. Every workflow test extends it and gets a clean
browser per test method for free, with no copy-pasted setup/teardown
boilerplate. It's deliberately *not* a dumping ground for shared test
logic beyond driver lifecycle -- that belongs in page objects
(behavior) or test-data factories (data), not the base test class.

**Q3. Why does `ConfigReader` check `System.getProperty()` before falling back to `config.properties`?**

So the same compiled test code can target a different environment (a
staging base URL, a different browser, headless vs. not) purely via
`-D` flags at invocation time -- `mvn test -Dbase.url=http://staging:8080
-Dbrowser=firefox` -- without touching or forking the properties file.
This is exactly the mechanism `nightly-regression.yml`'s browser matrix
relies on (`-Dbrowser=${{ matrix.browser }}`) to run the identical test
suite against Chrome and Firefox from one workflow definition.

**Q4. What problem does `database-validation/db.ts` (and its Java mirror, `DbHelper.java`) solve, and why does it shell out through `docker exec` instead of a direct JDBC/host connection?**

It's the ground-truth layer for assertions the UI genuinely cannot make
cheaply or at all -- "did inventory move by exactly one unit, not two,"
confirmed against the database directly rather than trusting a
storefront page's rendered total. It runs through `docker exec
bagisto-app mysql ...` rather than a host-side client because the
Bagisto image's own MySQL user is only granted for
`127.0.0.1`/`localhost` *as seen from inside the container* -- a
host-side TCP client gets its connection dropped at the grant-check
stage even though the port is reachable. Going through the container's
own client sidesteps that, and happens to be exactly how CI reaches the
same database too (same `docker exec`, same container, no separate
host-networking concern to solve for CI specifically).

**Q5. Why is `database-validation` its own npm workspace rather than living inside `playwright-typescript/`?**

So it can be imported by *both* `playwright-typescript/` and
`api-tests/` via a plain relative import (`../../database-validation/db`)
without either depending on the other, or needing to publish/version a
package. Root-level `package.json`'s `workspaces` array wires all three
TypeScript projects into one `node_modules` install, so `npm ci` once at
the repo root is the only install step any of them need.

**Q6. What does Allure give you over the native Playwright HTML report or TestNG's own surefire output?**

A shared, stack-agnostic reporting format: both `selenium-java/` (via
`allure-testng`) and `playwright-typescript/` + `api-tests/` (via
`allure-playwright`) write to the same `allure-results` shape, so
`allure generate` produces a consistent report regardless of which stack
ran. It also structures failures by `@Epic`/`@Feature`/`@Severity`
annotations (seen throughout the Selenium test classes), which matters
once there are six workflows' worth of tests and a flat pass/fail list
stops being enough to triage quickly.

**Q7. Why Log4j2 specifically, and what's actually being logged?**

Mainly structured, leveled logging of each workflow's major steps (`log
.info("Admin cancels the order and the allocation is released")`) so a
CI failure's surefire output tells a readable story of how far the test
got before failing, not just a raw stack trace. Log4j2 over the older
Log4j 1.x or plain `java.util.logging` is the current standard choice
for new Java projects at this point -- actively maintained, async
appenders available if logging volume ever became a performance concern.

**Q8. How does Maven's Surefire plugin know which tests to run, and how does that interact with the two XML suite files in this project?**

`pom.xml`'s `<suiteXmlFile>${suite.file}</suiteXmlFile>` points Surefire
at a TestNG suite XML rather than auto-discovering `*Test.java` classes
directly -- `testng-regression.xml` here, selectable via `-Dsuite.file=...`
for an alternate suite (e.g., a smoke-only subset) without editing the
POM. The suite file is also where cross-cutting execution concerns like
`parallel`/`thread-count` live, which is exactly the setting this
project had to fix (see doc 01, Q10) when it turned out to be unsafe for
this specific application's shared state.

**Q9. What's the actual purpose of `test-data/README.md`'s "never a static fixture file" philosophy, beyond avoiding unique-constraint collisions?**

It also makes tests meaningfully re-runnable without manual cleanup: a
test that registers "test@example.com" every single run either needs a
teardown step to delete that exact row, or it fails the second time on
a unique-email constraint. Generating a fresh UUID-suffixed identity per
run sidesteps needing that teardown step entirely -- the trade-off is
that failures can't be reproduced by re-running against "the same" test
customer, so debugging leans on the DB validation layer and Allure
attachments to reconstruct what happened, not on being able to log in as
the exact customer from a failed run afterward.

**Q10. The project ended up with both a Selenium Java and TypeScript `DbHelper`/`db.ts` doing near-identical SQL. Would you consolidate these, and if not, why not?**

Tempting on first glance, but the two stacks don't share a runtime --
there's no single process both a JVM test and a Node test could call
into without standing up a small HTTP service purely to broker DB
queries, which adds a new moving part (and a new thing that can be down)
for a fairly small amount of duplicated SQL. The actual logic that
matters -- the available-to-sell formula
(`product_inventories.qty - product_ordered_inventories.qty`) -- is
documented identically in both files' comments precisely so a future
change to one gets mirrored deliberately in the other, rather than
silently drifting.
