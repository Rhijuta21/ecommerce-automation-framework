package com.qa.ecommerce.tests;

import com.qa.ecommerce.api.CartRuleApiClient;
import com.qa.ecommerce.base.BaseTest;
import com.qa.ecommerce.db.DbHelper;
import com.qa.ecommerce.pages.*;
import com.qa.ecommerce.testdata.Address;
import com.qa.ecommerce.testdata.Customer;
import com.qa.ecommerce.testdata.CustomerFactory;
import io.qameta.allure.Description;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Severity;
import io.qameta.allure.SeverityLevel;
import org.testng.annotations.Test;

import java.util.UUID;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertTrue;

/**
 * Workflow D -- Promotion and Coupon Management.
 *
 * Admin creates a coupon (fixed amount off the whole cart, a minimum order
 * condition, single use per customer) -> applying it below the minimum is
 * rejected -> above the minimum it applies and the discount is exactly
 * right -> completing the purchase records the coupon and discount on the
 * order -> reusing the same coupon as the same customer again is rejected.
 *
 * The coupon itself is created through its real backend endpoint rather
 * than driven key-by-key through the admin's dynamic condition-row builder
 * (see CartRuleApiClient's class comment for why).
 */
@Epic("E-commerce Workflows")
@Feature("Workflow D: Promotion and Coupon Management")
public class WorkflowD_PromotionAndCouponManagementTest extends BaseTest {

    // Ample demo stock, $600 each -- see test-data/README.md. The coupon's
    // own minimum-order condition (>= $700) is deliberately set just above
    // one unit's price, so quantity itself drives the pass/fail case instead
    // of needing a second, separately-priced product.
    private static final String PRODUCT_URL_KEY = "101-inch-android-tablet-with-octa-core-processor-64gb-storage";

    private static final double MIN_SUBTOTAL = 700;

    private static final double DISCOUNT_AMOUNT = 20;

    @Test(description = "A coupon enforces its minimum order amount and single-use limit")
    @Severity(SeverityLevel.CRITICAL)
    @Description("Below minimum rejected -> above minimum applies the exact discount -> order records it -> reuse rejected")
    public void couponEnforcesMinimumAmountAndSingleUseLimit() {
        String couponCode = "QAWFD" + UUID.randomUUID().toString().replace("-", "").substring(0, 10).toUpperCase();
        Customer customer = CustomerFactory.newRegisteredCustomer();
        Address address = Address.defaultUsAddress(customer.firstName(), customer.lastName(), customer.email());

        log.info("Admin creates a fixed-amount coupon with a minimum order condition: {}", couponCode);
        new AdminLoginPage(driver()).open().loginAsAdmin();
        new CartRuleApiClient(driver()).createCoupon(
                "QA Workflow D Coupon " + couponCode, couponCode, "cart_fixed", DISCOUNT_AMOUNT, MIN_SUBTOTAL, 1);

        log.info("Registering and logging in as the customer");
        new RegistrationPage(driver()).open().register(
                customer.firstName(), customer.lastName(), customer.email(), customer.password());
        new LoginPage(driver()).open().login(customer.email(), customer.password());

        HomePage homePage = new HomePage(driver());
        CartPage cartPage = new CartPage(driver());

        log.info("Below the minimum order amount, the coupon is rejected");
        homePage.openProductByUrlKey(PRODUCT_URL_KEY).addToCart(); // 1 unit = $600, below the $700 minimum
        cartPage.open();
        String totalBefore = cartPage.applyCouponExpectingRejection(couponCode);
        assertEquals(cartPage.getGrandTotal(), totalBefore, "Grand Total should be unchanged when the coupon is rejected");
        cartPage.removeAllItems(); // so the next step starts from an empty cart, not 1+2 units

        log.info("Above the minimum, the coupon applies for exactly the configured discount");
        homePage.openProductByUrlKey(PRODUCT_URL_KEY);
        new ProductDetailsPage(driver()).increaseQuantityTo(2).addToCart(); // now 2 units = $1200 total
        cartPage.open();
        cartPage.applyCoupon(couponCode);

        String grandTotal = cartPage.getGrandTotal().replaceAll("[^0-9.]", "");
        assertEquals(grandTotal, String.format("%.2f", 1200 - DISCOUNT_AMOUNT));

        CheckoutPage checkoutPage = cartPage.proceedToCheckout();
        checkoutPage.fillAddress(address);
        checkoutPage.selectFreeShipping();
        checkoutPage.selectPaymentMethod("QA Test Gateway (Simulated)");
        TestGatewayPage gatewayPage = checkoutPage.placeOrder();
        OrderSuccessPage successPage = gatewayPage.approve();

        int orderId = Integer.parseInt(successPage.getOrderIncrementId());
        log.info("Order placed: {}", orderId);

        log.info("The order records the coupon and discount, and the coupon is marked used");
        DbHelper.OrderDiscount orderDiscount = DbHelper.getOrderDiscount(orderId);
        assertEquals(orderDiscount.couponCode(), couponCode);
        assertEquals(orderDiscount.discountAmount(), DISCOUNT_AMOUNT);
        assertTrue(DbHelper.getCouponUsageCount(couponCode) >= 1);

        log.info("Reusing the same coupon as the same customer is rejected");
        homePage.openProductByUrlKey(PRODUCT_URL_KEY);
        new ProductDetailsPage(driver()).increaseQuantityTo(2).addToCart();
        cartPage.open();
        String totalBeforeReuse = cartPage.applyCouponExpectingRejection(couponCode);
        assertEquals(cartPage.getGrandTotal(), totalBeforeReuse, "Grand Total should be unchanged when reusing an already-used coupon");
    }
}
