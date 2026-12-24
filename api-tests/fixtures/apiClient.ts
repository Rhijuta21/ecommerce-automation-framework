import { test as base, APIRequestContext } from '@playwright/test';

type Fixtures = {
  /** A fresh, isolated API session (own cookie jar/cart) per test. */
  api: APIRequestContext;
};

export const test = base.extend<Fixtures>({
  api: async ({ playwright, baseURL }, use) => {
    const context = await playwright.request.newContext({ baseURL });
    await use(context);
    await context.dispose();
  },
});

export { expect } from '@playwright/test';

/**
 * Bagisto's storefront API is session+CSRF based, not token based: a
 * mutating request needs the XSRF-TOKEN cookie value echoed back as the
 * X-XSRF-TOKEN header (Laravel's VerifyCsrfToken middleware), and that
 * cookie only exists once something has set the session up. A plain GET
 * does that same as a browser's first page load would.
 */
export async function primeCsrfToken(api: APIRequestContext): Promise<string> {
  await api.get('/');
  const state = await api.storageState();
  const cookie = state.cookies.find((c) => c.name === 'XSRF-TOKEN');
  return cookie ? decodeURIComponent(cookie.value) : '';
}
