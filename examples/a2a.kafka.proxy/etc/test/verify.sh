#!/bin/sh
# Runs inside the compose stack as the `verify` service; see .github/test.sh.
set -x

FAIL_FAST=${FAIL_FAST:-1}

. /test-lib.sh

EXIT=0
ENDPOINT="http://zilla:7119/a2a"
WEBHOOK="http://webhook:8080"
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

call() {
  # call <token> <method> <params>
  send "$1" '{"jsonrpc":"2.0","id":1,"method":"'"$2"'","params":'"$3"'}'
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

# WHEN: a caller sends a message with an inline push configuration
# THEN: the push registration travels through Kafka, the task starts working, and the webhook
#       receives the completed state of the task with the registered token
OUTPUT=$(call "$JWT" SendMessage '{"message":{"messageId":"m-5","role":"ROLE_USER","parts":[{"text":"notify: forecast"}]},"configuration":{"taskPushNotificationConfig":{"url":"http://webhook:8080/hook","token":"tok-inline"}}}')
echo "$OUTPUT"
INLINE_TASK_ID=$(echo "$OUTPUT" | sed -E 's/.*"task":\{"id":"([^"]*)".*/\1/' | tail -1)
echo INLINE_TASK_ID="$INLINE_TASK_ID"
[ "$(status_of "$OUTPUT")" = "200" ] && echo "$OUTPUT" | grep -q "TASK_STATE_WORKING"
check $? "SendMessage with an inline push configuration starts a working task through Kafka"

completed_pushed() {
  RECEIVED=$(curl -sS --max-time 5 "$WEBHOOK/received")
  echo "$RECEIVED" | grep "^tok-inline " | grep "\"taskId\":\"$INLINE_TASK_ID\"" | grep -q "TASK_STATE_COMPLETED"
}
retry_until 10 1 completed_pushed
echo "$RECEIVED"
completed_pushed
check $? "the webhook receives the completed state of the task with the registered token"

# WHEN: a push configuration is created, read, listed and deleted for a working task
# THEN: each operation is carried over Kafka to the agent and answered
OUTPUT=$(call "$JWT" SendMessage '{"message":{"messageId":"m-6","role":"ROLE_USER","parts":[{"text":"work: long running"}]}}')
echo "$OUTPUT"
PUSH_TASK_ID=$(echo "$OUTPUT" | sed -E 's/.*"task":\{"id":"([^"]*)".*/\1/' | tail -1)
echo PUSH_TASK_ID="$PUSH_TASK_ID"

OUTPUT=$(call "$JWT" CreateTaskPushNotificationConfig '{"taskId":"'"$PUSH_TASK_ID"'","configId":"c-1","config":{"url":"http://webhook:8080/hook","token":"tok-created"}}')
echo "$OUTPUT"
[ "$(status_of "$OUTPUT")" = "200" ] && echo "$OUTPUT" | grep -q '"id":"c-1"' && echo "$OUTPUT" | grep -q "\"taskId\":\"$PUSH_TASK_ID\""
check $? "CreateTaskPushNotificationConfig registers a webhook for the working task through Kafka"

OUTPUT=$(call "$JWT" GetTaskPushNotificationConfig '{"taskId":"'"$PUSH_TASK_ID"'","id":"c-1"}')
echo "$OUTPUT"
echo "$OUTPUT" | grep -q '"id":"c-1"' && echo "$OUTPUT" | grep -q '"token":"tok-created"'
check $? "GetTaskPushNotificationConfig returns the registered webhook through Kafka"

OUTPUT=$(call "$JWT" ListTaskPushNotificationConfigs '{"taskId":"'"$PUSH_TASK_ID"'"}')
echo "$OUTPUT"
echo "$OUTPUT" | grep -q '"id":"c-1"'
check $? "ListTaskPushNotificationConfigs lists the registered webhook through Kafka"

OUTPUT=$(call "$JWT" CreateTaskPushNotificationConfig '{"taskId":"'"$PUSH_TASK_ID"'","configId":"c-2","config":{"url":"http://webhook:8080/hook","token":"tok-deleted"}}')
echo "$OUTPUT"
echo "$OUTPUT" | grep -q '"id":"c-2"'
check $? "CreateTaskPushNotificationConfig registers a second webhook through Kafka"

OUTPUT=$(call "$JWT" DeleteTaskPushNotificationConfig '{"taskId":"'"$PUSH_TASK_ID"'","id":"c-2"}')
echo "$OUTPUT"
echo "$OUTPUT" | grep -q '"result":null'
check $? "DeleteTaskPushNotificationConfig removes the second webhook through Kafka"

OUTPUT=$(call "$JWT" ListTaskPushNotificationConfigs '{"taskId":"'"$PUSH_TASK_ID"'"}')
echo "$OUTPUT"
echo "$OUTPUT" | grep -q '"id":"c-2"'
[ $? -ne 0 ] && echo "$OUTPUT" | grep -q '"id":"c-1"'
check $? "the deleted webhook is no longer listed while the first remains"

# WHEN: the task is canceled
# THEN: the webhook receives the canceled state with the token registered for it
OUTPUT=$(call "$JWT" CancelTask '{"id":"'"$PUSH_TASK_ID"'"}')
echo "$OUTPUT"
echo "$OUTPUT" | grep -q "TASK_STATE_CANCELED"
check $? "CancelTask cancels the task with a registered webhook"

canceled_pushed() {
  RECEIVED=$(curl -sS --max-time 5 "$WEBHOOK/received")
  echo "$RECEIVED" | grep "^tok-created " | grep "\"taskId\":\"$PUSH_TASK_ID\"" | grep -q "TASK_STATE_CANCELED"
}
retry_until 10 1 canceled_pushed
echo "$RECEIVED"
canceled_pushed
check $? "the webhook receives the canceled state of the task with the registered token"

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
