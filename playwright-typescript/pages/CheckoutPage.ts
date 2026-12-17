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
    await this.page.locator('[name="billing.first_name"]').fill(address.firstName);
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
    await this.page.getByText('Free Shipping - Free Shipping').first().click();
  }

  async selectFlatRateShipping() {
    await this.page.getByText('Flat Rate - Flat Rate Shipping').first().click();
  }

  async selectPaymentMethod(methodTitle: string) {
    await this.page.getByText(methodTitle, { exact: true }).first().click();
  }

  async placeOrder() {
    await this.page.getByRole('button', { name: 'Place Order' }).first().click();
  }
}
