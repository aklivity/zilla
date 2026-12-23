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
package io.aklivity.zilla.runtime.binding.a2a.internal.push;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.Assert.assertThrows;
import static org.mockito.Mockito.mock;

import java.io.IOException;

import org.junit.Test;

import io.aklivity.zilla.config.binding.a2a.A2aOptionsConfig;
import io.aklivity.zilla.config.engine.ConfigException;
import io.aklivity.zilla.config.engine.EngineConfig;
import io.aklivity.zilla.config.engine.EngineConfigReader;
import io.aklivity.zilla.config.engine.EngineInfo;
import io.aklivity.zilla.runtime.binding.a2a.push.A2aPushProtectionHandler;
import io.aklivity.zilla.runtime.engine.Configuration;
import io.aklivity.zilla.runtime.engine.EngineContext;

public class A2aPushProtectionFactoryTest
{
    private static final String CONFIG_ROOT = "io/aklivity/zilla/specs/binding/a2a/config/";

    private final EngineContext context = mock(EngineContext.class);
    private final A2aPushProtectionFactory factory = new A2aPushProtectionFactory(new Configuration(), context);

    @Test
    public void shouldSupplyNoHandlerWithoutEncryption() throws Exception
    {
        assertThat(factory.supplyHandler(optionsOf("server.push.yaml")), nullValue());
        assertThat(factory.supplyHandler(optionsOf("client.push.yaml")), nullValue());
    }

    @Test
    public void shouldSupplyHandlerForServerPushEncryption() throws Exception
    {
        final A2aPushProtectionHandler handler = factory.supplyHandler(optionsOf("server.push.encryption.yaml"));

        assertThat(handler, notNullValue());
        assertThat(handler.protect("credentials-1"), not(equalTo("credentials-1")));
        assertThat(handler.reveal(handler.protect("credentials-1")), equalTo("credentials-1"));
    }

    @Test
    public void shouldSupplyHandlerForClientPushEncryption() throws Exception
    {
        final A2aPushProtectionHandler handler = factory.supplyHandler(optionsOf("client.push.encryption.yaml"));

        assertThat(handler, notNullValue());
        assertThat(handler.reveal(handler.protect("{\"statusUpdate\":{}}")), equalTo("{\"statusUpdate\":{}}"));
    }

    @Test
    public void shouldRejectEncryptionWithoutProtection() throws Exception
    {
        final A2aOptionsConfig options = optionsOf("server.push.encryption.unprotected.yaml");

        assertThrows(ConfigException.class, () -> factory.supplyHandler(options));
    }

    private static A2aOptionsConfig optionsOf(
        String name) throws IOException
    {
        final EngineConfigReader reader = new EngineConfigReader(
            text -> text, new EngineInfo(), A2aPushProtectionFactoryTest::noop, A2aPushProtectionFactoryTest::noop);

        try (var input = A2aPushProtectionFactoryTest.class.getClassLoader().getResourceAsStream(CONFIG_ROOT + name))
        {
            final EngineConfig config = reader.read(new String(input.readAllBytes()));
            return (A2aOptionsConfig) config.namespaces.get(0).bindings.get(0).options;
        }
    }

    private static void noop(
        String value)
    {
    }
}
