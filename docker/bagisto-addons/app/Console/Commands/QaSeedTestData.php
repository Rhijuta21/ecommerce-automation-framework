<?php

namespace App\Console\Commands;

use Illuminate\Console\Command;
use Illuminate\Support\Facades\Event;
use Webkul\CartRule\Repositories\CartRuleRepository;
use Webkul\Product\Repositories\ProductInventoryRepository;
use Webkul\Product\Repositories\ProductRepository;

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

    public function handle(
        CartRuleRepository $cartRuleRepository,
        ProductRepository $productRepository,
        ProductInventoryRepository $productInventoryRepository
    ): int {
        $this->seedCoupon($cartRuleRepository);
        $this->seedLowStockProduct($productRepository, $productInventoryRepository);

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
}
