package com.qa.ecommerce.tests;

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

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertFalse;
import static org.testng.Assert.assertNull;
import static org.testng.Assert.assertTrue;

/**
 * Workflow F -- Guest Checkout.
 *
 * A shopper with no account completes a purchase start to finish -> the
 * resulting order is tagged as a guest order against the email they
 * typed in, with no customer_id and no customer account silently created
 * for them -> that same email still can't log in anywhere, because there
 * really is no account behind it.
 */
@Epic("E-commerce Workflows")
@Feature("Workflow F: Guest Checkout")
public class WorkflowF_GuestCheckoutTest extends BaseTest {

    private static final String PRODUCT_URL_KEY = "101-inch-android-tablet-with-octa-core-processor-64gb-storage";

    @Test(description = "A guest can complete a purchase without an account being created")
    @Severity(SeverityLevel.CRITICAL)
    @Description("Guest places an order -> tagged as guest, no customer_id, no account created -> that email still can't log in")
    public void guestCanCompletePurchaseWithoutAccountBeingCreated() {
        Customer guest = CustomerFactory.newGuestCustomer();
        Address address = Address.defaultUsAddress(guest.firstName(), guest.lastName(), guest.email());

        log.info("Browsing and adding to cart with no account, not logged in");
        HomePage homePage = new HomePage(driver());
        homePage.openProductByUrlKey(PRODUCT_URL_KEY);
        new ProductDetailsPage(driver()).addToCart();

        CheckoutPage checkoutPage = new CartPage(driver()).open().proceedToCheckout();

        log.info("Completing checkout as a guest");
        checkoutPage.fillAddress(address);
        checkoutPage.selectFreeShipping();
        checkoutPage.selectPaymentMethod("QA Test Gateway (Simulated)");
        TestGatewayPage gatewayPage = checkoutPage.placeOrder();
        OrderSuccessPage successPage = gatewayPage.approve();

        int orderId = Integer.parseInt(successPage.getOrderIncrementId());
        log.info("Guest order placed: {}", orderId);

        log.info("The order is tagged as a guest order against that email, with no account behind it");
        DbHelper.GuestOrderInfo guestOrderInfo = DbHelper.getOrderGuestInfo(orderId);
        assertTrue(guestOrderInfo.isGuest());
        assertNull(guestOrderInfo.customerId());
        assertEquals(guestOrderInfo.customerEmail(), guest.email());

        assertFalse(DbHelper.customerAccountExists(guest.email()));
        assertTrue(DbHelper.countOrdersByCustomerEmail(guest.email()) >= 1);

        log.info("That email still cannot log in anywhere -- there is no account to log into");
        new LoginPage(driver()).open().login(guest.email(), "Whatever@123");

        assertTrue(driver().getCurrentUrl().contains("/customer/login"),
                "Login attempt with a guest's email should fail and stay on the login page");
    }
}
