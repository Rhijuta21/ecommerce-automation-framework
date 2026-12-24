package com.qa.ecommerce.pages;

import org.openqa.selenium.By;
import org.openqa.selenium.Keys;
import org.openqa.selenium.WebDriver;

public class CartPage extends BasePage {

    private final By proceedToCheckoutLink = By.xpath("//a[contains(., 'Proceed To Checkout')]");
    private final By applyCouponTrigger = By.xpath("//button[contains(., 'Apply Coupon')]");
    private final By couponCodeInput = By.cssSelector("input[placeholder='Enter your code']");
    private final By applyCouponSubmit = By.xpath("//button[text()='Apply']");
    private final By couponSuccessMessage = By.xpath("//*[contains(text(), 'Coupon code applied successfully')]");
    // Vue's compiled template preserves the surrounding whitespace/newlines
    // inside this <p> as literal text-node content, so an exact text()
    // match never matches the live rendered node -- normalize-space() does.
    private final By grandTotal = By.xpath("//p[normalize-space(text())='Grand Total']/following-sibling::p");
    private final By removeButton = By.xpath("//button[normalize-space()='Remove'] | //*[@role='button'][normalize-space()='Remove']");
    private final By agreeButton = By.xpath("//button[normalize-space()='Agree']");
    // This is an icon-only button -- its accessible name comes from
    // title/aria-label, not inner text, so a text-based locator never
    // matches it at all.
    private final By removeCouponButton = By.xpath("//button[@aria-label='Remove Coupon' or @title='Remove Coupon']");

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
        // The success toast fires on the AJAX response before the totals
        // block re-renders; wait for the "Remove Coupon" button (part of
        // that same re-render) so the Grand Total is guaranteed to reflect
        // the discount by the time a caller reads it.
        waitForFirstVisible(removeCouponButton);
        return this;
    }

    /**
     * Submits a coupon expected to be rejected (condition not met, already
     * used, etc). Checks the Grand Total is unchanged rather than matching a
     * specific error string -- Bagisto's rejection wording varies by reason
     * and this is what the user actually experiences either way: the
     * discount did not apply.
     */
    public String applyCouponExpectingRejection(String code) {
        String totalBefore = getGrandTotal();

        clickFirstVisible(applyCouponTrigger);
        type(couponCodeInput, code);
        clickFirstVisible(applyCouponSubmit);

        try {
            Thread.sleep(1_500);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        // A real sendKeys(ESCAPE) to whatever currently has focus is not
        // reliable here (the modal's own close handler listens at the
        // document level and focus can land elsewhere) -- dispatch the key
        // event directly on document so it's always seen, the same as a
        // real Escape keypress would be. Retried, with the modal's own
        // input as the closed-or-not signal, rather than a single fixed
        // sleep -- a single dispatch isn't always enough to clear it.
        for (int attempt = 1; attempt <= 5; attempt++) {
            if (driver.findElements(couponCodeInput).stream().noneMatch(org.openqa.selenium.WebElement::isDisplayed)) {
                break;
            }

            ((org.openqa.selenium.JavascriptExecutor) driver).executeScript(
                    "document.dispatchEvent(new KeyboardEvent('keydown', "
                            + "{key: 'Escape', code: 'Escape', keyCode: 27, which: 27, bubbles: true}));");
            try {
                Thread.sleep(800);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }

        return totalBefore;
    }

    /** Empties the cart by clicking every line item's own "Remove" button (each behind an Are-you-sure confirmation). */
    public void removeAllItems() {
        while (!driver.findElements(removeButton).isEmpty()) {
            clickFirstVisibleRetryingStale(removeButton);
            clickFirstVisibleRetryingStale(agreeButton);
            try {
                Thread.sleep(500);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    /**
     * Each Remove/Agree click triggers a Vue re-render of the line items
     * list, which can swap out the exact element {@link #clickFirstVisible}
     * just located a moment before it actually clicks -- retries the lookup
     * (not just the click) since the located element itself is gone, not
     * just unclickable.
     */
    private void clickFirstVisibleRetryingStale(By locator) {
        for (int attempt = 1; attempt <= 3; attempt++) {
            try {
                clickFirstVisible(locator);
                return;
            } catch (org.openqa.selenium.StaleElementReferenceException e) {
                if (attempt == 3) {
                    throw e;
                }
            }
        }
    }

    public String getGrandTotal() {
        return getTextFirstVisible(grandTotal);
    }
}
