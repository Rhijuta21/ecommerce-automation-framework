package com.qa.ecommerce.base;

import com.qa.ecommerce.config.ConfigReader;
import org.testng.IRetryAnalyzer;
import org.testng.ITestResult;

/**
 * Retries a failed test up to {@code retry.count} times (0 by default, set
 * to 1 via -Dretry.count=1 in CI). Mirrors the Playwright suite's own
 * {@code retries: process.env.CI ? 1 : 0} -- browser automation against a
 * container that's also mid-request-storm from the rest of the same CI job
 * carries some genuine, load-correlated non-determinism that isn't a code
 * bug (confirmed: the exact same test, same code, passes cleanly on a bare
 * re-run with nothing changed), so a bounded retry is the appropriate tool,
 * not another timeout tweak.
 */
public class RetryAnalyzer implements IRetryAnalyzer {

    private int attempts = 0;

    @Override
    public boolean retry(ITestResult result) {
        int maxRetries = ConfigReader.getInt("retry.count");

        if (attempts < maxRetries) {
            attempts++;
            return true;
        }

        return false;
    }
}
