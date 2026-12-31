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
package io.aklivity.zilla.runtime.binding.kafka.internal.cache;

import static io.aklivity.zilla.runtime.engine.EngineConfiguration.ENGINE_BUFFER_SLOT_CAPACITY;

import java.nio.file.Path;
import java.time.Clock;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.IntFunction;

import org.agrona.IoUtil;

import io.aklivity.zilla.runtime.binding.kafka.internal.KafkaConfiguration;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.String16FW;

public final class KafkaCacheTopic
{
    private final Path location;
    private final Path produceLocation;
    private final String cache;
    private final long maxProduceCapacity;
    private final AtomicLong produceCapacity;
    private final String name;
    private final KafkaCacheTopicConfig config;
    private final KafkaCacheTopicConfig produceConfig;
    private final int appendCapacity;
    private final Map<Integer, KafkaCachePartition> partitionsById;
    private final Map<Long, KafkaCachePartition> partitionsByIndex;
    private IntFunction<long[]> sortSpaceRef;
    private final Map<Integer, KafkaCacheDoorbell> produceDoorbellsById = new ConcurrentHashMap<>();

    public KafkaCacheTopic(
        Path location,
        Path produceLocation,
        KafkaConfiguration config,
        String cache,
        AtomicLong produceCapacity,
        String name,
        IntFunction<long[]> sortSpaceRef)
    {
        this.location = location;
        this.produceLocation = produceLocation;
        this.config = new KafkaCacheTopicConfig(config);
        this.produceConfig = KafkaCacheTopicConfig.produce(config);
        this.appendCapacity = ENGINE_BUFFER_SLOT_CAPACITY.get(config);
        this.cache = cache;
        this.produceCapacity = produceCapacity;
        this.maxProduceCapacity = config.cacheProduceCapacity();
        this.name = name;
        this.partitionsById = new ConcurrentHashMap<>();
        this.partitionsByIndex = new ConcurrentHashMap<>();
        this.sortSpaceRef = sortSpaceRef;
    }

    public String cache()
    {
        return cache;
    }

    public String name()
    {
        return name;
    }

    public KafkaCacheTopicConfig config()
    {
        return config;
    }

    public void onConfigChanged(
        String16FW configName,
        String16FW configValue)
    {
        config.onChanged(configName, configValue);
        produceConfig.onMaxMessageBytes(configName, configValue);
    }

    public KafkaCachePartition supplyFetchPartition(
        Clock clock,
        int id)
    {
        return partitionsById.computeIfAbsent(id, i -> newFetchPartition(clock, i));
    }

    public KafkaCachePartition newShareStaging(
        Clock clock,
        KafkaCacheTopicConfig stagingConfig,
        String staging)
    {
        return new KafkaCachePartition(clock, location, stagingConfig, cache, name, staging, appendCapacity, sortSpaceRef);
    }

    public KafkaCacheDoorbell supplyProduceDoorbell(
        int id)
    {
        return produceDoorbellsById.computeIfAbsent(id, i -> new KafkaCacheDoorbell());
    }

    public KafkaCachePartition supplyProducePartition(
        Clock clock,
        int id,
        int index)
    {
        return partitionsByIndex.computeIfAbsent(partitionIndexKey(id, index), i -> newProducePartition(clock, id, index));
    }

    private static long partitionIndexKey(
        int id,
        int index)
    {
        return (((long) id) << Integer.SIZE) | index;
    }

    @Override
    public String toString()
    {
        return String.format("[%s] %s", cache, name);
    }

    private KafkaCachePartition newFetchPartition(
        Clock clock,
        int id)
    {
        return new KafkaCachePartition(clock, location, config, cache, name, id, appendCapacity, sortSpaceRef);
    }

    private KafkaCachePartition newProducePartition(
        Clock clock,
        int id,
        int index)
    {
        if (!produceLocation.equals(location))
        {
            IoUtil.delete(KafkaCachePartition.produceDirectory(produceLocation, name, id, index).toFile(), true);
        }

        return new KafkaCachePartition(clock, produceLocation, produceConfig, cache, produceCapacity, maxProduceCapacity,
            name, id, appendCapacity, sortSpaceRef, index);
    }

}
