# Zilla binding-kafka — Agent Guide

Guidance scoped to `runtime/binding-kafka/`. General runtime/binding
conventions (factory pattern, decode strategy, buffer slots, etc.) live in
[../AGENTS.md](../AGENTS.md).

---

## Kafka local cache

Zilla fetches each Kafka topic partition once and stores it as memory-mapped
segment files local to the node. The cache is served to any number of
downstream clients without additional round-trips to Kafka.

- Segment files are mmap'd via `IoUtil` (Agrona)
- Segments must be explicitly `munmap`'d on rotation to avoid TLB exhaustion
  on long-running instances — call `IoUtil.unmap()` on the `MappedByteBuffer`
  when a segment is evicted
- Cache retention is controlled by AUTHORITATIVE timestamps (from Kafka broker)
  and optionally ADVISORY timestamps (from message headers)

---

## KafkaCacheModel — incremental key/value transforms

`KafkaCacheModel` wraps the engine's `ModelPipeline` for a cache entry's key or
value, driven once per DATA fragment via `transform(traceId, bindingId,
authorization, flags, data, index, limit, Output)` — `flags` are the caller's
own frame `FLAGS_INIT` / `FLAGS_FIN`, passed straight through. It reports back
via a reused `Result`: `UNDERFLOW` (more fragments expected, pipeline state
retained), `COMPLETE` (value finished this fragment, pipeline reset), or
`REJECTED` (validation failure, pipeline reset, caller aborts the entry). A
whole-value convenience overload (used by non-streaming callers) delegates
with both flags set. `KafkaCacheModel.NONE` is a plain passthrough.

An optional `ModelTransform` composes with the model's own pipeline via
`andThen`; `KafkaExtractTransform` is the one shipped implementation, one
instance per `extractKey` / `extractHeaders` config entry. It observes a field
at a configured path and copies its value into a `ModelEnvelope` under a
configured name — the field itself still flows through to the model's own
output untouched, so the stage is always identity. `extractKey` writes into a
`KafkaCacheKeyEnvelope` (`KafkaCachePartition` reads the override back off it
in place of the persisted key); `extractHeaders` writes into a
`KafkaCacheTrailerEnvelope` (read back as the entry's `trailers`).

## Write protocol: reserve, stream, finalize

Both the produce path (`KafkaCacheClientProduceFactory`) and the populate path
(`KafkaCacheServerFetchFactory`) write a cache entry in three calls —
`write*EntryStart` / `write*EntryContinue` / `write*Fin`/`write*Finish` — that
reserve a region up front and then either fill it in place or, if the real
content ends up smaller than the reservation, finalize a `length`/`paddingLen`
pair to describe the leftover. `KafkaCachePaddedKey`/`KafkaCachePaddedValue`
(the `paddedKey`/`paddedValue` fields on `KafkaCacheEntry`) both follow this
shape natively: `length` + the field's own bytes + `paddingLen` + padding
octets, with `paddingLen` relocated to sit right after the real (possibly
transformed) length once it's known — `commitKeyOverride` does this for a key,
`writeEntryContinue`/`writeProduceEntryContinue` do it for a value's COMPLETE
transition.

A value transform's output streams directly into the `paddedValue`
reservation as fragments arrive — plaintext never touches the log file when a
value model is configured. When a value model additionally composes an
`extractHeaders` stage, its `KafkaCacheTrailerEnvelope` must be claimed before
the first fragment is driven (fragments arrive well before headers are known
on the populate path), so `writeEntryStart` reserves a combined
headers-worst-case + trailers-sized block up front and reuses the
trailers-sized portion as the envelope's scratch space during the drive;
`writeEntryFinish` later writes the real (smaller) headers and trailers
contiguously over those same bytes and folds whatever remains into the
entry's own trailing `paddingLen`/`padding` fields. The produce path doesn't
need this reordering since it already knows its headers at `Start`.

## Share group staging (cache server)

`KafkaCacheServerShareFactory` holds one share group member per binding and
share group id, and fans the acquired records out to the `SHARE` streams
attached to the group in process. The `cache_client` side
(`KafkaCacheClientShareFactory`) is a one-stream-per-stream pass-through
mirroring `KafkaCacheGroupFactory`.

Records streamed by the member stream are staged in an ephemeral
`KafkaCachePartition` created by `KafkaCacheTopic.newShareStaging`, written with
the same `writeEntryStart` / `writeEntryContinue` / `writeEntryFinish` calls as
the populate path, so a record is staged progressively, independent of the
decode slot size, and is complete once the headers arrive on the FIN frame.

- Staged entries are not contiguous Kafka offsets, so the log offset of an
  entry is a local append sequence; the Kafka partition and offset, timestamp,
  delivery count, lock expiry and owning stream are kept beside the entry in
  `KafkaShareRecords` (one `KafkaShareRecord` per staged entry)
- The staging directory is derived from the worker, group id and topic as a
  SHA-256 digest, so its name stays within the file name limit however long the
  group id is, and is deleted when the fan-out is created: the broker locks of a
  previous run have expired, so nothing staged is worth keeping
- A segment is removed when the last record staged in it completes (acked,
  released, filtered, expired or discarded); the head segment is only rolled
  and removed once it is no longer the head, and `deleteAll` frees the rest
  when the last stream leaves
- A record becomes deliverable only after the acquired flush of its partition
  names its offset; records outside the acquired ranges are discarded, records
  not matching the group filters are ACCEPTed to the member stream
- The window granted to the member stream stops acknowledging staged bytes
  while the acquired records held (staged and awaiting delivery, plus delivered
  and awaiting acknowledgement) reach `cache.server.share.staging.max.bytes`;
  records of a response whose acquired flush is still to come are not counted,
  so a response always completes and releases the records waiting on it. The
  bound is a high-water mark that gates acknowledgement, not a hard cap: the
  records of one response are staged before they are counted, so staged bytes
  can exceed the bound by up to one response. It needs no particular relation to
  `client.share.fetch.max.bytes`, since the held records are always deliverable
  and their acknowledgements reopen the window without waiting for the next
  fetch
- The client factory reports the lock timeout of an acquired flush as the broker
  lock timeout minus the time elapsed since the ShareFetch that produced the
  response was sent, floored at zero, so a response held back in the network
  buffer does not overstate the lock that remains
- Lock expiry is tracked from the arrival of the acquired flush plus its lock
  timeout; a record is not delivered when less than
  `cache.server.share.lock.margin.percent` of the lock timeout remains, and an
  expired record, delivered or not, is released to the member stream. The
  broker answers a release for a lapsed or reacquired record with an invalid
  record state error that does not affect the member, and the client factory
  has already cleared the offset from its in-flight set

## Fetch offset fields: next versus last

`KafkaOffset` carries `partitionOffset`, `stableOffset` and `latestOffset`. The Kafka wire values
`highWatermark` and `lastStableOffset` are the next offset to be written, so the client converts them
once, at the wire boundary (`KafkaClientFetchFactory`), to the last available offset. Everywhere else the
meaning of a field is fixed by the frame it travels in:

| Frame | `partitionOffset` | `stableOffset`, `latestOffset` |
| --- | --- | --- |
| BEGIN request | next offset to read, or a sentinel (`LIVE` -1, `HISTORICAL` -2) | sentinel |
| BEGIN reply | next offset actually fetched | last available offset |
| DATA | offset of the record itself | last available offset |
| FLUSH | last offset covered, inclusive; -1 when nothing is covered yet | last available offset |
| merged `progress` | next offset to read (SSE, gRPC and HTTP ids carry this value unchanged) | last available offset |

- The cache fanouts (`KafkaCacheServerFetchFactory`, `KafkaCacheClientFetchFactory`) keep one
  `partitionOffset` that always means last covered: BEGIN stores the reply offset minus one, DATA stores the
  record offset, FLUSH stores the flushed offset. A member stream tracks the next offset it has still to send,
  which is the fanout value plus one.
- A cursor position is a next offset, so a gap skip advances to the fanout value plus one. That is only
  correct while the fanout value means last covered.
- An empty partition is a flush of `first available offset - 1`, which is -1 when the partition starts at 0.
- The merged factory converts the other way: a member flush covers up to its value, so merged `progress` becomes the flushed
  offset plus one, and a DATA frame sets it to the record offset plus one. A partition that is empty from offset 0 therefore
  reports progress 0, never the -1 `LIVE` sentinel.

## Kafka API versions sent by the client

The `client` binding sends one fixed version of each Kafka API and does not
negotiate it: the first flexible (KIP-482) version, so that every request and
response uses compact strings, compact arrays and tagged fields. The version
is pinned by the network scripts, which match the request header and body
byte for byte; a client that sends another version fails the scripts, so a
version change is a spec change first: rename the script folder, rewrite the
frames, then change the factory.

| API | Version | Pinned by (specs `streams/network`) |
| --- | --- | --- |
| Metadata | 9 | `metadata.v9` |
| Produce | 9 | `produce.v9` |
| Fetch | 12 | `fetch.v12` |
| ListOffsets | 6 | `fetch.v12/partition.offset.*` |
| InitProducerId | 2 | `init.producer.id.v2` |
| OffsetFetch | 6 | `offset.fetch.v6` |
| OffsetCommit | 8 | `offset.commit.v8` |
| FindCoordinator, JoinGroup, SyncGroup, Heartbeat, LeaveGroup | 3, 6, 4, 4, 4 | `group.f3.j6.s4.l4.h4` |
| DescribeConfigs | 4 | `describe.configs.v4` |
| AlterConfigs | 2 | `alter.configs.v2` |
| CreateTopics | 7 | `create.topics.v7` |
| DeleteTopics | 6 | `delete.topics.v6` |
| DescribeCluster | 0 | `describe.cluster.v0` |
| SaslAuthenticate | 2 | every `*.sasl.handshake.v1` folder |
| SaslHandshake | 1 (the latest; the API has no flexible version) | `sasl.handshake.v1`, `*.sasl.handshake.v1` |

- The `*.sasl.handshake.v1` folders repeat each API's scenario behind
  SaslHandshake v1 and SaslAuthenticate v2, with the same version in the
  folder name.
- The explicit `api` stream (`KafkaClientApiFactory`) sends the version the
  application asks for; its scripts name the version they use
  (`sasl.authenticate.v2`, `create.topics.v7.authorized`), and the ApiVersions
  response in those scripts advertises the maximum the client may use.
- ApiVersions is requested at version 0 by the explicit `api` and share
  factories; the response carries no flexible fields at that version.
