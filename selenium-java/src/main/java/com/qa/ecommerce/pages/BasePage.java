package com.qa.ecommerce.pages;

import com.qa.ecommerce.config.ConfigReader;
import org.openqa.selenium.By;
import org.openqa.selenium.ElementClickInterceptedException;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.StaleElementReferenceException;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.time.Duration;
import java.util.List;
import java.util.NoSuchElementException;

/**
 * Every page object extends this for a shared driver reference and explicit
 * waits. Intentionally thin -- page objects own their locators and actions,
 * this only owns the waiting/finding mechanics they all need.
 */
public abstract class BasePage {

    protected final WebDriver driver;
    protected final WebDriverWait wait;

    protected BasePage(WebDriver driver) {
        this.driver = driver;
        this.wait = new WebDriverWait(driver,
                Duration.ofSeconds(ConfigReader.getInt("explicit.wait.seconds")));
    }

    protected WebElement waitForVisible(By locator) {
        return wait.until(ExpectedConditions.visibilityOfElementLocated(locator));
    }

    protected WebElement waitForClickable(By locator) {
        return wait.until(ExpectedConditions.elementToBeClickable(locator));
    }

    protected void click(By locator) {
        waitForClickable(locator).click();
    }

    /**
     * Bagisto's responsive layout keeps a desktop and a mobile variant of
     * some elements in the DOM at once, one hidden via CSS depending on
     * viewport -- a plain findElement(locator) can resolve to the hidden
     * one and never become clickable. This waits until at least one match
     * is visible, then clicks the first visible one specifically.
     */
    protected void clickFirstVisible(By locator) {
        WebElement element = waitForFirstVisible(locator);
        ((JavascriptExecutor) driver).executeScript(
                "arguments[0].scrollIntoView({block: 'center'});", element);

        try {
            element.click();
        } catch (ElementClickInterceptedException e) {
            // A toast, sticky header, or in-flight transition is covering it
            // at the exact instant of the click -- a plain JS click bypasses
            // that without needing to guess which overlay it was.
            ((JavascriptExecutor) driver).executeScript("arguments[0].click();", element);
        }
    }

    /**
     * Same hidden-duplicate problem as {@link #clickFirstVisible}, for
     * non-click uses (e.g. wrapping in a Select).
     *
     * Ignoring StaleElementReferenceException here isn't optional: this
     * polls findElements() across two separate calls (once inside the
     * wait's predicate, once after it returns), and Bagisto's Vue/Blade
     * views can re-render the matched elements between those calls --
     * WebDriverWait does NOT ignore stale-element errors by default, only
     * NoSuchElementException, so a re-render mid-poll used to blow up the
     * whole wait instead of just retrying on the next poll.
     */
    protected WebElement waitForFirstVisible(By locator) {
        wait.ignoring(StaleElementReferenceException.class)
                .until(driver -> driver.findElements(locator).stream().anyMatch(WebElement::isDisplayed));

        return driver.findElements(locator).stream()
                .filter(WebElement::isDisplayed)
                .findFirst()
                .orElseThrow(() -> new NoSuchElementException("No visible element for " + locator));
    }

    /** Same as {@link #waitForFirstVisible(By)}, with its own timeout for a step already known to run slow. */
    protected WebElement waitForFirstVisible(By locator, java.time.Duration timeout) {
        new WebDriverWait(driver, timeout)
                .ignoring(StaleElementReferenceException.class)
                .until(driver -> driver.findElements(locator).stream().anyMatch(WebElement::isDisplayed));

        return driver.findElements(locator).stream()
                .filter(WebElement::isDisplayed)
                .findFirst()
                .orElseThrow(() -> new NoSuchElementException("No visible element for " + locator));
    }

    /** Same as {@link #clickFirstVisible(By)}, with its own timeout for a step already known to run slow. */
    protected void clickFirstVisible(By locator, java.time.Duration timeout) {
        WebElement element = waitForFirstVisible(locator, timeout);
        ((JavascriptExecutor) driver).executeScript(
                "arguments[0].scrollIntoView({block: 'center'});", element);

        try {
            element.click();
        } catch (ElementClickInterceptedException e) {
            ((JavascriptExecutor) driver).executeScript("arguments[0].click();", element);
        }
    }

    protected void type(By locator, String text) {
        WebElement element = waitForVisible(locator);
        element.clear();
        element.sendKeys(text);
    }

    /** Same hidden-duplicate problem as {@link #clickFirstVisible}, for text input. */
    protected void typeFirstVisible(By locator, String text) {
        WebElement element = waitForFirstVisible(locator);
        element.clear();
        element.sendKeys(text);
    }

    protected String getText(By locator) {
        return waitForVisible(locator).getText();
    }

    /** Same hidden-duplicate problem as {@link #clickFirstVisible}, for reading text. */
    protected String getTextFirstVisible(By locator) {
        return waitForFirstVisible(locator).getText();
    }

    public boolean isVisible(By locator) {
        try {
            return waitForVisible(locator).isDisplayed();
        } catch (Exception e) {
            return false;
        }
    }

    /** Like {@link #isVisible}, but with its own short timeout instead of the full explicit-wait budget. */
    protected boolean isVisibleWithin(By locator, Duration timeout) {
        try {
            return new WebDriverWait(driver, timeout)
                    .until(ExpectedConditions.visibilityOfElementLocated(locator))
                    .isDisplayed();
        } catch (Exception e) {
            return false;
        }
    }

    public void open(String url) {
        driver.get(url);
    }

    public String baseUrl() {
        return ConfigReader.baseUrl();
    }
}
