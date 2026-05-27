#!/usr/bin/env bash
set -euo pipefail

DELETE_EXISTING=false

while getopts ":d" opt; do
  case "$opt" in
    d) DELETE_EXISTING=true ;;
    *)
      echo "Usage: $0 [-d]" >&2
      exit 1
      ;;
  esac
done

PLAYER_TABLE_NAME="${PLAYER_TABLE_NAME:-VrPlayerTable}"
GAME_TABLE_NAME="${GAME_TABLE_NAME:-VrGameTable}"
GAME_ACTION_TABLE_NAME="${GAME_ACTION_TABLE_NAME:-VrGameActionTable}"
GAME_SETUP_TABLE_NAME="${GAME_SETUP_TABLE_NAME:-VrGameSetupTable}"
AI_MEMORY_TABLE_NAME="${AI_MEMORY_TABLE_NAME:-VrAiMemoryTable}"
ENDPOINT_URL="${DYNAMODB_ENDPOINT:-http://localhost:8000}"
AWS_REGION="${AWS_REGION:-us-west-2}"
export AWS_ACCESS_KEY_ID="${AWS_ACCESS_KEY_ID:-local}"
export AWS_SECRET_ACCESS_KEY="${AWS_SECRET_ACCESS_KEY:-local}"
export AWS_SESSION_TOKEN="${AWS_SESSION_TOKEN:-local}"

if ! command -v aws >/dev/null 2>&1; then
  echo "aws CLI is required to create local DynamoDB tables." >&2
  exit 1
fi

delete_table_if_exists() {
  local table_name="$1"

  if [[ "$DELETE_EXISTING" != "true" ]]; then
    return
  fi

  if aws dynamodb describe-table \
    --table-name "$table_name" \
    --endpoint-url "$ENDPOINT_URL" \
    --region "$AWS_REGION" >/dev/null 2>&1; then
    echo "Deleting table $table_name..."
    aws dynamodb delete-table \
      --table-name "$table_name" \
      --endpoint-url "$ENDPOINT_URL" \
      --region "$AWS_REGION" >/dev/null

    aws dynamodb wait table-not-exists \
      --table-name "$table_name" \
      --endpoint-url "$ENDPOINT_URL" \
      --region "$AWS_REGION"
  fi
}

create_player_table() {
  if [[ "$DELETE_EXISTING" != "true" ]] && aws dynamodb describe-table \
    --table-name "$PLAYER_TABLE_NAME" \
    --endpoint-url "$ENDPOINT_URL" \
    --region "$AWS_REGION" >/dev/null 2>&1; then
    echo "Table $PLAYER_TABLE_NAME already exists."
    return
  fi

  delete_table_if_exists "$PLAYER_TABLE_NAME"

  aws dynamodb create-table \
    --table-name "$PLAYER_TABLE_NAME" \
    --billing-mode PAY_PER_REQUEST \
    --attribute-definitions \
      AttributeName=pk,AttributeType=S \
      AttributeName=sk,AttributeType=S \
      AttributeName=gsi1pk,AttributeType=S \
      AttributeName=gsi1sk,AttributeType=S \
    --key-schema \
      AttributeName=pk,KeyType=HASH \
      AttributeName=sk,KeyType=RANGE \
    --global-secondary-indexes '[
      {
        "IndexName": "gsi1",
        "KeySchema": [
          { "AttributeName": "gsi1pk", "KeyType": "HASH" },
          { "AttributeName": "gsi1sk", "KeyType": "RANGE" }
        ],
        "Projection": {
          "ProjectionType": "ALL"
        }
      }
    ]' \
    --endpoint-url "$ENDPOINT_URL" \
    --region "$AWS_REGION"

  echo "Created table $PLAYER_TABLE_NAME at $ENDPOINT_URL."
}

create_game_table() {
  if [[ "$DELETE_EXISTING" != "true" ]] && aws dynamodb describe-table \
    --table-name "$GAME_TABLE_NAME" \
    --endpoint-url "$ENDPOINT_URL" \
    --region "$AWS_REGION" >/dev/null 2>&1; then
    echo "Table $GAME_TABLE_NAME already exists."
    return
  fi

  delete_table_if_exists "$GAME_TABLE_NAME"

  aws dynamodb create-table \
    --table-name "$GAME_TABLE_NAME" \
    --billing-mode PAY_PER_REQUEST \
    --attribute-definitions \
      AttributeName=gameId,AttributeType=S \
    --key-schema \
      AttributeName=gameId,KeyType=HASH \
    --endpoint-url "$ENDPOINT_URL" \
    --region "$AWS_REGION"

  echo "Created table $GAME_TABLE_NAME at $ENDPOINT_URL."
}

create_game_action_table() {
  if [[ "$DELETE_EXISTING" != "true" ]] && aws dynamodb describe-table \
    --table-name "$GAME_ACTION_TABLE_NAME" \
    --endpoint-url "$ENDPOINT_URL" \
    --region "$AWS_REGION" >/dev/null 2>&1; then
    echo "Table $GAME_ACTION_TABLE_NAME already exists."
    return
  fi

  delete_table_if_exists "$GAME_ACTION_TABLE_NAME"

  aws dynamodb create-table \
    --table-name "$GAME_ACTION_TABLE_NAME" \
    --billing-mode PAY_PER_REQUEST \
    --attribute-definitions \
      AttributeName=gameId,AttributeType=S \
      AttributeName=actionIndex,AttributeType=N \
    --key-schema \
      AttributeName=gameId,KeyType=HASH \
      AttributeName=actionIndex,KeyType=RANGE \
    --endpoint-url "$ENDPOINT_URL" \
    --region "$AWS_REGION"

  echo "Created table $GAME_ACTION_TABLE_NAME at $ENDPOINT_URL."
}

create_game_setup_table() {
  if [[ "$DELETE_EXISTING" != "true" ]] && aws dynamodb describe-table \
    --table-name "$GAME_SETUP_TABLE_NAME" \
    --endpoint-url "$ENDPOINT_URL" \
    --region "$AWS_REGION" >/dev/null 2>&1; then
    echo "Table $GAME_SETUP_TABLE_NAME already exists."
    return
  fi

  delete_table_if_exists "$GAME_SETUP_TABLE_NAME"

  aws dynamodb create-table \
    --table-name "$GAME_SETUP_TABLE_NAME" \
    --billing-mode PAY_PER_REQUEST \
    --attribute-definitions \
      AttributeName=setupId,AttributeType=S \
      AttributeName=status,AttributeType=S \
      AttributeName=createdAtEpochMillis,AttributeType=N \
    --key-schema \
      AttributeName=setupId,KeyType=HASH \
    --global-secondary-indexes '[
      {
        "IndexName": "statusCreatedAtIndex",
        "KeySchema": [
          { "AttributeName": "status", "KeyType": "HASH" },
          { "AttributeName": "createdAtEpochMillis", "KeyType": "RANGE" }
        ],
        "Projection": {
          "ProjectionType": "ALL"
        }
      }
    ]' \
    --endpoint-url "$ENDPOINT_URL" \
    --region "$AWS_REGION"

  echo "Created table $GAME_SETUP_TABLE_NAME at $ENDPOINT_URL."
}

create_ai_memory_table() {
  if [[ "$DELETE_EXISTING" != "true" ]] && aws dynamodb describe-table \
    --table-name "$AI_MEMORY_TABLE_NAME" \
    --endpoint-url "$ENDPOINT_URL" \
    --region "$AWS_REGION" >/dev/null 2>&1; then
    echo "Table $AI_MEMORY_TABLE_NAME already exists."
    return
  fi

  delete_table_if_exists "$AI_MEMORY_TABLE_NAME"

  aws dynamodb create-table \
    --table-name "$AI_MEMORY_TABLE_NAME" \
    --billing-mode PAY_PER_REQUEST \
    --attribute-definitions \
      AttributeName=memoryId,AttributeType=S \
      AttributeName=gameId,AttributeType=S \
      AttributeName=playerId,AttributeType=S \
    --key-schema \
      AttributeName=memoryId,KeyType=HASH \
    --global-secondary-indexes '[
      {
        "IndexName": "gamePlayerIndex",
        "KeySchema": [
          { "AttributeName": "gameId", "KeyType": "HASH" },
          { "AttributeName": "playerId", "KeyType": "RANGE" }
        ],
        "Projection": {
          "ProjectionType": "ALL"
        }
      }
    ]' \
    --endpoint-url "$ENDPOINT_URL" \
    --region "$AWS_REGION"

  echo "Created table $AI_MEMORY_TABLE_NAME at $ENDPOINT_URL."
}

create_player_table
create_game_table
create_game_action_table
create_game_setup_table
create_ai_memory_table
