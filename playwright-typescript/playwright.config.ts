import { defineConfig, devices } from '@playwright/test';

export default defineConfig({
  testDir: './tests',
  timeout: 45_000,
  expect: { timeout: 10_000 },
  // Not a speed oversight: several workflows (B, C, D, E) snapshot the
  // SAME shared demo product's stock as a baseline, then assert it moved
  // by exactly the quantity that one test's own order placed. Running
  // those workflows concurrently -- across workers or across browser
  // projects, both hit the same backend -- lets one test's order
  // placement land between another's baseline read and its own
  // assertion, corrupting both. Each workflow already uses unique
  // customers/coupons per run (safe to parallelize on that front); it's
  // specifically the shared product's inventory counter that isn't
  // test-isolated. See the matching note in
  // selenium-java/src/test/resources/testng-regression.xml.
  fullyParallel: false,
  retries: process.env.CI ? 1 : 0,
  workers: 1,
  reporter: [
    ['list'],
    ['html', { outputFolder: 'playwright-report', open: 'never' }],
    ['allure-playwright', { resultsDir: 'allure-results' }],
  ],
  use: {
    baseURL: process.env.BASE_URL ?? 'http://localhost:8080',
    trace: 'retain-on-failure',
    screenshot: 'only-on-failure',
    video: 'retain-on-failure',
  },
  projects: [
    { name: 'chromium', use: { ...devices['Desktop Chrome'] } },
    { name: 'firefox', use: { ...devices['Desktop Firefox'] } },
    { name: 'webkit', use: { ...devices['Desktop Safari'] } },
  ],
});
