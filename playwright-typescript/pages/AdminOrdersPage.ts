import { Page } from '@playwright/test';

export class AdminOrdersPage {
  constructor(private readonly page: Page) {}

  async openOrder(orderId: number) {
    await this.page.goto(`/admin/sales/orders/view/${orderId}`);
  }

  /**
   * Creates a shipment for the whole order with default quantities. In
   * Bagisto's default status model this is also what moves an order from
   * Processing to Completed -- there is no separate "Delivered" state, so
   * Completed is Workflow A's "confirm delivery" signal.
   */
  async shipOrder(carrier: string, tracking: string) {
    await this.page.getByText('Ship', { exact: true }).first().click();

    await this.page.locator('[id="shipment[source]"]').selectOption({ index: 0 });
    await this.page.getByRole('textbox', { name: 'Carrier Name' }).fill(carrier);
    await this.page.getByRole('textbox', { name: 'Tracking Number' }).fill(tracking);
    await this.page.getByRole('button', { name: 'Create Shipment' }).click();
  }

  /**
   * Reads the status pill via the page's plain text content rather than a
   * locator -- the pill's exact tag/nesting isn't worth pinning down, and a
   * substring check on normalized body text is far less brittle than any
   * locator guess here.
   */
  async getOrderStatus(): Promise<string> {
    const bodyText = await this.page.locator('body').innerText();
    const match = bodyText.match(/\b(Pending|Processing|Completed|Closed|Canceled)\b/);

    if (!match) {
      throw new Error('No order status text found on page');
    }

    return match[1];
  }

  /**
   * The order status pill doesn't update reactively after creating a
   * shipment, and the container's queue worker runs with --sleep=3 (see
   * docker/docker-compose.yml), so a queued status-recalculation listener
   * can lag several seconds behind the Create Shipment response. This
   * reloads and re-checks on that cadence instead of a tight poll, which
   * would just keep re-reading the same stale, not-yet-updated status.
   */
  async waitForOrderStatus(expected: string, timeoutMs = 30_000, intervalMs = 4_000): Promise<string> {
    const deadline = Date.now() + timeoutMs;
    let lastStatus = '';

    while (true) {
      await this.page.reload();
      lastStatus = await this.getOrderStatus();

      if (lastStatus === expected || Date.now() >= deadline) {
        return lastStatus;
      }

      await this.page.waitForTimeout(intervalMs);
    }
  }
}
