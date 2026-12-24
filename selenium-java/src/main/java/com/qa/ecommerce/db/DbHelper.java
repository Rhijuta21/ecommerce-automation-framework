package com.qa.ecommerce.db;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Direct DB access for assertions the UI/API layers can't make cheaply or
 * at all (e.g. "did inventory move by exactly one unit, not two"). Tests
 * should prefer the UI/API for anything a user could actually observe --
 * this is for ground truth checks behind that.
 *
 * Runs through `docker exec` rather than a host-side JDBC connection: the
 * Bagisto image's own DB user is only granted for 127.0.0.1/localhost as
 * seen *inside* the container, so a host-side client gets its connection
 * dropped at the grant-check stage even though the port is reachable (see
 * the equivalent note in database-validation/db.ts, where this was first
 * worked out).
 */
public final class DbHelper {

    private static final String CONTAINER = System.getProperty("bagisto.container", "bagisto-app");
    private static final String DB_USER = System.getProperty("db.user", "bagisto");
    private static final String DB_PASSWORD = System.getProperty("db.password", "bagisto");
    private static final String DB_NAME = System.getProperty("db.name", "bagisto");

    private DbHelper() {}

    public static List<List<String>> query(String sql) {
        try {
            ProcessBuilder builder = new ProcessBuilder(
                    "docker", "exec", CONTAINER,
                    "mysql", "-u" + DB_USER, "-p" + DB_PASSWORD, DB_NAME,
                    "-N", "-B", "-e", sql);
            builder.redirectErrorStream(false);

            Process process = builder.start();
            List<List<String>> rows = new ArrayList<>();

            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (!line.isEmpty()) {
                        rows.add(List.of(line.split("\t", -1)));
                    }
                }
            }

            process.waitFor();
            return rows;
        } catch (Exception e) {
            throw new RuntimeException("DB query failed: " + sql, e);
        }
    }

    /**
     * Available-to-sell quantity, matching Bagisto's own
     * OrderItemRepository::manageInventory() formula exactly: placing an
     * order does NOT decrement product_inventories.qty (that stays the
     * fixed "total ever stocked" figure) -- it increments a separate
     * per-channel product_ordered_inventories.qty counter, and "available"
     * is the difference between the two.
     */
    public static int getProductStock(String sku) {
        List<List<String>> rows = query(
                "SELECT COALESCE((SELECT SUM(i.qty) FROM product_inventories i WHERE i.product_id = p.id), 0) "
                        + "- COALESCE((SELECT SUM(o.qty) FROM product_ordered_inventories o WHERE o.product_id = p.id), 0) "
                        + "FROM products p WHERE p.sku = '" + sanitize(sku) + "'");

        return rows.isEmpty() ? 0 : Integer.parseInt(rows.get(0).get(0));
    }

    public static int countOrdersByCustomerEmail(String email) {
        List<List<String>> rows = query(
                "SELECT COUNT(*) FROM orders o "
                        + "JOIN addresses a ON a.order_id = o.id AND a.address_type = 'order_billing' "
                        + "WHERE a.email = '" + sanitize(email) + "'");

        return rows.isEmpty() ? 0 : Integer.parseInt(rows.get(0).get(0));
    }

    public static String getOrderStatus(int orderId) {
        List<List<String>> rows = query("SELECT status FROM orders WHERE id = " + orderId);
        return rows.isEmpty() ? null : rows.get(0).get(0);
    }

    public static double getOrderRefundedTotal(int orderId) {
        List<List<String>> rows = query("SELECT grand_total_refunded FROM orders WHERE id = " + orderId);
        return rows.isEmpty() ? 0 : Double.parseDouble(rows.get(0).get(0));
    }

    public static Integer getRmaStatusId(int rmaId) {
        List<List<String>> rows = query("SELECT rma_status_id FROM rma WHERE id = " + rmaId);
        return rows.isEmpty() ? null : Integer.parseInt(rows.get(0).get(0));
    }

    public static OrderDiscount getOrderDiscount(int orderId) {
        List<List<String>> rows = query(
                "SELECT coupon_code, discount_amount FROM orders WHERE id = " + orderId);

        if (rows.isEmpty()) {
            return new OrderDiscount(null, 0);
        }

        String couponCode = rows.get(0).get(0);
        return new OrderDiscount(couponCode.isEmpty() ? null : couponCode, Double.parseDouble(rows.get(0).get(1)));
    }

    public static int getCouponUsageCount(String couponCode) {
        List<List<String>> rows = query(
                "SELECT times_used FROM cart_rule_coupons WHERE code = '" + sanitize(couponCode) + "'");

        return rows.isEmpty() ? 0 : Integer.parseInt(rows.get(0).get(0));
    }

    public record OrderDiscount(String couponCode, double discountAmount) {}

    public static GuestOrderInfo getOrderGuestInfo(int orderId) {
        List<List<String>> rows = query(
                "SELECT is_guest, customer_id, customer_email FROM orders WHERE id = " + orderId);

        if (rows.isEmpty()) {
            return new GuestOrderInfo(false, null, null);
        }

        // mysql -N -B renders a SQL NULL as the literal text "NULL", not an
        // empty string -- Integer.parseInt("NULL") throws, it doesn't
        // return null, so this has to check for that literal first.
        String rawCustomerId = rows.get(0).get(1);
        Integer customerId = (rawCustomerId == null || rawCustomerId.equals("NULL"))
                ? null : Integer.parseInt(rawCustomerId);

        return new GuestOrderInfo("1".equals(rows.get(0).get(0)), customerId, rows.get(0).get(2));
    }

    public static boolean customerAccountExists(String email) {
        List<List<String>> rows = query("SELECT COUNT(*) FROM customers WHERE email = '" + sanitize(email) + "'");
        return rows.isEmpty() ? false : Integer.parseInt(rows.get(0).get(0)) > 0;
    }

    public record GuestOrderInfo(boolean isGuest, Integer customerId, String customerEmail) {}

    private static String sanitize(String value) {
        Matcher matcher = Pattern.compile("[^a-zA-Z0-9@._-]").matcher(value);
        return matcher.replaceAll("");
    }
}
