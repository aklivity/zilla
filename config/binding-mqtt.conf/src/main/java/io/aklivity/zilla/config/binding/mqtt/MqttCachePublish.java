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
package io.aklivity.zilla.config.binding.mqtt;

public enum MqttCachePublish
{
    SYNC("sync"),
    ASYNC("async");

    private final String specification;

    MqttCachePublish(
        String specification)
    {
        this.specification = specification;
    }

    public String specification()
    {
        return specification;
    }

    public static MqttCachePublish ofSpecification(
        String specification)
    {
        MqttCachePublish publish = null;
        for (MqttCachePublish p : values())
        {
            if (p.specification().equals(specification))
            {
                publish = p;
                break;
            }
        }
        return publish;
    }
}
