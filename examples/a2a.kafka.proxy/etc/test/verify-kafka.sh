#!/bin/sh
# Runs inside the compose stack as the `verify-kafka` service; see .github/test.sh.
set -x

FAIL_FAST=${FAIL_FAST:-1}

. /test-lib.sh

EXIT=0
KAFKA_BIN=/opt/kafka/bin
STATE=/state
WEBHOOK=http://webhook:8080
BODY='{"message":{"messageId":"m-1","role":"ROLE_USER","parts":[{"text":"forged"}]}}'

echo "# Testing a2a.kafka.proxy topics"

check() {
  if [ "$1" -eq 0 ]
  then
    echo "✅ $2"
  else
    fail "$2"
  fi
}

consume() {
  # consume <topic> -- prints key and headers of every record in the topic
  "$KAFKA_BIN/kafka-console-consumer.sh" --bootstrap-server "$KAFKA_BOOTSTRAP_SERVER" --topic "$1" \
    --from-beginning --timeout-ms 10000 \
    --property print.key=true --property print.headers=true 2>/dev/null
}

offsets() {
  # offsets <topic> -- number of records written to the topic
  "$KAFKA_BIN/kafka-get-offsets.sh" --bootstrap-server "$KAFKA_BOOTSTRAP_SERVER" --topic "$1" 2>/dev/null |
    awk -F: '{ total += $3 } END { print total + 0 }'
}

callback() {
  # callback <url> <token> [credential] -- posts a task event the way the agent does; prints the status line
  wget -S -qO- --post-data '{"statusUpdate":{"taskId":"'"$HELD_TASK"'","contextId":"c","status":{"state":"TASK_STATE_WORKING"}}}' \
    --header 'content-type: application/a2a+json' --header 'a2a-version: 1.0' \
    --header "x-a2a-notification-token: $2" ${3:+--header "authorization: Bearer $3"} "$1" 2>&1 | grep -E 'HTTP/1.1|server returned'
}

held_deliveries() {
  wget -qO- "$WEBHOOK/received" | grep -o '"path":"/hooks/held"' | wc -l
}

forge() {
  # forge <correlation-id> <extra-header,>... -- writes a request to Kafka directly, bypassing the edge
  printf 'zilla:operation=SendMessage,zilla:agent=weather,zilla:reply-to=a2a-replies,zilla:correlation-id=%s%s\t%s|%s\n' \
    "$1" "$2" "$1" "$BODY" |
  "$KAFKA_BIN/kafka-console-producer.sh" --bootstrap-server "$KAFKA_BOOTSTRAP_SERVER" --topic a2a-requests \
    --property parse.headers=true --property headers.key.separator='=' \
    --property parse.key=true --property key.separator='|' 2>/dev/null
}

# THEN: the edge wrote the caller's token into the zilla:credentials header of the request record
REQUESTS=$(consume a2a-requests)
echo "$REQUESTS"
echo "$REQUESTS" | grep -q "zilla:credentials:Bearer eyJ"
check $? "the request record carries the caller's token in the zilla:credentials header"

# THEN: the card calls crossed Kafka too, as requests with an empty value that kafka-a2a answered on the reply topic
echo "$REQUESTS" | grep "zilla:operation:GetAgentCard" | grep -vq "null$"
check $? "the agent card request is a record with an empty value on the request topic"

echo "$REQUESTS" | grep "zilla:operation:GetExtendedAgentCard" | grep -vq "null$"
check $? "the extended agent card request is a record with an empty value on the request topic"

consume a2a-replies | grep -q "Weather Agent"
check $? "the agent card came back on the reply topic"

# WHEN: records bypass the edge with an invalid token, and with no token
forge forged-invalid ',zilla:credentials=Bearer not-a-valid-jwt'
forge forged-absent ''

# THEN: kafka-a2a answers each on the reply topic with an error and never calls the agent
reject_ready() {
  REPLIES=$(consume a2a-replies)
  echo "$REPLIES" | grep -q "forged-invalid" && echo "$REPLIES" | grep -q "forged-absent"
}
retry_until 5 3 reject_ready
echo "$REPLIES"
echo "$REPLIES" | grep "forged-invalid" | grep -q "Unauthorized"
check $? "an invalid token in the zilla:credentials header is rejected by kafka-a2a"

echo "$REPLIES" | grep "forged-absent" | grep -q "Unauthorized"
check $? "a request with no zilla:credentials header is rejected by kafka-a2a"

AGENT_REQUESTS=$(wget -qO- http://weather-agent:8080/requests)
echo "AGENT_REQUESTS=$AGENT_REQUESTS"
! echo "$AGENT_REQUESTS" | grep -q "not-a-valid-jwt" && ! echo "$AGENT_REQUESTS" | grep -v '^agent-card ' | grep -q " -$"
check $? "the forged requests never reached the weather agent"

# THEN: the agent-side zilla wrote the agent's push notifications to a2a-notifications, keyed by task, carrying the
#       fixed push credential in the zilla:credentials header and the push id,
#       and nothing else about the registration in the clear
. "$STATE/held.env"

NOTIFICATIONS=$(consume a2a-notifications)
echo "$NOTIFICATIONS" | cut -c1-400
echo "$NOTIFICATIONS" | grep -q "zilla:push-id:example:north_a2a_server/"
check $? "the notification records carry the push id, the gateway's reply-to and the registration"

echo "$NOTIFICATIONS" | grep -q "zilla:credentials:Bearer $PUSH_CREDENTIAL"
check $? "the notification records carry the fixed push credential in the zilla:credentials header"

! echo "$NOTIFICATIONS" | grep -q "weather-secret" && ! echo "$NOTIFICATIONS" | grep -q "webhook"
check $? "the notification records do not carry the caller's webhook or notification token"

# WHEN: something calls the agent-side listener without the fixed push credential
# THEN: it is rejected and nothing is produced to a2a-notifications
NOTIFICATIONS_BEFORE=$(offsets a2a-notifications)
HELD_BEFORE=$(held_deliveries)
echo NOTIFICATIONS_BEFORE="$NOTIFICATIONS_BEFORE" HELD_BEFORE="$HELD_BEFORE"

OUTPUT=$(callback "$CALLBACK_URL" "$NOTIFICATION_TOKEN")
echo "$OUTPUT"
echo "$OUTPUT" | grep -q " 401 "
check $? "a callback without the push credential is rejected with 401"

OUTPUT=$(callback "$CALLBACK_URL" "$NOTIFICATION_TOKEN" "not-a-jwt")
echo "$OUTPUT"
echo "$OUTPUT" | grep -q " 403 "
check $? "a callback with a malformed credential is rejected with 403"

OUTPUT=$(callback "$CALLBACK_URL" "$NOTIFICATION_TOKEN" "$CALLER_JWT")
echo "$OUTPUT"
echo "$OUTPUT" | grep -q " 404 "
check $? "a callback with a valid token that lacks the a2a:push role matches no route and is answered with 404"

OUTPUT=$(callback "$CALLBACK_URL" "wrong-token" "$PUSH_CREDENTIAL")
echo "$OUTPUT"
echo "$OUTPUT" | grep -q " 404 "
check $? "a callback with the push credential but the wrong notification token is rejected with 404"

OUTPUT=$(callback "${CALLBACK_URL%/*}/unregistered" "$NOTIFICATION_TOKEN" "$PUSH_CREDENTIAL")
echo "$OUTPUT"
echo "$OUTPUT" | grep -q " 404 "
check $? "a callback for an unregistered id is rejected with 404"

sleep 3
NOTIFICATIONS_AFTER=$(offsets a2a-notifications)
HELD_AFTER=$(held_deliveries)
echo NOTIFICATIONS_AFTER="$NOTIFICATIONS_AFTER" HELD_AFTER="$HELD_AFTER"
[ "$NOTIFICATIONS_BEFORE" -eq "$NOTIFICATIONS_AFTER" ] && [ "$HELD_BEFORE" -eq "$HELD_AFTER" ]
check $? "the rejected callbacks produced nothing to a2a-notifications and reached no webhook"

# WHEN: the same listener is called with the push credential and the registration's notification token
# THEN: it is accepted, one record is produced to a2a-notifications and delivered to the caller's webhook
OUTPUT=$(callback "$CALLBACK_URL" "$NOTIFICATION_TOKEN" "$PUSH_CREDENTIAL")
echo "$OUTPUT"
echo "$OUTPUT" | grep -q " 200 "
check $? "a callback with the push credential and the notification token is accepted"

delivered_once() {
  [ "$(held_deliveries)" -eq $((HELD_BEFORE + 1))  ]
}
retry_until 15 1 delivered_once
NOTIFICATIONS_AFTER=$(offsets a2a-notifications)
echo NOTIFICATIONS_AFTER="$NOTIFICATIONS_AFTER" HELD_DELIVERIES="$(held_deliveries)"
[ "$NOTIFICATIONS_AFTER" -eq $((NOTIFICATIONS_BEFORE + 1)) ]
check $? "the accepted callback produced exactly one record to a2a-notifications"

delivered_once
check $? "the accepted callback was delivered once to the caller's webhook"

report_failures
exit $EXIT
