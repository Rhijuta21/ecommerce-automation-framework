import { Page } from '@playwright/test';

/**
 * The simulated gateway's own page (docker/bagisto-addons -- never a real
 * payment provider). Approve places the order; Decline returns to the cart
 * with nothing created, letting Workflow B retry the same cart.
 */
export class TestGatewayPage {
  constructor(private readonly page: Page) {}

  async approve() {
    await this.page.getByTestId('test-gateway-approve').click();
  }

  async decline() {
    await this.page.getByTestId('test-gateway-decline').click();
  }
}
