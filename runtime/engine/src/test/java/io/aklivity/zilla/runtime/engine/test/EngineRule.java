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
package io.aklivity.zilla.runtime.engine.test;

import static io.aklivity.zilla.runtime.engine.EngineConfiguration.ENGINE_CONFIG_URL;
import static io.aklivity.zilla.runtime.engine.EngineConfiguration.ENGINE_COUNTERS_BUFFER_CAPACITY;
import static io.aklivity.zilla.runtime.engine.EngineConfiguration.ENGINE_DIRECTORY;
import static io.aklivity.zilla.runtime.engine.EngineConfiguration.ENGINE_DRAIN_ON_CLOSE;
import static io.aklivity.zilla.runtime.engine.EngineConfiguration.ENGINE_ROUTED_DELAY_MILLIS;
import static io.aklivity.zilla.runtime.engine.EngineConfiguration.ENGINE_SYNTHETIC_ABORT;
import static io.aklivity.zilla.runtime.engine.EngineConfiguration.ENGINE_VERBOSE_EXCEPTIONS;
import static io.aklivity.zilla.runtime.engine.EngineConfiguration.ENGINE_WORKERS;
import static io.aklivity.zilla.runtime.engine.EngineConfiguration.ENGINE_WORKER_CAPACITY;
import static io.aklivity.zilla.runtime.engine.namespace.NamespacedId.NO_NAMESPACED_ID;
import static java.nio.file.FileVisitOption.FOLLOW_LINKS;
import static java.nio.file.Files.exists;
import static java.util.Collections.synchronizedList;
import static java.util.Objects.requireNonNull;
import static org.junit.runners.model.MultipleFailureException.assertEmpty;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Field;
import java.net.URI;
import java.net.URL;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.function.LongConsumer;
import java.util.function.LongSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.regex.Pattern;

import org.agrona.ErrorHandler;
import org.agrona.LangUtil;
import org.agrona.collections.Long2ObjectHashMap;
import org.agrona.collections.LongHashSet;
import org.junit.rules.TestRule;
import org.junit.runner.Description;
import org.junit.runners.model.Statement;

import io.aklivity.zilla.runtime.engine.Configuration.PropertyDef;
import io.aklivity.zilla.runtime.engine.Engine;
import io.aklivity.zilla.runtime.engine.EngineBuilder;
import io.aklivity.zilla.runtime.engine.EngineConfiguration;
import io.aklivity.zilla.runtime.engine.binding.Binding;
import io.aklivity.zilla.runtime.engine.ext.EngineExtContext;
import io.aklivity.zilla.runtime.engine.internal.metrics.EngineWorkersUsageMetric;
import io.aklivity.zilla.runtime.engine.internal.registry.EngineWorker;
import io.aklivity.zilla.runtime.engine.test.annotation.Configuration;
import io.aklivity.zilla.runtime.engine.test.annotation.Configure;

/**
 * Runs an engine for the duration of a test.
 * <p>
 * The engine configuration is built from the properties configured on the rule. System properties whose
 * names start with {@value #ENGINE_BUFFER_PROPERTY_PREFIX} are copied into those properties when the rule
 * is created, so they act as defaults for the engine buffer settings of every test that uses the rule.
 * A property configured explicitly by the test, through {@code configure} or the {@code Configure}
 * annotation, takes precedence over the system property of the same name. Other system properties are
 * not copied.
 * <p>
 * A system property reaches the test only if the process running the test defines it, which for a forked
 * test JVM means the property is passed to the fork, for example as a user property on the build command line.
 */
public final class EngineRule implements TestRule
{
    // needed by test annotations
    public static final String ENGINE_BUFFER_POOL_CAPACITY_NAME = "zilla.engine.buffer.pool.capacity";
    public static final String ENGINE_BUFFER_SLOT_CAPACITY_NAME = "zilla.engine.buffer.slot.capacity";
    public static final String ENGINE_BUFFER_POOL_OVERFLOW_CAPACITY_NAME = "zilla.engine.buffer.pool.overflow.capacity";
    public static final String ENGINE_BUFFER_POOL_SLOT_RATIO_NAME = "zilla.engine.buffer.pool.slot.ratio";
    public static final String ENGINE_BUFFER_SPAN_CAPACITY_NAME = "zilla.engine.buffer.span.capacity";
    public static final String ENGINE_BUFFER_SPAN_OVERFLOW_CAPACITY_NAME = "zilla.engine.buffer.span.overflow.capacity";
    public static final String ENGINE_CACERTS_STORE_TYPE_NAME = "zilla.engine.cacerts.store.type";
    public static final String ENGINE_CACERTS_STORE_NAME = "zilla.engine.cacerts.store";
    public static final String ENGINE_CACERTS_STORE_PASS_NAME = "zilla.engine.cacerts.store.pass";
    public static final String ENGINE_CONFIG_URL_NAME = "zilla.engine.config.url";
    public static final String ENGINE_LOCAL_CONFIG_URI_NAME = "zilla.engine.local.config.uri";
    public static final String ENGINE_WORKER_CAPACITY_NAME = "zilla.engine.worker.capacity";
    public static final String ENGINE_CLOCK_NAME = "zilla.engine.clock";
    public static final String ENGINE_TIMER_WHEEL_TICK_MILLIS_NAME = "zilla.engine.timer.wheel.tick.millis";
    public static final String ENGINE_TIMER_WHEEL_TICKS_NAME = "zilla.engine.timer.wheel.ticks";
    public static final String ENGINE_ROUTER_NAME = "zilla.engine.router";
    public static final String ENGINE_SERVICE_HOSTNAME_NAME = "zilla.engine.service.hostname";
    public static final String ENGINE_NODE_INSTANCE_ID_NAME = "zilla.engine.node.instance.id";

    private static final String ENGINE_BUFFER_PROPERTY_PREFIX = "zilla.engine.buffer.";
    private static final long EXTERNAL_AFFINITY_MASK = 1L << (Long.SIZE - 1);
    private static final Pattern DATA_FILENAME_PATTERN = Pattern.compile("data\\d+");

    private final Properties properties;
    private final EngineBuilder builder;

    private Engine engine;
    private Clock clock;

    private EngineConfiguration configuration;
    private String configRoot;
    private Predicate<String> exceptions;
    private boolean interruptible;
    private boolean clean;
    private Supplier<Runnable> aroundStart;

    public EngineRule()
    {
        this.builder = Engine.builder();
        this.properties = new Properties();
        this.exceptions = m -> false;
        this.interruptible = true;

        System.getProperties().stringPropertyNames().stream()
            .filter(name -> name.startsWith(ENGINE_BUFFER_PROPERTY_PREFIX))
            .forEach(name -> properties.setProperty(name, System.getProperty(name)));

        configure(ENGINE_DRAIN_ON_CLOSE, true);
        configure(ENGINE_SYNTHETIC_ABORT, true);
        configure(ENGINE_ROUTED_DELAY_MILLIS, 500L);
        configure(ENGINE_WORKERS, 1);
        configure(ENGINE_WORKER_CAPACITY, 64);
        configure(ENGINE_VERBOSE_EXCEPTIONS, true);
    }

    public EngineRule directory(
        String directory)
    {
        return configure(ENGINE_DIRECTORY, directory);
    }

    public EngineRule countersBufferCapacity(
        int countersBufferCapacity)
    {
        return configure(ENGINE_COUNTERS_BUFFER_CAPACITY, countersBufferCapacity);
    }

    public <T> EngineRule configure(
        PropertyDef<T> property,
        T value)
    {
        requireNonNull(value);
        properties.setProperty(property.name(), value.toString());
        return this;
    }

    public EngineRule configure(
        String name,
        String value)
    {
        requireNonNull(value);
        properties.setProperty(name, value);
        return this;
    }

    public EngineRule clock(
        Clock clock)
    {
        this.clock = requireNonNull(clock);
        return configure(ENGINE_CLOCK_NAME, TestClock.class.getName() + "::supply");
    }

    public EngineRule configurationRoot(
        String configurationRoot)
    {
        this.configRoot = configurationRoot;
        return this;
    }

    public EngineRule external(
        String binding)
    {
        return external("test", binding);
    }

    public EngineRule external(
        String namespace,
        String binding)
    {
        builder.affinity(namespace, binding, EXTERNAL_AFFINITY_MASK);
        return this;
    }

    public EngineRule exceptions(
        Predicate<String> exceptions)
    {
        this.exceptions = exceptions;
        return this;
    }

    public EngineRule interruptible(
        boolean interruptible)
    {
        this.interruptible = interruptible;
        return this;
    }

    public EngineRule clean()
    {
        this.clean = true;
        return this;
    }

    public EngineRule aroundStart(
        Supplier<Runnable> aroundStart)
    {
        this.aroundStart = requireNonNull(aroundStart);
        return this;
    }

    public void close()
    {
        try
        {
            engine.close();
        }
        catch (Exception ex)
        {
            LangUtil.rethrowUnchecked(ex);
        }
    }

    public <T extends Binding> T binding(
        Class<T> kind)
    {
        ensureDriveStarted();

        return requireNonNull(engine.binding(kind));
    }

    public int streamSetSize()
    {
        int size = 0;

        try
        {
            final Field workersField = Engine.class.getDeclaredField("workers");
            workersField.setAccessible(true);
            final List<?> workers = (List<?>) workersField.get(engine);

            final Field streamSetsField = EngineWorker.class.getDeclaredField("streamSets");
            streamSetsField.setAccessible(true);

            for (Object worker : workers)
            {
                final Long2ObjectHashMap<?> streamSets = (Long2ObjectHashMap<?>) streamSetsField.get(worker);
                for (Object streamSet : streamSets.values())
                {
                    size += ((LongHashSet) streamSet).size();
                }
            }
        }
        catch (ReflectiveOperationException ex)
        {
            throw new IllegalStateException(ex);
        }

        return size;
    }

    private int tableSize(
        String name)
    {
        int size = 0;

        try
        {
            final Field workersField = Engine.class.getDeclaredField("workers");
            workersField.setAccessible(true);
            final List<?> workers = (List<?>) workersField.get(engine);

            final Field tableField = EngineWorker.class.getDeclaredField(name);
            tableField.setAccessible(true);

            for (Object worker : workers)
            {
                final Object table = tableField.get(worker);
                if (table instanceof Map<?, ?> map)
                {
                    size += map.size();
                }
                else
                {
                    for (Object map : (Object[]) table)
                    {
                        size += ((Map<?, ?>) map).size();
                    }
                }
            }
        }
        catch (ReflectiveOperationException ex)
        {
            throw new IllegalStateException(ex);
        }

        return size;
    }

    public int throttleSize()
    {
        return tableSize("throttles");
    }

    public int streamSize()
    {
        return tableSize("streams");
    }

    public int correlationSize()
    {
        return tableSize("correlations");
    }

    public EngineExtContext context()
    {
        return engine.context();
    }

    public long[][] counterIds()
    {
        return engine.counterIds();
    }

    public LongSupplier counter(
        long bindingId,
        int metricId,
        int attributesId)
    {
        return engine.counter(bindingId, metricId, attributesId);
    }

    public LongConsumer counterWriter(
        long bindingId,
        int metricId,
        int attributesId,
        int core)
    {
        return engine.counterWriter(bindingId, metricId, attributesId, core);
    }

    public long[][] gaugeIds()
    {
        return engine.gaugeIds();
    }

    public LongSupplier gauge(
        long bindingId,
        int metricId,
        int attributesId)
    {
        return engine.gauge(bindingId, metricId, attributesId);
    }

    public LongConsumer gaugeWriter(
        long bindingId,
        int metricId,
        int attributesId,
        int core)
    {
        return engine.gaugeWriter(bindingId, metricId, attributesId, core);
    }

    public long[][] histogramIds()
    {
        return engine.histogramIds();
    }

    public LongSupplier[] histogram(
        long bindingId,
        int metricId,
        int attributesId)
    {
        return engine.histogram(bindingId, metricId, attributesId);
    }

    public LongConsumer histogramWriter(
        long bindingId,
        int metricId,
        int attributesId,
        int core)
    {
        return engine.histogramWriter(bindingId, metricId, attributesId, core);
    }

    public LongConsumer counterWriter(
        String namespace,
        String binding,
        String metric,
        int core)
    {
        return engine.context().counterWriter(namespace, binding, metric, core);
    }

    public LongConsumer gaugeWriter(
        String namespace,
        String binding,
        String metric,
        int core)
    {
        return engine.context().gaugeWriter(namespace, binding, metric, core);
    }

    public LongSupplier usage()
    {
        return gauge(NO_NAMESPACED_ID, supplyLabelId(EngineWorkersUsageMetric.NAME), 0);
    }

    public int supplyLabelId(
        String label)
    {
        return engine.supplyLabelId(label);
    }

    EngineConfiguration configuration()
    {
        if (configuration == null)
        {
            configuration = new EngineConfiguration(properties);
        }
        return configuration;
    }

    private void ensureDriveStarted()
    {
        if (engine == null)
        {
            throw new IllegalStateException("Drive not started");
        }
    }

    @Override
    public Statement apply(
        Statement base,
        Description description)
    {
        Class<?> testClass = description.getTestClass();
        final String testMethod = description.getMethodName().replaceAll("\\[.*\\]", "");
        try
        {
            Configure[] configures = testClass
                        .getDeclaredMethod(testMethod)
                        .getAnnotationsByType(Configure.class);
            Arrays.stream(configures).forEach(
                p -> properties.setProperty(p.name(), p.value()));

            Configuration config = description.getAnnotation(Configuration.class);
            if (config != null)
            {
                URI configURI = URI.create(config.value());
                if (configURI.getScheme() != null)
                {
                    configure(ENGINE_CONFIG_URL, configURI.toURL());
                }
                else if (configRoot != null)
                {
                    String resourceName = String.format("%s/%s", configRoot, config.value());
                    URL configURL = testClass.getClassLoader().getResource(resourceName);
                    configure(ENGINE_CONFIG_URL, configURL);
                }
                else
                {
                    String resourceName = String.format("%s-%s", testClass.getSimpleName(), config.value());
                    URL configURL = testClass.getResource(resourceName);
                    configure(ENGINE_CONFIG_URL, configURL);
                }
            }

            cleanup();
        }
        catch (Exception ex)
        {
            LangUtil.rethrowUnchecked(ex);
        }

        boolean allowErrors = exceptions.test(testMethod);

        return new Statement()
        {
            @Override
            public void evaluate() throws Throwable
            {
                final EngineConfiguration config = configuration();
                final Thread baseThread = Thread.currentThread();
                final List<Throwable> errors = synchronizedList(new ArrayList<>());
                final ErrorHandler errorHandler = ex ->
                {
                    errors.add(ex);

                    if (interruptible)
                    {
                        baseThread.interrupt();
                    }
                };

                final FileSystem fs = openConfigFileSystem(config.configURI());

                if (clock != null)
                {
                    TestClock.install(clock);
                }

                engine = builder.config(config)
                                .errorHandler(errorHandler)
                                .build();

                // when no aroundStart supplier is set, preserve existing behavior exactly: start (and implicitly
                // init) the engine synchronously on the test thread before the test body runs.
                // when a supplier is set, init the engine eagerly, then on a separate thread invoke the supplier
                // (which blocks until the external runtime is ready and returns a release action), start the
                // engine so its bindings attach, and finally invoke the release so the external runtime proceeds
                // only once the engine can receive it.  the release always runs, even if start() fails, so the
                // external runtime is never left blocked.
                final Thread starter;
                if (aroundStart == null)
                {
                    starter = null;
                }
                else
                {
                    engine.init();
                    starter = new Thread(() ->
                    {
                        Runnable release = null;
                        try
                        {
                            release = aroundStart.get();
                            engine.start();
                            tickClock(config);
                        }
                        catch (Throwable t)
                        {
                            errors.add(t);

                            if (interruptible)
                            {
                                baseThread.interrupt();
                            }
                        }
                        finally
                        {
                            if (release != null)
                            {
                                release.run();
                            }
                        }
                    });
                    starter.setName("engine-rule-around-start");
                }

                try
                {
                    if (starter != null)
                    {
                        starter.start();
                    }
                    else
                    {
                        engine.start();
                        tickClock(config);
                    }

                    base.evaluate();
                }
                catch (Throwable t)
                {
                    errors.add(t);
                }
                finally
                {
                    try
                    {
                        if (starter != null)
                        {
                            starter.join();
                        }
                        engine.close();
                    }
                    catch (Throwable t)
                    {
                        errors.add(t);
                    }
                    finally
                    {
                        if (clock != null)
                        {
                            TestClock.uninstall();
                        }
                        if (fs != null)
                        {
                            fs.close();
                        }
                        if (!allowErrors)
                        {
                            assertEmpty(errors);
                        }
                    }
                }
            }
        };
    }

    private void tickClock(
        EngineConfiguration config)
    {
        if (clock instanceof TestClock testClock)
        {
            testClock.advanceBy(config.timerWheelTickMillis());
        }
    }

    static FileSystem openConfigFileSystem(
        URI configURI) throws Exception
    {
        FileSystem fs = null;

        switch (configURI.getScheme())
        {
        case "jar":
            String jarLocation = Path.of(
                    configURI.toString().replace("jar:file:", "").split("!")[0]
                    ).toUri().toString();
            URI jarURI = new URI("jar", jarLocation, null);
            fs = FileSystems.newFileSystem(jarURI, Map.of());
            break;
        }

        return fs;
    }

    private void cleanup() throws IOException
    {
        EngineConfiguration config = configuration();
        Path directory = config.directory();
        Path cacheDirectory = config.cacheDirectory();

        if (clean && exists(directory))
        {
            Files.walk(directory, FOLLOW_LINKS)
                 .filter(this::shouldDeletePath)
                 .map(Path::toFile)
                 .forEach(File::delete);
        }

        if (clean && exists(cacheDirectory))
        {
            Files.walk(cacheDirectory)
                 .map(Path::toFile)
                 .forEach(File::delete);
        }
    }

    private boolean shouldDeletePath(
        Path path)
    {
        String filename = path.getFileName().toString();
        return "control".equals(filename) ||
               "routes".equals(filename) ||
               "streams".equals(filename) ||
               "labels".equals(filename) ||
               DATA_FILENAME_PATTERN.matcher(filename).matches();
    }
}
