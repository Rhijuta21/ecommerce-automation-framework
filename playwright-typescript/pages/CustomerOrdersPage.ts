import { Page } from '@playwright/test';

export class CustomerOrdersPage {
  constructor(private readonly page: Page) {}

  async open() {
    await this.page.goto('/customer/account/orders');
  }

  async getOrderCount(): Promise<number> {
    // The order list loads via its own AJAX call behind a skeleton
    // placeholder -- reading page text before that resolves sees neither
    // a result count nor an empty-state message, so wait for whichever
    // text actually settles first.
    await this.page.getByText(/Results?|no orders found/i).first().waitFor({ timeout: 15_000 });

    // "N Results" is the page's own result count -- reading it directly
    // avoids guessing the order list's row/table DOM shape. Absent
    // entirely (e.g. no results toolbar rendered) means zero orders.
    const text = await this.page.locator('body').innerText();
    const match = text.match(/(\d+) Results?/);
    return match ? Number(match[1]) : 0;
  }
}
