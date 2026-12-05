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
package io.aklivity.zilla.config.binding.a2a.kafka;

public enum A2aKafkaCapability
{
    FETCH("fetch"),
    PRODUCE("produce");

    private final String name;

    A2aKafkaCapability(
        String name)
    {
        this.name = name;
    }

    public String asString()
    {
        return name;
    }

    public static A2aKafkaCapability of(
        String name)
    {
        A2aKafkaCapability capability = null;

        switch (name)
        {
        case "fetch":
            capability = FETCH;
            break;
        case "produce":
            capability = PRODUCE;
            break;
        default:
            break;
        }

        return capability;
    }
}
