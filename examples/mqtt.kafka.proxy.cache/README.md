# mqtt.kafka.proxy.cache

In this guide, you use Zilla to deliver MQTT messages to subscribers locally and to produce the published messages to a Kafka topic.

The `mqtt` `server` binding declares `options.cache`, so Zilla keeps the MQTT sessions, wills and retained messages and delivers every message to its matching subscribers itself. The `mqtt-kafka` binding behind it is only asked to publish: with `publish: async` a message is delivered to the local subscribers first and produced to Kafka afterwards on one MQTT session per Zilla worker, which keeps the number of Kafka producers small.

## Setup

To `start` the Docker Compose stack defined in the [compose.yaml](compose.yaml) file, use:

```bash
docker compose up -d
```

### Using this example

Using `mosquitto-cli` subscribe to the `zilla` topic.

```bash
docker compose -p zilla-mqtt-kafka-proxy-cache exec -T mosquitto-cli \
    mosquitto_sub --url mqtt://zilla.examples.dev:7183/zilla --debug
```

output:

```text
Client null sending CONNECT
Client null received CONNACK (0)
Client null sending SUBSCRIBE (Mid: 1, Topic: zilla, QoS: 0, Options: 0x00)
Client null received SUBACK
Subscribed (mid: 1): 0
Client null received PUBLISH (d0, q0, r0, m0, 'zilla', ... (12 bytes))
Hello Zilla!
```

In a separate session, publish a message on the `zilla` topic.

```bash
docker compose -p zilla-mqtt-kafka-proxy-cache exec -T mosquitto-cli \
    mosquitto_pub --url mqtt://zilla.examples.dev:7183/zilla --message 'Hello Zilla!' --debug
```

output:

```
Client null sending CONNECT
Client null received CONNACK (0)
Client null sending PUBLISH (d0, q0, r0, m1, 'zilla', ... (12 bytes))
Client null sending DISCONNECT
```

The published message is also produced to the `mqtt-messages` Kafka topic.

```bash
docker compose -p zilla-mqtt-kafka-proxy-cache exec -T kafka \
    /opt/kafka/bin/kafka-console-consumer.sh --bootstrap-server kafka.examples.dev:29092 \
    --topic mqtt-messages --from-beginning --timeout-ms 10000
```

output:

```text
Hello Zilla!
```

### Delivery stays local

The subscribers are served by Zilla, not by Kafka, so messages are still delivered while Kafka is unavailable. Pause the Kafka broker, then subscribe and publish again.

```bash
docker compose -p zilla-mqtt-kafka-proxy-cache pause kafka
```

The messages published in the meantime are produced to Kafka once the broker is available again.

```bash
docker compose -p zilla-mqtt-kafka-proxy-cache unpause kafka
```

## Teardown

To remove any resources created by the Docker Compose stack, use:

```bash
docker compose down
```
