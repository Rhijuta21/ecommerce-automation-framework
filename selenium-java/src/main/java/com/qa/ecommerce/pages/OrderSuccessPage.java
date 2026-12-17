package com.qa.ecommerce.pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class OrderSuccessPage extends BasePage {

    private final By orderIdText = By.xpath("//p[contains(text(), 'Your order id is')]");

    public OrderSuccessPage(WebDriver driver) {
        super(driver);
    }

    public String getOrderIncrementId() {
        String text = getText(orderIdText);
        Matcher matcher = Pattern.compile("#(\\S+)").matcher(text);

        if (matcher.find()) {
            return matcher.group(1);
        }

        throw new IllegalStateException("Could not parse order id from: " + text);
    }
}
