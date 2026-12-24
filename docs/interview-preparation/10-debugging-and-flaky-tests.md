# Debugging & Flaky Test Troubleshooting

Real debugging sessions from this project, not hypotheticals -- each one
actually happened while building Workflows A-F.

---

**Q1. Walk through the Workflow D debugging session where a test read "$1,200.00" instead of the expected "$1,180.00" after applying a coupon. How was it diagnosed, and what turned out to be true?**

The automated test failed consistently at that assertion. Rather than
guessing, the next step was a live, manual, step-by-step reproduction
through Playwright's MCP browser tool using the exact same coupon/product
combination, pausing to inspect the actual page state after each action
instead of letting the automated flow run at full speed. The manual
reproduction showed the discount *did* apply correctly and the total
*did* update to $1,180.00 -- just not necessarily by the exact instant
the automated test's assertion ran. That ruled out a real functional bug
and pointed at a timing race: the test needed to wait for a specific,
later signal (the "Remove Coupon" button, part of the same re-render as
the updated total) rather than only the earlier "applied successfully"
toast.

**Q2. What's the general diagnostic principle in "manually reproduce it slowly before assuming the automated failure reflects a real bug"?**

An automated test's failure tells you *that* an assertion was false at
the moment it ran; it doesn't by itself tell you *why* -- a genuine
regression and a timing race produce the identical failed assertion. A
careful, deliberate manual walkthrough (pausing between each step,
inspecting actual state rather than trusting the next automated action
to happen at the "right" moment) directly distinguishes the two, because
a human naturally introduces the pauses a race condition needed all
along to not occur.

**Q3. This project found a locator bug where `text()='Grand Total'` never matched a real, visible element in Selenium, despite the text being plainly visible on the page. What was actually happening, and how was it found?**

Vue's compiled template preserved the literal whitespace/indentation
inside the `<p>` tag as part of the text node's actual content (`"\n
Grand Total            "`, not `"Grand Total"`), so an *exact* text()
match in XPath never matched the live rendered node -- only an inert
`<script type="text/x-template">` definition elsewhere in the page
(never rendered, never visible) happened to contain the same text,
which is what made a naive `grep` of a page-source dump for "Grand
Total" misleadingly suggest the element existed and should have
matched. It was found by dumping the actual page source to a file at the
exact moment of failure and reading the surrounding markup byte-for-byte,
rather than trusting that "the text is visible on screen" meant "an
exact-match locator for that text is correct."

**Q4. Why did switching that locator from `text()='Grand Total'` to `normalize-space(text())='Grand Total'` fix it, and what's the general lesson for XPath text matching against any JS-templated page?**

`normalize-space()` collapses leading/trailing/internal whitespace runs
to single spaces before comparing, which matches how a human (or
Playwright's own text-matching, which does this by default) perceives
"the text says Grand Total" regardless of the exact whitespace a
template compiler happened to emit around it. The general lesson: an
exact `text()` match is only safe against hand-written, unindented HTML;
against anything compiled from a templating engine, assume whitespace
noise exists and reach for `normalize-space()` by default, not as an
afterthought once a test mysteriously fails.

**Q5. A different test timed out waiting for a "Remove Coupon" button that, per the page's own Blade source, should have existed. What was actually wrong, and how is it different in kind from the whitespace bug above?**

The element in question was an icon-only button -- its accessible name
came from a `title`/`aria-label` attribute, not from any inner text at
all. A locator written as `contains(., 'Remove Coupon')` (checking text
content) could never match it regardless of whitespace normalization,
because there was no text content to match in the first place. This is
a different *category* of locator mistake than doc Q4's: not "the text
match needs normalizing," but "this element's accessible name doesn't
come from text content at all" -- the fix was switching to
`@aria-label='Remove Coupon' or @title='Remove Coupon'`, an attribute
match instead of a text match.

**Q6. Describe the Docker container investigation into why `docker exec mkdir -p` followed by a separate `docker cp` call sometimes failed to deploy a file, and what the actual root cause and fix were.**

A directory created via `docker exec <container> mkdir -p <path>`, then
targeted moments later by a *separate* `docker cp` call, sometimes no
longer existed by the time the copy ran -- some startup/health routine
inside this particular image resets parts of its `app/` directory
shortly after boot, reaping a just-created directory the same way a
cleanup job would. The fix was re-running `mkdir -p` immediately before
*each* `docker cp` call, rather than once up front for all of them --
treating directory existence as something that needs re-confirming at
the moment of use, not something safe to assume stays true for the
duration of a multi-step deployment script.

**Q7. This project discovered PHP-FPM's opcache wasn't picking up changed files even with `opcache.validate_timestamps=On`. Why would that setting not be sufficient, and what actually fixed it?**

`validate_timestamps=On` makes opcache re-check a file's modification
time on each request and recompile if it changed -- in theory, enough.
In practice, against this specific container image, newly deployed code
still wasn't reliably picked up, which only a full `supervisorctl
restart php-fpm` (restarting the PHP-FPM worker processes entirely)
resolved consistently. The practical lesson: a documented configuration
flag "should" solve a caching staleness problem, but verifying it
actually does against the *specific* runtime in front of you (not just
trusting the documentation) is what separates a five-minute fix from an
hour of confused re-deployment attempts.

**Q8. Describe the Workflow F guest-checkout investigation: what did the symptom look like, what were the false leads, and what was the actual root cause?**

Every guest checkout attempt redirected straight to `/customer/login`,
even though the admin UI plainly showed "Allow guest checkout" enabled,
and `php artisan tinker` confirmed the config value really was `'1'` at
the exact moment of the request. A server-side redirect log (captured
via a live, instrumented reproduction) confirmed it was a genuine
302 from the server, not a client-side navigation mistake -- ruling out
a test bug. Reading the actual controller logic (not assuming the
documented global setting was the only gate) revealed a *second*,
undocumented check: `Cart::requiresSignInToCheckout()` also requires
every cart item's *product* to have its own `guest_checkout` attribute
set to true, independent of the global setting -- and the demo catalog
shipped with every product defaulted to `guest_checkout=0`. The fix was
seeding that per-product attribute, not touching the global config at
all.

**Q9. What's the general debugging technique this project used repeatedly when a symptom (a redirect, a validation failure, a silently-ignored field) didn't match what the documented/expected configuration implied it should do?**

Read the actual source of the controller/service class handling the
request, specifically every conditional branch that could produce the
observed behavior -- not just the one branch that matches the obvious,
documented explanation. In an open-source Laravel application like
Bagisto, this is almost always tractable: `grep` for the route name to
find the controller, read every `if` in the relevant method, and treat
each one as a hypothesis to check directly (via `tinker`, a direct DB
query, or a live reproduction) rather than assuming the first plausible-
sounding one is correct.

**Q10. What distinguishes a genuinely flaky test from a test that's correctly, repeatedly catching a race condition that only sometimes manifests? How did this project tell the two apart in practice?**

A "flaky" label is often a shortcut for "I didn't find the actual cause
yet" -- in this project, every failure initially suspected as flakiness
turned out, on investigation, to have a specific, fixable cause: a
timing race needing a better wait condition, a genuine cross-test data
race needing sequential execution, or a locator bug that only manifested
under certain DOM states. The practical test: if a failure can be made
to reproduce reliably by slowing down or isolating the exact conditions
(a manual step-by-step walkthrough, running a test alone instead of in a
suite), it has a findable cause and isn't "just flaky" -- that
framing was treated as a last resort here, not a first explanation.
