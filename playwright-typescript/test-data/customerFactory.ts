import { randomUUID } from 'node:crypto';

export interface Customer {
  firstName: string;
  lastName: string;
  email: string;
  password: string | null;
}

/**
 * Generates a unique customer identity per call so parallel runs and
 * re-runs after a failure never collide on Bagisto's unique email
 * constraint. Never reads from a static fixture file -- see
 * test-data/README.md for why.
 */
export function newRegisteredCustomer(): Customer {
  const suffix = randomUUID().slice(0, 8);

  return {
    firstName: 'QA',
    lastName: `Tester${suffix}`,
    email: `qa.customer.${suffix}@example.test`,
    password: 'Password@123',
  };
}

export function newGuestCustomer(): Customer {
  const suffix = randomUUID().slice(0, 8);

  return {
    firstName: 'QA',
    lastName: `Guest${suffix}`,
    email: `qa.guest.${suffix}@example.test`,
    password: null,
  };
}
