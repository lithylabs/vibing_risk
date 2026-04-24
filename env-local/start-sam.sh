#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
BACKEND_DIR="$REPO_ROOT/backend"
ENV_VARS_FILE="$(mktemp)"
trap 'rm -f "$ENV_VARS_FILE"' EXIT

export DYNAMODB_ENDPOINT="${DYNAMODB_ENDPOINT:-http://host.docker.internal:8000}"
export PLAYER_TABLE_NAME="${PLAYER_TABLE_NAME:-AlliesGameTable}"
export AWS_REGION="${AWS_REGION:-us-west-2}"
export DEBUG_PORT="${DEBUG_PORT:-5005}"

"$REPO_ROOT/gradlew" \
  --project-dir "$REPO_ROOT" \
  :backend:shadowJar

cat >"$ENV_VARS_FILE" <<EOF
{
  "GameServiceFunction": {
    "DYNAMODB_ENDPOINT": "$DYNAMODB_ENDPOINT",
    "PLAYER_TABLE_NAME": "$PLAYER_TABLE_NAME",
    "AWS_REGION": "$AWS_REGION"
  }
}
EOF

cd "$BACKEND_DIR"
sam local start-api \
  --debug-port "$DEBUG_PORT" \
  --template template.yaml \
  --env-vars "$ENV_VARS_FILE"
