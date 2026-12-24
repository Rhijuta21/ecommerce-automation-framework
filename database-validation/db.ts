import { execFile } from 'node:child_process';
import { promisify } from 'node:util';

const execFileAsync = promisify(execFile);

const CONTAINER = process.env.BAGISTO_CONTAINER ?? 'bagisto-app';
const DB_USER = process.env.DB_USER ?? 'bagisto';
const DB_PASSWORD = process.env.DB_PASSWORD ?? 'bagisto';
const DB_NAME = process.env.DB_NAME ?? 'bagisto';

/**
 * Direct DB access for assertions the UI/API layers can't make cheaply or
 * at all (e.g. "did inventory move by exactly one unit, not two"). Tests
 * should prefer the UI/API for anything a user could actually observe --
 * this is for ground truth checks behind that.
 *
 * Runs through `docker exec` rather than a host-side MySQL connection: the
 * Bagisto image's own 'bagisto' DB user is only granted for
 * 127.0.0.1/localhost as seen *inside* the container, so a host-side TCP
 * client gets its connection dropped at the grant-check stage even though
 * the port is reachable. Going through the container's own mysql client
 * sidesteps that entirely, and is one step closer to how CI would run
 * these checks anyway (against the container, not a host-exposed port).
 */
export async function query(sql: string): Promise<string[][]> {
  const { stdout } = await execFileAsync('docker', [
    'exec', CONTAINER,
    'mysql', `-u${DB_USER}`, `-p${DB_PASSWORD}`, DB_NAME,
    '-N', '-B', '-e', sql,
  ]);

  return stdout
    .split('\n')
    .filter((line) => line.length > 0)
    .map((line) => line.split('\t'));
}

/**
 * Available-to-sell quantity, matching Bagisto's own
 * OrderItemRepository::manageInventory() formula exactly: placing an order
 * does NOT decrement product_inventories.qty (that stays the fixed "total
 * ever stocked" figure) -- it increments a separate per-channel
 * product_ordered_inventories.qty counter, and "available" is the
 * difference between the two.
 */
export async function getProductStock(sku: string): Promise<number> {
  const rows = await query(
    `SELECT
       COALESCE((SELECT SUM(i.qty) FROM product_inventories i WHERE i.product_id = p.id), 0)
       - COALESCE((SELECT SUM(o.qty) FROM product_ordered_inventories o WHERE o.product_id = p.id), 0)
     FROM products p
     WHERE p.sku = '${sku}'`,
  );

  return Number(rows[0]?.[0] ?? 0);
}

export async function countOrdersByCustomerEmail(email: string): Promise<number> {
  const rows = await query(
    `SELECT COUNT(*)
     FROM orders o
     JOIN addresses a ON a.order_id = o.id AND a.address_type = 'order_billing'
     WHERE a.email = '${email}'`,
  );

  return Number(rows[0]?.[0] ?? 0);
}

export async function getOrderStatus(orderIncrementId: number): Promise<string | null> {
  const rows = await query(`SELECT status FROM orders WHERE id = ${orderIncrementId}`);
  return rows[0]?.[0] ?? null;
}

export async function getOrderRefundedTotal(orderIncrementId: number): Promise<number> {
  const rows = await query(`SELECT grand_total_refunded FROM orders WHERE id = ${orderIncrementId}`);
  return Number(rows[0]?.[0] ?? 0);
}

export async function getRmaStatusId(rmaId: number): Promise<number | null> {
  const rows = await query(`SELECT rma_status_id FROM rma WHERE id = ${rmaId}`);
  return rows[0]?.[0] ? Number(rows[0][0]) : null;
}

export async function getOrderDiscount(orderIncrementId: number): Promise<{ couponCode: string | null; discountAmount: number }> {
  const rows = await query(`SELECT coupon_code, discount_amount FROM orders WHERE id = ${orderIncrementId}`);
  return {
    couponCode: rows[0]?.[0] || null,
    discountAmount: Number(rows[0]?.[1] ?? 0),
  };
}

export async function getCouponUsageCount(couponCode: string): Promise<number> {
  const rows = await query(`SELECT times_used FROM cart_rule_coupons WHERE code = '${couponCode}'`);
  return Number(rows[0]?.[0] ?? 0);
}

export async function getOrderGuestInfo(orderIncrementId: number): Promise<{
  isGuest: boolean;
  customerId: number | null;
  customerEmail: string | null;
}> {
  const rows = await query(
    `SELECT is_guest, customer_id, customer_email FROM orders WHERE id = ${orderIncrementId}`);

  // mysql -N -B (used by query()) renders a SQL NULL as the literal
  // text "NULL", not an empty string -- Number('NULL') is NaN, not
  // falsy, so a naive `value ? Number(value) : null` doesn't catch it.
  const rawCustomerId = rows[0]?.[1];

  return {
    isGuest: rows[0]?.[0] === '1',
    customerId: rawCustomerId && rawCustomerId !== 'NULL' ? Number(rawCustomerId) : null,
    customerEmail: rows[0]?.[2] || null,
  };
}

export async function customerAccountExists(email: string): Promise<boolean> {
  const rows = await query(`SELECT COUNT(*) FROM customers WHERE email = '${email}'`);
  return Number(rows[0]?.[0] ?? 0) > 0;
}
