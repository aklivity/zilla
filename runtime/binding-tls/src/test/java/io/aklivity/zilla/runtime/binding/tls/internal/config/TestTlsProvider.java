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
package io.aklivity.zilla.runtime.binding.tls.internal.config;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

import io.aklivity.zilla.runtime.common.lang.ProviderEx;

public final class TestTlsProvider extends ProviderEx
{
    public static final String NAME = "ZillaTestTls";
    public static final String SETTING = "zilla.crypto.test.setting";

    public static final AtomicInteger CONFIGURED = new AtomicInteger();

    private final String setting;

    public TestTlsProvider()
    {
        this(null);
    }

    private TestTlsProvider(
        String setting)
    {
        super(NAME, "1.0", "TLS context that delegates to the default provider");
        this.setting = setting;
        putService(new Service(this, "SSLContext", "TLS", TestTlsContextSpi.class.getName(), null, null));
    }

    public String setting()
    {
        return setting;
    }

    @Override
    public ProviderEx configure(
        Function<String, String> properties)
    {
        CONFIGURED.incrementAndGet();
        return new TestTlsProvider(properties.apply(SETTING));
    }
}
