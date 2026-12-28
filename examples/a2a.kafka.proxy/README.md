# a2a.kafka.proxy

Carries [A2A](https://a2a-protocol.org) requests over [Apache Kafka](https://kafka.apache.org). Two Zilla instances
share a Kafka broker: the *gateway* authenticates callers over HTTP and writes each request to a Kafka topic, and the
*agent* instance reads the topic, calls the real agent and writes the reply back through Kafka to the waiting caller.
The caller's JWT travels across Kafka with the request, and the agent instance validates it again before the agent
is called.

```text
              ┌──────────────────────── Zilla (gateway) ─────────────────────────┐
client ─Bearer─►│ tcp(7119) → http(jwt) → a2a(server, jwt) → a2a-kafka(proxy, jwt) ─┼─► a2a-requests ─┐
client ◄────────│                                                                   │◄─ a2a-replies ◄─┤  Kafka
              └───────────────────────────────────────────────────────────────────┘                 │
              ┌──────────────────────── Zilla (agent) ────────────────────────────┐                 │
              │ kafka-a2a(remote_server, jwt) → a2a(client, jwt) → http ──► weather-agent:8080      │
              └─────────────────────────────────────────────────────────────────────◄──────────────┘
```

| Binding | Kind | Role in this example |
| --- | --- | --- |
| `http` | `server` | Authenticates the `Authorization` header with the `authn_jwt` guard |
| `a2a` | `server` | Authenticates JSON-RPC requests and answers `401` for a missing or invalid token |
| `a2a-kafka` | `proxy` | Produces each request to `a2a-requests` and waits for the reply on `a2a-replies`; `options.authorization` puts the validated credentials in the `zilla:credentials` record header |
| `kafka-a2a` | `remote_server` | Consumes `a2a-requests`, validates the `zilla:credentials` header with its own `authn_jwt` guard, rejects the request when it does not validate, and produces the reply to `a2a-replies` |
| `a2a` | `client` | Calls the agent, forwarding the validated token as `Authorization: Bearer <token>` |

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

The topics `a2a-requests` and `a2a-replies` are required in `options.correlation.topics` of the `a2a-kafka` binding,
and `a2a-requests` in `options.topics` of the `kafka-a2a` binding, with no defaults, and are created by the
`kafka-init` service, with four partitions each.

## Requirements

- docker compose
- Zilla image with the `a2a-kafka` and `kafka-a2a` bindings (this example needs `ZILLA_INCUBATOR_ENABLED`, which
  `compose.yaml` sets)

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
- a request with no token, or a malformed token, is answered with `401`
- the agent received the caller's own JWT after the Kafka round trip, and no call reached it without a credential

`verify-kafka` ([etc/test/verify-kafka.sh](etc/test/verify-kafka.sh)) reads the topics with the Kafka console tools and
checks that:

- the request record carries the token in the `zilla:credentials` header
- a record written straight to `a2a-requests` with an invalid token, or with no token, is rejected by `kafka-a2a`
  with `Unauthorized` and never reaches the agent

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

## Teardown

```bash
docker compose down -v
```

## References

- [Zilla docs -- `jwt` guard](https://docs.aklivity.io/zilla/latest/reference/config/guards/jwt.html)
- [A2A protocol](https://a2a-protocol.org)
