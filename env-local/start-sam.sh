#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
BACKEND_DIR="$REPO_ROOT/backend"
ENV_VARS_FILE="$(mktemp)"
trap 'rm -f "$ENV_VARS_FILE"' EXIT

export DYNAMODB_ENDPOINT="${DYNAMODB_ENDPOINT:-http://host.docker.internal:8000}"
export PLAYER_TABLE_NAME="${PLAYER_TABLE_NAME:-AlliesPlayerTable}"
export GAME_TABLE_NAME="${GAME_TABLE_NAME:-AlliesGameTable}"
export GAME_STEP_TABLE_NAME="${GAME_STEP_TABLE_NAME:-AlliesGameStepTable}"
export GAME_SETUP_TABLE_NAME="${GAME_SETUP_TABLE_NAME:-AlliesGameSetupTable}"
export AWS_REGION="${AWS_REGION:-us-west-2}"

"$REPO_ROOT/gradlew" \
  --project-dir "$REPO_ROOT" \
  :backend:lambdaBundle

cat >"$ENV_VARS_FILE" <<EOF
{
  "GameServiceFunction": {
    "DYNAMODB_ENDPOINT": "$DYNAMODB_ENDPOINT",
    "PLAYER_TABLE_NAME": "$PLAYER_TABLE_NAME",
    "GAME_TABLE_NAME": "$GAME_TABLE_NAME",
    "GAME_STEP_TABLE_NAME": "$GAME_STEP_TABLE_NAME",
    "GAME_SETUP_TABLE_NAME": "$GAME_SETUP_TABLE_NAME",
    "AWS_REGION": "$AWS_REGION"
  }
}
EOF

cd "$BACKEND_DIR"
if [[ -n "${DEBUG_PORT:-}" ]]; then
  sam local start-api \
    --debug-port "$DEBUG_PORT" \
    --template template.yaml \
    --env-vars "$ENV_VARS_FILE"
else
  sam local start-api \
    --template template.yaml \
    --env-vars "$ENV_VARS_FILE"
fi
