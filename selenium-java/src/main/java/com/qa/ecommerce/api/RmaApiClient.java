package com.qa.ecommerce.api;

import com.qa.ecommerce.config.ConfigReader;
import org.openqa.selenium.Cookie;
import org.openqa.selenium.WebDriver;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Bagisto's "New RMA Request" form is a heavily progressive-disclosure Vue
 * form (resolution type reveals a reason dropdown via its own @change
 * handler, which reveals quantity/condition/agreement fields in turn).
 * Driving it key-by-key is disproportionately brittle for what it tests;
 * this instead submits straight to the same backend endpoints
 * (POST .../rma/store, POST .../rma/requests/update-status/{id}) the
 * form's own AJAX calls use, sharing the WebDriver session's cookies, then
 * the test verifies the result through the real UI/DB -- API-level action,
 * UI-level proof.
 */
public final class RmaApiClient {

    private final WebDriver driver;
    private final HttpClient httpClient = HttpClient.newHttpClient();

    public RmaApiClient(WebDriver driver) {
        this.driver = driver;
    }

    public int createReturnRequest(int orderId, int orderItemId, int qty, int rmaReasonId) {
        Map<String, String> body = Map.of(
                "order_id", String.valueOf(orderId),
                "order_item_id", String.valueOf(orderItemId),
                "rma_qty", String.valueOf(qty),
                "resolution_type", "return",
                "rma_reason_id", String.valueOf(rmaReasonId),
                "information", "QA automated return request.",
                "package_condition", "packed",
                "agreement", "1");

        String response = post(ConfigReader.baseUrl() + "/customer/account/rma/store", body);

        // The raw JSON body has backslash-escaped slashes ("rma\/view\/4"),
        // not yet unescaped since this isn't run through a JSON parser.
        Matcher matcher = Pattern.compile("rma\\\\?/view\\\\?/(\\d+)").matcher(response);

        if (!matcher.find()) {
            throw new IllegalStateException("RMA create failed, response: " + response);
        }

        return Integer.parseInt(matcher.group(1));
    }

    /** Bagisto's DefaultRMAStatusEnum values -- ACCEPT=2, RECEIVED_PACKAGE=5 (auto-refunds and closes the order). */
    public void updateStatus(int rmaId, int statusId) {
        post(ConfigReader.baseUrl() + "/admin/sales/rma/requests/update-status/" + rmaId,
                Map.of("rma_status_id", String.valueOf(statusId)));
    }

    public int getFirstOrderItemId(int orderId) {
        String url = ConfigReader.baseUrl() + "/customer/account/rma/get-order-items/" + orderId;
        HttpRequest request = requestBuilder(url).GET().build();

        String response = send(request);
        Matcher matcher = Pattern.compile("\"order_item_id\":(\\d+)").matcher(response);

        if (!matcher.find()) {
            throw new IllegalStateException("Could not find order_item_id in: " + response);
        }

        return Integer.parseInt(matcher.group(1));
    }

    private String post(String url, Map<String, String> fields) {
        String formBody = fields.entrySet().stream()
                .map(e -> e.getKey() + "=" + java.net.URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8))
                .collect(Collectors.joining("&"));

        HttpRequest request = requestBuilder(url)
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(formBody))
                .build();

        return send(request);
    }

    private HttpRequest.Builder requestBuilder(String url) {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .header("Accept", "application/json")
                .header("Cookie", cookieHeader());

        String xsrfToken = xsrfToken();
        if (xsrfToken != null) {
            builder.header("X-XSRF-TOKEN", xsrfToken);
        }

        return builder;
    }

    private String send(HttpRequest request) {
        try {
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

            if (response.statusCode() != 200) {
                throw new IllegalStateException(
                        "Request to " + request.uri() + " failed: " + response.statusCode() + " " + response.body());
            }

            return response.body();
        } catch (Exception e) {
            throw new RuntimeException("Request to " + request.uri() + " failed", e);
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
