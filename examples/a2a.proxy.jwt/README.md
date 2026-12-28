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
| `a2a` | `server` | Authenticates JSON-RPC requests with `options.authorization` and answers `401` for an invalid token; `options.push` delivers push notifications to the caller's webhook |
| `a2a` | `proxy` | `routes[].guarded` requires `agents:<slug>` for each agent; `options.cache.authorization` is the credential used to fetch the agent cards |
| `a2a` | `client` | `options.authorization` forwards the caller's own token to the agent as `Authorization: Bearer <token>`; `options.push` is the callback URL the agent posts task events to |
| `tcp` | `server` | Listens on port `7129` for the agents' push callbacks |
| `http` | `server` | Routes each callback by path to the `a2a` client of that agent, without a guard |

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

A caller registers a webhook for a task with `CreateTaskPushNotificationConfig`, or inline with `SendMessage`, and
receives the task events as `POST` requests to that URL. `DeleteTaskPushNotificationConfig` stops them.

Registering and deleting a webhook are calls to the agent like any other, so they follow the same rules: the caller
needs the agent's scope, a token scoped to the other agent is answered with `403`, and the agent receives the
caller's own token.

The agent never sees the caller's webhook. The `a2a` client registers its own callback URL with the agent,
`options.push.url` followed by an id for the registration, and a notification token that only that registration knows.
The callback arrives on a separate listener that the agents reach, `tcp(7129)`, which has no guard: the agent is not
a caller and holds no JWT, so the notification token is the only credential on the callback. A callback is accepted
only if its `:scheme`, `:authority` and `:path` match `options.push.url` and it carries the notification token of an
existing registration. Anything else is answered with `404`. Zilla forwards each event to the caller's webhook
with the `x-a2a-notification-token` header set to the token the caller registered.

`options.push.store` keeps the registrations. The `a2a` server delivers to the webhooks through `options.push.exit`
and `options.push.allow` lists the webhook URLs a caller may register. The `webhook` service lives on a private
address, so it is listed explicitly.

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
- `SendMessage`, `SendStreamingMessage`, `GetTask`, `SubscribeToTask` and `CancelTask` work with a scoped token, and the
  agent sees a subscription close when the caller disconnects
- a webhook registered with a scoped token receives the task events, and the terminal state, with the registration
  token, and nothing after the config is deleted; a token scoped to the other agent cannot register one
- the agent card is served with the agent's scope and refused otherwise
- each agent received the caller's own JWT and no rejected call reached an agent
- a callback for an unknown registration is rejected with `404`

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

Start a long-running task, register the `webhook` service for it and read what it received. The agent reports
progress on a long-running task every second. Use the task `id` from the first reply:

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
