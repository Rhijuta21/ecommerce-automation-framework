package com.qa.ecommerce.tests;

import com.qa.ecommerce.base.BaseTest;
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
import static org.testng.Assert.assertTrue;

/**
 * Workflow A -- Customer Registration to Order Delivery.
 *
 * Register -> login -> browse/search -> product details -> add to cart ->
 * checkout (address, free shipping, QA Test Gateway) -> approve payment ->
 * verify order placed -> admin ships the order -> verify final status is
 * Completed (Bagisto has no separate "Delivered" state; Completed is the
 * terminal, fully-fulfilled state once a shipment covers the whole order).
 */
@Epic("E-commerce Workflows")
@Feature("Workflow A: Registration to Delivery")
public class WorkflowA_RegistrationToDeliveryTest extends BaseTest {

    // Ample demo stock -- the low-stock SKU is reserved for Workflow E, see test-data/README.md.
    private static final String PRODUCT_URL_KEY = "101-inch-android-tablet-with-octa-core-processor-64gb-storage";

    @Test(description = "A registered customer can complete an order end-to-end through delivery")
    @Severity(SeverityLevel.BLOCKER)
    @Description("Registration -> browse -> cart -> checkout -> simulated payment -> order -> admin ships -> order Completed")
    public void customerCanRegisterAndCompleteOrderThroughDelivery() {
        Customer customer = CustomerFactory.newRegisteredCustomer();

        log.info("Registering customer {}", customer.email());
        new RegistrationPage(driver()).open().register(
                customer.firstName(), customer.lastName(), customer.email(), customer.password());

        LoginPage loginPage = new LoginPage(driver());
        assertTrue(loginPage.isLoaded(), "Registration should redirect to login");

        log.info("Logging in as {}", customer.email());
        HomePage homePage = loginPage.login(customer.email(), customer.password());
        assertTrue(homePage.isLoaded(), "Customer should land on the storefront after login");

        log.info("Opening product and adding to cart");
        ProductDetailsPage productPage = homePage.openProductByUrlKey(PRODUCT_URL_KEY);
        productPage.addToCart();

        CheckoutPage checkoutPage = new CartPage(driver()).open().proceedToCheckout();

        Address address = Address.defaultUsAddress(customer.firstName(), customer.lastName(), customer.email());
        checkoutPage.fillAddress(address);
        checkoutPage.selectFreeShipping();
        checkoutPage.selectPaymentMethod("QA Test Gateway (Simulated)");

        TestGatewayPage gatewayPage = checkoutPage.placeOrder();
        OrderSuccessPage successPage = gatewayPage.approve();

        String orderIncrementId = successPage.getOrderIncrementId();
        log.info("Order placed: {}", orderIncrementId);
        assertTrue(orderIncrementId.matches("\\d+"), "Order id should be numeric: " + orderIncrementId);

        log.info("Admin shipping order {}", orderIncrementId);
        AdminOrdersPage adminOrdersPage = new AdminLoginPage(driver()).open().loginAsAdmin();
        adminOrdersPage.openOrder(Integer.parseInt(orderIncrementId))
                .shipOrder("QA Test Carrier", "QA-TRACK-" + orderIncrementId);

        assertEquals(adminOrdersPage.getOrderStatus(), "Completed",
                "Order should reach Completed once fully shipped");
    }
}
