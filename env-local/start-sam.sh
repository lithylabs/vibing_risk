#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
BACKEND_DIR="$REPO_ROOT/backend"
ENV_VARS_FILE="$(mktemp)"
trap 'rm -f "$ENV_VARS_FILE"' EXIT
DEBUG_PORT_ARG=""

while [[ $# -gt 0 ]]; do
  case "$1" in
    -debug)
      if [[ $# -lt 2 ]]; then
        echo "Usage: $0 [-debug <port>]" >&2
        exit 1
      fi
      DEBUG_PORT_ARG="$2"
      shift 2
      ;;
    *)
      echo "Unknown argument: $1" >&2
      echo "Usage: $0 [-debug <port>]" >&2
      exit 1
      ;;
  esac
done

export DYNAMODB_ENDPOINT="${DYNAMODB_ENDPOINT:-http://host.docker.internal:8000}"
export PLAYER_TABLE_NAME="${PLAYER_TABLE_NAME:-VrPlayerTable}"
export GAME_TABLE_NAME="${GAME_TABLE_NAME:-VrGameTable}"
export GAME_ACTION_TABLE_NAME="${GAME_ACTION_TABLE_NAME:-VrGameActionTable}"
export GAME_SETUP_TABLE_NAME="${GAME_SETUP_TABLE_NAME:-VrGameSetupTable}"
export AI_MEMORY_TABLE_NAME="${AI_MEMORY_TABLE_NAME:-VrAiMemoryTable}"
export AWS_REGION="${AWS_REGION:-us-west-2}"

run_sam() {
  sam local start-api "$@" 2>&1 | sed -E \
    -e '/^Mounting .* inside runtime container[[:space:]]*$/d' \
    -e '/^SAM_CONTAINER_ID:/d' \
    -e '/^START RequestId:/d' \
    -e '/^Handling request requestId=.*Handling game service request:.*END RequestId:/d' \
    -e '/^END RequestId:/d' \
    -e '/^REPORT RequestId:/d' \
    -e '/^Invoking .* \(java21\)[[:space:]]*$/d' \
    -e '/^Using local image:/d'
}

"$REPO_ROOT/gradlew" \
  --project-dir "$REPO_ROOT" \
  :backend:lambdaBundle

cat >"$ENV_VARS_FILE" <<EOF
{
  "GameServiceFunction": {
    "DYNAMODB_ENDPOINT": "$DYNAMODB_ENDPOINT",
    "PLAYER_TABLE_NAME": "$PLAYER_TABLE_NAME",
    "GAME_TABLE_NAME": "$GAME_TABLE_NAME",
    "GAME_ACTION_TABLE_NAME": "$GAME_ACTION_TABLE_NAME",
    "GAME_SETUP_TABLE_NAME": "$GAME_SETUP_TABLE_NAME",
    "AI_MEMORY_TABLE_NAME": "$AI_MEMORY_TABLE_NAME",
    "AWS_REGION": "$AWS_REGION"
  }
}
EOF

cd "$BACKEND_DIR"
DEBUG_PORT="${DEBUG_PORT_ARG:-${DEBUG_PORT:-}}"
if [[ -n "$DEBUG_PORT" ]]; then
  run_sam \
    --debug-port "$DEBUG_PORT" \
    --template template.yaml \
    --env-vars "$ENV_VARS_FILE"
else
  run_sam \
    --template template.yaml \
    --env-vars "$ENV_VARS_FILE"
fi
