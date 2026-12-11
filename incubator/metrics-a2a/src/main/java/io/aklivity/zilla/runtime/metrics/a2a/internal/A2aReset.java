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
package io.aklivity.zilla.runtime.metrics.a2a.internal;

import static io.aklivity.zilla.runtime.metrics.a2a.internal.types.stream.A2aResetExFW.KIND_BEARER;
import static io.aklivity.zilla.runtime.metrics.a2a.internal.types.stream.A2aResetExFW.KIND_ERROR;

enum A2aReset
{
    BEARER(KIND_BEARER, "bearer", "bearer challenge"),
    ERROR(KIND_ERROR, "error", "agent error");

    private final int kind;
    private final String segment;
    private final String summary;

    A2aReset(
        int kind,
        String segment,
        String summary)
    {
        this.kind = kind;
        this.segment = segment;
        this.summary = summary;
    }

    int kind()
    {
        return kind;
    }

    String segment()
    {
        return segment;
    }

    String summary()
    {
        return summary;
    }
}
