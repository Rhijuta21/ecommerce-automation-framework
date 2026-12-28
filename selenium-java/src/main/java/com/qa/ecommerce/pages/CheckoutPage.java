package com.qa.ecommerce.pages;

import com.qa.ecommerce.testdata.Address;
import org.openqa.selenium.By;
import org.openqa.selenium.TimeoutException;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.support.ui.Select;

/**
 * Bagisto's one-page checkout: Address -> Shipping Method -> Payment Method,
 * all on a single URL with accordion sections that reveal as each prior step
 * is accepted. Field names ("billing.first_name" etc.) come straight from
 * packages/Webkul/Shop/src/Resources/views/checkout/onepage/address/form.blade.php.
 */
public class CheckoutPage extends BasePage {

    private final By firstName = By.name("billing.first_name");
    private final By lastName = By.name("billing.last_name");
    private final By email = By.name("billing.email");
    private final By street = By.cssSelector("input[placeholder='Street Address']");
    private final By country = By.name("billing.country");
    private final By state = By.name("billing.state");
    private final By city = By.name("billing.city");
    private final By postcode = By.name("billing.postcode");
    private final By phone = By.name("billing.phone");
    // Guest checkout's address form submits with "Proceed", advancing
    // straight to shipping. A logged-in customer's form submits with "Save"
    // (saving to their address book) which then shows a saved-address card
    // with its OWN "Proceed" button still to click -- two steps, not one.
    private final By addressFormSubmitButton = By.xpath("//button[contains(., 'Proceed') or contains(., 'Save')]");
    private final By confirmAddressProceedButton = By.xpath("//button[normalize-space()='Proceed']");

    private final By freeShippingLabel = By.xpath("//p[contains(., 'Free Shipping')]/parent::div");
    private final By flatRateShippingLabel = By.xpath("//p[contains(., 'Flat Rate')]/parent::div");

    private final By placeOrderButton = By.xpath("//button[contains(., 'Place Order')]");

    public CheckoutPage(WebDriver driver) {
        super(driver);
    }

    public CheckoutPage fillAddress(Address address) {
        // A registered customer who already has a saved address (e.g.
        // retrying checkout on the same cart after a declined payment) sees
        // that address pre-selected on a card instead of a blank form --
        // just the one "Proceed" button, no fields to fill at all.
        if (!isVisibleWithin(firstName, java.time.Duration.ofSeconds(8))) {
            clickFirstVisible(confirmAddressProceedButton);
            return this;
        }

        type(firstName, address.firstName());
        type(lastName, address.lastName());
        type(email, address.email());
        type(street, address.street());

        selectByVisibleTextOnceOptionsExist(country, address.country());
        selectByVisibleTextOnceOptionsExist(state, address.state());

        type(city, address.city());
        type(postcode, address.postcode());
        type(phone, address.phone());

        clickFirstVisible(addressFormSubmitButton);

        // Checking for a second Proceed button with a plain isVisible()
        // snapshot is a false-positive trap for guests: the button just
        // clicked is also named "Proceed" and the DOM briefly still shows
        // it, disabled, mid in-flight request, before the page moves on to
        // Shipping Method on its own -- that transient disabled button
        // matches the same locator and isVisible() doesn't care that it's
        // disabled. Only the saved-address card's second confirm button is
        // ever actually clickable here, so wait for ENABLED specifically
        // with its own bounded timeout, and don't treat "never became
        // enabled" (the guest case) as an error.
        try {
            new org.openqa.selenium.support.ui.WebDriverWait(driver, java.time.Duration.ofSeconds(8))
                    .until(org.openqa.selenium.support.ui.ExpectedConditions.elementToBeClickable(confirmAddressProceedButton))
                    .click();
        } catch (TimeoutException ignored) {
            // No confirm step -- this was the guest path.
        }

        return this;
    }

    /**
     * The select element itself renders (and becomes "visible") before its
     * options are populated -- country is static but state's options load
     * via an onchange call to the country field, so selectByVisibleText()
     * right after waitForFirstVisible() can race a <select> that's visible
     * but still empty or mid-repopulating.
     */
    private void selectByVisibleTextOnceOptionsExist(By selectLocator, String visibleText) {
        wait.until(d -> new Select(waitForFirstVisible(selectLocator)).getOptions().stream()
                .anyMatch(option -> option.getText().equals(visibleText)));

        new Select(waitForFirstVisible(selectLocator)).selectByVisibleText(visibleText);
    }

    public CheckoutPage selectFreeShipping() {
        selectShippingIfPresent(freeShippingLabel);
        return this;
    }

    public CheckoutPage selectFlatRateShipping() {
        selectShippingIfPresent(flatRateShippingLabel);
        return this;
    }

    /**
     * On a cart checked out before (e.g. retrying after a declined
     * payment), the shipping method chosen the first time can carry over,
     * taking the flow straight to the Payment Method step -- nothing to
     * (re)select.
     */
    private void selectShippingIfPresent(By shippingLabel) {
        if (isVisibleWithin(shippingLabel, java.time.Duration.ofSeconds(8))) {
            clickFirstVisible(shippingLabel);
        }
    }

    public CheckoutPage selectPaymentMethod(String methodTitle) {
        By methodLabel = By.xpath("//p[text()='" + methodTitle + "']/parent::div");

        if (isVisibleWithin(methodLabel, java.time.Duration.ofSeconds(8))) {
            clickFirstVisible(methodLabel);
        }

        return this;
    }

    public TestGatewayPage placeOrder() {
        clickFirstVisible(placeOrderButton);

        // A successful submit is an AJAX call followed by a JS redirect, not
        // an instant URL change, so this waits properly rather than
        // snap-checking the URL. Checked as an exact path, not a substring:
        // offline payment methods (Cash On Delivery, Money Transfer) land
        // straight on /checkout/onepage/success, which itself contains
        // "/checkout/onepage" as a prefix -- a substring check never
        // matches there and waits out its full timeout even on a
        // successful order. Online gateways (including the QA Test
        // Gateway) redirect to their own intermediate page first, which
        // this still correctly detects.
        try {
            wait.until(d -> !java.net.URI.create(d.getCurrentUrl()).getPath().equals("/checkout/onepage"));
        } catch (TimeoutException e) {
            clickFirstVisible(placeOrderButton);
            wait.until(d -> !java.net.URI.create(d.getCurrentUrl()).getPath().equals("/checkout/onepage"));
        }

        return new TestGatewayPage(driver);
    }
}
