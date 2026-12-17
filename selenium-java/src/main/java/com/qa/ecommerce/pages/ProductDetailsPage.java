package com.qa.ecommerce.pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;

public class ProductDetailsPage extends BasePage {

    private final By quantityInput = By.name("quantity");
    private final By increaseQuantityButton = By.cssSelector("button[aria-label='Increase Quantity']");
    private final By addToCartButton = By.xpath("//button[contains(., 'Add To Cart') and not(@disabled)]");
    private final By successToast = By.xpath("//*[contains(text(), 'Item Added Successfully')]");
    private final By productTitle = By.cssSelector("h1");

    public ProductDetailsPage(WebDriver driver) {
        super(driver);
    }

    public ProductDetailsPage increaseQuantityTo(int qty) {
        for (int i = 1; i < qty; i++) {
            click(increaseQuantityButton);
        }
        return this;
    }

    public ProductDetailsPage addToCart() {
        click(addToCartButton);
        waitForVisible(successToast);
        return this;
    }

    public boolean isAddToCartEnabled() {
        return driver.findElements(By.xpath("//button[contains(., 'Add To Cart') and not(@disabled)]")).size() > 0;
    }

    public String getTitle() {
        return getText(productTitle);
    }
}
