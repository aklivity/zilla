#!/bin/sh
# Runs inside the compose stack as the `verify` service; see .github/test.sh.
set -x

FAIL_FAST=${FAIL_FAST:-1}

. /test-lib.sh

EXIT=0
ENDPOINT="http://zilla:7119/a2a"
WEATHER_AGENT="http://weather-agent:8080"
WEBHOOK="http://webhook:8080"
CLIENTS=/work/clients
STATE=/state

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

call() {
  # call <method> <params> -- one JSON-RPC call to the weather agent with the caller's token
  curl -sS --max-time 30 -X POST "$ENDPOINT/weather" \
    -H "authorization: Bearer $JWT" \
    -H 'content-type: application/json' -H 'accept: application/json' -H 'a2a-version: 1.0' \
    -d '{"jsonrpc":"2.0","id":1,"method":"'"$1"'","params":'"$2"'}'
}

stream() {
  # stream <seconds> <method> <params> -- reads the event stream until it ends or the caller disconnects
  curl -sS --no-buffer --max-time "$1" -X POST "$ENDPOINT/weather" \
    -H "authorization: Bearer $JWT" \
    -H 'content-type: application/json' -H 'accept: text/event-stream' -H 'a2a-version: 1.0' \
    -d '{"jsonrpc":"2.0","id":1,"method":"'"$2"'","params":'"$3"'}'
}

task_of() {
  echo "$1" | sed -E 's/.*"task":\{"id":"([^"]*)".*/\1/'
}

message() {
  # message <text> [configuration] -- SendMessage params
  echo '{"message":{"messageId":"m-'"$$"'","role":"ROLE_USER","parts":[{"text":"'"$1"'"}]}'"${2:+,\"configuration\":$2}"'}'
}

received() {
  curl -sS --max-time 10 "$WEBHOOK/received"
}

deliveries() {
  # deliveries <task> -- number of notifications the webhook holds for the task
  received | grep -o "\"taskId\":\"$1\"" | wc -l
}

delivered() {
  # delivered <hook> <task> <state> <token> -- a notification for the task in that state arrived with the token
  OUTPUT=$(received)
  echo "$OUTPUT" | grep -q "\"path\":\"/hooks/$1\",\"token\":\"$4\",\"body\":{\"statusUpdate\":{\"taskId\":\"$2\",[^}]*\"state\":\"TASK_STATE_$3\""
}

agent_pushes() {
  # agent_pushes <task> -- number of callbacks the weather agent has made for the task
  curl -sS --max-time 10 "$WEATHER_AGENT/pushes" | grep -o "\"taskId\":\"$1\"" | wc -l
}

closed_by_caller() {
  curl -sS --max-time 10 "$WEATHER_AGENT/subscriptions" | grep -q "^$1 closed by the caller$"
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

# WHEN: the agent card is requested through the gateway
# THEN: the a2a proxy hydrated its cache over Kafka and serves the card the weather agent published
card() {
  OUTPUT=$(curl -sS --max-time 10 -f -H "authorization: Bearer $JWT" "$ENDPOINT/weather/.well-known/agent-card.json")
}
retry_until 10 3 card
echo "$OUTPUT"
echo "$OUTPUT" | grep -q '"name":"Weather Agent"'
check $? "the agent card is served from the proxy cache hydrated through Kafka"

# WHEN: a caller asks the discovery agent for an agent by keyword
# THEN: the proxy answers from the cards it holds, and the weather agent is found through Kafka
discover() {
  curl -sS --max-time 30 -X POST "$ENDPOINT/discovery" \
    -H "authorization: Bearer $JWT" \
    -H 'content-type: application/json' -H 'accept: application/json' -H 'a2a-version: 1.0' \
    -d '{"jsonrpc":"2.0","id":1,"method":"SendMessage","params":{"message":{"messageId":"m-1","role":"ROLE_USER","parts":[{"data":'"$1"'}]}}}'
}

OUTPUT=$(discover '{"query":"weather"}')
echo "$OUTPUT"
echo "$OUTPUT" | grep -q '"agent":"weather"' && echo "$OUTPUT" | grep -q '"name":"Weather Agent"'
check $? "a keyword query discovers the weather agent through Kafka"

OUTPUT=$(discover '{"query":"astronomy"}')
echo "$OUTPUT"
echo "$OUTPUT" | grep -q '"agents":\[\]'
check $? "a query no agent matches returns no agents"

# WHEN: the caller asks for the authenticated extended card
# THEN: the request crosses Kafka and the weather agent answers with its extended card
OUTPUT=$(call GetExtendedAgentCard '{}')
echo "$OUTPUT"
echo "$OUTPUT" | grep -q '"name":"Weather Agent"' && echo "$OUTPUT" | grep -q '"id":"forecast"' && ! echo "$OUTPUT" | grep -q '"error"'
check $? "GetExtendedAgentCard returns the extended card through Kafka"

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

# WHEN: the caller reads the task back and streams a message
# THEN: both work through Kafka, the stream to its end
OUTPUT=$(call SendMessage "$(message hello)")
TASK_ID=$(task_of "$OUTPUT")
OUTPUT=$(call GetTask '{"id":"'"$TASK_ID"'"}')
echo "$OUTPUT"
echo "$OUTPUT" | grep -q "\"id\":\"$TASK_ID\"" && echo "$OUTPUT" | grep -q "TASK_STATE_COMPLETED"
check $? "GetTask returns the completed task through Kafka"

OUTPUT=$(stream 30 SendStreamingMessage "$(message hello)")
STREAM_STATUS=$?
echo "$OUTPUT"
[ "$STREAM_STATUS" -eq 0 ] && echo "$OUTPUT" | grep -q "TASK_STATE_SUBMITTED" && echo "$OUTPUT" | grep -q "artifactUpdate" &&
  echo "$OUTPUT" | grep -q "Partly cloud" && echo "$OUTPUT" | grep -q "TASK_STATE_COMPLETED"
check $? "SendStreamingMessage streams the task events through Kafka to completion"

# WHEN: a caller subscribes to a working task and disconnects while the stream is open
# THEN: the cancel crosses Kafka and the agent sees its SubscribeToTask stream closed by the caller,
#       while the task keeps working
OUTPUT=$(call SendMessage "$(message 'work: subscribe')")
SUBSCRIBED=$(task_of "$OUTPUT")
echo "SUBSCRIBED=$SUBSCRIBED"
echo "$OUTPUT" | grep -q "TASK_STATE_WORKING"
check $? "SendMessage starts a working task"

OUTPUT=$(stream 3 SubscribeToTask '{"id":"'"$SUBSCRIBED"'"}')
echo "$OUTPUT"
echo "$OUTPUT" | grep -q "\"task\":{\"id\":\"$SUBSCRIBED\"" && echo "$OUTPUT" | grep -q "\"statusUpdate\".*progress"
check $? "SubscribeToTask streams the working task and its progress through Kafka"

retry_until 15 1 closed_by_caller "$SUBSCRIBED"
check $? "the weather agent sees the subscription closed when the caller disconnects"

OUTPUT=$(call GetTask '{"id":"'"$SUBSCRIBED"'"}')
echo "$OUTPUT"
echo "$OUTPUT" | grep -q "TASK_STATE_WORKING"
check $? "the task is still working after the subscriber disconnected"

# WHEN: the caller cancels the task
# THEN: the agent cancels it
OUTPUT=$(call CancelTask '{"id":"'"$SUBSCRIBED"'"}')
echo "$OUTPUT"
echo "$OUTPUT" | grep -q "TASK_STATE_CANCELED"
check $? "CancelTask cancels the task through Kafka"

OUTPUT=$(call GetTask '{"id":"'"$SUBSCRIBED"'"}')
echo "$OUTPUT"
echo "$OUTPUT" | grep -q "TASK_STATE_CANCELED"
check $? "GetTask reports the canceled task"

# WHEN: the caller registers a webhook for a working task
# THEN: the agent calls back the agent-side zilla with the fixed push credential, the event travels through
#       the a2a-notifications topic to the gateway and is delivered to the webhook with the registration token
OUTPUT=$(call SendMessage "$(message 'work: push')")
PUSHED=$(task_of "$OUTPUT")
echo "PUSHED=$PUSHED"
OUTPUT=$(call CreateTaskPushNotificationConfig \
  '{"taskId":"'"$PUSHED"'","configId":"hook-1","config":{"url":"'"$WEBHOOK"'/hooks/weather","token":"weather-secret"}}')
echo "$OUTPUT"
echo "$OUTPUT" | grep -q "\"url\":\"$WEBHOOK/hooks/weather\"" && ! echo "$OUTPUT" | grep -q '"error"'
check $? "CreateTaskPushNotificationConfig registers the webhook through Kafka"

retry_until 20 1 delivered weather "$PUSHED" WORKING weather-secret
echo "$OUTPUT"
check $? "the webhook receives the task progress with the registration token"

PUSH_CONFIGS=$(curl -sS --max-time 10 "$WEATHER_AGENT/push-configs")
echo "PUSH_CONFIGS=$PUSH_CONFIGS"
echo "$PUSH_CONFIGS" | grep -q "\"url\":\"http://zilla-agent:7129/push/weather/" &&
  ! echo "$PUSH_CONFIGS" | grep -q "$WEBHOOK" && ! echo "$PUSH_CONFIGS" | grep -q "weather-secret"
check $? "the agent was given the agent-side callback URL and never saw the caller's webhook or token"

PUSH_CREDENTIAL=$(echo "$PUSH_CONFIGS" | sed -n 's/.*"authentication":{"scheme":"Bearer","credentials":"\([^"]*\)"}.*/\1/p' | head -1)
echo "$PUSH_CREDENTIAL" | cut -d. -f2 | base64 -d 2>/dev/null | grep -q '"scope":"a2a:push"' && [ "$PUSH_CREDENTIAL" != "$JWT" ]
check $? "the agent was given a fixed push credential with the a2a:push scope, not the caller's token"

PUSHES=$(curl -sS --max-time 10 "$WEATHER_AGENT/pushes")
echo "PUSHES=$PUSHES"
echo "$PUSHES" | grep -q '"status":200' && ! echo "$PUSHES" | grep -q '"status":[^2]' && ! echo "$PUSHES" | grep -q '"error"'
check $? "every callback the agent made was accepted by the agent-side zilla"

# WHEN: the caller deletes the webhook
# THEN: the webhook receives nothing more, although the task keeps reporting progress
OUTPUT=$(call DeleteTaskPushNotificationConfig '{"taskId":"'"$PUSHED"'","id":"hook-1"}')
echo "$OUTPUT"
! echo "$OUTPUT" | grep -q '"error"'
check $? "DeleteTaskPushNotificationConfig removes the webhook through Kafka"

sleep 2
BEFORE=$(deliveries "$PUSHED")
PUSHES_BEFORE=$(agent_pushes "$PUSHED")
sleep 4
AFTER=$(deliveries "$PUSHED")
PUSHES_AFTER=$(agent_pushes "$PUSHED")
echo BEFORE="$BEFORE" AFTER="$AFTER" PUSHES_BEFORE="$PUSHES_BEFORE" PUSHES_AFTER="$PUSHES_AFTER"
[ "$BEFORE" -gt 0 ] && [ "$BEFORE" -eq "$AFTER" ]
check $? "the webhook receives nothing more for the task after the delete"

[ "$PUSHES_BEFORE" -gt 0 ] && [ "$PUSHES_BEFORE" -eq "$PUSHES_AFTER" ]
check $? "the weather agent stops calling back for the task after the delete"

PUSH_CONFIGS=$(curl -sS --max-time 10 "$WEATHER_AGENT/push-configs")
echo "PUSH_CONFIGS=$PUSH_CONFIGS"
! echo "$PUSH_CONFIGS" | grep -q "\"taskId\":\"$PUSHED\""
check $? "the weather agent no longer lists the deleted push notification config"

call CancelTask '{"id":"'"$PUSHED"'"}' > /dev/null

# WHEN: the caller registers a webhook inline with SendMessage, and then cancels the task
# THEN: the progress and the terminal state are delivered
OUTPUT=$(call SendMessage "$(message 'work: inline push' \
  '{"taskPushNotificationConfig":{"id":"hook-2","url":"'"$WEBHOOK"'/hooks/weather","token":"weather-inline"}}')")
echo "$OUTPUT"
INLINE=$(task_of "$OUTPUT")
echo "INLINE=$INLINE"

retry_until 20 1 delivered weather "$INLINE" WORKING weather-inline
check $? "a webhook registered inline with SendMessage receives the task progress"

call CancelTask '{"id":"'"$INLINE"'"}' > /dev/null
retry_until 20 1 delivered weather "$INLINE" CANCELED weather-inline
check $? "the webhook receives the terminal task state"

# WHEN: a task is registered for push and holds without reporting
# THEN: leave its callback for verify-kafka, which calls the agent-side listener directly
OUTPUT=$(call SendMessage "$(message 'hold: callback')")
HELD=$(task_of "$OUTPUT")
echo "HELD=$HELD"
OUTPUT=$(call CreateTaskPushNotificationConfig \
  '{"taskId":"'"$HELD"'","configId":"hook-3","config":{"url":"'"$WEBHOOK"'/hooks/held","token":"held-secret"}}')
echo "$OUTPUT"
! echo "$OUTPUT" | grep -q '"error"'
check $? "a webhook is registered for a task that reports nothing"

HELD_CONFIG=$(curl -sS --max-time 10 "$WEATHER_AGENT/push-configs" | sed 's/},{/}\n{/g' | grep "\"taskId\":\"$HELD\"")
echo "HELD_CONFIG=$HELD_CONFIG"
{
  echo "HELD_TASK=$HELD"
  echo "CALLBACK_URL=$(echo "$HELD_CONFIG" | sed -n 's/.*"url":"\([^"]*\)".*/\1/p')"
  echo "NOTIFICATION_TOKEN=$(echo "$HELD_CONFIG" | sed -n 's/.*"token":"\([^"]*\)".*/\1/p')"
  echo "PUSH_CREDENTIAL=$PUSH_CREDENTIAL"
  echo "CALLER_JWT=$JWT"
} > "$STATE/held.env"
grep -q "^CALLBACK_URL=http://zilla-agent:7129/push/weather/" "$STATE/held.env" && grep -q "^NOTIFICATION_TOKEN=[0-9a-f]" "$STATE/held.env"
check $? "the held task's callback is recorded for the Kafka checks"

# THEN: every call the agent received carried the caller's own JWT: none without a credential
WEATHER_REQUESTS=$(curl -sS --max-time 10 "$WEATHER_AGENT/requests")
echo "$WEATHER_REQUESTS" | grep -v '^agent-card ' | grep -q " -$"
[ $? -ne 0 ]
check $? "no call reached the weather agent without a credential"

report_failures
exit $EXIT
