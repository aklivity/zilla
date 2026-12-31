# a2a.kafka.proxy

Carries [A2A](https://a2a-protocol.org) requests and push notifications over [Apache Kafka](https://kafka.apache.org).
Two Zilla instances share a Kafka broker: the *gateway* authenticates callers over HTTP and writes each request to a
Kafka topic, and the *agent* instance reads the topic, calls the real agent and writes the reply back through Kafka to
the waiting caller. The caller's JWT travels across Kafka with the request, and the agent instance validates it again
before the agent is called.

A caller can also register a webhook for a task. The agent calls back the agent instance, which writes each event to a
third topic, and the gateway delivers it to the webhook.

```text
request  client ──Bearer──► Zilla (gateway) ──► a2a-requests ──► Zilla (agent) ──► weather-agent:8080
reply    client ◄────────── Zilla (gateway) ◄── a2a-replies  ◄── Zilla (agent) ◄── weather-agent:8080
push     webhook ◄───────── Zilla (gateway) ◄── a2a-notifications   ◄── Zilla (agent) ◄── weather-agent:8080 (callback)

gateway  tcp(7119) → http(jwt) → a2a(server, jwt) → a2a(proxy, card cache) → a2a-kafka(proxy, jwt) → kafka
agent    kafka → kafka-a2a(remote_server, jwt) → a2a(client) → http client → weather-agent
callback tcp(7129) → http(server, jwt, role a2a:push) → a2a(client) → kafka-a2a → kafka
```

| Binding | Kind | Role in this example |
| --- | --- | --- |
| `http` | `server` | Authenticates the `Authorization` header with the `authn_jwt` guard |
| `a2a` | `server` | Authenticates JSON-RPC requests, answers `401` for a missing or invalid token, and delivers push notifications to the caller's webhook (`options.push`) |
| `a2a` | `proxy` | Holds the weather agent's card in a cache that it fills through Kafka, serves the card and the discovery agent from it, and relays every other call to `a2a-kafka` |
| `a2a-kafka` | `proxy` | Produces each request to `a2a-requests` and waits for the reply on `a2a-replies`; `options.authorization` puts the validated credentials in the `zilla:credentials` record header; consumes `a2a-notifications` and hands each notification to the `a2a` server that registered the webhook |
| `kafka-a2a` | `remote_server` | Consumes `a2a-requests`, validates the `zilla:credentials` header with its own `authn_jwt` guard, rejects the request when it does not validate, and produces the reply to `a2a-replies`; produces the agent's push notifications to `a2a-notifications` |
| `a2a` | `client` | Calls the agent, forwarding the validated token as `Authorization: Bearer <token>`; registers its own callback URL with the agent (`options.push`) and accepts the agent's callbacks |
| `tcp`, `http` | `server` | Listen on port `7129` of the agent instance for the agent's callbacks; `authn_jwt` validates the push credential and the route requires the `a2a:push` role |

## Credentials across Kafka

A Kafka record has no HTTP headers, so the gateway carries the caller's credentials as a record header. The
`a2a-kafka` proxy sets, with the same pattern the `a2a` server uses to read them:

```yaml
options:
  authorization:
    authn_jwt:
      credentials: "Bearer {credentials}"
```

and the request record on `a2a-requests` carries `zilla:credentials: Bearer <jwt>` beside `zilla:operation`,
`zilla:agent`, `zilla:reply-to` and `zilla:correlation-id`. The `kafka-a2a` binding of the agent instance has the same
`options.authorization` against its own `authn_jwt` guard ([etc/agent/zilla.yaml](etc/agent/zilla.yaml)), so a record
written to the topic by anything other than the gateway needs a token that validates too:

| Record | Result |
| --- | --- |
| Valid token in `zilla:credentials` | The agent is called with the same token; the task is returned on `a2a-replies` |
| Invalid token, or no `zilla:credentials` header | `kafka-a2a` answers `Unauthorized` on `a2a-replies` and the agent is never called |

The topics `a2a-requests`, `a2a-replies` and `a2a-notifications` are named in `options.topics` of each binding,
with no defaults, and are created by the `kafka-init` service, with four partitions each.

## Agent cards and discovery

An agent card is fetched with `GetAgentCard` and the authenticated extended card with `GetExtendedAgentCard`. Both travel
over `a2a-requests` and `a2a-replies` like any other call: `a2a-kafka` writes a record with the operation name in
`zilla:operation` and an empty value, and `kafka-a2a` of the agent instance answers it on `a2a-replies` with the card
the agent publishes. The `a2a` proxy in front of `a2a-kafka` keeps the weather agent's card in `options.cache`, fetched
through Kafka and refreshed every `options.cache.ttl`, and answers the discovery agent from the cards it holds:

```yaml
north_a2a_proxy:
  type: a2a
  kind: proxy
  options:
    cache:
      store: card_store
      authorization:
        authn_jwt:
          credentials: <long-lived jwt>
      discovery:
        agent: discovery
        search:
          type: keyword
          limit: 5
  routes:
    - when:
        - agent: weather
      exit: north_a2a_kafka_proxy
```

The proxy fills its cache with its own credential, `options.cache.authorization`, which travels in the
`zilla:credentials` header like a caller's token. The example commits a long-lived one with scope `agents:weather`,
signed with [private.pem](private.pem) like the caller tokens. A card request waits in `a2a-requests` until an agent
instance consumes it; the proxy gives up after its lease and retries, so discovery lists only the agents that have
answered.

## Push notifications

A caller registers a webhook for a task with `CreateTaskPushNotificationConfig`, or inline with `SendMessage`, and
receives the task events as `POST` requests to that URL. `DeleteTaskPushNotificationConfig` stops them.

The registration is an ordinary request, so it travels through `a2a-requests` like any other. The agent never sees the
caller's webhook. The `a2a` client registers its own callback URL with the agent, `options.push.url` followed by an id
for the registration, together with a notification token that only that registration knows. The events then take the
reverse route:

1. The agent calls back `http://zilla-agent:7129/push/weather/<id>` for each event, with the credential it was given.
2. The agent instance's `http` server validates that credential with `authn_jwt`, the route requires the `a2a:push`
   role, and the `a2a` client accepts the callback only for a registered id and notification token.
3. `kafka-a2a` produces the notification to `a2a-notifications`, keyed by task.
4. `a2a-kafka` of the gateway consumes `a2a-notifications`, validates the credential in the record, and opens the delivery on
   the `a2a` server binding that registered the webhook.
5. The `a2a` server posts the event to the caller's webhook with the `x-a2a-notification-token` header set to the
   token the caller registered.

### Credentials

| Credential | Issued to | Presented to | Validated by |
| --- | --- | --- | --- |
| Caller's JWT, scope `agents:weather` | the caller | gateway `http` server, then in `zilla:credentials` of each request record | `authn_jwt` of the gateway, again by `kafka-a2a` of the agent instance, and forwarded to the agent |
| Push credential, JWT with scope `a2a:push` | the agent, in the push config it receives | the agent instance's callback listener, then in `zilla:credentials` of each `a2a-notifications` record | `authn_jwt` of the agent instance (`west_http_server`) and of the gateway (`a2a-kafka`) |
| Notification token | the agent, per registration | the callback, in `x-a2a-notification-token` | the `a2a` client, against its registration |
| Caller's webhook token | the caller, at registration | the caller's webhook, delivered by the `a2a` server | the webhook |

The push credential is fixed: every registration hands the agent the same JWT, written in
`options.push.authorization` of the agent instance's `a2a` client as `Bearer <jwt>`. Because the credential has no
`{credentials}` placeholder, it is used as written and the caller's token is not involved. The example commits a
long-lived one, signed with [private.pem](private.pem) like the caller tokens. To use another, mint it with the `client`
service and paste it into [etc/agent/zilla.yaml](etc/agent/zilla.yaml):

```bash
docker compose run --rm -T -e EXPIRATION=100y client mint "a2a:push"
```

`options.push.authorization` names the guard on both sides of the `a2a-notifications` topic. `kafka-a2a` writes the
credentials of the callback's session into the record, and `a2a-kafka` validates them again with the gateway's guard
before it opens the delivery. Left out, notifications carry no credentials and are delivered without an
authorization, so a registration that needs only the notification token also works over Kafka.

`a2a-kafka` writes the registration to the `zilla:push-id` header of the request record, as the gateway's reply-to and
the registration's correlation id joined by `/`. `kafka-a2a` hands it to the `a2a` client as the registration's
correlation id and writes it back unchanged on each notification record, so it keeps no state per registration and
needs no vault. Push is on only when `options.topics.notifications` is set on both bindings; without it a push
registration is rejected as not supported and the `a2a-notifications` topic need not exist.

The `a2a` server delivers through `options.push.exit`, and `options.push.allow` lists the webhook URLs a caller may
register. The `webhook` service lives on a private address, so it is listed explicitly. `options.push.store` of each
`a2a` binding keeps the registrations.

## Requirements

- docker compose
- Zilla `2.9.0-rc12` or later image with the `a2a-kafka` and `kafka-a2a` bindings

## Setup

```bash
docker compose up -d
```

Set `ZILLA_VERSION` to use a specific image, for example `ZILLA_VERSION=develop-SNAPSHOT`.

## Verify

Run the automated check that the build workflow uses:

```bash
./.github/test.sh
```

It runs two one-off containers inside the stack. `verify` ([etc/test/verify.sh](etc/test/verify.sh)) checks that:

- a request with a valid token returns a completed task from the agent through Kafka
- the agent card is served through the gateway, the discovery agent finds the weather agent by keyword and returns no
  agents for a query nothing matches, and `GetExtendedAgentCard` returns the extended card, all through Kafka
- a request with no token, or a malformed token, is answered with `401`
- the agent received the caller's own JWT after the Kafka round trip, and no call reached it without a credential
- `GetTask`, `SendStreamingMessage` (to its completion) and `CancelTask` work through Kafka
- `SubscribeToTask` streams the working task, and when the caller disconnects the cancel crosses Kafka: the agent sees
  its subscription stream closed by the caller while the task keeps working
- a webhook registered with `CreateTaskPushNotificationConfig` or inline with `SendMessage` receives the task progress
  and the terminal state with the registration token, the agent is given the callback URL and the fixed push credential
  and never sees the webhook, and the webhook receives nothing more after the delete

`verify-kafka` ([etc/test/verify-kafka.sh](etc/test/verify-kafka.sh)) reads the topics with the Kafka console tools and
checks that:

- the request record carries the token in the `zilla:credentials` header
- the agent card and extended agent card requests are records with an empty value on `a2a-requests`, and the card comes
  back on `a2a-replies`
- a record written straight to `a2a-requests` with an invalid token, or with no token, is rejected by `kafka-a2a`
  with `Unauthorized` and never reaches the agent
- the `a2a-notifications` records carry the push id and the push credential
- a callback to the agent instance's listener without the push credential (`401`), with a malformed one (`403`), with
  a token that lacks the `a2a:push` role (`404`), with the wrong notification token or for an unknown id (`404`) is
  rejected and nothing is produced to `a2a-notifications` or delivered to a webhook, while a callback with the push credential
  and the notification token is accepted, produced to `a2a-notifications` once and delivered to the webhook once

To drive the gateway by hand, use the on-demand `client` service. Tokens are signed with the RSA key in
[private.pem](private.pem), whose public half is in `guards.authn_jwt.options.keys` of both
[etc/gateway/zilla.yaml](etc/gateway/zilla.yaml) and [etc/agent/zilla.yaml](etc/agent/zilla.yaml).

### Mint a JWT

```bash
export JWT_TOKEN=$(docker compose run --rm -T client mint "agents:weather")
```

`EXPIRATION` overrides the default one-day lifetime, for example `-e EXPIRATION=1h`.

### Call the agent

```bash
curl http://localhost:7119/a2a/weather \
  -H "authorization: Bearer $JWT_TOKEN" \
  -H 'content-type: application/json' -H 'accept: application/json' -H 'a2a-version: 1.0' \
  -d '{"jsonrpc":"2.0","id":1,"method":"SendMessage","params":{"message":{"messageId":"m-1","role":"ROLE_USER","parts":[{"text":"What is the weather in New York?"}]}}}'
```

Without the `authorization` header the same call is answered with `401`.

### Read the request from Kafka

```bash
docker compose exec kafka /opt/kafka/bin/kafka-console-consumer.sh \
  --bootstrap-server kafka.examples.dev:29092 --topic a2a-requests --from-beginning --timeout-ms 5000 \
  --property print.headers=true
```

The `zilla:credentials` header holds the token the caller presented.

The mock agent lists the method and `Authorization` header of every call it receives:

```bash
docker compose exec weather-agent wget -qO- http://127.0.0.1:8080/requests
```

### Push a task's events to a webhook

Start a long-running task, register the `webhook` service for it and read what it received. The agent reports progress
on a `work:` task every second. Use the task `id` from the first reply:

```bash
curl http://localhost:7119/a2a/weather \
  -H "authorization: Bearer $JWT_TOKEN" \
  -H 'content-type: application/json' -H 'accept: application/json' -H 'a2a-version: 1.0' \
  -d '{"jsonrpc":"2.0","id":1,"method":"SendMessage","params":{"message":{"messageId":"m-3","role":"ROLE_USER","parts":[{"text":"work: long running"}]}}}'

curl http://localhost:7119/a2a/weather \
  -H "authorization: Bearer $JWT_TOKEN" \
  -H 'content-type: application/json' -H 'accept: application/json' -H 'a2a-version: 1.0' \
  -d '{"jsonrpc":"2.0","id":1,"method":"CreateTaskPushNotificationConfig","params":{"taskId":"weather-task-1","configId":"hook-1","config":{"url":"http://webhook:8080/hooks/weather","token":"my-secret"}}}'

docker compose exec webhook wget -qO- http://127.0.0.1:8080/received
```

The agent lists the callback URL and credentials it was given, and the outcome of each callback it made:

```bash
docker compose exec weather-agent wget -qO- http://127.0.0.1:8080/push-configs
docker compose exec weather-agent wget -qO- http://127.0.0.1:8080/pushes
```

Read the notifications from Kafka. The `zilla:credentials` header holds the push credential:

```bash
docker compose exec kafka /opt/kafka/bin/kafka-console-consumer.sh \
  --bootstrap-server kafka.examples.dev:29092 --topic a2a-notifications --from-beginning --timeout-ms 5000 \
  --property print.headers=true
```

## Teardown

```bash
docker compose down -v
```

## References

- [Zilla docs -- `jwt` guard](https://docs.aklivity.io/zilla/latest/reference/config/guards/jwt.html)
- [A2A protocol](https://a2a-protocol.org)
