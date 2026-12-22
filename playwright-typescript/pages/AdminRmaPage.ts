import { Page } from '@playwright/test';
import { postWithCsrf } from './CustomerRmaPage';

/** Bagisto's DefaultRMAStatusEnum values. */
export const RmaStatus = {
  PENDING: 1,
  ACCEPT: 2,
  AWAITING: 3,
  DISPATCHED_PACKAGE: 4,
  RECEIVED_PACKAGE: 5,
  SOLVED: 6,
  DECLINED: 7,
  ITEM_CANCELED: 8,
  CANCELED: 9,
} as const;

export class AdminRmaPage {
  constructor(private readonly page: Page) {}

  async open(rmaId: number) {
    await this.page.goto(`/admin/sales/rma/requests/view/${rmaId}`);
  }

  /**
   * Updates the RMA's status via its real backend endpoint. Accepting it
   * and then marking it Received Package is what Bagisto's own
   * OrderItemRepository::manageInventory()-adjacent refund logic (in
   * RequestController::handleReceivedPackage()) uses to create the refund
   * and close the order automatically -- there's no separate "process
   * refund" button to drive.
   */
  async updateStatus(rmaId: number, statusId: number) {
    const resp = await postWithCsrf(this.page.request, this.page, `/admin/sales/rma/requests/update-status/${rmaId}`, {
      rma_status_id: String(statusId),
    });

    if (resp.status() !== 200) {
      throw new Error(`RMA status update failed: ${resp.status()} ${await resp.text()}`);
    }
  }
}
