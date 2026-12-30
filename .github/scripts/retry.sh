#!/bin/bash
# Runs a command until it succeeds, waiting longer after each failure, so a
# transient registry error does not fail a release.
#
#   retry.sh <command> [<arg>...]
#
# RETRY_ATTEMPTS sets the number of attempts (default 5) and RETRY_DELAY the
# seconds added to the wait after each failed attempt (default 30).

set -uo pipefail

attempts="${RETRY_ATTEMPTS:-5}"
delay="${RETRY_DELAY:-30}"

for (( attempt = 1; ; attempt++ ))
do
    "$@"
    status=$?
    [[ $status -eq 0 ]] && break
    if (( attempt >= attempts ))
    then
        echo "::error::failed after $attempt attempts: $*"
        break
    fi
    echo "::warning::attempt $attempt of $attempts failed, retrying in $(( attempt * delay ))s: $*"
    sleep $(( attempt * delay ))
done

exit $status
