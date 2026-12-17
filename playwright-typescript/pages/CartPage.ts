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
  }

  async getGrandTotal(): Promise<string> {
    return (await this.page.getByText('Grand Total').first().locator('xpath=following-sibling::p').innerText()).trim();
  }
}
