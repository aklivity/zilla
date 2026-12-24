# a2a.proxy

Fronts two [A2A](https://a2a-protocol.org) agents, `weather` and `travel`, behind one endpoint. Zilla terminates
A2A JSON-RPC over HTTP on port `7118` and routes each request to its agent by the slug in the endpoint path. It is
the A2A counterpart of [`mcp.proxy`](../mcp.proxy).

Each agent is a small mock A2A agent ([`weather-agent`](weather-agent/server.mjs),
[`travel-agent`](travel-agent/server.mjs)) with its own agent card. They answer `SendMessage`,
`SendStreamingMessage`, `GetTask` and `CancelTask`. The weather agent also supports
[push notifications](#push-notifications): it posts task updates to a webhook, and a small
[`webhook`](webhook/server.mjs) service records what it receives.

```text
                  ┌─────────────────────────────── Zilla ────────────────────────────────┐
                  │                                                  ┌─ a2a(client) ───► weather-agent:8080
A2A client ─────► │ tcp(7118) → http → a2a(server) → a2a(proxy) ─────┤
                  │                    /a2a/{slug}     by agent slug └─ a2a(client) ───► travel-agent:8080
                  └──────────────────────────────────────────────────────────────────────┘
```

| Binding | Kind | Role in this example |
| --- | --- | --- |
| `tcp` | `server` | Listens on port `7118` |
| `http` | `server` | Terminates HTTP/1.1 |
| `a2a` | `server` | Serves the agent card and JSON-RPC; the last path segment is the agent slug. `options.push` delivers push notifications to callers' webhooks |
| `a2a` | `proxy` | `routes[].when.agent` selects the client by slug; `options.cache.store` caches agent cards in the `memory` store |
| `a2a` | `client` | `options.server` is the agent's A2A base URL, one client per agent. `options.push` is the callback address registered with the agent |

## Agent slug

The `a2a` server derives the agent slug from the request path, ignoring the query string and a trailing `/.well-known/agent-card.json`. The agent card advertises the scheme, authority and path of the request:

| Request | Path |
| --- | --- |
| Agent card | `GET /a2a/{slug}/.well-known/agent-card.json` |
| JSON-RPC | `POST /a2a/{slug}` |

A request for a slug with no route, such as `/a2a/unknown`, is answered with `404`.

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
`SendStreamingMessage` work. It also checks `GetTask` and `CancelTask` on a long-running task, and that an unknown
slug is rejected. For push notifications it checks that the weather card advertises `pushNotifications`, that a
webhook receives the task updates for an inline push configuration and for a push configuration created, read, listed
and deleted separately, and that a push request to the travel agent, which does not support push, is refused with
`-32003`.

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

[`client/client.mjs`](client/client.mjs) does the card, `SendMessage` and `SendStreamingMessage` calls for both
agents:

```bash
docker compose run --rm client
```

## Push notifications

An agent that runs a long task can notify the caller by webhook when the task changes state, instead of the caller
holding a stream open. Zilla offers push for an agent only when the agent card declares `pushNotifications` and the
gateway has `options.push`. The weather agent declares it. The travel agent does not, so Zilla refuses a push request
to it with the JSON-RPC error `-32003`.

The `a2a` `server` binding delivers the notifications and the `a2a` `client` binding receives the agent's callbacks:

```yaml
north_a2a_server:
  type: a2a
  kind: server
  options:
    push:
      exit: sys:http_client
      allow:
        - http://webhook:8080/*
      store: push_store
  exit: north_a2a_proxy
south_weather_client:
  type: a2a
  kind: client
  options:
    server: http://weather-agent:8080/a2a
    push:
      url: http://zilla.examples.dev:7118/agents/push
      path: /agents/push
      store: push_store
  exit: sys:http_client
```

- `push.exit` is the client binding that posts to webhooks, and `push.allow` limits the webhook URLs a caller can register.
- `push.url` is the address Zilla registers with the agent as its callback, and `push.path` is where the `client` binding
  receives the agent's call.
- `push.store` holds the registrations. Both bindings share the `memory` store in this example.

The agent calls Zilla back, so the `http` server binding routes the callback path to the `client` binding before the
`/a2a/*` route:

```yaml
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

Register a webhook with the message. The weather agent treats a message starting with `notify:` as a task that
completes half a second later:

```bash
curl http://localhost:7118/a2a/weather \
  -H 'content-type: application/json' -H 'accept: application/json' -H 'a2a-version: 1.0' \
  -d '{"jsonrpc":"2.0","id":1,"method":"SendMessage","params":{"message":{"messageId":"m-5","role":"ROLE_USER","parts":[{"text":"notify: forecast"}]},"configuration":{"taskPushNotificationConfig":{"url":"http://webhook:8080/hook","token":"my-token"}}}}'
```

The reply is a working task. Then read what the webhook received, a line per notification with the notification token,
the authorization header and the body:

```bash
curl http://localhost:7120/received
```

You can also register a webhook for a task that is already running, with `CreateTaskPushNotificationConfig`, and read it
back with `GetTaskPushNotificationConfig`, `ListTaskPushNotificationConfigs` and `DeleteTaskPushNotificationConfig`.
Use the task `id` from a `work:` message:

```bash
curl http://localhost:7118/a2a/weather \
  -H 'content-type: application/json' -H 'accept: application/json' -H 'a2a-version: 1.0' \
  -d '{"jsonrpc":"2.0","id":1,"method":"CreateTaskPushNotificationConfig","params":{"taskId":"weather-task-1","configId":"c-1","config":{"url":"http://webhook:8080/hook","token":"my-token"}}}'
```

## Teardown

```bash
docker compose down
```
