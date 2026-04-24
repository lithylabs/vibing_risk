#!/usr/bin/env bash
set -euo pipefail

PLAYER_TABLE_NAME="${PLAYER_TABLE_NAME:-AlliesPlayerTable}"
GAME_TABLE_NAME="${GAME_TABLE_NAME:-AlliesGameTable}"
GAME_STEP_TABLE_NAME="${GAME_STEP_TABLE_NAME:-AlliesGameStepTable}"
ENDPOINT_URL="${DYNAMODB_ENDPOINT:-http://localhost:8000}"
AWS_REGION="${AWS_REGION:-us-west-2}"

if ! command -v aws >/dev/null 2>&1; then
  echo "aws CLI is required to create local DynamoDB tables." >&2
  exit 1
fi

create_player_table() {
  if aws dynamodb describe-table \
    --table-name "$PLAYER_TABLE_NAME" \
    --endpoint-url "$ENDPOINT_URL" \
    --region "$AWS_REGION" >/dev/null 2>&1; then
    echo "Table $PLAYER_TABLE_NAME already exists."
    return
  fi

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
  if aws dynamodb describe-table \
    --table-name "$GAME_TABLE_NAME" \
    --endpoint-url "$ENDPOINT_URL" \
    --region "$AWS_REGION" >/dev/null 2>&1; then
    echo "Table $GAME_TABLE_NAME already exists."
    return
  fi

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

create_game_step_table() {
  if aws dynamodb describe-table \
    --table-name "$GAME_STEP_TABLE_NAME" \
    --endpoint-url "$ENDPOINT_URL" \
    --region "$AWS_REGION" >/dev/null 2>&1; then
    echo "Table $GAME_STEP_TABLE_NAME already exists."
    return
  fi

  aws dynamodb create-table \
    --table-name "$GAME_STEP_TABLE_NAME" \
    --billing-mode PAY_PER_REQUEST \
    --attribute-definitions \
      AttributeName=gameId,AttributeType=S \
      AttributeName=actionIndex,AttributeType=N \
    --key-schema \
      AttributeName=gameId,KeyType=HASH \
      AttributeName=actionIndex,KeyType=RANGE \
    --endpoint-url "$ENDPOINT_URL" \
    --region "$AWS_REGION"

  echo "Created table $GAME_STEP_TABLE_NAME at $ENDPOINT_URL."
}

create_player_table
create_game_table
create_game_step_table
