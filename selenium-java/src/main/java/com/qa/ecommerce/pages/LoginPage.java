package com.qa.ecommerce.pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;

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

    public HomePage login(String emailVal, String passwordVal) {
        type(email, emailVal);
        type(password, passwordVal);
        click(submitButton);
        return new HomePage(driver);
    }

    public boolean isLoaded() {
        return isVisible(email);
    }
}
