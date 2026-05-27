#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
DIST_DIR="$REPO_ROOT/composeApp/build/dist/wasmJs/productionExecutable"
BUCKET="vibingrisk"
PROFILE="vibingrisk"
S3_URL="s3://$BUCKET"

"$REPO_ROOT/gradlew" \
  --project-dir "$REPO_ROOT" \
  :composeApp:wasmJsBrowserDistribution

aws s3 sync "$DIST_DIR" "$S3_URL" \
  --profile "$PROFILE" \
  --delete \
  --exclude "*.map" \
  --exclude "*.wasm" \
  --exclude "index.html" \
  --cache-control "public,max-age=31536000,immutable"

aws s3 cp "$DIST_DIR" "$S3_URL" \
  --profile "$PROFILE" \
  --recursive \
  --exclude "*" \
  --include "*.wasm" \
  --content-type "application/wasm" \
  --cache-control "public,max-age=31536000,immutable"

aws s3 cp "$DIST_DIR/index.html" "$S3_URL/index.html" \
  --profile "$PROFILE" \
  --content-type "text/html" \
  --cache-control "no-cache"
