package com.qa.ecommerce.pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;

public class RegistrationPage extends BasePage {

    private final By firstName = By.name("first_name");
    private final By lastName = By.name("last_name");
    private final By email = By.name("email");
    private final By password = By.name("password");
    private final By passwordConfirmation = By.name("password_confirmation");
    private final By submitButton = By.cssSelector("button[type='submit']");

    public RegistrationPage(WebDriver driver) {
        super(driver);
    }

    public RegistrationPage open() {
        open(baseUrl() + "/customer/register");
        return this;
    }

    public RegistrationPage register(String firstNameVal, String lastNameVal, String emailVal, String passwordVal) {
        type(firstName, firstNameVal);
        type(lastName, lastNameVal);
        type(email, emailVal);
        type(password, passwordVal);
        type(passwordConfirmation, passwordVal);
        click(submitButton);
        waitForUrlToChangeFrom("/customer/register");
        return this;
    }

    public boolean isLoaded() {
        return isVisible(firstName);
    }
}
