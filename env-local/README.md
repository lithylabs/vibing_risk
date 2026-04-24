# Local Development

## DynamoDB Local

For local backend testing, DynamoDB Local is available through Docker Compose:

```bash
docker compose up dynamodb
```

This starts DynamoDB Local on:

- `http://localhost:8000`

The container uses a named Docker volume so local data persists across restarts.

## Setup Tables

After DynamoDB Local is running, create the required tables with:

```bash
./setup-tables.sh
```

This currently creates:

- `AlliesPlayerTable`
- `AlliesGameTable`
- `AlliesGameStepTable`
- `AlliesGameSetupTable`

## Start SAM

Build the backend jar and start the local SAM API with:

```bash
./start-sam.sh
```

This script sets local defaults for:

- `DYNAMODB_ENDPOINT=http://host.docker.internal:8000`
- `PLAYER_TABLE_NAME=AlliesPlayerTable`
- `GAME_TABLE_NAME=AlliesGameTable`
- `GAME_STEP_TABLE_NAME=AlliesGameStepTable`
- `GAME_SETUP_TABLE_NAME=AlliesGameSetupTable`
- `AWS_REGION=us-west-2`

To start SAM with a debugger attached, set:

- `DEBUG_PORT=5005`
