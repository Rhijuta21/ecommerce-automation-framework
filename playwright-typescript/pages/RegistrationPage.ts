import { Page } from '@playwright/test';

export class RegistrationPage {
  constructor(private readonly page: Page) {}

  async open() {
    await this.page.goto('/customer/register');
  }

  async register(firstName: string, lastName: string, email: string, password: string) {
    await this.page.getByRole('textbox', { name: 'First Name', exact: false }).fill(firstName);
    await this.page.getByRole('textbox', { name: 'Last Name', exact: false }).fill(lastName);
    await this.page.getByRole('textbox', { name: 'Email', exact: false }).fill(email);
    await this.page.locator('input[name="password"]').fill(password);
    await this.page.locator('input[name="password_confirmation"]').fill(password);
    await this.page.getByRole('button', { name: 'Register' }).click();
  }
}
