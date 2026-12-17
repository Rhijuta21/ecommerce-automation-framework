package com.qa.ecommerce.pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;

public class HomePage extends BasePage {

    private final By searchBox = By.cssSelector("input[placeholder='Search products here']");
    private final By accountLink = By.cssSelector("a[href*='customer/login'], a[href*='customer/account']");
    private final By cartIcon = By.cssSelector("button[aria-label='Shopping Cart']");

    public HomePage(WebDriver driver) {
        super(driver);
    }

    public HomePage open() {
        open(baseUrl() + "/");
        return this;
    }

    public SearchResultsPage searchFor(String keyword) {
        type(searchBox, keyword);
        driver.findElement(searchBox).submit();
        return new SearchResultsPage(driver);
    }

    public ProductDetailsPage openProductByUrlKey(String urlKey) {
        open(baseUrl() + "/" + urlKey);
        return new ProductDetailsPage(driver);
    }

    public CartPage openCart() {
        click(cartIcon);
        return new CartPage(driver);
    }

    public boolean isLoaded() {
        return isVisible(searchBox);
    }
}
