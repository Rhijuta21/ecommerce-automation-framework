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
@Epic("E-commerce Workflows")
@Feature("Workflow E: Inventory and Order Management")
public class WorkflowE_InventoryAndOrderManagementTest extends BaseTest {

    private static final String PRODUCT_URL_KEY = "101-inch-android-tablet-with-octa-core-processor-64gb-storage";

    private static final String SKU = "el-android-tablet";

    @Test(description = "Placing an order allocates stock, canceling releases it, shipping does not")
    @Severity(SeverityLevel.CRITICAL)
    @Description("COD order allocates stock and stays uninvoiced -> admin cancels, allocation releases -> a paid order's allocation survives shipment")
    public void placingOrderAllocatesStockCancelingReleasesItShippingDoesNot() {
        Customer customer = CustomerFactory.newRegisteredCustomer();
        Address address = Address.defaultUsAddress(customer.firstName(), customer.lastName(), customer.email());

        log.info("Registering and logging in as the customer");
        new RegistrationPage(driver()).open().register(
                customer.firstName(), customer.lastName(), customer.email(), customer.password());
        new LoginPage(driver()).open().login(customer.email(), customer.password());

        HomePage homePage = new HomePage(driver());
        CartPage cartPage = new CartPage(driver());

        int baselineStock = DbHelper.getProductStock(SKU);

        log.info("A 2-unit Cash On Delivery order allocates exactly 2 units and is not invoiced");
        homePage.openProductByUrlKey(PRODUCT_URL_KEY);
        new ProductDetailsPage(driver()).increaseQuantityTo(2).addToCart();
        CheckoutPage checkoutPage = cartPage.open().proceedToCheckout();
        checkoutPage.fillAddress(address);
        checkoutPage.selectFreeShipping();
        checkoutPage.selectPaymentMethod("Cash On Delivery");
        checkoutPage.placeOrder();

        int codOrderId = Integer.parseInt(new OrderSuccessPage(driver()).getOrderIncrementId());
        log.info("COD order placed: {}", codOrderId);

        assertEquals(DbHelper.getOrderStatus(codOrderId), "pending");
        assertEquals(DbHelper.getProductStock(SKU), baselineStock - 2);

        log.info("Admin cancels the order and the allocation is released");
        AdminOrdersPage adminOrdersPage = new AdminLoginPage(driver()).open().loginAsAdmin();
        adminOrdersPage.openOrder(codOrderId).cancelOrder();

        assertEquals(DbHelper.getOrderStatus(codOrderId), "canceled");
        assertEquals(DbHelper.getProductStock(SKU), baselineStock);

        log.info("Placing a second, 1-unit order (paid, auto-invoiced) allocates exactly 1 unit");
        homePage.openProductByUrlKey(PRODUCT_URL_KEY);
        new ProductDetailsPage(driver()).addToCart();
        checkoutPage = cartPage.open().proceedToCheckout();
        checkoutPage.fillAddress(address);
        checkoutPage.selectFreeShipping();
        checkoutPage.selectPaymentMethod("QA Test Gateway (Simulated)");
        TestGatewayPage gatewayPage = checkoutPage.placeOrder();
        OrderSuccessPage successPage = gatewayPage.approve();

        int shippedOrderId = Integer.parseInt(successPage.getOrderIncrementId());
        log.info("Second order placed: {}", shippedOrderId);

        assertEquals(DbHelper.getProductStock(SKU), baselineStock - 1);

        log.info("Shipping that order completes it without changing the allocation again");
        adminOrdersPage.openOrder(shippedOrderId).shipOrder("QA Test Carrier", "QA-TRACK-" + shippedOrderId);

        assertEquals(adminOrdersPage.getOrderStatus(), "Completed");
        assertEquals(DbHelper.getProductStock(SKU), baselineStock - 1);
    }
}
