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
package io.aklivity.zilla.runtime.engine.test.internal.binding;

import java.util.Map;

import io.aklivity.zilla.config.engine.test.internal.binding.config.TestBindingOptionsConfig.VaultAssertion;
import io.aklivity.zilla.config.engine.test.internal.binding.config.TestSessionConfig;
import io.aklivity.zilla.runtime.engine.guard.GuardHandler;
import io.aklivity.zilla.runtime.engine.vault.VaultHandler;

final class TestBindingResources
{
    static final TestBindingResources NONE = new TestBindingResources(
        null, null, null, null, null, null, null, false, null, null, null, null);

    final GuardHandler guard;
    final String credentials;
    final String callbackUri;
    final Map<String, String> callbackParams;
    final String expectIdentity;
    final String expectCredentials;
    final Map<String, String> attributes;
    final boolean releaseOnEnd;
    final TestSessionConfig session;
    final VaultHandler vault;
    final VaultAssertion vaultAssertion;
    final TestEncryptedCredentials expectCredentialsEncrypted;

    TestBindingResources(
        GuardHandler guard,
        String credentials,
        String callbackUri,
        Map<String, String> callbackParams,
        String expectIdentity,
        String expectCredentials,
        Map<String, String> attributes,
        boolean releaseOnEnd,
        TestSessionConfig session,
        VaultHandler vault,
        VaultAssertion vaultAssertion,
        TestEncryptedCredentials expectCredentialsEncrypted)
    {
        this.guard = guard;
        this.credentials = credentials;
        this.callbackUri = callbackUri;
        this.callbackParams = callbackParams;
        this.expectIdentity = expectIdentity;
        this.expectCredentials = expectCredentials;
        this.attributes = attributes;
        this.releaseOnEnd = releaseOnEnd;
        this.session = session;
        this.vault = vault;
        this.vaultAssertion = vaultAssertion;
        this.expectCredentialsEncrypted = expectCredentialsEncrypted;
    }
}
