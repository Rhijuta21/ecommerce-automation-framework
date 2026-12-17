package com.qa.ecommerce.pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.support.ui.ExpectedConditions;

/**
 * The simulated gateway's own page (docker/bagisto-addons -- never a real
 * payment provider). Approve places the order; Decline returns to the cart
 * with nothing created, letting Workflow B retry the same cart.
 */
public class TestGatewayPage extends BasePage {

    private final By approveButton = By.cssSelector("[data-testid='test-gateway-approve']");
    private final By declineButton = By.cssSelector("[data-testid='test-gateway-decline']");

    public TestGatewayPage(WebDriver driver) {
        super(driver);
    }

    public OrderSuccessPage approve() {
        click(approveButton);
        wait.until(ExpectedConditions.urlContains("checkout/onepage/success"));
        return new OrderSuccessPage(driver);
    }

    public CartPage decline() {
        click(declineButton);
        wait.until(ExpectedConditions.urlContains("checkout/cart"));
        return new CartPage(driver);
    }
}
