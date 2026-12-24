# Selenium WebDriver Fundamentals

Grounded in `selenium-java/` -- a ThreadLocal-driver, Page Object Model
framework driving six full Bagisto checkout workflows.

---

**Q1. What's the difference between `findElement` and `findElements`, and why does it matter for writing robust waits?**

`findElement` throws `NoSuchElementException` the instant zero matches
exist; `findElements` returns an empty list instead. This project's
`removeAllItems()` loop (`CartPage.java`) depends on that difference
directly: `while (!driver.findElements(removeButton).isEmpty())` polls a
list rather than asserting an element's presence, so the loop condition
naturally becomes false once the cart empties instead of throwing.

**Q2. Why does this framework use a `ThreadLocal<WebDriver>` instead of a single static driver field?**

A static `WebDriver` field is shared mutable state: if tests ever run in
parallel (TestNG's `parallel="methods"`/`"classes"`), two threads
driving the same browser instance corrupts both. `DriverFactory` gives
each thread its own instance via `ThreadLocal`, so parallel execution is
safe by construction rather than by convention. The tradeoff is
discipline: every test must call `quitDriver()` in an `@AfterMethod`,
or a thread reused later by TestNG's pool inherits a stale, already-quit
session.

**Q3. Explicit wait vs. implicit wait -- why does this project set `implicit.wait.seconds=0` and rely entirely on explicit waits?**

Mixing the two is a classic source of unpredictable total wait times
(Selenium's own docs warn against it) -- an implicit wait can silently
add its full timeout on top of an explicit wait's polling when a
`WebDriverWait` condition briefly evaluates false during an animation,
for instance. This framework's `BasePage` centralizes waiting through a
single `WebDriverWait` member (`wait`) with `ExpectedConditions`, so
every wait's behavior is visible and tunable in one place
(`explicit.wait.seconds` in `config.properties`), not split across two
independent timeout clocks.

**Q4. Describe a locator bug from this project that `clickFirstVisible` exists specifically to solve.**

Bagisto's responsive layout renders both a desktop and a mobile variant
of many elements simultaneously, hiding one with CSS depending on
viewport. A plain `driver.findElement(locator).click()` can resolve to
the *hidden* duplicate and either throw `ElementNotInteractableException`
or, worse, silently fail with no exception at all in some driver/browser
combinations. `BasePage.clickFirstVisible()` filters
`driver.findElements(locator)` down to the first element where
`isDisplayed()` is true before clicking it -- "first visible", not
"first in the DOM".

**Q5. Why does `clickFirstVisible` fall back to a JavaScript click on `ElementClickInterceptedException`?**

A toast notification, sticky header, or an in-flight CSS transition can
cover the target element for the exact instant of a real click, even
though the element itself is visible and otherwise clickable. Rather
than guessing which overlay it was and adding a wait for it to go away
(fragile -- the next overlay will be different), a direct
`((JavascriptExecutor) driver).executeScript("arguments[0].click();",
element)` bypasses the browser's hit-testing entirely. This is a
deliberate, narrow escape hatch for a known failure mode, not a blanket
replacement for real clicks.

**Q6. What's `WebDriverManager` doing in this project's `pom.xml`, and what problem did it replace?**

Before tools like WebDriverManager, keeping a `chromedriver`/`geckodriver`
binary on PATH in sync with the locally installed browser version was a
manual, constantly-breaking chore (Chrome auto-updates; the driver
binary doesn't). `WebDriverManager.chromedriver().setup()` resolves and
caches the matching driver version automatically at runtime, which is
also exactly why CI (see `nightly-regression.yml`) can run against
whatever Chrome/Firefox version the GitHub-hosted runner happens to ship
without the pipeline needing to track driver versions itself.

**Q7. Why maximize the browser window only when NOT headless?**

`driver.manage().window().maximize()` is unreliable in headless mode --
it can silently leave a small default viewport, which tips Bagisto's
responsive layout into its mobile variant and changes which DOM
elements are visible (see Q4). Headless Chrome's viewport is instead
fixed explicitly via `--window-size=1440,900`, a deterministic value
that doesn't depend on maximize() actually working.

**Q8. How does this framework avoid double-decrementing test data or colliding on unique constraints across repeated runs?**

Every test generates its own identity at runtime --
`CustomerFactory.newRegisteredCustomer()` suffixes the email with a
random UUID slice, and coupon codes are generated the same way
(`QAWFD` + UUID). Nothing is read from a static fixture file. This means
re-running the same test twice back-to-back, or running it in CI and
locally at the same time, never collides on Bagisto's unique
`customers.email` or `cart_rule_coupons.code` constraints.

**Q9. What does `isVisibleWithin(locator, Duration)` give you that the shared `isVisible(locator)` doesn't?**

`isVisible()` uses the page object's full configured explicit-wait
budget (15s by default) before concluding an element isn't there --
appropriate when an element's absence is itself the final, actionable
answer. But several checkout steps are conditional ("is there a second
confirm button, or did we skip straight past it?") where waiting the
full 15s for something that was never going to appear burns real time on
every single test run. `isVisibleWithin` takes its own short, explicit
timeout for exactly those conditional checks.

**Q10. This project found a real concurrency bug involving `parallel="methods"` in `testng-regression.xml`. What was it, and why wasn't it a "flaky test" problem?**

Several workflows (B, C, D, E) read a shared demo product's current
stock as a test's baseline, then assert it moved by exactly the
quantity *that test's own* order placed. Running workflow methods in
parallel lets one test's order placement land between another test's
baseline read and its own later assertion -- both tests' numbers become
wrong, non-deterministically, depending on scheduling. This isn't
flakiness in the usual sense (a race with the UI); it's a genuine shared
-mutable-state bug between tests, fixed by setting
`parallel="none"` rather than by adding retries or longer waits, which
would not have fixed anything.
