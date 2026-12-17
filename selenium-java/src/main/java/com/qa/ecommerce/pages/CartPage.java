package com.qa.ecommerce.pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;

public class CartPage extends BasePage {

    private final By proceedToCheckoutLink = By.xpath("//a[contains(., 'Proceed To Checkout')]");
    private final By applyCouponTrigger = By.xpath("//button[contains(., 'Apply Coupon')]");
    private final By couponCodeInput = By.cssSelector("input[placeholder='Enter your code']");
    private final By applyCouponSubmit = By.xpath("//button[text()='Apply']");
    private final By couponSuccessMessage = By.xpath("//*[contains(text(), 'Coupon code applied successfully')]");
    private final By grandTotal = By.xpath("//p[text()='Grand Total']/following-sibling::p");

    public CartPage(WebDriver driver) {
        super(driver);
    }

    public CartPage open() {
        open(baseUrl() + "/checkout/cart");
        return this;
    }

    public CheckoutPage proceedToCheckout() {
        clickFirstVisible(proceedToCheckoutLink);
        return new CheckoutPage(driver);
    }

    public CartPage applyCoupon(String code) {
        clickFirstVisible(applyCouponTrigger);
        type(couponCodeInput, code);
        clickFirstVisible(applyCouponSubmit);
        waitForVisible(couponSuccessMessage);
        return this;
    }

    public String getGrandTotal() {
        return getText(grandTotal);
    }
}
