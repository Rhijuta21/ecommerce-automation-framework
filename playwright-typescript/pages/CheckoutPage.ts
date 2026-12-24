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
      .waitFor({ state: 'visible', timeout: 20_000 })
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
      .waitFor({ state: 'visible', timeout: 20_000 })
      .then(() => true)
      .catch(() => false);

    if (stillHasShippingStep) {
      await option.click();
    }
  }

  async selectPaymentMethod(methodTitle: string) {
    const option = this.page.getByText(methodTitle, { exact: true }).first();
    const stillHasPaymentStep = await option
      .waitFor({ state: 'visible', timeout: 20_000 })
      .then(() => true)
      .catch(() => false);

    if (stillHasPaymentStep) {
      await option.click();
    }
  }

  async placeOrder() {
    const button = this.page.getByRole('button', { name: 'Place Order' }).first();
    await button.click();

    // Order placement runs payment capture and (for some methods) an
    // immediate auto-invoice server-side, which can take a while under
    // load -- wait rather than re-clicking: a second click risks a double
    // submission, and once the success page has rendered the original
    // button is simply gone, making a retried click hang forever.
    //
    // An exact pathname check, not a substring one: offline methods (Cash
    // On Delivery, Money Transfer) land straight on
    // /checkout/onepage/success, which itself contains "/checkout/onepage"
    // as a prefix -- a substring check never matches there and waits out
    // its full timeout even on a successful order. Online gateways
    // (including the QA Test Gateway) redirect to their own intermediate
    // page first, which this still correctly detects.
    await this.page.waitForURL((url) => url.pathname !== '/checkout/onepage', { timeout: 60_000 });
  }
}
