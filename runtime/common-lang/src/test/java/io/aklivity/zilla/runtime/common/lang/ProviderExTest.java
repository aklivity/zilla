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
package io.aklivity.zilla.runtime.common.lang;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;

import java.security.Provider;
import java.util.Map;
import java.util.function.Function;

import org.junit.Test;

public class ProviderExTest
{
    @Test
    public void shouldConfigureFromNamedProperties()
    {
        final ProviderEx provider = new SettingProvider(null);

        final SettingProvider configured = (SettingProvider) provider.configure(Map.of("test.setting", "value")::get);

        assertNotSame(provider, configured);
        assertEquals("value", configured.setting);
        assertEquals("TestEx", configured.getName());
        assertEquals("TestEx", provider.getName());
    }

    @Test
    public void shouldReadUnsetPropertyAsNull()
    {
        final SettingProvider configured = (SettingProvider) new SettingProvider(null).configure(name -> null);

        assertNull(configured.setting);
    }

    @Test
    public void shouldRejectInvalidProperties()
    {
        final ProviderEx provider = new SettingProvider(null);

        assertThrows(IllegalArgumentException.class, () -> provider.configure(Map.of("test.setting", "")::get));
    }

    @Test
    public void shouldRemainProvider()
    {
        final Provider provider = new SettingProvider("value");

        assertEquals("1.0", provider.getVersionStr());
        assertEquals("configured by named properties", provider.getInfo());
    }

    private static final class SettingProvider extends ProviderEx
    {
        private final String setting;

        SettingProvider(
            String setting)
        {
            super("TestEx", "1.0", "configured by named properties");
            this.setting = setting;
        }

        @Override
        public ProviderEx configure(
            Function<String, String> properties)
        {
            final String setting = properties.apply("test.setting");
            if (setting != null && setting.isEmpty())
            {
                throw new IllegalArgumentException("test.setting");
            }

            return new SettingProvider(setting);
        }
    }
}
