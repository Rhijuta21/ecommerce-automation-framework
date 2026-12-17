package com.qa.ecommerce.pages;

import org.openqa.selenium.WebDriver;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class CustomerOrdersPage extends BasePage {

    private static final Pattern RESULT_COUNT = Pattern.compile("(\\d+) Results?");

    public CustomerOrdersPage(WebDriver driver) {
        super(driver);
    }

    public CustomerOrdersPage open() {
        open(baseUrl() + "/customer/account/orders");
        return this;
    }

    /**
     * The order list loads via its own AJAX call behind a skeleton
     * placeholder -- reading page text before that resolves sees neither a
     * result count nor an empty-state message, so wait for whichever text
     * actually settles first. "N Results" is the page's own result count;
     * absent entirely (empty-state message only) means zero orders.
     *
     * Reads document.body.innerText (rendered text) rather than
     * getPageSource()/WebElement#getText() -- Bagisto's Vue components ship
     * their template markup inline in the page as literal
     * <script type="text/x-template"> text, which getPageSource() includes
     * verbatim, so a plain substring/regex check against it can match the
     * *template source* (which always contains the word "Results") instead
     * of the actually-rendered count.
     */
    public int getOrderCount() {
        wait.until(d -> bodyInnerText(d).matches("(?s).*(\\d+ Results?|No Orders Found|no orders found).*"));

        Matcher matcher = RESULT_COUNT.matcher(bodyInnerText(driver));
        return matcher.find() ? Integer.parseInt(matcher.group(1)) : 0;
    }

    private static String bodyInnerText(WebDriver driver) {
        return (String) ((org.openqa.selenium.JavascriptExecutor) driver)
                .executeScript("return document.body.innerText;");
    }
}
