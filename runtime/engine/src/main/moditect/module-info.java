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
module io.aklivity.zilla.runtime.engine
{
    exports io.aklivity.zilla.runtime.engine;

    exports io.aklivity.zilla.runtime.engine.binding;
    exports io.aklivity.zilla.runtime.engine.binding.function;
    exports io.aklivity.zilla.runtime.engine.catalog;
    exports io.aklivity.zilla.runtime.engine.classifier;
    exports io.aklivity.zilla.runtime.engine.embedding;
    exports io.aklivity.zilla.runtime.engine.model;
    exports io.aklivity.zilla.runtime.engine.model.function;
    exports io.aklivity.zilla.runtime.engine.event;
    exports io.aklivity.zilla.runtime.engine.exporter;
    exports io.aklivity.zilla.runtime.engine.guard;
    exports io.aklivity.zilla.runtime.engine.limit;
    exports io.aklivity.zilla.runtime.engine.store;
    exports io.aklivity.zilla.runtime.engine.namespace;
    exports io.aklivity.zilla.runtime.engine.metrics;
    exports io.aklivity.zilla.runtime.engine.metrics.reader;
    exports io.aklivity.zilla.runtime.engine.reader;
    exports io.aklivity.zilla.runtime.engine.resolver;
    exports io.aklivity.zilla.runtime.engine.router;
    exports io.aklivity.zilla.runtime.engine.security;
    exports io.aklivity.zilla.runtime.engine.util;
    exports io.aklivity.zilla.runtime.engine.util.function;
    exports io.aklivity.zilla.runtime.engine.vault;

    exports io.aklivity.zilla.runtime.engine.ext;

    exports io.aklivity.zilla.runtime.engine.budget;
    exports io.aklivity.zilla.runtime.engine.buffer;
    exports io.aklivity.zilla.runtime.engine.concurrent;
    exports io.aklivity.zilla.runtime.engine.poller;

    requires transitive jakarta.json;
    requires transitive jakarta.json.bind;
    requires transitive org.agrona;
    requires transitive io.aklivity.zilla.config.engine;
    requires jdk.management;
    requires java.management;
    requires java.net.http;
    requires transitive io.aklivity.zilla.runtime.common.agrona;
    requires transitive io.aklivity.zilla.runtime.common.lang;
    requires io.aklivity.zilla.runtime.common.feature;
    requires transitive io.aklivity.zilla.runtime.common.json;
    requires io.aklivity.zilla.runtime.common.yaml;

    provides io.aklivity.zilla.runtime.engine.event.EventFormatterFactorySpi
        with io.aklivity.zilla.runtime.engine.internal.event.EngineEventFormatterFactory;
    provides io.aklivity.zilla.runtime.engine.metrics.MetricGroupFactorySpi
        with io.aklivity.zilla.runtime.engine.internal.metrics.EngineMetricGroupFactorySpi,
            io.aklivity.zilla.runtime.engine.internal.metrics.LimitMetricGroupFactorySpi;
    provides io.aklivity.zilla.runtime.engine.router.RouterFactorySpi
        with io.aklivity.zilla.runtime.engine.internal.registry.EngineRouterFactorySpi;

    uses io.aklivity.zilla.runtime.engine.binding.BindingFactorySpi;
    uses io.aklivity.zilla.runtime.engine.catalog.CatalogFactorySpi;
    uses io.aklivity.zilla.runtime.engine.classifier.ClassifierFactorySpi;
    uses io.aklivity.zilla.runtime.engine.embedding.EmbeddingFactorySpi;
    uses io.aklivity.zilla.runtime.engine.model.ModelFactorySpi;
    uses io.aklivity.zilla.runtime.engine.event.EventFormatterFactorySpi;
    uses io.aklivity.zilla.runtime.engine.exporter.ExporterFactorySpi;
    uses io.aklivity.zilla.runtime.engine.guard.GuardFactorySpi;
    uses io.aklivity.zilla.runtime.engine.limit.LimitFactorySpi;
    uses io.aklivity.zilla.runtime.engine.metrics.MetricGroupFactorySpi;
    uses io.aklivity.zilla.runtime.engine.store.StoreFactorySpi;
    uses io.aklivity.zilla.runtime.engine.vault.VaultFactorySpi;
    uses io.aklivity.zilla.runtime.engine.ext.EngineExtSpi;
    uses io.aklivity.zilla.runtime.engine.ext.EngineWorkerExtSpi;
    uses io.aklivity.zilla.runtime.engine.resolver.ResolverFactorySpi;
    uses io.aklivity.zilla.runtime.engine.router.RouterFactorySpi;
}
