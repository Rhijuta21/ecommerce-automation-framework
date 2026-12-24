import { test, expect } from '../fixtures/apiClient';

/**
 * GET /api/products and its related/up-sell sub-resources
 * (packages/Webkul/Shop/src/Http/Controllers/API/ProductController.php).
 * Read-only, no auth, no CSRF needed.
 */
test.describe('Products API', () => {
  test('lists products with the expected envelope shape', async ({ api }) => {
    const resp = await api.get('/api/products');
    expect(resp.status()).toBe(200);

    const body = await resp.json();
    expect(Array.isArray(body.data)).toBe(true);
    expect(body.data.length).toBeGreaterThan(0);
    expect(body.meta).toMatchObject({
      current_page: expect.any(Number),
      total: expect.any(Number),
    });

    const [first] = body.data;
    expect(first).toMatchObject({
      id: expect.any(Number),
      sku: expect.any(String),
      name: expect.any(String),
      url_key: expect.any(String),
      is_saleable: expect.any(Boolean),
    });
  });

  test('filters by a search query', async ({ api }) => {
    const resp = await api.get('/api/products', { params: { query: 'tablet' } });
    expect(resp.status()).toBe(200);

    const body = await resp.json();
    expect(body.data.length).toBeGreaterThan(0);
    expect(body.data.every((p: { name: string }) => p.name.toLowerCase().includes('tablet'))).toBe(true);
  });

  test('a query with no matches returns an empty list, not an error', async ({ api }) => {
    const resp = await api.get('/api/products', { params: { query: 'zzzznonexistentproductzzzz' } });
    expect(resp.status()).toBe(200);

    const body = await resp.json();
    expect(body.data).toEqual([]);
  });

  test('related products for a real product id returns a list', async ({ api }) => {
    // Looked up by name search + SKU match rather than a hardcoded id --
    // product ids are whatever the demo catalog seeder assigned them, not
    // something this suite should pin to a specific environment's
    // numbering. (Search only indexes name, not SKU, hence searching
    // "tablet" rather than the SKU itself.)
    const searchResp = await api.get('/api/products', { params: { query: 'tablet' } });
    const { data } = await searchResp.json();
    const tablet = data.find((p: { sku: string }) => p.sku === 'el-android-tablet');
    expect(tablet, 'expected the shared test product to exist in the catalog').toBeTruthy();

    const resp = await api.get(`/api/products/${tablet.id}/related`);
    expect(resp.status()).toBe(200);

    const body = await resp.json();
    expect(Array.isArray(body.data)).toBe(true);
  });

  test('related products for a non-existent product id is a client error, not a 200 with empty data', async ({ api }) => {
    const resp = await api.get('/api/products/999999999/related');
    expect(resp.status()).toBeGreaterThanOrEqual(400);
    expect(resp.status()).toBeLessThan(500);
  });

  test('related products for a non-numeric product id is a client error', async ({ api }) => {
    const resp = await api.get('/api/products/not-a-number/related');
    expect(resp.status()).toBeGreaterThanOrEqual(400);
    expect(resp.status()).toBeLessThan(500);
  });
});
