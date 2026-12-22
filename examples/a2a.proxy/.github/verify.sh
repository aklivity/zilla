# shellcheck shell=sh
# Assertions for a2a.proxy. Sourced by test.sh, which provides ENDPOINT, WEBHOOKS, TRAVEL and the test-lib helpers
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
  STREAMS=$4

  retry_until 10 2 card "$SLUG"
  echo "$OUTPUT"
  echo "$OUTPUT" | grep -q "\"name\":\"$NAME\""
  check $? "agent card for $SLUG is served by $NAME"

  OUTPUT=$(call "$SLUG" SendMessage '{"message":{"messageId":"m-1","role":"ROLE_USER","parts":[{"text":"hello"}]}}')
  echo "$OUTPUT"
  echo "$OUTPUT" | grep -q "TASK_STATE_COMPLETED" && echo "$OUTPUT" | grep -q "$REPLY"
  check $? "blocking SendMessage to $SLUG returns a completed task"

  if [ "$STREAMS" = "streams" ]
  then
    OUTPUT=$(stream "$SLUG" hello)
    echo "$OUTPUT"
    echo "$OUTPUT" | grep -q "TASK_STATE_SUBMITTED" && echo "$OUTPUT" | grep -q "artifactUpdate" &&
      echo "$OUTPUT" | grep -q "TASK_STATE_COMPLETED"
    check $? "SendStreamingMessage to $SLUG streams task events through to completion"
  fi
}

verify_agent weather "Weather Agent" "Partly cloudy" streams
verify_agent travel "Travel Agent" "Flight AK101" blocking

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

task_id() {
  echo "$OUTPUT" | sed -E 's/.*"task":\{"id":"([^"]*)".*/\1/'
}

work() {
  # work <slug> <text>
  call "$1" SendMessage '{"message":{"messageId":"m-5","role":"ROLE_USER","parts":[{"text":"work: '"$2"'"}]}}'
}

register() {
  # register <slug> <task> <config> <webhook> <token>
  call "$1" CreateTaskPushNotificationConfig '{"taskId":"'"$2"'","configId":"'"$3"'","config":{"url":"http://webhook-receiver:8080/hooks/'"$4"'","token":"'"$5"'"}}'
}

delivered() {
  OUTPUT=$(curl -sS --max-time 5 "$WEBHOOKS/requests") && echo "$OUTPUT" | grep -q -- "$1"
}

await_delivery() {
  retry_until 20 1 delivered "$1"
  echo "$OUTPUT"
  echo "$OUTPUT" | grep -q -- "$1"
}

agent_configs() {
  OUTPUT=$(curl -sS --max-time 5 "$TRAVEL/configs") && echo "$OUTPUT" | grep -q -- "$1"
}

curl -sS -X DELETE "$WEBHOOKS/requests"

# Streaming agent: the gateway owns a SubscribeToTask to the agent and delivers what it streams
OUTPUT=$(work weather "push to a webhook")
TASK_ID=$(task_id)
echo TASK_ID="$TASK_ID"

OUTPUT=$(register weather "$TASK_ID" c-1 weather tok-w)
echo "$OUTPUT"
echo "$OUTPUT" | grep -q '"id":"c-1"' && echo "$OUTPUT" | grep -q '"token":"tok-w"'
check $? "CreateTaskPushNotificationConfig registers a webhook for a working task"

await_delivery "/hooks/weather token=tok-w authorization=- .*TASK_STATE_WORKING"
check $? "the webhook receives the current task with the registered token"

OUTPUT=$(call weather GetTaskPushNotificationConfig '{"taskId":"'"$TASK_ID"'","id":"c-1"}')
echo "$OUTPUT"
echo "$OUTPUT" | grep -q '"id":"c-1"'
check $? "GetTaskPushNotificationConfig returns the config"

OUTPUT=$(register weather "$TASK_ID" c-2 weather tok-x)
echo "$OUTPUT" | grep -q '"id":"c-2"'
check $? "a second config is registered for the same task"

OUTPUT=$(call weather ListTaskPushNotificationConfigs '{"taskId":"'"$TASK_ID"'"}')
echo "$OUTPUT"
echo "$OUTPUT" | grep -q '"id":"c-1"' && echo "$OUTPUT" | grep -q '"id":"c-2"'
check $? "ListTaskPushNotificationConfigs lists both configs"

OUTPUT=$(call weather DeleteTaskPushNotificationConfig '{"taskId":"'"$TASK_ID"'","id":"c-2"}')
echo "$OUTPUT"
echo "$OUTPUT" | grep -q '"result":null'
check $? "DeleteTaskPushNotificationConfig removes a config"

OUTPUT=$(call weather GetTaskPushNotificationConfig '{"taskId":"'"$TASK_ID"'","id":"c-2"}')
echo "$OUTPUT"
echo "$OUTPUT" | grep -q '"error"'
check $? "the deleted config is no longer found"

call weather CancelTask '{"id":"'"$TASK_ID"'"}' > /dev/null
await_delivery "/hooks/weather token=tok-w authorization=- .*TASK_STATE_CANCELED"
check $? "the webhook receives the final state when the task is canceled"

OUTPUT=$(curl -sS "$WEBHOOKS/requests")
! echo "$OUTPUT" | grep -q "tok-x"
check $? "the deleted config receives nothing"

OUTPUT=$(call weather ListTaskPushNotificationConfigs '{"taskId":"'"$TASK_ID"'"}')
echo "$OUTPUT"
echo "$OUTPUT" | grep -q '"configs":\[\]'
check $? "the configs of an ended task are removed"

# Inline configuration on SendMessage
OUTPUT=$(call weather SendMessage '{"message":{"messageId":"m-6","role":"ROLE_USER","parts":[{"text":"work: inline"}]},"configuration":{"taskPushNotificationConfig":{"url":"http://webhook-receiver:8080/hooks/inline","token":"tok-i"}}}')
echo "$OUTPUT"
TASK_ID=$(task_id)
echo "$OUTPUT" | grep -q "TASK_STATE_WORKING" && ! echo "$OUTPUT" | grep -q "tok-i"
check $? "SendMessage with an inline config returns the task without the config"

await_delivery "/hooks/inline token=tok-i authorization=- .*TASK_STATE_WORKING"
check $? "the inline config delivers the task to the webhook"

# A task that has already ended: the final state is delivered once
OUTPUT=$(call weather SendMessage '{"message":{"messageId":"m-7","role":"ROLE_USER","parts":[{"text":"hello"}]},"configuration":{"taskPushNotificationConfig":{"url":"http://webhook-receiver:8080/hooks/final","token":"tok-f"}}}')
echo "$OUTPUT" | grep -q "TASK_STATE_COMPLETED"
check $? "SendMessage completes the task in its reply"

await_delivery "/hooks/final token=tok-f authorization=- {\"task\":.*TASK_STATE_COMPLETED"
check $? "the final state of an already ended task is delivered to the webhook"

# push.allow
OUTPUT=$(call weather CreateTaskPushNotificationConfig '{"taskId":"'"$TASK_ID"'","configId":"c-3","config":{"url":"http://evil.example.com/hook"}}')
echo "$OUTPUT"
echo "$OUTPUT" | grep -q '"code":-32602'
check $? "a webhook outside push.allow is rejected"

OUTPUT=$(call weather SendMessage '{"message":{"messageId":"m-8","role":"ROLE_USER","parts":[{"text":"hello"}]},"configuration":{"taskPushNotificationConfig":{"url":"http://evil.example.com/hook"}}}')
echo "$OUTPUT"
echo "$OUTPUT" | grep -q '"code":-32602'
check $? "an inline webhook outside push.allow is rejected before the agent is called"

call weather CancelTask '{"id":"'"$TASK_ID"'"}' > /dev/null

# Non-streaming agent: the gateway registers its own callback with the agent
OUTPUT=$(work travel "carrier")
TASK_ID=$(task_id)
echo TASK_ID="$TASK_ID"

OUTPUT=$(register travel "$TASK_ID" c-4 travel tok-t)
echo "$OUTPUT"
echo "$OUTPUT" | grep -q '"id":"c-4"'
check $? "CreateTaskPushNotificationConfig registers a webhook for a task of a non-streaming agent"

retry_until 20 1 agent_configs "^$TASK_ID "
echo "$OUTPUT"
echo "$OUTPUT" | grep -q "^$TASK_ID .* http://zilla.examples.dev:7118/push/travel/"
check $? "the agent holds a config that calls back to the gateway, not the webhook"

CALLBACK=$(echo "$OUTPUT" | grep "^$TASK_ID " | awk '{print $3}')
CALLBACK_ID=${CALLBACK##*/}
CALLBACK_TOKEN=$(echo "$OUTPUT" | grep "^$TASK_ID " | awk '{print $4}')
echo CALLBACK_ID="$CALLBACK_ID"
! echo "$OUTPUT" | grep -q "tok-t"
check $? "the agent is given the gateway's own token, not the registered one"

BODY='{"statusUpdate":{"taskId":"'"$TASK_ID"'","contextId":"c","status":{"state":"TASK_STATE_WORKING"}}}'

STATUS=$(curl -sS -o /dev/null -w '%{http_code}' -X POST "http://localhost:7118/push/travel/$CALLBACK_ID" \
  -H 'content-type: application/a2a+json' -d "$BODY")
echo STATUS="$STATUS"
[ "$STATUS" = "401" ]
check $? "a callback without x-a2a-notification-token is rejected with 401"

STATUS=$(curl -sS -o /dev/null -w '%{http_code}' -X POST "http://localhost:7118/push/travel/$CALLBACK_ID" \
  -H 'content-type: application/a2a+json' -H 'x-a2a-notification-token: wrong' -d "$BODY")
echo STATUS="$STATUS"
[ "$STATUS" = "401" ]
check $? "a callback with the wrong token is rejected with 401"

STATUS=$(curl -sS -o /dev/null -w '%{http_code}' -X POST "http://localhost:7118/push/travel/unknown" \
  -H 'content-type: application/a2a+json' -H "x-a2a-notification-token: $CALLBACK_TOKEN" -d "$BODY")
echo STATUS="$STATUS"
[ "$STATUS" = "404" ]
check $? "a callback for an unknown id is not found"

curl -sS -X DELETE "$WEBHOOKS/requests"

call travel CancelTask '{"id":"'"$TASK_ID"'"}' > /dev/null
await_delivery "/hooks/travel token=tok-t authorization=- .*TASK_STATE_CANCELED"
check $? "the agent's callback reaches the webhook with the registered token"

OUTPUT=$(curl -sS "$TRAVEL/deliveries")
echo "$OUTPUT"
echo "$OUTPUT" | grep -q "/push/travel/$CALLBACK_ID 202"
check $? "the gateway accepted the agent's callback"

OUTPUT=$(work travel "delete")
TASK_ID=$(task_id)
register travel "$TASK_ID" c-5 travel tok-d > /dev/null
retry_until 20 1 agent_configs "^$TASK_ID "
OUTPUT=$(call travel DeleteTaskPushNotificationConfig '{"taskId":"'"$TASK_ID"'","id":"c-5"}')
echo "$OUTPUT" | grep -q '"result":null'
check $? "DeleteTaskPushNotificationConfig removes the config of a non-streaming agent's task"

gone() {
  OUTPUT=$(curl -sS --max-time 5 "$TRAVEL/configs") && ! echo "$OUTPUT" | grep -q "^$TASK_ID "
}
retry_until 20 1 gone
gone
check $? "the config the gateway registered with the agent is removed"

OUTPUT=$(call travel SendMessage '{"message":{"messageId":"m-9","role":"ROLE_USER","parts":[{"text":"hello"}]},"configuration":{"taskPushNotificationConfig":{"url":"http://webhook-receiver:8080/hooks/final-travel","token":"tok-ft"}}}')
echo "$OUTPUT" | grep -q "TASK_STATE_COMPLETED"
check $? "SendMessage to the non-streaming agent completes the task in its reply"

await_delivery "/hooks/final-travel token=tok-ft authorization=- {\"task\":.*TASK_STATE_COMPLETED"
check $? "the final state of an already ended task of a non-streaming agent is delivered to the webhook"
