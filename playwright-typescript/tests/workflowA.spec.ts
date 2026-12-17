import { test, expect } from '../fixtures/pages';
import { newRegisteredCustomer } from '../test-data/customerFactory';
import { defaultUsAddress } from '../test-data/address';

// Ample demo stock -- the low-stock SKU is reserved for Workflow E, see test-data/README.md.
const PRODUCT_URL_KEY = '101-inch-android-tablet-with-octa-core-processor-64gb-storage';

/**
 * Workflow A -- Customer Registration to Order Delivery.
 *
 * Register -> login -> browse/search -> product details -> add to cart ->
 * checkout (address, free shipping, QA Test Gateway) -> approve payment ->
 * verify order placed -> admin ships the order -> verify final status is
 * Completed (Bagisto has no separate "Delivered" state; Completed is the
 * terminal, fully-fulfilled state once a shipment covers the whole order).
 */
test.describe('Workflow A: Registration to Delivery', { tag: '@smoke' }, () => {
  test('a registered customer can complete an order end-to-end through delivery', async ({
    page,
    registrationPage,
    loginPage,
    homePage,
    productDetailsPage,
    cartPage,
    checkoutPage,
    testGatewayPage,
    orderSuccessPage,
    adminOrdersPage,
  }) => {
    test.setTimeout(120_000);

    const customer = newRegisteredCustomer();

    await test.step('Register', async () => {
      await registrationPage.open();
      await registrationPage.register(
        customer.firstName, customer.lastName, customer.email, customer.password!);
      await expect(page).toHaveURL(/customer\/login/);
    });

    await test.step('Login', async () => {
      await loginPage.open();
      await loginPage.login(customer.email, customer.password!);
      await expect(page.getByPlaceholder('Search products here')).toBeVisible();
    });

    await test.step('Browse product and add to cart', async () => {
      await homePage.openProductByUrlKey(PRODUCT_URL_KEY);
      await productDetailsPage.addToCart();
    });

    let orderIncrementId: string;

    await test.step('Checkout with simulated payment', async () => {
      await cartPage.open();
      await cartPage.proceedToCheckout();

      const address = defaultUsAddress(customer.firstName, customer.lastName, customer.email);
      await checkoutPage.fillAddress(address);
      await checkoutPage.selectFreeShipping();
      await checkoutPage.selectPaymentMethod('QA Test Gateway (Simulated)');
      await checkoutPage.placeOrder();

      await testGatewayPage.approve();

      orderIncrementId = await orderSuccessPage.getOrderIncrementId();
      expect(orderIncrementId).toMatch(/^\d+$/);
    });

    await test.step('Admin ships the order', async () => {
      await adminOrdersPage.openOrder(Number(orderIncrementId));
      await adminOrdersPage.shipOrder('QA Test Carrier', `QA-TRACK-${orderIncrementId}`);

      expect(await adminOrdersPage.waitForOrderStatus('Completed')).toBe('Completed');
    });
  });
});
