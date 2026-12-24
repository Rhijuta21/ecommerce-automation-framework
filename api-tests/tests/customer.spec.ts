import { randomUUID } from 'node:crypto';
import { APIRequestContext } from '@playwright/test';
import { test, expect, primeCsrfToken } from '../fixtures/apiClient';
import { customerAccountExists } from '../../database-validation/db';

/**
 * POST /customer/register (packages/Webkul/Shop/.../Customer/RegistrationController.php)
 * and POST /api/customer/login (packages/Webkul/Shop/.../API/CustomerController.php).
 *
 * Registration itself isn't a JSON API endpoint -- it's a plain web form
 * controller that redirects to the login page on success, with no
 * explicit JSON branch -- so this submits it the same way the other
 * non-JSON endpoints in this project are submitted (direct POST, CSRF
 * token from the session cookie) and confirms the result through the
 * real DB, then uses that account to test the genuinely JSON-API login
 * endpoint's success and failure paths.
 */
test.describe('Customer API', () => {
  function newEmail(): string {
    return `qa.api.${randomUUID().slice(0, 8)}@example.test`;
  }

  async function register(api: APIRequestContext, email: string, password: string) {
    const xsrfToken = await primeCsrfToken(api);

    return api.post('/customer/register', {
      headers: { 'X-XSRF-TOKEN': xsrfToken, Accept: 'application/json' },
      form: {
        first_name: 'QA',
        last_name: 'ApiCustomer',
        email,
        password,
        password_confirmation: password,
      },
    });
  }

  test('registering creates a real customer account', async ({ api }) => {
    const email = newEmail();
    const resp = await register(api, email, 'Password@123');

    expect(resp.ok()).toBe(true);
    expect(await customerAccountExists(email)).toBe(true);
  });

  test('registering with mismatched password confirmation is rejected, no account created', async ({ api }) => {
    const email = newEmail();
    const xsrfToken = await primeCsrfToken(api);

    const resp = await api.post('/customer/register', {
      headers: { 'X-XSRF-TOKEN': xsrfToken, Accept: 'application/json' },
      form: {
        first_name: 'QA',
        last_name: 'ApiCustomer',
        email,
        password: 'Password@123',
        password_confirmation: 'ADifferentPassword@123',
      },
    });

    expect(resp.status()).toBe(422);
    expect(await customerAccountExists(email)).toBe(false);
  });

  test('registering twice with the same email is rejected the second time', async ({ api }) => {
    const email = newEmail();
    const first = await register(api, email, 'Password@123');
    expect(first.ok()).toBe(true);

    const second = await register(api, email, 'Password@123');
    expect(second.status()).toBe(422);
  });

  test('logging in with the correct credentials succeeds', async ({ api }) => {
    const email = newEmail();
    const password = 'Password@123';
    await register(api, email, password);

    const xsrfToken = await primeCsrfToken(api);
    const resp = await api.post('/api/customer/login', {
      headers: { 'X-XSRF-TOKEN': xsrfToken, Accept: 'application/json' },
      form: { email, password },
    });

    expect(resp.status()).toBe(200);
  });

  test('logging in with the wrong password is rejected', async ({ api }) => {
    const email = newEmail();
    await register(api, email, 'Password@123');

    const xsrfToken = await primeCsrfToken(api);
    const resp = await api.post('/api/customer/login', {
      headers: { 'X-XSRF-TOKEN': xsrfToken, Accept: 'application/json' },
      form: { email, password: 'TheWrongPassword@999' },
    });

    expect(resp.status()).toBe(403);
  });

  test('logging in with an email that has no account is rejected the same way as a wrong password', async ({ api }) => {
    const xsrfToken = await primeCsrfToken(api);
    const resp = await api.post('/api/customer/login', {
      headers: { 'X-XSRF-TOKEN': xsrfToken, Accept: 'application/json' },
      form: { email: newEmail(), password: 'Whatever@123' },
    });

    // Same 403 as a wrong password, not a 404 or a different shape --
    // the API doesn't leak whether an email is registered.
    expect(resp.status()).toBe(403);
  });

  test('logging in with a missing password is a validation error', async ({ api }) => {
    const xsrfToken = await primeCsrfToken(api);
    const resp = await api.post('/api/customer/login', {
      headers: { 'X-XSRF-TOKEN': xsrfToken, Accept: 'application/json' },
      form: { email: newEmail() },
    });

    expect(resp.status()).toBe(422);
  });
});
