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

import org.junit.Test;

public class A2aPushScopedIdTest
{
    @Test
    public void shouldScopeConfigIdToTask()
    {
        assertThat(A2aPushScopedId.configId(null, "t-1", "c-1"),
            equalTo("c3dc9a7bc5e0f557dc12f73f507a555cc25b2dd10ef450a0e5156a2f3c9c57e0"));
        assertThat(A2aPushScopedId.configId("", "t-1", "c-1"),
            equalTo("c3dc9a7bc5e0f557dc12f73f507a555cc25b2dd10ef450a0e5156a2f3c9c57e0"));
    }

    @Test
    public void shouldScopeConfigIdToAgent()
    {
        assertThat(A2aPushScopedId.configId("weather", "t-1", "c-1"),
            equalTo("ec22dee7995f5f7357e73540fd51022a8faeff8ca9573196e6b77bbb291977ca"));
    }

    @Test
    public void shouldScopeConfigIdToMessage()
    {
        assertThat(A2aPushScopedId.configId(null, "m-1", "c0ffee00c0ffee00c0ffee00c0ffee00"),
            equalTo("39e976d810d155acff822d24e4b913fc0596cc4ba81c6518afb27a7ce888e6c1"));
    }

    @Test
    public void shouldHashCallbackToken()
    {
        assertThat(A2aPushScopedId.tokenHash("7e57c0de7e57c0de7e57c0de7e57c0de"),
            equalTo("b8bc5832e4ac41069050cc9f5614e2b85e65b001e74c0271c02bfd48cea9c877"));
    }

    @Test
    public void shouldNotConfuseFieldBoundaries()
    {
        assertThat(A2aPushScopedId.configId("ab", "c", "d"), not(equalTo(A2aPushScopedId.configId("a", "bc", "d"))));
        assertThat(A2aPushScopedId.configId("a", "b\u0000c", "d"), not(equalTo(A2aPushScopedId.configId("a\u0000b", "c", "d"))));
    }

    @Test
    public void shouldDerivePushIdWithoutPrincipal()
    {
        assertThat(A2aPushScopedId.pushId(null, "scoped-config-1"),
            equalTo("86dabb0f861b86a0084e2004f346d3d7c861332213e6bf392244c3c06f457d5f"));
    }

    @Test
    public void shouldDerivePushIdForPrincipal()
    {
        assertThat(A2aPushScopedId.pushId("alice", "c3dc9a7bc5e0f557dc12f73f507a555cc25b2dd10ef450a0e5156a2f3c9c57e0"),
            equalTo("8b7953e9386116e547795be31bbdc8144ea8fc2f0f5d29aa751be2d2b974413c"));
        assertThat(A2aPushScopedId.pushId("alice", "scoped-config-1"),
            not(equalTo(A2aPushScopedId.pushId("bob", "scoped-config-1"))));
    }
}
