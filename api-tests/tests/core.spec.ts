import { test, expect } from '../fixtures/apiClient';

/**
 * GET /api/core/countries, /api/core/states
 * (packages/Webkul/Shop/src/Http/Controllers/API/CoreController.php).
 * Read-only, no auth. Used by the checkout address form's country/state
 * dropdowns.
 */
test.describe('Core API', () => {
  test('countries returns the full ISO list with id/code/name', async ({ api }) => {
    const resp = await api.get('/api/core/countries');
    expect(resp.status()).toBe(200);

    const body = await resp.json();
    expect(Array.isArray(body.data)).toBe(true);
    expect(body.data.length).toBeGreaterThan(200); // ISO 3166 is ~250 entries

    const us = body.data.find((c: { code: string }) => c.code === 'US');
    expect(us).toMatchObject({ id: expect.any(Number), code: 'US', name: 'United States' });
  });

  test('states is grouped by country code and includes US states', async ({ api }) => {
    const resp = await api.get('/api/core/states');
    expect(resp.status()).toBe(200);

    const body = await resp.json();
    expect(Array.isArray(body.data.US)).toBe(true);
    expect(body.data.US.length).toBeGreaterThan(40); // 50 states + DC + territories

    const california = body.data.US.find((s: { default_name: string }) => s.default_name === 'California');
    expect(california).toBeTruthy();
  });
});
