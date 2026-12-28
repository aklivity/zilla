#!/bin/sh
set -x

SCRIPT_DIR=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)

. "$SCRIPT_DIR/../../.github/test-lib.sh"

EXIT=0

cd "$SCRIPT_DIR/.." || exit 1

# GIVEN
ENDPOINT="http://localhost:7118/a2a"
echo \# Testing a2a.proxy/
echo ENDPOINT="$ENDPOINT"
echo

. "$SCRIPT_DIR/verify.sh"

report_failures
exit $EXIT
