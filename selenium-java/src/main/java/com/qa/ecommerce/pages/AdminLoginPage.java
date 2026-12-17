package com.qa.ecommerce.pages;

import com.qa.ecommerce.config.ConfigReader;
import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;

public class AdminLoginPage extends BasePage {

    private final By email = By.name("email");
    private final By password = By.name("password");
    private final By signInButton = By.xpath("//button[contains(., 'Sign In')]");

    public AdminLoginPage(WebDriver driver) {
        super(driver);
    }

    public AdminLoginPage open() {
        open(ConfigReader.adminUrl() + "/login");
        return this;
    }

    public AdminOrdersPage loginAsAdmin() {
        type(email, ConfigReader.get("admin.email"));
        type(password, ConfigReader.get("admin.password"));
        click(signInButton);
        return new AdminOrdersPage(driver);
    }
}
