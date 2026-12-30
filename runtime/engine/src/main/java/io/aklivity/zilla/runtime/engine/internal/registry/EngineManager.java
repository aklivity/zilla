/*
 * Copyright 2021-2026 Aklivity Inc.
 *
 * Aklivity licenses this file to you under the Apache License,
 * version 2.0 (the "License"); you may not use this file except in compliance
 * with the License. You may obtain a copy of the License at:
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS, WITHOUT
 * WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the
 * License for the specific language governing permissions and limitations
 * under the License.
 */
package io.aklivity.zilla.runtime.engine.internal.registry;

import static java.util.stream.Collectors.toList;
import static org.agrona.LangUtil.rethrowUnchecked;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntFunction;
import java.util.function.LongFunction;
import java.util.function.ToIntFunction;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import jakarta.json.JsonArray;
import jakarta.json.JsonObject;
import jakarta.json.JsonPatch;
import jakarta.json.JsonReader;
import jakarta.json.JsonValue;
import jakarta.json.spi.JsonProvider;

import io.aklivity.zilla.config.engine.AttributeConfig;
import io.aklivity.zilla.config.engine.BindingConfig;
import io.aklivity.zilla.config.engine.CatalogConfig;
import io.aklivity.zilla.config.engine.CatalogedConfig;
import io.aklivity.zilla.config.engine.ClassifierConfig;
import io.aklivity.zilla.config.engine.Config;
import io.aklivity.zilla.config.engine.ConfigException;
import io.aklivity.zilla.config.engine.EmbeddingConfig;
import io.aklivity.zilla.config.engine.EngineConfig;
import io.aklivity.zilla.config.engine.EngineConfigReader;
import io.aklivity.zilla.config.engine.EngineConfigWriter;
import io.aklivity.zilla.config.engine.EngineInfo;
import io.aklivity.zilla.config.engine.ExporterConfig;
import io.aklivity.zilla.config.engine.GuardConfig;
import io.aklivity.zilla.config.engine.GuardedConfig;
import io.aklivity.zilla.config.engine.KindConfig;
import io.aklivity.zilla.config.engine.LimitConfig;
import io.aklivity.zilla.config.engine.LimitedConfig;
import io.aklivity.zilla.config.engine.MetricConfig;
import io.aklivity.zilla.config.engine.MetricRefConfig;
import io.aklivity.zilla.config.engine.NamedConfig;
import io.aklivity.zilla.config.engine.NamespaceConfig;
import io.aklivity.zilla.config.engine.NamespaceConfigReader;
import io.aklivity.zilla.config.engine.RouteConfig;
import io.aklivity.zilla.config.engine.StoreConfig;
import io.aklivity.zilla.config.engine.TelemetryRefConfig;
import io.aklivity.zilla.config.engine.VaultConfig;
import io.aklivity.zilla.runtime.common.lang.util.function.LongObjectBiFunction;
import io.aklivity.zilla.runtime.common.lang.util.function.LongObjectPredicate;
import io.aklivity.zilla.runtime.common.yaml.json.YamlJson;
import io.aklivity.zilla.runtime.engine.EngineConfiguration;
import io.aklivity.zilla.runtime.engine.binding.Binding;
import io.aklivity.zilla.runtime.engine.ext.EngineExtContext;
import io.aklivity.zilla.runtime.engine.ext.EngineExtSpi;
import io.aklivity.zilla.runtime.engine.guard.Guard;
import io.aklivity.zilla.runtime.engine.internal.Tuning;
import io.aklivity.zilla.runtime.engine.internal.event.EngineEventContext;
import io.aklivity.zilla.runtime.engine.internal.watcher.EngineConfigWatchTask;
import io.aklivity.zilla.runtime.engine.limit.Limit;
import io.aklivity.zilla.runtime.engine.namespace.NamespacedId;
import io.aklivity.zilla.runtime.engine.resolver.Resolver;

public class EngineManager
{
    private static final String CONFIG_TEXT_DEFAULT = "name: default\n";
    private static final Consumer<String> NOOP_LOGGER = text ->
    {
    };

    private static final Set<String> RESERVED_LIMIT_ATTRIBUTES =
        Set.of("namespace", "binding", "limit", "counter", "measure");

    private final Collection<URL> systemConfigs;
    private final EngineInfo info;
    private final Function<String, Binding> bindingByType;
    private final Function<String, Guard> guardByType;
    private final Function<String, Limit> limitByType;
    private final ToIntFunction<String> supplyId;
    private final IntFunction<String> supplyName;
    private final IntFunction<ToIntFunction<KindConfig>> maxWorkers;
    private final Tuning tuning;
    private final EngineBoss boss;
    private final Collection<EngineWorker> workers;
    private final Consumer<String> logger;
    private final EngineExtContext context;
    private final EngineConfiguration config;
    private final List<EngineExtSpi> extensions;
    private final Resolver expressions;
    private final Path configPath;
    private final Path localConfigPath;
    private final EngineConfigWatchTask watchTask;
    private final EngineEventContext events;

    private String currentText;
    private EngineConfig current;

    public EngineManager(
        Collection<URL> systemConfigs,
        EngineInfo info,
        Function<String, Binding> bindingByType,
        Function<String, Guard> guardByType,
        Function<String, Limit> limitByType,
        ToIntFunction<String> supplyId,
        IntFunction<String> supplyName,
        IntFunction<ToIntFunction<KindConfig>> maxWorkers,
        Tuning tuning,
        EngineBoss boss,
        Collection<EngineWorker> workers,
        Consumer<String> logger,
        EngineExtContext context,
        EngineConfiguration config,
        EngineEventContext events,
        List<EngineExtSpi> extensions)
    {
        this.systemConfigs = systemConfigs;
        this.info = info;
        this.bindingByType = bindingByType;
        this.guardByType = guardByType;
        this.limitByType = limitByType;
        this.supplyId = supplyId;
        this.supplyName = supplyName;
        this.maxWorkers = maxWorkers;
        this.tuning = tuning;
        this.boss = boss;
        this.workers = workers;
        this.logger = logger;
        this.context = context;
        this.config = config;
        this.extensions = extensions;
        this.expressions = Resolver.instantiate(config);
        this.configPath = Path.of(config.configURI());
        this.localConfigPath = Optional.ofNullable(config.localConfigURI()).map(Path::of).orElse(null);
        this.watchTask = new WatchTaskImpl(config, events, configPath);
        this.events = events;
    }

    public void start() throws Exception
    {
        extensions.forEach(e -> e.onStart(context));

        watchTask.submit();
        events.started();
    }

    public void close()
    {
        extensions.forEach(e -> e.onClose(context));

        watchTask.close();
        events.stopped();
    }

    public void process(
        NamespaceConfig namespace)
    {
        final List<GuardConfig> guards = current.namespaces.stream()
            .map(n -> n.guards)
            .flatMap(gs -> gs.stream())
            .collect(toList());

        final List<StoreConfig> stores = current.namespaces.stream()
            .map(n -> n.stores)
            .flatMap(ss -> ss.stream())
            .collect(toList());

        final List<LimitConfig> limits = current.namespaces.stream()
            .map(n -> n.limits)
            .flatMap(ls -> ls.stream())
            .collect(toList());

        process(guards, stores, limits, namespace);
    }

    private void onPathChanged(
        Path watchedPath)
    {
        EngineConfig newConfig = null;
        String newEtag = null;

        reconfigure:
        try
        {
            int nonLocalConfigAt = 0;

            String newConfigText = Files.exists(configPath) ? Files.readString(configPath) : null;
            newEtag = newConfigText != null ? etag(configPath) : null;
            if (localConfigPath != null &&
                Files.exists(localConfigPath))
            {
                String localYamlDoc = Files.readString(localConfigPath);

                nonLocalConfigAt = localYamlDoc.length();

                newConfigText = newConfigText == null ? localYamlDoc : localYamlDoc + "\n" + newConfigText;
            }

            if (newConfigText == null || newConfigText.isEmpty())
            {
                newConfigText = CONFIG_TEXT_DEFAULT;
            }

            String systemYamlDoc = buildSystemNamespaceIfNecessary();
            if (systemYamlDoc != null)
            {
                newConfigText = newConfigText + "\n" + "---\n" + systemYamlDoc;
            }

            if (Objects.equals(currentText, newConfigText))
            {
                break reconfigure;
            }

            logger.accept(newConfigText);

            newConfig = parse(newConfigText);

            if (newConfig != null)
            {
                for (NamespaceConfig newNamespace : newConfig.namespaces)
                {
                    if (newNamespace.configAt >= nonLocalConfigAt)
                    {
                        newNamespace.etag = newEtag;
                    }
                    else
                    {
                        newNamespace.vaults.forEach(v -> v.local = true);
                    }
                }

                final String oldConfigText = currentText;
                final EngineConfig oldConfig = current;

                unregister(oldConfig);

                try
                {
                    currentText = newConfigText;
                    current = newConfig;

                    register(newConfig);

                    if (oldConfig != null)
                    {
                        events.configApplied(newEtag);
                    }
                }
                catch (Exception ex)
                {
                    context.onError(ex);

                    currentText = oldConfigText;
                    current = oldConfig;

                    register(oldConfig);

                    rethrowUnchecked(ex);
                }
            }
        }
        catch (Exception ex)
        {
            logger.accept(ex.getMessage());
            Arrays.stream(ex.getSuppressed())
                .map(Throwable::getMessage)
                .forEach(logger);

            if (!Thread.currentThread().isInterrupted())
            {
                events.configRejected(newEtag, reason(ex));
            }

            if (current == null)
            {
                throw new ConfigException("Engine configuration failed", ex);
            }
        }
    }

    private static String etag(
        Path path)
    {
        String etag = null;

        try
        {
            if (Files.readAttributes(path, BasicFileAttributes.class).fileKey() instanceof String key)
            {
                etag = key;
            }
        }
        catch (IOException | UnsupportedOperationException ex)
        {
            etag = null;
        }

        return etag;
    }

    private static String reason(
        Exception ex)
    {
        Throwable cause = ex;
        while (cause.getMessage() == null && cause.getCause() != null)
        {
            cause = cause.getCause();
        }

        return Objects.toString(cause.getMessage(), cause.getClass().getSimpleName());
    }

    private String buildSystemNamespaceIfNecessary()
    {
        String systemYaml = null;
        try
        {
            JsonProvider schemaProvider = YamlJson.provider();

            JsonObject systemBase = schemaProvider.createObjectBuilder()
                .add("name", "sys")
                .add("bindings", schemaProvider.createObjectBuilder())
                .add("catalogs", schemaProvider.createObjectBuilder())
                .build();

            JsonObject systemPatched = systemBase;

            for (URL patch : systemConfigs)
            {
                try (InputStream systemPatchInput = patch.openStream();
                     JsonReader systemPatchReader = schemaProvider.createReader(systemPatchInput))
                {
                    JsonArray systemPatchArray = systemPatchReader.readArray();
                    JsonPatch systemPatch = schemaProvider.createPatch(systemPatchArray);

                    systemPatched = systemPatch.apply(systemPatched);
                }
            }

            if (!systemPatched.equals(systemBase))
            {
                NamespaceConfigReader namespaces = new NamespaceConfigReader(info);
                NamespaceConfig namespace = namespaces.read(systemPatched.toString());

                EngineConfigWriter writer = new EngineConfigWriter(info);
                systemYaml = writer.write(namespace);
            }
        }
        catch (Exception ex)
        {
            rethrowUnchecked(ex);
        }

        return systemYaml;
    }

    private EngineConfig parse(
        String configText)
    {
        EngineConfig engine = null;

        try
        {
            EngineConfigReader reader = new EngineConfigReader(
                expressions::resolve,
                info,
                config.verboseSchemaPlain() ? logger : NOOP_LOGGER,
                config.verboseSchema() ? logger : NOOP_LOGGER);

            engine = reader.read(configText);

            final List<GuardConfig> guards = engine.namespaces.stream()
                .map(n -> n.guards)
                .flatMap(gs -> gs.stream())
                .collect(toList());

            final List<StoreConfig> stores = engine.namespaces.stream()
                .map(n -> n.stores)
                .flatMap(ss -> ss.stream())
                .collect(toList());

            final List<LimitConfig> limits = engine.namespaces.stream()
                .map(n -> n.limits)
                .flatMap(ls -> ls.stream())
                .collect(toList());

            for (NamespaceConfig namespace : engine.namespaces)
            {
                process(guards, stores, limits, namespace);
            }
        }
        catch (Throwable ex)
        {
            rethrowUnchecked(ex);
        }

        return engine;
    }

    private void process(
        List<GuardConfig> guards,
        List<StoreConfig> stores,
        List<LimitConfig> limits,
        NamespaceConfig namespace)
    {
        namespace.id = supplyId.applyAsInt(namespace.name);

        NameResolver resolver = new NameResolver(namespace.id);

        for (GuardConfig guard : namespace.guards)
        {
            guard.id = resolver.resolve(guard.name);
            guard.resolveId = resolver::resolve;
            if (guard.store != null)
            {
                guard.storeId = resolver.resolve(guard.store);
                guard.qstore = resolver.format(guard.storeId);
            }

            if (guard.options != null)
            {
                for (Config.Reference ref : guard.options.refs())
                {
                    ref.visit(resolver);
                }
            }
        }

        for (StoreConfig store : namespace.stores)
        {
            store.id = resolver.resolve(store.name);
        }

        resolveLimits(namespace, resolver);

        for (EmbeddingConfig embedding : namespace.embeddings)
        {
            embedding.id = resolver.resolve(embedding.name);
        }

        for (ClassifierConfig classifier : namespace.classifiers)
        {
            classifier.id = resolver.resolve(classifier.name);
            if (classifier.embedding != null)
            {
                classifier.embeddingId = resolver.resolve(classifier.embedding);
                classifier.qembedding = resolver.format(classifier.embeddingId);
            }
            if (classifier.store != null)
            {
                classifier.storeId = resolver.resolve(classifier.store);
                classifier.qstore = resolver.format(classifier.storeId);
            }
        }

        for (VaultConfig vault : namespace.vaults)
        {
            vault.id = resolver.resolve(vault.name);

            if (vault.options != null)
            {
                for (Config.Reference ref : vault.options.refs())
                {
                    ref.visit(resolver);
                }
            }
        }

        for (CatalogConfig catalog : namespace.catalogs)
        {
            catalog.id = resolver.resolve(catalog.name);
            if (catalog.vault != null)
            {
                catalog.vaultId = resolver.resolve(catalog.vault);
            }
        }

        for (MetricConfig metric : namespace.telemetry.metrics)
        {
            metric.id = resolver.resolve(metric.name);
        }

        for (ExporterConfig exporter : namespace.telemetry.exporters)
        {
            exporter.id = resolver.resolve(exporter.name);
            if (exporter.vault != null)
            {
                exporter.vaultId = resolver.resolve(exporter.vault);
            }
        }

        for (BindingConfig binding : namespace.bindings)
        {
            binding.id = resolver.resolve(binding.name);
            binding.entryId = resolver.resolve(binding.entry);
            binding.resolveId = resolver::resolve;

            binding.typeId = supplyId.applyAsInt(binding.type);
            binding.kindId = supplyId.applyAsInt(binding.kind.name().toLowerCase());

            Binding typed = bindingByType.apply(binding.type);
            String originType = typed.originType(binding.kind);
            String routedType = typed.routedType(binding.kind);
            binding.originTypeId = originType != null ? supplyId.applyAsInt(originType) : 0L;
            binding.routedTypeId = routedType != null ? supplyId.applyAsInt(routedType) : 0L;

            if (binding.vault != null)
            {
                binding.vaultId = resolver.resolve(binding.vault);
                binding.qvault = resolver.format(binding.vaultId);
            }

            if (binding.catalogs != null)
            {
                for (CatalogedConfig cataloged : binding.catalogs)
                {
                    cataloged.id = resolver.resolve(cataloged.name);
                }
            }

            if (binding.options != null)
            {
                for (Config.Reference ref : binding.options.refs())
                {
                    ref.visit(resolver);
                }
            }

            for (RouteConfig route : binding.routes)
            {
                route.visit(resolver);
                route.authorized = (session, resolve) -> true;
                route.resolveId = binding.resolveId;

                if (route.guarded != null)
                {
                    for (GuardedConfig guarded : route.guarded)
                    {
                        guarded.visit(resolver);

                        LongObjectPredicate<UnaryOperator<String>> authorizer = guards.stream()
                            .filter(g -> g.id == guarded.id)
                            .findFirst()
                            .map(g -> guardByType.apply(g.type))
                            .map(g -> g.verifier(EngineWorker::indexOfId, guarded))
                            .orElse((session, resolve) -> false);

                        LongFunction<String> identifier = guards.stream()
                            .filter(g -> g.id == guarded.id)
                            .findFirst()
                            .map(g -> guardByType.apply(g.type))
                            .map(g -> g.identifier(EngineWorker::indexOfId, guarded))
                            .orElse(session -> null);

                        guarded.identity = identifier;

                        LongObjectBiFunction<String, JsonValue> attributor = guards.stream()
                            .filter(g -> g.id == guarded.id)
                            .findFirst()
                            .map(g -> guardByType.apply(g.type))
                            .map(g -> g.attributor(EngineWorker::indexOfId, guarded))
                            .orElse((session, name) -> null);

                        guarded.attributes = attributor;

                        route.authorized = route.authorized.and(authorizer);
                    }
                }

                resolveLimited(route, resolver);
            }

            validateLimited(limits, binding);

            typed.validate(binding);

            Set<Long> metricIds = new HashSet<>();
            TelemetryRefConfig telemetryRef = binding.telemetryRef;
            if (telemetryRef != null)
            {
                if (telemetryRef.metricRefs != null)
                {
                    for (MetricRefConfig metricRef : telemetryRef.metricRefs)
                    {
                        Pattern pattern = Pattern.compile(metricRef.name);
                        for (MetricConfig metric : namespace.telemetry.metrics)
                        {
                            if (pattern.matcher(metric.name).matches())
                            {
                                metricIds.add(resolver.resolve(metric.name));
                            }
                        }
                    }
                }
            }
            binding.metricIds = metricIds.stream().mapToLong(Long::longValue).toArray();

            final int maxbits = maxWorkers.apply(binding.type.intern().hashCode()).applyAsInt(binding.kind);
            final long affinity = limitAffinity(tuning.affinity(binding.id), maxbits);

            tuning.affinity(binding.id, affinity);
        }
    }

    static long limitAffinity(
        long affinity,
        int maxbits)
    {
        long limited = affinity;

        for (int bitindex = 0; Long.bitCount(limited) > maxbits; bitindex++)
        {
            limited &= ~(1L << bitindex);
        }

        return limited;
    }

    private void register(
        EngineConfig config)
    {
        if (config != null)
        {
            for (NamespaceConfig namespace : config.namespaces)
            {
                register(namespace);
                watch(namespace);
            }
        }

        extensions.forEach(e -> e.onRegistered(context));
    }

    private void unregister(
        EngineConfig config)
    {
        if (config != null)
        {
            for (NamespaceConfig namespace : config.namespaces)
            {
                unwatch(namespace);
                unregister(namespace);
            }
        }

        extensions.forEach(e -> e.onUnregistered(context));
    }

    private void watch(
        NamespaceConfig namespace)
    {
        namespace.resources.stream()
            .forEach(watchTask::watch);
    }

    private void unwatch(
        NamespaceConfig namespace)
    {
        namespace.resources.stream()
            .forEach(watchTask::unwatch);
    }

    private void register(
        NamespaceConfig namespace)
    {
        boss.attach(namespace).join();

        workers.stream()
            .map(w -> w.attach(namespace))
            .reduce(CompletableFuture::allOf)
            .ifPresent(CompletableFuture::join);
    }

    private void unregister(
        NamespaceConfig namespace)
    {
        if (namespace != null)
        {
            boss.detach(namespace).join();

            workers.stream()
                .map(w -> w.detach(namespace))
                .reduce(CompletableFuture::allOf)
                .ifPresent(CompletableFuture::join);
        }
    }

    private void resolveLimited(
        RouteConfig route,
        NameResolver resolver)
    {
        route.guardId = route.guarded.size() == 1 ? route.guarded.get(0).id : 0L;

        for (LimitedConfig limited : route.limited)
        {
            limited.visit(resolver);
        }
    }

    private void resolveLimitTelemetry(
        NamespaceConfig namespace,
        NameResolver resolver,
        LimitConfig limit)
    {
        final Set<Long> metricIds = new HashSet<>();
        final TelemetryRefConfig telemetryRef = limit.telemetryRef;

        if (telemetryRef != null && telemetryRef.attributes != null)
        {
            for (AttributeConfig attribute : telemetryRef.attributes)
            {
                if (RESERVED_LIMIT_ATTRIBUTES.contains(attribute.name))
                {
                    throw new ConfigException("Limit %s attribute %s is reserved".formatted(limit.qname, attribute.name));
                }
            }
        }

        if (telemetryRef != null && telemetryRef.metricRefs != null)
        {
            for (MetricRefConfig metricRef : telemetryRef.metricRefs)
            {
                final Pattern pattern = Pattern.compile(metricRef.name);
                for (MetricConfig metric : namespace.telemetry.metrics)
                {
                    if (pattern.matcher(metric.name).matches())
                    {
                        metricIds.add(resolver.resolve(metric.name));
                    }
                }
            }
        }

        limit.metricIds = metricIds.stream().mapToLong(Long::longValue).toArray();
    }

    private void resolveLimits(
        NamespaceConfig namespace,
        NameResolver resolver)
    {
        for (LimitConfig limit : namespace.limits)
        {
            limit.id = resolver.resolve(limit.name);
            limit.resolveId = resolver::resolve;
            if (limit.store != null)
            {
                limit.storeId = resolver.resolve(limit.store);
            }

            resolveLimitTelemetry(namespace, resolver, limit);
        }
    }

    private void validateLimited(
        List<LimitConfig> limits,
        BindingConfig binding)
    {
        for (RouteConfig route : binding.routes)
        {
            if (!route.limited.isEmpty())
            {
                for (LimitedConfig limited : route.limited)
                {
                    LimitConfig limit = limits.stream()
                        .filter(l -> l.id == limited.id)
                        .findFirst()
                        .orElseThrow(() -> new ConfigException(
                            "Binding %s refers to unknown limit %s".formatted(binding.qname, limited.name)));

                    if (limitByType.apply(limit.type).requiresGuard(limit) && route.guarded.size() != 1)
                    {
                        throw new ConfigException("Binding %s route limited by %s must have exactly one guard"
                            .formatted(binding.qname, limited.name));
                    }
                }
            }
        }
    }

    private final class NameResolver implements Config.Resolver
    {
        private final int namespaceId;
        private final ThreadLocal<Matcher> matchName;

        private NameResolver(
            int namespaceId)
        {
            this.namespaceId = namespaceId;
            this.matchName = ThreadLocal.withInitial(() -> NamespaceConfig.PATTERN_NAME.matcher(""));
        }

        private long resolve(
            String name)
        {
            long id = 0L;
            Matcher matchName = this.matchName.get();
            if (name != null && matchName.reset(name).matches())
            {
                String ns = matchName.group("namespace");
                String n = matchName.group("name");

                int nsid = ns != null ? supplyId.applyAsInt(ns) : namespaceId;
                int nid = supplyId.applyAsInt(n);

                id = NamespacedId.id(nsid, nid);
            }
            return id;
        }

        private String format(
            long namespacedId)
        {
            return String.format("%s:%s",
                    supplyName.apply(NamespacedId.namespaceId(namespacedId)),
                    supplyName.apply(NamespacedId.localId(namespacedId)));
        }

        @Override
        public void resolve(
            NamedConfig config)
        {
            config.id = resolve(config.name);
            config.qname = format(config.id);
        }

        @Override
        public void resolve(
            NamedConfig.Extensible config)
        {
            config.id = resolve(config.name);
            config.qname = format(config.id);
        }

        @Override
        public void resolve(
            RouteConfig config)
        {
            config.id = resolve(config.exit);
            config.qname = format(config.id);
        }
    }

    private final class WatchTaskImpl extends EngineConfigWatchTask
    {
        WatchTaskImpl(
            EngineConfiguration config,
            EngineEventContext events,
            Path configPath)
        {
            super(config, events, configPath);
        }

        @Override
        protected void onPathChanged(
            Path watchedPath)
        {
            EngineManager.this.onPathChanged(watchedPath);
        }
    }
}
