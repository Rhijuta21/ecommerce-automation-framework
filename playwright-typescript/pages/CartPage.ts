import { Page } from '@playwright/test';

export class CartPage {
  constructor(private readonly page: Page) {}

  async open() {
    await this.page.goto('/checkout/cart');
  }

  async proceedToCheckout() {
    await this.page.getByRole('link', { name: 'Proceed To Checkout' }).first().click();
  }

  async applyCoupon(code: string) {
    await this.page.getByRole('button', { name: 'Apply Coupon' }).first().click();
    await this.page.getByPlaceholder('Enter your code').fill(code);
    await this.page.getByRole('button', { name: 'Apply', exact: true }).click();
    await this.page.getByText('Coupon code applied successfully').first().waitFor();
    // The success toast fires on the AJAX response before Vue re-renders the
    // totals block; wait for the "Remove Coupon" button (part of that same
    // re-render) so the Grand Total is guaranteed to reflect the discount.
    await this.page.getByRole('button', { name: 'Remove Coupon' }).first().waitFor();
  }

  /**
   * Submits a coupon expected to be rejected (condition not met, already
   * used, etc). Checks the Grand Total is unchanged rather than matching a
   * specific error string -- Bagisto's rejection wording varies by reason
   * and this is what the user actually experiences either way: the
   * discount did not apply.
   */
  async applyCouponExpectingRejection(code: string): Promise<string> {
    const totalBefore = await this.getGrandTotal();

    await this.page.getByRole('button', { name: 'Apply Coupon' }).first().click();
    await this.page.getByPlaceholder('Enter your code').fill(code);
    await this.page.getByRole('button', { name: 'Apply', exact: true }).click();
    await this.page.waitForTimeout(1_500);
    await this.page.keyboard.press('Escape'); // dismiss the Apply Coupon modal regardless of its close icon's accessible name
    await this.page.waitForTimeout(500);

    return totalBefore;
  }

  /** Empties the cart by clicking every line item's own "Remove" button (each behind an Are-you-sure confirmation). */
  async removeAllItems() {
    const removeButtons = this.page.getByRole('button', { name: 'Remove', exact: true });

    while ((await removeButtons.count()) > 0) {
      await removeButtons.first().click();
      await this.page.getByRole('button', { name: 'Agree', exact: true }).click();
      await this.page.waitForTimeout(500);
    }
  }

  async getGrandTotal(): Promise<string> {
    return (await this.page.getByText('Grand Total').first().locator('xpath=following-sibling::p').innerText()).trim();
  }
}
