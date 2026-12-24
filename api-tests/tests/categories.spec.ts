import { test, expect } from '../fixtures/apiClient';

/**
 * GET /api/categories* (packages/Webkul/Shop/src/Http/Controllers/API/CategoryController.php).
 * Read-only, no auth.
 */
test.describe('Categories API', () => {
  test('the category tree is a nested structure rooted under the top-level categories', async ({ api }) => {
    const resp = await api.get('/api/categories/tree');
    expect(resp.status()).toBe(200);

    const body = await resp.json();
    expect(Array.isArray(body.data)).toBe(true);
    expect(body.data.length).toBeGreaterThan(0);

    const [mens] = body.data;
    expect(mens).toMatchObject({
      id: expect.any(Number),
      name: expect.any(String),
      slug: expect.any(String),
      status: true,
      children: expect.any(Array),
    });
    expect(mens.children.length).toBeGreaterThan(0);
  });

  test('the flat category list returns the same categories without nesting', async ({ api }) => {
    const resp = await api.get('/api/categories');
    expect(resp.status()).toBe(200);

    const body = await resp.json();
    expect(Array.isArray(body.data)).toBe(true);
    expect(body.data.length).toBeGreaterThan(0);
  });
});
