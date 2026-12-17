package com.qa.ecommerce.pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;

public class CustomerOrdersPage extends BasePage {

    public CustomerOrdersPage(WebDriver driver) {
        super(driver);
    }

    public CustomerOrdersPage open() {
        open(baseUrl() + "/customer/account/orders");
        return this;
    }

    public boolean hasOrder(String orderIncrementId) {
        return isVisible(By.xpath("//*[contains(text(), '" + orderIncrementId + "')]"));
    }

    public CustomerOrdersPage openOrder(String orderIncrementId) {
        click(By.xpath("//a[contains(., '" + orderIncrementId + "')]"));
        return this;
    }

    public String getStatus() {
        return getText(By.xpath("//*[contains(text(), 'Order Status')]/following-sibling::*[1]"));
    }
}
