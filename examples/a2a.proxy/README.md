# a2a.proxy

Fronts two [A2A](https://a2a-protocol.org) agents, `weather` and `travel`, behind one endpoint. Zilla terminates
A2A JSON-RPC over HTTP on port `7118` and routes each request to its agent by the slug in the endpoint path. It is
the A2A counterpart of [`mcp.proxy`](../mcp.proxy).

Each agent is a small mock A2A agent ([`weather-agent`](weather-agent/server.mjs),
[`travel-agent`](travel-agent/server.mjs)) with its own agent card. They answer `SendMessage`,
`SendStreamingMessage`, `SubscribeToTask`, `GetTask` and `CancelTask`, and they send push notifications to the webhook
a caller registers. A small [`webhook`](webhook/server.mjs) receiver records what it is sent.

```text
                  ┌─────────────────────────────── Zilla ────────────────────────────────┐
                  │                                                  ┌─ a2a(client) ◄──► weather-agent:8080
A2A client ─────► │ tcp(7118) → http → a2a(server) → a2a(proxy) ─────┤       ▲
                  │                    /a2a/{slug}     by agent slug └─ a2a(client) ◄──► travel-agent:8080
                  │                                                          ▲
                  │             tcp(7128) → http ─ /push/{slug}/* ───────────┘ push callbacks from the agents
                  │
                  │ a2a(server) ──── http(client) ───► webhook:8080          push notifications to the caller
                  └──────────────────────────────────────────────────────────────────────┘
```

| Binding | Kind | Role in this example |
| --- | --- | --- |
| `tcp` | `server` | Listens on port `7118` |
| `http` | `server` | Terminates HTTP/1.1 |
| `a2a` | `server` | Serves the agent card and JSON-RPC; the last path segment is the agent slug; `options.push` delivers push notifications to the caller's webhook |
| `a2a` | `proxy` | `routes[].when.agent` selects the client by slug; `options.cache.store` caches agent cards in the `memory` store |
| `a2a` | `client` | `options.server` is the agent's A2A base URL, one client per agent; `options.push` is the callback URL the agent posts task events to |
| `tcp` | `server` | Listens on port `7128` for the agents' push callbacks |
| `http` | `server` | Routes each callback by path to the `a2a` client of that agent |

## Agent slug

The `a2a` server derives the agent slug from the request path, ignoring the query string and a trailing `/.well-known/agent-card.json`. The agent card advertises the scheme, authority and path of the request:

| Request | Path |
| --- | --- |
| Agent card | `GET /a2a/{slug}/.well-known/agent-card.json` |
| JSON-RPC | `POST /a2a/{slug}` |

A request for a slug with no route, such as `/a2a/unknown`, is answered with `404`.

## Push notifications

A caller registers a webhook for a task with `CreateTaskPushNotificationConfig`, or inline with `SendMessage`, and
receives the task events as `POST` requests to that URL. `DeleteTaskPushNotificationConfig` stops them.

```text
caller ── CreateTaskPushNotificationConfig ──► a2a(server) ──► a2a(proxy) ──► a2a(client) ──► agent
                                                     ▲                            │  registers its own callback URL
                                                     │                            ▼
webhook ◄── POST  ◄─────────────────────  a2a(server) ◄── a2a(client) ◄── http ◄── agent posts a task event
```

Zilla never gives the agent the caller's webhook. The `a2a` client registers its own callback URL with the agent,
`options.push.url`, followed by an id for the registration, and a notification token that only that registration
knows. The agent posts each task event to the callback, and Zilla forwards it to the caller's webhook with the
`x-a2a-notification-token` header set to the token the caller registered.

`options.push.store` keeps the registrations. The callback needs a listener the agents can reach, so `tcp(7128)` and
an `http` server route each agent's callback path to its `a2a` client. A callback is accepted only if its
`:scheme`, `:authority` and `:path` match `options.push.url` and it carries the notification token of an existing
registration. Anything else is answered with `404`.

The `a2a` server delivers the notifications to the webhooks through `options.push.exit`. `options.push.allow` lists
the webhook URLs a caller may register. The `webhook` service lives on a private address, so it is listed
explicitly. Without `allow`, a webhook that resolves to a private address is refused.

## Requirements

- docker compose
- curl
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

It checks, for both agents, that the agent card is served and that a blocking `SendMessage` and a streaming
`SendStreamingMessage` work. On a long-running task it checks `GetTask`, `SubscribeToTask` (the agent sees the
subscription close when the caller disconnects) and `CancelTask`. It registers a webhook, checks the task progress
and the terminal state arrive with the registration token and that nothing arrives after the config is deleted, and
that an unknown slug, or a callback for an unknown registration or with the wrong token, is rejected.

Or call the endpoint yourself.

Read the agent card:

```bash
curl http://localhost:7118/a2a/weather/.well-known/agent-card.json
```

Send a blocking message:

```bash
curl http://localhost:7118/a2a/weather \
  -H 'content-type: application/json' -H 'accept: application/json' -H 'a2a-version: 1.0' \
  -d '{"jsonrpc":"2.0","id":1,"method":"SendMessage","params":{"message":{"messageId":"m-1","role":"ROLE_USER","parts":[{"text":"What is the weather in New York?"}]}}}'
```

Stream a message to the other agent:

```bash
curl -N http://localhost:7118/a2a/travel \
  -H 'content-type: application/json' -H 'accept: text/event-stream' -H 'a2a-version: 1.0' \
  -d '{"jsonrpc":"2.0","id":1,"method":"SendStreamingMessage","params":{"message":{"messageId":"m-2","role":"ROLE_USER","parts":[{"text":"Which flight leaves today?"}]}}}'
```

Start a task that keeps working, then read and cancel it. Both agents treat a message starting with `work:` as a
long-running task. Use the task `id` from the first reply:

```bash
curl http://localhost:7118/a2a/weather \
  -H 'content-type: application/json' -H 'accept: application/json' -H 'a2a-version: 1.0' \
  -d '{"jsonrpc":"2.0","id":1,"method":"SendMessage","params":{"message":{"messageId":"m-3","role":"ROLE_USER","parts":[{"text":"work: long running"}]}}}'

curl http://localhost:7118/a2a/weather \
  -H 'content-type: application/json' -H 'accept: application/json' -H 'a2a-version: 1.0' \
  -d '{"jsonrpc":"2.0","id":1,"method":"GetTask","params":{"id":"weather-task-1"}}'

curl http://localhost:7118/a2a/weather \
  -H 'content-type: application/json' -H 'accept: application/json' -H 'a2a-version: 1.0' \
  -d '{"jsonrpc":"2.0","id":1,"method":"CancelTask","params":{"id":"weather-task-1"}}'
```

Repeat the first request to start another long-running task and subscribe to its `id`, `weather-task-2` if you ran the
requests above once. Press Ctrl+C to disconnect. The agent logs that the subscription was closed:

```bash
curl -N http://localhost:7118/a2a/weather \
  -H 'content-type: application/json' -H 'accept: text/event-stream' -H 'a2a-version: 1.0' \
  -d '{"jsonrpc":"2.0","id":1,"method":"SubscribeToTask","params":{"id":"weather-task-2"}}'

docker compose logs weather-agent
```

Register the `webhook` service for that task and read what it received. The agent reports progress on a
long-running task every second, and the webhook records each notification:

```bash
curl http://localhost:7118/a2a/weather \
  -H 'content-type: application/json' -H 'accept: application/json' -H 'a2a-version: 1.0' \
  -d '{"jsonrpc":"2.0","id":1,"method":"CreateTaskPushNotificationConfig","params":{"taskId":"weather-task-2","configId":"hook-1","config":{"url":"http://webhook:8080/hooks/weather","token":"my-secret"}}}'

docker compose exec webhook wget -qO- http://127.0.0.1:8080/received

curl http://localhost:7118/a2a/weather \
  -H 'content-type: application/json' -H 'accept: application/json' -H 'a2a-version: 1.0' \
  -d '{"jsonrpc":"2.0","id":1,"method":"DeleteTaskPushNotificationConfig","params":{"taskId":"weather-task-2","id":"hook-1"}}'
```

[`client/client.mjs`](client/client.mjs) does the card, `SendMessage` and `SendStreamingMessage` calls for both
agents:

```bash
docker compose run --rm client
```

## Teardown

```bash
docker compose down
```
