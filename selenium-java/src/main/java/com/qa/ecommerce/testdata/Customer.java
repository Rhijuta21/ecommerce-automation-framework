package com.qa.ecommerce.testdata;

public record Customer(String firstName, String lastName, String email, String password) {
    public String fullName() {
        return firstName + " " + lastName;
    }
}
