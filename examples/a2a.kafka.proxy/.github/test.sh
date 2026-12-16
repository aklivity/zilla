#!/bin/sh
set -x

docker compose run --rm verify && exec docker compose run --rm verify-kafka
