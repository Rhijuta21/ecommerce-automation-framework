import { test, expect } from '../fixtures/pages';
import { newRegisteredCustomer } from '../test-data/customerFactory';
import { defaultUsAddress } from '../test-data/address';
import { getProductStock, getOrderStatus } from '../../database-validation/db';

// Ample demo stock, $600 each -- see test-data/README.md.
const PRODUCT_URL_KEY = '101-inch-android-tablet-with-octa-core-processor-64gb-storage';
const SKU = 'el-android-tablet';

/**
 * Workflow E -- Inventory and Order Management.
 *
 * Placing an order allocates stock (available-to-sell drops) without
 * touching the physical on-hand total -> admin cancelling that order
 * releases the allocation back (available-to-sell is restored) -> a
 * second order's allocation survives shipment unchanged (shipping doesn't
 * double-count against inventory, it only progresses order status).
 *
 * The first order pays by Cash On Delivery rather than the QA Test
 * Gateway on purpose: the gateway auto-invoices on approval (it simulates
 * an online payment captured immediately), and Bagisto's own cancel rule
 * (OrderItem::getQtyToCancelAttribute = qty_ordered - qty_canceled -
 * qty_invoiced) makes a fully invoiced order never cancelable, by design
 * -- it isn't a bug to work around, it's why the admin UI itself hides
 * the Cancel action once an order has an invoice. Cash On Delivery leaves
 * the order uninvoiced (Pending) so cancellation is a real, reachable
 * admin action here, the same one a genuine un-invoiced order would use.
 */
test.describe('Workflow E: Inventory and Order Management', { tag: '@smoke' }, () => {
  test('placing an order allocates stock, canceling releases it, shipping does not', async ({
    page, registrationPage, loginPage, homePage, productDetailsPage, cartPage,
    checkoutPage, testGatewayPage, orderSuccessPage, adminOrdersPage,
  }) => {
    test.setTimeout(180_000);

    const customer = newRegisteredCustomer();
    const address = defaultUsAddress(customer.firstName, customer.lastName, customer.email);

    await test.step('Register and login', async () => {
      await registrationPage.open();
      await registrationPage.register(
        customer.firstName, customer.lastName, customer.email, customer.password!);
      await loginPage.open();
      await loginPage.login(customer.email, customer.password!);
    });

    const baselineStock = await getProductStock(SKU);
    let codOrderId: number;

    await test.step('A 2-unit Cash On Delivery order allocates exactly 2 units and is not invoiced', async () => {
      await homePage.openProductByUrlKey(PRODUCT_URL_KEY);
      await productDetailsPage.increaseQuantityTo(2);
      await productDetailsPage.addToCart();
      await cartPage.open();
      await cartPage.proceedToCheckout();
      await checkoutPage.fillAddress(address);
      await checkoutPage.selectFreeShipping();
      await checkoutPage.selectPaymentMethod('Cash On Delivery');
      await checkoutPage.placeOrder();

      codOrderId = Number(await orderSuccessPage.getOrderIncrementId());
      expect(await getOrderStatus(codOrderId)).toBe('pending');
      expect(await getProductStock(SKU)).toBe(baselineStock - 2);
    });

    await test.step('Admin cancels the order and the allocation is released', async () => {
      await adminOrdersPage.openOrder(codOrderId);
      await adminOrdersPage.cancelOrder();

      expect(await getOrderStatus(codOrderId)).toBe('canceled');
      expect(await getProductStock(SKU)).toBe(baselineStock);
    });

    let shippedOrderId: number;

    await test.step('Placing a second, 1-unit order (paid, auto-invoiced) allocates exactly 1 unit', async () => {
      await homePage.openProductByUrlKey(PRODUCT_URL_KEY);
      await productDetailsPage.addToCart();
      await cartPage.open();
      await cartPage.proceedToCheckout();
      await checkoutPage.fillAddress(address);
      await checkoutPage.selectFreeShipping();
      await checkoutPage.selectPaymentMethod('QA Test Gateway (Simulated)');
      await checkoutPage.placeOrder();
      await testGatewayPage.approve();

      shippedOrderId = Number(await orderSuccessPage.getOrderIncrementId());
      expect(await getProductStock(SKU)).toBe(baselineStock - 1);
    });

    await test.step('Shipping that order completes it without changing the allocation again', async () => {
      await adminOrdersPage.openOrder(shippedOrderId);
      await adminOrdersPage.shipOrder('QA Test Carrier', `QA-TRACK-${shippedOrderId}`);

      expect(await adminOrdersPage.waitForOrderStatus('Completed')).toBe('Completed');
      expect(await getProductStock(SKU)).toBe(baselineStock - 1);
    });
  });
});
