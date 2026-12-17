package com.qa.ecommerce.pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;

public class SearchResultsPage extends BasePage {

    private final By productLinks = By.cssSelector("a[href*='/']");

    public SearchResultsPage(WebDriver driver) {
        super(driver);
    }

    /**
     * Clicks the first product card whose visible text contains the given
     * keyword (case-insensitive) -- avoids depending on exact DOM structure
     * of the result grid, which changes between list/grid view.
     */
    public ProductDetailsPage openFirstResultContaining(String keyword) {
        By link = By.xpath(
                "//a[contains(translate(text(), 'ABCDEFGHIJKLMNOPQRSTUVWXYZ', 'abcdefghijklmnopqrstuvwxyz'), '"
                        + keyword.toLowerCase() + "')]");
        click(link);
        return new ProductDetailsPage(driver);
    }
}
