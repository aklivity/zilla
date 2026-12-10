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

import java.security.Provider;

public final class TestTlsProvider extends Provider
{
    public static final String NAME = "ZillaTestTls";

    public TestTlsProvider()
    {
        super(NAME, "1.0", "TLS context that delegates to the default provider");
        putService(new Service(this, "SSLContext", "TLS", TestTlsContextSpi.class.getName(), null, null));
    }
}
