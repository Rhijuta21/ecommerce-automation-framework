package com.qa.ecommerce.pages;

import com.qa.ecommerce.config.ConfigReader;
import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.support.ui.Select;

import java.time.Duration;

public class AdminOrdersPage extends BasePage {

    private final By shipTrigger = By.xpath("//text()[normalize-space()='Ship']/parent::*");
    private final By sourceSelect = By.cssSelector("[id='shipment[source]']");
    private final By carrierName = By.xpath("//*[normalize-space(text())='Carrier Name']/parent::*//input");
    private final By trackingNumber = By.xpath("//*[normalize-space(text())='Tracking Number']/parent::*//input");
    private final By createShipmentButton = By.xpath("//button[contains(., 'Create Shipment')]");
    private final By cancelLink = By.xpath("//a[normalize-space()='Cancel']");
    private final By agreeButton = By.xpath("//button[normalize-space()='Agree']");
    private final By canceledStatusPill = By.xpath("//*[normalize-space(text())='Canceled']");
    // The status pill next to the "Order #N" heading -- Bagisto's default
    // order statuses are a known, fixed set, so matching any of their exact
    // labels is far more robust than guessing the DOM shape around them.
    private final By orderStatus = By.xpath(
            "//*[normalize-space(text())='Pending' or normalize-space(text())='Processing' "
                    + "or normalize-space(text())='Completed' or normalize-space(text())='Closed' "
                    + "or normalize-space(text())='Canceled']");

    public AdminOrdersPage(WebDriver driver) {
        super(driver);
    }

    public AdminOrdersPage openOrder(int orderId) {
        open(ConfigReader.adminUrl() + "/sales/orders/view/" + orderId);
        return this;
    }

    /**
     * Creates a shipment for the whole order with default quantities. In
     * Bagisto's default status model this is also what moves an order from
     * Processing to Completed -- there is no separate "Delivered" state, so
     * Completed is Workflow A's "confirm delivery" signal.
     */
    public AdminOrdersPage shipOrder(String carrier, String tracking) {
        // This is typically the first hit this run on /admin/sales/orders/view,
        // whose Blade view is noticeably heavier than storefront pages (order
        // items, invoice, and shipment forms all render in one request) -- the
        // global explicit-wait budget is too tight for that first compile.
        clickFirstVisible(shipTrigger, Duration.ofSeconds(60));
        new Select(waitForFirstVisible(sourceSelect)).selectByIndex(0);
        typeFirstVisible(carrierName, carrier);
        typeFirstVisible(trackingNumber, tracking);
        clickFirstVisible(createShipmentButton);
        return this;
    }

    public String getOrderStatus() {
        return waitForFirstVisible(orderStatus).getText();
    }

    /**
     * Only shown for an order with no invoice yet -- Bagisto's own
     * OrderItem::getQtyToCancelAttribute() is qty_ordered - qty_canceled -
     * qty_invoiced, so a fully invoiced order can never be canceled, by
     * design, regardless of who asks. Confirms the same "Are you sure?"
     * dialog the cart's Remove button uses.
     */
    public AdminOrdersPage cancelOrder() {
        clickFirstVisible(cancelLink);
        clickFirstVisible(agreeButton);
        waitForFirstVisible(canceledStatusPill);
        return this;
    }
}
