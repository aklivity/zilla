#!/bin/sh
# Runs inside the compose stack as the `verify` service; see .github/test.sh.
set -x

FAIL_FAST=${FAIL_FAST:-1}

. /test-lib.sh

EXIT=0
ENDPOINT="http://zilla:7119/a2a"
WEATHER_AGENT="http://weather-agent:8080"
TRAVEL_AGENT="http://travel-agent:8080"
CLIENTS=/work/clients

echo "# Testing a2a.proxy.jwt"

check() {
  if [ "$1" -eq 0 ]
  then
    echo "✅ $2"
  else
    fail "$2"
  fi
}

mint() {
  node "$CLIENTS/mint.mjs" "$1"
}

BODY='{"jsonrpc":"2.0","id":1,"method":"SendMessage","params":{"message":{"messageId":"m-1","role":"ROLE_USER","parts":[{"text":"hello"}]}}}'

send() {
  # send <slug> <token> [body] -- prints the status line and the headers and body that follow
  curl -sS -i --max-time 20 -X POST "$ENDPOINT/$1" \
    -H 'content-type: application/json' -H 'accept: application/json' -H 'a2a-version: 1.0' \
    ${2:+-H "authorization: Bearer $2"} -d "${3:-$BODY}"
}

card() {
  # card <slug> <token>
  curl -sS -i --max-time 10 "$ENDPOINT/$1/.well-known/agent-card.json" ${2:+-H "authorization: Bearer $2"}
}

status_of() {
  echo "$1" | head -1 | cut -d' ' -f2
}

JWT_WEATHER=$(mint "agents:weather")
JWT_TRAVEL=$(mint "agents:travel")
JWT_BOTH=$(mint "agents:weather agents:travel")
JWT_NO_SCOPE=$(mint "profile")

# WHEN: a caller presents the token scoped to the weather agent
# THEN: the weather agent answers; wait for the gateway to come up first
weather_ready() {
  OUTPUT=$(send weather "$JWT_WEATHER")
  [ "$(status_of "$OUTPUT")" = "200" ]
}
retry_until 10 3 weather_ready
echo "$OUTPUT"
[ "$(status_of "$OUTPUT")" = "200" ] && echo "$OUTPUT" | grep -q "TASK_STATE_COMPLETED" && echo "$OUTPUT" | grep -q "Partly cloudy"
check $? "a token scoped to agents:weather reaches the weather agent"

# WHEN: the same token is presented to the travel agent
# THEN: the gateway rejects it before the agent sees the request
OUTPUT=$(send travel "$JWT_WEATHER")
echo "$OUTPUT"
[ "$(status_of "$OUTPUT")" = "403" ] && echo "$OUTPUT" | grep -qi '^www-authenticate: Bearer'
check $? "a token scoped to agents:weather is rejected on the travel agent"

# WHEN: a token scoped to the travel agent is presented to each agent
# THEN: it reaches travel only
OUTPUT=$(send travel "$JWT_TRAVEL")
echo "$OUTPUT"
[ "$(status_of "$OUTPUT")" = "200" ] && echo "$OUTPUT" | grep -q "Flight AK101"
check $? "a token scoped to agents:travel reaches the travel agent"

OUTPUT=$(send weather "$JWT_TRAVEL")
echo "$OUTPUT"
[ "$(status_of "$OUTPUT")" = "403" ]
check $? "a token scoped to agents:travel is rejected on the weather agent"

# WHEN: a token carries a valid signature but none of the agent scopes
# THEN: authentication alone grants nothing
OUTPUT=$(send weather "$JWT_NO_SCOPE")
echo "$OUTPUT"
[ "$(status_of "$OUTPUT")" = "403" ]
check $? "a valid token without an agent scope is rejected"

# WHEN: a token holds both agent scopes
# THEN: both agents answer
OUTPUT=$(send weather "$JWT_BOTH")
echo "$OUTPUT"
[ "$(status_of "$OUTPUT")" = "200" ] && echo "$OUTPUT" | grep -q "Partly cloudy"
check $? "a token with both scopes reaches the weather agent"

OUTPUT=$(send travel "$JWT_BOTH")
echo "$OUTPUT"
[ "$(status_of "$OUTPUT")" = "200" ] && echo "$OUTPUT" | grep -q "Flight AK101"
check $? "a token with both scopes reaches the travel agent"

# WHEN: a caller presents no token, or a token that does not validate
OUTPUT=$(send weather "")
echo "$OUTPUT"
[ "$(status_of "$OUTPUT")" = "401" ] && echo "$OUTPUT" | grep -qiE '^www-authenticate: Bearer realm="a2a"[[:space:]]*$'
check $? "a request with no token is answered with 401 and a bare Bearer challenge"

OUTPUT=$(send weather "not-a-jwt")
echo "$OUTPUT"
[ "$(status_of "$OUTPUT")" = "401" ]
check $? "a request with a malformed token is rejected with 401"

# WHEN: the streaming method is called with and without a token
OUTPUT=$(curl -sS -i --no-buffer --max-time 20 -X POST "$ENDPOINT/weather" \
  -H 'content-type: application/json' -H 'accept: text/event-stream' -H 'a2a-version: 1.0' \
  -H "authorization: Bearer $JWT_WEATHER" \
  -d '{"jsonrpc":"2.0","id":1,"method":"SendStreamingMessage","params":{"message":{"messageId":"m-2","role":"ROLE_USER","parts":[{"text":"hello"}]}}}')
echo "$OUTPUT"
[ "$(status_of "$OUTPUT")" = "200" ] && echo "$OUTPUT" | grep -q "TASK_STATE_SUBMITTED" && echo "$OUTPUT" | grep -q "TASK_STATE_COMPLETED"
check $? "SendStreamingMessage with a scoped token streams through to completion"

# WHEN: GetTask and CancelTask carry the scoped token
OUTPUT=$(send weather "$JWT_WEATHER" '{"jsonrpc":"2.0","id":1,"method":"SendMessage","params":{"message":{"messageId":"m-3","role":"ROLE_USER","parts":[{"text":"work: long running"}]}}}')
echo "$OUTPUT"
TASK_ID=$(echo "$OUTPUT" | sed -E 's/.*"task":\{"id":"([^"]*)".*/\1/' | tail -1)
echo TASK_ID="$TASK_ID"
echo "$OUTPUT" | grep -q "TASK_STATE_WORKING"
check $? "SendMessage with a scoped token starts a working task"

OUTPUT=$(send weather "$JWT_WEATHER" '{"jsonrpc":"2.0","id":1,"method":"GetTask","params":{"id":"'"$TASK_ID"'"}}')
echo "$OUTPUT"
echo "$OUTPUT" | grep -q "\"id\":\"$TASK_ID\"" && echo "$OUTPUT" | grep -q "TASK_STATE_WORKING"
check $? "GetTask with a scoped token returns the working task"

OUTPUT=$(send weather "$JWT_WEATHER" '{"jsonrpc":"2.0","id":1,"method":"CancelTask","params":{"id":"'"$TASK_ID"'"}}')
echo "$OUTPUT"
echo "$OUTPUT" | grep -q "TASK_STATE_CANCELED"
check $? "CancelTask with a scoped token cancels the task"

# WHEN: the agent card is read without a token and with the wrong scope
OUTPUT=$(card weather "")
echo "$OUTPUT"
[ "$(status_of "$OUTPUT")" = "403" ]
check $? "the agent card of a guarded agent is not served without a token (403)"

OUTPUT=$(card travel "$JWT_WEATHER")
echo "$OUTPUT"
[ "$(status_of "$OUTPUT")" = "403" ]
check $? "a token scoped to agents:weather cannot read the travel agent card (403)"

OUTPUT=$(card weather "$JWT_WEATHER")
echo "$OUTPUT"
[ "$(status_of "$OUTPUT")" = "200" ] && echo "$OUTPUT" | grep -q '"name":"Weather Agent"'
check $? "the agent card is served with a scoped token"

# WHEN: the calls above have reached the agents through the guarded clients
# THEN: each agent recorded the caller's own JWT as its Authorization header, and
#       never received a call from a token without its scope or from a caller with no token
WEATHER_REQUESTS=$(curl -sS --max-time 10 "$WEATHER_AGENT/requests")
TRAVEL_REQUESTS=$(curl -sS --max-time 10 "$TRAVEL_AGENT/requests")
echo "WEATHER_REQUESTS=$WEATHER_REQUESTS"
echo "TRAVEL_REQUESTS=$TRAVEL_REQUESTS"

echo "$WEATHER_REQUESTS" | grep -q "^SendMessage Bearer $JWT_WEATHER$" &&
  echo "$WEATHER_REQUESTS" | grep -q "^SendStreamingMessage Bearer $JWT_WEATHER$" &&
  echo "$WEATHER_REQUESTS" | grep -q "^GetTask Bearer $JWT_WEATHER$" &&
  echo "$WEATHER_REQUESTS" | grep -q "^CancelTask Bearer $JWT_WEATHER$"
check $? "the weather agent received the caller's own JWT on SendMessage, SendStreamingMessage, GetTask and CancelTask"

echo "$TRAVEL_REQUESTS" | grep -q "^SendMessage Bearer $JWT_TRAVEL$"
check $? "the travel agent received the caller's own JWT"

RPC_REQUESTS=$(printf '%s\n%s\n' "$WEATHER_REQUESTS" "$TRAVEL_REQUESTS" | grep -v '^agent-card ')
! echo "$WEATHER_REQUESTS" | grep -q "$JWT_TRAVEL" && ! echo "$WEATHER_REQUESTS" | grep -q "$JWT_NO_SCOPE" &&
  ! echo "$TRAVEL_REQUESTS" | grep -q "$JWT_NO_SCOPE" && ! echo "$TRAVEL_REQUESTS" | grep -q "$JWT_WEATHER$" &&
  ! echo "$RPC_REQUESTS" | grep -q " -$"
check $? "rejected calls never reached an agent, and no call reached one without a credential"

report_failures
exit $EXIT
