# E-commerce Automation Framework

[![PR Checks](https://github.com/Rhijuta21/ecommerce-automation-framework/actions/workflows/pr-checks.yml/badge.svg)](https://github.com/Rhijuta21/ecommerce-automation-framework/actions/workflows/pr-checks.yml)
[![E2E Tests](https://github.com/Rhijuta21/ecommerce-automation-framework/actions/workflows/e2e-tests.yml/badge.svg)](https://github.com/Rhijuta21/ecommerce-automation-framework/actions/workflows/e2e-tests.yml)
[![Nightly Regression](https://github.com/Rhijuta21/ecommerce-automation-framework/actions/workflows/nightly-regression.yml/badge.svg)](https://github.com/Rhijuta21/ecommerce-automation-framework/actions/workflows/nightly-regression.yml)
![Java](https://img.shields.io/badge/Java-17-orange)
![Selenium](https://img.shields.io/badge/Selenium-4-43B02A)
![Playwright](https://img.shields.io/badge/Playwright-1.49-2EAD33)
![TypeScript](https://img.shields.io/badge/TypeScript-5.7-3178C6)
![Bagisto](https://img.shields.io/badge/Target-Bagisto-00ADEF)
![License](https://img.shields.io/badge/License-MIT-blue)

A dual-stack (Selenium Java + Playwright TypeScript) QA automation
framework built against **Bagisto**, a real, self-hosted, open-source
e-commerce platform -- not a toy demo site. It covers six full business
workflows end-to-end, a dedicated API test suite, a shared
database-validation layer, CI/CD, and a small AI-assisted
failure-triage tool.

Every design decision and every bug in here is real -- found by reading
Bagisto's own source, reproducing failures live, and fixing root causes,
not by guessing. The full story of each one is in
[`docs/interview-preparation/`](docs/interview-preparation/).

## Why Bagisto

Stable, actively maintained, MIT-licensed, fully self-hosted, and --
unlike several alternatives considered -- supports the *complete* order
lifecycle out of the box: real checkout, extensible payment methods, a
real RMA (returns) module, a real promotions engine, and real
order/inventory management. That matters for a project meant to exercise
full commerce workflows, not just product browsing.

## The six workflows

| # | Workflow | What it proves |
|---|----------|-----------------|
| A | Registration to Delivery | A customer can register, buy, pay, and have an order shipped to completion |
| B | Failed Payment and Recovery | A declined payment leaves no order behind, and the same cart can be retried to success |
| C | Return and Refund | A delivered order can be returned (RMA) and is refunded in full |
| D | Promotion and Coupon Management | A coupon enforces its minimum-order condition and single-use-per-customer limit |
| E | Inventory and Order Management | An order allocates stock without touching on-hand totals; cancelling releases it; shipping doesn't double-count it |
| F | Guest Checkout | A shopper with no account can complete a purchase, with no account silently created behind them |

Each workflow is implemented **twice**, independently, in both stacks --
not to double the code for its own sake, but because building the same
assertion in two different tools against the same live application
repeatedly caught bugs in one stack's assumptions that the other
stack's different approach didn't share (see
[doc 03, Q1](docs/interview-preparation/03-test-framework-architecture.md)).

## Architecture

```mermaid
flowchart TB
    subgraph Target["Target Application (Docker)"]
        Bagisto["Bagisto storefront + admin"]
        MySQL[("MySQL")]
        Mailpit["Mailpit (SMTP capture)"]
        Bagisto --- MySQL
        Bagisto -.email.-> Mailpit
    end

    subgraph Stacks["Two independent test stacks"]
        Selenium["selenium-java\nSelenium 4 + TestNG + REST Assured"]
        Playwright["playwright-typescript\nPlaywright + fixtures"]
    end

    API["api-tests\nAPIRequestContext, no browser"]
    DB["database-validation\nground-truth DB assertions"]
    AI["ai-agentic-testing\nfailure triage"]

    Selenium --> Bagisto
    Playwright --> Bagisto
    API --> Bagisto
    Selenium --> DB
    Playwright --> DB
    API --> DB
    DB -. docker exec mysql .-> MySQL

    CI["GitHub Actions\npr-checks / e2e-tests / nightly-regression"]
    CI --> Selenium
    CI --> Playwright
    CI --> API
    CI --> AI
```

## Tech stack

| Layer | Tooling |
|---|---|
| Selenium stack | Java 17, Selenium 4, TestNG, Maven, REST Assured, Allure, Log4j2, WebDriverManager |
| Playwright stack | TypeScript, Playwright Test, `APIRequestContext`, Allure |
| Target application | [Bagisto](https://bagisto.com) (Laravel/Vue, MIT), MySQL, Mailpit |
| Database validation | Shared ground-truth layer (`database-validation/`), mirrored in both stacks |
| API testing | Dedicated `api-tests/` suite against Bagisto's internal JSON API |
| AI agentic testing | `ai-agentic-testing/` -- Playwright JSON report → root-cause markdown, LLM-optional |
| CI/CD | GitHub Actions -- fast PR gate, full E2E gate, scheduled cross-browser regression |

## Repository layout

```
docker/                     docker-compose.yml, custom Bagisto addons (test payment gateway, QA seed command)
selenium-java/              Selenium 4 + TestNG stack, Workflows A-F
playwright-typescript/      Playwright stack, Workflows A-F
api-tests/                  Dedicated API test suite (no browser)
database-validation/        Shared ground-truth DB assertions, imported by both TS projects
test-data/                  Test-data generation philosophy (no static fixtures -- see test-data/README.md)
ai-agentic-testing/         AI-assisted Playwright failure triage
.github/workflows/          CI/CD pipelines
docs/interview-preparation/ 13 docs, 129 Q&A -- the real decisions and bugs behind this project
scripts/ci/                 Shared environment bootstrap/health-check scripts
```

## Getting started

Requires Docker Desktop, Node.js 22+, and JDK 17+.

```bash
# 1. Start Bagisto + Mailpit
docker compose -f docker/docker-compose.yml up -d

# 2. Deploy the QA test payment gateway and seed fixed test data
bash scripts/ci/bootstrap-bagisto.sh

# 3. Install JS dependencies (workspaces: playwright-typescript, api-tests, database-validation)
npm ci

# 4. Run the Playwright workflow suite (chromium)
cd playwright-typescript && npx playwright test --project=chromium

# 5. Run the API suite
cd ../api-tests && npx playwright test

# 6. Run the Selenium Java workflow suite
cd ../selenium-java && mvn test
```

Storefront: http://localhost:8080 · Admin: http://localhost:8080/admin
(`admin@example.com` / `admin123`) · Mailpit: http://localhost:8025

## CI/CD

Three workflows, each answering a different question at a different cost
(full reasoning in [doc 07](docs/interview-preparation/07-cicd-for-test-automation.md)):

- **`pr-checks.yml`** -- TypeScript type-check + Maven compile, no Docker, under a minute, on every push/PR.
- **`e2e-tests.yml`** -- all six workflows in both stacks, plus the API suite, chromium-only, on every push/PR.
- **`nightly-regression.yml`** -- the full Playwright Chromium/Firefox/WebKit matrix and both Selenium browsers, scheduled daily, plus AI-assisted failure triage over anything that failed.

## Interview preparation

[`docs/interview-preparation/`](docs/interview-preparation/) -- 13 docs,
129 question-and-answer pairs, every answer grounded in something this
project actually built or debugged (real locator bugs, Bagisto's
inventory dual-counter model, a genuine cross-test parallelism race and
its fix, the AI tool's design tradeoffs), not generic interview
boilerplate.

## License

MIT -- see [LICENSE](LICENSE).
