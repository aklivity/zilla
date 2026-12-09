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
package io.aklivity.zilla.runtime.binding.tcp.internal;

import io.aklivity.zilla.runtime.engine.Configuration;

public class TcpConfiguration extends Configuration
{
    public static final IntPropertyDef TCP_WINDOW_THRESHOLD;
    public static final IntPropertyDef TCP_BACKLOG;
    public static final IntPropertyDef TCP_REBALANCE_TOLERANCE;
    public static final BooleanPropertyDef TCP_KEEPALIVE;
    public static final IntPropertyDef TCP_KEEPALIVE_IDLE;
    public static final IntPropertyDef TCP_KEEPALIVE_INTERVAL;
    public static final IntPropertyDef TCP_KEEPALIVE_COUNT;

    private static final ConfigurationDef TCP_CONFIG;

    static
    {
        ConfigurationDef config = new ConfigurationDef("zilla.binding.tcp");
        TCP_WINDOW_THRESHOLD = config.property("window.threshold", 0);
        TCP_BACKLOG = config.property("backlog", Integer.MAX_VALUE);
        TCP_REBALANCE_TOLERANCE = config.property("rebalance.tolerance", 2);
        TCP_KEEPALIVE = config.property("keepalive", false);
        TCP_KEEPALIVE_IDLE = config.property("keepalive.idle", 0);
        TCP_KEEPALIVE_INTERVAL = config.property("keepalive.interval", 0);
        TCP_KEEPALIVE_COUNT = config.property("keepalive.count", 0);
        TCP_CONFIG = config;
    }

    public TcpConfiguration(
        Configuration config)
    {
        super(TCP_CONFIG, config);
    }

    public int backlog()
    {
        return TCP_BACKLOG.getAsInt(this);
    }

    public boolean keepalive()
    {
        return TCP_KEEPALIVE.get(this);
    }

    public int keepaliveIdle()
    {
        int idle = TCP_KEEPALIVE_IDLE.getAsInt(this);
        assert idle >= 0;
        return idle;
    }

    public int keepaliveInterval()
    {
        int interval = TCP_KEEPALIVE_INTERVAL.getAsInt(this);
        assert interval >= 0;
        return interval;
    }

    public int keepaliveCount()
    {
        int count = TCP_KEEPALIVE_COUNT.getAsInt(this);
        assert count >= 0;
        return count;
    }

    public int rebalanceTolerance()
    {
        int tolerance = TCP_REBALANCE_TOLERANCE.getAsInt(this);
        assert tolerance >= 0 && tolerance <= 15;
        return tolerance;
    }

    public int windowThreshold()
    {
        int threshold = TCP_WINDOW_THRESHOLD.getAsInt(this);
        assert threshold >= 0 && threshold <= 100;
        return threshold;
    }
}
