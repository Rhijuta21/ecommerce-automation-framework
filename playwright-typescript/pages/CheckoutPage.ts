import { Page } from '@playwright/test';
import { Address } from '../test-data/address';

/**
 * Bagisto's one-page checkout: Address -> Shipping Method -> Payment Method,
 * all on a single URL with accordion sections that reveal as each prior step
 * is accepted. Field names ("billing.first_name" etc.) come straight from
 * packages/Webkul/Shop/src/Resources/views/checkout/onepage/address/form.blade.php.
 */
export class CheckoutPage {
  constructor(private readonly page: Page) {}

  async fillAddress(address: Address) {
    // A registered customer who already has a saved address (e.g. retrying
    // checkout on the same cart after a declined payment) sees that address
    // pre-selected on a card instead of a blank form -- just the one
    // "Proceed" button, no fields to fill at all.
    // Locator.isVisible() checks the current DOM state with no waiting, so
    // it needs an explicit wait first -- otherwise it reads "not rendered
    // yet" (right after navigation, before Vue mounts) as "no form here",
    // which is also genuinely true when there's a saved address instead.
    const firstNameField = this.page.locator('[name="billing.first_name"]');
    const hasBlankForm = await firstNameField
      .waitFor({ state: 'visible', timeout: 10_000 })
      .then(() => true)
      .catch(() => false);

    if (!hasBlankForm) {
      await this.page.getByRole('button', { name: 'Proceed', exact: true }).first().click();
      return;
    }

    await firstNameField.fill(address.firstName);
    await this.page.locator('[name="billing.last_name"]').fill(address.lastName);
    await this.page.locator('[name="billing.email"]').fill(address.email);
    await this.page.getByPlaceholder('Street Address').fill(address.street);

    await this.page.locator('[name="billing.country"]').selectOption({ label: address.country });
    await this.page.locator('[name="billing.state"]').selectOption({ label: address.state });

    await this.page.locator('[name="billing.city"]').fill(address.city);
    await this.page.locator('[name="billing.postcode"]').fill(address.postcode);
    await this.page.locator('[name="billing.phone"]').fill(address.phone);

    // Guest checkout's address form submits with "Proceed", advancing
    // straight to shipping. A logged-in customer's form submits with "Save"
    // (saving to their address book) which then shows a saved-address card
    // with its OWN "Proceed" button still to click -- two steps, not one.
    await this.page.getByRole('button', { name: /Proceed|Save/ }).first().click();

    const confirmProceed = this.page.getByRole('button', { name: 'Proceed', exact: true }).first();
    if (await confirmProceed.isVisible().catch(() => false)) {
      await confirmProceed.click();
    }
  }

  async selectFreeShipping() {
    await this.selectShippingIfPresent('Free Shipping - Free Shipping');
  }

  async selectFlatRateShipping() {
    await this.selectShippingIfPresent('Flat Rate - Flat Rate Shipping');
  }

  /**
   * On a cart checked out before (e.g. retrying after a declined payment),
   * the shipping method chosen the first time can carry over, taking the
   * flow straight to the Payment Method step -- nothing to (re)select.
   */
  private async selectShippingIfPresent(label: string) {
    const option = this.page.getByText(label).first();
    const stillHasShippingStep = await option
      .waitFor({ state: 'visible', timeout: 10_000 })
      .then(() => true)
      .catch(() => false);

    if (stillHasShippingStep) {
      await option.click();
    }
  }

  async selectPaymentMethod(methodTitle: string) {
    const option = this.page.getByText(methodTitle, { exact: true }).first();
    const stillHasPaymentStep = await option
      .waitFor({ state: 'visible', timeout: 10_000 })
      .then(() => true)
      .catch(() => false);

    if (stillHasPaymentStep) {
      await option.click();
    }
  }

  async placeOrder() {
    const button = this.page.getByRole('button', { name: 'Place Order' }).first();
    await button.click();

    // The click occasionally doesn't register if payment-method selection
    // is still settling -- confirmed by still being on /checkout/onepage a
    // moment later, which a successful submit always navigates away from.
    try {
      await this.page.waitForURL((url) => !url.pathname.includes('/checkout/onepage'), { timeout: 5_000 });
    } catch {
      await button.click({ force: true });
    }
  }
}
