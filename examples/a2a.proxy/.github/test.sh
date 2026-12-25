#!/bin/sh
set -x

. "$(CDPATH= cd -- "$(dirname -- "$0")/../../.github" && pwd)/test-lib.sh"

EXIT=0

# GIVEN
ENDPOINT="http://localhost:7118/a2a"
WEBHOOK="http://localhost:7120"
echo \# Testing a2a.proxy/
echo ENDPOINT="$ENDPOINT"
echo

. "$(dirname -- "$0")/verify.sh"

report_failures
exit $EXIT
