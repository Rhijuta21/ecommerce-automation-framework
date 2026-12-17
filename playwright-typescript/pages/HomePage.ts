import { Page } from '@playwright/test';

export class HomePage {
  constructor(private readonly page: Page) {}

  async open() {
    await this.page.goto('/');
  }

  async openProductByUrlKey(urlKey: string) {
    await this.page.goto('/' + urlKey);
  }

  async searchFor(keyword: string) {
    const search = this.page.getByPlaceholder('Search products here');
    await search.fill(keyword);
    await search.press('Enter');
  }
}
