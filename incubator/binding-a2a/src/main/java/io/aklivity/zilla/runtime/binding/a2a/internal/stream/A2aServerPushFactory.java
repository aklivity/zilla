/*
 * Copyright 2021-2026 Aklivity Inc
 *
 * Licensed under the Aklivity Community License (the "License"); you may not use
 * this file except in compliance with the License.  You may obtain a copy of the
 * License at
 *
 *   https://www.aklivity.io/aklivity-community-license/
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS, WITHOUT
 * WARRANTIES OF ANY KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations under the License.
 */
package io.aklivity.zilla.runtime.binding.a2a.internal.stream;

import static io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.A2aBeginExFW.KIND_PUSH_NOTIFICATION;
import static io.aklivity.zilla.runtime.engine.buffer.BufferPool.NO_SLOT;
import static io.aklivity.zilla.runtime.engine.util.Flags.COMPLETE;
import static io.aklivity.zilla.runtime.engine.util.Flags.FIN;
import static io.aklivity.zilla.runtime.engine.util.Flags.INIT;
import static java.nio.charset.StandardCharsets.UTF_8;

import java.io.Closeable;
import java.io.IOException;
import java.io.StringReader;
import java.net.InetAddress;
import java.net.URI;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;

import jakarta.json.Json;
import jakarta.json.JsonArray;
import jakarta.json.JsonArrayBuilder;
import jakarta.json.JsonException;
import jakarta.json.JsonObject;
import jakarta.json.JsonObjectBuilder;
import jakarta.json.JsonString;
import jakarta.json.JsonValue;

import io.aklivity.zilla.runtime.binding.a2a.internal.A2aConfiguration;
import io.aklivity.zilla.runtime.binding.a2a.internal.A2aError;
import io.aklivity.zilla.runtime.binding.a2a.internal.config.A2aBindingConfig;
import io.aklivity.zilla.runtime.binding.a2a.internal.push.A2aPushDeletion;
import io.aklivity.zilla.runtime.binding.a2a.internal.push.A2aPushRegistration;
import io.aklivity.zilla.runtime.binding.a2a.internal.push.A2aPushScopedId;
import io.aklivity.zilla.runtime.binding.a2a.internal.push.A2aPushTarget;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.A2aTaskState;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.Flyweight;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.HttpHeaderFW;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.OctetsFW;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.A2aBeginExFW;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.A2aDataExFW;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.A2aPushNotificationBeginExFW;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.A2aResetExFW;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.AbortFW;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.BeginFW;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.DataFW;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.EndFW;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.FlushFW;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.HttpBeginExFW;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.RedirectFW;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.ResetFW;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.WindowFW;
import io.aklivity.zilla.runtime.binding.a2a.push.A2aPushProtectionHandler;
import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.runtime.engine.EngineConfiguration;
import io.aklivity.zilla.runtime.engine.EngineContext;
import io.aklivity.zilla.runtime.engine.binding.StreamState;
import io.aklivity.zilla.runtime.engine.binding.function.MessageConsumer;
import io.aklivity.zilla.runtime.engine.buffer.BufferPool;
import io.aklivity.zilla.runtime.engine.concurrent.Signaler;
import io.aklivity.zilla.runtime.engine.store.StoreHandler;

final class A2aServerPushFactory
{
    private static final byte[] NO_RESUME = new byte[0];
    private static final String A2A_TYPE_NAME = "a2a";
    private static final String HTTP_TYPE_NAME = "http";
    private static final String CFG_KEY_PREFIX = "a2a/push/cfg/";
    private static final List<String> PROTECTED_FIELDS = List.of("credentials", "token");
    private static final String NODE_KEY_PREFIX = "a2a/push/node/";
    private static final String OWN_KEY_PREFIX = "a2a/push/own/";
    private static final String IDX_KEY_PREFIX = "a2a/push/idx/";
    private static final String PID_KEY_PREFIX = "a2a/push/pid/";
    private static final String MEMBERS_KEY_PREFIX = "a2a/push/members/";
    private static final long FEED_BACKOFF_MILLIS = 50L;
    private static final int FEED_BACKOFF_SHIFT_MAX = 16;
    private static final String PRINCIPAL_NONE = "-";
    private static final String KEY_SEPARATOR = "/";

    private static final String HTTP_HEADER_METHOD = ":method";
    private static final String HTTP_HEADER_SCHEME = ":scheme";
    private static final String HTTP_HEADER_AUTHORITY = ":authority";
    private static final String HTTP_HEADER_PATH = ":path";
    private static final String HTTP_HEADER_STATUS = ":status";
    private static final String HTTP_HEADER_CONTENT_TYPE = "content-type";
    private static final String HTTP_HEADER_A2A_VERSION = "a2a-version";
    private static final String HTTP_HEADER_NOTIFICATION_TOKEN = "x-a2a-notification-token";
    private static final String HTTP_HEADER_AUTHORIZATION = "authorization";
    private static final String HTTP_METHOD_POST = "POST";
    private static final String CONTENT_TYPE_A2A_JSON = "application/a2a+json";
    private static final String VERSION_CANONICAL = "1.0";
    private static final String SCHEME_DEFAULT = "Bearer";
    private static final String STATUS_SUCCESSFUL_PREFIX = "2";

    private static final int ERROR_CODE_TASK_NOT_FOUND = -32001;
    private static final int ERROR_CODE_TERMINAL = -32004;
    private static final int ERROR_CODE_INVALID_PARAMS = -32602;
    private static final int RECORD_HEADER = 4 * Integer.BYTES;
    private static final int RECORD_FLAGS = 0;
    private static final int RECORD_TERMINAL = Integer.BYTES;
    private static final int RECORD_RESERVED = 2 * Integer.BYTES;
    private static final int RECORD_LENGTH = 3 * Integer.BYTES;

    private static final int EVENT_SEALED = 1;

    private static final int OWNERSHIP_IDLE = 0;
    private static final int OWNERSHIP_CLAIMING = 1;
    private static final int OWNERSHIP_OWNED = 2;

    private static final int DELIVERY_ACTIVE = 0;
    private static final int DELIVERY_WAITING = 1;
    private static final int DELIVERY_READY = 2;
    private static final int DELIVERY_DELIVERED = 3;
    private static final int DELIVERY_ABANDONED = 4;

    private final BeginFW beginRO = new BeginFW();
    private final DataFW dataRO = new DataFW();
    private final EndFW endRO = new EndFW();
    private final AbortFW abortRO = new AbortFW();
    private final FlushFW flushRO = new FlushFW();
    private final WindowFW windowRO = new WindowFW();
    private final ResetFW resetRO = new ResetFW();
    private final RedirectFW redirectRO = new RedirectFW();
    private final HttpBeginExFW httpBeginExRO = new HttpBeginExFW();
    private final A2aBeginExFW a2aBeginExRO = new A2aBeginExFW();
    private final A2aDataExFW a2aDataExRO = new A2aDataExFW();
    private final A2aResetExFW a2aResetExRO = new A2aResetExFW();
    private final OctetsFW emptyRO = new OctetsFW().wrap(new UnsafeBufferEx(), 0, 0);

    private final A2aBeginExFW.Builder a2aBeginExRW = new A2aBeginExFW.Builder();
    private final HttpBeginExFW.Builder httpBeginExRW = new HttpBeginExFW.Builder();

    private final A2aServerFactory server;
    private final A2aConfiguration config;
    private final EngineContext context;
    private final MutableDirectBufferEx extBuffer;
    private final MutableDirectBufferEx compactBuffer;
    private final BufferPool decodePool;
    private final BufferPool retainPool;
    private final long affinity;
    private final int a2aTypeId;
    private final int httpTypeId;
    private final int decodeMax;
    private final String instanceId;
    private final Map<Long, Closeable> adopters = new HashMap<>();
    private final Map<Long, A2aOfferFeed> feeds = new HashMap<>();
    private final Map<Long, Long> rebalances = new HashMap<>();
    private final Map<String, A2aPushTask> tasks = new HashMap<>();

    A2aServerPushFactory(
        A2aServerFactory server,
        A2aConfiguration config,
        EngineContext context)
    {
        this.server = server;
        this.config = config;
        this.context = context;
        this.extBuffer = new UnsafeBufferEx(new byte[context.writeBuffer().capacity()]);
        this.decodePool = context.bufferPool();
        this.retainPool = context.bufferPool().duplicate();
        this.compactBuffer = new UnsafeBufferEx(new byte[context.bufferPool().slotCapacity()]);
        this.affinity = context.affinity();
        this.a2aTypeId = context.supplyTypeId(A2A_TYPE_NAME);
        this.httpTypeId = context.supplyTypeId(HTTP_TYPE_NAME);
        this.decodeMax = decodePool.slotCapacity();
        this.instanceId = new EngineConfiguration(config).nodeInstanceId();
    }

    void create(
        A2aBindingConfig binding,
        A2aPushRegistration registration,
        String attachedPushId,
        String attachedResume,
        long authorization,
        long routedId,
        Consumer<Runnable> check,
        Runnable created,
        Consumer<A2aPushFailure> failed)
    {
        final String cfgKey = cfgKey(registration);
        final String taskKey = taskKey(binding, cfgKey);

        binding.pushStore.get(cfgKey, (key, value) ->
        {
            if (intentOf(value))
            {
                context.signaler().signalAt(context.clock().millis() + config.pushLeaseRetry().toMillis(), 0,
                    id -> create(binding, registration, attachedPushId, attachedResume, authorization, routedId, check,
                        created, failed));
            }
            else if (tasks.containsKey(taskKey))
            {
                check.accept(() ->
                    attach(binding, registration, attachedPushId, attachedResume, authorization, routedId, check, value,
                        created, failed));
            }
            else
            {
                attach(binding, registration, attachedPushId, attachedResume, authorization, routedId, check, value,
                    created, failed);
            }
        });
    }

    private void attach(
        A2aBindingConfig binding,
        A2aPushRegistration registration,
        String attachedPushId,
        String attachedResume,
        long authorization,
        long routedId,
        Consumer<Runnable> check,
        String previous,
        Runnable created,
        Consumer<A2aPushFailure> failed)
    {
        final A2aPushIntent intent = new A2aPushIntent(binding.pushStore, binding.pushProtection, cfgKey(registration),
            previous, entryOf(registration, false));

        intent.begin(() ->
        {
            final String cfgKey = intent.cfgKey;
            final String taskKey = taskKey(binding, cfgKey);
            final A2aPushTask known = tasks.get(taskKey);
            final A2aPushTask task = known != null
                ? known
                : tasks.computeIfAbsent(taskKey,
                    k -> new A2aPushTask(binding, registration.agent(), registration.taskId(),
                        registration.scopedConfigId(), cfgKey));

            if (known == null)
            {
                final JsonObject revealed = revealedOf(binding.pushProtection, objectOf(previous));

                if (revealed != null)
                {
                    task.configure(revealed);
                }

                task.subscribeAuthorization = authorization;
                task.subscribeRoutedId = routedId;

                if (attachedPushId != null)
                {
                    task.pushId = attachedPushId;
                    task.resume = attachedResume;
                }
            }

            task.establish(new A2aPushAwaiter(
                () -> persist(binding, registration, authorization, routedId, task, intent, created, failed),
                failure ->
                {
                    intent.abandon();
                    failed.accept(failure);
                }));
        }, () -> create(binding, registration, attachedPushId, attachedResume, authorization, routedId, check, created, failed));
    }

    private void persist(
        A2aBindingConfig binding,
        A2aPushRegistration registration,
        long authorization,
        long routedId,
        A2aPushTask task,
        A2aPushIntent intent,
        Runnable persisted,
        Consumer<A2aPushFailure> failed)
    {
        final StoreHandler store = binding.pushStore;
        final String idxKey = idxKey(registration.agent(), registration.taskId(), registration.principal());

        store.get(idxKey, (key, value) ->
        {
            final JsonArray ids = arrayOf(value);
            final JsonArray indexed = indexed(value, registration.configId());

            if (value == null)
            {
                store.putIfAbsent(idxKey, indexed.toString(), StoreHandler.NO_EXPIRY, existing ->
                {
                    if (existing == null)
                    {
                        enroll(binding, registration, authorization, routedId, task, intent, persisted, failed);
                    }
                    else
                    {
                        persist(binding, registration, authorization, routedId, task, intent, persisted, failed);
                    }
                });
            }
            else if (ids.size() == indexed.size())
            {
                enroll(binding, registration, authorization, routedId, task, intent, persisted, failed);
            }
            else
            {
                store.replace(idxKey, value, indexed.toString(), StoreHandler.NO_EXPIRY, replaced ->
                {
                    if (replaced)
                    {
                        enroll(binding, registration, authorization, routedId, task, intent, persisted, failed);
                    }
                    else
                    {
                        persist(binding, registration, authorization, routedId, task, intent, persisted, failed);
                    }
                });
            }
        });
    }

    private void enroll(
        A2aBindingConfig binding,
        A2aPushRegistration registration,
        long authorization,
        long routedId,
        A2aPushTask task,
        A2aPushIntent intent,
        Runnable persisted,
        Consumer<A2aPushFailure> failed)
    {
        final StoreHandler store = binding.pushStore;

        updateRoster(store, rosterKeyOf(binding), roster -> enrolled(roster, task.cfgKey).toString(), () ->
            indexPush(binding, task, () ->
                intent.settle(task.settledOf(intent.entry()), settled ->
                {
                    if (settled)
                    {
                        task.onPersisted(task.settledOf(intent.entry()));
                        persisted.run();
                    }
                    else
                    {
                        unregister(binding, new A2aPushDeletion(registration.agent(), registration.taskId(),
                                registration.configId(), registration.principal()), authorization, routedId,
                            () -> failed.accept(new A2aPushFailure(A2aError.INTERNAL_ERROR.code(),
                                A2aError.INTERNAL_ERROR.message())));
                    }
                })));
    }

    static JsonObject configOf(
        A2aPushRegistration registration)
    {
        return configOf(registration.taskId(), entryOf(registration, false));
    }

    void read(
        A2aBindingConfig binding,
        String agent,
        String taskId,
        String principal,
        Consumer<JsonArray> completed)
    {
        final StoreHandler store = binding.pushStore;

        store.get(idxKey(agent, taskId, principal), (key, value) ->
        {
            final List<String> keys = new ArrayList<>();

            arrayOf(value).forEach(id ->
            {
                if (id instanceof JsonString configId)
                {
                    keys.add(cfgKey(agent, taskId, principal, configId.getString()));
                }
            });

            if (keys.isEmpty())
            {
                completed.accept(JsonValue.EMPTY_JSON_ARRAY);
            }
            else
            {
                store.get(keys, values ->
                {
                    final JsonArrayBuilder configs = Json.createArrayBuilder();

                    values.forEach(entry ->
                    {
                        final JsonObject config = revealedOf(binding.pushProtection, objectOf(entry));

                        if (config != null && !intentOf(entry))
                        {
                            configs.add(configOf(taskId, config));
                        }
                    });

                    completed.accept(configs.build());
                });
            }
        });
    }

    void exists(
        A2aBindingConfig binding,
        A2aPushDeletion deletion,
        Consumer<Boolean> completed)
    {
        binding.pushStore.get(cfgKey(deletion.agent(), deletion.taskId(), deletion.principal(), deletion.configId()),
            (key, value) -> completed.accept(value != null && !intentOf(value)));
    }

    private static JsonObject configOf(
        String taskId,
        JsonObject entry)
    {
        final JsonObjectBuilder config = Json.createObjectBuilder()
            .add("id", entry.getString("id", ""))
            .add("taskId", taskId)
            .add("url", entry.getString("url", ""));

        final String token = entry.getString("token", null);
        if (token != null)
        {
            config.add("token", token);
        }

        final String scheme = entry.getString("scheme", null);
        final String credentials = entry.getString("credentials", null);
        if (scheme != null || credentials != null)
        {
            final JsonObjectBuilder authentication = Json.createObjectBuilder();
            if (scheme != null)
            {
                authentication.add("scheme", scheme);
            }
            if (credentials != null)
            {
                authentication.add("credentials", credentials);
            }
            config.add("authentication", authentication);
        }

        return config.build();
    }

    void unregister(
        A2aBindingConfig binding,
        A2aPushDeletion deletion,
        long authorization,
        long routedId,
        Runnable unregistered)
    {
        final String cfgKey = cfgKey(deletion.agent(), deletion.taskId(), deletion.principal(), deletion.configId());
        final A2aPushTask task = tasks.get(taskKey(binding, cfgKey));

        binding.pushStore.get(cfgKey, (key, value) ->
        {
            final JsonObject stored = value != null ? objectOf(value) : null;
            final String scopedConfigId = stored != null && stored.getString("scopedConfigId", null) != null
                ? stored.getString("scopedConfigId")
                : A2aPushScopedId.configId(deletion.agent(), deletion.taskId(), deletion.configId());
            final String resume = stored != null ? stored.getString("resume", null) : null;
            final Runnable withdrawn = () ->
            {
                new A2aPushDelete(binding, deletion, scopedConfigId, resume, authorization, routedId)
                    .doAppBegin(context.supplyTraceId());
                unregistered.run();
            };

            if (value == null)
            {
                withdrawn.run();
            }
            else if (task != null)
            {
                task.onFinished(context.supplyTraceId(), withdrawn);
            }
            else
            {
                withdraw(binding, cfgKey, idxKey(deletion.agent(), deletion.taskId(), deletion.principal()),
                    deletion.configId(), () -> releaseOwner(binding, cfgKey, withdrawn));
            }
        });
    }

    void attach(
        A2aBindingConfig binding)
    {
        if (binding.pushStore != null)
        {
            adoptOnExpiry(binding);
            rebalances.put(binding.id, Signaler.NO_CANCEL_ID);
            join(binding);

            final long routedId = binding.pushRouteId();
            final A2aOfferFeed known = feeds.get(routedId);
            final A2aOfferFeed feed = known != null ? known : new A2aOfferFeed(routedId);

            feed.bindings.add(binding);
            feeds.putIfAbsent(routedId, feed);

            context.signaler().signalAt(context.clock().millis(), 0, id -> replay(binding));
        }
    }

    private void join(
        A2aBindingConfig binding)
    {
        final StoreHandler store = binding.pushStore;
        final String membersKey = MEMBERS_KEY_PREFIX + binding.qname;
        final String rosterKey = rosterKeyOf(binding);

        store.get(membersKey, (key, value) ->
        {
            final JsonArray members = enrolled(value, rosterKey);

            if (value == null)
            {
                store.putIfAbsent(membersKey, members.toString(), StoreHandler.NO_EXPIRY, existing -> join(binding));
            }
            else if (members.size() != arrayOf(value).size())
            {
                store.replace(membersKey, value, members.toString(), StoreHandler.NO_EXPIRY, replaced ->
                {
                    if (replaced)
                    {
                        evaluate(binding);
                    }
                    else
                    {
                        join(binding);
                    }
                });
            }
            else
            {
                evaluate(binding);
            }
        });
    }

    private void leave(
        A2aBindingConfig binding,
        String deadRosterKey,
        Runnable left)
    {
        final StoreHandler store = binding.pushStore;
        final String membersKey = MEMBERS_KEY_PREFIX + binding.qname;

        store.get(membersKey, (key, value) ->
        {
            final JsonArray members = withdrawn(value, deadRosterKey);

            if (value != null && members.size() != arrayOf(value).size())
            {
                store.replace(membersKey, value, members.toString(), StoreHandler.NO_EXPIRY, replaced ->
                {
                    if (replaced)
                    {
                        left.run();
                    }
                    else
                    {
                        leave(binding, deadRosterKey, left);
                    }
                });
            }
            else
            {
                left.run();
            }
        });
    }

    private void evaluate(
        A2aBindingConfig binding)
    {
        final StoreHandler store = binding.pushStore;

        if (rebalances.containsKey(binding.id) && !config.pushRebalanceInterval().isZero())
        {
            store.get(MEMBERS_KEY_PREFIX + binding.qname, (key, value) ->
            {
                final List<String> members = stringsOf(arrayOf(value));

                if (members.size() < 2)
                {
                    rearm(binding);
                }
                else
                {
                    store.get(members, rosters -> balance(binding, members, rosters));
                }
            });
        }
    }

    private void balance(
        A2aBindingConfig binding,
        List<String> members,
        List<String> rosters)
    {
        final String mine = rosterKeyOf(binding);
        int total = 0;
        int held = 0;
        int donorHeld = 0;
        String donor = null;

        for (int i = 0; i < members.size(); i++)
        {
            final int count = arrayOf(rosters.get(i)).size();

            total += count;

            if (mine.equals(members.get(i)))
            {
                held = count;
            }
            else if (count > donorHeld)
            {
                donorHeld = count;
                donor = members.get(i);
            }
        }

        final int floor = total / members.size();
        final int ceiling = (total + members.size() - 1) / members.size();

        if (donor != null && held < floor && donorHeld > ceiling)
        {
            final String donorKey = donor;
            final JsonArray donated = arrayOf(rosters.get(members.indexOf(donor)));

            steal(binding, donorKey, ((JsonString) donated.get(0)).getString(), () -> rearm(binding));
        }
        else
        {
            rearm(binding);
        }
    }

    private void rearm(
        A2aBindingConfig binding)
    {
        if (rebalances.containsKey(binding.id))
        {
            rebalances.put(binding.id, context.signaler().signalAt(
                context.clock().millis() + config.pushRebalanceInterval().toMillis(), 0, id -> evaluate(binding)));
        }
    }

    private void steal(
        A2aBindingConfig binding,
        String donorRosterKey,
        String cfgKey,
        Runnable settled)
    {
        binding.pushStore.get(cfgKey, (key, value) ->
        {
            final JsonObject entry = objectOf(value);
            final String taskKey = taskKey(binding, cfgKey);

            if (entry != null && !intentOf(value) && !tasks.containsKey(taskKey))
            {
                final String agent = entry.getString("agent", "");
                final A2aPushTask task = new A2aPushTask(binding, agent.isEmpty() ? null : agent,
                    entry.getString("taskId", null), entry.getString("scopedConfigId", null), cfgKey);

                tasks.put(taskKey, task);
                task.configure(entry);
                task.steal(() -> moveRoster(binding, donorRosterKey, cfgKey, settled), settled);
            }
            else if (entry == null)
            {
                prune(binding, donorRosterKey, cfgKey, settled);
            }
            else
            {
                settled.run();
            }
        });
    }

    private void prune(
        A2aBindingConfig binding,
        String donorRosterKey,
        String cfgKey,
        Runnable settled)
    {
        final StoreHandler store = binding.pushStore;

        store.get(donorRosterKey, (key, value) ->
        {
            if (value != null)
            {
                store.replace(donorRosterKey, value, withdrawn(value, cfgKey).toString(), StoreHandler.NO_EXPIRY,
                    replaced -> settled.run());
            }
            else
            {
                settled.run();
            }
        });
    }

    private void moveRoster(
        A2aBindingConfig binding,
        String donorRosterKey,
        String cfgKey,
        Runnable settled)
    {
        final StoreHandler store = binding.pushStore;
        final String rosterKey = rosterKeyOf(binding);

        updateRoster(store, rosterKey, roster -> enrolled(roster, cfgKey).toString(), () ->
            updateRoster(store, donorRosterKey, roster -> roster != null ? withdrawn(roster, cfgKey).toString() : null,
                settled));
    }

    private static List<String> stringsOf(
        JsonArray array)
    {
        final List<String> strings = new ArrayList<>();

        array.forEach(item ->
        {
            if (item instanceof JsonString string)
            {
                strings.add(string.getString());
            }
        });

        return strings;
    }

    void initiate(
        A2aBindingConfig binding,
        long traceId)
    {
        final A2aOfferFeed feed = feeds.get(binding.pushRouteId());

        if (feed != null)
        {
            feed.initiate(traceId);
        }
    }

    void detach(
        long bindingId)
    {
        tasks.values().removeIf(task -> task.close(bindingId));

        feeds.values().removeIf(feed -> feed.detach(bindingId));

        final Long rebalanceId = rebalances.remove(bindingId);

        if (rebalanceId != null && rebalanceId != Signaler.NO_CANCEL_ID)
        {
            context.signaler().cancel(rebalanceId);
        }

        abstainFromExpiry(bindingId);
    }

    private void adoptOnExpiry(
        A2aBindingConfig binding)
    {
        adopters.computeIfAbsent(binding.id,
            id -> binding.pushStore.expire(OWN_KEY_PREFIX, (key, value) -> onOwnerExpired(binding, value)));
    }

    private void abstainFromExpiry(
        long bindingId)
    {
        final Closeable adopter = adopters.remove(bindingId);

        if (adopter != null)
        {
            try
            {
                adopter.close();
            }
            catch (IOException ex)
            {
                adopters.remove(bindingId);
            }
        }
    }

    private void onOffer(
        List<A2aBindingConfig> bindings,
        String pushId,
        byte[] resume)
    {
        bindings.forEach(binding -> onOffer(binding, pushId, resume));
    }

    private void onOffer(
        A2aBindingConfig binding,
        String pushId,
        byte[] resume)
    {
        final StoreHandler store = binding.pushStore;

        store.get(pidKey(binding, pushId), (pidEntry, cfgKey) ->
        {
            if (cfgKey != null)
            {
                store.get(cfgKey, (key, value) ->
                {
                    final JsonObject entry = objectOf(value);

                    if (entry != null && !intentOf(value))
                    {
                        open(binding, entry.getString("agent", ""), entry.getString("taskId", null), cfgKey, entry,
                            Base64.getEncoder().encodeToString(resume));
                    }
                });
            }
        });
    }

    private void indexPush(
        A2aBindingConfig binding,
        A2aPushTask task,
        Runnable indexed)
    {
        if (task.pushId != null)
        {
            binding.pushStore.put(pidKey(binding, task.pushId), task.cfgKey, StoreHandler.NO_EXPIRY, put -> indexed.run());
        }
        else
        {
            indexed.run();
        }
    }

    private void releaseOwner(
        A2aBindingConfig binding,
        String cfgKey,
        Runnable released)
    {
        final StoreHandler store = binding.pushStore;
        final String ownKey = ownKeyOf(cfgKey);

        store.get(ownKey, (key, value) ->
        {
            if (value != null)
            {
                store.delete(ownKey, deleted -> released.run());
            }
            else
            {
                released.run();
            }
        });
    }

    private void withdraw(
        A2aBindingConfig binding,
        String cfgKey,
        String idxKey,
        String configId,
        Runnable completion)
    {
        final StoreHandler store = binding.pushStore;

        store.get(cfgKey, (cfgEntry, cfgValue) ->
        {
            final JsonObject entry = objectOf(cfgValue);
            final String pushId = entry != null ? entry.getString("pushId", null) : null;
            final Runnable unindexed = () ->
                store.delete(cfgKey, k ->
                    store.get(idxKey, (idxEntry, idxValue) ->
                        withdrawIndex(store, idxKey, idxValue, configId, () ->
                            updateRoster(store, rosterKeyOf(binding), roster -> withdrawn(roster, cfgKey).toString(),
                                completion))));

            if (pushId != null)
            {
                store.delete(pidKey(binding, pushId), deleted -> unindexed.run());
            }
            else
            {
                unindexed.run();
            }
        });
    }

    private void withdrawIndex(
        StoreHandler store,
        String idxKey,
        String value,
        String configId,
        Runnable completion)
    {
        final JsonArrayBuilder remaining = Json.createArrayBuilder();

        arrayOf(value).forEach(id ->
        {
            if (!(id instanceof JsonString existing) || !configId.equals(existing.getString()))
            {
                remaining.add(id);
            }
        });

        final JsonArray ids = remaining.build();

        if (value == null)
        {
            completion.run();
        }
        else if (ids.isEmpty())
        {
            store.delete(idxKey, deleted -> completion.run());
        }
        else
        {
            store.replace(idxKey, value, ids.toString(), StoreHandler.NO_EXPIRY, replaced -> completion.run());
        }
    }

    private void replay(
        A2aBindingConfig binding)
    {
        final StoreHandler store = binding.pushStore;

        store.lock(rosterKeyOf(binding), config.pushLeaseTtl(), (lockKey, token) ->
        {
            if (token != null)
            {
                store.get(rosterKeyOf(binding), (key, value) ->
                {
                    arrayOf(value).forEach(entry ->
                    {
                        if (entry instanceof JsonString cfgKey)
                        {
                            replay(binding, cfgKey.getString());
                        }
                    });

                    store.unlock(rosterKeyOf(binding), token, unlocked -> {});
                });
            }
        });
    }

    private void onOwnerExpired(
        A2aBindingConfig binding,
        String value)
    {
        JsonObject record = null;

        try
        {
            record = value != null ? Json.createReader(new StringReader(value)).readObject() : null;
        }
        catch (JsonException | IllegalStateException ex)
        {
            record = null;
        }

        if (record != null && record.get("rosters") instanceof JsonArray rosters)
        {
            for (JsonValue roster : rosters)
            {
                if (roster instanceof JsonString deadRoster && !rosterKeyOf(binding).equals(deadRoster.getString()) &&
                    deadRoster.getString().startsWith(NODE_KEY_PREFIX + binding.qname + KEY_SEPARATOR))
                {
                    adopt(binding, deadRoster.getString());
                }
            }
        }
    }

    private void adopt(
        A2aBindingConfig binding,
        String deadRosterKey)
    {
        final StoreHandler store = binding.pushStore;

        store.lock(deadRosterKey, config.pushLeaseTtl(), (lockKey, token) ->
        {
            if (token != null)
            {
                store.get(deadRosterKey, (key, value) ->
                {
                    final JsonArray adopted = arrayOf(value);

                    if (adopted.isEmpty())
                    {
                        store.unlock(deadRosterKey, token, unlocked -> {});
                    }
                    else
                    {
                        adopt(binding, deadRosterKey, token, adopted);
                    }
                });
            }
        });
    }

    private void adopt(
        A2aBindingConfig binding,
        String deadRosterKey,
        String token,
        JsonArray adopted)
    {
        final StoreHandler store = binding.pushStore;

        updateRoster(store, rosterKeyOf(binding), value ->
        {
            JsonArray roster = arrayOf(value);

            for (JsonValue entry : adopted)
            {
                if (entry instanceof JsonString cfgKey)
                {
                    roster = enrolled(roster.toString(), cfgKey.getString());
                }
            }

            return roster.toString();
        }, () ->
            store.delete(deadRosterKey, deleted ->
                leave(binding, deadRosterKey, () ->
                {
                    store.unlock(deadRosterKey, token, unlocked -> {});
                    adopted.forEach(entry ->
                    {
                        if (entry instanceof JsonString cfgKey)
                        {
                            replay(binding, cfgKey.getString());
                        }
                    });
                })));
    }

    private void replay(
        A2aBindingConfig binding,
        String cfgKey)
    {
        binding.pushStore.get(cfgKey, (key, value) ->
        {
            final JsonObject entry = revealedOf(binding.pushProtection, objectOf(value));

            if (entry != null && !intentOf(value))
            {
                open(binding, entry.getString("agent", ""), entry.getString("taskId", null), cfgKey, entry, null);
            }
            else if (value == null)
            {
                updateRoster(binding.pushStore, rosterKeyOf(binding), roster ->
                {
                    final JsonArray withdrawn = withdrawn(roster, cfgKey);

                    return withdrawn.size() != arrayOf(roster).size() ? withdrawn.toString() : null;
                }, () -> {});
            }
        });
    }

    private void open(
        A2aBindingConfig binding,
        String agent,
        String taskId,
        String cfgKey,
        JsonObject entry,
        String offered)
    {
        final A2aPushTask known = tasks.get(taskKey(binding, cfgKey));

        if (known != null && offered != null)
        {
            known.onOffered(offered);
        }
        else
        {
            final A2aPushTask task = tasks.computeIfAbsent(taskKey(binding, cfgKey),
                k -> new A2aPushTask(binding, agent.isEmpty() ? null : agent, taskId,
                    entry.getString("scopedConfigId", null), cfgKey));

            task.configure(entry);

            if (offered != null)
            {
                task.resume = offered;
            }

            task.open(false);
        }
    }

    private static boolean terminalOf(
        int code)
    {
        return code == ERROR_CODE_TERMINAL || code == ERROR_CODE_INVALID_PARAMS;
    }

    private String rosterKeyOf(
        A2aBindingConfig binding)
    {
        return NODE_KEY_PREFIX + binding.qname + KEY_SEPARATOR + instanceId + KEY_SEPARATOR + context.index();
    }

    private static String ownKeyOf(
        String cfgKey)
    {
        return OWN_KEY_PREFIX + cfgKey.substring(CFG_KEY_PREFIX.length());
    }

    private static String taskKey(
        A2aBindingConfig binding,
        String cfgKey)
    {
        return binding.id + KEY_SEPARATOR + cfgKey;
    }

    private static String cfgKey(
        A2aPushRegistration registration)
    {
        return cfgKey(registration.agent(), registration.taskId(), registration.principal(), registration.configId());
    }

    private static String cfgKey(
        String agent,
        String taskId,
        String principal,
        String configId)
    {
        return CFG_KEY_PREFIX + scopeOf(agent, taskId, principal) + KEY_SEPARATOR + configId;
    }

    private static String pidKey(
        A2aBindingConfig binding,
        String pushId)
    {
        return PID_KEY_PREFIX + binding.qname + KEY_SEPARATOR + pushId;
    }

    private static String idxKey(
        String agent,
        String taskId,
        String principal)
    {
        return IDX_KEY_PREFIX + scopeOf(agent, taskId, principal);
    }

    private static String scopeOf(
        String agent,
        String taskId,
        String principal)
    {
        return (agent != null ? agent : "") + KEY_SEPARATOR + taskId + KEY_SEPARATOR + principalKey(principal);
    }

    private static String principalKey(
        String principal)
    {
        String key = PRINCIPAL_NONE;

        if (principal != null)
        {
            try
            {
                key = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(principal.getBytes(UTF_8)));
            }
            catch (NoSuchAlgorithmException ex)
            {
                throw new IllegalStateException(ex);
            }
        }

        return key;
    }

    private static JsonArray indexed(
        String value,
        String configId)
    {
        final JsonArrayBuilder ids = Json.createArrayBuilder();
        boolean present = false;

        for (JsonValue existing : arrayOf(value))
        {
            present |= existing instanceof JsonString id && configId.equals(id.getString());
            ids.add(existing);
        }

        if (!present)
        {
            ids.add(configId);
        }

        return ids.build();
    }

    private static boolean intentOf(
        String value)
    {
        final JsonObject entry = objectOf(value);

        return entry != null && entry.getBoolean("intent", false);
    }

    private static JsonObject objectOf(
        String value)
    {
        JsonObject entry = null;

        if (value != null)
        {
            try
            {
                entry = Json.createReader(new StringReader(value)).readObject();
            }
            catch (JsonException | IllegalStateException ex)
            {
                entry = null;
            }
        }

        return entry;
    }

    private static JsonObject entryOf(
        A2aPushRegistration registration,
        boolean intent)
    {
        final JsonObjectBuilder entry = Json.createObjectBuilder()
            .add("id", registration.configId())
            .add("agent", registration.agent() != null ? registration.agent() : "")
            .add("taskId", registration.taskId())
            .add("scopedConfigId", registration.scopedConfigId())
            .add("url", registration.webhook());

        if (registration.token() != null)
        {
            entry.add("token", registration.token());
        }

        if (registration.scheme() != null)
        {
            entry.add("scheme", registration.scheme());
        }

        if (registration.credentials() != null)
        {
            entry.add("credentials", registration.credentials());
        }

        if (registration.principal() != null)
        {
            entry.add("principal", registration.principal());
        }

        if (intent)
        {
            entry.add("intent", true);
        }

        return entry.build();
    }

    private static JsonObject protectedOf(
        A2aPushProtectionHandler protection,
        JsonObject entry)
    {
        JsonObject protectedEntry = entry;

        if (protection != null)
        {
            final JsonObjectBuilder builder = Json.createObjectBuilder(entry);

            for (String name : PROTECTED_FIELDS)
            {
                if (entry.containsKey(name))
                {
                    builder.add(name, protection.protect(entry.getString(name)));
                }
            }

            protectedEntry = builder.build();
        }

        return protectedEntry;
    }

    private static JsonObject revealedOf(
        A2aPushProtectionHandler protection,
        JsonObject entry)
    {
        JsonObject revealedEntry = entry;

        if (protection != null && entry != null)
        {
            JsonObjectBuilder builder = Json.createObjectBuilder(entry);

            for (int i = 0; builder != null && i < PROTECTED_FIELDS.size(); i++)
            {
                final String name = PROTECTED_FIELDS.get(i);

                if (entry.containsKey(name))
                {
                    final String revealed = protection.reveal(entry.getString(name));

                    builder = revealed != null ? builder.add(name, revealed) : null;
                }
            }

            revealedEntry = builder != null ? builder.build() : null;
        }

        return revealedEntry;
    }

    private static List<A2aPushTarget> targetsOf(
        JsonArray configs)
    {
        final List<A2aPushTarget> targets = new ArrayList<>();

        for (JsonValue value : configs)
        {
            if (value instanceof JsonObject entry && entry.getString("url", null) != null)
            {
                targets.add(new A2aPushTarget(
                    entry.getString("id", null),
                    entry.getString("url"),
                    entry.getString("token", null),
                    entry.getString("scheme", null),
                    entry.getString("credentials", null)));
            }
        }

        return targets;
    }

    private void updateRoster(
        StoreHandler store,
        String key,
        UnaryOperator<String> change,
        Runnable completed)
    {
        store.get(key, (k, value) ->
        {
            final String next = change.apply(value);

            if (next == null)
            {
                completed.run();
            }
            else if (value == null)
            {
                store.putIfAbsent(key, next, StoreHandler.NO_EXPIRY, existing ->
                {
                    if (existing == null)
                    {
                        completed.run();
                    }
                    else
                    {
                        updateRoster(store, key, change, completed);
                    }
                });
            }
            else
            {
                store.replace(key, value, next, StoreHandler.NO_EXPIRY, replaced ->
                {
                    if (replaced)
                    {
                        completed.run();
                    }
                    else
                    {
                        updateRoster(store, key, change, completed);
                    }
                });
            }
        });
    }

    private static JsonArray enrolled(
        String value,
        String cfgKey)
    {
        final JsonArrayBuilder roster = Json.createArrayBuilder();
        boolean present = false;

        for (JsonValue existing : arrayOf(value))
        {
            present |= existing instanceof JsonString key && cfgKey.equals(key.getString());
            roster.add(existing);
        }

        if (!present)
        {
            roster.add(cfgKey);
        }

        return roster.build();
    }

    private static JsonArray withdrawn(
        String value,
        String cfgKey)
    {
        final JsonArrayBuilder roster = Json.createArrayBuilder();

        for (JsonValue existing : arrayOf(value))
        {
            if (!(existing instanceof JsonString key) || !cfgKey.equals(key.getString()))
            {
                roster.add(existing);
            }
        }

        return roster.build();
    }

    private static JsonArray arrayOf(
        String value)
    {
        JsonArray array = JsonValue.EMPTY_JSON_ARRAY;

        if (value != null)
        {
            try
            {
                array = Json.createReader(new StringReader(value)).readArray();
            }
            catch (JsonException | IllegalStateException ex)
            {
                array = JsonValue.EMPTY_JSON_ARRAY;
            }
        }

        return array;
    }

    private static String publishedToken(
        String value)
    {
        String token = null;

        try
        {
            token = value != null ? Json.createReader(new StringReader(value)).readObject().getString("token", null) : null;
        }
        catch (JsonException | IllegalStateException ex)
        {
            token = null;
        }

        return token;
    }

    private static byte[] bytesOf(
        OctetsFW extension)
    {
        final byte[] bytes = new byte[extension.sizeof()];

        extension.buffer().getBytes(extension.offset(), bytes);

        return bytes;
    }

    private static boolean terminal(
        A2aTaskState state)
    {
        return state == A2aTaskState.COMPLETED || state == A2aTaskState.FAILED ||
            state == A2aTaskState.CANCELED || state == A2aTaskState.REJECTED;
    }

    private static String hostOf(
        String url)
    {
        String host = null;

        try
        {
            host = URI.create(url).getHost();
        }
        catch (IllegalArgumentException ex)
        {
            host = null;
        }

        return host;
    }

    record A2aPushFailure(
        int code,
        String message,
        byte[] resetEx)
    {
        A2aPushFailure(
            int code,
            String message)
        {
            this(code, message, null);
        }
    }

    private final class A2aPushIntent
    {
        private final StoreHandler store;
        private final A2aPushProtectionHandler protection;
        private final String cfgKey;
        private final String previous;
        private final JsonObject entry;
        private final String value;

        private long keepAliveId = Signaler.NO_CANCEL_ID;

        private A2aPushIntent(
            StoreHandler store,
            A2aPushProtectionHandler protection,
            String cfgKey,
            String previous,
            JsonObject entry)
        {
            this.store = store;
            this.protection = protection;
            this.cfgKey = cfgKey;
            this.previous = previous;
            this.entry = entry;
            this.value = Json.createObjectBuilder(protectedOf(protection, entry)).add("intent", true).build().toString();
        }

        private JsonObject entry()
        {
            return entry;
        }

        private void begin(
            Runnable begun,
            Runnable refused)
        {
            if (previous == null)
            {
                store.putIfAbsent(cfgKey, value, config.pushLeaseTtl(), StoreHandler.Expiration.UNTRACKED, existing ->
                    onBegun(existing == null, begun, refused));
            }
            else
            {
                store.replace(cfgKey, previous, value, config.pushLeaseTtl(), StoreHandler.Expiration.UNTRACKED, replaced ->
                    onBegun(replaced, begun, refused));
            }
        }

        private void onBegun(
            boolean written,
            Runnable begun,
            Runnable refused)
        {
            if (written)
            {
                scheduleKeepAlive();
                begun.run();
            }
            else
            {
                refused.run();
            }
        }

        private void scheduleKeepAlive()
        {
            keepAliveId = context.signaler().signalAt(
                context.clock().millis() + config.pushLeaseTtl().dividedBy(2).toMillis(), 0, id -> onKeepAlive());
        }

        private void onKeepAlive()
        {
            store.replace(cfgKey, value, value, config.pushLeaseTtl(), StoreHandler.Expiration.UNTRACKED, restated ->
            {
                if (restated)
                {
                    scheduleKeepAlive();
                }
            });
        }

        private void cancelKeepAlive()
        {
            if (keepAliveId != Signaler.NO_CANCEL_ID)
            {
                context.signaler().cancel(keepAliveId);
                keepAliveId = Signaler.NO_CANCEL_ID;
            }
        }

        private void settle(
            JsonObject settledEntry,
            Consumer<Boolean> settled)
        {
            cancelKeepAlive();
            store.replace(cfgKey, value, protectedOf(protection, settledEntry).toString(), StoreHandler.NO_EXPIRY, settled);
        }

        private void abandon()
        {
            cancelKeepAlive();

            if (previous == null)
            {
                store.delete(cfgKey, deleted -> {});
            }
            else
            {
                store.replace(cfgKey, value, previous, StoreHandler.NO_EXPIRY, restored -> {});
            }
        }
    }

    private record A2aPushAwaiter(
        Runnable established,
        Consumer<A2aPushFailure> failed)
    {
    }

    private final class A2aPushTask
    {
        private final A2aBindingConfig binding;
        private final String agent;
        private final String taskId;
        private final String scopedConfigId;
        private final String cfgKey;
        private final String ownKey;

        private String configId;
        private String principal;

        private final List<A2aPushAwaiter> awaiters = new ArrayList<>();

        private long subscribeAuthorization;
        private long subscribeRoutedId;

        private List<A2aPushTarget> targets = List.of();
        private JsonObject persisted;
        private String pushId;
        private String resume;
        private A2aPushSubscribe subscribe;
        private int attempts;
        private long retryId = Signaler.NO_CANCEL_ID;
        private int ownership = OWNERSHIP_IDLE;
        private String ownerToken;
        private Runnable onClaimed;
        private Runnable onForfeited;
        private Closeable ownerWatch;
        private long renewId = Signaler.NO_CANCEL_ID;
        private long claimId = Signaler.NO_CANCEL_ID;
        private long claimDelay;

        private A2aPushTask(
            A2aBindingConfig binding,
            String agent,
            String taskId,
            String scopedConfigId,
            String cfgKey)
        {
            this.binding = binding;
            this.agent = agent;
            this.taskId = taskId;
            this.scopedConfigId = scopedConfigId;
            this.cfgKey = cfgKey;
            this.ownKey = ownKeyOf(cfgKey);
        }

        private void open(
            boolean takeover)
        {
            if (ownership == OWNERSHIP_IDLE)
            {
                ownership = OWNERSHIP_CLAIMING;
                claim(takeover);
            }
        }

        private void onOffered(
            String offered)
        {
            resume = offered;

            if (subscribe != null)
            {
                subscribe.cleanup(context.supplyTraceId());
                subscribe = null;
            }

            beginSubscribe();
        }

        private void establish(
            A2aPushAwaiter awaiter)
        {
            if (subscribe != null && StreamState.replyOpening(subscribe.state) && !StreamState.replyClosed(subscribe.state))
            {
                awaiter.established().run();
            }
            else
            {
                awaiters.add(awaiter);
                open(true);
            }
        }

        private void onPushed(
            A2aPushNotificationBeginExFW pushNotification)
        {
            pushId = pushNotification.pushId().asString();
            final OctetsFW blob = pushNotification.resume();
            final byte[] bytes = blob != null ? new byte[blob.sizeof()] : new byte[0];

            if (bytes.length > 0)
            {
                blob.buffer().getBytes(blob.offset(), bytes);
            }

            resume = bytes.length > 0 ? Base64.getEncoder().encodeToString(bytes) : null;
        }

        private byte[] resumeBytes()
        {
            return resume != null ? Base64.getDecoder().decode(resume) : NO_RESUME;
        }

        private JsonObject settledOf(
            JsonObject entry)
        {
            final JsonObjectBuilder settled = Json.createObjectBuilder(entry);

            if (pushId != null)
            {
                settled.add("pushId", pushId);

                if (resume != null)
                {
                    settled.add("resume", resume);
                }
            }

            return settled.build();
        }

        private void onEstablished()
        {
            final List<A2aPushAwaiter> established = List.copyOf(awaiters);

            awaiters.clear();
            established.forEach(awaiter -> awaiter.established().run());
        }

        private void refuse(
            A2aPushFailure failure)
        {
            final List<A2aPushAwaiter> refused = List.copyOf(awaiters);

            awaiters.clear();
            refused.forEach(awaiter -> awaiter.failed().accept(failure));
        }

        private void configure(
            JsonObject entry)
        {
            final JsonArray configs = Json.createArrayBuilder().add(entry).build();

            configId = entry.getString("id", null);
            principal = entry.getString("principal", null);
            targets = targetsOf(configs);
            persisted = entry.getBoolean("intent", false) ? null : entry;
            pushId = entry.getString("pushId", null);
            resume = entry.getString("resume", null);
        }

        private void onPersisted(
            JsonObject entry)
        {
            configure(entry);

            if (adopters.containsKey(binding.id))
            {
                tasks.putIfAbsent(taskKey(binding, cfgKey), this);
                open(false);
            }

            onTargets();
        }

        private void onTargets()
        {
            if (subscribe != null && StreamState.replyOpening(subscribe.state) && !StreamState.replyClosed(subscribe.state))
            {
                subscribe.grantWindow(context.supplyTraceId());
            }
        }

        private void abandon(
            long traceId)
        {
            tasks.remove(taskKey(binding, cfgKey));
            stop(traceId);

            final String token = ownerToken;

            ownerToken = null;
            ownership = OWNERSHIP_IDLE;

            if (token != null)
            {
                binding.pushStore.delete(ownKey, deleted -> binding.pushStore.unlock(ownKey, token, unlocked -> {}));
            }
        }

        private void claim(
            boolean takeover)
        {
            claimId = Signaler.NO_CANCEL_ID;
            binding.pushStore.lock(ownKey, config.pushLeaseTtl(), (key, token) ->
            {
                if (token != null)
                {
                    onOwned(token);
                }
                else if (takeover)
                {
                    binding.pushStore.get(ownKey, (k, value) -> takeOver(value, () -> retryClaim(true)));
                }
                else
                {
                    retryClaim(false);
                }
            });
        }

        private void steal(
            Runnable stolen,
            Runnable forfeited)
        {
            ownership = OWNERSHIP_CLAIMING;
            onClaimed = stolen;
            onForfeited = forfeited;

            binding.pushStore.lock(ownKey, config.pushLeaseTtl(), (key, token) ->
            {
                if (token != null)
                {
                    onOwned(token);
                }
                else
                {
                    binding.pushStore.get(ownKey, (k, value) -> takeOver(value, this::forfeit));
                }
            });
        }

        private void forfeit()
        {
            tasks.remove(taskKey(binding, cfgKey));
            ownership = OWNERSHIP_IDLE;
            onClaimed = null;

            final Runnable forfeited = onForfeited;

            onForfeited = null;
            forfeited.run();
        }

        private void claimed()
        {
            final Runnable stolen = onClaimed;

            onClaimed = null;
            onForfeited = null;

            if (stolen != null)
            {
                stolen.run();
            }
        }

        private void takeOver(
            String value,
            Runnable failed)
        {
            final String published = publishedToken(value);

            if (published != null)
            {
                binding.pushStore.unlock(ownKey, published, unlocked ->
                    binding.pushStore.lock(ownKey, config.pushLeaseTtl(), (key, token) ->
                    {
                        if (token != null)
                        {
                            onOwned(token);
                        }
                        else
                        {
                            failed.run();
                        }
                    }));
            }
            else
            {
                failed.run();
            }
        }

        private void retryClaim(
            boolean takeover)
        {
            if (takeover)
            {
                refuse(new A2aPushFailure(A2aError.INTERNAL_ERROR.code(), A2aError.INTERNAL_ERROR.message()));
            }

            if (takeover && targets.isEmpty())
            {
                abandon(context.supplyTraceId());
            }
            else
            {
                claimDelay = claimDelay == 0L
                    ? config.pushLeaseRetry().toMillis()
                    : Math.min(claimDelay * 2L, config.pushLeaseTtl().toMillis());
                claimId = context.signaler().signalAt(context.clock().millis() + claimDelay, 0, id -> claim(takeover));
            }
        }

        private void onOwned(
            String token)
        {
            if (tasks.get(taskKey(binding, cfgKey)) == this)
            {
                ownership = OWNERSHIP_OWNED;
                ownerToken = token;
                claimDelay = 0L;
                ownerWatch = binding.pushStore.watch(ownKey, (key, value) -> onOwnerChanged(value));
                binding.pushStore.put(ownKey, ownerRecord(token), config.pushLeaseTtl(), put ->
                {
                    claimed();
                    beginSubscribe();
                });
                scheduleRenew();
            }
            else
            {
                binding.pushStore.unlock(ownKey, token, unlocked -> {});
            }
        }

        private String ownerRecord(
            String token)
        {
            return Json.createObjectBuilder()
                .add("instanceId", instanceId)
                .add("worker", context.index())
                .add("affinity", affinity)
                .add("token", token)
                .add("rosters", Json.createArrayBuilder().add(rosterKeyOf(binding)))
                .build()
                .toString();
        }

        private void scheduleRenew()
        {
            renewId = context.signaler().signalAt(
                context.clock().millis() + config.pushLeaseTtl().dividedBy(3).toMillis(), 0, id -> onRenew());
        }

        private void onRenew()
        {
            renewId = Signaler.NO_CANCEL_ID;

            if (ownerToken != null)
            {
                binding.pushStore.renew(ownKey, ownerToken, config.pushLeaseTtl(), renewed ->
                {
                    if (renewed != null)
                    {
                        binding.pushStore.touch(ownKey, config.pushLeaseTtl(), touched -> {});
                        scheduleRenew();
                    }
                    else
                    {
                        onOwnershipLost();
                    }
                });
            }
        }

        private void onOwnerChanged(
            String value)
        {
            if (ownerToken != null && !ownerToken.equals(publishedToken(value)))
            {
                onOwnershipLost();
            }
        }

        private void onOwnershipLost()
        {
            final long traceId = context.supplyTraceId();

            tasks.remove(taskKey(binding, cfgKey));
            stop(traceId);
            ownerToken = null;
            ownership = OWNERSHIP_IDLE;

            final StoreHandler store = binding.pushStore;

            updateRoster(store, rosterKeyOf(binding), roster -> withdrawn(roster, cfgKey).toString(), () -> {});
        }

        private void stop(
            long traceId)
        {
            cancelRetry();

            if (ownerWatch != null)
            {
                try
                {
                    ownerWatch.close();
                }
                catch (IOException ex)
                {
                    ownerWatch = null;
                }

                ownerWatch = null;
            }

            if (renewId != Signaler.NO_CANCEL_ID)
            {
                context.signaler().cancel(renewId);
                renewId = Signaler.NO_CANCEL_ID;
            }

            if (claimId != Signaler.NO_CANCEL_ID)
            {
                context.signaler().cancel(claimId);
                claimId = Signaler.NO_CANCEL_ID;
            }

            if (subscribe != null)
            {
                subscribe.cleanup(traceId);
                subscribe = null;
            }
        }

        private void beginSubscribe()
        {
            if (subscribe == null && retryId == Signaler.NO_CANCEL_ID && ownership == OWNERSHIP_OWNED)
            {
                initiate(binding, context.supplyTraceId());
                subscribe = new A2aPushSubscribe(this);
                subscribe.doAppBegin(context.supplyTraceId());
            }
        }

        private boolean close(
            long bindingId)
        {
            final boolean closing = binding.id == bindingId;

            if (closing)
            {
                refuse(new A2aPushFailure(A2aError.INTERNAL_ERROR.code(), A2aError.INTERNAL_ERROR.message()));
                stop(context.supplyTraceId());

                if (ownerToken != null)
                {
                    final String token = ownerToken;

                    ownerToken = null;
                    binding.pushStore.unlock(ownKey, token, unlocked -> {});
                    binding.pushStore.touch(ownKey, config.pushLeaseRetry(), touched -> {});
                }
            }

            return closing;
        }

        private void onSubscribeClosed(
            long traceId,
            A2aPushFailure failure)
        {
            subscribe = null;

            refuse(failure);

            if (targets.isEmpty())
            {
                abandon(traceId);
            }
            else
            {
                final int shift = Math.min(attempts++, FEED_BACKOFF_SHIFT_MAX);
                final long cap = config.pushReconnect().isZero() ? Long.MAX_VALUE : config.pushReconnect().toMillis();
                final long backoff = Math.min(config.pushDeliveryBackoff().toMillis() << shift, cap);
                final long jittered = backoff / 2 + ThreadLocalRandom.current().nextLong(backoff / 2 + 1);

                retryId = context.signaler().signalAt(context.clock().millis() + jittered, 0, id -> onRetry());
            }
        }

        private void onRetry()
        {
            retryId = Signaler.NO_CANCEL_ID;
            beginSubscribe();
        }

        private void cancelRetry()
        {
            if (retryId != Signaler.NO_CANCEL_ID)
            {
                context.signaler().cancel(retryId);
                retryId = Signaler.NO_CANCEL_ID;
            }
        }

        private void onFinished(
            long traceId,
            Runnable finished)
        {
            if (subscribe != null)
            {
                subscribe.cleanup(traceId);
            }

            onCompleted(traceId, finished);
        }

        private void onCompleted(
            long traceId,
            Runnable completed)
        {
            cancelRetry();
            tasks.remove(taskKey(binding, cfgKey));

            if (subscribe != null && StreamState.replyClosed(subscribe.state))
            {
                subscribe.cleanup(traceId);
            }

            subscribe = null;

            if (renewId != Signaler.NO_CANCEL_ID)
            {
                context.signaler().cancel(renewId);
                renewId = Signaler.NO_CANCEL_ID;
            }

            final String token = ownerToken;

            ownerToken = null;
            ownership = OWNERSHIP_IDLE;

            withdraw(binding, cfgKey, idxKey(agent, taskId, principal), configId, () ->
            {
                if (token != null)
                {
                    binding.pushStore.delete(ownKey, deleted ->
                        binding.pushStore.unlock(ownKey, token, unlocked -> {}));
                }

                completed.run();
            });
        }
    }

    private final class A2aOfferFeed
    {
        private final List<A2aBindingConfig> bindings = new ArrayList<>();
        private final long routedId;

        private long originId;
        private long initialId;
        private long replyId;
        private MessageConsumer app;
        private int state;

        private long initialSeq;
        private long initialAck;
        private int initialMax;

        private long replySeq;
        private long replyAck;
        private int replyMax;

        private long reconnectId = Signaler.NO_CANCEL_ID;
        private int attempts;

        private A2aOfferFeed(
            long routedId)
        {
            this.routedId = routedId;
        }

        private boolean detach(
            long bindingId)
        {
            bindings.removeIf(b -> b.id == bindingId);

            final boolean empty = bindings.isEmpty();

            if (empty)
            {
                close(context.supplyTraceId());
            }

            return empty;
        }

        private void initiate(
            long traceId)
        {
            if (app == null)
            {
                doBegin(traceId);
            }
        }

        private void doBegin(
            long traceId)
        {
            reconnectId = Signaler.NO_CANCEL_ID;

            if (!bindings.isEmpty())
            {
                begin(traceId);
            }
        }

        private void begin(
            long traceId)
        {
            originId = bindings.get(0).id;
            initialSeq = 0;
            initialAck = 0;
            initialMax = 0;
            replySeq = 0;
            replyAck = 0;
            replyMax = 0;
            initialId = context.supplyInitialId(routedId);
            replyId = context.supplyReplyId(initialId);
            state = StreamState.openingInitial(0);

            final A2aBeginExFW beginEx = a2aBeginExRW
                .wrap(extBuffer, 0, extBuffer.capacity())
                .typeId(a2aTypeId)
                .listPushNotifications(l -> l.agent((String) null))
                .build();

            app = server.newStream(this::onAppMessage, originId, routedId, 0L, initialId, initialSeq, initialAck, state,
                initialMax, traceId, 0L, 0L, beginEx);

            if (app == null)
            {
                onClosed(traceId);
            }
        }

        private void close(
            long traceId)
        {
            if (reconnectId != Signaler.NO_CANCEL_ID)
            {
                context.signaler().cancel(reconnectId);
                reconnectId = Signaler.NO_CANCEL_ID;
            }

            cleanup(traceId);
        }

        private void cleanup(
            long traceId)
        {
            if (app != null && !StreamState.initialClosed(state))
            {
                state = StreamState.closeInitial(StreamState.abortingInitial(state));
                server.doAbort(app, originId, routedId, initialId, initialSeq, initialAck, state, initialMax, traceId, 0L);
            }

            if (app != null && !StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);
                server.doReset(app, originId, routedId, replyId, replySeq, replyAck, state, replyMax, traceId, 0L, emptyRO);
            }
        }

        private void onClosed(
            long traceId)
        {
            cleanup(traceId);
            bindings.forEach(A2aServerPushFactory.this::adoptOnExpiry);

            if (!config.pushReconnect().isZero())
            {
                final int shift = Math.min(attempts++, FEED_BACKOFF_SHIFT_MAX);
                final long backoff = Math.min(FEED_BACKOFF_MILLIS << shift, config.pushReconnect().toMillis());
                final long jittered = backoff / 2 + ThreadLocalRandom.current().nextLong(backoff / 2 + 1);

                reconnectId = context.signaler().signalAt(context.clock().millis() + jittered, 0,
                    id -> doBegin(context.supplyTraceId()));
            }
        }

        private void onAppMessage(
            int msgTypeId,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            switch (msgTypeId)
            {
            case BeginFW.TYPE_ID:
                final BeginFW begin = beginRO.wrap(buffer, index, index + length);
                onAppBegin(begin);
                break;
            case DataFW.TYPE_ID:
                final DataFW data = dataRO.wrap(buffer, index, index + length);
                onAppData(data);
                break;
            case EndFW.TYPE_ID:
                final EndFW end = endRO.wrap(buffer, index, index + length);
                state = StreamState.closeReply(state);
                attempts = 0;
                onClosed(end.traceId());
                break;
            case AbortFW.TYPE_ID:
                final AbortFW abort = abortRO.wrap(buffer, index, index + length);
                state = StreamState.closeReply(state);
                attempts = 0;
                onClosed(abort.traceId());
                break;
            case WindowFW.TYPE_ID:
                final WindowFW window = windowRO.wrap(buffer, index, index + length);
                initialAck = window.acknowledge();
                initialMax = window.maximum();
                state = StreamState.openInitial(state);
                break;
            case ResetFW.TYPE_ID:
                final ResetFW reset = resetRO.wrap(buffer, index, index + length);
                state = StreamState.closeInitial(state);
                onClosed(reset.traceId());
                break;
            default:
                break;
            }
        }

        private void onAppBegin(
            BeginFW begin)
        {
            replySeq = begin.sequence();
            replyAck = begin.acknowledge();
            replyMax = decodeMax;
            state = StreamState.openingReply(state);

            bindings.forEach(b -> abstainFromExpiry(b.id));
            doWindow(begin.traceId());
        }

        private void onAppData(
            DataFW data)
        {
            final A2aDataExFW dataEx = data.extension().sizeof() > 0 ? data.extension().get(a2aDataExRO::tryWrap) : null;

            replySeq = data.sequence() + data.reserved();

            if (dataEx != null && dataEx.kind() == A2aDataExFW.KIND_PUSH_OFFER)
            {
                final OctetsFW resume = dataEx.pushOffer().resume();
                final byte[] bytes = new byte[resume != null ? resume.sizeof() : 0];

                if (bytes.length > 0)
                {
                    resume.buffer().getBytes(resume.offset(), bytes);
                }

                onOffer(bindings, dataEx.pushOffer().pushId().asString(), bytes);
            }

            replyAck = replySeq;
            doWindow(data.traceId());
        }

        private void doWindow(
            long traceId)
        {
            if (!StreamState.replyClosed(state))
            {
                state = StreamState.openReply(state);
                server.doWindow(app, originId, routedId, replyId, replySeq, replyAck, state, replyMax, traceId, 0L, 0L, 0);
            }
        }
    }

    private final class A2aPushSubscribe
    {
        private final A2aPushTask task;
        private final long originId;
        private final long authorization;

        private long routedId;
        private long redirectedId;
        private long streamAffinity;
        private long initialId;
        private long replyId;

        private MessageConsumer app;
        private int state;

        private long initialSeq;
        private long initialAck;
        private int initialMax;

        private long replySeq;
        private long replyAck;
        private int replyMax;

        private int backlogSlot = NO_SLOT;
        private int backlogLimit;
        private A2aPushEvent event;

        private A2aPushSubscribe(
            A2aPushTask task)
        {
            this.task = task;
            this.originId = task.binding.id;
            this.routedId = task.subscribeRoutedId != 0L ? task.subscribeRoutedId : task.binding.pushRouteId();
            this.initialId = context.supplyInitialId(routedId);
            this.replyId = context.supplyReplyId(initialId);
            this.authorization = task.subscribeAuthorization;
            task.subscribeAuthorization = 0L;
            task.subscribeRoutedId = 0L;
        }

        private void doAppBegin(
            long traceId)
        {
            state = StreamState.openingInitial(state);

            final A2aBeginExFW.Builder builder = a2aBeginExRW
                .wrap(extBuffer, 0, extBuffer.capacity())
                .typeId(a2aTypeId);

            final A2aBeginExFW beginEx = builder.pushNotification(b ->
            {
                if (task.agent != null)
                {
                    b.agent(task.agent);
                }
                b.taskId(task.taskId);

                if (task.persisted == null && task.pushId == null)
                {
                    b.configId(task.scopedConfigId).resume(r -> r.set(NO_RESUME));
                }
                else
                {
                    if (task.pushId != null)
                    {
                        b.pushId(task.pushId);
                    }

                    b.resume(r -> r.set(task.resumeBytes()));
                }
            }).build();

            doAppBegin(traceId, beginEx);
        }

        private void doAppBegin(
            long traceId,
            Flyweight beginEx)
        {
            app = server.newStream(this::onAppMessage, originId, routedId, redirectedId, initialId, initialSeq, initialAck,
                state, initialMax, traceId, authorization, streamAffinity, beginEx);

            if (app == null)
            {
                onClosed(traceId);
            }
        }

        private void onAppRedirect(
            RedirectFW redirect)
        {
            final long traceId = redirect.traceId();

            if (redirectedId != 0L || StreamState.replyOpening(state))
            {
                onClosed(traceId);
            }
            else
            {
                server.doReset(app, originId, routedId, replyId, replySeq, replyAck, StreamState.closeReply(state), replyMax,
                    traceId, authorization, emptyRO);

                redirectedId = routedId;
                streamAffinity = redirect.affinity();
                routedId = context.resolveRoutedId(redirectedId, streamAffinity);
                initialId = context.supplyInitialId(routedId, streamAffinity);
                replyId = context.supplyReplyId(initialId);
                state = StreamState.openingInitial(0);

                doAppBegin(traceId, redirect.extension());
            }
        }

        private void doAppWindow(
            long traceId)
        {
            state = StreamState.openReply(state);
            server.doWindow(app, originId, routedId, replyId, replySeq, replyAck, state, replyMax, traceId, authorization, 0L,
                RECORD_HEADER);
        }

        private void cleanup(
            long traceId)
        {
            if (app != null && !StreamState.initialClosed(state))
            {
                final boolean graceful = StreamState.replyClosed(state) && !StreamState.replyAborting(state);

                state = StreamState.closeInitial(state);

                if (graceful)
                {
                    server.doEnd(app, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                        traceId, authorization);
                }
                else
                {
                    state = StreamState.abortingInitial(state);
                    server.doAbort(app, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                        traceId, authorization);
                }
            }

            if (app != null && !StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);
                server.doReset(app, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, authorization, emptyRO);
            }

            if (event != null)
            {
                event.abandon(traceId);
                event = null;
            }

            releaseBacklog();
        }

        private void releaseBacklog()
        {
            if (backlogSlot != NO_SLOT)
            {
                decodePool.release(backlogSlot);
                backlogSlot = NO_SLOT;
                backlogLimit = 0;
            }
        }

        private void onClosed(
            long traceId)
        {
            onClosed(traceId, new A2aPushFailure(A2aError.TASK_NOT_FOUND.code(), A2aError.TASK_NOT_FOUND.message()));
        }

        private void onClosed(
            long traceId,
            A2aPushFailure failure)
        {
            cleanup(traceId);

            if (task.subscribe == this)
            {
                task.onSubscribeClosed(traceId, failure);
            }
        }

        private void grantWindow(
            long traceId)
        {
            if (!StreamState.replyOpened(state))
            {
                doAppWindow(traceId);
            }
        }

        private void onAppMessage(
            int msgTypeId,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            switch (msgTypeId)
            {
            case RedirectFW.TYPE_ID:
                onAppRedirect(redirectRO.wrap(buffer, index, index + length));
                break;
            case BeginFW.TYPE_ID:
                final BeginFW begin = beginRO.wrap(buffer, index, index + length);
                onAppBegin(begin);
                break;
            case DataFW.TYPE_ID:
                final DataFW data = dataRO.wrap(buffer, index, index + length);
                onAppData(data);
                break;
            case EndFW.TYPE_ID:
                final EndFW end = endRO.wrap(buffer, index, index + length);
                onAppEnd(end);
                break;
            case AbortFW.TYPE_ID:
                final AbortFW abort = abortRO.wrap(buffer, index, index + length);
                onAppAbort(abort);
                break;
            case FlushFW.TYPE_ID:
                final FlushFW flush = flushRO.wrap(buffer, index, index + length);
                onAppFlush(flush);
                break;
            case WindowFW.TYPE_ID:
                final WindowFW window = windowRO.wrap(buffer, index, index + length);
                onAppWindow(window);
                break;
            case ResetFW.TYPE_ID:
                final ResetFW reset = resetRO.wrap(buffer, index, index + length);
                onAppReset(reset);
                break;
            default:
                break;
            }
        }

        private void onAppBegin(
            BeginFW begin)
        {
            state = StreamState.openingReply(state);
            replySeq = begin.sequence();
            replyAck = begin.acknowledge();
            replyMax = decodeMax;

            if (task.subscribe == this)
            {
                final OctetsFW extension = begin.extension();
                final A2aBeginExFW beginEx = extension.sizeof() > 0
                    ? a2aBeginExRO.tryWrap(extension.buffer(), extension.offset(), extension.limit())
                    : null;

                if (beginEx != null && beginEx.kind() == KIND_PUSH_NOTIFICATION)
                {
                    task.onPushed(beginEx.pushNotification());
                }

                task.onEstablished();
            }

            if (!task.targets.isEmpty())
            {
                grantWindow(begin.traceId());
            }
        }

        private void onAppData(
            DataFW data)
        {
            final long traceId = data.traceId();
            final OctetsFW payload = data.payload();
            final int length = payload != null ? payload.sizeof() : 0;

            replySeq = data.sequence() + data.reserved();

            if (task.subscribe != this)
            {
                onClosed(traceId);
            }
            else
            {
                enqueue(data, payload, length);
            }
        }

        private void enqueue(
            DataFW data,
            OctetsFW payload,
            int length)
        {
            final long traceId = data.traceId();

            if (backlogSlot == NO_SLOT)
            {
                backlogSlot = decodePool.acquire(replyId);
            }

            if (backlogSlot == NO_SLOT)
            {
                onClosed(traceId);
            }
            else
            {
                final int flags = data.flags();
                final A2aDataExFW dataEx = (flags & INIT) != 0 && data.extension().sizeof() > 0
                    ? data.extension().get(a2aDataExRO::tryWrap)
                    : null;
                final boolean last = dataEx != null && (dataEx.kind() == A2aDataExFW.KIND_TASK
                    ? terminal(dataEx.task().state().get())
                    : dataEx.kind() == A2aDataExFW.KIND_STATUS_UPDATE && terminal(dataEx.statusUpdate().state().get()));

                appendRecord(flags, last, data.reserved(), payload.buffer(), payload.offset(), length);
                drain(traceId);
            }
        }

        private void appendRecord(
            int flags,
            boolean last,
            int reserved,
            DirectBufferEx buffer,
            int offset,
            int length)
        {
            final MutableDirectBufferEx backlog = decodePool.buffer(backlogSlot);

            backlog.putInt(backlogLimit + RECORD_FLAGS, flags);
            backlog.putInt(backlogLimit + RECORD_TERMINAL, last ? 1 : 0);
            backlog.putInt(backlogLimit + RECORD_RESERVED, reserved);
            backlog.putInt(backlogLimit + RECORD_LENGTH, length);

            if (length > 0)
            {
                backlog.putBytes(backlogLimit + RECORD_HEADER, buffer, offset, length);
            }

            backlogLimit += RECORD_HEADER + length;
        }

        private void drain(
            long traceId)
        {
            boolean advanced = backlogLimit > 0;

            while (advanced)
            {
                advanced = false;

                final MutableDirectBufferEx backlog = decodePool.buffer(backlogSlot);
                final int flags = backlog.getInt(RECORD_FLAGS);
                final int length = backlog.getInt(RECORD_LENGTH);

                if ((flags & INIT) != 0 && event == null)
                {
                    event = new A2aPushEvent(this, backlog.getInt(RECORD_TERMINAL) != 0);
                    backlog.putInt(RECORD_FLAGS, flags & ~INIT);
                    event.begin(traceId);
                }

                if (event != null && (backlog.getInt(RECORD_FLAGS) & INIT) == 0)
                {
                    advanced = event.write(traceId, backlog, RECORD_HEADER, length);

                    if (advanced)
                    {
                        final int reserved = backlog.getInt(RECORD_RESERVED);
                        final int consumed = RECORD_HEADER + length;

                        compactBuffer.putBytes(0, backlog, consumed, backlogLimit - consumed);
                        backlog.putBytes(0, compactBuffer, 0, backlogLimit - consumed);
                        backlogLimit -= consumed;
                        replyAck += reserved;

                        if ((flags & FIN) != 0)
                        {
                            event.seal(traceId);
                        }

                        advanced = backlogLimit > 0 && event != null;

                        if (backlogLimit == 0)
                        {
                            releaseBacklog();
                        }

                        if (app != null && !StreamState.replyClosed(state))
                        {
                            doAppWindow(traceId);
                        }
                    }
                }
            }
        }

        private void onEventComplete(
            long traceId,
            boolean terminal)
        {
            event = null;

            if (terminal)
            {
                task.onCompleted(traceId, () -> {});
            }
            else
            {
                if (backlogLimit > 0)
                {
                    drain(traceId);
                }

                closeIfDrained(traceId);
            }
        }

        private void closeIfDrained(
            long traceId)
        {
            if (StreamState.replyClosed(state) && event == null && backlogLimit == 0)
            {
                onClosed(traceId);
            }
        }

        private void onAppFlush(
            FlushFW flush)
        {
            replySeq = flush.sequence() + flush.reserved();
        }

        private void onAppEnd(
            EndFW end)
        {
            state = StreamState.closeReply(state);
            closeIfDrained(end.traceId());
        }

        private void onAppAbort(
            AbortFW abort)
        {
            state = StreamState.abortingReply(state);
            state = StreamState.closeReply(state);
            closeIfDrained(abort.traceId());
        }

        private void onAppWindow(
            WindowFW window)
        {
            state = StreamState.openInitial(state);
            initialAck = window.acknowledge();
            initialMax = window.maximum();
        }

        private void onAppReset(
            ResetFW reset)
        {
            final long traceId = reset.traceId();
            final OctetsFW extension = reset.extension();
            final A2aResetExFW resetEx = extension.sizeof() > 0 ? extension.get(a2aResetExRO::tryWrap) : null;
            final boolean error = resetEx != null && resetEx.kind() == A2aResetExFW.KIND_ERROR;
            final boolean stale = error && (terminalOf(resetEx.error().code()) ||
                resetEx.error().code() == ERROR_CODE_TASK_NOT_FOUND && task.persisted != null);
            final A2aPushFailure failure = resetEx != null
                ? new A2aPushFailure(error ? resetEx.error().code() : A2aError.TASK_NOT_FOUND.code(),
                    error ? resetEx.error().message().asString() : A2aError.TASK_NOT_FOUND.message(), bytesOf(extension))
                : new A2aPushFailure(A2aError.TASK_NOT_FOUND.code(), A2aError.TASK_NOT_FOUND.message());

            if (stale)
            {
                task.refuse(failure);
                task.onFinished(traceId, () -> {});
            }
            else
            {
                onClosed(traceId, failure);
            }
        }
    }

    private final class A2aPushDelete
    {
        private final A2aBindingConfig binding;
        private final A2aPushDeletion deletion;
        private final String scopedConfigId;
        private final byte[] resume;
        private final long originId;
        private final long authorization;

        private long routedId;
        private long redirectedId;
        private long streamAffinity;
        private long initialId;
        private long replyId;

        private MessageConsumer app;
        private int state;

        private long initialSeq;
        private long initialAck;
        private int initialMax;

        private long replySeq;
        private long replyAck;
        private int replyMax;
        private long timeoutId = Signaler.NO_CANCEL_ID;

        private A2aPushDelete(
            A2aBindingConfig binding,
            A2aPushDeletion deletion,
            String scopedConfigId,
            String resume,
            long authorization,
            long routedId)
        {
            this.binding = binding;
            this.deletion = deletion;
            this.scopedConfigId = scopedConfigId;
            this.resume = resume != null ? Base64.getDecoder().decode(resume) : NO_RESUME;
            this.originId = binding.id;
            this.authorization = authorization;
            this.routedId = routedId != 0L ? routedId : binding.pushRouteId();
            this.initialId = context.supplyInitialId(this.routedId);
            this.replyId = context.supplyReplyId(initialId);
        }

        private void doAppBegin(
            long traceId)
        {
            state = StreamState.openingInitial(state);

            final A2aBeginExFW beginEx = a2aBeginExRW
                .wrap(extBuffer, 0, extBuffer.capacity())
                .typeId(a2aTypeId)
                .pushNotification(b ->
                {
                    if (deletion.agent() != null)
                    {
                        b.agent(deletion.agent());
                    }

                    b.taskId(deletion.taskId()).configId(scopedConfigId).resume(r -> r.set(resume));
                })
                .build();

            timeoutId = context.signaler().signalAt(
                context.clock().millis() + config.pushDeleteTimeout().toMillis(), 0, id -> onTimeout());

            doAppBegin(traceId, beginEx);
        }

        private void onTimeout()
        {
            timeoutId = Signaler.NO_CANCEL_ID;

            if (app != null && !StreamState.initialClosed(state))
            {
                final long traceId = context.supplyTraceId();

                state = StreamState.closeInitial(StreamState.abortingInitial(state));
                server.doAbort(app, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                    traceId, authorization);

                if (!StreamState.replyClosed(state))
                {
                    state = StreamState.closeReply(state);
                    server.doReset(app, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                        traceId, authorization, emptyRO);
                }
            }
        }

        private void cancelTimeout()
        {
            if (timeoutId != Signaler.NO_CANCEL_ID)
            {
                context.signaler().cancel(timeoutId);
                timeoutId = Signaler.NO_CANCEL_ID;
            }
        }

        private void doAppBegin(
            long traceId,
            Flyweight beginEx)
        {
            app = server.newStream(this::onAppMessage, originId, routedId, redirectedId, initialId, initialSeq, initialAck,
                state, initialMax, traceId, authorization, streamAffinity, beginEx);
        }

        private void onAppMessage(
            int msgTypeId,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            switch (msgTypeId)
            {
            case RedirectFW.TYPE_ID:
                onAppRedirect(redirectRO.wrap(buffer, index, index + length));
                break;
            case WindowFW.TYPE_ID:
                onAppWindow(windowRO.wrap(buffer, index, index + length));
                break;
            case BeginFW.TYPE_ID:
                final BeginFW begin = beginRO.wrap(buffer, index, index + length);
                state = StreamState.openingReply(state);
                replySeq = begin.sequence();
                replyAck = begin.acknowledge();
                break;
            case EndFW.TYPE_ID:
            case AbortFW.TYPE_ID:
                state = StreamState.closeReply(state);
                break;
            case ResetFW.TYPE_ID:
                cancelTimeout();
                state = StreamState.closeInitial(state);
                break;
            default:
                break;
            }
        }

        private void onAppWindow(
            WindowFW window)
        {
            state = StreamState.openInitial(state);
            initialAck = window.acknowledge();
            initialMax = window.maximum();

            if (initialMax > 0 && !StreamState.initialClosed(state))
            {
                cancelTimeout();
                state = StreamState.closeInitial(state);
                server.doEnd(app, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                    window.traceId(), authorization);
            }
        }

        private void onAppRedirect(
            RedirectFW redirect)
        {
            final long traceId = redirect.traceId();

            if (redirectedId == 0L && !StreamState.initialClosed(state))
            {
                server.doReset(app, originId, routedId, replyId, replySeq, replyAck, StreamState.closeReply(state), replyMax,
                    traceId, authorization, emptyRO);

                redirectedId = routedId;
                streamAffinity = redirect.affinity();
                routedId = context.resolveRoutedId(redirectedId, streamAffinity);
                initialId = context.supplyInitialId(routedId, streamAffinity);
                replyId = context.supplyReplyId(initialId);
                state = StreamState.openingInitial(0);

                doAppBegin(traceId, redirect.extension());
            }
        }
    }

    private final class A2aPushEvent
    {
        private final A2aPushSubscribe subscribe;
        private final boolean terminal;
        private final List<A2aPushDelivery> deliveries = new ArrayList<>();

        private int state;
        private int retainedSlot = NO_SLOT;
        private int retainedLimit;

        private A2aPushEvent(
            A2aPushSubscribe subscribe,
            boolean terminal)
        {
            this.subscribe = subscribe;
            this.terminal = terminal;
        }

        private void begin(
            long traceId)
        {
            retainedSlot = retainPool.acquire(subscribe.replyId);

            for (A2aPushTarget target : subscribe.task.targets)
            {
                deliveries.add(new A2aPushDelivery(this, target));
            }

            deliveries.forEach(d -> d.start(traceId));
        }

        private boolean write(
            long traceId,
            DirectBufferEx buffer,
            int offset,
            int length)
        {
            boolean written;

            if (retainedSlot != NO_SLOT && retainedLimit + length <= decodeMax)
            {
                retainPool.buffer(retainedSlot).putBytes(retainedLimit, buffer, offset, length);
                retainedLimit += length;
                deliveries.forEach(d -> d.pump(traceId));
                written = true;
            }
            else
            {
                if (retainedSlot != NO_SLOT && deliveries.stream().allMatch(A2aPushDelivery::caughtUp))
                {
                    retainPool.release(retainedSlot);
                    retainedSlot = NO_SLOT;
                    deliveries.forEach(A2aPushDelivery::onRetentionLost);
                }

                written = retainedSlot == NO_SLOT && streamLockstep(traceId, buffer, offset, length);
            }

            return written;
        }

        private boolean streamLockstep(
            long traceId,
            DirectBufferEx buffer,
            int offset,
            int length)
        {
            boolean written = true;

            for (A2aPushDelivery delivery : deliveries)
            {
                written &= delivery.write(traceId, buffer, offset, length);
            }

            if (written)
            {
                deliveries.forEach(d -> d.progress = 0);
            }

            return written;
        }

        private void seal(
            long traceId)
        {
            state |= EVENT_SEALED;
            deliveries.forEach(d -> d.onSealed(traceId));
            completeIfDone(traceId);
        }

        private boolean sealed()
        {
            return (state & EVENT_SEALED) != 0;
        }

        private void completeIfDone(
            long traceId)
        {
            if (sealed() && deliveries.stream().allMatch(A2aPushDelivery::done))
            {
                release();
                subscribe.onEventComplete(traceId, terminal);
            }
        }

        private void abandon(
            long traceId)
        {
            deliveries.forEach(d -> d.abandon(traceId));
            release();
        }

        private void release()
        {
            if (retainedSlot != NO_SLOT)
            {
                retainPool.release(retainedSlot);
                retainedSlot = NO_SLOT;
            }
        }
    }

    private final class A2aPushDelivery
    {
        private final A2aPushEvent event;
        private final A2aPushTarget target;

        private A2aPushAttempt attempt;
        private int state = DELIVERY_ACTIVE;
        private int attempts;
        private int progress;
        private int sent;
        private long retryId = Signaler.NO_CANCEL_ID;

        private A2aPushDelivery(
            A2aPushEvent event,
            A2aPushTarget target)
        {
            this.event = event;
            this.target = target;
        }

        private boolean done()
        {
            return state == DELIVERY_DELIVERED || state == DELIVERY_ABANDONED;
        }

        private void start(
            long traceId)
        {
            InetAddress[] addresses = null;

            try
            {
                addresses = context.resolveHost(hostOf(target.url()));
            }
            catch (Exception ex)
            {
                addresses = null;
            }
            if (addresses == null)
            {
                onFailed(traceId);
            }
            else if (!event.subscribe.task.binding.pushPolicy.permits(target.url(), addresses))
            {
                finish(traceId, DELIVERY_ABANDONED);
            }
            else
            {
                state = DELIVERY_ACTIVE;
                sent = 0;
                attempt = new A2aPushAttempt(this);
                attempt.doBegin(traceId);
            }
        }

        private boolean write(
            long traceId,
            DirectBufferEx buffer,
            int offset,
            int length)
        {
            if (state == DELIVERY_ACTIVE && attempt != null)
            {
                progress += attempt.doData(buffer, offset + progress, length - progress);
            }

            return state != DELIVERY_ACTIVE || attempt == null || progress == length;
        }

        private void onSealed(
            long traceId)
        {
            if (state == DELIVERY_READY)
            {
                replay(traceId);
            }
            else if (event.retainedSlot != NO_SLOT)
            {
                pump(traceId);
            }
            else if (state == DELIVERY_ACTIVE && attempt != null)
            {
                attempt.doEnd(traceId);
            }
        }

        private boolean caughtUp()
        {
            return state != DELIVERY_ACTIVE || attempt == null || sent == event.retainedLimit;
        }

        private void pump(
            long traceId)
        {
            if (attempt != null && state == DELIVERY_ACTIVE && event.retainedSlot != NO_SLOT)
            {
                final MutableDirectBufferEx retained = retainPool.buffer(event.retainedSlot);

                sent += attempt.doData(retained, sent, event.retainedLimit - sent);

                if (sent == event.retainedLimit && event.sealed())
                {
                    attempt.doEnd(traceId);
                }
            }
        }

        private void onRetentionLost()
        {
            if (state == DELIVERY_WAITING || state == DELIVERY_READY)
            {
                cancelRetry();
                state = DELIVERY_ABANDONED;
            }
        }

        private void onAccepted(
            long traceId)
        {
            finish(traceId, DELIVERY_DELIVERED);
        }

        private void onRejected(
            long traceId,
            int status)
        {
            if (status >= 500 || status == 0)
            {
                onFailed(traceId);
            }
            else
            {
                finish(traceId, DELIVERY_ABANDONED);
            }
        }

        private void onFailed(
            long traceId)
        {
            if (attempt != null)
            {
                attempt.cleanup(traceId);
                attempt = null;
            }

            if (event.retainedSlot != NO_SLOT && attempts < config.pushDeliveryRetries())
            {
                final long delay = config.pushDeliveryBackoff().toMillis() << attempts;

                attempts++;
                state = DELIVERY_WAITING;
                retryId = context.signaler().signalAt(context.clock().millis() + delay, 0, id -> onRetry());
            }
            else
            {
                finish(traceId, DELIVERY_ABANDONED);
            }
        }

        private void onRetry()
        {
            retryId = Signaler.NO_CANCEL_ID;
            state = DELIVERY_READY;

            if (event.sealed())
            {
                replay(context.supplyTraceId());
            }
        }

        private void replay(
            long traceId)
        {
            start(traceId);
            pump(traceId);
        }

        private void onAttemptWindow(
            long traceId)
        {
            pump(traceId);

            if (!event.sealed())
            {
                event.subscribe.drain(traceId);
            }
        }

        private void abandon(
            long traceId)
        {
            if (!done())
            {
                cancelRetry();

                if (attempt != null)
                {
                    attempt.cleanup(traceId);
                    attempt = null;
                }

                state = DELIVERY_ABANDONED;
            }
        }

        private void finish(
            long traceId,
            int outcome)
        {
            cancelRetry();

            if (attempt != null)
            {
                attempt.cleanup(traceId);
                attempt = null;
            }

            state = outcome;
            event.completeIfDone(traceId);
        }

        private void cancelRetry()
        {
            if (retryId != Signaler.NO_CANCEL_ID)
            {
                context.signaler().cancel(retryId);
                retryId = Signaler.NO_CANCEL_ID;
            }
        }
    }

    private final class A2aPushAttempt
    {
        private final A2aPushDelivery delivery;
        private final long originId;
        private final long routedId;
        private final long initialId;
        private final long replyId;

        private MessageConsumer http;
        private int state;
        private int status;

        private long initialSeq;
        private long initialAck;
        private int initialMax;
        private int initialPad;

        private long replySeq;
        private long replyAck;
        private int replyMax;

        private A2aPushAttempt(
            A2aPushDelivery delivery)
        {
            this.delivery = delivery;
            this.originId = delivery.event.subscribe.task.binding.id;
            this.routedId = delivery.event.subscribe.task.binding.pushExitId;
            this.initialId = context.supplyInitialId(routedId);
            this.replyId = context.supplyReplyId(initialId);
        }

        private void doBegin(
            long traceId)
        {
            final A2aPushTarget target = delivery.target;
            final URI uri = URI.create(target.url());
            final String authority = String.format("%s:%d", uri.getHost(),
                uri.getPort() != -1 ? uri.getPort() : "https".equals(uri.getScheme()) ? 443 : 80);
            final String path = uri.getRawPath() == null || uri.getRawPath().isEmpty() ? "/" : uri.getRawPath();

            final HttpBeginExFW.Builder builder = httpBeginExRW.wrap(extBuffer, 0, extBuffer.capacity())
                .typeId(httpTypeId)
                .headersItem(h -> h.name(HTTP_HEADER_METHOD).value(HTTP_METHOD_POST))
                .headersItem(h -> h.name(HTTP_HEADER_SCHEME).value(uri.getScheme()))
                .headersItem(h -> h.name(HTTP_HEADER_AUTHORITY).value(authority))
                .headersItem(h -> h.name(HTTP_HEADER_PATH).value(path))
                .headersItem(h -> h.name(HTTP_HEADER_CONTENT_TYPE).value(CONTENT_TYPE_A2A_JSON))
                .headersItem(h -> h.name(HTTP_HEADER_A2A_VERSION).value(VERSION_CANONICAL));

            if (target.token() != null)
            {
                builder.headersItem(h -> h.name(HTTP_HEADER_NOTIFICATION_TOKEN).value(target.token()));
            }

            if (target.credentials() != null)
            {
                final String scheme = target.scheme() != null ? target.scheme() : SCHEME_DEFAULT;

                builder.headersItem(h -> h.name(HTTP_HEADER_AUTHORIZATION).value(scheme + " " + target.credentials()));
            }

            state = StreamState.openingInitial(state);

            http = server.newStream(this::onHttpMessage, originId, routedId, initialId, initialSeq, initialAck, state,
                initialMax, traceId, 0L, 0L, builder.build());

            if (http == null)
            {
                delivery.onFailed(traceId);
            }
        }

        private int doData(
            DirectBufferEx buffer,
            int offset,
            int length)
        {
            final int window = Math.max(initialMax - (int) (initialSeq - initialAck) - initialPad, 0);
            final int written = Math.min(window, length);

            if (written > 0)
            {
                final int reserved = written + initialPad;

                server.doData(http, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                    0L, 0L, COMPLETE, 0L, reserved, buffer, offset, written);

                initialSeq += reserved;

                assert initialSeq <= initialAck + initialMax;
            }

            return written;
        }

        private void doEnd(
            long traceId)
        {
            if (http != null && !StreamState.initialClosed(state))
            {
                state = StreamState.closeInitial(state);
                server.doEnd(http, originId, routedId, initialId, initialSeq, initialAck, state, initialMax, traceId, 0L);
            }
        }

        private void cleanup(
            long traceId)
        {
            if (http != null && !StreamState.initialClosed(state))
            {
                state = StreamState.closeInitial(state);
                state = StreamState.abortingInitial(state);
                server.doAbort(http, originId, routedId, initialId, initialSeq, initialAck, state, initialMax, traceId, 0L);
            }

            if (http != null && !StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);
                server.doReset(http, originId, routedId, replyId, replySeq, replyAck, state, replyMax, traceId, 0L, emptyRO);
            }
        }

        private void onHttpMessage(
            int msgTypeId,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            switch (msgTypeId)
            {
            case BeginFW.TYPE_ID:
                final BeginFW begin = beginRO.wrap(buffer, index, index + length);
                onHttpBegin(begin);
                break;
            case DataFW.TYPE_ID:
                final DataFW data = dataRO.wrap(buffer, index, index + length);
                onHttpData(data);
                break;
            case EndFW.TYPE_ID:
                final EndFW end = endRO.wrap(buffer, index, index + length);
                onHttpEnd(end);
                break;
            case AbortFW.TYPE_ID:
                final AbortFW abort = abortRO.wrap(buffer, index, index + length);
                onHttpAbort(abort);
                break;
            case WindowFW.TYPE_ID:
                final WindowFW window = windowRO.wrap(buffer, index, index + length);
                onHttpWindow(window);
                break;
            case ResetFW.TYPE_ID:
                final ResetFW reset = resetRO.wrap(buffer, index, index + length);
                onHttpReset(reset);
                break;
            default:
                break;
            }
        }

        private void onHttpBegin(
            BeginFW begin)
        {
            final long traceId = begin.traceId();
            final OctetsFW extension = begin.extension();
            final HttpBeginExFW httpBeginEx = extension.sizeof() > 0
                ? httpBeginExRO.tryWrap(extension.buffer(), extension.offset(), extension.limit())
                : null;
            final HttpHeaderFW statusHeader = httpBeginEx != null
                ? httpBeginEx.headers().matchFirst(h -> HTTP_HEADER_STATUS.equals(h.name().asString()))
                : null;
            final String value = statusHeader != null ? statusHeader.value().asString() : null;

            state = StreamState.openingReply(state);
            replySeq = begin.sequence();
            replyAck = begin.acknowledge();
            replyMax = decodeMax;
            status = value != null ? Integer.parseInt(value) : 0;

            state = StreamState.openReply(state);
            server.doWindow(http, originId, routedId, replyId, replySeq, replyAck, state, replyMax, traceId, 0L, 0L, 0);

            if (value != null && !value.startsWith(STATUS_SUCCESSFUL_PREFIX) && current())
            {
                delivery.onRejected(traceId, status);
            }
        }

        private void onHttpData(
            DataFW data)
        {
            replySeq = data.sequence() + data.reserved();
            replyAck = replySeq;

            server.doWindow(http, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                data.traceId(), 0L, 0L, 0);
        }

        private void onHttpEnd(
            EndFW end)
        {
            state = StreamState.closeReply(state);

            if (!current())
            {
                cleanup(end.traceId());
            }
            else if (status >= 200 && status < 300)
            {
                delivery.onAccepted(end.traceId());
            }
            else
            {
                delivery.onRejected(end.traceId(), status);
            }
        }

        private void onHttpAbort(
            AbortFW abort)
        {
            state = StreamState.closeReply(state);

            if (current())
            {
                delivery.onRejected(abort.traceId(), 0);
            }
        }

        private void onHttpWindow(
            WindowFW window)
        {
            state = StreamState.openInitial(state);
            initialAck = window.acknowledge();
            initialMax = window.maximum();
            initialPad = window.padding();

            if (current())
            {
                delivery.onAttemptWindow(window.traceId());
            }
        }

        private boolean current()
        {
            return delivery.attempt == this;
        }

        private void onHttpReset(
            ResetFW reset)
        {
            state = StreamState.closeInitial(state);

            if (current())
            {
                delivery.onRejected(reset.traceId(), 0);
            }
        }
    }
}
