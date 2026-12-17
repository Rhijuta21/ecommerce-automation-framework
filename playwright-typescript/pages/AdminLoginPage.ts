import { Page } from '@playwright/test';

export class AdminLoginPage {
  constructor(private readonly page: Page) {}

  async open() {
    await this.page.goto('/admin/login');
  }

  async loginAsAdmin(email: string, password: string) {
    await this.page.getByRole('textbox', { name: 'Email Address' }).fill(email);
    await this.page.getByRole('textbox', { name: 'Password' }).fill(password);
    await this.page.getByRole('button', { name: 'Sign In' }).click();
  }
}
