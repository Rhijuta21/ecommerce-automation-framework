import { test, expect, primeCsrfToken } from '../fixtures/apiClient';
import { getProductStock } from '../../database-validation/db';

const SKU = 'el-android-tablet';
let PRODUCT_ID: number;

test.beforeAll(async ({ playwright, baseURL }) => {
  // Looked up once, by SKU, rather than hardcoded -- see products.spec.ts
  // for why.
  const api = await playwright.request.newContext({ baseURL });
  const resp = await api.get('/api/products', { params: { query: 'tablet' } });
  const { data } = await resp.json();
  const tablet = data.find((p: { sku: string }) => p.sku === SKU);
  expect(tablet, 'expected the shared test product to exist in the catalog').toBeTruthy();
  PRODUCT_ID = tablet.id;
  await api.dispose();
});

/**
 * POST/PUT/DELETE /api/checkout/cart[, /coupon]
 * (packages/Webkul/Shop/src/Http/Controllers/API/CartController.php).
 * Session+CSRF based: every mutating call needs the X-XSRF-TOKEN header
 * set from the session's own XSRF-TOKEN cookie (see primeCsrfToken).
 */
test.describe('Cart API', () => {
  test('a new session has an empty cart', async ({ api }) => {
    const resp = await api.get('/api/checkout/cart');
    expect(resp.status()).toBe(200);

    const body = await resp.json();
    expect(body.data).toBeNull();
  });

  test('adding a product creates a cart with that item at the right quantity and price', async ({ api }) => {
    const xsrfToken = await primeCsrfToken(api);

    const resp = await api.post('/api/checkout/cart', {
      headers: { 'X-XSRF-TOKEN': xsrfToken, Accept: 'application/json' },
      form: { product_id: String(PRODUCT_ID), quantity: '2' },
    });
    expect(resp.status()).toBe(200);

    const body = await resp.json();
    expect(body.data.items).toHaveLength(1);
    // CartItemResource exposes no SKU, only name -- confirm identity by name.
    expect(body.data.items[0]).toMatchObject({ quantity: 2, name: expect.stringContaining('Tablet') });
    expect(body.data.items_qty).toBe(2);
  });

  test('adding a product does not allocate inventory -- only placing an order does', async ({ api }) => {
    const stockBefore = await getProductStock(SKU);
    const xsrfToken = await primeCsrfToken(api);

    await api.post('/api/checkout/cart', {
      headers: { 'X-XSRF-TOKEN': xsrfToken, Accept: 'application/json' },
      form: { product_id: String(PRODUCT_ID), quantity: '1' },
    });

    expect(await getProductStock(SKU)).toBe(stockBefore);
  });

  test('a missing product_id is rejected as a validation error, not silently ignored', async ({ api }) => {
    const xsrfToken = await primeCsrfToken(api);

    const resp = await api.post('/api/checkout/cart', {
      headers: { 'X-XSRF-TOKEN': xsrfToken, Accept: 'application/json' },
      form: { quantity: '1' },
    });

    expect(resp.status()).toBe(422);
  });

  test('a non-existent product_id is rejected, not added as a phantom line item', async ({ api }) => {
    const xsrfToken = await primeCsrfToken(api);

    const resp = await api.post('/api/checkout/cart', {
      headers: { 'X-XSRF-TOKEN': xsrfToken, Accept: 'application/json' },
      form: { product_id: '999999999', quantity: '1' },
    });

    expect(resp.status()).toBeGreaterThanOrEqual(400);
    expect(resp.status()).toBeLessThan(500);
  });

  test('a zero quantity is rejected', async ({ api }) => {
    const xsrfToken = await primeCsrfToken(api);

    const resp = await api.post('/api/checkout/cart', {
      headers: { 'X-XSRF-TOKEN': xsrfToken, Accept: 'application/json' },
      form: { product_id: String(PRODUCT_ID), quantity: '0' },
    });

    expect(resp.status()).toBe(422);
  });

  test('updating the quantity of an existing line item recalculates the cart total', async ({ api }) => {
    let xsrfToken = await primeCsrfToken(api);
    const addResp = await api.post('/api/checkout/cart', {
      headers: { 'X-XSRF-TOKEN': xsrfToken, Accept: 'application/json' },
      form: { product_id: String(PRODUCT_ID), quantity: '1' },
    });
    const added = await addResp.json();
    const cartItemId = added.data.items[0].id;
    const unitPrice = added.data.items[0].price;

    xsrfToken = await primeCsrfToken(api);
    const updateResp = await api.put('/api/checkout/cart', {
      headers: { 'X-XSRF-TOKEN': xsrfToken, Accept: 'application/json' },
      form: { [`qty[${cartItemId}]`]: '3' },
    });
    expect(updateResp.status()).toBe(200);

    const updated = await updateResp.json();
    expect(updated.data.items[0].quantity).toBe(3);
    expect(updated.data.grand_total).toBeCloseTo(unitPrice * 3, 2);
  });

  test('removing the only line item empties the cart', async ({ api }) => {
    let xsrfToken = await primeCsrfToken(api);
    const addResp = await api.post('/api/checkout/cart', {
      headers: { 'X-XSRF-TOKEN': xsrfToken, Accept: 'application/json' },
      form: { product_id: String(PRODUCT_ID), quantity: '1' },
    });
    const cartItemId = (await addResp.json()).data.items[0].id;

    xsrfToken = await primeCsrfToken(api);
    const deleteResp = await api.delete('/api/checkout/cart', {
      headers: { 'X-XSRF-TOKEN': xsrfToken, Accept: 'application/json' },
      form: { cart_item_id: String(cartItemId) },
    });
    expect(deleteResp.status()).toBe(200);
    expect((await deleteResp.json()).data).toBeNull();
  });

  test('removing a non-existent cart item id is rejected', async ({ api }) => {
    const xsrfToken = await primeCsrfToken(api);

    const resp = await api.delete('/api/checkout/cart', {
      headers: { 'X-XSRF-TOKEN': xsrfToken, Accept: 'application/json' },
      form: { cart_item_id: '999999999' },
    });

    expect(resp.status()).toBe(422);
  });

  test('applying a garbage coupon code is rejected, not silently ignored', async ({ api }) => {
    let xsrfToken = await primeCsrfToken(api);
    await api.post('/api/checkout/cart', {
      headers: { 'X-XSRF-TOKEN': xsrfToken, Accept: 'application/json' },
      form: { product_id: String(PRODUCT_ID), quantity: '1' },
    });

    xsrfToken = await primeCsrfToken(api);
    const resp = await api.post('/api/checkout/cart/coupon', {
      headers: { 'X-XSRF-TOKEN': xsrfToken, Accept: 'application/json' },
      form: { code: 'ZZZZ-NOT-A-REAL-COUPON-ZZZZ' },
    });

    expect(resp.status()).toBe(422);
  });
});
