import { APIRequestContext, Page } from '@playwright/test';

/**
 * Bagisto's "New RMA Request" form is a heavily progressive-disclosure Vue
 * form (resolution type reveals a reason dropdown via its own @change
 * handler, which reveals quantity/condition/agreement fields in turn).
 * Driving it key-by-key is disproportionately brittle for what it tests;
 * this instead submits straight to the same backend endpoint
 * (POST .../rma/store) the form's own AJAX submit calls, then verifies the
 * result through the real UI/DB -- API-level action, UI-level proof.
 */
export class CustomerRmaPage {
  constructor(private readonly page: Page) {}

  async open() {
    await this.page.goto('/customer/account/rma');
  }

  /** The order item id for an order's first (only) line item, eligible for RMA. */
  async getFirstOrderItemId(orderId: number): Promise<number> {
    const resp = await this.page.request.get(`/customer/account/rma/get-order-items/${orderId}`);
    const items = await resp.json();
    return items[0].order_item_id;
  }

  async createReturnRequest(params: {
    orderId: number;
    orderItemId: number;
    qty: number;
    rmaReasonId: number;
  }): Promise<number> {
    const resp = await postWithCsrf(this.page.request, this.page, '/customer/account/rma/store', {
      order_id: String(params.orderId),
      order_item_id: String(params.orderItemId),
      rma_qty: String(params.qty),
      resolution_type: 'return',
      rma_reason_id: String(params.rmaReasonId),
      information: 'QA automated return request.',
      package_condition: 'packed',
      agreement: '1',
    });

    const body = await resp.json();
    const match = (body.redirect as string).match(/rma\/view\/(\d+)/);

    if (resp.status() !== 200 || !match) {
      throw new Error(`RMA create failed: ${resp.status()} ${JSON.stringify(body)}`);
    }

    return Number(match[1]);
  }

  private static readonly STATUS_TITLES = [
    'Pending Review', 'Approved', 'Awaiting Return', 'Return In Transit',
    'Refunded', 'Solved', 'Request Declined', 'Item Canceled', 'Request Canceled',
  ];

  /** The RMA's status title, as the customer's own view page (not the admin one) shows it. */
  async getStatus(rmaId: number): Promise<string> {
    await this.page.goto(`/customer/account/rma/view/${rmaId}`);
    const text = await this.page.locator('body').innerText();
    const found = CustomerRmaPage.STATUS_TITLES.find((title) => text.includes(title));
    return found ?? '';
  }
}

export async function postWithCsrf(
  request: APIRequestContext,
  page: Page,
  path: string,
  multipart: Record<string, string>,
) {
  const cookies = await page.context().cookies();
  const xsrf = cookies.find((c) => c.name === 'XSRF-TOKEN');
  const xsrfToken = xsrf ? decodeURIComponent(xsrf.value) : '';

  return request.post(new URL(path, page.url()).toString(), {
    headers: { 'X-XSRF-TOKEN': xsrfToken, Accept: 'application/json' },
    multipart,
  });
}
