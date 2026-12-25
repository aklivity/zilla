# a2a.proxy.jwt

Fronts two [A2A](https://a2a-protocol.org) agents, `weather` and `travel`, behind one endpoint on port `7119`,
authenticates callers with JWT bearer tokens, and uses the token's scopes to decide which agent each caller may
reach. Zilla also forwards the caller's own credential to the agent. It is the A2A counterpart of
[`mcp.proxy.jwt`](../mcp.proxy.jwt) and adds JWT authentication to [`a2a.proxy`](../a2a.proxy).

```text
                  ┌──────────────────────────────── Zilla ─────────────────────────────────┐
                  │                                                  ┌─ a2a(client) ───► weather-agent:8080
client ─ Bearer ─►│ tcp(7119) → http(jwt) → a2a(server, jwt) → a2a(proxy) ─┤  agents:weather
                  │                                   guarded routes  └─ a2a(client) ───► travel-agent:8080
                  └──────────────────────────────────────────────────────  agents:travel
```

| Binding | Kind | Role in this example |
| --- | --- | --- |
| `http` | `server` | Authenticates the `Authorization` header with the `authn_jwt` guard, so agent card requests carry the caller's identity |
| `a2a` | `server` | Authenticates JSON-RPC requests with `options.authorization` and answers `401` for an invalid token |
| `a2a` | `proxy` | `routes[].guarded` requires `agents:<slug>` for each agent; `options.cache.authorization` is the credential used to fetch the agent cards |
| `a2a` | `client` | `options.authorization` forwards the caller's own token to the agent as `Authorization: Bearer <token>` |

## Authorization model

The token's `scope` claim is a space-separated list of roles, matched against the roles each `guarded` route requires.

| Route | Requires |
| --- | --- |
| `weather` agent | `agents:weather` |
| `travel` agent | `agents:travel` |

| Request | Response |
| --- | --- |
| Scoped token for the agent | The agent answers |
| Token scoped to the other agent, or valid but without an agent scope | `403` with `www-authenticate: Bearer realm="a2a", scope="agents:<slug>", error="insufficient_scope"` |
| No token | `401` with the bare challenge `www-authenticate: Bearer realm="a2a"` (RFC 6750: no credentials were presented, so there is no error code) |
| Token that does not validate | `401` with `www-authenticate: Bearer error="invalid_token"` |

A rejected request is answered by Zilla and never reaches the agent.

### Agent card

`GET /a2a/{slug}/.well-known/agent-card.json` is gated by the same route scopes. The `a2a` server does not read the
`Authorization` header on a card request itself, so the `http` server binding authenticates it (`options.authorization`
in [etc/zilla.yaml](etc/zilla.yaml)) and passes the identity on:

- with the agent's scope the card is served from the proxy's cache
- without a token, with a token for the other agent, or with a token that does not validate, the answer is `403`
  (the `http` server treats an invalid token as no identity, so the card path never answers `401`)

The proxy fetches each card from the agent itself, not as the caller, so `options.cache.authorization` gives it a
credential that satisfies the guarded routes. The example commits a long-lived service token (scopes `agents:weather
agents:travel`, signed with [private.pem](private.pem)) for that. Without it the guarded routes reject the proxy's own
fetch and the card request fails with `502`. Replace it with your own service credential outside this example.

The cache fetch of the agent card carries no `Authorization` header to the agent: the `a2a` client attaches
credentials to JSON-RPC calls only.

## Forwarding the caller's credential

Each `a2a` client sets `options.authorization` with the same `authn_jwt` guard. Its `credentials` pattern
`Bearer {credentials}` resolves to the token validated for the request, so the agent receives exactly the JWT the
caller presented. The mock agents record the method and `Authorization` header of every call and list them at
`/requests`:

```bash
docker compose exec weather-agent wget -qO- http://127.0.0.1:8080/requests
```

```text
agent-card -
SendMessage Bearer eyJhbGciOiJSUzI1NiIsImtpZCI6ImV4YW1wbGUifQ...
```

## Push notifications

The weather agent supports [A2A push notifications](../a2a.proxy#push-notifications): it posts task updates to a
webhook the caller registers, and a small [`webhook`](webhook/server.mjs) service records what it receives. This
example adds the authorization that push needs.

- The registration is a JSON-RPC call, so it carries the caller's token like any other. A push configuration is scoped
  to the caller's identity, the `sub` claim of the token. Another caller, even one with the same scope, cannot read,
  list or delete it.
- The agent's callback is made by the agent, not by a caller, so it carries no token. The `http` server binding routes
  the callback path `/agents/push/*` to the `a2a` `client` binding before the `/a2a/*` route that is guarded, so the
  agent can reach it without a JWT. Zilla accepts a callback only for a registration it holds.

```yaml
north_http_server:
  type: http
  kind: server
  options:
    authorization:
      authn_jwt:
        credentials:
          headers:
            authorization: Bearer {credentials}
  routes:
    - when:
        - headers:
            :path: /agents/push/*
      exit: south_weather_client
    - when:
        - headers:
            :path: /a2a/*
      exit: north_a2a_server
```

The `a2a` `server` binding has `options.push` with the webhook client `exit`, the `allow` list and the `store`, and the
weather `client` binding has `options.push` with its callback `url` and `path` and the same `store`.

Mint tokens for two callers, register a webhook as the first, and the second does not see it:

```bash
export ALICE=$(docker compose run --rm -T client mint "agents:weather" alice)
export BOB=$(docker compose run --rm -T client mint "agents:weather" bob)

curl http://localhost:7119/a2a/weather \
  -H "authorization: Bearer $ALICE" \
  -H 'content-type: application/json' -H 'accept: application/json' -H 'a2a-version: 1.0' \
  -d '{"jsonrpc":"2.0","id":1,"method":"SendMessage","params":{"message":{"messageId":"m-5","role":"ROLE_USER","parts":[{"text":"work: long running"}]}}}'

curl http://localhost:7119/a2a/weather \
  -H "authorization: Bearer $ALICE" \
  -H 'content-type: application/json' -H 'accept: application/json' -H 'a2a-version: 1.0' \
  -d '{"jsonrpc":"2.0","id":1,"method":"CreateTaskPushNotificationConfig","params":{"taskId":"weather-task-1","configId":"c-1","config":{"url":"http://webhook:8080/hook","token":"tok-alice"}}}'

curl http://localhost:7119/a2a/weather \
  -H "authorization: Bearer $BOB" \
  -H 'content-type: application/json' -H 'accept: application/json' -H 'a2a-version: 1.0' \
  -d '{"jsonrpc":"2.0","id":1,"method":"ListTaskPushNotificationConfigs","params":{"taskId":"weather-task-1"}}'
```

Cancel the task as the first caller, then read what the webhook received. Each line is the notification token, the
authorization header and the body:

```bash
curl http://localhost:7119/a2a/weather \
  -H "authorization: Bearer $ALICE" \
  -H 'content-type: application/json' -H 'accept: application/json' -H 'a2a-version: 1.0' \
  -d '{"jsonrpc":"2.0","id":1,"method":"CancelTask","params":{"id":"weather-task-1"}}'

curl http://localhost:7120/received
```

## Requirements

- docker compose
- Zilla image with the `a2a` binding (this example needs `ZILLA_INCUBATOR_ENABLED`, which `compose.yaml` sets)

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

It starts a one-off `verify` container inside the stack that mints the tokens it needs with
[clients/mint.mjs](clients/mint.mjs) and runs [etc/test/verify.sh](etc/test/verify.sh). It checks that:

- a token scoped to one agent reaches only that agent, and is rejected on the other with `403`
- a request with no token is answered with `401` and a bare `Bearer realm="a2a"` challenge, and a malformed token with `401`
- `SendMessage`, `SendStreamingMessage`, `GetTask` and `CancelTask` work with a scoped token
- the agent card is served with the agent's scope and refused otherwise
- the weather agent card advertises push notifications, and the webhook receives the completed state for an inline push
  configuration and the canceled state for one created with `CreateTaskPushNotificationConfig`, each with the token
  registered
- a push configuration registered by one caller cannot be read, listed or deleted by another, and a push request with
  no token is rejected with `401`
- the callback path answers without a token, and an inline push to the travel agent, which has no push, is refused
  with `-32003`
- each agent received the caller's own JWT and no rejected call reached an agent

To drive the gateway by hand, use the on-demand `client` service. Tokens are signed with the RSA key in
[private.pem](private.pem), whose public half is in `guards.authn_jwt.options.keys` of
[etc/zilla.yaml](etc/zilla.yaml).

### Mint a JWT

```bash
export JWT_TOKEN=$(docker compose run --rm -T client mint "agents:weather")
```

`EXPIRATION` overrides the default one-day lifetime, for example `-e EXPIRATION=1h`.

### Call the agents

```bash
curl http://localhost:7119/a2a/weather \
  -H "authorization: Bearer $JWT_TOKEN" \
  -H 'content-type: application/json' -H 'accept: application/json' -H 'a2a-version: 1.0' \
  -d '{"jsonrpc":"2.0","id":1,"method":"SendMessage","params":{"message":{"messageId":"m-1","role":"ROLE_USER","parts":[{"text":"What is the weather in New York?"}]}}}'
```

The same token on `/a2a/travel` is answered with `403`:

```bash
curl -i http://localhost:7119/a2a/travel \
  -H "authorization: Bearer $JWT_TOKEN" \
  -H 'content-type: application/json' -H 'accept: application/json' -H 'a2a-version: 1.0' \
  -d '{"jsonrpc":"2.0","id":1,"method":"SendMessage","params":{"message":{"messageId":"m-1","role":"ROLE_USER","parts":[{"text":"Which flight leaves today?"}]}}}'
```

Read an agent card:

```bash
curl -H "authorization: Bearer $JWT_TOKEN" http://localhost:7119/a2a/weather/.well-known/agent-card.json
```

[clients/client.mjs](clients/client.mjs) reads the card and calls `SendMessage` and `SendStreamingMessage` for both
agents, printing each status. It sends `JWT_TOKEN` when set:

```bash
docker compose run --rm -T -e JWT_TOKEN client client
```

## Teardown

```bash
docker compose down -v
```

## References

- [Zilla docs -- `jwt` guard](https://docs.aklivity.io/zilla/latest/reference/config/guards/jwt.html)
- [A2A protocol](https://a2a-protocol.org)
