package com.qa.ecommerce.testdata;

public record Address(
        String firstName,
        String lastName,
        String email,
        String street,
        String country,
        String state,
        String city,
        String postcode,
        String phone
) {
    public static Address defaultUsAddress(String firstName, String lastName, String email) {
        return new Address(firstName, lastName, email, "123 Test Street",
                "United States", "California", "Los Angeles", "90001", "5551234567");
    }
}
