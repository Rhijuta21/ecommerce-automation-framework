#!/usr/bin/env bash
# Deploys the QA addons (docker/bagisto-addons/) into the running
# bagisto-app container and makes them active: the QA Test Gateway, plus
# the storefront brand color/Recently Viewed feature (seeded into the
# core_config table, since Bagisto's "Custom CSS"/"Custom Javascript"
# fields live in the database, not a file). Safe to re-run any time the
# addon source changes.
#
# Two container quirks this script works around, both discovered the hard
# way while building this addon -- see docs/interview-preparation/ for the
# full story:
#
#   1. A directory created with `docker exec mkdir -p` can be reaped by the
#      time a *separate* `docker cp` call reaches it a moment later (some
#      startup/health routine in this image resets parts of app/ shortly
#      after boot). Rerunning mkdir immediately before each cp -- not once
#      up front -- avoids the race.
#   2. PHP-FPM's opcache does not reliably pick up changed/new files even
#      with opcache.validate_timestamps=On and config/route cache cleared.
#      Only a php-fpm worker restart guarantees the new code is live.
set -euo pipefail

CONTAINER="${BAGISTO_CONTAINER:-bagisto-app}"
ADDON_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/../../docker/bagisto-addons" && pwd)"

# `docker cp host:dest` container paths (after the colon) are left alone by
# Git Bash's path conversion. A bare absolute path passed on its own -- like
# the `-w` working-dir flag below -- is not, so it needs the extra leading
# slash that tells Git Bash's MSYS layer to leave this one argument as-is.
APP_ROOT="//var/www/bagisto"

deploy_file() {
  local src="$1" dest_dir="$2" dest_file="$3"
  docker exec "$CONTAINER" mkdir -p "$dest_dir"
  docker cp "$ADDON_DIR/$src" "$CONTAINER:$dest_dir/$dest_file"
}

echo "Deploying QA Test Gateway addon into $CONTAINER..."

deploy_file "app/Payment/TestGateway.php" "$APP_ROOT/app/Payment" "TestGateway.php"
deploy_file "app/Http/Controllers/TestGatewayController.php" "$APP_ROOT/app/Http/Controllers" "TestGatewayController.php"
deploy_file "resources/views/test-gateway/pay.blade.php" "$APP_ROOT/resources/views/test-gateway" "pay.blade.php"
deploy_file "routes/test-gateway.php" "$APP_ROOT/routes" "test-gateway.php"
deploy_file "app/Providers/AppServiceProvider.php" "$APP_ROOT/app/Providers" "AppServiceProvider.php"
deploy_file "app/Console/Commands/QaSeedTestData.php" "$APP_ROOT/app/Console/Commands" "QaSeedTestData.php"
deploy_file "app/Console/Commands/QaSeedTheme.php" "$APP_ROOT/app/Console/Commands" "QaSeedTheme.php"
deploy_file "resources/qa-theme/custom.css" "$APP_ROOT/resources/qa-theme" "custom.css"
deploy_file "resources/qa-theme/recently-viewed.js" "$APP_ROOT/resources/qa-theme" "recently-viewed.js"

echo "Clearing Laravel caches..."
docker exec -w "$APP_ROOT" "$CONTAINER" php artisan config:clear
docker exec -w "$APP_ROOT" "$CONTAINER" php artisan route:clear
docker exec -w "$APP_ROOT" "$CONTAINER" php artisan cache:clear

echo "Restarting php-fpm to force opcache to pick up the new code..."
docker exec "$CONTAINER" supervisorctl restart php-fpm

echo "Verifying the route registered..."
docker exec -w "$APP_ROOT" "$CONTAINER" php artisan route:list --name=qa.test-gateway

echo "Seeding QA test data (coupon + low-stock product)..."
docker exec -w "$APP_ROOT" "$CONTAINER" php artisan qa:seed-test-data

echo "Seeding QA theme (brand color + Recently Viewed feature)..."
docker exec -w "$APP_ROOT" "$CONTAINER" php artisan qa:seed-theme

echo "QA Test Gateway addon deployed."
