# a2a.proxy.discover

Fronts five [A2A](https://a2a-protocol.org) agents behind one endpoint and adds a discovery agent that finds them.
A caller sends a query to the `discovery` agent and Zilla searches the cached agent cards by keyword. It is the A2A
counterpart of [`mcp.proxy.search`](../mcp.proxy.search), and builds on [`a2a.proxy`](../a2a.proxy).

One mock A2A server ([`agents/server.mjs`](agents/server.mjs)) hosts the agents, each with its own slug and agent card:

| Slug | Agent | Skill tags |
| --- | --- | --- |
| `weather` | Weather Agent | `weather`, `forecast` |
| `flights` | Flight Agent | `travel`, `airline` |
| `hotels` | Hotel Agent | `travel`, `accommodation` |
| `cars` | Car Rental Agent | `travel`, `vehicle` |
| `news` | News Agent | `news`, `headlines` |

```text
                  ┌─────────────────────────────── Zilla ────────────────────────────────┐
                  │                                       ┌─ discovery agent (keyword search over cached cards)
A2A client ─────► │ tcp(7118) → http → a2a(server) → a2a(proxy) ─┤
                  │                    /a2a/{slug}                └─ a2a(client) × 5 ───► agents:8080
                  └──────────────────────────────────────────────────────────────────────┘
```

| Binding | Kind | Role in this example |
| --- | --- | --- |
| `tcp` | `server` | Listens on port `7118` |
| `http` | `server` | Terminates HTTP/1.1 |
| `a2a` | `server` | Serves the agent card and JSON-RPC under `options.url`; the first path segment after it is the agent slug |
| `a2a` | `proxy` | `routes[].when.agent` selects the client by slug; `options.cache.store` caches agent cards in the `memory` store; `options.discovery` serves the discovery agent |
| `a2a` | `client` | `options.server` is the A2A base URL of the agents, one client per agent |

## Discovery agent

`options.discovery.agent` names the slug of the discovery agent (default `discovery`). It is not routed to a backend:
the proxy answers it itself from the cards it has cached, so a `memory` store is required (`options.cache.store`).
`options.discovery.search` configures the search: `type: keyword` and `limit: 2`, the most agents one query returns.

| Request | Path |
| --- | --- |
| Discovery agent card | `GET /a2a/discovery/.well-known/agent-card.json` |
| Find agents | `POST /a2a/discovery`, method `SendMessage` |

The query is the `data` part `{"query": "...", "limit": N}` of the message; if there is no `query`, the text parts are
joined and used instead. `limit` is optional and is capped at the configured `limit`.

The reply is a `ROLE_AGENT` message with a text part summarizing the matches, such as `Found 2 agents: flights, hotels`,
and a `data` part `{"agents": [...]}`. Each match carries the agent slug, `name`, `description`, `skills` (`id` and
`name`), `protocolBinding`, `protocolVersion` and a relevance `score`, best first. A query that matches nothing returns
`No agents found` and an empty `agents` list. The fields searched are `name`, `description` and `skills` (skill id,
name, description, tags and examples).

A discovered agent is then called through the same endpoint with its slug.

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

It checks that an agent card is served from the backend, that a keyword query returns the matching agent with its
cached card details, that a text query works, that `limit` is honored and capped at the configured limit, that an
unmatched query returns no agents, and that a discovered agent can be called.

Or call the endpoint yourself.

Find agents for a query:

```bash
curl http://localhost:7118/a2a/discovery \
  -H 'content-type: application/json' -H 'accept: application/json' -H 'a2a-version: 1.0' \
  -d '{"jsonrpc":"2.0","id":1,"method":"SendMessage","params":{"message":{"messageId":"m-1","role":"ROLE_USER","parts":[{"data":{"query":"travel"}}]}}}'
```

The query matches three agents, so the configured `limit` of `2` applies. Ask for fewer with `limit`:

```bash
curl http://localhost:7118/a2a/discovery \
  -H 'content-type: application/json' -H 'accept: application/json' -H 'a2a-version: 1.0' \
  -d '{"jsonrpc":"2.0","id":1,"method":"SendMessage","params":{"message":{"messageId":"m-2","role":"ROLE_USER","parts":[{"data":{"query":"travel","limit":1}}]}}}'
```

Call a discovered agent:

```bash
curl http://localhost:7118/a2a/flights \
  -H 'content-type: application/json' -H 'accept: application/json' -H 'a2a-version: 1.0' \
  -d '{"jsonrpc":"2.0","id":1,"method":"SendMessage","params":{"message":{"messageId":"m-3","role":"ROLE_USER","parts":[{"text":"Which flight leaves today?"}]}}}'
```

[`client/client.mjs`](client/client.mjs) discovers agents for a query, then calls the best match:

```bash
docker compose run --rm -e QUERY=headlines client
```

## Teardown

```bash
docker compose down
```
