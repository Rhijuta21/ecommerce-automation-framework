#!/usr/bin/env bash
# bootstrap-bagisto.sh's php-fpm restart (needed to pick up the deployed
# addon) invalidates Laravel's compiled view/route cache -- the next real
# request to each distinct route pays a one-time compile cost, the same
# way Odoo's own asset bundler does on its first post-restart request.
# wait-for-bagisto.sh only confirms the homepage responds, which doesn't
# touch the product-details/cart/checkout controllers the test suite
# actually exercises first -- so without this, the FIRST workflow to hit
# one of those routes in a run eats its compile time inside the test's own
# timeout budget instead of here, which is what caused workflowA/F to
# intermittently time out on fresh CI runners.
#
# Pinging the real customer-facing routes each workflow starts from is
# deliberate; the API doesn't share the same view-cache entries.
set -euo pipefail

BASE_URL="${1:-http://localhost:8080}"

ROUTES=(
  "/"
  "/101-inch-android-tablet-with-octa-core-processor-64gb-storage"
  "/smart-fitness-watch-with-heart-rate-monitor-activity-tracking"
  "/checkout/cart"
  "/checkout/onepage"
)

echo "Warming up Bagisto's compiled-view cache..."

for route in "${ROUTES[@]}"; do
  code=$(curl --silent --location --output /dev/null --write-out "%{http_code}" --max-time 60 "$BASE_URL$route" || echo "000")
  echo "  $route -> $code"
done

echo "Warm-up complete."
