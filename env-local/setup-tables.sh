#!/usr/bin/env bash
set -euo pipefail

TABLE_NAME="${PLAYER_TABLE_NAME:-AlliesGameTable}"
ENDPOINT_URL="${DYNAMODB_ENDPOINT:-http://localhost:8000}"
AWS_REGION="${AWS_REGION:-us-west-2}"

if ! command -v aws >/dev/null 2>&1; then
  echo "aws CLI is required to create local DynamoDB tables." >&2
  exit 1
fi

if aws dynamodb describe-table \
  --table-name "$TABLE_NAME" \
  --endpoint-url "$ENDPOINT_URL" \
  --region "$AWS_REGION" >/dev/null 2>&1; then
  echo "Table $TABLE_NAME already exists."
  exit 0
fi

aws dynamodb create-table \
  --table-name "$TABLE_NAME" \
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

echo "Created table $TABLE_NAME at $ENDPOINT_URL."
