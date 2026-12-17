package com.qa.ecommerce.testdata;

import java.util.UUID;

/**
 * Generates a unique customer identity per call so parallel runs and
 * re-runs after a failure never collide on Bagisto's unique email
 * constraint. Never reads from a static fixture file -- see
 * test-data/README.md for why.
 */
public final class CustomerFactory {

    private CustomerFactory() {}

    public static Customer newRegisteredCustomer() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);

        return new Customer(
                "QA",
                "Tester" + suffix,
                "qa.customer." + suffix + "@example.test",
                "Password@123"
        );
    }

    public static Customer newGuestCustomer() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);

        return new Customer(
                "QA",
                "Guest" + suffix,
                "qa.guest." + suffix + "@example.test",
                null
        );
    }
}
