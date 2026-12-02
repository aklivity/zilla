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

import static io.aklivity.zilla.runtime.engine.EngineConfiguration.ENGINE_WORKER_WAKEUP;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.equalTo;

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
}
