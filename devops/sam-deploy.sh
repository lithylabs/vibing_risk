#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
BACKEND_DIR="$REPO_ROOT/backend"

"$REPO_ROOT/gradlew" \
  --project-dir "$REPO_ROOT" \
  :backend:lambdaBundle

cd "$BACKEND_DIR"

sam validate --lint --template template.yaml

sam deploy --profile vibingrisk
