import { test, expect } from '../fixtures/pages';
import { newRegisteredCustomer } from '../test-data/customerFactory';
import { defaultUsAddress } from '../test-data/address';
import { getProductStock, countOrdersByCustomerEmail } from '../../database-validation/db';

// Ample demo stock -- the low-stock SKU is reserved for Workflow E, see test-data/README.md.
const PRODUCT_URL_KEY = '101-inch-android-tablet-with-octa-core-processor-64gb-storage';
const PRODUCT_SKU = 'el-android-tablet';

/**
 * Workflow B -- Failed Payment and Recovery.
 *
 * Login -> add product -> checkout -> initiate payment -> simulate a
 * declined payment -> verify no order was created and the cart survives ->
 * retry the SAME cart through checkout again -> approve this time -> verify
 * exactly one order/payment exists and inventory moved by exactly one unit
 * (not two, proving the declined attempt left no side effect behind).
 */
test.describe('Workflow B: Failed Payment and Recovery', { tag: '@smoke' }, () => {
  test('a declined payment leaves no order behind and the same cart can be retried to success', async ({
    page,
    registrationPage,
    loginPage,
    homePage,
    productDetailsPage,
    cartPage,
    checkoutPage,
    testGatewayPage,
    orderSuccessPage,
    customerOrdersPage,
  }) => {
    test.setTimeout(90_000);

    const customer = newRegisteredCustomer();
    const address = defaultUsAddress(customer.firstName, customer.lastName, customer.email);

    const stockBefore = await getProductStock(PRODUCT_SKU);

    await test.step('Register, login, add product to cart', async () => {
      await registrationPage.open();
      await registrationPage.register(
        customer.firstName, customer.lastName, customer.email, customer.password!);

      await loginPage.open();
      await loginPage.login(customer.email, customer.password!);

      await homePage.openProductByUrlKey(PRODUCT_URL_KEY);
      await productDetailsPage.addToCart();
    });

    await test.step('Checkout and decline the simulated payment', async () => {
      await cartPage.open();
      await cartPage.proceedToCheckout();

      await checkoutPage.fillAddress(address);
      await checkoutPage.selectFreeShipping();
      await checkoutPage.selectPaymentMethod('QA Test Gateway (Simulated)');
      await checkoutPage.placeOrder();

      await testGatewayPage.decline();

      await expect(page).toHaveURL(/checkout\/cart/);
    });

    await test.step('Verify no order was created and the cart still has the item', async () => {
      expect(await countOrdersByCustomerEmail(customer.email)).toBe(0);

      await customerOrdersPage.open();
      expect(await customerOrdersPage.getOrderCount()).toBe(0);

      await cartPage.open();
      await expect(page.getByText('10.1-Inch Android Tablet').first()).toBeVisible();
    });

    await test.step('Retry checkout on the same cart and approve this time', async () => {
      await cartPage.proceedToCheckout();

      await checkoutPage.fillAddress(address);
      await checkoutPage.selectFreeShipping();
      await checkoutPage.selectPaymentMethod('QA Test Gateway (Simulated)');
      await checkoutPage.placeOrder();

      await testGatewayPage.approve();

      const orderIncrementId = await orderSuccessPage.getOrderIncrementId();
      expect(orderIncrementId).toMatch(/^\d+$/);
    });

    await test.step('Verify exactly one order/payment exists and inventory moved once', async () => {
      expect(await countOrdersByCustomerEmail(customer.email)).toBe(1);

      await customerOrdersPage.open();
      expect(await customerOrdersPage.getOrderCount()).toBe(1);

      expect(stockBefore - (await getProductStock(PRODUCT_SKU))).toBe(1);
    });
  });
});
