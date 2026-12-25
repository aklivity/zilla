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

# push notifications
card weather
echo "$OUTPUT"
echo "$OUTPUT" | grep -q '"pushNotifications":true'
check $? "the weather agent card advertises push notifications"

card travel
echo "$OUTPUT"
echo "$OUTPUT" | grep -q '"pushNotifications":true'
test $? -ne 0
check $? "the travel agent card does not advertise push notifications"

OUTPUT=$(call weather SendMessage '{"message":{"messageId":"m-5","role":"ROLE_USER","parts":[{"text":"notify: forecast"}]},"configuration":{"taskPushNotificationConfig":{"url":"http://webhook:8080/hook","token":"tok-inline"}}}')
echo "$OUTPUT"
INLINE_TASK_ID=$(echo "$OUTPUT" | sed -E 's/.*"task":\{"id":"([^"]*)".*/\1/')
echo INLINE_TASK_ID="$INLINE_TASK_ID"
echo "$OUTPUT" | grep -q "TASK_STATE_WORKING"
check $? "SendMessage with an inline push configuration starts a working task"

completed_pushed() {
  RECEIVED=$(curl -sS --max-time 5 "$WEBHOOK/received")
  echo "$RECEIVED" | grep "^tok-inline " | grep "\"taskId\":\"$INLINE_TASK_ID\"" | grep -q "TASK_STATE_COMPLETED"
}
retry_until 10 1 completed_pushed
echo "$RECEIVED"
completed_pushed
check $? "the webhook receives the completed state of the task with the registered token"

OUTPUT=$(call weather SendMessage '{"message":{"messageId":"m-6","role":"ROLE_USER","parts":[{"text":"work: long running"}]}}')
echo "$OUTPUT"
PUSH_TASK_ID=$(echo "$OUTPUT" | sed -E 's/.*"task":\{"id":"([^"]*)".*/\1/')
echo PUSH_TASK_ID="$PUSH_TASK_ID"

OUTPUT=$(call weather CreateTaskPushNotificationConfig '{"taskId":"'"$PUSH_TASK_ID"'","configId":"c-1","config":{"url":"http://webhook:8080/hook","token":"tok-created"}}')
echo "$OUTPUT"
echo "$OUTPUT" | grep -q '"id":"c-1"' && echo "$OUTPUT" | grep -q "\"taskId\":\"$PUSH_TASK_ID\""
check $? "CreateTaskPushNotificationConfig registers a webhook for the working task"

OUTPUT=$(call weather GetTaskPushNotificationConfig '{"taskId":"'"$PUSH_TASK_ID"'","id":"c-1"}')
echo "$OUTPUT"
echo "$OUTPUT" | grep -q '"id":"c-1"' && echo "$OUTPUT" | grep -q '"token":"tok-created"'
check $? "GetTaskPushNotificationConfig returns the registered webhook"

OUTPUT=$(call weather ListTaskPushNotificationConfigs '{"taskId":"'"$PUSH_TASK_ID"'"}')
echo "$OUTPUT"
echo "$OUTPUT" | grep -q '"id":"c-1"'
check $? "ListTaskPushNotificationConfigs lists the registered webhook"

OUTPUT=$(call weather CreateTaskPushNotificationConfig '{"taskId":"'"$PUSH_TASK_ID"'","configId":"c-2","config":{"url":"http://webhook:8080/hook","token":"tok-deleted"}}')
echo "$OUTPUT"
echo "$OUTPUT" | grep -q '"id":"c-2"'
check $? "CreateTaskPushNotificationConfig registers a second webhook for the working task"

OUTPUT=$(call weather DeleteTaskPushNotificationConfig '{"taskId":"'"$PUSH_TASK_ID"'","id":"c-2"}')
echo "$OUTPUT"
echo "$OUTPUT" | grep -q '"result":null'
check $? "DeleteTaskPushNotificationConfig removes the second webhook"

OUTPUT=$(call weather ListTaskPushNotificationConfigs '{"taskId":"'"$PUSH_TASK_ID"'"}')
echo "$OUTPUT"
echo "$OUTPUT" | grep -q '"id":"c-2"'
[ $? -ne 0 ] && echo "$OUTPUT" | grep -q '"id":"c-1"'
check $? "the deleted webhook is no longer listed while the first remains"

OUTPUT=$(call weather CancelTask '{"id":"'"$PUSH_TASK_ID"'"}')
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

OUTPUT=$(call travel SendMessage '{"message":{"messageId":"m-7","role":"ROLE_USER","parts":[{"text":"hello"}]},"configuration":{"taskPushNotificationConfig":{"url":"http://webhook:8080/hook","token":"tok-travel"}}}')
echo "$OUTPUT"
echo "$OUTPUT" | grep -q '"code":-32003'
check $? "an inline push configuration is refused for an agent without push notifications"
