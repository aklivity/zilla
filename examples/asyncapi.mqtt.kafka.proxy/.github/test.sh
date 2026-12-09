#!/bin/sh
set -x

EXIT=0

# GIVEN
PORT="7183"
RUN=$(( $$ % 10000 * 100 ))
ATTEMPTS=10
WORK=$(mktemp -d)
echo \# Testing asyncapi.mqtt.kafka.proxy
echo PORT="$PORT"
echo RUN="$RUN"
echo

# WHEN

for i in $(seq 1 5); do
  docker compose -p zilla-asyncapi-mqtt-kafka-proxy exec -T mosquitto-cli \
      mosquitto_pub --url mqtt://zilla.examples.dev:"$PORT"/zilla --message "Test"

  if [ $? -eq 0 ]; then
    echo "✅ Zilla is reachable."
    break
  fi

  sleep 5
done

# a QoS 1 publish is acknowledged once it is in kafka, so a subscriber started after it only
# receives newer messages; a subscribe that is still being established can miss a message, so
# publish a fresh payload each second until the subscriber has received it
docker compose -p zilla-asyncapi-mqtt-kafka-proxy exec -T mosquitto-cli \
  timeout 20s mosquitto_sub --url mqtt://zilla.examples.dev:"$PORT"/smartylighting/streetlights/1/0/event/+/lighting/measured \
  > "$WORK/received" 2> "$WORK/received.err" &
SUB_PID=$!

: > "$WORK/published"
for ATTEMPT in $(seq 1 "$ATTEMPTS"); do
  EXPECTED="{\"lumens\":$((RUN + ATTEMPT)),\"sentAt\":\"2024-06-07T12:34:32.000Z\"}"
  echo "$EXPECTED" >> "$WORK/published"

  docker compose -p zilla-asyncapi-mqtt-kafka-proxy exec -T mosquitto-cli \
    mosquitto_pub -q 1 --url mqtt://zilla.examples.dev:"$PORT"/smartylighting/streetlights/1/0/event/1/lighting/measured --message "$EXPECTED"

  sleep 1
  grep -qxF "$EXPECTED" "$WORK/received" && break
done

docker compose -p zilla-asyncapi-mqtt-kafka-proxy exec -T mosquitto-cli pkill mosquitto_sub
wait "$SUB_PID"

# THEN the last published payload is received exactly once, and nothing else is received
OUTPUT=$(grep -xF "$EXPECTED" "$WORK/received")
UNEXPECTED=$(grep -cvxF -f "$WORK/published" "$WORK/received")
echo ATTEMPT="$ATTEMPT"
echo OUTPUT="$OUTPUT"
echo EXPECTED="$EXPECTED"
echo UNEXPECTED="$UNEXPECTED"
echo
if [ "$OUTPUT" = "$EXPECTED" ] && [ "$UNEXPECTED" = "0" ]; then
  echo ✅
else
  echo ❌
  cat "$WORK/received" "$WORK/received.err"
  EXIT=1
fi

rm -rf "$WORK"

exit $EXIT
