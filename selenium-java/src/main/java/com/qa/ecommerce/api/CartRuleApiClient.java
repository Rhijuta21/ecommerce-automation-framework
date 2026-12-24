package com.qa.ecommerce.api;

import com.qa.ecommerce.config.ConfigReader;
import org.openqa.selenium.Cookie;
import org.openqa.selenium.WebDriver;

import java.net.URI;
import java.net.URLDecoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * The admin Cart Rule "create" form's Conditions section is a dynamic
 * add-row builder (click "Add Condition", pick an attribute, which reveals
 * its own operator/value fields) -- the same kind of progressive-disclosure
 * Vue form as the RMA request modal (see RmaApiClient's class comment).
 * This submits straight to the same backend endpoint (POST
 * .../cart-rules/create) the form's own submit uses, for the same reason:
 * API-level action, UI/DB-level proof.
 */
public final class CartRuleApiClient {

    private final WebDriver driver;
    // The admin create endpoint always responds with a redirect (to the
    // cart-rules index on success, back to the create form with flashed
    // errors on validation failure) regardless of the Accept header -- this
    // follows it, same as a browser/fetch() would, so a successful create
    // doesn't read as a failure just because of the intermediate 302.
    private final HttpClient httpClient = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    public CartRuleApiClient(WebDriver driver) {
        this.driver = driver;
    }

    public void createCoupon(String name, String couponCode, String actionType, double discountAmount,
                              Double minSubtotal, int usagePerCustomer) {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("name", name);
        fields.put("description",
                "QA automation coupon (" + actionType + ", min subtotal "
                        + (minSubtotal != null ? minSubtotal : "none") + ").");
        fields.put("coupon_type", "1");
        fields.put("use_auto_generation", "0");
        fields.put("coupon_code", couponCode);
        fields.put("uses_per_coupon", "0");
        fields.put("usage_per_customer", String.valueOf(usagePerCustomer));
        fields.put("condition_type", "1");
        fields.put("action_type", actionType);
        fields.put("discount_amount", String.valueOf(discountAmount));
        fields.put("discount_quantity", "0");
        fields.put("discount_step", "0");
        fields.put("apply_to_shipping", "0");
        fields.put("free_shipping", "0");
        fields.put("end_other_rules", "0");
        fields.put("channels[]", "1");
        fields.put("customer_groups[]", "2");
        fields.put("status", "1");

        if (minSubtotal != null) {
            fields.put("conditions[0][attribute]", "cart|base_sub_total");
            fields.put("conditions[0][attribute_type]", "price");
            fields.put("conditions[0][operator]", ">=");
            fields.put("conditions[0][value]", String.valueOf(minSubtotal));
        }

        post(ConfigReader.baseUrl() + "/admin/marketing/promotions/cart-rules/create", fields);
    }

    private void post(String url, Map<String, String> fields) {
        String formBody = fields.entrySet().stream()
                .map(e -> e.getKey() + "=" + java.net.URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8))
                .collect(Collectors.joining("&"));

        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .header("Accept", "application/json")
                .header("Content-Type", "application/x-www-form-urlencoded")
                .header("Cookie", cookieHeader())
                .POST(HttpRequest.BodyPublishers.ofString(formBody));

        String xsrfToken = xsrfToken();
        if (xsrfToken != null) {
            builder.header("X-XSRF-TOKEN", xsrfToken);
        }

        try {
            HttpResponse<String> response = httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString());

            if (response.statusCode() != 200) {
                throw new IllegalStateException(
                        "Cart rule create failed: " + response.statusCode() + " " + response.body());
            }
        } catch (Exception e) {
            throw new RuntimeException("Request to " + url + " failed", e);
        }
    }

    private String cookieHeader() {
        return driver.manage().getCookies().stream()
                .map(c -> c.getName() + "=" + c.getValue())
                .collect(Collectors.joining("; "));
    }

    private String xsrfToken() {
        Cookie cookie = driver.manage().getCookieNamed("XSRF-TOKEN");
        return cookie == null ? null : URLDecoder.decode(cookie.getValue(), StandardCharsets.UTF_8);
    }
}
