import { randomUUID } from 'node:crypto';

/** A unique coupon code per test run, so repeated runs never collide on the DB's unique constraint. */
export function newCouponCode(prefix = 'QAWFD'): string {
  return prefix + randomUUID().replace(/-/g, '').slice(0, 10).toUpperCase();
}
