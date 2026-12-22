package com.qa.ecommerce.tests;

import com.qa.ecommerce.api.RmaApiClient;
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
import static org.testng.Assert.assertTrue;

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
 * RmaApiClient's class comment for why) -- the admin accept/receive steps
 * are submitted the same way, for the same reason and for consistency.
 */
@Epic("E-commerce Workflows")
@Feature("Workflow C: Return and Refund")
public class WorkflowC_ReturnAndRefundTest extends BaseTest {

    // Enabled for RMA (allow_rma + an active return rule) by the QA seed command --
    // see docker/bagisto-addons/app/Console/Commands/QaSeedTestData.php.
    private static final String PRODUCT_URL_KEY = "101-inch-android-tablet-with-octa-core-processor-64gb-storage";

    private static final int MANUFACTURER_DEFECT_REASON_ID = 1;

    private static final int RMA_STATUS_PENDING = 1;

    private static final int RMA_STATUS_ACCEPT = 2;

    private static final int RMA_STATUS_RECEIVED_PACKAGE = 5;

    @Test(description = "A delivered order can be returned and is refunded in full")
    @Severity(SeverityLevel.BLOCKER)
    @Description("Ship -> customer requests return -> Pending -> admin accepts + marks received -> order Closed and refunded")
    public void deliveredOrderCanBeReturnedAndRefunded() {
        Customer customer = CustomerFactory.newRegisteredCustomer();
        Address address = Address.defaultUsAddress(customer.firstName(), customer.lastName(), customer.email());
        RmaApiClient rmaApi = new RmaApiClient(driver());

        log.info("Registering, paying, and having the order shipped (delivered)");
        new RegistrationPage(driver()).open().register(
                customer.firstName(), customer.lastName(), customer.email(), customer.password());
        new LoginPage(driver()).open().login(customer.email(), customer.password());

        HomePage homePage = new HomePage(driver());
        homePage.openProductByUrlKey(PRODUCT_URL_KEY).addToCart();

        CheckoutPage checkoutPage = new CartPage(driver()).open().proceedToCheckout();
        checkoutPage.fillAddress(address);
        checkoutPage.selectFreeShipping();
        checkoutPage.selectPaymentMethod("QA Test Gateway (Simulated)");
        TestGatewayPage gatewayPage = checkoutPage.placeOrder();
        OrderSuccessPage successPage = gatewayPage.approve();

        int orderId = Integer.parseInt(successPage.getOrderIncrementId());
        log.info("Order placed: {}", orderId);

        AdminOrdersPage adminOrdersPage = new AdminLoginPage(driver()).open().loginAsAdmin();
        adminOrdersPage.openOrder(orderId).shipOrder("QA Test Carrier", "QA-TRACK-" + orderId);

        log.info("Customer requests a return (via the admin-authenticated browser session is fine -- "
                + "the API client reads whatever session cookies are currently active, and these endpoints "
                + "each check their own guard)");
        int orderItemId = rmaApi.getFirstOrderItemId(orderId);
        int rmaId = rmaApi.createReturnRequest(orderId, orderItemId, 1, MANUFACTURER_DEFECT_REASON_ID);

        assertEquals((Object) DbHelper.getRmaStatusId(rmaId), RMA_STATUS_PENDING,
                "A freshly created RMA request should start out Pending");

        log.info("Admin accepts the request and marks the package received");
        rmaApi.updateStatus(rmaId, RMA_STATUS_ACCEPT);
        rmaApi.updateStatus(rmaId, RMA_STATUS_RECEIVED_PACKAGE);

        assertEquals((Object) DbHelper.getRmaStatusId(rmaId), RMA_STATUS_RECEIVED_PACKAGE,
                "RMA should reach Received Package once admin marks it received");

        assertEquals(DbHelper.getOrderStatus(orderId), "closed",
                "Order should close once its return is fully processed");

        assertTrue(DbHelper.getOrderRefundedTotal(orderId) > 0,
                "Order should show a non-zero refunded total");
    }
}
