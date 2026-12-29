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

subscribe() {
  # subscribe <slug> <task> <seconds> -- streams the subscription and then disconnects
  curl -sS --no-buffer --max-time "$3" -X POST "$ENDPOINT/$1" \
    -H 'content-type: application/json' -H 'accept: text/event-stream' -H 'a2a-version: 1.0' \
    -d '{"jsonrpc":"2.0","id":1,"method":"SubscribeToTask","params":{"id":"'"$2"'"}}'
}

agent_logged() {
  # agent_logged <service> <text>
  docker compose logs --no-log-prefix "$1" 2>&1 | grep -q "$2"
}

received() {
  docker compose exec -T webhook wget -qO- http://127.0.0.1:8080/received
}

deliveries() {
  # deliveries <task> -- number of notifications the webhook holds for the task
  received | grep -o "\"taskId\":\"$1\"" | wc -l
}

delivered() {
  # delivered <slug> <task> <state> [token] -- a notification for the task in that state arrived with the token
  OUTPUT=$(received)
  echo "$OUTPUT" | grep -q "\"path\":\"/hooks/$1\",\"token\":\"${4:-$1-secret}\",\"body\":{\"statusUpdate\":{\"taskId\":\"$2\",[^}]*\"state\":\"TASK_STATE_$3\""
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

verify_task() {
  SLUG=$1

  OUTPUT=$(call "$SLUG" SendMessage '{"message":{"messageId":"m-3","role":"ROLE_USER","parts":[{"text":"work: long running"}]}}')
  echo "$OUTPUT"
  TASK_ID=$(echo "$OUTPUT" | sed -E 's/.*"task":\{"id":"([^"]*)".*/\1/')
  echo TASK_ID="$TASK_ID"
  echo "$OUTPUT" | grep -q "TASK_STATE_WORKING"
  check $? "SendMessage to $SLUG starts a working task"

  OUTPUT=$(call "$SLUG" GetTask '{"id":"'"$TASK_ID"'"}')
  echo "$OUTPUT"
  echo "$OUTPUT" | grep -q "\"id\":\"$TASK_ID\"" && echo "$OUTPUT" | grep -q "TASK_STATE_WORKING"
  check $? "GetTask returns the working $SLUG task"

  OUTPUT=$(subscribe "$SLUG" "$TASK_ID" 3)
  echo "$OUTPUT"
  echo "$OUTPUT" | grep -q "\"task\":{\"id\":\"$TASK_ID\"" && echo "$OUTPUT" | grep -q "\"statusUpdate\".*progress"
  check $? "SubscribeToTask streams the current $SLUG task and its progress"

  retry_until 10 1 agent_logged "$SLUG-agent" "subscription to $TASK_ID closed by the caller"
  check $? "the $SLUG agent sees the subscription closed when the caller disconnects"

  OUTPUT=$(call "$SLUG" GetTask '{"id":"'"$TASK_ID"'"}')
  echo "$OUTPUT"
  echo "$OUTPUT" | grep -q "TASK_STATE_WORKING"
  check $? "the $SLUG task is still working after the subscriber disconnected"

  OUTPUT=$(call "$SLUG" CancelTask '{"id":"'"$TASK_ID"'"}')
  echo "$OUTPUT"
  echo "$OUTPUT" | grep -q "TASK_STATE_CANCELED"
  check $? "CancelTask cancels the $SLUG task"

  OUTPUT=$(call "$SLUG" GetTask '{"id":"'"$TASK_ID"'"}')
  echo "$OUTPUT"
  echo "$OUTPUT" | grep -q "TASK_STATE_CANCELED"
  check $? "GetTask reports the $SLUG task as canceled"

  OUTPUT=$(subscribe "$SLUG" "$TASK_ID" 3)
  echo "$OUTPUT"
  echo "$OUTPUT" | grep -q '"error"'
  check $? "SubscribeToTask on the canceled $SLUG task is refused"
}

verify_push() {
  SLUG=$1
  WEBHOOK="http://webhook:8080/hooks/$SLUG"

  OUTPUT=$(call "$SLUG" SendMessage '{"message":{"messageId":"m-5","role":"ROLE_USER","parts":[{"text":"work: push"}]}}')
  TASK_ID=$(echo "$OUTPUT" | sed -E 's/.*"task":\{"id":"([^"]*)".*/\1/')
  echo TASK_ID="$TASK_ID"

  OUTPUT=$(call "$SLUG" CreateTaskPushNotificationConfig \
    '{"taskId":"'"$TASK_ID"'","configId":"hook-1","config":{"url":"'"$WEBHOOK"'","token":"'"$SLUG"'-secret"}}')
  echo "$OUTPUT"
  echo "$OUTPUT" | grep -q "\"url\":\"$WEBHOOK\"" && ! echo "$OUTPUT" | grep -q '"error"'
  check $? "CreateTaskPushNotificationConfig registers the $SLUG webhook"

  retry_until 15 1 delivered "$SLUG" "$TASK_ID" WORKING
  echo "$OUTPUT"
  check $? "the webhook receives the $SLUG task progress with the registration token"

  PUSH_ID=$(docker compose logs --no-log-prefix "$SLUG-agent" 2>&1 | sed -n "s/^push $TASK_ID \([0-9a-f]*\) -> .*/\1/p" | head -1)
  echo PUSH_ID="$PUSH_ID"
  OUTPUT=$(docker compose exec -T "$SLUG-agent" wget -S -qO- --header 'x-a2a-notification-token: wrong' \
    --post-data '{}' "http://zilla:7128/push/$SLUG/$PUSH_ID" 2>&1)
  echo "$OUTPUT"
  [ -n "$PUSH_ID" ] && echo "$OUTPUT" | grep -q "404"
  check $? "a push callback with the wrong notification token is rejected with 404"

  OUTPUT=$(call "$SLUG" DeleteTaskPushNotificationConfig '{"taskId":"'"$TASK_ID"'","id":"hook-1"}')
  echo "$OUTPUT"
  ! echo "$OUTPUT" | grep -q '"error"'
  check $? "DeleteTaskPushNotificationConfig removes the $SLUG webhook"

  sleep 1
  BEFORE=$(deliveries "$TASK_ID")
  sleep 3
  AFTER=$(deliveries "$TASK_ID")
  echo BEFORE="$BEFORE" AFTER="$AFTER"
  [ "$BEFORE" -gt 0 ] && [ "$BEFORE" -eq "$AFTER" ]
  check $? "the webhook receives nothing more for the $SLUG task after the delete"

  call "$SLUG" CancelTask '{"id":"'"$TASK_ID"'"}' > /dev/null

  OUTPUT=$(call "$SLUG" SendMessage '{"message":{"messageId":"m-6","role":"ROLE_USER","parts":[{"text":"work: inline push"}]},"configuration":{"taskPushNotificationConfig":{"id":"hook-2","url":"'"$WEBHOOK"'","token":"'"$SLUG"'-inline"}}}')
  echo "$OUTPUT"
  TASK_ID=$(echo "$OUTPUT" | sed -E 's/.*"task":\{"id":"([^"]*)".*/\1/')
  echo TASK_ID="$TASK_ID"

  retry_until 15 1 delivered "$SLUG" "$TASK_ID" WORKING "$SLUG-inline"
  check $? "a push config sent inline with SendMessage delivers the $SLUG task progress"

  call "$SLUG" CancelTask '{"id":"'"$TASK_ID"'"}' > /dev/null
  retry_until 15 1 delivered "$SLUG" "$TASK_ID" CANCELED "$SLUG-inline"
  check $? "the webhook receives the terminal $SLUG task state"
}

verify_task weather
verify_task travel
verify_push weather
verify_push travel

OUTPUT=$(docker compose exec -T weather-agent wget -S -qO- --header 'x-a2a-notification-token: unknown' \
  --post-data '{}' http://zilla:7128/push/weather/unknown 2>&1)
echo "$OUTPUT"
echo "$OUTPUT" | grep -q "404"
check $? "a push callback for an unregistered id is rejected with 404"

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
