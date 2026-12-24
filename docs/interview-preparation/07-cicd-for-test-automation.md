# CI/CD for Test Automation

Grounded in `.github/workflows/` (`pr-checks.yml`, `e2e-tests.yml`,
`nightly-regression.yml`) and the shared `setup-bagisto` composite
action.

---

**Q1. Why three separate workflow files instead of one that does everything?**

Each answers a different question at a different cost, and bundling
them would force every push to pay the most expensive one's cost for the
cheapest one's question. `pr-checks.yml` (TypeScript type-check + Maven
compile, no Docker) answers "does this still compile" in under a
minute. `e2e-tests.yml` (full stack, chromium-only) answers "do the
actual workflows still pass" in several minutes. `nightly-regression.yml`
(full cross-browser matrix, scheduled) answers "does this hold across
every supported browser" once a day, because that answer doesn't need
to block every single push to get -- a cross-browser regression is
valuable to catch within a day, not necessarily within the same PR.

**Q2. Why is there a reusable composite action (`.github/actions/setup-bagisto`) instead of copy-pasting the same steps into each workflow?**

The boot sequence has real, documented subtlety (`docker compose up`,
then poll until the storefront actually responds -- not a fixed sleep --
then deploy the custom payment gateway addon and seed fixed test data,
in that exact order) that two other workflows both need identically.
Defining it once means a future fix to that sequence (say, a longer
boot time needed after a Bagisto image update) happens in one file, not
three independently-drifting copies.

**Q3. Why poll for the app to respond (`wait-for-bagisto.sh`) instead of a fixed `sleep 60`?**

A fixed sleep either wastes CI minutes on every run where boot happens
to finish faster, or silently starts tests too early on the runs where
it doesn't -- and "too early" doesn't fail cleanly, it fails as
confusing, hard-to-reproduce test errors that look like application bugs.
Polling adapts to whatever actually happens: `curl --fail` against the
homepage every 5 seconds, up to a bounded timeout that still fails the
job clearly (with a readable message) if the app genuinely never comes
up, rather than hanging the whole workflow indefinitely.

**Q4. This project found and fixed a real bug in its own test configuration while building the CI pipeline, not while running tests locally. What was it, and why did building CI surface it rather than normal test runs?**

Both `playwright.config.ts`'s `fullyParallel: true` and
`testng-regression.xml`'s `parallel="methods"` let different workflow
tests run concurrently against the same shared demo product's stock
counter -- a genuine cross-test race (see doc 01, Q10). It had never
been exercised before because every test run up to that point had been
a single spec file or test class in isolation (`mvn test -Dtest=...`,
`npx playwright test tests/workflowX.spec.ts`); designing a CI job that
runs the *entire* suite together, which is the whole point of a
regression gate, was what first put two colliding tests in the same
process at the same time.

**Q5. What's `continue-on-error: true` + a separate explicit `exit 1` step doing in `nightly-regression.yml`, instead of just letting the test step fail normally?**

It lets the AI failure-analysis step and the artifact-upload step still
run *after* a test failure (both have `if: always()`), rather than the
job stopping dead at the first failing step and never producing a
report explaining what failed. The final step
(`if: steps.tests.outcome == 'failure'` then `exit 1`) is what actually
marks the job failed for GitHub's UI/notifications -- deferred
deliberately to the end, after the useful diagnostic artifacts have
already been generated and uploaded.

**Q6. Why does `ANTHROPIC_API_KEY` being unset not break `nightly-regression.yml`?**

Because `ai-agentic-testing/src/failureAnalyzer.ts` was explicitly
designed with that case in mind -- it checks for the environment
variable and falls back to a rule-based heuristic classification with no
network call at all when it's absent (see doc 12). A CI step depending
on an optional secret should degrade, not fail, when that secret isn't
configured -- especially relevant for a public/fork PR context, where
secrets are deliberately withheld by GitHub for security reasons
regardless of what the repo owner configured.

**Q7. Why install only Chromium for `e2e-tests.yml` but all three engines for `nightly-regression.yml`?**

Browser installation and the test run itself are both real wall-clock
cost on every job; paying for Firefox and WebKit's install + execution
time on *every single push* buys very little extra confidence for most
changes (most regressions that are browser-specific are rare relative to
the volume of pushes), while a scheduled once-a-day run can absorb that
cost without blocking anyone's immediate feedback loop. This is a
direct application of risk-based test selection to CI design, not just
to which tests exist.

**Q8. How does this pipeline avoid needing a database client or PHP toolchain installed on the GitHub-hosted runner itself?**

Every database query and every piece of server-side provisioning
(deploying the test payment gateway, seeding fixed test data) runs via
`docker exec <container> ...` against the already-running Bagisto
container -- the runner only needs the `docker` CLI, which GitHub-hosted
Ubuntu runners ship with by default. This mirrors exactly how local
development works too (same `docker exec` commands, same container),
so there's no "it works differently in CI" surface to maintain.

**Q9. What would you add to this pipeline next, if given another iteration?**

Caching Docker layers for the Bagisto image pull (currently paid fresh
on every job run) would meaningfully cut boot time across all three
workflows. Separately, `e2e-tests.yml` currently has no retry-on-
infrastructure-flake mechanism distinct from Playwright's own
`retries: 1` -- a transient Docker Hub pull failure or a GitHub Actions
runner network blip currently fails the whole job the same way a real
test regression would, with no distinction in the job summary between
"the app broke" and "the runner's network hiccuped."

**Q10. Why run `mvn --batch-mode --no-transfer-progress` in CI specifically, rather than a plain `mvn test`?**

`--batch-mode` disables Maven's interactive/ANSI-colored console output,
which otherwise produces noisy, hard-to-read logs in a non-interactive
CI log viewer (escape codes rendered as literal garbage characters).
`--no-transfer-progress` suppresses the per-artifact download progress
bar spam, which can otherwise balloon a CI log to thousands of lines
for a cold dependency cache with nothing useful in it. Neither flag
changes test behavior -- they're purely about keeping CI output
readable.
