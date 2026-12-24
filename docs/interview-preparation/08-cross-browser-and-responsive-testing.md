# Cross-Browser & Responsive Testing

Grounded in this project's Chromium/Firefox/WebKit Playwright matrix,
Chrome/Firefox Selenium matrix, and the specific DOM-duplication quirks
of Bagisto's responsive storefront.

---

**Q1. What's the actual difference between "cross-browser testing" and "responsive testing," and does this project treat them as one concern or two?**

Cross-browser is "does the same viewport render/behave consistently
across rendering engines" (Chromium/Blink, Firefox/Gecko, Safari/WebKit);
responsive is "does the same engine adapt correctly across viewport
sizes." This project mostly treats them as one concern in practice,
because Bagisto's own responsive implementation (rendering *both* a
desktop and mobile DOM variant simultaneously, toggling visibility via
CSS media queries) means a cross-browser run against a fixed desktop
viewport already exercises "is the right duplicate visible," and a
genuinely separate mobile-viewport test suite would be the next
deliberate expansion rather than something already covered incidentally.

**Q2. Describe the specific DOM-duplication behavior this project kept running into, and the one fix pattern that recurred across both stacks.**

Bagisto's theme renders both a desktop and mobile version of many
interactive elements in the DOM at once -- not one element that CSS
repositions, but two separate elements, one hidden via `display: none`
or similar depending on viewport. Every locator that could match either
needed an explicit "pick the first *visible* one" strategy:
`clickFirstVisible()`/`waitForFirstVisible()`/`getTextFirstVisible()` in
`BasePage.java`, and `.first()` on Playwright locators throughout
`playwright-typescript/`. The fix pattern is identical in spirit across
both stacks even though the mechanics differ (Selenium needs an explicit
`isDisplayed()` filter; Playwright's strict-mode violation is the signal
that tells you `.first()` is needed).

**Q3. Why does headless Chrome need an explicit `--window-size` flag in this project, when a normal (non-headless) run just calls `.maximize()`?**

`window().maximize()` is unreliable specifically in headless mode -- it
can silently leave a small default viewport instead of actually
maximizing, and a small viewport is exactly what tips Bagisto's
responsive layout into its mobile variant, which then shows (and hides)
a different set of elements than the desktop-viewport test assumptions
were written against. `--window-size=1440,900` sets a deterministic
desktop-sized viewport directly, independent of whether maximize()
would have worked.

**Q4. What real bug did Selenium's `removeButton` locator's duplicate-matching accidentally help surface, and what was the actual fix?**

Not a duplicate-matching bug itself, but adjacent: `removeAllItems()`'s
loop clicked a "Remove" button located via a locator matching both a
`<button>` and a `role="button"` span variant
(`//button[...] | //*[@role='button'][...]`), and each click triggered a
Vue re-render of the line-items list that could swap out the exact
element `clickFirstVisible()` had just located a moment before the click
actually landed -- a `StaleElementReferenceException`. The fix was a
small retry wrapper that re-locates (not just re-clicks) on that
specific exception, since the problem was the *located element itself*
being gone, not merely temporarily unclickable.

**Q5. Why does this project's Playwright config disable parallelism (`workers: 1`) rather than scoping the cross-test race to only the affected spec files?**

Because the actual hazard -- several workflows sharing one demo
product's stock as a baseline -- isn't visible from a given spec file in
isolation; it only manifests when *two particular* spec files happen to
be scheduled onto workers at the same time, which Playwright's scheduler
doesn't expose or let you pin deterministically. Disabling parallelism
globally is the correct, simple fix for the actual coupling that exists
today; a more granular fix (giving every workflow genuinely isolated
test data, including its own dedicated product) would be the real
long-term solution, and was flagged as a known tradeoff rather than
silently worked around.

**Q6. What does `WebDriverManager` actually automate, in the specific context of running the *same* test suite against two different browsers in CI?**

`WebDriverManager.chromedriver().setup()` / `.firefoxdriver().setup()`
detects the installed browser's version and downloads/caches the
exact matching driver binary at runtime, which matters specifically
because GitHub-hosted runners' pre-installed Chrome/Firefox versions
update on their own schedule, independent of this repo. Without it, the
Selenium cross-browser matrix (`nightly-regression.yml`'s `matrix.browser:
[chrome, firefox]`) would need its own driver-version-pinning
maintenance burden just to keep working as runner images update.

**Q7. How does Playwright's own multi-engine model (bundled Chromium/Firefox/WebKit builds) differ from Selenium's "drive whatever's installed on the machine" model, and what's the practical consequence for this project?**

Playwright installs its own pinned browser binaries
(`npx playwright install --with-deps <engine>`), decoupled entirely from
whatever browser (if any) happens to be on the host -- so a Playwright
test run is reproducible across machines in a way a Selenium run against
"whatever Chrome happens to be installed" isn't, by construction. The
practical consequence here: `e2e-tests.yml`'s Playwright step installs
Chromium explicitly every run, while the Selenium step relies on the
GitHub runner's own pre-installed Chrome plus WebDriverManager to bridge
the version gap -- two different strategies for the same underlying
goal, each native to its tool's model.

**Q8. If a test passes on Chromium but fails on WebKit, what's the systematic way to tell whether that's a real cross-browser bug versus a test timing issue specific to WebKit's slower startup?**

Reproduce with Playwright's trace viewer for the WebKit run specifically
(`trace: 'retain-on-failure'` captures one per failing test/browser
combination) and compare the exact point of divergence against the
passing Chromium trace -- if the failure is a locator never appearing at
all, that's a real rendering/behavior difference; if it's the *same*
locator eventually appearing but after the test's timeout, that's a
timing budget issue specific to that engine's startup/rendering speed,
fixable by a longer wait rather than a different locator.

**Q9. This project explicitly chose NOT to run the full cross-browser matrix on every push. What's the general principle behind that decision, and when would it be wrong?**

Match test cost to the actual rate of browser-specific regressions for
the application under test, not to a blanket "more coverage is always
better" instinct -- most regressions in a typical web app are engine-
agnostic (business logic, API contracts), so paying full cross-browser
cost on every single push mostly re-confirms the same thing three times
at three times the cost. It would be the wrong call for an application
making heavy, direct use of engine-specific APIs or CSS features known
to diverge (complex CSS Grid/Flexbox edge cases, WebGL, platform-specific
input handling) -- there, the regression rate genuinely justifies paying
that cost continuously rather than deferring it to a nightly run.

**Q10. What's the relationship between this project's "responsive" coverage and genuine mobile-device testing (real touch input, device pixel ratios, actual mobile Safari/Chrome)?**

None yet, directly -- every test here runs against a desktop-sized
viewport in a desktop browser engine (even WebKit here is desktop
Safari's engine, not iOS Safari's). Bagisto happening to render a mobile
DOM variant alongside the desktop one means some mobile-specific markup
gets exercised incidentally, but that's a long way from testing real
touch gestures, mobile viewport meta-tag behavior, or genuine
device-specific rendering quirks -- real mobile coverage would need
either Playwright's device emulation profiles (`devices['iPhone 13']`,
etc.) as explicit additional projects, or a real device farm, neither of
which is in scope here today.
