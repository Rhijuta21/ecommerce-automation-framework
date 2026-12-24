import { defineConfig } from '@playwright/test';

/**
 * API-only suite -- no browser projects. Every test drives
 * request.newContext() directly (see fixtures/apiClient.ts), since
 * Bagisto's storefront API is session+CSRF based, not token based, and
 * each test needs its own isolated session/cart.
 */
export default defineConfig({
  testDir: './tests',
  timeout: 30_000,
  expect: { timeout: 10_000 },
  fullyParallel: true,
  retries: process.env.CI ? 1 : 0,
  workers: process.env.CI ? 4 : undefined,
  reporter: [
    ['list'],
    ['html', { outputFolder: 'playwright-report', open: 'never' }],
    ['allure-playwright', { resultsDir: 'allure-results' }],
  ],
  use: {
    baseURL: process.env.BASE_URL ?? 'http://localhost:8080',
  },
});
