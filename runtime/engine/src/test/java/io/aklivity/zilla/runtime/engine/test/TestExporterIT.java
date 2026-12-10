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

import static java.util.concurrent.TimeUnit.NANOSECONDS;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.instanceOf;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.lessThan;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import org.jboss.byteman.contrib.bmunit.BMRule;
import org.jboss.byteman.contrib.bmunit.BMUnitRunner;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.DisableOnDebug;
import org.junit.rules.TestRule;
import org.junit.rules.Timeout;
import org.junit.runner.JUnitCore;
import org.junit.runner.Result;
import org.junit.runner.RunWith;
import org.junit.runner.notification.Failure;

import io.aklivity.zilla.runtime.engine.test.annotation.Configuration;

public class TestExporterIT
{
    private static final long SCENARIO_TIMEOUT_SECONDS = 20L;
    private static final long SCENARIO_FAST_FAIL_MILLIS = 2000L;
    private static final long SCENARIO_DRAIN_BACKSTOP_MILLIS = 15000L;

    private final TestRule timeout = new DisableOnDebug(new Timeout(60, SECONDS));

    @Rule
    public final TestRule chain = timeout;

    @Test
    public void shouldFailWithAssertionWhenEventMismatches() throws Exception
    {
        Failure failure = failureOf(MismatchScenario.class);

        assertThat(failure.getException(), instanceOf(AssertionError.class));
        assertThat(failure.getMessage(), containsString("event mismatch"));
        assertThat(failure.getMessage(), containsString("Engine Started!"));
        assertThat(failure.getMessage(), containsString("Engine Started."));
        assertThat(exporterThreads(), is(empty()));
    }

    @Test
    public void shouldFailWithAssertionWhenEventNeverArrives() throws Exception
    {
        Failure failure = failureOf(MissingScenario.class);

        assertThat(failure.getException(), instanceOf(AssertionError.class));
        assertThat(failure.getMessage(), containsString("expected 2 events, saw 1"));
        assertThat(failure.getMessage(), containsString("BINDING_TEST_CONNECTED"));
        assertThat(exporterThreads(), is(empty()));
    }

    @Test
    public void shouldFailWithAssertionWhenEventNeverArrivesWithoutInterrupt() throws Exception
    {
        Failure failure = failureOf(MissingUninterruptibleScenario.class);

        assertThat(failure.getException(), instanceOf(AssertionError.class));
        assertThat(failure.getMessage(), containsString("expected 2 events, saw 1"));
        assertThat(failure.getMessage(), containsString("BINDING_TEST_CONNECTED"));
        assertThat(exporterThreads(), is(empty()));
    }

    @Test
    public void shouldFailWithAssertionWhenEventNeverArrivesAndEngineStopIsNotObserved() throws Exception
    {
        Failure failure = failureOf(MissingUnobservedScenario.class, SCENARIO_DRAIN_BACKSTOP_MILLIS);

        assertThat(failure.getException(), instanceOf(AssertionError.class));
        assertThat(failure.getMessage(), containsString("expected 2 events, saw 1"));
        assertThat(failure.getMessage(), containsString("BINDING_TEST_CONNECTED"));
        assertThat(exporterThreads(), is(empty()));
    }

    @Test
    public void shouldFailWithAssertionOnceWhenEngineClosesBeforeExporterThreadRuns() throws Exception
    {
        Failure failure = failureOf(MissingExporterStartsLateScenario.class);

        assertThat(failure.getException(), instanceOf(AssertionError.class));
        assertThat(failure.getMessage(), containsString("expected 2 events, saw 1"));
    }

    private static Failure failureOf(
        Class<?> scenario) throws InterruptedException
    {
        return failureOf(scenario, SCENARIO_FAST_FAIL_MILLIS);
    }

    private static Failure failureOf(
        Class<?> scenario,
        long limitMillis) throws InterruptedException
    {
        final AtomicReference<Result> result = new AtomicReference<>();
        final Thread runner = new Thread(() -> result.set(new JUnitCore().run(scenario)), "exporter-scenario");
        runner.setDaemon(true);

        final long startedAt = System.nanoTime();
        runner.start();
        runner.join(SECONDS.toMillis(SCENARIO_TIMEOUT_SECONDS));
        final long elapsedMillis = NANOSECONDS.toMillis(System.nanoTime() - startedAt);

        assertThat("scenario did not complete", runner.isAlive(), is(false));
        assertThat(elapsedMillis, lessThan(limitMillis));
        assertThat(result.get().getFailures().size(), equalTo(1));

        return result.get().getFailures().get(0);
    }

    private static List<Thread> exporterThreads()
    {
        return Thread.getAllStackTraces().keySet().stream()
            .filter(t -> t.isAlive() && t.getName().startsWith("engine/exporter"))
            .toList();
    }

    public static class MismatchScenario
    {
        private final EngineRule engine = new EngineRule()
            .directory("target/zilla-itests")
            .countersBufferCapacity(4096)
            .configurationRoot("io/aklivity/zilla/specs/engine/config")
            .clean();

        @Rule
        public final TestRule chain = engine;

        @Test
        @Configuration("server.event.exporter.mismatch.yaml")
        public void shouldRun() throws Exception
        {
        }
    }

    public static class MissingScenario
    {
        private final EngineRule engine = new EngineRule()
            .directory("target/zilla-itests")
            .countersBufferCapacity(4096)
            .configurationRoot("io/aklivity/zilla/specs/engine/config")
            .clean();

        @Rule
        public final TestRule chain = engine;

        @Test
        @Configuration("server.event.exporter.missing.yaml")
        public void shouldRun() throws Exception
        {
        }
    }

    public static class MissingUninterruptibleScenario
    {
        private final EngineRule engine = new EngineRule()
            .directory("target/zilla-itests")
            .countersBufferCapacity(4096)
            .configurationRoot("io/aklivity/zilla/specs/engine/config")
            .interruptible(false)
            .clean();

        @Rule
        public final TestRule chain = engine;

        @Test
        @Configuration("server.event.exporter.missing.yaml")
        public void shouldRun() throws Exception
        {
        }
    }

    public static class MissingUnobservedScenario
    {
        private final EngineRule engine = new EngineRule()
            .directory("target/zilla-itests")
            .countersBufferCapacity(4096)
            .configurationRoot("io/aklivity/zilla/specs/engine/config")
            .clean();

        @Rule
        public final TestRule chain = engine;

        @Test
        @Configuration("server.event.exporter.missing.unobserved.yaml")
        public void shouldRun() throws Exception
        {
        }
    }

    @RunWith(BMUnitRunner.class)
    @BMRule(name = "exporter thread starts after engine close",
        targetClass = "org.agrona.concurrent.AgentRunner",
        targetMethod = "run()",
        targetLocation = "ENTRY",
        condition = "Thread.currentThread().getName().startsWith(\"engine/exporter\")",
        action = "Thread.sleep(500L)")
    public static class MissingExporterStartsLateScenario
    {
        private final EngineRule engine = new EngineRule()
            .directory("target/zilla-itests")
            .countersBufferCapacity(4096)
            .configurationRoot("io/aklivity/zilla/specs/engine/config")
            .clean();

        @Rule
        public final TestRule chain = engine;

        @Test
        @Configuration("server.event.exporter.missing.yaml")
        public void shouldRun() throws Exception
        {
        }
    }
}
