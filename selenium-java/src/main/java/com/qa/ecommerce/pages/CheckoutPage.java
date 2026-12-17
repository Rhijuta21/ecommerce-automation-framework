package com.qa.ecommerce.pages;

import com.qa.ecommerce.testdata.Address;
import org.openqa.selenium.By;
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
        type(firstName, address.firstName());
        type(lastName, address.lastName());
        type(email, address.email());
        type(street, address.street());

        new Select(waitForFirstVisible(country)).selectByVisibleText(address.country());
        new Select(waitForFirstVisible(state)).selectByVisibleText(address.state());

        type(city, address.city());
        type(postcode, address.postcode());
        type(phone, address.phone());

        clickFirstVisible(addressFormSubmitButton);

        if (isVisible(confirmAddressProceedButton)) {
            clickFirstVisible(confirmAddressProceedButton);
        }

        return this;
    }

    public CheckoutPage selectFreeShipping() {
        clickFirstVisible(freeShippingLabel);
        return this;
    }

    public CheckoutPage selectFlatRateShipping() {
        clickFirstVisible(flatRateShippingLabel);
        return this;
    }

    public CheckoutPage selectPaymentMethod(String methodTitle) {
        By methodLabel = By.xpath("//p[text()='" + methodTitle + "']/parent::div");
        clickFirstVisible(methodLabel);
        return this;
    }

    public TestGatewayPage placeOrder() {
        clickFirstVisible(placeOrderButton);
        return new TestGatewayPage(driver);
    }
}
