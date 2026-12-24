import { test, expect } from '../fixtures/pages';
import { newGuestCustomer } from '../test-data/customerFactory';
import { defaultUsAddress } from '../test-data/address';
import { getOrderGuestInfo, customerAccountExists, countOrdersByCustomerEmail } from '../../database-validation/db';

// Ample demo stock, $600 each -- see test-data/README.md.
const PRODUCT_URL_KEY = '101-inch-android-tablet-with-octa-core-processor-64gb-storage';

/**
 * Workflow F -- Guest Checkout.
 *
 * A shopper with no account completes a purchase start to finish -> the
 * resulting order is tagged as a guest order against the email they
 * typed in, with no customer_id and no customer account silently created
 * for them -> that same email still can't log in anywhere, because there
 * really is no account behind it.
 */
test.describe('Workflow F: Guest Checkout', { tag: '@smoke' }, () => {
  test('a guest can complete a purchase without an account being created', async ({
    page, homePage, productDetailsPage, cartPage, checkoutPage,
    testGatewayPage, orderSuccessPage, loginPage,
  }) => {
    test.setTimeout(90_000);

    const guest = newGuestCustomer();
    const address = defaultUsAddress(guest.firstName, guest.lastName, guest.email);

    await test.step('Browse and add to cart with no account, not logged in', async () => {
      await homePage.openProductByUrlKey(PRODUCT_URL_KEY);
      await productDetailsPage.addToCart();
      await cartPage.open();
      await cartPage.proceedToCheckout();
    });

    let orderId: number;

    await test.step('Complete checkout as a guest', async () => {
      await checkoutPage.fillAddress(address);
      await checkoutPage.selectFreeShipping();
      await checkoutPage.selectPaymentMethod('QA Test Gateway (Simulated)');
      await checkoutPage.placeOrder();
      await testGatewayPage.approve();

      orderId = Number(await orderSuccessPage.getOrderIncrementId());
    });

    await test.step('The order is tagged as a guest order against that email, with no account behind it', async () => {
      const { isGuest, customerId, customerEmail } = await getOrderGuestInfo(orderId);
      expect(isGuest).toBe(true);
      expect(customerId).toBeNull();
      expect(customerEmail).toBe(guest.email);

      expect(await customerAccountExists(guest.email)).toBe(false);
      expect(await countOrdersByCustomerEmail(guest.email)).toBeGreaterThanOrEqual(1);
    });

    await test.step('That email still cannot log in anywhere -- there is no account to log into', async () => {
      await loginPage.open();
      await loginPage.login(guest.email, 'Whatever@123');

      await page.waitForTimeout(2_000);
      expect(page.url()).toContain('/customer/login');
    });
  });
});
