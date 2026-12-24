import { Page } from '@playwright/test';
import { postWithCsrf } from './CustomerRmaPage';

/**
 * The admin Cart Rule "create" form's Conditions section is a dynamic
 * add-row builder (click "Add Condition", pick an attribute, which reveals
 * its own operator/value fields) -- functionally the same kind of
 * progressive-disclosure Vue form as the RMA request modal (see
 * CustomerRmaPage's class comment). This submits straight to the same
 * backend endpoint (POST .../cart-rules/create) the form's own submit
 * uses, for the same reason: API-level action, UI/DB-level proof.
 */
export class AdminCartRulePage {
  constructor(private readonly page: Page) {}

  async createCoupon(params: {
    name: string;
    couponCode: string;
    actionType: 'by_percent' | 'by_fixed' | 'cart_fixed';
    discountAmount: number;
    minSubtotal?: number;
    usagePerCustomer?: number;
  }): Promise<void> {
    const fields: Record<string, string> = {
      name: params.name,
      description: `QA automation coupon (${params.actionType}, min subtotal ${params.minSubtotal ?? 'none'}).`,
      coupon_type: '1',
      use_auto_generation: '0',
      coupon_code: params.couponCode,
      uses_per_coupon: '0',
      usage_per_customer: String(params.usagePerCustomer ?? 1),
      condition_type: '1',
      action_type: params.actionType,
      discount_amount: String(params.discountAmount),
      discount_quantity: '0',
      discount_step: '0',
      apply_to_shipping: '0',
      free_shipping: '0',
      end_other_rules: '0',
      'channels[]': '1',
      'customer_groups[]': '2',
      status: '1',
    };

    if (params.minSubtotal != null) {
      fields['conditions[0][attribute]'] = 'cart|base_sub_total';
      fields['conditions[0][attribute_type]'] = 'price';
      fields['conditions[0][operator]'] = '>=';
      fields['conditions[0][value]'] = String(params.minSubtotal);
    }

    // A plain fetch()/APIRequestContext POST isn't flagged by Laravel's
    // $request->ajax() (that checks for the X-Requested-With header axios
    // adds automatically, which this doesn't), so a successful submit
    // redirects to the cart rules index page instead of returning the JSON
    // success message the real AJAX submit gets -- harmless here since the
    // DB row is the actual thing being checked (by coupon code, via the
    // database-validation layer), not the response body.
    await postWithCsrf(this.page.request, this.page, '/admin/marketing/promotions/cart-rules/create', fields);
  }
}
