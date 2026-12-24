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
   * Only shown for an order with no invoice yet -- Bagisto's own
   * OrderItem::getQtyToCancelAttribute() is qty_ordered - qty_canceled -
   * qty_invoiced, so a fully invoiced order can never be canceled, by
   * design, regardless of who asks. Confirms the same "Are you sure?"
   * dialog the Remove-from-cart and remove-coupon actions use.
   */
  async cancelOrder() {
    await this.page.getByRole('link', { name: 'Cancel', exact: true }).click();
    const agreeButton = this.page.getByRole('button', { name: 'Agree', exact: true });
    await agreeButton.waitFor({ state: 'visible' });
    await agreeButton.click();

    // The confirm click submits a real (non-AJAX) form post that reloads
    // the page -- wait for the status pill to actually say Canceled
    // before a caller reads the order's new status, instead of racing it.
    // Not networkidle: the admin layout polls in the background (e.g. the
    // notification bell), so the network never truly goes idle.
    await this.page.getByText('Canceled', { exact: true }).first().waitFor();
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
