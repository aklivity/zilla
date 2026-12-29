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
import static org.hamcrest.Matchers.nullValue;

import org.junit.Test;

public class A2aPushRecordTest
{
    private static final String TOKEN = "7e57c0de7e57c0de7e57c0de7e57c0de";
    private static final String TOKEN_HASH = "b8bc5832e4ac41069050cc9f5614e2b85e65b001e74c0271c02bfd48cea9c877";

    @Test
    public void shouldHashToken()
    {
        assertThat(A2aPushRecord.hashOf(TOKEN), equalTo(TOKEN_HASH));
    }

    @Test
    public void shouldAuthenticatePresentedToken()
    {
        final A2aPushRecord record = record();

        assertThat(record.authenticates(TOKEN), equalTo(true));
        assertThat(record.authenticates("7e57c0de7e57c0de7e57c0de7e57c0df"), equalTo(false));
        assertThat(record.authenticates(null), equalTo(false));
    }

    @Test
    public void shouldRoundTripJson()
    {
        final A2aPushRecord record = record();

        assertThat(A2aPushRecord.of(record.toJson()), equalTo(record));
    }

    @Test
    public void shouldOmitAbsentFieldsFromJson()
    {
        final A2aPushRecord record = new A2aPushRecord(null, "t-1", "scoped-1", "scoped-1", "test:net0", TOKEN_HASH, null,
            A2aPushMode.TOKEN_ONLY);

        final A2aPushRecord parsed = A2aPushRecord.of(record.toJson());

        assertThat(parsed.agent(), nullValue());
        assertThat(parsed.principal(), nullValue());
        assertThat(parsed, equalTo(record));
    }

    private static A2aPushRecord record()
    {
        return new A2aPushRecord("weather", "t-1", "scoped-1", "scoped-1", "test:net0", TOKEN_HASH, "alice",
            A2aPushMode.CREDENTIALED);
    }
}
