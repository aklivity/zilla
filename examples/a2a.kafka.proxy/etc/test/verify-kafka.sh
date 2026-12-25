#!/bin/sh
# Runs inside the compose stack as the `verify-kafka` service; see .github/test.sh.
set -x

FAIL_FAST=${FAIL_FAST:-1}

. /test-lib.sh

EXIT=0
KAFKA_BIN=/opt/kafka/bin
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

# THEN: the push requests are records with the PushNotification operation and the registration's config id
echo "$REQUESTS" | grep "zilla:operation:PushNotification" | grep -q "zilla:config-id:"
check $? "the push request records carry the PushNotification operation and the zilla:config-id header"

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

report_failures
exit $EXIT
