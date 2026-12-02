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

import static io.aklivity.zilla.runtime.engine.EngineConfiguration.ENGINE_BOSS_NAME;
import static io.aklivity.zilla.runtime.engine.EngineConfiguration.ENGINE_EXPORTER_NAME;
import static io.aklivity.zilla.runtime.engine.EngineConfiguration.ENGINE_TASK_NAME;
import static io.aklivity.zilla.runtime.engine.EngineConfiguration.ENGINE_WORKER_NAME;
import static io.aklivity.zilla.runtime.engine.EngineConfiguration.ENGINE_WORKER_WAKEUP;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.junit.Assert.assertThrows;

import java.util.Properties;

import org.junit.Test;

public class EngineConfigurationTest
{
    @Test
    public void shouldDisableWorkerWakeupByDefault()
    {
        final EngineConfiguration config = new EngineConfiguration(new Properties());

        assertThat(config.workerWakeup(), equalTo(false));
    }

    @Test
    public void shouldEnableWorkerWakeup()
    {
        final Properties properties = new Properties();
        properties.setProperty(ENGINE_WORKER_WAKEUP.name(), "true");

        final EngineConfiguration config = new EngineConfiguration(properties);

        assertThat(config.workerWakeup(), equalTo(true));
    }

    @Test
    public void shouldDefaultThreadNames()
    {
        final EngineConfiguration config = new EngineConfiguration(new Properties());

        assertThat(config.workerName(3), equalTo("engine/worker#3"));
        assertThat(config.taskName(2), equalTo("engine/task#2"));
        assertThat(config.bossName(), equalTo("engine/boss"));
        assertThat(config.exporterName(5L), equalTo("engine/exporter#5"));
    }

    @Test
    public void shouldConfigureThreadNames()
    {
        final Properties properties = new Properties();
        properties.setProperty(ENGINE_WORKER_NAME.name(), "w%d");
        properties.setProperty(ENGINE_TASK_NAME.name(), "t%d");
        properties.setProperty(ENGINE_BOSS_NAME.name(), "boss");
        properties.setProperty(ENGINE_EXPORTER_NAME.name(), "x%d");

        final EngineConfiguration config = new EngineConfiguration(properties);

        assertThat(config.workerName(3), equalTo("w3"));
        assertThat(config.taskName(2), equalTo("t2"));
        assertThat(config.bossName(), equalTo("boss"));
        assertThat(config.exporterName(5L), equalTo("x5"));
    }

    @Test
    public void shouldNameThreadNamePropertiesWithoutFormatSuffix()
    {
        assertThat(ENGINE_WORKER_NAME.name(), equalTo("zilla.engine.worker.name"));
        assertThat(ENGINE_TASK_NAME.name(), equalTo("zilla.engine.task.name"));
        assertThat(ENGINE_BOSS_NAME.name(), equalTo("zilla.engine.boss.name"));
        assertThat(ENGINE_EXPORTER_NAME.name(), equalTo("zilla.engine.exporter.name"));
    }

    @Test
    public void shouldRejectMalformedThreadNamePattern()
    {
        final Properties properties = new Properties();
        properties.setProperty(ENGINE_WORKER_NAME.name(), "worker#%q");

        final EngineConfiguration config = new EngineConfiguration(properties);

        final IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> config.workerName(0));
        assertThat(ex.getMessage(), containsString(ENGINE_WORKER_NAME.name()));
    }

    @Test
    public void shouldRejectBlankThreadName()
    {
        final Properties properties = new Properties();
        properties.setProperty(ENGINE_BOSS_NAME.name(), " ");
        properties.setProperty(ENGINE_EXPORTER_NAME.name(), "");

        final EngineConfiguration config = new EngineConfiguration(properties);

        final IllegalArgumentException boss = assertThrows(IllegalArgumentException.class, config::bossName);
        assertThat(boss.getMessage(), containsString(ENGINE_BOSS_NAME.name()));
        final IllegalArgumentException exporter = assertThrows(IllegalArgumentException.class, () -> config.exporterName(1L));
        assertThat(exporter.getMessage(), containsString(ENGINE_EXPORTER_NAME.name()));
    }

    @Test
    public void shouldNotLimitThreadNameLength()
    {
        final Properties properties = new Properties();
        properties.setProperty(ENGINE_WORKER_NAME.name(), "a-very-long-worker-thread-name#%d");

        final EngineConfiguration config = new EngineConfiguration(properties);

        assertThat(config.workerName(12), equalTo("a-very-long-worker-thread-name#12"));
    }
}
