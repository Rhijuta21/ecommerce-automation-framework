import { Page } from '@playwright/test';

export class ProductDetailsPage {
  constructor(private readonly page: Page) {}

  async increaseQuantityTo(qty: number) {
    const increase = this.page.getByRole('button', { name: 'Increase Quantity' });
    for (let i = 1; i < qty; i++) {
      await increase.click();
    }
  }

  async addToCart() {
    await this.page.getByRole('button', { name: 'Add To Cart' }).click();
    // Bagisto renders both a desktop and mobile toast in the DOM at once.
    await this.page.getByText('Item Added Successfully').first().waitFor();
  }

  async isAddToCartEnabled(): Promise<boolean> {
    return this.page.getByRole('button', { name: 'Add To Cart' }).isEnabled();
  }
}
