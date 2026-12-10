# a2a.openapi.proxy

Exposes an [OpenAPI](https://www.openapis.org) REST service as an [A2A](https://a2a-protocol.org) agent. Zilla
terminates A2A JSON-RPC over HTTP on port `7120`, and the `a2a-openapi` binding turns every operation of the OpenAPI
document into an agent skill. It is the A2A counterpart of [`mcp.openapi.proxy`](../mcp.openapi.proxy).

The REST service is a small mock Petstore ([`petstore`](petstore/server.mjs)) described by the OpenAPI document inlined
in [`etc/zilla.yaml`](etc/zilla.yaml). The `a2a-openapi` binding generates its own composite namespace from that
document, which internally uses the `a2a-http` binding, so there is nothing to hand-write for the skills, the agent
card or the HTTP requests.

```text
                  ┌──────────────────────────────── Zilla ─────────────────────────────────┐
A2A client ─────► │ tcp(7120) → http → a2a(server) → a2a-openapi(proxy) ──► sys:http_client ─┼──► petstore:4002
                  └──────────────────────────────────────────────────────────────────────────┘
                                                      │ skill matching
                                                      └──► tei:80 (embeddings)
```

| Binding | Kind | Role in this example |
| --- | --- | --- |
| `tcp` | `server` | Listens on port `7120` |
| `http` | `server` | Terminates HTTP/1.1 |
| `a2a` | `server` | Serves the agent card and JSON-RPC; the request path names the agent |
| `a2a-openapi` | `proxy` | Generates one skill per OpenAPI operation, calls the REST service through `routes[].exit` |

## How a call reaches the REST endpoint

Each OpenAPI `operationId` becomes a skill with that id. The skill input comes from the operation parameters and request
body, the skill output from its response schema, and the skill name and description from the operation `summary` and
`description`. The agent card carries the skills together with the agent `name`, `description` and `version` taken from
the OpenAPI `info`. `options.skills` can override a skill, here to add `examples` that make it easier to match.

A `SendMessage` request carries a natural language `text` part, and optionally a `data` part with the skill arguments:

1. The `text` is embedded and compared with the description and examples of every skill. The best match at or above
   `options.threshold` is called, otherwise the task is `TASK_STATE_REJECTED`.
2. The `data` part is validated against the skill input. A missing or invalid argument leaves the task in
   `TASK_STATE_INPUT_REQUIRED`, listing what is missing.
3. The arguments are mapped onto the REST request, for example `petId` onto `GET /pets/{petId}`, sent to
   `options.specs.petstore.server`, and the JSON response is returned as the task artifact.

The embeddings come from a local
[text-embeddings-inference](https://github.com/huggingface/text-embeddings-inference) service (`tei`) through the
`openai` embedding, and the skill vectors are cached in the `memory` store.

## Requirements

- docker compose
- curl
- Zilla image with the `a2a-openapi` binding and the `openai` embedding. These are incubator features, so
  `compose.yaml` sets `ZILLA_INCUBATOR_ENABLED`; without it the binding type is not recognized.

## Setup

```bash
docker compose up -d --wait
```

The first start downloads the `sentence-transformers/all-MiniLM-L6-v2` model into the `tei-cache` volume, which can take
a few minutes. The `cpu-1.9` embedding image is x86_64 only; on an arm64 host set `TEI_VERSION=cpu-arm64-1.9`.

Set `ZILLA_VERSION` to use a specific Zilla image, for example `ZILLA_VERSION=develop-SNAPSHOT`.

## Verify

Run the automated check that the build workflow uses:

```bash
./.github/test.sh
```

It checks the generated agent card and its skills, then a `list_pets`, `get_pet` and `create_pet` call through to the
REST service. It also checks that a missing argument asks for input and that an unrelated message is rejected.

Or call the endpoint yourself.

Discover the agent. The card is generated from the OpenAPI document:

```bash
curl http://localhost:7120/a2a/.well-known/agent-card.json
```

List the pets. The message is matched to the `list_pets` skill and sent as `GET /pets`:

```bash
curl http://localhost:7120/a2a \
  -H 'content-type: application/json' -H 'accept: application/json' -H 'a2a-version: 1.0' \
  -d '{"jsonrpc":"2.0","id":1,"method":"SendMessage","params":{"message":{"messageId":"m-1","role":"ROLE_USER","parts":[{"text":"Which pets do you have?"}]}}}'
```

The reply is a completed task whose artifact holds the REST response:

```text
{"jsonrpc":"2.0","id":1,"result":{"task":{"id":"...","contextId":"...","status":{"state":"TASK_STATE_COMPLETED"},"artifacts":[{"artifactId":"result","parts":[{"data":[{"id":1,"name":"Bramble","tag":"dog"},{"id":2,"name":"Whiskers","tag":"cat"}]}]}]}}}
```

Get one pet, passing the path parameter in a `data` part, sent as `GET /pets/1`:

```bash
curl http://localhost:7120/a2a \
  -H 'content-type: application/json' -H 'accept: application/json' -H 'a2a-version: 1.0' \
  -d '{"jsonrpc":"2.0","id":1,"method":"SendMessage","params":{"message":{"messageId":"m-2","role":"ROLE_USER","parts":[{"text":"Look up pet number 1"},{"data":{"petId":1}}]}}}'
```

Add a pet, sent as `POST /pets` with the `data` part as the request body:

```bash
curl http://localhost:7120/a2a \
  -H 'content-type: application/json' -H 'accept: application/json' -H 'a2a-version: 1.0' \
  -d '{"jsonrpc":"2.0","id":1,"method":"SendMessage","params":{"message":{"messageId":"m-3","role":"ROLE_USER","parts":[{"text":"Add a new pet called Rex"},{"data":{"name":"Rex","tag":"dog"}}]}}}'
```

Leave the `data` part out of `get_pet` and the task is `TASK_STATE_INPUT_REQUIRED`, naming the missing `petId`. Send a
message that matches no skill, such as `What is the weather in New York?`, and the task is `TASK_STATE_REJECTED`.

## Tuning the match

`threshold` is the minimum cosine similarity between the message and a skill phrase. Raise it to reject more messages,
lower it to accept looser wording, and add `examples` to a skill to cover how callers phrase it.

## Teardown

```bash
docker compose down
```
