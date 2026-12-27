# QA Theme (brand color + Recently Viewed)

A storefront redesign + one additive feature, deployed entirely through
Bagisto's own supported extension points -- no Blade/package source is
forked or patched:

- **`custom.css`** -- overrides the `--color-navyBlue` Tailwind v4
  `@theme` token (confirmed against the compiled storefront CSS: both
  `.primary-button` and `.secondary-button` read it directly), recoloring
  every primary/secondary button sitewide to a deep forest green
  (`#1b4332`) with a single rule.
- **`recently-viewed.js`** -- a "Recently Viewed" product strip, built
  from `og:title`/`og:image` meta tags plus the `.final-price` element
  (Bagisto has no JSON-LD product schema to read instead, confirmed
  live), stored in `localStorage`, rendered just above the footer on
  every page that has one. Pure front-end, read-only, no new route.

Both files are pushed into Bagisto's own officially-supported
**Settings > Configuration > General > Content > Custom Scripts**
fields ("Custom CSS" / "Custom Javascript" -- confirmed live to run on
every storefront page), not overlaid as static files. Those fields are
stored in the `core_config` table (channel_code=`default`), not a file,
so a fresh container needs `php artisan qa:seed-theme` run once after
boot to pick them up -- `scripts/ci/bootstrap-bagisto.sh` does this
automatically. See `app/Console/Commands/QaSeedTheme.php` for the
seeding logic (an upsert, safe to re-run).

To change the theme or feature: edit the file here, then re-run
`scripts/ci/bootstrap-bagisto.sh` (or just `php artisan qa:seed-theme`
inside the container if the file is already deployed there).
