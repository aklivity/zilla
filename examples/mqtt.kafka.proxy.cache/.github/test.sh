#!/bin/sh
set -x

EXIT=0

# GIVEN
PORT="7183"
PROJECT="zilla-mqtt-kafka-proxy-cache"
INPUT='Hello Zilla!'
EXPECTED='Hello Zilla!'
echo \# Testing mqtt.kafka.proxy.cache
echo PORT="$PORT"
echo INPUT="$INPUT"
echo EXPECTED="$EXPECTED"
echo

# WHEN zilla is reachable
for i in $(seq 1 15); do
  docker compose -p "$PROJECT" exec -T mosquitto-cli \
      mosquitto_pub --url mqtt://zilla.examples.dev:"$PORT"/zilla --message "Test"

  if [ $? -eq 0 ]; then
    echo "✅ Zilla is reachable."
    break
  fi

  sleep 2
done

# WHEN a subscriber receives a published message
WORK=$(mktemp -d)

docker compose -p "$PROJECT" exec -T mosquitto-cli \
  timeout 20s mosquitto_sub --url mqtt://zilla.examples.dev:"$PORT"/zilla > "$WORK/subscriber.out" &
SUB_PID=$!

# the subscription is registered in the cache before the SUBACK, but publish until the subscriber
# receives it, ignoring any earlier message such as the reachability probe
for i in $(seq 1 15); do
  docker compose -p "$PROJECT" exec -T mosquitto-cli \
    mosquitto_pub --url mqtt://zilla.examples.dev:"$PORT"/zilla --message "$INPUT"
  grep -qFx "$INPUT" "$WORK/subscriber.out" && break
  sleep 1
done

docker compose -p "$PROJECT" exec -T mosquitto-cli pkill mosquitto_sub
wait $SUB_PID
OUTPUT=$(grep -Fx "$INPUT" "$WORK/subscriber.out" | head -1)

# THEN the subscriber receives the message
echo OUTPUT="$OUTPUT"
echo EXPECTED="$EXPECTED"
echo
if [ "$OUTPUT" = "$EXPECTED" ]; then
  echo ✅
else
  echo ❌
  EXIT=1
fi

# THEN the published message is produced to the kafka topic
KAFKA_OUTPUT=$(docker compose -p "$PROJECT" exec -T kafka \
  /opt/kafka/bin/kafka-console-consumer.sh --bootstrap-server kafka.examples.dev:29092 \
    --topic mqtt-messages --from-beginning --timeout-ms 15000 2>/dev/null | grep -Fx "$INPUT" | head -1)
echo KAFKA_OUTPUT="$KAFKA_OUTPUT"
echo EXPECTED="$EXPECTED"
echo
if [ "$KAFKA_OUTPUT" = "$EXPECTED" ]; then
  echo ✅
else
  echo ❌
  EXIT=1
fi

# GIVEN subscribers at each qos
for QOS in 1 2; do
  QOS_INPUT="Hello Qos $QOS"
  QOS_WORK=$(mktemp -d)

  # WHEN a message is published at the same qos
  docker compose -p "$PROJECT" exec -T mosquitto-cli \
    timeout 20s mosquitto_sub -V 5 -q "$QOS" -h zilla.examples.dev -p "$PORT" -t "qos/$QOS" > "$QOS_WORK/subscriber.out" &
  SUB_PID=$!

  for i in $(seq 1 15); do
    docker compose -p "$PROJECT" exec -T mosquitto-cli \
      mosquitto_pub -V 5 -q "$QOS" -h zilla.examples.dev -p "$PORT" -t "qos/$QOS" --message "$QOS_INPUT"
    grep -qFx "$QOS_INPUT" "$QOS_WORK/subscriber.out" && break
    sleep 1
  done

  docker compose -p "$PROJECT" exec -T mosquitto-cli pkill mosquitto_sub
  wait $SUB_PID
  QOS_OUTPUT=$(grep -Fx "$QOS_INPUT" "$QOS_WORK/subscriber.out" | head -1)
  rm -rf "$QOS_WORK"

  # THEN the subscriber receives the message
  echo QOS="$QOS"
  echo OUTPUT="$QOS_OUTPUT"
  echo EXPECTED="$QOS_INPUT"
  echo
  if [ "$QOS_OUTPUT" = "$QOS_INPUT" ]; then
    echo ✅
  else
    echo ❌
    EXIT=1
  fi
done

# GIVEN offline delivery for a persistent session
OFFLINE_COUNT=3
OFFLINE_ID="offline-$$"
OFFLINE_TOPIC="offline/$$"
OFFLINE_WORK=$(mktemp -d)

for QOS in 1 2; do
  # WHEN a persistent subscriber disconnects and messages are published while it is offline
  docker compose -p "$PROJECT" exec -T mosquitto-cli \
    mosquitto_sub -V 5 -c -x 600 -q "$QOS" -i "$OFFLINE_ID-$QOS" -h zilla.examples.dev -p "$PORT" \
      -t "$OFFLINE_TOPIC/$QOS" -W 2 > /dev/null 2>&1

  for i in $(seq 1 "$OFFLINE_COUNT"); do
    docker compose -p "$PROJECT" exec -T mosquitto-cli \
      mosquitto_pub -V 5 -q "$QOS" -h zilla.examples.dev -p "$PORT" -t "$OFFLINE_TOPIC/$QOS" --message "$i"
  done

  # THEN the reconnected subscriber receives each offline message exactly once
  docker compose -p "$PROJECT" exec -T mosquitto-cli \
    mosquitto_sub -V 5 -c -x 600 -q "$QOS" -i "$OFFLINE_ID-$QOS" -h zilla.examples.dev -p "$PORT" \
      -t "$OFFLINE_TOPIC/$QOS" -W 3 > "$OFFLINE_WORK/offline-$QOS.out" 2>/dev/null

  seq 1 "$OFFLINE_COUNT" > "$OFFLINE_WORK/offline-expected"
  echo QOS="$QOS"
  echo RECEIVED="$(tr '\n' ' ' < "$OFFLINE_WORK/offline-$QOS.out")"
  echo
  if cmp -s "$OFFLINE_WORK/offline-$QOS.out" "$OFFLINE_WORK/offline-expected"; then
    echo ✅
  else
    echo ❌
    EXIT=1
  fi
done

rm -rf "$OFFLINE_WORK"

# GIVEN subscribers connected across the zilla workers
MESH_COUNT=12
MESH_WORK=$(mktemp -d)
echo \# Testing delivery across workers
echo MESH_COUNT="$MESH_COUNT"
echo

# WHEN each subscriber has its own topic, plus one wildcard subscriber, and a message is published to each topic
for i in $(seq 1 "$MESH_COUNT"); do
  docker compose -p "$PROJECT" exec -T mosquitto-cli \
    timeout 40s mosquitto_sub -V 5 -q 1 -i "mesh-$$-$i" -h zilla.examples.dev -p "$PORT" -t "mesh/$i" \
    > "$MESH_WORK/exact-$i.out" 2>&1 &
done
docker compose -p "$PROJECT" exec -T mosquitto-cli \
  timeout 40s mosquitto_sub -V 5 -q 1 -i "mesh-$$-wild" -h zilla.examples.dev -p "$PORT" -t "mesh/#" \
  > "$MESH_WORK/wild.out" 2>&1 &

sleep 8

for i in $(seq 1 "$MESH_COUNT"); do
  docker compose -p "$PROJECT" exec -T mosquitto-cli \
    mosquitto_pub -V 5 -q 1 -h zilla.examples.dev -p "$PORT" -t "mesh/$i" --message "m$i"
done

for i in $(seq 1 15); do
  RECEIVED=$(cat "$MESH_WORK"/exact-*.out | grep -cE '^m[0-9]+$')
  WILD=$(grep -cE '^m[0-9]+$' "$MESH_WORK/wild.out")
  [ "$RECEIVED" -ge "$MESH_COUNT" ] && [ "$WILD" -ge "$MESH_COUNT" ] && break
  sleep 1
done

docker compose -p "$PROJECT" exec -T mosquitto-cli pkill mosquitto_sub
wait

# THEN every exact subscriber receives its message and the wildcard subscriber receives all of them
EXACT_OK=1
for i in $(seq 1 "$MESH_COUNT"); do
  grep -qFx "m$i" "$MESH_WORK/exact-$i.out" || EXACT_OK=0
done
grep -E '^m[0-9]+$' "$MESH_WORK/wild.out" | sort -u > "$MESH_WORK/wild.sorted"
for i in $(seq 1 "$MESH_COUNT"); do echo "m$i"; done | sort -u > "$MESH_WORK/expected.sorted"
echo EXACT_OK="$EXACT_OK"
echo WILD="$(tr '\n' ' ' < "$MESH_WORK/wild.sorted")"
echo
if [ "$EXACT_OK" -eq 1 ] && cmp -s "$MESH_WORK/wild.sorted" "$MESH_WORK/expected.sorted"; then
  echo ✅
else
  echo ❌
  EXIT=1
fi

rm -rf "$MESH_WORK"

# GIVEN a shared subscription with members across the zilla workers
SHARE_COUNT=20
SHARE_WORK=$(mktemp -d)
echo \# Testing shared subscriptions
echo

# WHEN messages are published on topics owned by different workers
for SUBSCRIBER in 1 2 3; do
  docker compose -p "$PROJECT" exec -T mosquitto-cli \
    timeout 40s mosquitto_sub -V 5 -q 1 -i "share-$$-$SUBSCRIBER" -h zilla.examples.dev -p "$PORT" \
      -t '$share/group/shared/#' > "$SHARE_WORK/member-$SUBSCRIBER.out" 2>&1 &
done

sleep 8

for i in $(seq 1 "$SHARE_COUNT"); do
  docker compose -p "$PROJECT" exec -T mosquitto-cli \
    mosquitto_pub -V 5 -q 1 -h zilla.examples.dev -p "$PORT" -t "shared/topic$i" --message "s$i"
done

for i in $(seq 1 15); do
  RECEIVED=$(cat "$SHARE_WORK"/member-*.out | grep -cE '^s[0-9]+$')
  [ "$RECEIVED" -ge "$SHARE_COUNT" ] && break
  sleep 1
done

docker compose -p "$PROJECT" exec -T mosquitto-cli pkill mosquitto_sub
wait

# THEN each message is received exactly once across the members
cat "$SHARE_WORK"/member-*.out | grep -E '^s[0-9]+$' | sort > "$SHARE_WORK/received"
for i in $(seq 1 "$SHARE_COUNT"); do echo "s$i"; done | sort > "$SHARE_WORK/expected"
echo RECEIVED="$(tr '\n' ' ' < "$SHARE_WORK/received")"
echo
if cmp -s "$SHARE_WORK/received" "$SHARE_WORK/expected"; then
  echo ✅
else
  echo ❌
  EXIT=1
fi

rm -rf "$SHARE_WORK"

# GIVEN kafka is unavailable
LOCAL_INPUT='Hello Local!'
docker compose -p "$PROJECT" pause kafka

# WHEN a subscriber receives a message published while kafka is paused
docker compose -p "$PROJECT" exec -T mosquitto-cli \
  timeout 20s mosquitto_sub --url mqtt://zilla.examples.dev:"$PORT"/local > "$WORK/local.out" &
SUB_PID=$!

for i in $(seq 1 15); do
  docker compose -p "$PROJECT" exec -T mosquitto-cli \
    mosquitto_pub --url mqtt://zilla.examples.dev:"$PORT"/local --message "$LOCAL_INPUT"
  grep -qFx "$LOCAL_INPUT" "$WORK/local.out" && break
  sleep 1
done

docker compose -p "$PROJECT" exec -T mosquitto-cli pkill mosquitto_sub
wait $SUB_PID
docker compose -p "$PROJECT" unpause kafka
LOCAL_OUTPUT=$(grep -Fx "$LOCAL_INPUT" "$WORK/local.out" | head -1)

# THEN delivery stays local to zilla
echo LOCAL_OUTPUT="$LOCAL_OUTPUT"
echo EXPECTED="$LOCAL_INPUT"
echo
if [ "$LOCAL_OUTPUT" = "$LOCAL_INPUT" ]; then
  echo ✅
else
  echo ❌
  EXIT=1
fi

rm -rf "$WORK"

exit $EXIT
