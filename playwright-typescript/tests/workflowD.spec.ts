import { test, expect } from '../fixtures/pages';
import { newRegisteredCustomer } from '../test-data/customerFactory';
import { defaultUsAddress } from '../test-data/address';
import { newCouponCode } from '../test-data/couponFactory';
import { getOrderDiscount, getCouponUsageCount } from '../../database-validation/db';

// Ample demo stock, $600 each -- see test-data/README.md. The coupon's own
// minimum-order condition (>= $700) is deliberately set just above one
// unit's price, so quantity itself drives the pass/fail case instead of
// needing a second, separately-priced product.
const PRODUCT_URL_KEY = '101-inch-android-tablet-with-octa-core-processor-64gb-storage';
const MIN_SUBTOTAL = 700;
const DISCOUNT_AMOUNT = 20;

/**
 * Workflow D -- Promotion and Coupon Management.
 *
 * Admin creates a coupon (fixed amount off the whole cart, a minimum order
 * condition, single use per customer) -> applying it below the minimum is
 * rejected -> above the minimum it applies and the discount is exactly
 * right -> completing the purchase records the coupon and discount on the
 * order -> reusing the same coupon as the same customer again is rejected.
 */
test.describe('Workflow D: Promotion and Coupon Management', { tag: '@smoke' }, () => {
  test('a coupon enforces its minimum order amount and single-use limit', async ({
    page,
    registrationPage,
    loginPage,
    homePage,
    productDetailsPage,
    cartPage,
    checkoutPage,
    testGatewayPage,
    orderSuccessPage,
    adminCartRulePage,
  }) => {
    test.setTimeout(90_000);

    const customer = newRegisteredCustomer();
    const address = defaultUsAddress(customer.firstName, customer.lastName, customer.email);
    const couponCode = newCouponCode();

    await test.step('Admin creates a fixed-amount coupon with a minimum order condition', async () => {
      await adminCartRulePage.createCoupon({
        name: `QA Workflow D Coupon ${couponCode}`,
        couponCode,
        actionType: 'cart_fixed',
        discountAmount: DISCOUNT_AMOUNT,
        minSubtotal: MIN_SUBTOTAL,
        usagePerCustomer: 1,
      });
    });

    await test.step('Register and login', async () => {
      await registrationPage.open();
      await registrationPage.register(
        customer.firstName, customer.lastName, customer.email, customer.password!);
      await loginPage.open();
      await loginPage.login(customer.email, customer.password!);
    });

    await test.step('Below the minimum order amount, the coupon is rejected', async () => {
      await homePage.openProductByUrlKey(PRODUCT_URL_KEY);
      await productDetailsPage.addToCart(); // 1 unit = $600, below the $700 minimum

      await cartPage.open();
      const totalBefore = await cartPage.applyCouponExpectingRejection(couponCode);
      expect(await cartPage.getGrandTotal()).toBe(totalBefore);

      await cartPage.removeAllItems(); // so the next step starts from an empty cart, not 1+2 units
    });

    let orderId: number;

    await test.step('Above the minimum, the coupon applies for exactly the configured discount', async () => {
      await homePage.openProductByUrlKey(PRODUCT_URL_KEY);
      await productDetailsPage.increaseQuantityTo(2);
      await productDetailsPage.addToCart(); // now 2 units = $1200 total in cart, above the $700 minimum

      await cartPage.open();
      await cartPage.applyCoupon(couponCode);

      const grandTotal = await cartPage.getGrandTotal();
      expect(grandTotal.replace(/[^0-9.]/g, '')).toBe((1200 - DISCOUNT_AMOUNT).toFixed(2));

      await cartPage.proceedToCheckout();
      await checkoutPage.fillAddress(address);
      await checkoutPage.selectFreeShipping();
      await checkoutPage.selectPaymentMethod('QA Test Gateway (Simulated)');
      await checkoutPage.placeOrder();
      await testGatewayPage.approve();

      orderId = Number(await orderSuccessPage.getOrderIncrementId());
    });

    await test.step('The order records the coupon and discount, and the coupon is marked used', async () => {
      const { couponCode: appliedCode, discountAmount } = await getOrderDiscount(orderId);
      expect(appliedCode).toBe(couponCode);
      expect(discountAmount).toBe(DISCOUNT_AMOUNT);

      expect(await getCouponUsageCount(couponCode)).toBeGreaterThanOrEqual(1);
    });

    await test.step('Reusing the same coupon as the same customer is rejected', async () => {
      await homePage.openProductByUrlKey(PRODUCT_URL_KEY);
      await productDetailsPage.increaseQuantityTo(2);
      await productDetailsPage.addToCart();

      await cartPage.open();
      const totalBefore = await cartPage.applyCouponExpectingRejection(couponCode);
      expect(await cartPage.getGrandTotal()).toBe(totalBefore);
    });
  });
});
