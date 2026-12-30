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
package io.aklivity.zilla.runtime.engine;

import static java.util.Objects.requireNonNull;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.Consumer;

import org.agrona.ErrorHandler;

import io.aklivity.zilla.runtime.engine.binding.Binding;
import io.aklivity.zilla.runtime.engine.binding.BindingFactory;
import io.aklivity.zilla.runtime.engine.catalog.Catalog;
import io.aklivity.zilla.runtime.engine.catalog.CatalogFactory;
import io.aklivity.zilla.runtime.engine.classifier.Classifier;
import io.aklivity.zilla.runtime.engine.classifier.ClassifierFactory;
import io.aklivity.zilla.runtime.engine.embedding.Embedding;
import io.aklivity.zilla.runtime.engine.embedding.EmbeddingFactory;
import io.aklivity.zilla.runtime.engine.event.EventFormatterFactory;
import io.aklivity.zilla.runtime.engine.exporter.Exporter;
import io.aklivity.zilla.runtime.engine.exporter.ExporterFactory;
import io.aklivity.zilla.runtime.engine.guard.Guard;
import io.aklivity.zilla.runtime.engine.guard.GuardFactory;
import io.aklivity.zilla.runtime.engine.limit.Limit;
import io.aklivity.zilla.runtime.engine.limit.LimitFactory;
import io.aklivity.zilla.runtime.engine.metrics.MetricGroup;
import io.aklivity.zilla.runtime.engine.metrics.MetricGroupFactory;
import io.aklivity.zilla.runtime.engine.model.Model;
import io.aklivity.zilla.runtime.engine.model.ModelFactory;
import io.aklivity.zilla.runtime.engine.store.Store;
import io.aklivity.zilla.runtime.engine.store.StoreFactory;
import io.aklivity.zilla.runtime.engine.vault.Vault;
import io.aklivity.zilla.runtime.engine.vault.VaultFactory;

public class EngineBuilder
{
    private Configuration config;
    private ErrorHandler errorHandler;
    private Collection<EngineAffinity> affinities;
    private boolean readonly;

    EngineBuilder()
    {
        this.affinities = new LinkedHashSet<>();
    }

    public EngineBuilder config(
        Configuration config)
    {
        this.config = requireNonNull(config);
        return this;
    }

    public EngineBuilder affinity(
        String namespace,
        String binding,
        long mask)
    {
        affinities.add(new EngineAffinity(namespace, binding, mask));
        return this;
    }

    public EngineBuilder errorHandler(
        ErrorHandler errorHandler)
    {
        this.errorHandler = requireNonNull(errorHandler);
        return this;
    }

    public EngineBuilder readonly()
    {
        this.readonly = true;
        return this;
    }

    public Engine build()
    {
        final EngineConfiguration config = new EngineConfiguration(this.config != null ? this.config : new Configuration());

        final Set<Binding> bindings = new LinkedHashSet<>();
        final BindingFactory bindingFactory = BindingFactory.instantiate();
        for (String name : bindingFactory.names())
        {
            Binding binding = bindingFactory.create(name, config);
            bindings.add(binding);
        }

        final Set<Exporter> exporters = new LinkedHashSet<>();
        final ExporterFactory exporterFactory = ExporterFactory.instantiate();
        for (String name : exporterFactory.names())
        {
            Exporter exporter = exporterFactory.create(name, config);
            exporters.add(exporter);
        }

        final Set<Guard> guards = new LinkedHashSet<>();
        final GuardFactory guardFactory = GuardFactory.instantiate();
        for (String name : guardFactory.names())
        {
            Guard guard = guardFactory.create(name, config);
            guards.add(guard);
        }

        final Set<MetricGroup> metricGroups = new LinkedHashSet<>();
        final MetricGroupFactory metricGroupFactory = MetricGroupFactory.instantiate();
        for (String name : metricGroupFactory.names())
        {
            MetricGroup metricGroup = metricGroupFactory.create(name, config);
            metricGroups.add(metricGroup);
        }

        final Set<Vault> vaults = new LinkedHashSet<>();
        final VaultFactory vaultFactory = VaultFactory.instantiate();
        for (String name : vaultFactory.names())
        {
            Vault vault = vaultFactory.create(name, config);
            vaults.add(vault);
        }

        final Set<Catalog> catalogs = new LinkedHashSet<>();
        final CatalogFactory catalogFactory = CatalogFactory.instantiate();
        for (String name : catalogFactory.names())
        {
            Catalog catalog = catalogFactory.create(name, config);
            catalogs.add(catalog);
        }

        final Set<Embedding> embeddings = new LinkedHashSet<>();
        final EmbeddingFactory embeddingFactory = EmbeddingFactory.instantiate();
        for (String name : embeddingFactory.names())
        {
            Embedding embedding = embeddingFactory.create(name, config);
            embeddings.add(embedding);
        }

        final Set<Classifier> classifiers = new LinkedHashSet<>();
        final ClassifierFactory classifierFactory = ClassifierFactory.instantiate();
        for (String name : classifierFactory.names())
        {
            Classifier classifier = classifierFactory.create(name, config);
            classifiers.add(classifier);
        }

        final Set<Model> models = new LinkedHashSet<>();
        final ModelFactory modelFactory = ModelFactory.instantiate();
        for (String name : modelFactory.names())
        {
            Model model = modelFactory.create(name, config);
            models.add(model);
        }

        final Set<Limit> limits = new LinkedHashSet<>();
        final LimitFactory limitFactory = LimitFactory.instantiate();
        for (String name : limitFactory.names())
        {
            Limit limit = limitFactory.create(name, config);
            limits.add(limit);
        }

        final Set<Store> stores = new LinkedHashSet<>();
        final StoreFactory storeFactory = StoreFactory.instantiate();
        for (String name : storeFactory.names())
        {
            Store store = storeFactory.create(name, config);
            stores.add(store);
        }

        EventFormatterFactory eventFormatterFactory = EventFormatterFactory.instantiate();

        final ErrorHandler errorHandler = requireNonNull(this.errorHandler, "errorHandler");
        final Consumer<Throwable> reporter = config.errorReporter();

        final ErrorHandler onError = ex ->
        {
            reporter.accept(ex);
            errorHandler.onError(ex);
        };

        return new Engine(config, bindings, exporters, guards, metricGroups, vaults,
                catalogs, embeddings, classifiers, models, stores, limits,
                eventFormatterFactory, onError, affinities, readonly);
    }
}
