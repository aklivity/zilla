#!/bin/sh
set -x

EXIT=0

# GIVEN
PORT="7183"
RUN="$$"
ATTEMPTS=10
WORK=$(mktemp -d)
echo \# Testing mqtt.kafka.proxy
echo PORT="$PORT"
echo RUN="$RUN"
echo

# WHEN

for i in $(seq 1 5); do
  docker compose -p zilla-mqtt-kafka-proxy exec -T mosquitto-cli \
      mosquitto_pub -q 1 --url mqtt://zilla.examples.dev:"$PORT"/zilla --message "Test"

  if [ $? -eq 0 ]; then
    echo "✅ Zilla is reachable."
    break
  fi

  sleep 2
done

# a QoS 1 publish is acknowledged once it is in kafka, so a subscriber started after it only
# receives newer messages; a subscribe that is still being established can miss a message, so
# publish a fresh payload each second until the subscriber has received it
docker compose -p zilla-mqtt-kafka-proxy exec -T mosquitto-cli \
  timeout 20s mosquitto_sub --url mqtt://zilla.examples.dev:"$PORT"/zilla \
  > "$WORK/received" 2> "$WORK/received.err" &
SUB_PID=$!

: > "$WORK/published"
for ATTEMPT in $(seq 1 "$ATTEMPTS"); do
  EXPECTED="Hello Zilla! $RUN-$ATTEMPT"
  echo "$EXPECTED" >> "$WORK/published"

  docker compose -p zilla-mqtt-kafka-proxy exec -T mosquitto-cli \
    mosquitto_pub -q 1 --url mqtt://zilla.examples.dev:"$PORT"/zilla --message "$EXPECTED"

  sleep 1
  grep -qxF "$EXPECTED" "$WORK/received" && break
done

docker compose -p zilla-mqtt-kafka-proxy exec -T mosquitto-cli pkill mosquitto_sub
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

# GIVEN shared subscribers
COUNT=20
SHARE_FILTER='$share/group/sensor/#'
WORK=$(mktemp -d)
echo \# Testing shared subscriptions
echo SHARE_FILTER="$SHARE_FILTER"
echo COUNT="$COUNT"
echo

# WHEN two subscribers share one subscription and messages are published
for SUBSCRIBER in 1 2; do
  docker compose -p zilla-mqtt-kafka-proxy exec -T mosquitto-cli \
    timeout 40s mosquitto_sub -V 5 -q 1 -i "shared-$SUBSCRIBER-$$" -d \
      -h zilla.examples.dev -p "$PORT" -t "$SHARE_FILTER" -t ready \
    > "$WORK/subscriber-$SUBSCRIBER.log" 2>&1 &
  eval "SUB_PID_$SUBSCRIBER=$!"

  # mosquitto_sub only flushes its debug log when it prints a message,
  # so publish to the plain topic until the subscription is acknowledged
  for i in $(seq 1 30); do
    docker compose -p zilla-mqtt-kafka-proxy exec -T mosquitto-cli \
      mosquitto_pub -V 5 -h zilla.examples.dev -p "$PORT" -t ready --message ready
    grep -q "received SUBACK" "$WORK/subscriber-$SUBSCRIBER.log" && break
    sleep 1
  done
done

for i in $(seq 1 "$COUNT"); do
  docker compose -p zilla-mqtt-kafka-proxy exec -T mosquitto-cli \
    mosquitto_pub -V 5 -q 1 -h zilla.examples.dev -p "$PORT" -t sensor/temperature --message "$i"
done

for i in $(seq 1 15); do
  RECEIVED=$(cat "$WORK"/subscriber-1.log "$WORK"/subscriber-2.log | grep -cE '^[0-9]+$')
  [ "$RECEIVED" -ge "$COUNT" ] && break
  sleep 1
done

SHARE_GROUPS_CMD="docker compose -p zilla-mqtt-kafka-proxy exec -T kafka /opt/kafka/bin/kafka-share-groups.sh"
SHARE_GROUPS_CMD="$SHARE_GROUPS_CMD --bootstrap-server kafka.examples.dev:29092"
SHARE_GROUPS=$($SHARE_GROUPS_CMD --list | grep '\.share\.group\.')
SHARE_GROUP=""
SHARE_MEMBERS=""
for CANDIDATE in $SHARE_GROUPS; do
  CANDIDATE_MEMBERS=$($SHARE_GROUPS_CMD --describe --group "$CANDIDATE" --members)
  if echo "$CANDIDATE_MEMBERS" | grep -qE '[A-Za-z0-9._-]+:[0-9]+$'; then
    SHARE_GROUP="$CANDIDATE"
    SHARE_MEMBERS="$CANDIDATE_MEMBERS"
  fi
done
SHARE_OFFSETS=""
[ -n "$SHARE_GROUP" ] && SHARE_OFFSETS=$($SHARE_GROUPS_CMD --describe --group "$SHARE_GROUP")

docker compose -p zilla-mqtt-kafka-proxy exec -T mosquitto-cli pkill mosquitto_sub
wait "$SUB_PID_1"
wait "$SUB_PID_2"

# THEN each message is received exactly once across both subscribers
for SUBSCRIBER in 1 2; do
  grep -E '^[0-9]+$' "$WORK/subscriber-$SUBSCRIBER.log" > "$WORK/subscriber-$SUBSCRIBER.out"
done
cat "$WORK/subscriber-1.out" "$WORK/subscriber-2.out" | sort -n > "$WORK/received"
seq 1 "$COUNT" > "$WORK/expected"
echo SUBSCRIBER_1="$(wc -l < "$WORK/subscriber-1.out")"
echo SUBSCRIBER_2="$(wc -l < "$WORK/subscriber-2.out")"
echo RECEIVED="$(tr '\n' ' ' < "$WORK/received")"
echo
if cmp -s "$WORK/received" "$WORK/expected"; then
  echo ✅
else
  echo ❌
  cat "$WORK"/subscriber-1.log "$WORK"/subscriber-2.log
  EXIT=1
fi

# THEN the shared subscription maps to a kafka share group with an assigned topic partition
ASSIGNMENT=$(echo "$SHARE_MEMBERS" | grep -oE '[A-Za-z0-9._-]+:[0-9]+$' | head -1)
ASSIGNED_TOPIC="${ASSIGNMENT%:*}"
ASSIGNED_PARTITION="${ASSIGNMENT##*:}"
echo SHARE_GROUPS="$SHARE_GROUPS"
echo SHARE_GROUP="$SHARE_GROUP"
echo "$SHARE_MEMBERS"
echo "$SHARE_OFFSETS"
echo ASSIGNMENT="$ASSIGNMENT"
echo
if [ -n "$SHARE_GROUPS" ] && [ -n "$ASSIGNMENT" ] &&
   echo "$SHARE_OFFSETS" | grep -qE "^[^ ]+ +$ASSIGNED_TOPIC +$ASSIGNED_PARTITION +[0-9]+"; then
  echo ✅
else
  echo ❌
  EXIT=1
fi

rm -rf "$WORK"

# GIVEN offline delivery for a persistent session
OFFLINE_COUNT=3
OFFLINE_ID="offline-$$"
OFFLINE_TOPIC="offline/$$"
WORK=$(mktemp -d)
echo \# Testing offline delivery after reconnect
echo OFFLINE_ID="$OFFLINE_ID"
echo OFFLINE_COUNT="$OFFLINE_COUNT"
echo

for QOS in 1 2; do
  # WHEN a persistent subscriber disconnects and messages are published while it is offline
  docker compose -p zilla-mqtt-kafka-proxy exec -T mosquitto-cli \
    mosquitto_sub -V 5 -c -x 600 -q "$QOS" -i "$OFFLINE_ID-$QOS" -h zilla.examples.dev -p "$PORT" \
      -t "$OFFLINE_TOPIC/$QOS" -W 2 > /dev/null 2>&1

  for i in $(seq 1 "$OFFLINE_COUNT"); do
    docker compose -p zilla-mqtt-kafka-proxy exec -T mosquitto-cli \
      mosquitto_pub -V 5 -q "$QOS" -h zilla.examples.dev -p "$PORT" -t "$OFFLINE_TOPIC/$QOS" --message "$i"
  done

  # THEN the reconnected subscriber receives each offline message exactly once
  docker compose -p zilla-mqtt-kafka-proxy exec -T mosquitto-cli \
    mosquitto_sub -V 5 -c -x 600 -q "$QOS" -i "$OFFLINE_ID-$QOS" -h zilla.examples.dev -p "$PORT" \
      -t "$OFFLINE_TOPIC/$QOS" -W 3 > "$WORK/offline-$QOS.out" 2>/dev/null

  seq 1 "$OFFLINE_COUNT" > "$WORK/offline-expected"
  echo QOS="$QOS"
  echo RECEIVED="$(tr '\n' ' ' < "$WORK/offline-$QOS.out")"
  echo
  if cmp -s "$WORK/offline-$QOS.out" "$WORK/offline-expected"; then
    echo ✅
  else
    echo ❌
    EXIT=1
  fi
done

rm -rf "$WORK"

exit $EXIT
