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

    /**
     * Waits for the resulting redirect to actually land, same reason as
     * LoginPage.login(): click() only waits for the click itself, not the
     * POST -> redirect it triggers, and the very next thing every admin-side
     * test does is navigate straight to a specific order's URL -- a second
     * navigation racing the admin login's own still-in-flight redirect,
     * which is what was landing those tests on the plain admin dashboard
     * instead of the order page they'd asked for.
     */
    public AdminOrdersPage loginAsAdmin() {
        type(email, ConfigReader.get("admin.email"));
        type(password, ConfigReader.get("admin.password"));
        click(signInButton);
        waitForUrlToChangeFrom("/admin/login");
        return new AdminOrdersPage(driver);
    }
}
