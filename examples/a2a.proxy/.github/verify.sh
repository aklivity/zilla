# shellcheck shell=sh
# Assertions for a2a.proxy. Sourced by test.sh, which provides ENDPOINT and the test-lib helpers
# (retry_until, fail).

check() {
  if [ "$1" -eq 0 ]
  then
    echo "✅ $2"
  else
    fail "$2"
  fi
}

rpc() {
  # rpc <slug> <accept> <body>
  curl -sS --no-buffer --max-time 20 -X POST "$ENDPOINT/$1" \
    -H 'content-type: application/json' -H "accept: $2" -H 'a2a-version: 1.0' -d "$3"
}

call() {
  # call <slug> <method> <params>
  rpc "$1" application/json '{"jsonrpc":"2.0","id":1,"method":"'"$2"'","params":'"$3"'}'
}

stream() {
  # stream <slug> <text>
  rpc "$1" text/event-stream '{"jsonrpc":"2.0","id":1,"method":"SendStreamingMessage","params":{"message":{"messageId":"m-2","role":"ROLE_USER","parts":[{"text":"'"$2"'"}]}}}'
}

card() {
  OUTPUT=$(curl -sS --max-time 10 -f "$ENDPOINT/$1/.well-known/agent-card.json")
}

verify_agent() {
  SLUG=$1
  NAME=$2
  REPLY=$3

  retry_until 10 2 card "$SLUG"
  echo "$OUTPUT"
  echo "$OUTPUT" | grep -q "\"name\":\"$NAME\""
  check $? "agent card for $SLUG is served by $NAME"

  OUTPUT=$(call "$SLUG" SendMessage '{"message":{"messageId":"m-1","role":"ROLE_USER","parts":[{"text":"hello"}]}}')
  echo "$OUTPUT"
  echo "$OUTPUT" | grep -q "TASK_STATE_COMPLETED" && echo "$OUTPUT" | grep -q "$REPLY"
  check $? "blocking SendMessage to $SLUG returns a completed task"

  OUTPUT=$(stream "$SLUG" hello)
  echo "$OUTPUT"
  echo "$OUTPUT" | grep -q "TASK_STATE_SUBMITTED" && echo "$OUTPUT" | grep -q "artifactUpdate" &&
    echo "$OUTPUT" | grep -q "TASK_STATE_COMPLETED"
  check $? "SendStreamingMessage to $SLUG streams task events through to completion"
}

verify_agent weather "Weather Agent" "Partly cloudy"
verify_agent travel "Travel Agent" "Flight AK101"

OUTPUT=$(call weather SendMessage '{"message":{"messageId":"m-3","role":"ROLE_USER","parts":[{"text":"work: long running"}]}}')
echo "$OUTPUT"
TASK_ID=$(echo "$OUTPUT" | sed -E 's/.*"task":\{"id":"([^"]*)".*/\1/')
echo TASK_ID="$TASK_ID"
echo "$OUTPUT" | grep -q "TASK_STATE_WORKING"
check $? "SendMessage starts a working task"

OUTPUT=$(call weather GetTask '{"id":"'"$TASK_ID"'"}')
echo "$OUTPUT"
echo "$OUTPUT" | grep -q "\"id\":\"$TASK_ID\"" && echo "$OUTPUT" | grep -q "TASK_STATE_WORKING"
check $? "GetTask returns the working task"

OUTPUT=$(call weather CancelTask '{"id":"'"$TASK_ID"'"}')
echo "$OUTPUT"
echo "$OUTPUT" | grep -q "TASK_STATE_CANCELED"
check $? "CancelTask cancels the task"

OUTPUT=$(call weather GetTask '{"id":"'"$TASK_ID"'"}')
echo "$OUTPUT"
echo "$OUTPUT" | grep -q "TASK_STATE_CANCELED"
check $? "GetTask reports the task as canceled"

STATUS=$(curl -sS -o /dev/null -w '%{http_code}' -X POST "$ENDPOINT/unknown" \
  -H 'content-type: application/json' -H 'accept: application/json' -H 'a2a-version: 1.0' \
  -d '{"jsonrpc":"2.0","id":1,"method":"SendMessage","params":{"message":{"messageId":"m-4","role":"ROLE_USER","parts":[{"text":"hello"}]}}}')
echo STATUS="$STATUS"
[ "$STATUS" = "404" ]
check $? "an unknown agent slug is rejected with 404"

STATUS=$(curl -sS -o /dev/null -w '%{http_code}' "$ENDPOINT/unknown/.well-known/agent-card.json")
echo STATUS="$STATUS"
[ "$STATUS" = "404" ]
check $? "the agent card of an unknown slug is not found"
