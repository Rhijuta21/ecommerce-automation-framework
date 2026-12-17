package com.qa.ecommerce.tests;

import com.qa.ecommerce.base.BaseTest;
import com.qa.ecommerce.db.DbHelper;
import com.qa.ecommerce.pages.*;
import com.qa.ecommerce.testdata.Address;
import com.qa.ecommerce.testdata.Customer;
import com.qa.ecommerce.testdata.CustomerFactory;
import org.openqa.selenium.By;
import io.qameta.allure.Description;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Severity;
import io.qameta.allure.SeverityLevel;
import org.testng.annotations.Test;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertTrue;

/**
 * Workflow B -- Failed Payment and Recovery.
 *
 * Login -> add product -> checkout -> initiate payment -> simulate a
 * declined payment -> verify no order was created and the cart survives ->
 * retry the SAME cart through checkout again -> approve this time -> verify
 * exactly one order/payment exists and inventory moved by exactly one unit
 * (not two, proving the declined attempt left no side effect behind).
 */
@Epic("E-commerce Workflows")
@Feature("Workflow B: Failed Payment and Recovery")
public class WorkflowB_FailedPaymentAndRecoveryTest extends BaseTest {

    // Ample demo stock -- the low-stock SKU is reserved for Workflow E, see test-data/README.md.
    private static final String PRODUCT_URL_KEY = "101-inch-android-tablet-with-octa-core-processor-64gb-storage";
    private static final String PRODUCT_SKU = "el-android-tablet";

    @Test(description = "A declined payment leaves no order behind and the same cart can be retried to success")
    @Severity(SeverityLevel.BLOCKER)
    @Description("Decline -> verify no order/cart intact -> retry same cart -> approve -> verify single order and inventory moved once")
    public void declinedPaymentLeavesNoOrderAndCanBeRetried() {
        Customer customer = CustomerFactory.newRegisteredCustomer();
        Address address = Address.defaultUsAddress(customer.firstName(), customer.lastName(), customer.email());

        int stockBefore = DbHelper.getProductStock(PRODUCT_SKU);

        log.info("Registering and logging in as {}", customer.email());
        new RegistrationPage(driver()).open().register(
                customer.firstName(), customer.lastName(), customer.email(), customer.password());
        new LoginPage(driver()).open().login(customer.email(), customer.password());

        HomePage homePage = new HomePage(driver());
        homePage.openProductByUrlKey(PRODUCT_URL_KEY).addToCart();

        log.info("Checking out and declining the simulated payment");
        CartPage cartPage = new CartPage(driver());
        CheckoutPage checkoutPage = cartPage.open().proceedToCheckout();
        checkoutPage.fillAddress(address);
        checkoutPage.selectFreeShipping();
        checkoutPage.selectPaymentMethod("QA Test Gateway (Simulated)");
        TestGatewayPage gatewayPage = checkoutPage.placeOrder();
        gatewayPage.decline();

        assertTrue(driver().getCurrentUrl().contains("checkout/cart"), "Decline should return to the cart");

        log.info("Verifying no order was created and the cart still has the item");
        assertEquals(DbHelper.countOrdersByCustomerEmail(customer.email()), 0,
                "No order should exist in the DB after a declined payment");

        CustomerOrdersPage ordersPage = new CustomerOrdersPage(driver()).open();
        assertEquals(ordersPage.getOrderCount(), 0, "Customer's order history should be empty");

        cartPage.open();
        assertTrue(cartPage.isVisible(By.xpath("//*[contains(text(), '10.1-Inch Android Tablet')]")),
                "Declined cart should still contain the product");

        log.info("Retrying checkout on the same cart and approving this time");
        checkoutPage = cartPage.proceedToCheckout();
        checkoutPage.fillAddress(address);
        checkoutPage.selectFreeShipping();
        checkoutPage.selectPaymentMethod("QA Test Gateway (Simulated)");
        gatewayPage = checkoutPage.placeOrder();
        OrderSuccessPage successPage = gatewayPage.approve();

        String orderIncrementId = successPage.getOrderIncrementId();
        log.info("Order placed on retry: {}", orderIncrementId);
        assertTrue(orderIncrementId.matches("\\d+"), "Order id should be numeric: " + orderIncrementId);

        log.info("Verifying exactly one order/payment exists and inventory moved once");
        assertEquals(DbHelper.countOrdersByCustomerEmail(customer.email()), 1,
                "Exactly one order should exist after the successful retry");

        ordersPage.open();
        assertEquals(ordersPage.getOrderCount(), 1, "Customer's order history should show exactly one order");

        int stockAfter = DbHelper.getProductStock(PRODUCT_SKU);
        assertEquals(stockBefore - stockAfter, 1,
                "Inventory should move by exactly one unit, not two, for the single successful order");
    }
}
