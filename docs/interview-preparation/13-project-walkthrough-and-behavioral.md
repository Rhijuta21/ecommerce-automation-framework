# Project Walkthrough & Behavioral Questions

How to talk about this project in an interview -- a project summary,
then STAR-structured answers to common behavioral prompts, each
grounded in something that actually happened while building it.

---

## 30-second project summary

"I built a dual-stack (Selenium Java + Playwright TypeScript) automation
framework against Bagisto, a real, self-hosted open-source e-commerce
platform -- not a toy demo site. It covers six full business workflows
end-to-end: registration through delivery, failed-payment recovery,
returns and refunds, coupon management, inventory/order management, and
guest checkout. Beyond the UI layer, there's a dedicated API test suite,
a shared database-validation layer for ground-truth assertions the UI
can't make, a CI/CD pipeline with a fast PR gate and a scheduled
cross-browser regression run, and a small AI-assisted failure-triage
tool. Most of what made it interesting wasn't writing the happy-path
tests -- it was the real bugs and gotchas in how a non-trivial Laravel
application actually behaves, which I had to find by reading its source,
not by guessing."

---

**Q1. "Tell me about a time you found a bug that wasn't where you expected it."**

**Situation:** Workflow F (Guest Checkout) consistently redirected every
guest to the login page, even though the admin UI and a direct
`php artisan tinker` check both confirmed the global "Allow guest
checkout" setting was enabled.
**Task:** Determine why a setting that was verifiably `true` was still
producing the opposite behavior.
**Action:** Rather than assume the global setting was lying or the test
was somehow wrong, I read the actual controller logic handling the
checkout route end-to-end, treating every conditional branch as a
hypothesis rather than stopping at the first plausible one. That
surfaced a second, undocumented gate -- a per-product `guest_checkout`
attribute, checked independently of the global setting -- that the demo
catalog had never set on any product.
**Result:** Fixed by seeding that attribute on the shared test product,
not by touching the setting that looked like the obvious culprit. The
general habit this reinforced: when documented behavior and observed
behavior disagree, read the source before trusting either one.

**Q2. "Describe a situation where you had to decide between a quick fix and a more thorough one."**

**Situation:** While designing the CI pipeline's regression job, I
realized that running the full six-workflow suite together (rather than
one spec file at a time, as every prior run had done) would likely
expose a dormant problem: several workflows shared one demo product's
stock as a test baseline.
**Task:** Decide how to make concurrent execution of the full suite
safe.
**Action:** The quick fix would have been adding retries or longer waits
around the flaky-looking assertions once they started failing
intermittently. Instead, I diagnosed the actual mechanism first (a
genuine cross-test race on shared mutable state, not a timing issue at
all) and set both test runners (TestNG, Playwright) to run sequentially,
documenting *why* directly in both config files so a future engineer
wouldn't "fix" the slowdown by re-enabling parallelism without
understanding the tradeoff.
**Result:** A slower but deterministically correct regression suite,
with the actual root cause documented rather than papered over with
retries that would have masked it intermittently rather than fixing it.

**Q3. "Tell me about a time you had to learn a new system quickly to get your work done."**

**Situation:** Several workflows (returns/RMA, coupons, inventory)
depended on business rules Bagisto doesn't document anywhere
user-facing -- RMA eligibility snapshotting at order time, the
dual-counter inventory model, a cancel rule tied to invoice status.
**Task:** Build correct, meaningful tests against rules I had no
documentation for.
**Action:** Went straight to the Laravel source -- route files to find
the right controller, the controller's validation/business logic, and
the underlying repository methods -- treating the codebase itself as the
specification, since no other specification existed. Confirmed each
finding against the live application (via `tinker`, direct DB queries,
or deliberate manual reproduction) before writing a test around it.
**Result:** Tests that encode real, source-verified business rules
(documented directly in code comments for future readers) rather than
assumptions, catching real discrepancies like the inventory
dual-counter model that a surface-level test would have missed
entirely.

**Q4. "Describe a time you improved a process or tool beyond what was strictly asked."**

**Situation:** Nothing in the original project scope required building a
failure-triage tool -- it was listed as optional.
**Task:** Decide whether and how to approach it, given it wasn't
required.
**Action:** Rather than skip it or build something superficial just to
check a box, I designed it to solve a real problem this project's own
CI would actually have (a human needing to triage failures across a
growing six-workflow, two-stack suite), with a deliberate constraint
that it had to work even without a paid API key, since a tool that
silently stops being useful the moment a secret isn't configured isn't
a tool a reviewer can actually rely on.
**Result:** A small, genuinely useful addition wired directly into the
nightly regression workflow, built with the same rigor (graceful
degradation, clear scope boundaries on what it does and doesn't do) as
the rest of the project, rather than treated as a throwaway "optional"
item.

**Q5. "Tell me about a time you had to balance thoroughness against time constraints."**

**Situation:** Building six full workflows across two independent
stacks, plus API tests, CI/CD, and documentation, within one engagement.
**Task:** Decide what depth of coverage each piece actually warranted.
**Action:** Applied a consistent risk-based lens rather than uniform
effort everywhere -- full cross-browser coverage runs nightly, not on
every push, because most regressions aren't browser-specific; the API
suite covers functional/negative/boundary cases per endpoint rather than
exhaustively fuzzing every possible input; the AI tool solves one
well-scoped problem (failure triage) rather than attempting a broader,
shallower "AI does everything" feature set.
**Result:** A project where every piece is built to a consistent
standard of correctness, with the *scope* of each piece calibrated to
its actual value rather than spread thin trying to maximize the number
of features touched.

**Q6. "Describe a disagreement you had with a requirement or a design decision, and how you handled it."**

**Situation:** The project brief asked for REST Assured specifically as
part of the Java stack's API testing approach. Building a dedicated API
suite in that same style would have meant standing up a second Maven
module largely duplicating coverage already achievable in TypeScript.
**Task:** Decide how to resolve a tension between the stated preference
and the most efficient path to genuinely useful coverage.
**Action:** Rather than silently picking one approach, I raised the
tradeoff directly and let the actual stakeholder decide, framing it as a
real choice (Playwright-only vs. a duplicated Java module vs. both) with
honest costs attached to each option, instead of assuming my own
preference should win by default.
**Result:** A scoped decision made collaboratively, with the reasoning
documented rather than silently resolved -- the same instinct that shows
up throughout this project's comments: explain *why* a choice was made,
not just what was chosen.

**Q7. "Tell me about a time you had to be confident a test failure was NOT a bug in the application."**

**Situation:** A Workflow D test read an unexpected pre-discount total
after applying a coupon, which could plausibly have meant the coupon
logic itself was broken.
**Task:** Determine, with confidence, whether this was an application
bug or a test timing issue before reporting it either way.
**Action:** Reproduced the exact scenario manually, step by step, with
explicit pauses to inspect real page state between actions -- not
trusting the automated test's timing, and not assuming innocence either.
The manual reproduction showed the discount genuinely did apply
correctly; it just hadn't yet by the specific instant the automated
assertion ran.
**Result:** Confidently ruled out an application bug with direct
evidence rather than a guess, then fixed the actual test-timing issue
(waiting for a more specific signal) -- avoiding the cost of either
wrongly filing a false bug report or wrongly dismissing a real one
without verifying.

**Q8. "What would you do differently if you were starting this project over?"**

Give each workflow's inventory-dependent assertions their own dedicated
product from the start, rather than sharing one demo product across
several workflows -- the cross-test race this project found and fixed
(doc 01, Q10) would never have been possible in the first place with
that design, and it's a cheap decision to make early that gets
expensive to retrofit once six workflows already depend on the shared
product's existing SKU and seeded attributes.
