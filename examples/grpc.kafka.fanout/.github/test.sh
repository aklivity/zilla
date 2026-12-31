#!/bin/sh
set -x

EXIT=0

# GIVEN
PORT="7151"

EXPECTED='{
  "message": "test"
}'
echo \# Testing grpc.kafka.fanout/example.FanoutService.FanoutServerStream
echo PORT="$PORT"
echo INPUT="$INPUT"
echo EXPECTED="$EXPECTED"
echo

# WHEN

sleep 10

(docker compose -p zilla-grpc-kafka-fanout exec kafkacat kafkacat -P -b kafka.examples.dev:29092 -t messages -k -e /tmp/binary.data)

OUTPUT=$(echo "EXIT" | timeout 3s docker compose run --rm grpcurl -plaintext -proto fanout.proto  -d '' zilla.examples.dev:$PORT example.FanoutService.FanoutServerStream)
RESULT=$?
echo RESULT="$RESULT"
# THEN
echo OUTPUT="$OUTPUT"
echo EXPECTED="$EXPECTED"
echo
if [ "$OUTPUT" = "$EXPECTED" ]; then
  echo ✅
else
  echo ❌
  EXIT=1
fi

# the reliable streaming client, built as the README describes, receives from
# the topic, then resumes after a zilla restart from the last message it got
echo \# Testing grpc.kafka.fanout/grpc.reliable.streaming
(cd grpc.reliable.streaming && ./mvnw -B -q clean install)
CLIENT_LOG=$(mktemp)
java -jar grpc.reliable.streaming/target/*-jar-with-dependencies.jar > "$CLIENT_LOG" 2>&1 &
CLIENT_PID=$!
trap 'kill $CLIENT_PID' EXIT

received() {
  grep -c 'Found message' "$CLIENT_LOG"
}
wait_for_received() {
  ATTEMPTS=0
  while [ "$(received)" -lt "$1" ] && [ "$ATTEMPTS" -lt 60 ]
  do
    ATTEMPTS=$((ATTEMPTS + 1))
    sleep 2
  done
}

wait_for_received 1
BEFORE=$(received)

docker compose -p zilla-grpc-kafka-fanout stop zilla
docker compose -p zilla-grpc-kafka-fanout start zilla
docker compose -p zilla-grpc-kafka-fanout exec kafkacat kafkacat -P -b kafka.examples.dev:29092 -t messages -k -e /tmp/binary.data
wait_for_received $((BEFORE + 1))
# allow time for any redelivery of earlier messages to show up
sleep 5
AFTER=$(received)

echo BEFORE="$BEFORE"
echo AFTER="$AFTER"
echo
if [ "$BEFORE" -ge 1 ] && [ "$AFTER" -eq $((BEFORE + 1)) ]; then
  echo ✅
else
  echo ❌
  cat "$CLIENT_LOG"
  EXIT=1
fi

exit $EXIT
