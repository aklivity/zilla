#!/bin/sh
# Runs inside the compose stack as the `verify` service; see .github/test.sh.
set -x

FAIL_FAST=${FAIL_FAST:-1}

. /test-lib.sh

EXIT=0
ENDPOINT="http://zilla:7119/a2a"
WEATHER_AGENT="http://weather-agent:8080"
CLIENTS=/work/clients

echo "# Testing a2a.kafka.proxy"

check() {
  if [ "$1" -eq 0 ]
  then
    echo "✅ $2"
  else
    fail "$2"
  fi
}

BODY='{"jsonrpc":"2.0","id":1,"method":"SendMessage","params":{"message":{"messageId":"m-1","role":"ROLE_USER","parts":[{"text":"hello"}]}}}'

send() {
  # send <token> [body] -- prints the status line and the headers and body that follow
  curl -sS -i --max-time 30 -X POST "$ENDPOINT/weather" \
    -H 'content-type: application/json' -H 'accept: application/json' -H 'a2a-version: 1.0' \
    ${1:+-H "authorization: Bearer $1"} -d "${2:-$BODY}"
}

status_of() {
  echo "$1" | head -1 | cut -d' ' -f2
}

JWT=$(node "$CLIENTS/mint.mjs" "agents:weather")

# WHEN: a caller presents a valid token
# THEN: the request travels through Kafka to the agent and the completed task comes back
#       the same way; wait for both zilla instances to be consuming first
weather_ready() {
  OUTPUT=$(send "$JWT")
  [ "$(status_of "$OUTPUT")" = "200" ]
}
retry_until 10 3 weather_ready
echo "$OUTPUT"
[ "$(status_of "$OUTPUT")" = "200" ] && echo "$OUTPUT" | grep -q "TASK_STATE_COMPLETED" && echo "$OUTPUT" | grep -q "Partly cloudy"
check $? "a valid token returns a completed task from the weather agent through Kafka"

# WHEN: a caller presents no token, or a token that does not validate
# THEN: the edge rejects the request before anything is written to Kafka
OUTPUT=$(send "")
echo "$OUTPUT"
[ "$(status_of "$OUTPUT")" = "401" ]
check $? "a request with no token is rejected with 401"

OUTPUT=$(send "not-a-jwt")
echo "$OUTPUT"
[ "$(status_of "$OUTPUT")" = "401" ]
check $? "a request with a malformed token is rejected with 401"

# THEN: the agent recorded the caller's own JWT, which crossed Kafka in the zilla:credentials header,
#       and no call reached it without a credential
WEATHER_REQUESTS=$(curl -sS --max-time 10 "$WEATHER_AGENT/requests")
echo "WEATHER_REQUESTS=$WEATHER_REQUESTS"
echo "$WEATHER_REQUESTS" | grep -q "^SendMessage Bearer $JWT$"
check $? "the weather agent received the caller's own JWT after the Kafka round trip"

echo "$WEATHER_REQUESTS" | grep -v '^agent-card ' | grep -q " -$"
[ $? -ne 0 ]
check $? "no call reached the weather agent without a credential"

report_failures
exit $EXIT
