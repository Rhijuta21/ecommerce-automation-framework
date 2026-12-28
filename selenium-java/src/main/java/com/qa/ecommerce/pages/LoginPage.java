package com.qa.ecommerce.pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;

import java.time.Duration;

public class LoginPage extends BasePage {

    private final By email = By.name("email");
    private final By password = By.name("password");
    private final By submitButton = By.cssSelector("button[type='submit']");

    public LoginPage(WebDriver driver) {
        super(driver);
    }

    public LoginPage open() {
        open(baseUrl() + "/customer/login");
        return this;
    }

    /**
     * Waits for the submit to resolve one way or the other before
     * returning -- a rejected login (wrong credentials) legitimately
     * re-renders the same /customer/login URL, so this can't assume success
     * and throw when it doesn't happen; the caller's own assertion is what
     * decides whether staying put was actually expected.
     */
    public HomePage login(String emailVal, String passwordVal) {
        type(email, emailVal);
        type(password, passwordVal);
        click(submitButton);
        waitForUrlToChangeFromOrGiveUp("/customer/login", Duration.ofSeconds(10));
        return new HomePage(driver);
    }

    public boolean isLoaded() {
        return isVisible(email);
    }
}
