<?php

namespace App\Console\Commands;

use Illuminate\Console\Command;
use Webkul\Core\Models\CoreConfig;

/**
 * Seeds the storefront's "Custom CSS" / "Custom Javascript" fields
 * (Settings > Configuration > General > Content > Custom Scripts) from
 * the real source files this project tracks under
 * docker/bagisto-addons/resources/qa-theme/ -- these two fields are
 * stored in the core_config table (channel_code=default), not a file, so
 * a fresh container needs this run once after boot to pick up the brand
 * color and the Recently Viewed feature. Safe to re-run: upsert keyed by
 * (code, channel_code).
 */
class QaSeedTheme extends Command
{
    protected $signature = 'qa:seed-theme';

    protected $description = 'Seed the storefront custom CSS/JS (brand color + Recently Viewed feature)';

    public function handle(): int
    {
        $this->seed(
            'general.content.custom_scripts.custom_css',
            __DIR__.'/../../../resources/qa-theme/custom.css'
        );

        $this->seed(
            'general.content.custom_scripts.custom_javascript',
            __DIR__.'/../../../resources/qa-theme/recently-viewed.js'
        );

        $this->info('QA theme (custom CSS + Recently Viewed JS) seeded.');

        return self::SUCCESS;
    }

    protected function seed(string $code, string $path): void
    {
        CoreConfig::updateOrCreate(
            ['code' => $code, 'channel_code' => 'default', 'locale_code' => null],
            ['value' => file_get_contents($path)]
        );

        $this->line("Set config: {$code}");
    }
}
