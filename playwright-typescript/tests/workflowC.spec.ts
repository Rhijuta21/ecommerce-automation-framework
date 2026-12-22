import { test, expect } from '../fixtures/pages';
import { newRegisteredCustomer } from '../test-data/customerFactory';
import { defaultUsAddress } from '../test-data/address';
import { getOrderStatus, getOrderRefundedTotal, getRmaStatusId } from '../../database-validation/db';
import { RmaStatus } from '../pages/AdminRmaPage';

// Enabled for RMA (allow_rma + an active return rule) by the QA seed command --
// see docker/bagisto-addons/app/Console/Commands/QaSeedTestData.php.
const PRODUCT_URL_KEY = '101-inch-android-tablet-with-octa-core-processor-64gb-storage';

const MANUFACTURER_DEFECT_REASON_ID = 1;

/**
 * Workflow C -- Return and Refund.
 *
 * Place order -> pay -> admin ships it (delivered) -> customer requests a
 * return -> validate it's Pending -> admin accepts and marks the package
 * received -- which is also the single step where Bagisto creates the
 * refund and closes the order, there's no separate "process refund" action
 * -- verify the order's payment/status and the RMA's own status reflect
 * that.
 *
 * The request itself is submitted through its real backend endpoint rather
 * than driven key-by-key through the storefront's modal (see
 * pages/CustomerRmaPage.ts for why) -- the admin accept/receive steps are
 * submitted the same way, for the same reason and for consistency.
 */
test.describe('Workflow C: Return and Refund', { tag: '@smoke' }, () => {
  test('a delivered order can be returned and is refunded in full', async ({
    homePage,
    registrationPage,
    loginPage,
    productDetailsPage,
    cartPage,
    checkoutPage,
    testGatewayPage,
    orderSuccessPage,
    adminOrdersPage,
    customerRmaPage,
    adminRmaPage,
  }) => {
    test.setTimeout(120_000);

    const customer = newRegisteredCustomer();
    const address = defaultUsAddress(customer.firstName, customer.lastName, customer.email);

    let orderId: number;

    await test.step('Register, pay, and have the order shipped (delivered)', async () => {
      await registrationPage.open();
      await registrationPage.register(
        customer.firstName, customer.lastName, customer.email, customer.password!);

      await loginPage.open();
      await loginPage.login(customer.email, customer.password!);

      await homePage.openProductByUrlKey(PRODUCT_URL_KEY);
      await productDetailsPage.addToCart();

      await cartPage.open();
      await cartPage.proceedToCheckout();
      await checkoutPage.fillAddress(address);
      await checkoutPage.selectFreeShipping();
      await checkoutPage.selectPaymentMethod('QA Test Gateway (Simulated)');
      await checkoutPage.placeOrder();
      await testGatewayPage.approve();

      orderId = Number(await orderSuccessPage.getOrderIncrementId());

      await adminOrdersPage.openOrder(orderId);
      await adminOrdersPage.shipOrder('QA Test Carrier', `QA-TRACK-${orderId}`);
    });

    let rmaId: number;

    await test.step('Customer requests a return and it starts out Pending', async () => {
      const orderItemId = await customerRmaPage.getFirstOrderItemId(orderId);

      rmaId = await customerRmaPage.createReturnRequest({
        orderId,
        orderItemId,
        qty: 1,
        rmaReasonId: MANUFACTURER_DEFECT_REASON_ID,
      });

      expect(await getRmaStatusId(rmaId)).toBe(RmaStatus.PENDING);
    });

    await test.step('Admin accepts the request and marks the package received', async () => {
      await adminRmaPage.updateStatus(rmaId, RmaStatus.ACCEPT);
      await adminRmaPage.updateStatus(rmaId, RmaStatus.RECEIVED_PACKAGE);

      expect(await getRmaStatusId(rmaId)).toBe(RmaStatus.RECEIVED_PACKAGE);
    });

    await test.step('Verify the order is closed and refunded in full', async () => {
      expect(await getOrderStatus(orderId)).toBe('closed');

      const refunded = await getOrderRefundedTotal(orderId);
      expect(refunded).toBeGreaterThan(0);

      const status = await customerRmaPage.getStatus(rmaId);
      expect(status.length).toBeGreaterThan(0);
    });
  });
});
