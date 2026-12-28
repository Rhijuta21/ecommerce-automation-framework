package com.qa.ecommerce.base;

import com.qa.ecommerce.driver.DriverFactory;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.openqa.selenium.WebDriver;
import org.testng.ITestResult;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;

import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import org.openqa.selenium.OutputType;
import org.openqa.selenium.TakesScreenshot;
import org.openqa.selenium.logging.LogEntry;
import org.openqa.selenium.logging.LogType;

public abstract class BaseTest {

    protected static final Logger log = LogManager.getLogger(BaseTest.class);

    @BeforeMethod(alwaysRun = true)
    public void setUp() {
        DriverFactory.initDriver();
    }

    @AfterMethod(alwaysRun = true)
    public void tearDown(ITestResult result) {
        if (result.getStatus() == ITestResult.FAILURE) {
            captureScreenshot(result.getName());
        }

        DriverFactory.quitDriver();
    }

    protected WebDriver driver() {
        return DriverFactory.getDriver();
    }

    private void captureScreenshot(String testName) {
        try {
            // The URL matters as much as the pixels: a screenshot alone can't
            // distinguish "slow to render" from "landed on a completely
            // different page than expected."
            log.error("Failed test {} was on URL: {}", testName, driver().getCurrentUrl());

            for (LogEntry entry : driver().manage().logs().get(LogType.BROWSER)) {
                log.error("Browser console [{}]: {}", testName, entry.getMessage());
            }

            byte[] bytes = ((TakesScreenshot) driver()).getScreenshotAs(OutputType.BYTES);
            Path dir = Path.of("target", "screenshots");
            Files.createDirectories(dir);
            Path file = dir.resolve(testName + "-" + System.nanoTime() + ".png");
            Files.copy(new ByteArrayInputStream(bytes), file);
            log.error("Screenshot captured for failed test {}: {}", testName, file);
        } catch (Exception e) {
            log.warn("Could not capture failure screenshot for {}", testName, e);
        }
    }
}
