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
