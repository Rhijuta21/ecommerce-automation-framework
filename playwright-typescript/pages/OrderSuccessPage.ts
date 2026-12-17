import { Page } from '@playwright/test';

export class OrderSuccessPage {
  constructor(private readonly page: Page) {}

  async getOrderIncrementId(): Promise<string> {
    const text = await this.page.getByText('Your order id is').innerText();
    const match = text.match(/#(\S+)/);

    if (!match) {
      throw new Error(`Could not parse order id from: ${text}`);
    }

    return match[1];
  }
}
