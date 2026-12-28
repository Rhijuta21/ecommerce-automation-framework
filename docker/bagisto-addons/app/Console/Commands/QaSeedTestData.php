<?php

namespace App\Console\Commands;

use Illuminate\Console\Command;
use Illuminate\Support\Facades\DB;
use Illuminate\Support\Facades\Event;
use Webkul\CartRule\Repositories\CartRuleRepository;
use Webkul\Product\Repositories\ProductInventoryRepository;
use Webkul\Product\Repositories\ProductRepository;
use Webkul\RMA\Repositories\RMARuleRepository;

/**
 * Seeds the fixed-identity test data the automation suite's workflows need
 * on top of Bagisto's own demo catalog -- a reusable coupon and a dedicated
 * low-stock product. Deliberately goes through the same repository/event
 * calls the admin UI itself uses (CartRuleRepository::create(),
 * ProductInventoryRepository::saveInventories() + the
 * catalog.product.update.after event), not raw SQL, so this behaves exactly
 * like data a human admin created by hand. Safe to re-run: every step is an
 * upsert keyed by a fixed code/SKU.
 */
class QaSeedTestData extends Command
{
    protected $signature = 'qa:seed-test-data';

    protected $description = 'Seed the QA coupon and low-stock product the automation workflows depend on';

    public const COUPON_CODE = 'QATESTCOUPON10';

    public const LOW_STOCK_SKU = 'el-fitness-watch';

    public const LOW_STOCK_QTY = 3;

    public const RETURNABLE_SKU = 'el-android-tablet';

    public function handle(
        CartRuleRepository $cartRuleRepository,
        ProductRepository $productRepository,
        ProductInventoryRepository $productInventoryRepository,
        RMARuleRepository $rmaRuleRepository
    ): int {
        $this->seedCoupon($cartRuleRepository);
        $this->seedLowStockProduct($productRepository, $productInventoryRepository);
        $this->seedRmaEligibility($productRepository, $rmaRuleRepository);
        $this->seedGuestCheckoutEligibility($productRepository);

        $this->info('QA test data seeded.');

        return self::SUCCESS;
    }

    protected function seedCoupon(CartRuleRepository $cartRuleRepository): void
    {
        $existing = $cartRuleRepository->findOneWhere(['name' => 'QA Automation Coupon']);

        if ($existing) {
            $this->line('Coupon already exists, skipping: '.self::COUPON_CODE);

            return;
        }

        $cartRuleRepository->create([
            'name' => 'QA Automation Coupon',
            'description' => 'Deterministic 10% coupon for the automation suite\'s Promotion and Coupon workflow.',
            'status' => 1,
            'channels' => [1],
            'customer_groups' => [1, 2],
            'coupon_type' => 1,
            'use_auto_generation' => 0,
            'coupon_code' => self::COUPON_CODE,
            'uses_per_coupon' => 0,
            'usage_per_customer' => 1,
            'condition_type' => 1,
            'conditions' => [],
            'action_type' => 'by_percent',
            'discount_amount' => 10,
            'discount_quantity' => 0,
            'discount_step' => 0,
            'apply_to_shipping' => 0,
            'free_shipping' => 0,
            'end_other_rules' => 0,
            'sort_order' => 0,
        ]);

        $this->info('Created coupon: '.self::COUPON_CODE);
    }

    protected function seedLowStockProduct(
        ProductRepository $productRepository,
        ProductInventoryRepository $productInventoryRepository
    ): void {
        $product = $productRepository->findOneByField('sku', self::LOW_STOCK_SKU);

        if (! $product) {
            $this->warn('Low-stock product SKU not found, skipping: '.self::LOW_STOCK_SKU);

            return;
        }

        $productInventoryRepository->saveInventories([
            'inventories' => [1 => self::LOW_STOCK_QTY],
        ], $product);

        Event::dispatch('catalog.product.update.after', $product);

        $this->info("Set {$product->sku} stock to ".self::LOW_STOCK_QTY);
    }

    /**
     * Makes Workflow C's (Return and Refund) product RMA-eligible.
     *
     * An order item only gets a usable rma_return_period -- and so only
     * ever appears in "my returnable orders" -- if, AT THE TIME the order
     * is placed, its product has allow_rma=1 and a rma_rule_id pointing to
     * an active rule (see OrderItemResource::resolveRmaReturnPeriod()).
     * Bagisto's demo catalog ships with neither set on any product, and
     * with no RMA rule at all, so every demo order is permanently
     * ineligible for RMA regardless of status or age. This has to run
     * before Workflow C places its order, not just before the return
     * request.
     */
    protected function seedRmaEligibility(ProductRepository $productRepository, RMARuleRepository $rmaRuleRepository): void
    {
        $rule = $rmaRuleRepository->findOneWhere(['name' => 'QA Automation Return Rule']);

        if (! $rule) {
            $rule = $rmaRuleRepository->create([
                'name' => 'QA Automation Return Rule',
                'description' => 'Deterministic return window for the automation suite\'s Return and Refund workflow.',
                'status' => 1,
                'return_period' => 365,
                'default' => 0,
            ]);

            $this->info('Created RMA rule: '.$rule->name);
        } else {
            $this->line('RMA rule already exists, skipping: '.$rule->name);
        }

        $product = $productRepository->findOneByField('sku', self::RETURNABLE_SKU);

        if (! $product) {
            $this->warn('Returnable product SKU not found, skipping: '.self::RETURNABLE_SKU);

            return;
        }

        // manage_stock is forced here, not merely preserved: this SKU is
        // also Workflow E's inventory-tracking target, and this exact
        // product previously got an explicit manage_stock=0 row written by
        // an earlier, buggier version of this script (see
        // currentBooleanAttributeValues()'s docblock) -- a stored override
        // that a plain "preserve whatever's already there" merge cannot
        // self-correct, since a real 0 and an accidental leftover 0 are
        // indistinguishable to that merge.
        $productRepository->update(array_merge($this->currentBooleanAttributeValues($product), [
            'url_key' => $product->url_key,
            'allow_rma' => 1,
            'rma_rule_id' => $rule->id,
            'manage_stock' => 1,
        ]), $product->id);

        $this->info("Enabled RMA on {$product->sku} via rule #{$rule->id}");
    }

    /**
     * Makes Workflow F's (Guest Checkout) product actually reachable by a
     * guest.
     *
     * Cart::requiresSignInToCheckout() forces sign-in whenever ANY cart
     * item's product has guest_checkout=0 -- a per-product attribute,
     * checked in addition to (not instead of) the global "Allow guest
     * checkout" admin setting. Bagisto's demo catalog ships with every
     * product defaulted to guest_checkout=0, so a guest is redirected to
     * /customer/login regardless of the global setting until this runs.
     * Same boolean-preserving merge as seedRmaEligibility(), for the same
     * reason -- see that method's comment.
     */
    protected function seedGuestCheckoutEligibility(ProductRepository $productRepository): void
    {
        $product = $productRepository->findOneByField('sku', self::RETURNABLE_SKU);

        if (! $product) {
            $this->warn('Guest-checkout product SKU not found, skipping: '.self::RETURNABLE_SKU);

            return;
        }

        $productRepository->update(array_merge($this->currentBooleanAttributeValues($product), [
            'url_key' => $product->url_key,
            'guest_checkout' => 1,
        ]), $product->id);

        $this->info("Enabled guest checkout on {$product->sku}");
    }

    /**
     * ProductRepository::update() mirrors a full form submission: any
     * boolean attribute NOT present in the payload is saved as false, the
     * same way an unchecked HTML checkbox submits nothing. A payload with
     * only the attribute(s) actually being changed silently unpublished
     * this product the first time this was hit (status and
     * visible_individually flipped false, 404-ing its page) and silently
     * disabled inventory tracking another time (manage_stock flipped
     * false, so placing an order stopped moving product_ordered_inventories
     * at all).
     *
     * Reading back product_attribute_values alone isn't enough to fix
     * this: a boolean attribute with no explicit override row at all
     * (relying on the attribute's own default_value, as manage_stock does
     * on this demo catalog's products) has nothing to pluck, so it was
     * still silently dropped from the merge -- and then zeroed by the
     * same full-form-submission behavior, which is how manage_stock kept
     * coming back false even after this method existed. Falling back to
     * each attribute's own default_value when no override row exists
     * closes that gap.
     */
    protected function currentBooleanAttributeValues($product): array
    {
        $attributes = DB::table('attributes')->where('type', 'boolean')->get(['id', 'code', 'default_value']);

        $overrides = DB::table('product_attribute_values')
            ->where('product_id', $product->id)
            ->whereIn('attribute_id', $attributes->pluck('id'))
            ->pluck('boolean_value', 'attribute_id');

        return $attributes
            ->mapWithKeys(fn ($attribute) => [
                $attribute->code => (int) ($overrides[$attribute->id] ?? $attribute->default_value ?? 0),
            ])
            ->all();
    }
}
