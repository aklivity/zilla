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
package io.aklivity.zilla.runtime.binding.kafka.internal.stream;

import static io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaCapabilities.FETCH_ONLY;
import static io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaCapabilities.PRODUCE_AND_FETCH;
import static io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaCapabilities.PRODUCE_ONLY;
import static io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaOffsetType.HISTORICAL;
import static io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaOffsetType.LIVE;
import static io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.WindowFW.Builder.DEFAULT_MINIMUM;
import static io.aklivity.zilla.runtime.engine.budget.BudgetCreditor.NO_BUDGET_ID;
import static io.aklivity.zilla.runtime.engine.util.Flags.COMPLETE;
import static io.aklivity.zilla.runtime.engine.util.Flags.FIN;
import static io.aklivity.zilla.runtime.engine.util.Flags.INCOMPLETE;
import static io.aklivity.zilla.runtime.engine.util.Flags.INIT;
import static io.aklivity.zilla.runtime.engine.util.Flags.NONE;
import static io.aklivity.zilla.runtime.engine.util.Flags.hasFin;
import static io.aklivity.zilla.runtime.engine.util.Flags.hasInit;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.LongConsumer;
import java.util.function.LongFunction;
import java.util.function.LongUnaryOperator;

import org.agrona.collections.Int2IntHashMap;
import org.agrona.collections.Int2ObjectHashMap;
import org.agrona.collections.Long2LongHashMap;
import org.agrona.collections.LongLongConsumer;
import org.agrona.collections.MutableInteger;
import org.agrona.collections.MutableLong;
import org.agrona.collections.MutableReference;
import org.agrona.collections.Object2ObjectHashMap;

import io.aklivity.zilla.runtime.binding.kafka.internal.KafkaBinding;
import io.aklivity.zilla.runtime.binding.kafka.internal.KafkaConfiguration;
import io.aklivity.zilla.runtime.binding.kafka.internal.budget.KafkaCacheClientProduceBudget;
import io.aklivity.zilla.runtime.binding.kafka.internal.budget.MergedBudgetCreditor;
import io.aklivity.zilla.runtime.binding.kafka.internal.config.KafkaBindingConfig;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.Array32FW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.ArrayFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.Flyweight;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaAckMode;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaCapabilities;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaConditionFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaConfigFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaDeltaFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaDeltaType;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaEvaluation;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaFilterFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaHeaderFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaHeadersFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaIsolation;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaKeyFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaNotFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaOffsetFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaOffsetType;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaPartitionFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaValueMatchFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.OctetsFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.String16FW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.AbortFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.BeginFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.DataFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.EndFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.ExtensionFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.FlushFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.KafkaBeginExFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.KafkaConsumerAssignmentFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.KafkaConsumerBeginExFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.KafkaConsumerDataExFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.KafkaConsumerFlushExFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.KafkaDataExFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.KafkaDescribeDataExFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.KafkaFetchDataExFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.KafkaFetchFlushExFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.KafkaFlushExFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.KafkaMergedBeginExFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.KafkaMergedConsumerFlushExFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.KafkaMergedDataExFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.KafkaMergedFetchDataExFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.KafkaMergedFlushExFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.KafkaMergedProduceDataExFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.KafkaMergedProduceFlushExFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.KafkaMetaDataExFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.KafkaOffsetFetchDataExFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.KafkaProduceFlushExFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.KafkaResetExFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.KafkaTopicPartitionFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.KafkaTopicPartitionOffsetFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.ResetFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.WindowFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.runtime.engine.EngineContext;
import io.aklivity.zilla.runtime.engine.binding.BindingHandler;
import io.aklivity.zilla.runtime.engine.binding.StreamState;
import io.aklivity.zilla.runtime.engine.binding.function.MessageConsumer;

public final class KafkaMergedFactory implements BindingHandler
{
    private static final String16FW CONFIG_NAME_CLEANUP_POLICY = new String16FW("cleanup.policy");
    private static final String16FW CONFIG_NAME_MAX_MESSAGE_BYTES = new String16FW("max.message.bytes");
    private static final String16FW CONFIG_NAME_SEGMENT_BYTES = new String16FW("segment.bytes");
    private static final String16FW CONFIG_NAME_SEGMENT_INDEX_BYTES = new String16FW("segment.index.bytes");
    private static final String16FW CONFIG_NAME_SEGMENT_MILLIS = new String16FW("segment.ms");
    private static final String16FW CONFIG_NAME_RETENTION_BYTES = new String16FW("retention.bytes");
    private static final String16FW CONFIG_NAME_RETENTION_MILLIS = new String16FW("retention.ms");
    private static final String16FW CONFIG_NAME_DELETE_RETENTION_MILLIS = new String16FW("delete.retention.ms");
    private static final String16FW CONFIG_NAME_MIN_COMPACTION_LAG_MILLIS = new String16FW("min.compaction.lag.ms");
    private static final String16FW CONFIG_NAME_MAX_COMPACTION_LAG_MILLIS = new String16FW("max.compaction.lag.ms");
    private static final String16FW CONFIG_NAME_MIN_CLEANABLE_DIRTY_RATIO = new String16FW("min.cleanable.dirty.ratio");

    private static final int ERROR_NOT_LEADER_FOR_PARTITION = 6;
    private static final int ERROR_UNKNOWN = -1;
    private static final int ERROR_INVALID_RECORD = 87;

    private static final int DYNAMIC_PARTITION = -1;

    private static final DirectBufferEx EMPTY_BUFFER = new UnsafeBufferEx();
    private static final int CONSUMER_REPLY_PADDING = 1;
    private static final OctetsFW EMPTY_OCTETS = new OctetsFW().wrap(EMPTY_BUFFER, 0, 0);
    private static final KafkaKeyFW EMPTY_KEY = new KafkaKeyFW();
    private static final Consumer<OctetsFW.Builder> EMPTY_EXTENSION = ex -> {};
    private static final MessageConsumer NO_RECEIVER = (m, b, i, l) -> {};

    private static final List<KafkaMergedFilter> EMPTY_MERGED_FILTERS = Collections.emptyList();

    private final BeginFW beginRO = new BeginFW();
    private final DataFW dataRO = new DataFW();
    private final EndFW endRO = new EndFW();
    private final AbortFW abortRO = new AbortFW();
    private final FlushFW flushRO = new FlushFW();
    private final ResetFW resetRO = new ResetFW();
    private final WindowFW windowRO = new WindowFW();
    private final ExtensionFW extensionRO = new ExtensionFW();
    private final KafkaBeginExFW kafkaBeginExRO = new KafkaBeginExFW();
    private final KafkaDataExFW kafkaDataExRO = new KafkaDataExFW();
    private final KafkaFlushExFW kafkaFlushExRO = new KafkaFlushExFW();
    private final KafkaResetExFW kafkaResetExRO = new KafkaResetExFW();

    private final BeginFW.Builder beginRW = new BeginFW.Builder();
    private final DataFW.Builder dataRW = new DataFW.Builder();
    private final EndFW.Builder endRW = new EndFW.Builder();
    private final FlushFW.Builder flushRW = new FlushFW.Builder();
    private final AbortFW.Builder abortRW = new AbortFW.Builder();
    private final ResetFW.Builder resetRW = new ResetFW.Builder();
    private final WindowFW.Builder windowRW = new WindowFW.Builder();
    private final KafkaBeginExFW.Builder kafkaBeginExRW = new KafkaBeginExFW.Builder();
    private final KafkaDataExFW.Builder kafkaDataExRW = new KafkaDataExFW.Builder();
    private final KafkaFlushExFW.Builder kafkaFlushExRW = new KafkaFlushExFW.Builder();
    private final KafkaResetExFW.Builder kafkaResetExRW = new KafkaResetExFW.Builder();

    private final MutableInteger partitionCount = new MutableInteger();
    private final MutableInteger initialNoAckRW = new MutableInteger();
    private final MutableInteger initialPadRW = new MutableInteger();
    private final MutableInteger initialMaxRW = new MutableInteger();
    private final MutableLong partitionOffsetRW = new MutableLong();
    private final StringBuilder metadataRW = new StringBuilder();

    private final int kafkaTypeId;
    private final MutableDirectBufferEx writeBuffer;
    private final MutableDirectBufferEx extBuffer;
    private final LongUnaryOperator supplyInitialId;
    private final LongUnaryOperator supplyReplyId;
    private final LongConsumer detachSender;
    private final BindingHandler streamFactory;
    private final LongFunction<KafkaBindingConfig> supplyBinding;
    private final MergedBudgetCreditor creditor;
    private final KafkaCacheClientProduceBudget produceBudget;

    public KafkaMergedFactory(
        KafkaConfiguration config,
        EngineContext context,
        LongFunction<KafkaBindingConfig> supplyBinding,
        MergedBudgetCreditor creditor,
        KafkaCacheClientProduceBudget produceBudget)
    {
        this.produceBudget = produceBudget;
        this.kafkaTypeId = context.supplyTypeId(KafkaBinding.NAME);
        this.writeBuffer = context.writeBuffer("write");
        this.extBuffer = context.writeBuffer("extension");
        this.supplyInitialId = context::supplyInitialId;
        this.supplyReplyId = context::supplyReplyId;
        this.detachSender = context::detachSender;
        this.streamFactory = context.streamFactory();
        this.supplyBinding = supplyBinding;
        this.creditor = creditor;
    }

    @Override
    public MessageConsumer newStream(
        int msgTypeId,
        DirectBufferEx buffer,
        int index,
        int length,
        MessageConsumer sender)
    {
        final BeginFW begin = beginRO.wrap(buffer, index, index + length);
        final long originId = begin.originId();
        final long routedId = begin.routedId();
        final long initialId = begin.streamId();
        final long authorization = begin.authorization();
        final long affinity = begin.affinity();

        assert (initialId & 0x0000_0000_0000_0001L) != 0L;

        final OctetsFW extension = begin.extension();
        final ExtensionFW beginEx = extensionRO.tryWrap(extension.buffer(), extension.offset(), extension.limit());
        final KafkaBeginExFW kafkaBeginEx = beginEx != null && beginEx.typeId() == kafkaTypeId ?
                kafkaBeginExRO.tryWrap(extension.buffer(), extension.offset(), extension.limit()) : null;

        assert kafkaBeginEx != null;
        assert kafkaBeginEx.kind() == KafkaBeginExFW.KIND_MERGED;
        final KafkaMergedBeginExFW kafkaMergedBeginEx = kafkaBeginEx.merged();
        final KafkaCapabilities capabilities = kafkaMergedBeginEx.capabilities().get();
        final String16FW beginTopic = kafkaMergedBeginEx.topic();
        final String topicName = beginTopic.asString();
        final KafkaIsolation isolation = kafkaMergedBeginEx.isolation().get();
        final KafkaDeltaType deltaType = kafkaMergedBeginEx.deltaType().get();
        final KafkaAckMode ackMode = kafkaMergedBeginEx.ackMode().get();

        MessageConsumer newStream = null;

        final KafkaBindingConfig binding = supplyBinding.apply(routedId);

        if (binding != null)
        {
            final long resolvedId = routedId;
            final ArrayFW<KafkaOffsetFW> partitions = kafkaMergedBeginEx.partitions();

            final KafkaOffsetFW partition = partitions.matchFirst(p -> p.partitionId() == -1L);
            final long defaultOffset = partition != null ? partition.partitionOffset() : HISTORICAL.value();

            final Long2LongHashMap initialOffsetsById = new Long2LongHashMap(-3L);
            partitions.forEach(p ->
            {
                final long partitionId = p.partitionId();
                if (partitionId >= 0L)
                {
                    final long partitionOffset = p.partitionOffset();
                    initialOffsetsById.put(partitionId, partitionOffset);
                }
            });

            newStream = new KafkaMergedStream(
                    sender,
                    originId,
                    routedId,
                    initialId,
                    affinity,
                    authorization,
                    topicName,
                    resolvedId,
                    capabilities,
                    initialOffsetsById,
                    defaultOffset,
                    isolation,
                    deltaType,
                    ackMode)::onMergedMessage;
        }

        return newStream;
    }

    private static List<KafkaMergedFilter> asMergedFilters(
        ArrayFW<KafkaFilterFW> filters)
    {
        final List<KafkaMergedFilter> mergedFilters;

        if (filters.isEmpty())
        {
            mergedFilters = EMPTY_MERGED_FILTERS;
        }
        else
        {
            mergedFilters = new ArrayList<>();
            filters.forEach(f -> mergedFilters.add(asMergedFilter(f.conditions())));
        }

        return mergedFilters;
    }

    private static KafkaMergedFilter asMergedFilter(
        ArrayFW<KafkaConditionFW> conditions)
    {
        assert !conditions.isEmpty();

        final List<KafkaMergedCondition> mergedConditions = new ArrayList<>();
        conditions.forEach(c -> mergedConditions.add(asMergedCondition(c)));
        return new KafkaMergedFilter(mergedConditions);
    }

    private static KafkaMergedCondition asMergedCondition(
        KafkaConditionFW condition)
    {
        KafkaMergedCondition mergedCondition = null;

        switch (condition.kind())
        {
        case KafkaConditionFW.KIND_KEY:
            mergedCondition = asMergedCondition(condition.key());
            break;
        case KafkaConditionFW.KIND_HEADER:
            mergedCondition = asMergedCondition(condition.header());
            break;
        case KafkaConditionFW.KIND_NOT:
            mergedCondition = asMergedCondition(condition.not());
            break;
        case KafkaConditionFW.KIND_HEADERS:
            mergedCondition = asMergedCondition(condition.headers());
            break;
        }

        return mergedCondition;
    }

    private static KafkaMergedCondition asMergedCondition(
        KafkaKeyFW key)
    {
        final OctetsFW value = key.value();

        DirectBufferEx valueBuffer = null;
        if (value != null)
        {
            valueBuffer = copyBuffer(value);
        }

        return new KafkaMergedCondition.Key(valueBuffer);
    }

    private static KafkaMergedCondition asMergedCondition(
        KafkaHeaderFW header)
    {
        final OctetsFW name = header.name();
        final OctetsFW value = header.value();

        DirectBufferEx nameBuffer = null;
        if (name != null)
        {
            nameBuffer = copyBuffer(name);
        }

        DirectBufferEx valueBuffer = null;
        if (value != null)
        {
            valueBuffer = copyBuffer(value);
        }

        return new KafkaMergedCondition.Header(nameBuffer, valueBuffer);
    }

    private static KafkaMergedCondition asMergedCondition(
        KafkaHeadersFW headers)
    {
        final OctetsFW name = headers.name();
        final Array32FW<KafkaValueMatchFW> values = headers.values();

        DirectBufferEx nameBuffer = null;
        if (name != null)
        {
            nameBuffer = copyBuffer(name);
        }

        DirectBufferEx valuesBuffer = null;
        if (values != null)
        {
            valuesBuffer = copyBuffer(values);
        }

        return new KafkaMergedCondition.Headers(nameBuffer, valuesBuffer);
    }

    private static KafkaMergedCondition asMergedCondition(
        KafkaNotFW not)
    {
        return new KafkaMergedCondition.Not(asMergedCondition(not.condition()));
    }

    private static DirectBufferEx copyBuffer(
        Flyweight value)
    {
        final DirectBufferEx buffer = value.buffer();
        final int index = value.offset();
        final int length = value.sizeof();
        final MutableDirectBufferEx copy = new UnsafeBufferEx(new byte[length]);
        copy.putBytes(0, buffer, index, length);
        return copy;
    }

    private static int defaultKeyHash(
        KafkaKeyFW key)
    {
        final OctetsFW value = key.value();
        final DirectBufferEx buffer = value.buffer();
        final int offset = value.offset();
        final int limit = value.limit();

        final int length = limit - offset;
        final int seed = 0x9747b28c;

        final int m = 0x5bd1e995;
        final int r = 24;

        int h = seed ^ length;
        int length4 = length >> 2;
        for (int i = 0; i < length4; i++)
        {
            final int i4 = offset + i * 4;
            int k = (buffer.getByte(i4 + 0) & 0xff) +
                    ((buffer.getByte(i4 + 1) & 0xff) << 8) +
                    ((buffer.getByte(i4 + 2) & 0xff) << 16) +
                    ((buffer.getByte(i4 + 3) & 0xff) << 24);
            k *= m;
            k ^= k >>> r;
            k *= m;
            h *= m;
            h ^= k;
        }

        final int remaining = length - 4 * length4;
        if (remaining == 3)
        {
            h ^= (buffer.getByte(offset + (length & ~3) + 2) & 0xff) << 16;
        }
        if (remaining >= 2)
        {
            h ^= (buffer.getByte(offset + (length & ~3) + 1) & 0xff) << 8;
        }
        if (remaining >= 1)
        {
            h ^= buffer.getByte(offset + (length & ~3)) & 0xff;
            h *= m;
        }

        h ^= h >>> 13;
        h *= m;
        h ^= h >>> 15;
        return h;
    }

    private static final class KafkaMergedFilter
    {
        private final List<KafkaMergedCondition> conditions;

        private KafkaMergedFilter(
            List<KafkaMergedCondition> conditions)
        {
            this.conditions = conditions;
        }

        @Override
        public int hashCode()
        {
            return conditions.hashCode();
        }

        @Override
        public boolean equals(
            Object obj)
        {
            if (this == obj)
            {
                return true;
            }

            if (!(obj instanceof KafkaMergedFilter))
            {
                return false;
            }

            KafkaMergedFilter that = (KafkaMergedFilter) obj;
            return Objects.equals(this.conditions, that.conditions);
        }
    }

    private abstract static class KafkaMergedCondition
    {
        private static final class Key extends KafkaMergedCondition
        {
            private final DirectBufferEx value;

            private Key(
                DirectBufferEx value)
            {
                this.value = value;
            }

            @Override
            protected void set(
                KafkaConditionFW.Builder condition)
            {
                condition.key(this::set);
            }

            private void set(
                KafkaKeyFW.Builder key)
            {
                if (value == null)
                {
                    key.length(-1).value((OctetsFW) null);
                }
                else
                {
                    key.length(value.capacity()).value(value, 0, value.capacity());
                }
            }

            @Override
            public int hashCode()
            {
                return Objects.hash(value);
            }

            @Override
            public boolean equals(Object obj)
            {
                if (this == obj)
                {
                    return true;
                }

                if (!(obj instanceof Key))
                {
                    return false;
                }

                Key that = (Key) obj;
                return Objects.equals(this.value, that.value);
            }
        }

        private static final class Header extends KafkaMergedCondition
        {
            private final DirectBufferEx name;
            private final DirectBufferEx value;

            private Header(
                DirectBufferEx name,
                DirectBufferEx value)
            {
                this.name = name;
                this.value = value;
            }

            @Override
            protected void set(
                KafkaConditionFW.Builder condition)
            {
                condition.header(this::set);
            }

            private void set(
                KafkaHeaderFW.Builder header)
            {
                if (name == null)
                {
                    header.nameLen(-1).name((OctetsFW) null);
                }
                else
                {
                    header.nameLen(name.capacity()).name(name, 0, name.capacity());
                }

                if (value == null)
                {
                    header.valueLen(-1).value((OctetsFW) null);
                }
                else
                {
                    header.valueLen(value.capacity()).value(value, 0, value.capacity());
                }
            }

            @Override
            public int hashCode()
            {
                return Objects.hash(name, value);
            }

            @Override
            public boolean equals(
                Object o)
            {
                if (this == o)
                {
                    return true;
                }

                if (!(o instanceof Header))
                {
                    return false;
                }

                final Header that = (Header) o;
                return Objects.equals(this.name, that.name) &&
                       Objects.equals(this.value, that.value);
            }
        }

        private static final class Headers extends KafkaMergedCondition
        {
            private final DirectBufferEx name;
            private final DirectBufferEx values;

            private final Array32FW<KafkaValueMatchFW> valuesRO = new Array32FW<>(new KafkaValueMatchFW());

            private Headers(
                DirectBufferEx name,
                DirectBufferEx values)
            {
                this.name = name;
                this.values = values;
            }

            @Override
            protected void set(
                KafkaConditionFW.Builder condition)
            {
                condition.headers(this::set);
            }

            private void set(
                KafkaHeadersFW.Builder headers)
            {
                if (name == null)
                {
                    headers.nameLen(-1).name((OctetsFW) null);
                }
                else
                {
                    headers.nameLen(name.capacity()).name(name, 0, name.capacity());
                }

                if (values == null)
                {
                    headers.values(v -> {});
                }
                else
                {
                    Array32FW<KafkaValueMatchFW> values = valuesRO.wrap(this.values, 0, this.values.capacity());
                    headers.values(values);
                }
            }

            @Override
            public int hashCode()
            {
                return Objects.hash(name, values);
            }

            @Override
            public boolean equals(
                Object o)
            {
                if (this == o)
                {
                    return true;
                }

                if (!(o instanceof Headers))
                {
                    return false;
                }

                final Headers that = (Headers) o;
                return Objects.equals(this.name, that.name) &&
                       Objects.equals(this.values, that.values);
            }
        }

        private static final class Not extends KafkaMergedCondition
        {
            private final KafkaMergedCondition nested;

            private Not(
                KafkaMergedCondition nested)
            {
                this.nested = nested;
            }

            @Override
            protected void set(
                KafkaConditionFW.Builder condition)
            {
                condition.not(this::set);
            }

            private void set(
                KafkaNotFW.Builder not)
            {
                not.condition(nested::set);
            }

            @Override
            public int hashCode()
            {
                return Objects.hash(nested);
            }

            @Override
            public boolean equals(
                Object o)
            {
                if (this == o)
                {
                    return false;
                }

                if (!(o instanceof Not))
                {
                    return false;
                }

                final Not that = (Not) o;
                return Objects.equals(this.nested, that.nested);
            }
        }

        protected abstract void set(KafkaConditionFW.Builder builder);
    }

    private MessageConsumer newStream(
        MessageConsumer sender,
        long originId,
        long routedId,
        long streamId,
        long sequence,
        long acknowledge,
        int state,
        int maximum,
        long traceId,
        long authorization,
        long affinity,
        Consumer<OctetsFW.Builder> extension)
    {
        final BeginFW begin = beginRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                .originId(originId)
                .routedId(routedId)
                .streamId(streamId)
                .sequence(sequence)
                .acknowledge(acknowledge)
                .state(state)
                .maximum(maximum)
                .traceId(traceId)
                .authorization(authorization)
                .affinity(affinity)
                .extension(extension)
                .build();

        final MessageConsumer receiver =
                streamFactory.newStream(begin.typeId(), begin.buffer(), begin.offset(), begin.sizeof(), sender);

        receiver.accept(begin.typeId(), begin.buffer(), begin.offset(), begin.sizeof());

        return receiver;
    }

    private void doBegin(
        MessageConsumer receiver,
        long originId,
        long routedId,
        long streamId,
        long sequence,
        long acknowledge,
        int state,
        int maximum,
        long traceId,
        long authorization,
        long affinity,
        Flyweight.Builder.Visitor extension)
    {
        final BeginFW begin = beginRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                .originId(originId)
                .routedId(routedId)
                .streamId(streamId)
                .sequence(sequence)
                .acknowledge(acknowledge)
                .state(state)
                .maximum(maximum)
                .traceId(traceId)
                .authorization(authorization)
                .affinity(affinity)
                .extension(b -> b.set(extension))
                .build();

        receiver.accept(begin.typeId(), begin.buffer(), begin.offset(), begin.sizeof());
    }

    private void doBegin(
        MessageConsumer receiver,
        long originId,
        long routedId,
        long streamId,
        long sequence,
        long acknowledge,
        int state,
        int maximum,
        long traceId,
        long authorization,
        long affinity,
        Consumer<OctetsFW.Builder> extension)
    {
        final BeginFW begin = beginRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                .originId(originId)
                .routedId(routedId)
                .streamId(streamId)
                .sequence(sequence)
                .acknowledge(acknowledge)
                .state(state)
                .maximum(maximum)
                .traceId(traceId)
                .authorization(authorization)
                .affinity(affinity)
                .extension(extension)
                .build();

        receiver.accept(begin.typeId(), begin.buffer(), begin.offset(), begin.sizeof());
    }

    private void doData(
        MessageConsumer receiver,
        long originId,
        long routedId,
        long streamId,
        long sequence,
        long acknowledge,
        int state,
        int maximum,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        int flags,
        OctetsFW payload,
        Flyweight extension)
    {
        final DataFW data = dataRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                .originId(originId)
                .routedId(routedId)
                .streamId(streamId)
                .sequence(sequence)
                .acknowledge(acknowledge)
                .state(state)
                .maximum(maximum)
                .traceId(traceId)
                .authorization(authorization)
                .flags(flags)
                .budgetId(budgetId)
                .reserved(reserved)
                .payload(payload)
                .extension(extension.buffer(), extension.offset(), extension.sizeof())
                .build();

        receiver.accept(data.typeId(), data.buffer(), data.offset(), data.sizeof());
    }

    private void doEnd(
        MessageConsumer receiver,
        long originId,
        long routedId,
        long streamId,
        long sequence,
        long acknowledge,
        int state,
        int maximum,
        long traceId,
        long authorization,
        Consumer<OctetsFW.Builder> extension)
    {
        final EndFW end = endRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                .originId(originId)
                .routedId(routedId)
                .streamId(streamId)
                .sequence(sequence)
                .acknowledge(acknowledge)
                .state(state)
                .maximum(maximum)
                .traceId(traceId)
                .authorization(authorization)
                .extension(extension)
                .build();

        receiver.accept(end.typeId(), end.buffer(), end.offset(), end.sizeof());
    }

    private void doFlush(
        MessageConsumer receiver,
        long originId,
        long routedId,
        long streamId,
        long sequence,
        long acknowledge,
        int state,
        int maximum,
        long traceId,
        long authorization,
        int reserved,
        Flyweight extension)
    {
        final FlushFW flush = flushRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                .originId(originId)
                .routedId(routedId)
                .streamId(streamId)
                .sequence(sequence)
                .acknowledge(acknowledge)
                .state(state)
                .maximum(maximum)
                .traceId(traceId)
                .authorization(authorization)
                .budgetId(0L)
                .reserved(reserved)
                .extension(extension.buffer(), extension.offset(), extension.sizeof())
                .build();

        receiver.accept(flush.typeId(), flush.buffer(), flush.offset(), flush.sizeof());
    }

    private void doAbort(
        MessageConsumer receiver,
        long originId,
        long routedId,
        long streamId,
        long sequence,
        long acknowledge,
        int state,
        int maximum,
        long traceId,
        long authorization,
        Consumer<OctetsFW.Builder> extension)
    {
        final AbortFW abort = abortRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                .originId(originId)
                .routedId(routedId)
                .streamId(streamId)
                .sequence(sequence)
                .acknowledge(acknowledge)
                .state(state)
                .maximum(maximum)
                .traceId(traceId)
                .authorization(authorization)
                .extension(extension)
                .build();

        receiver.accept(abort.typeId(), abort.buffer(), abort.offset(), abort.sizeof());
    }

    private void doWindow(
        MessageConsumer sender,
        long originId,
        long routedId,
        long streamId,
        long sequence,
        long acknowledge,
        int state,
        int maximum,
        long traceId,
        long authorization,
        long budgetId,
        int padding,
        int minimum)
    {
        final WindowFW window = windowRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                .originId(originId)
                .routedId(routedId)
                .streamId(streamId)
                .sequence(sequence)
                .acknowledge(acknowledge)
                .state(state)
                .maximum(maximum)
                .traceId(traceId)
                .authorization(authorization)
                .budgetId(budgetId)
                .padding(padding)
                .minimum(minimum)
                .build();

        sender.accept(window.typeId(), window.buffer(), window.offset(), window.sizeof());
    }

    private void doReset(
        MessageConsumer sender,
        long originId,
        long routedId,
        long streamId,
        long sequence,
        long acknowledge,
        int state,
        int maximum,
        long traceId,
        long authorization,
        Consumer<OctetsFW.Builder> extension)
    {
        final ResetFW reset = resetRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                .originId(originId)
                .routedId(routedId)
                .streamId(streamId)
                .sequence(sequence)
                .acknowledge(acknowledge)
                .state(state)
                .maximum(maximum)
                .traceId(traceId)
                .authorization(authorization)
                .extension(extension)
                .build();

        sender.accept(reset.typeId(), reset.buffer(), reset.offset(), reset.sizeof());
    }

    private static boolean hasFetchCapability(
        KafkaCapabilities capabilities)
    {
        return (capabilities.value() & FETCH_ONLY.value()) != 0;
    }

    private static boolean hasProduceCapability(
        KafkaCapabilities capabilities)
    {
        return (capabilities.value() & PRODUCE_ONLY.value()) != 0;
    }

    private final class KafkaMergedStream
    {
        private final MessageConsumer sender;
        private final long originId;
        private final long routedId;
        private final long initialId;
        private final long replyId;
        private final long affinity;
        private final long authorization;
        private final String topic;
        private final long resolvedId;
        private final KafkaUnmergedDescribeStream describeStream;
        private final KafkaUnmergedMetaStream metaStream;
        private final List<KafkaUnmergedFetchStream> fetchStreams;
        private final List<KafkaUnmergedProduceStream> produceStreams;
        private final Int2ObjectHashMap<String> consumers;
        private final Int2ObjectHashMap<KafkaPartitionOffset> offsetsByPartitionId;
        private final Int2IntHashMap leadersByAssignedId;
        private final Int2IntHashMap leadersByPartitionId;
        private final Long2LongHashMap latestOffsetByPartitionId;
        private final Long2LongHashMap stableOffsetByPartitionId;
        private final Long2LongHashMap nextOffsetsById;
        private final Long2LongHashMap initialLatestOffsetsById;
        private final Long2LongHashMap initialStableOffsetsById;
        private final long defaultOffset;
        private final KafkaIsolation isolation;
        private final KafkaDeltaType deltaType;
        private final KafkaAckMode ackMode;

        private int dataDeferred;
        private long dataTimestamp;
        private long dataFilters;
        private int dataPartitionId;
        private long dataPartitionOffset;
        private long dataLatestOffset;
        private KafkaKeyFW dataKey;
        private KafkaDeltaFW dataDelta;
        private Array32FW<KafkaHeaderFW> dataHeaders;
        private Array32FW.Builder<KafkaOffsetFW.Builder, KafkaOffsetFW> dataProgressBuilder;
        private int dataProgressPartitionId;
        private long dataProgressOffset;

        private final Consumer<KafkaOffsetFW.Builder> dataPartitionWriter = this::writeDataPartition;
        private final LongLongConsumer dataProgressCopier = this::copyDataProgress;
        private final Consumer<KafkaOffsetFW.Builder> dataProgressWriter = this::writeDataProgress;
        private final Consumer<Array32FW.Builder<KafkaOffsetFW.Builder, KafkaOffsetFW>> dataProgressesWriter =
            this::writeDataProgresses;
        private final Consumer<KafkaMergedFetchDataExFW.Builder> dataFetchWriter = this::writeDataFetch;
        private final Consumer<KafkaMergedDataExFW.Builder> dataMergedWriter = m -> m.fetch(dataFetchWriter);
        private final Object2ObjectHashMap<String16FW, String> configs;

        private KafkaOffsetType maximumOffset;
        private List<KafkaMergedFilter> filters;
        private KafkaEvaluation evaluation;

        private int state;
        private KafkaCapabilities capabilities;

        private long initialSeq;
        private long initialAck;
        private int initialMax;

        private long replySeq;
        private long replyAck;
        private int replyMax;
        private int replyMin;
        private int replyPad;
        private long replyBudgetId;

        private int nextNullKeyHashData;
        private int nextNullKeyHashFlush;
        private int fetchStreamIndex;
        private long mergedReplyBudgetId = NO_BUDGET_ID;

        private KafkaUnmergedConsumerStream consumerStream;
        private KafkaUnmergedOffsetFetchStream offsetFetchStream;
        private KafkaUnmergedProduceStream producer;
        private String groupId;
        private String consumerId;
        private int timeout;

        KafkaMergedStream(
            MessageConsumer sender,
            long originId,
            long routedId,
            long initialId,
            long affinity,
            long authorization,
            String topic,
            long resolvedId,
            KafkaCapabilities capabilities,
            Long2LongHashMap initialOffsetsById,
            long defaultOffset,
            KafkaIsolation isolation,
            KafkaDeltaType deltaType,
            KafkaAckMode ackMode)
        {
            this.sender = sender;
            this.originId = originId;
            this.routedId = routedId;
            this.initialId = initialId;
            this.replyId = supplyReplyId.applyAsLong(initialId);
            this.affinity = affinity;
            this.authorization = authorization;
            this.topic = topic;
            this.resolvedId = resolvedId;
            this.capabilities = capabilities;
            this.describeStream = new KafkaUnmergedDescribeStream(this);
            this.metaStream = new KafkaUnmergedMetaStream(this);
            this.fetchStreams = new ArrayList<>();
            this.produceStreams = new ArrayList<>();
            this.consumers = new Int2ObjectHashMap<>();
            this.offsetsByPartitionId = new Int2ObjectHashMap<>();
            this.leadersByPartitionId = new Int2IntHashMap(-1);
            this.leadersByAssignedId = new Int2IntHashMap(-1);
            this.latestOffsetByPartitionId = new Long2LongHashMap(-3);
            this.stableOffsetByPartitionId = new Long2LongHashMap(-3);
            this.nextOffsetsById = initialOffsetsById;
            this.initialLatestOffsetsById = new Long2LongHashMap(-3);
            this.initialStableOffsetsById = new Long2LongHashMap(-3);
            this.defaultOffset = defaultOffset;
            this.isolation = isolation;
            this.deltaType = deltaType;
            this.ackMode = ackMode;
            this.configs = new Object2ObjectHashMap<>();
        }

        private void onMergedMessage(
            int msgTypeId,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            switch (msgTypeId)
            {
            case BeginFW.TYPE_ID:
                final BeginFW begin = beginRO.wrap(buffer, index, index + length);
                onMergedInitialBegin(begin);
                break;
            case DataFW.TYPE_ID:
                final DataFW data = dataRO.wrap(buffer, index, index + length);
                onMergedInitialData(data);
                break;
            case EndFW.TYPE_ID:
                final EndFW end = endRO.wrap(buffer, index, index + length);
                onMergedInitialEnd(end);
                break;
            case AbortFW.TYPE_ID:
                final AbortFW abort = abortRO.wrap(buffer, index, index + length);
                onMergedInitialAbort(abort);
                break;
            case FlushFW.TYPE_ID:
                final FlushFW flush = flushRO.wrap(buffer, index, index + length);
                onMergedInitialFlush(flush);
                break;
            case WindowFW.TYPE_ID:
                final WindowFW window = windowRO.wrap(buffer, index, index + length);
                onMergedReplyWindow(window);
                break;
            case ResetFW.TYPE_ID:
                final ResetFW reset = resetRO.wrap(buffer, index, index + length);
                onMergedReplyReset(reset);
                break;
            default:
                break;
            }
        }

        private void onMergedInitialBegin(
            BeginFW begin)
        {
            final long sequence = begin.sequence();
            final long acknowledge = begin.acknowledge();
            final long traceId = begin.traceId();

            assert acknowledge == sequence;
            assert sequence >= initialSeq;

            initialSeq = sequence;
            initialAck = acknowledge;

            assert state == 0;
            state = StreamState.openingInitial(state);

            final OctetsFW extension = begin.extension();
            final DirectBufferEx buffer = extension.buffer();
            final int offset = extension.offset();
            final int limit = extension.limit();

            final KafkaBeginExFW beginEx = kafkaBeginExRO.wrap(buffer, offset, limit);
            final KafkaMergedBeginExFW mergedBeginEx = beginEx.merged();
            final Array32FW<KafkaFilterFW> filters = mergedBeginEx.filters();

            this.maximumOffset = asMaximumOffset(mergedBeginEx.partitions());
            this.filters = asMergedFilters(filters);
            this.evaluation = mergedBeginEx.evaluation().get();
            this.groupId = mergedBeginEx.groupId().asString();
            this.consumerId = mergedBeginEx.consumerId().asString();
            this.timeout = mergedBeginEx.timeout();

            if (groupId != null && !groupId.isEmpty())
            {
                this.consumerStream = new KafkaUnmergedConsumerStream(this);

                if (hasFetchCapability(capabilities))
                {
                    this.offsetFetchStream = new KafkaUnmergedOffsetFetchStream(this);
                }
            }

            describeStream.doDescribeInitialBegin(traceId);
        }

        private void onMergedInitialData(
            DataFW data)
        {
            final long sequence = data.sequence();
            final long acknowledge = data.acknowledge();
            final long traceId = data.traceId();
            final long budgetId = data.budgetId();
            final int reserved = data.reserved();

            assert acknowledge <= sequence;
            assert sequence >= initialSeq;

            initialSeq = sequence + reserved;

            assert initialAck <= initialSeq;

            if (initialSeq > initialAck + initialMax)
            {
                creditDropped(traceId, data);
                doMergedCleanup(traceId);
            }
            else if (StreamState.initialClosing(state))
            {
                creditDropped(traceId, data);
            }
            else
            {
                assert hasProduceCapability(capabilities);

                final int flags = data.flags();
                final OctetsFW payload = data.payload();
                final OctetsFW extension = data.extension();
                MutableReference<String> consumerId = new MutableReference<>();

                if (producer == null)
                {
                    assert hasInit(flags);

                    final ExtensionFW dataEx = extension.get(extensionRO::tryWrap);
                    final KafkaDataExFW kafkaDataEx = dataEx != null && dataEx.typeId() == kafkaTypeId ?
                            extension.get(kafkaDataExRO::tryWrap) : null;

                    assert kafkaDataEx != null;
                    assert kafkaDataEx.kind() == KafkaDataExFW.KIND_MERGED;
                    KafkaMergedProduceDataExFW kafkaMergedProduceDataEx = kafkaDataEx.merged().produce();
                    final KafkaKeyFW key = kafkaMergedProduceDataEx.key();
                    final KafkaKeyFW hashKey = kafkaMergedProduceDataEx.hashKey();
                    final KafkaOffsetFW partition = kafkaMergedProduceDataEx.partition();
                    final int partitionId = partition.partitionId();
                    final int nextPartitionId = partitionId == DYNAMIC_PARTITION ? nextPartitionData(hashKey, key) : partitionId;

                    final KafkaUnmergedProduceStream newProducer = findProducePartitionLeader(nextPartitionId);
                    this.producer = newProducer;

                    if (this.producer == null)
                    {
                        consumerId.set(consumers.get(nextPartitionId));
                    }
                }

                if (this.producer != null)
                {
                    producer.doProduceInitialData(traceId, reserved, flags, budgetId, payload, extension);

                    if (hasFin(flags))
                    {
                        this.producer = null;
                    }
                }
                else
                {
                    creditDropped(traceId, data);
                    doMergedInitialResetIfNecessary(traceId, ex -> ex.set((b, o, l) -> kafkaResetExRW.wrap(b, o, l)
                        .typeId(kafkaTypeId)
                        .error(0)
                        .consumerId(consumerId.get())
                        .build()
                        .sizeof()));
                }
            }
        }

        private void creditDropped(
            long traceId,
            DataFW data)
        {
            if (produceBudget != null && data.budgetId() == produceBudget.budgetId() && hasInit(data.flags()))
            {
                final ExtensionFW dataEx = data.extension().get(extensionRO::tryWrap);
                final KafkaDataExFW kafkaDataEx = dataEx != null && dataEx.typeId() == kafkaTypeId
                    ? data.extension().get(kafkaDataExRO::tryWrap)
                    : null;
                final int deferred = kafkaDataEx != null && kafkaDataEx.kind() == KafkaDataExFW.KIND_MERGED
                    ? kafkaDataEx.merged().produce().deferred()
                    : 0;

                produceBudget.credit(traceId, data.reserved() + deferred);
            }
        }

        private KafkaOffsetType asMaximumOffset(
            Array32FW<KafkaOffsetFW> partitions)
        {
            return partitions.isEmpty() ||
                   partitions.anyMatch(p -> p.latestOffset() != HISTORICAL.value()) ? LIVE : HISTORICAL;
        }

        private int nextPartitionData(
            KafkaKeyFW hashKey,
            KafkaKeyFW key)
        {
            final int partitionCount = leadersByPartitionId.size();
            final int keyHash = hashKey.length() != -1 ? defaultKeyHash(hashKey) :
                key.length() != -1 ? defaultKeyHash(key) :
                    nextNullKeyHashData++;
            final int partitionId = partitionCount > 0 ? (0x7fff_ffff & keyHash) % partitionCount : 0;

            return partitionId;
        }

        private int nextPartitionFlush(
            KafkaKeyFW key)
        {
            final int partitionCount = leadersByPartitionId.size();
            final int keyHash = key.length() != -1 ? defaultKeyHash(key) : nextNullKeyHashFlush++;
            final int partitionId = partitionCount > 0 ? (0x7fff_ffff & keyHash) % partitionCount : 0;

            return partitionId;
        }

        private void onMergedInitialEnd(
            EndFW end)
        {
            final long traceId = end.traceId();

            assert !StreamState.initialClosed(state);
            state = StreamState.closeInitial(state);

            describeStream.doDescribeInitialEndIfNecessary(traceId);
            metaStream.doMetaInitialEndIfNecessary(traceId);
            fetchStreams.forEach(f -> f.onMergedInitialEnd(traceId));
            produceStreams.forEach(f -> f.doProduceInitialEndIfNecessary(traceId));

            if (consumerStream != null)
            {
                consumerStream.doConsumerInitialEndIfNecessary(traceId);
            }

            if (offsetFetchStream != null)
            {
                offsetFetchStream.doOffsetFetchInitialEndIfNecessary(traceId);
            }

            if (fetchStreams.isEmpty())
            {
                doMergedReplyEndIfNecessary(traceId);
            }
        }

        private void onMergedInitialAbort(
            AbortFW abort)
        {
            final long traceId = abort.traceId();

            assert !StreamState.initialClosed(state);
            state = StreamState.closeInitial(state);

            describeStream.doDescribeInitialAbortIfNecessary(traceId);
            metaStream.doMetaInitialAbortIfNecessary(traceId);
            fetchStreams.forEach(f -> f.onMergedInitialAbort(traceId));
            produceStreams.forEach(f -> f.doProduceInitialAbortIfNecessary(traceId));

            if (consumerStream != null)
            {
                consumerStream.doConsumerInitialAbortIfNecessary(traceId);
            }

            if (offsetFetchStream != null)
            {
                offsetFetchStream.doOffsetFetchInitialAbortIfNecessary(traceId);
            }

            if (fetchStreams.isEmpty())
            {
                doMergedReplyAbortIfNecessary(traceId);
            }
        }

        private void onMergedInitialFlush(
            FlushFW flush)
        {
            final long traceId = flush.traceId();
            final long sequence = flush.sequence();
            final OctetsFW extension = flush.extension();
            final int reserved = flush.reserved();
            final ExtensionFW flushEx = extension.get(extensionRO::tryWrap);

            final KafkaFlushExFW kafkaFlushEx = flushEx != null && flushEx.typeId() == kafkaTypeId ?
                    extension.get(kafkaFlushExRO::tryWrap) : null;

            assert kafkaFlushEx != null;
            assert kafkaFlushEx.kind() == KafkaFlushExFW.KIND_MERGED;

            final KafkaMergedFlushExFW kafkaMergedFlushEx = kafkaFlushEx.merged();

            switch (kafkaMergedFlushEx.kind())
            {
            case KafkaMergedFlushExFW.KIND_PRODUCE:
                onMergedProduceFlush(kafkaMergedFlushEx, traceId);
                break;
            case KafkaMergedFlushExFW.KIND_FETCH:
                onMergedFetchFlush(kafkaMergedFlushEx, traceId, sequence, reserved);
                break;
            case KafkaMergedFlushExFW.KIND_CONSUMER:
                onMergedConsumerFlush(kafkaMergedFlushEx, traceId);
                break;
            }
        }

        private void onMergedProduceFlush(
            KafkaMergedFlushExFW kafkaMergedFlushEx,
            long traceId)
        {
            final KafkaMergedProduceFlushExFW produce = kafkaMergedFlushEx.produce();
            final KafkaKeyFW hashKey = produce.hashKey();

            final int partitionId = nextPartitionData(hashKey, EMPTY_KEY);

            doMergedProduceReplyFlush(traceId, partitionId, -1L, -1L);
        }

        private void onMergedFetchFlush(
            KafkaMergedFlushExFW kafkaMergedFlushEx,
            long traceId,
            long sequence,
            int reserved)
        {
            final KafkaCapabilities newCapabilities = kafkaMergedFlushEx.fetch().capabilities().get();
            final Array32FW<KafkaFilterFW> filters = kafkaMergedFlushEx.fetch().filters();
            final List<KafkaMergedFilter> newFilters = asMergedFilters(filters);

            if (capabilities != newCapabilities)
            {
                this.maximumOffset = asMaximumOffset(kafkaMergedFlushEx.fetch().progress());

                if (hasFetchCapability(newCapabilities) && !hasFetchCapability(capabilities))
                {
                    final Long2LongHashMap initialOffsetsById = new Long2LongHashMap(-3L);
                    kafkaMergedFlushEx.fetch().progress().forEach(p ->
                    {
                        final long partitionId = p.partitionId();
                        if (partitionId >= 0L)
                        {
                            final long partitionOffset = p.partitionOffset();
                            initialOffsetsById.put(partitionId, partitionOffset);
                        }
                    });

                    nextOffsetsById.clear();
                    nextOffsetsById.putAll(initialOffsetsById);
                }

                this.capabilities = newCapabilities;
                this.filters = newFilters;

                doFetchPartitionsIfNecessary(traceId);
                doProducePartitionsIfNecessary(traceId);
            }
            else
            {
                if (hasProduceCapability(capabilities))
                {
                    final KafkaOffsetFW partition = kafkaMergedFlushEx.fetch().partition();
                    final KafkaKeyFW key = kafkaMergedFlushEx.fetch().key();
                    if (partition != null)
                    {
                        final int partitionId = partition.partitionId();
                        final int nextPartitionId = partitionId == DYNAMIC_PARTITION ? nextPartitionFlush(key) : partitionId;

                        final KafkaUnmergedProduceStream producer = findProducePartitionLeader(nextPartitionId);
                        assert producer != null;

                        initialSeq = sequence + reserved;
                        assert initialAck <= initialSeq;

                        producer.doProduceInitialFlush(traceId, reserved, kafkaMergedFlushEx);
                    }
                }
            }

            if (hasFetchCapability(capabilities) && !newFilters.equals(this.filters))
            {
                this.filters = newFilters;
                final int partitionCount = leadersByAssignedId.size();
                for (int partitionId = 0; partitionId < partitionCount; partitionId++)
                {
                    doFetchInitialFlush(traceId, partitionId);
                }
            }
        }

        private void onMergedConsumerFlush(
            KafkaMergedFlushExFW kafkaMergedFlushEx,
            long traceId)
        {
            consumerStream.doConsumerInitialFlush(traceId, kafkaMergedFlushEx.consumer());
        }

        private void onMergedReplyWindow(
            WindowFW window)
        {
            final long sequence = window.sequence();
            final long acknowledge = window.acknowledge();
            final int maximum = window.maximum();
            final long traceId = window.traceId();
            final long budgetId = window.budgetId();
            final int padding = window.padding();
            final int minimum = window.minimum();

            assert acknowledge <= sequence;
            assert sequence <= replySeq;
            assert acknowledge >= replyAck;
            assert maximum >= replyMax;

            final int credit = (int)(acknowledge - replyAck) + (maximum - replyMax);
            assert credit >= 0;

            this.replyAck = acknowledge;
            this.replyMax = maximum;
            this.replyMin = minimum;
            this.replyPad = padding;
            this.replyBudgetId = budgetId;

            assert replyAck <= replySeq;

            if (StreamState.replyOpening(state))
            {
                state = StreamState.openReply(state);
                if (mergedReplyBudgetId == NO_BUDGET_ID)
                {
                    mergedReplyBudgetId = creditor.acquire(replyId, budgetId);
                }
            }

            if (mergedReplyBudgetId != NO_BUDGET_ID)
            {
                creditor.credit(traceId, mergedReplyBudgetId, credit);
            }

            doUnmergedFetchReplyWindowsIfNecessary(traceId);
        }

        private void doUnmergedFetchReplyWindowsIfNecessary(
            long traceId)
        {
            if (StreamState.replyOpened(state))
            {
                final int fetchStreamCount = fetchStreams.size();
                if (fetchStreamIndex >= fetchStreamCount)
                {
                    fetchStreamIndex = 0;
                }

                for (int index = fetchStreamIndex; index < fetchStreamCount; index++)
                {
                    final KafkaUnmergedFetchStream fetchStream = fetchStreams.get(index);
                    fetchStream.doFetchReplyWindowIfNecessary(traceId);
                }

                for (int index = 0; index < fetchStreamIndex; index++)
                {
                    final KafkaUnmergedFetchStream fetchStream = fetchStreams.get(index);
                    fetchStream.doFetchReplyWindowIfNecessary(traceId);
                }

                fetchStreamIndex++;
            }
        }

        private void onMergedReplyReset(
            ResetFW reset)
        {
            final long traceId = reset.traceId();

            state = StreamState.closeReply(state);
            nextOffsetsById.clear();

            describeStream.doDescribeReplyResetIfNecessary(traceId);
            metaStream.doMetaReplyResetIfNecessary(traceId);
            fetchStreams.forEach(f -> f.onMergedReplyReset(traceId));
            produceStreams.forEach(f -> f.doProduceReplyResetIfNecessary(traceId));

            if (consumerStream != null)
            {
                consumerStream.doConsumerReplyResetIfNecessary(traceId);
            }

            if (offsetFetchStream != null)
            {
                offsetFetchStream.doOffsetFetchReplyResetIfNecessary(traceId);
            }

            if (fetchStreams.isEmpty())
            {
                doMergedInitialResetIfNecessary(traceId, EMPTY_EXTENSION);
            }
        }

        private void doMergedReplyBeginIfNecessary(
            long traceId)
        {
            if (!StreamState.replyOpening(state))
            {
                doMergedReplyBegin(traceId);
            }
        }

        private void doMergedReplyBegin(
            long traceId)
        {
            assert !StreamState.replyOpening(state);
            state = StreamState.openingReply(state);

            final int replyBudget = replyMax - (int)(replySeq - replyAck);
            if (!StreamState.replyOpened(state) && replyBudget > 0)
            {
                state = StreamState.openReply(state);
                if (mergedReplyBudgetId == NO_BUDGET_ID)
                {
                    mergedReplyBudgetId = creditor.acquire(replyId, replyBudgetId);
                    creditor.credit(traceId, mergedReplyBudgetId, replyBudget);
                }
            }

            if (capabilities == FETCH_ONLY)
            {
                doBegin(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                        traceId, authorization, affinity, beginExToKafka(beginExToKafkaMergedFetchOnly()));
            }
            else if (capabilities == PRODUCE_ONLY)
            {
                doBegin(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, authorization, affinity, beginExToKafka(beginExToKafkaMergedProduceOnly()));
            }
            else
            {
                doBegin(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, authorization, affinity, beginExToKafka(beginExToKafkaMergedProduceAndFetch()));
            }

            doUnmergedFetchReplyWindowsIfNecessary(traceId);
        }

        private Flyweight.Builder.Visitor beginExToKafka(
            Consumer<KafkaMergedBeginExFW.Builder>  beginExToKafkaMerged)
        {
            return (buffer, offset, maxLimit) ->
                kafkaBeginExRW.wrap(buffer, offset, maxLimit)
                              .typeId(kafkaTypeId)
                              .merged(beginExToKafkaMerged)
                              .build()
                              .limit() - offset;
        }

        private Consumer<KafkaMergedBeginExFW.Builder> beginExToKafkaMergedFetchOnly()
        {
            return builder ->
            {
                builder.capabilities(c -> c.set(FETCH_ONLY)).topic(topic);
                latestOffsetByPartitionId.longForEach((k, v) ->
                {
                    partitionOffsetRW.value = 0;
                    metadataRW.setLength(0);
                    if (!offsetsByPartitionId.isEmpty())
                    {
                        final KafkaPartitionOffset kafkaPartitionOffset = offsetsByPartitionId.get((int) k);
                        partitionOffsetRW.value = kafkaPartitionOffset.partitionOffset;
                        metadataRW.append(kafkaPartitionOffset.metadata);
                    }

                    builder
                        .partitionsItem(i -> i
                            .partitionId((int) k)
                            .partitionOffset(partitionOffsetRW.value)
                            .stableOffset(stableOffsetByPartitionId.get(k))
                            .latestOffset(v)
                            .metadata(metadataRW.length() > 0 ? metadataRW.toString() : null));
                });
                String cleanupPolicy = configs.get(CONFIG_NAME_CLEANUP_POLICY);
                if (cleanupPolicy != null)
                {
                    builder.configsItem(c ->
                        c.name(CONFIG_NAME_CLEANUP_POLICY)
                            .value(cleanupPolicy));
                }
            };
        }

        private Consumer<KafkaMergedBeginExFW.Builder> beginExToKafkaMergedProduceOnly()
        {
            return builder ->
            {
                builder.capabilities(c -> c.set(PRODUCE_ONLY)).topic(topic);
                leadersByPartitionId.intForEach((k, v) -> builder.partitionsItem(i -> i.partitionId(k)));
                String cleanupPolicy = configs.get(CONFIG_NAME_CLEANUP_POLICY);
                if (cleanupPolicy != null)
                {
                    builder.configsItem(c ->
                        c.name(CONFIG_NAME_CLEANUP_POLICY)
                            .value(cleanupPolicy));
                }
            };
        }

        private Consumer<KafkaMergedBeginExFW.Builder> beginExToKafkaMergedProduceAndFetch()
        {
            return builder ->
            {
                builder.capabilities(c -> c.set(PRODUCE_AND_FETCH))
                    .topic(topic);
                String cleanupPolicy = configs.get(CONFIG_NAME_CLEANUP_POLICY);
                if (cleanupPolicy != null)
                {
                    builder.configsItem(c ->
                        c.name(CONFIG_NAME_CLEANUP_POLICY)
                            .value(cleanupPolicy));
                }
            };
        }

        private void doMergedReplyData(
            long traceId,
            int flags,
            int reserved,
            OctetsFW payload,
            KafkaDataExFW kafkaDataEx)
        {
            Flyweight newKafkaDataEx = EMPTY_OCTETS;

            if (flags != NONE)
            {
                assert kafkaDataEx != null;

                final KafkaFetchDataExFW kafkaFetchDataEx = kafkaDataEx.fetch();
                final KafkaOffsetFW partition = kafkaFetchDataEx.partition();
                final int partitionId = partition.partitionId();
                final long partitionOffset = partition.partitionOffset();

                dataPartitionId = partitionId;
                dataPartitionOffset = partitionOffset;
                dataLatestOffset = partition.latestOffset();
                dataDeferred = kafkaFetchDataEx.deferred();
                dataTimestamp = kafkaFetchDataEx.timestamp();
                dataKey = kafkaFetchDataEx.key();
                dataHeaders = kafkaFetchDataEx.headers();
                dataDelta = kafkaFetchDataEx.delta();
                dataFilters = kafkaFetchDataEx.filters();

                nextOffsetsById.put(partitionId, partitionOffset + 1);

                newKafkaDataEx = kafkaDataExRW.wrap(extBuffer, 0, extBuffer.capacity())
                     .typeId(kafkaTypeId)
                     .merged(dataMergedWriter)
                     .build();
            }

            doData(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, authorization, replyBudgetId, reserved, flags, payload, newKafkaDataEx);

            replySeq += reserved;

            assert replyAck <= replySeq;
        }

        private void writeDataFetch(
            KafkaMergedFetchDataExFW.Builder fetch)
        {
            fetch.deferred(dataDeferred)
                .timestamp(dataTimestamp)
                .filters(dataFilters)
                .partition(dataPartitionWriter)
                .progress(dataProgressesWriter)
                .key(dataKey)
                .delta(dataDelta)
                .headers(dataHeaders);
        }

        private void writeDataPartition(
            KafkaOffsetFW.Builder partition)
        {
            partition.partitionId(dataPartitionId)
                .partitionOffset(dataPartitionOffset)
                .latestOffset(dataLatestOffset);
        }

        private void writeDataProgresses(
            Array32FW.Builder<KafkaOffsetFW.Builder, KafkaOffsetFW> progresses)
        {
            dataProgressBuilder = progresses;
            nextOffsetsById.longForEach(dataProgressCopier);
        }

        private void copyDataProgress(
            long partitionId,
            long offset)
        {
            dataProgressPartitionId = (int) partitionId;
            dataProgressOffset = offset;
            dataProgressBuilder.item(dataProgressWriter);
        }

        private void writeDataProgress(
            KafkaOffsetFW.Builder progress)
        {
            progress.partitionId(dataProgressPartitionId)
                .partitionOffset(dataProgressOffset);
        }

        private void doMergedReplyEnd(
            long traceId)
        {
            assert !StreamState.replyClosed(state);
            state = StreamState.closeReply(state);
            cleanupBudgetCreditorIfNecessary();
            doEnd(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, authorization, EMPTY_EXTENSION);
        }

        private void doMergedReplyAbort(
            long traceId)
        {
            assert !StreamState.replyClosed(state);
            state = StreamState.closeReply(StreamState.abortingReply(state));
            cleanupBudgetCreditorIfNecessary();
            doAbort(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, authorization, EMPTY_EXTENSION);
        }

        private void doMergedInitialWindow(
            long traceId,
            long budgetId)
        {
            int maxInitialNoAck = 0;
            int maxInitialPad = 0;
            int minInitialMax = 0;

            // TODO: sync on write, not sync on read
            if (!produceStreams.isEmpty())
            {
                initialNoAckRW.value = 0;
                initialPadRW.value = 0;
                initialMaxRW.value = Integer.MAX_VALUE;
                produceStreams.forEach(p -> initialNoAckRW.value = Math.max(p.initialNoAck(), initialNoAckRW.value));
                produceStreams.forEach(p -> initialPadRW.value = Math.max(p.initialPad, initialPadRW.value));
                // a partition carrying the traffic holds its acknowledge and grows its maximum, while
                // idle partitions keep the maximum they started with, so minimizing the maximum here
                // would pair the busiest partition's unacknowledged bytes with an idle partition's
                // maximum and shrink this window to nothing; minimize the budget each one offers
                produceStreams.forEach(p -> initialMaxRW.value =
                    Math.min(p.initialMax - p.initialNoAck(), initialMaxRW.value));

                maxInitialNoAck = initialNoAckRW.value;
                maxInitialPad = initialPadRW.value;
                minInitialMax = initialMaxRW.value + maxInitialNoAck;

                if (producer != null)
                {
                    minInitialMax = Math.max(producer.initialMax, minInitialMax);
                }
            }

            final long newInitialAck = Math.max(initialSeq - maxInitialNoAck, initialAck);

            if (newInitialAck > initialAck || minInitialMax > initialMax ||
                !StreamState.initialOpened(state) && !hasProduceCapability(capabilities))
            {
                initialAck = newInitialAck;
                assert initialAck <= initialSeq;

                initialMax = minInitialMax;

                state = StreamState.openInitial(state);

                doWindow(sender, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                        traceId, authorization, budgetId, maxInitialPad, DEFAULT_MINIMUM);
            }
        }

        private void doMergedInitialReset(
            long traceId,
            Consumer<OctetsFW.Builder> extension)
        {
            assert !StreamState.initialClosed(state);
            state = StreamState.closeInitial(state);

            doReset(sender, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                    traceId, authorization, extension);
        }

        private void doMergedReplyEndIfNecessary(
            long traceId)
        {
            if (StreamState.replyOpening(state) &&
                !StreamState.replyClosed(state))
            {
                describeStream.doDescribeReplyResetIfNecessary(traceId);
                metaStream.doMetaReplyResetIfNecessary(traceId);
                produceStreams.forEach(f -> f.doProduceReplyResetIfNecessary(traceId));

                state = StreamState.closingReply(state);
                nextOffsetsById.clear();
                fetchStreams.forEach(f -> f.doFetchInitialAbortIfNecessary(traceId));
                if (fetchStreams.isEmpty())
                {
                    doMergedReplyEnd(traceId);
                }
            }
        }

        private void doMergedConsumerReplyFlush(
            long traceId,
            long correlationId,
            KafkaOffsetFW partition)
        {
            final KafkaFlushExFW kafkaFlushExFW = kafkaFlushExRW.wrap(extBuffer, 0, extBuffer.capacity())
                .typeId(kafkaTypeId)
                .merged(mc -> mc.consumer(c -> c.progress(partition).correlationId(correlationId)))
                .build();

            doFlush(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                traceId, authorization, 0, kafkaFlushExFW);
        }

        private void doMergedProduceReplyFlush(
            long traceId,
            int partitionId,
            long partitionOffset,
            long timestamp)
        {
            final KafkaFlushExFW kafkaFlushExFW = kafkaFlushExRW.wrap(extBuffer, 0, extBuffer.capacity())
                .typeId(kafkaTypeId)
                .merged(mc -> mc.produce(c -> c
                    .partitionId(partitionId)
                    .partitionOffset(partitionOffset)
                    .timestamp(timestamp)))
                .build();

            doFlush(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                traceId, authorization, 0, kafkaFlushExFW);
        }

        private void doMergedFetchReplyFlush(
            long traceId,
            int reserved,
            KafkaFlushExFW kafkaFlushEx)
        {
            final KafkaFetchFlushExFW kafkaFetchFlushEx = kafkaFlushEx.fetch();
            kafkaFetchFlushEx.partition().partitionId();
            final KafkaOffsetFW partition = kafkaFetchFlushEx.partition();
            final int partitionId = partition.partitionId();
            final long partitionOffset = partition.partitionOffset();
            final long latestOffset = partition.latestOffset();
            final long stableOffset = partition.stableOffset();

            nextOffsetsById.put(partitionId, Math.max(partitionOffset + 1L, nextOffsetsById.get(partitionId)));
            initialLatestOffsetsById.put(partitionId, latestOffset);
            initialStableOffsetsById.put(partitionId, stableOffset);

            if (nextOffsetsById.size() == fetchStreams.size() &&
                initialLatestOffsetsById.size() == fetchStreams.size())
            {
                final KafkaFlushExFW kafkaFlushExFW = kafkaFlushExRW.wrap(extBuffer, 0, extBuffer.capacity())
                        .typeId(kafkaTypeId)
                        .merged(ff -> ff
                            .fetch(f -> f.progress(ps -> nextOffsetsById.longForEach((p, o) ->
                                ps.item(i -> i.partitionId((int) p)
                                    .partitionOffset(o)
                                    .stableOffset(initialStableOffsetsById.get(p))
                                    .latestOffset(initialLatestOffsetsById.get(p)))))))
                        .build();

                doFlush(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                        traceId, authorization, reserved, kafkaFlushExFW);

                replySeq += reserved;

                assert replyAck <= replySeq;
            }
        }

        private void doMergedReplyAbortIfNecessary(
            long traceId)
        {
            if (!StreamState.replyClosed(state))
            {
                if (StreamState.replyOpening(state))
                {
                    doMergedReplyAbort(traceId);
                    describeStream.doDescribeReplyResetIfNecessary(traceId);
                    metaStream.doMetaReplyResetIfNecessary(traceId);
                    fetchStreams.forEach(f -> f.doFetchReplyResetIfNecessary(traceId));
                    produceStreams.forEach(f -> f.doProduceReplyResetIfNecessary(traceId));
                }
                else
                {
                    detachSender.accept(replyId);
                }
            }
        }

        private void doMergedInitialResetIfNecessary(
            long traceId,
            Consumer<OctetsFW.Builder> extension)
        {
            if (StreamState.initialOpening(state) &&
                !StreamState.initialClosed(state))
            {
                describeStream.doDescribeInitialAbortIfNecessary(traceId);
                metaStream.doMetaInitialAbortIfNecessary(traceId);
                produceStreams.forEach(f -> f.doProduceInitialAbortIfNecessary(traceId));

                state = StreamState.closingInitial(state);
                nextOffsetsById.clear();
                fetchStreams.forEach(f -> f.doFetchReplyResetIfNecessary(traceId));
                creditor.cleanupChild(mergedReplyBudgetId);
                cleanupBudgetCreditorIfNecessary();
                if (fetchStreams.isEmpty())
                {
                    doMergedInitialReset(traceId, extension);
                }
            }
        }

        private void doMergedCleanup(
            long traceId)
        {
            doMergedInitialResetIfNecessary(traceId, EMPTY_EXTENSION);
            doMergedReplyAbortIfNecessary(traceId);
        }

        private void cleanupBudgetCreditorIfNecessary()
        {
            if (mergedReplyBudgetId != NO_BUDGET_ID)
            {
                creditor.release(mergedReplyBudgetId);
                mergedReplyBudgetId = NO_BUDGET_ID;
            }
        }

        private void onTopicConfigChanged(
            long traceId,
            ArrayFW<KafkaConfigFW> configs)
        {
            configs.forEach(c ->
            {
                if (c.name().equals(CONFIG_NAME_CLEANUP_POLICY))
                {
                    this.configs.put(CONFIG_NAME_CLEANUP_POLICY, c.value().asString());
                }
            });
            metaStream.doMetaInitialBeginIfNecessary(traceId);
        }

        private void onTopicMetaDataChanged(
            long traceId,
            ArrayFW<KafkaPartitionFW> partitions)
        {
            leadersByPartitionId.clear();
            partitions.forEach(p -> leadersByPartitionId.put(p.partitionId(), p.leaderId()));
            partitionCount.value = 0;
            partitions.forEach(partition -> partitionCount.value++);

            if (this.consumerStream != null)
            {
                this.consumerStream.doConsumerInitialBeginIfNecessary(traceId);
            }
            else
            {
                leadersByAssignedId.clear();
                partitions.forEach(p -> leadersByAssignedId.put(p.partitionId(), p.leaderId()));
                assert leadersByAssignedId.size() == partitionCount.value;

                doFetchPartitionsIfNecessary(traceId);
                doProducePartitionsIfNecessary(traceId);
            }
        }

        private void onTopicConsumerDataChanged(
            long traceId,
            Array32FW<KafkaTopicPartitionFW> partitions,
            Array32FW<KafkaConsumerAssignmentFW> newAssignments)
        {
            leadersByAssignedId.clear();
            partitions.forEach(p ->
            {
                int partitionId = p.partitionId();
                int leaderId = leadersByPartitionId.get(partitionId);
                leadersByAssignedId.put(partitionId, leaderId);
            });

            consumers.clear();
            newAssignments.forEach(a ->
            {
                a.partitions().forEach(p ->
                {
                    final String consumerId = a.consumerId().asString();
                    consumers.put(p.partitionId(), consumerId);
                });
            });

            doFetchPartitionOffsets(traceId);
            doProducePartitionsIfNecessary(traceId);
        }

        private void onTopicOffsetFetchDataChanged(
            long traceId,
            Array32FW<KafkaTopicPartitionOffsetFW> partitions)
        {
            offsetsByPartitionId.clear();

            partitions.forEach(p -> offsetsByPartitionId.put(p.partitionId(),
                new KafkaPartitionOffset(
                    topic,
                    p.partitionId(),
                    p.partitionOffset() == LIVE.value() ? HISTORICAL.value() : p.partitionOffset(),
                    0,
                    p.leaderEpoch(),
                    p.metadata().asString())));

            doFetchPartitionsIfNecessary(traceId);

            fetchStreams.removeIf(f ->
            {
                boolean missing = !leadersByAssignedId.containsKey(f.partitionId);
                if (missing)
                {
                    f.doFetchInitialEndIfNecessary(traceId);
                    f.doFetchReplyResetIfNecessary(traceId);
                }
                return missing;
            });

            consumerStream.doConsumerReplyWindow(traceId, 0, consumerStream.replyMax);
        }

        private void doFetchPartitionOffsets(
            long traceId)
        {
            if (hasFetchCapability(capabilities))
            {
                offsetFetchStream.resetStreamIfNecessary(traceId);
                offsetFetchStream.doOffsetFetchInitialBeginIfNecessary(traceId);
            }
        }

        private void doFetchPartitionsIfNecessary(
            long traceId)
        {
            if (hasFetchCapability(capabilities))
            {
                leadersByAssignedId.forEach((k, v) -> doFetchPartitionIfNecessary(traceId, k));
                assert fetchStreams.size() >= leadersByAssignedId.size();

                nextOffsetsById.entrySet()
                    .removeIf(
                        entry -> !leadersByAssignedId.containsKey(entry.getKey().intValue()));

                assert nextOffsetsById.size() <= leadersByAssignedId.size();
            }
        }

        private void doProducePartitionsIfNecessary(
            long traceId)
        {
            if (hasProduceCapability(capabilities))
            {
                leadersByAssignedId.forEach((k, v) -> doProducePartitionIfNecessary(traceId, k));
                assert produceStreams.size() >= leadersByAssignedId.size();
            }
        }

        private void doFetchPartitionIfNecessary(
            long traceId,
            int partitionId)
        {
            final int leaderId = leadersByAssignedId.get(partitionId);
            final long partitionOffset = nextFetchPartitionOffset(partitionId);

            KafkaUnmergedFetchStream leader = findFetchPartitionLeader(partitionId);

            if (leader != null && leader.leaderId != leaderId)
            {
                leader.leaderId = leaderId;
                leader.doFetchInitialBeginIfNecessary(traceId, partitionOffset);
            }

            if (leader == null)
            {
                leader = new KafkaUnmergedFetchStream(partitionId, leaderId, this);
                leader.doFetchInitialBegin(traceId, partitionOffset);
                fetchStreams.add(leader);
            }

            assert leader != null;
            assert leader.partitionId == partitionId;
            assert leader.leaderId == leaderId;
        }

        private void doFetchInitialFlush(
            long traceId,
            int partitionId)
        {
            KafkaUnmergedFetchStream leader = findFetchPartitionLeader(partitionId);

            if (leader != null)
            {
                leader.doFetchInitialFlush(traceId);
            }
        }

        private void onFetchPartitionLeaderReady(
            long traceId,
            long partitionId,
            long stableOffset,
            long latestOffset)
        {
            nextOffsetsById.putIfAbsent(partitionId, defaultOffset);
            latestOffsetByPartitionId.put(partitionId, latestOffset);
            stableOffsetByPartitionId.put(partitionId, stableOffset);

            if (nextOffsetsById.size() == fetchStreams.size() &&
                latestOffsetByPartitionId.size() == fetchStreams.size())
            {
                doMergedReplyBeginIfNecessary(traceId);

                if (StreamState.initialClosed(state))
                {
                    doMergedReplyEndIfNecessary(traceId);
                }
            }
        }

        private void onFetchPartitionError(
            long traceId,
            int partitionId,
            int error)
        {
            if (error == ERROR_NOT_LEADER_FOR_PARTITION)
            {
                final KafkaUnmergedFetchStream leader = findFetchPartitionLeader(partitionId);
                assert leader != null;

                if (nextOffsetsById.containsKey(partitionId) && maximumOffset != HISTORICAL)
                {
                    final long partitionOffset = nextFetchPartitionOffset(partitionId);
                    leader.doFetchInitialBegin(traceId, partitionOffset);
                }
                else
                {
                    fetchStreams.remove(leader);
                    if (fetchStreams.isEmpty())
                    {
                        if (StreamState.closed(state))
                        {
                            cleanupBudgetCreditorIfNecessary();
                        }

                        if (StreamState.initialClosing(state))
                        {
                            doMergedInitialResetIfNecessary(traceId, EMPTY_EXTENSION);
                        }
                        if (StreamState.replyClosing(state))
                        {
                            doMergedReplyEndIfNecessary(traceId);
                        }

                    }
                }
            }
            else
            {
                fetchStreams.removeIf(f -> StreamState.closed(f.state));

                doMergedInitialResetIfNecessary(traceId, EMPTY_EXTENSION);
            }
        }

        private long nextFetchPartitionOffset(
            int partitionId)
        {
            long partitionOffset;

            if (!offsetsByPartitionId.isEmpty())
            {
                KafkaPartitionOffset kafkaPartitionOffset = offsetsByPartitionId.get(partitionId);
                partitionOffset = kafkaPartitionOffset.partitionOffset;
            }
            else
            {
                partitionOffset = nextOffsetsById.get(partitionId);
                if (partitionOffset == nextOffsetsById.missingValue())
                {
                    partitionOffset = defaultOffset;
                }
            }

            return partitionOffset;
        }

        private KafkaUnmergedFetchStream findFetchPartitionLeader(
            int partitionId)
        {
            KafkaUnmergedFetchStream leader = null;
            for (int index = 0; index < fetchStreams.size(); index++)
            {
                final KafkaUnmergedFetchStream fetchStream = fetchStreams.get(index);
                if (fetchStream.partitionId == partitionId)
                {
                    leader = fetchStream;
                    break;
                }
            }
            return leader;
        }

        private void doProducePartitionIfNecessary(
            long traceId,
            int partitionId)
        {
            final int leaderId = leadersByAssignedId.get(partitionId);

            KafkaUnmergedProduceStream leader = findProducePartitionLeader(partitionId);

            if (leader != null && leader.leaderId != leaderId)
            {
                leader.leaderId = leaderId;
                leader.doProduceInitialBeginIfNecessary(traceId);
            }

            if (leader == null)
            {
                leader = new KafkaUnmergedProduceStream(partitionId, leaderId, this);
                leader.doProduceInitialBegin(traceId);
                produceStreams.add(leader);
            }

            assert leader != null;
            assert leader.partitionId == partitionId;
            assert leader.leaderId == leaderId;
        }

        private void onProducePartitionLeaderReady(
            long traceId,
            long partitionId)
        {
            if (produceStreams.size() == leadersByAssignedId.size())
            {
                if (!StreamState.initialOpened(state))
                {
                    doMergedInitialWindow(traceId, 0L);
                }

                doMergedReplyBeginIfNecessary(traceId);

                if (StreamState.initialClosed(state))
                {
                    doMergedReplyEndIfNecessary(traceId);
                }
            }
        }

        private void onProducePartitionLeaderError(
            long traceId,
            int partitionId,
            int error)
        {
            switch (error)
            {
            case ERROR_NOT_LEADER_FOR_PARTITION:
                final KafkaUnmergedProduceStream leader = findProducePartitionLeader(partitionId);
                assert leader != null;

                if (leadersByAssignedId.containsKey(partitionId))
                {
                    leader.doProduceInitialBegin(traceId);
                }
                else
                {
                    produceStreams.remove(leader);
                }
                break;
            case ERROR_INVALID_RECORD:
                doMergedInitialResetIfNecessary(traceId, ex -> ex.set((b, o, l) -> kafkaResetExRW.wrap(b, o, l)
                        .typeId(kafkaTypeId)
                        .error(error)
                        .build()
                        .sizeof()));
                break;
            default:
                doMergedInitialResetIfNecessary(traceId, EMPTY_EXTENSION);
                break;
            }
        }

        private KafkaUnmergedProduceStream findProducePartitionLeader(
            int partitionId)
        {
            KafkaUnmergedProduceStream leader = null;
            for (int index = 0; index < produceStreams.size(); index++)
            {
                final KafkaUnmergedProduceStream produceStream = produceStreams.get(index);
                if (produceStream.partitionId == partitionId)
                {
                    leader = produceStream;
                    break;
                }
            }
            return leader;
        }
    }

    private final class KafkaUnmergedDescribeStream
    {
        private final KafkaMergedStream merged;

        private long initialId;
        private long replyId;
        private MessageConsumer receiver = NO_RECEIVER;

        private int state;

        private long initialSeq;
        private long initialAck;
        private int initialMax;

        private long replySeq;
        private long replyAck;
        private int replyMax;

        private KafkaUnmergedDescribeStream(
            KafkaMergedStream merged)
        {
            this.merged = merged;
        }

        private void doDescribeInitialBegin(
            long traceId)
        {
            assert state == 0;

            state = StreamState.openingInitial(state);

            this.initialId = supplyInitialId.applyAsLong(merged.resolvedId);
            this.replyId = supplyReplyId.applyAsLong(initialId);
            this.receiver = newStream(this::onDescribeReply,
                merged.routedId, merged.resolvedId, initialId, initialSeq, initialAck, state, initialMax,
                traceId, merged.authorization, 0L,
                ex -> ex.set((b, o, l) -> kafkaBeginExRW.wrap(b, o, l)
                        .typeId(kafkaTypeId)
                        .describe(m -> m.topic(merged.topic)
                                        .configsItem(ci -> ci.set(CONFIG_NAME_CLEANUP_POLICY))
                                        .configsItem(ci -> ci.set(CONFIG_NAME_MAX_MESSAGE_BYTES))
                                        .configsItem(ci -> ci.set(CONFIG_NAME_SEGMENT_BYTES))
                                        .configsItem(ci -> ci.set(CONFIG_NAME_SEGMENT_INDEX_BYTES))
                                        .configsItem(ci -> ci.set(CONFIG_NAME_SEGMENT_MILLIS))
                                        .configsItem(ci -> ci.set(CONFIG_NAME_RETENTION_BYTES))
                                        .configsItem(ci -> ci.set(CONFIG_NAME_RETENTION_MILLIS))
                                        .configsItem(ci -> ci.set(CONFIG_NAME_DELETE_RETENTION_MILLIS))
                                        .configsItem(ci -> ci.set(CONFIG_NAME_MIN_COMPACTION_LAG_MILLIS))
                                        .configsItem(ci -> ci.set(CONFIG_NAME_MAX_COMPACTION_LAG_MILLIS))
                                        .configsItem(ci -> ci.set(CONFIG_NAME_MIN_CLEANABLE_DIRTY_RATIO)))
                        .build()
                        .sizeof()));
        }

        private void doDescribeInitialEndIfNecessary(
            long traceId)
        {
            if (!StreamState.initialClosed(state))
            {
                doDescribeInitialEnd(traceId);
            }
        }

        private void doDescribeInitialEnd(
            long traceId)
        {
            state = StreamState.closeInitial(state);

            doEnd(receiver, merged.routedId, merged.resolvedId, initialId, initialSeq, initialAck, state, initialMax,
                    traceId, merged.authorization, EMPTY_EXTENSION);
        }

        private void doDescribeInitialAbortIfNecessary(
            long traceId)
        {
            if (!StreamState.initialClosed(state))
            {
                doDescribeInitialAbort(traceId);
            }
        }

        private void doDescribeInitialAbort(
            long traceId)
        {
            state = StreamState.closeInitial(StreamState.abortingInitial(state));

            doAbort(receiver, merged.routedId, merged.resolvedId, initialId, initialSeq, initialAck, state, initialMax,
                    traceId, merged.authorization, EMPTY_EXTENSION);
        }

        private void onDescribeReply(
            int msgTypeId,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            switch (msgTypeId)
            {
            case BeginFW.TYPE_ID:
                final BeginFW begin = beginRO.wrap(buffer, index, index + length);
                onDescribeReplyBegin(begin);
                break;
            case DataFW.TYPE_ID:
                final DataFW data = dataRO.wrap(buffer, index, index + length);
                onDescribeReplyData(data);
                break;
            case EndFW.TYPE_ID:
                final EndFW end = endRO.wrap(buffer, index, index + length);
                onDescribeReplyEnd(end);
                break;
            case AbortFW.TYPE_ID:
                final AbortFW abort = abortRO.wrap(buffer, index, index + length);
                onDescribeReplyAbort(abort);
                break;
            case ResetFW.TYPE_ID:
                final ResetFW reset = resetRO.wrap(buffer, index, index + length);
                onDescribeInitialReset(reset);
                break;
            case WindowFW.TYPE_ID:
                final WindowFW window = windowRO.wrap(buffer, index, index + length);
                onDescribeInitialWindow(window);
                break;
            default:
                break;
            }
        }

        private void onDescribeReplyBegin(
            BeginFW begin)
        {
            final long traceId = begin.traceId();

            state = StreamState.openingReply(state);

            doDescribeReplyWindow(traceId, 0, 8192);
        }

        private void onDescribeReplyData(
            DataFW data)
        {
            final long sequence = data.sequence();
            final long acknowledge = data.acknowledge();
            final long traceId = data.traceId();
            final int reserved = data.reserved();
            final OctetsFW extension = data.extension();

            assert acknowledge <= sequence;
            assert sequence >= replySeq;

            replySeq = sequence + reserved;

            assert replyAck <= replySeq;

            if (replySeq > replyAck + replyMax)
            {
                merged.doMergedCleanup(traceId);
            }
            else
            {
                final KafkaDataExFW kafkaDataEx = extension.get(kafkaDataExRO::wrap);
                final KafkaDescribeDataExFW kafkaDescribeDataEx = kafkaDataEx.describe();
                final ArrayFW<KafkaConfigFW> configs = kafkaDescribeDataEx.configs();
                merged.onTopicConfigChanged(traceId, configs);

                doDescribeReplyWindow(traceId, 0, replyMax);
            }
        }

        private void onDescribeReplyEnd(
            EndFW end)
        {
            final long traceId = end.traceId();

            state = StreamState.closeReply(state);

            merged.doMergedReplyBeginIfNecessary(traceId);
            merged.doMergedReplyEndIfNecessary(traceId);

            doDescribeInitialEndIfNecessary(traceId);
        }

        private void onDescribeReplyAbort(
            AbortFW abort)
        {
            final long traceId = abort.traceId();

            state = StreamState.closeReply(state);

            merged.doMergedReplyAbortIfNecessary(traceId);

            doDescribeInitialAbortIfNecessary(traceId);
        }

        private void onDescribeInitialReset(
            ResetFW reset)
        {
            final long traceId = reset.traceId();

            state = StreamState.closeInitial(state);

            merged.doMergedInitialResetIfNecessary(traceId, EMPTY_EXTENSION);

            doDescribeReplyResetIfNecessary(traceId);
        }

        private void onDescribeInitialWindow(
            WindowFW window)
        {
            if (!StreamState.initialOpened(state))
            {
                final long traceId = window.traceId();

                state = StreamState.openInitial(state);

                merged.doMergedInitialWindow(traceId, 0L);
            }
        }

        private void doDescribeReplyWindow(
            long traceId,
            int minReplyNoAck,
            int minReplyMax)
        {
            final long newReplyAck = Math.max(replySeq - minReplyNoAck, replyAck);

            if (newReplyAck > replyAck || minReplyMax > replyMax || !StreamState.replyOpened(state))
            {
                replyAck = newReplyAck;
                assert replyAck <= replySeq;

                replyMax = minReplyMax;

                state = StreamState.openReply(state);

                doWindow(receiver, merged.routedId, merged.resolvedId, replyId, replySeq, replyAck, state, replyMax,
                        traceId, merged.authorization, 0L, merged.replyPad, DEFAULT_MINIMUM);
            }
        }

        private void doDescribeReplyResetIfNecessary(
            long traceId)
        {
            if (!StreamState.replyClosed(state))
            {
                doDescribeReplyReset(traceId);
            }
        }

        private void doDescribeReplyReset(
            long traceId)
        {
            state = StreamState.closeReply(state);

            doReset(receiver, merged.routedId, merged.resolvedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, merged.authorization, EMPTY_EXTENSION);
        }
    }

    private final class KafkaUnmergedMetaStream
    {
        private final KafkaMergedStream merged;

        private long initialId;
        private long replyId;
        private MessageConsumer receiver = NO_RECEIVER;

        private int state;

        private long initialSeq;
        private long initialAck;
        private int initialMax;

        private long replySeq;
        private long replyAck;
        private int replyMax;

        private KafkaUnmergedMetaStream(
            KafkaMergedStream merged)
        {
            this.merged = merged;
        }

        private void doMetaInitialBeginIfNecessary(
            long traceId)
        {
            if (!StreamState.initialOpening(state))
            {
                doMetaInitialBegin(traceId);
            }
        }

        private void doMetaInitialBegin(
            long traceId)
        {
            assert state == 0;

            state = StreamState.openingInitial(state);

            this.initialId = supplyInitialId.applyAsLong(merged.resolvedId);
            this.replyId = supplyReplyId.applyAsLong(initialId);
            this.receiver = newStream(this::onMetaReply,
                merged.routedId,  merged.resolvedId, initialId, initialSeq, initialAck, state, initialMax,
                traceId, merged.authorization, 0L,
                ex -> ex.set((b, o, l) -> kafkaBeginExRW.wrap(b, o, l)
                        .typeId(kafkaTypeId)
                        .meta(m -> m.topic(merged.topic))
                        .build()
                        .sizeof()));
        }

        private void doMetaInitialEndIfNecessary(
            long traceId)
        {
            if (!StreamState.initialClosed(state))
            {
                doMetaInitialEnd(traceId);
            }
        }

        private void doMetaInitialEnd(
            long traceId)
        {
            state = StreamState.closeInitial(state);

            doEnd(receiver, merged.routedId, merged.resolvedId, initialId, initialSeq, initialAck, state, initialMax,
                    traceId, merged.authorization, EMPTY_EXTENSION);
        }

        private void doMetaInitialAbortIfNecessary(
            long traceId)
        {
            if (StreamState.initialOpening(state) && !StreamState.initialClosed(state))
            {
                doMetaInitialAbort(traceId);
            }
        }

        private void doMetaInitialAbort(
            long traceId)
        {
            state = StreamState.closeInitial(StreamState.abortingInitial(state));

            doAbort(receiver, merged.routedId, merged.resolvedId, initialId, initialSeq, initialAck, state, initialMax,
                    traceId, merged.authorization, EMPTY_EXTENSION);
        }

        private void onMetaReply(
            int msgTypeId,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            switch (msgTypeId)
            {
            case BeginFW.TYPE_ID:
                final BeginFW begin = beginRO.wrap(buffer, index, index + length);
                onMetaReplyBegin(begin);
                break;
            case DataFW.TYPE_ID:
                final DataFW data = dataRO.wrap(buffer, index, index + length);
                onMetaReplyData(data);
                break;
            case EndFW.TYPE_ID:
                final EndFW end = endRO.wrap(buffer, index, index + length);
                onMetaReplyEnd(end);
                break;
            case AbortFW.TYPE_ID:
                final AbortFW abort = abortRO.wrap(buffer, index, index + length);
                onMetaReplyAbort(abort);
                break;
            case ResetFW.TYPE_ID:
                final ResetFW reset = resetRO.wrap(buffer, index, index + length);
                onMetaInitialReset(reset);
                break;
            case WindowFW.TYPE_ID:
                final WindowFW window = windowRO.wrap(buffer, index, index + length);
                onMetaInitialWindow(window);
                break;
            default:
                break;
            }
        }

        private void onMetaReplyBegin(
            BeginFW begin)
        {
            final long traceId = begin.traceId();

            state = StreamState.openingReply(state);

            doMetaReplyWindow(traceId, 0, 8192);
        }

        private void onMetaReplyData(
            DataFW data)
        {
            final long sequence = data.sequence();
            final long acknowledge = data.acknowledge();
            final long traceId = data.traceId();
            final int reserved = data.reserved();
            final OctetsFW extension = data.extension();

            assert acknowledge <= sequence;
            assert sequence >= replySeq;

            replySeq = sequence + reserved;

            assert replyAck <= replySeq;

            if (replySeq > replyAck + replyMax)
            {
                merged.doMergedCleanup(traceId);
            }
            else
            {
                final KafkaDataExFW kafkaDataEx = extension.get(kafkaDataExRO::wrap);
                final KafkaMetaDataExFW kafkaMetaDataEx = kafkaDataEx.meta();
                final ArrayFW<KafkaPartitionFW> partitions = kafkaMetaDataEx.partitions();
                merged.onTopicMetaDataChanged(traceId, partitions);

                doMetaReplyWindow(traceId, 0, replyMax);
            }
        }

        private void onMetaReplyEnd(
            EndFW end)
        {
            final long traceId = end.traceId();

            state = StreamState.closeReply(state);

            merged.doMergedReplyBeginIfNecessary(traceId);
            merged.doMergedReplyEndIfNecessary(traceId);

            doMetaInitialEndIfNecessary(traceId);
        }

        private void onMetaReplyAbort(
            AbortFW abort)
        {
            final long traceId = abort.traceId();

            state = StreamState.closeReply(state);

            merged.doMergedReplyAbortIfNecessary(traceId);

            doMetaInitialAbortIfNecessary(traceId);
        }

        private void onMetaInitialReset(
            ResetFW reset)
        {
            final long traceId = reset.traceId();

            state = StreamState.closeInitial(state);

            merged.doMergedInitialResetIfNecessary(traceId, EMPTY_EXTENSION);

            doMetaReplyResetIfNecessary(traceId);
        }

        private void onMetaInitialWindow(
            WindowFW window)
        {
            if (!StreamState.initialOpened(state))
            {
                final long traceId = window.traceId();

                state = StreamState.openInitial(state);

                merged.doMergedInitialWindow(traceId, 0L);
            }
        }

        private void doMetaReplyWindow(
            long traceId,
            int minReplyNoAck,
            int minReplyMax)
        {
            final long newReplyAck = Math.max(replySeq - minReplyNoAck, replyAck);

            if (newReplyAck > replyAck || minReplyMax > replyMax || !StreamState.replyOpened(state))
            {
                replyAck = newReplyAck;
                assert replyAck <= replySeq;

                replyMax = minReplyMax;

                state = StreamState.openReply(state);

                doWindow(receiver, merged.routedId, merged.resolvedId, replyId, replySeq, replyAck, state, replyMax,
                        traceId, merged.authorization, 0L, merged.replyPad, DEFAULT_MINIMUM);
            }
        }

        private void doMetaReplyResetIfNecessary(
            long traceId)
        {
            if (!StreamState.replyClosed(state))
            {
                doMetaReplyReset(traceId);
            }
        }

        private void doMetaReplyReset(
            long traceId)
        {
            state = StreamState.closeReply(state);

            doReset(receiver, merged.routedId, merged.resolvedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, merged.authorization, EMPTY_EXTENSION);
        }
    }

    private final class KafkaUnmergedConsumerStream
    {
        private final KafkaMergedStream merged;

        private long initialId;
        private long replyId;
        private MessageConsumer receiver = NO_RECEIVER;

        private int state;

        private long initialSeq;
        private long initialAck;
        private int initialMax;
        private int initialPad;
        private long initialBud;

        private long replySeq;
        private long replyAck;
        private int replyMax;
        private String host;
        private int port;

        private KafkaUnmergedConsumerStream(
            KafkaMergedStream merged)
        {
            this.merged = merged;
        }

        private void doConsumerInitialBeginIfNecessary(
            long traceId)
        {
            if (!StreamState.initialOpening(state))
            {
                doConsumerInitialBegin(traceId);
            }
        }

        private void doConsumerInitialBegin(
            long traceId)
        {
            assert state == 0;

            state = StreamState.openingInitial(state);

            this.initialId = supplyInitialId.applyAsLong(merged.resolvedId);
            this.replyId = supplyReplyId.applyAsLong(initialId);
            this.receiver = newStream(this::onConsumerReply,
                merged.routedId,  merged.resolvedId, initialId, initialSeq, initialAck, state, initialMax,
                traceId, merged.authorization, 0L,
                ex -> ex.set((b, o, l) -> kafkaBeginExRW.wrap(b, o, l)
                    .typeId(kafkaTypeId)
                    .consumer(c -> c
                        .groupId(merged.groupId)
                        .consumerId(merged.consumerId)
                        .timeout(merged.timeout)
                        .topic(merged.topic)
                        .partitionIds(p -> merged.leadersByPartitionId.forEach((k, v) ->
                            p.item(tp -> tp.partitionId(k))))
                    )
                    .build()
                    .sizeof()));
        }

        private void doConsumerInitialFlush(
            long traceId,
            KafkaMergedConsumerFlushExFW consumer)
        {
            if (!StreamState.initialClosed(state))
            {
                final KafkaOffsetFW offsetAck = consumer.progress();
                final KafkaPartitionOffset partitionOffset = merged.offsetsByPartitionId.get(offsetAck.partitionId());

                final KafkaFlushExFW kafkaFlushExFW = kafkaFlushExRW.wrap(extBuffer, 0, extBuffer.capacity())
                    .typeId(kafkaTypeId)
                    .consumer(c -> c
                        .progress(p -> p
                            .partitionId(offsetAck.partitionId())
                            .partitionOffset(offsetAck.partitionOffset())
                            .metadata(offsetAck.metadata()))
                        .leaderEpoch(partitionOffset.leaderEpoch)
                        .correlationId(consumer.correlationId()))
                    .build();

                final int reserved = initialPad;

                doFlush(receiver, merged.routedId, merged.resolvedId, initialId, initialSeq, initialAck, state, initialMax,
                    traceId, merged.authorization, reserved, kafkaFlushExFW);
            }
        }

        private void doConsumerInitialEndIfNecessary(
            long traceId)
        {
            if (StreamState.initialOpening(state) && !StreamState.initialClosed(state))
            {
                doConsumerInitialEnd(traceId);
            }
        }

        private void doConsumerInitialEnd(
            long traceId)
        {
            state = StreamState.closeInitial(state);

            doEnd(receiver, merged.routedId, merged.resolvedId, initialId, initialSeq, initialAck, state, initialMax,
                traceId, merged.authorization, EMPTY_EXTENSION);
        }

        private void doConsumerInitialAbortIfNecessary(
            long traceId)
        {
            if (StreamState.initialOpening(state) && !StreamState.initialClosed(state))
            {
                doConsumerInitialAbort(traceId);
            }
        }

        private void doConsumerInitialAbort(
            long traceId)
        {
            state = StreamState.closeInitial(StreamState.abortingInitial(state));

            doAbort(receiver, merged.routedId, merged.resolvedId, initialId, initialSeq, initialAck, state, initialMax,
                traceId, merged.authorization, EMPTY_EXTENSION);
        }

        private void onConsumerReply(
            int msgTypeId,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            switch (msgTypeId)
            {
            case BeginFW.TYPE_ID:
                final BeginFW begin = beginRO.wrap(buffer, index, index + length);
                onConsumerReplyBegin(begin);
                break;
            case DataFW.TYPE_ID:
                final DataFW data = dataRO.wrap(buffer, index, index + length);
                onConsumerReplyData(data);
                break;
            case FlushFW.TYPE_ID:
                final FlushFW flush = flushRO.wrap(buffer, index, index + length);
                onConsumerFanReplyFlush(flush);
                break;
            case EndFW.TYPE_ID:
                final EndFW end = endRO.wrap(buffer, index, index + length);
                onConsumerReplyEnd(end);
                break;
            case AbortFW.TYPE_ID:
                final AbortFW abort = abortRO.wrap(buffer, index, index + length);
                onConsumerReplyAbort(abort);
                break;
            case ResetFW.TYPE_ID:
                final ResetFW reset = resetRO.wrap(buffer, index, index + length);
                onConsumerInitialReset(reset);
                break;
            case WindowFW.TYPE_ID:
                final WindowFW window = windowRO.wrap(buffer, index, index + length);
                onConsumerInitialWindow(window);
                break;
            default:
                break;
            }
        }

        private void onConsumerReplyBegin(
            BeginFW begin)
        {
            final long traceId = begin.traceId();
            final OctetsFW extension = begin.extension();

            state = StreamState.openingReply(state);

            final ExtensionFW beginEx = extensionRO.tryWrap(extension.buffer(), extension.offset(), extension.limit());
            final KafkaBeginExFW kafkaBeginEx = beginEx.typeId() == kafkaTypeId ? extension.get(kafkaBeginExRO::wrap) : null;
            final KafkaConsumerBeginExFW kafkaConsumerBeginEx = kafkaBeginEx != null ? kafkaBeginEx.consumer() : null;

            host = kafkaConsumerBeginEx.host().asString();
            port = kafkaConsumerBeginEx.port();

            doConsumerReplyWindow(traceId, 0, 8192);
        }

        private void onConsumerFanReplyFlush(
            FlushFW flush)
        {
            final long sequence = flush.sequence();
            final long acknowledge = flush.acknowledge();
            final long traceId = flush.traceId();
            final OctetsFW extension = flush.extension();

            assert acknowledge <= sequence;
            assert sequence >= replySeq;

            replySeq = sequence;

            assert replyAck <= replySeq;

            final ExtensionFW flushEx = extensionRO.tryWrap(extension.buffer(), extension.offset(), extension.limit());
            final KafkaFlushExFW kafkaFlushEx = flushEx != null && flushEx.typeId() == kafkaTypeId ?
                kafkaFlushExRO.tryWrap(extension.buffer(), extension.offset(), extension.limit()) : null;

            KafkaConsumerFlushExFW consumerFlushEx = kafkaFlushEx.consumer();
            final KafkaOffsetFW progress = consumerFlushEx.progress();
            final long correlationId = consumerFlushEx.correlationId();

            merged.doMergedConsumerReplyFlush(traceId, correlationId, progress);
        }

        private void onConsumerReplyData(
            DataFW data)
        {
            final long sequence = data.sequence();
            final long acknowledge = data.acknowledge();
            final long traceId = data.traceId();
            final int reserved = data.reserved();
            final OctetsFW extension = data.extension();

            assert acknowledge <= sequence;
            assert sequence >= replySeq;

            replySeq = sequence + reserved;

            assert replyAck <= replySeq;

            if (replySeq > replyAck + replyMax)
            {
                merged.doMergedCleanup(traceId);
            }
            else
            {
                final KafkaDataExFW kafkaDataEx = extension.get(kafkaDataExRO::wrap);
                final KafkaConsumerDataExFW kafkaConsumerDataEx = kafkaDataEx.consumer();
                final Array32FW<KafkaTopicPartitionFW> partitions = kafkaConsumerDataEx.partitions();
                final Array32FW<KafkaConsumerAssignmentFW> assignments = kafkaConsumerDataEx.assignments();

                doConsumerReplyWindow(traceId, hasFetchCapability(merged.capabilities) ? reserved : 0, replyMax);

                merged.onTopicConsumerDataChanged(traceId, partitions, assignments);
            }
        }

        private void onConsumerReplyEnd(
            EndFW end)
        {
            final long traceId = end.traceId();

            state = StreamState.closeReply(state);

            merged.doMergedReplyBeginIfNecessary(traceId);
            merged.doMergedReplyEndIfNecessary(traceId);

            doConsumerInitialEndIfNecessary(traceId);
        }

        private void onConsumerReplyAbort(
            AbortFW abort)
        {
            final long traceId = abort.traceId();

            state = StreamState.closeReply(state);

            merged.doMergedReplyAbortIfNecessary(traceId);

            doConsumerInitialAbortIfNecessary(traceId);
        }

        private void onConsumerInitialReset(
            ResetFW reset)
        {
            final long traceId = reset.traceId();
            final OctetsFW extension = reset.extension();

            final KafkaResetExFW kafkaResetEx = extension.get(kafkaResetExRO::tryWrap);
            final int error = kafkaResetEx != null ? kafkaResetEx.error() : -1;

            state = StreamState.closeInitial(state);

            merged.doMergedInitialResetIfNecessary(traceId, ex -> ex.set((b, o, l) -> kafkaResetExRW.wrap(b, o, l)
                .typeId(kafkaTypeId)
                .error(error)
                .build()
                .sizeof()));

            doConsumerReplyResetIfNecessary(traceId);
        }

        private void onConsumerInitialWindow(
            WindowFW window)
        {
            final long sequence = window.sequence();
            final long acknowledge = window.acknowledge();
            final int maximum = window.maximum();
            final long budgetId = window.budgetId();
            final int padding = window.padding();

            assert acknowledge <= sequence;
            assert sequence <= initialSeq;
            assert acknowledge >= initialAck;
            assert maximum + acknowledge >= initialMax + initialAck;

            this.initialAck = acknowledge;
            this.initialMax = maximum;
            this.initialPad = padding;
            this.initialBud = budgetId;

            assert initialAck <= initialSeq;

            state = StreamState.openInitial(state);
        }

        private void doConsumerReplyWindow(
            long traceId,
            int minReplyNoAck,
            int minReplyMax)
        {
            final long newReplyAck = Math.max(replySeq - minReplyNoAck, replyAck);

            if (newReplyAck > replyAck || minReplyMax > replyMax || !StreamState.replyOpened(state))
            {
                replyAck = newReplyAck;
                assert replyAck <= replySeq;

                replyMax = minReplyMax;

                state = StreamState.openReply(state);

                doWindow(receiver, merged.routedId, merged.resolvedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, merged.authorization, 0L, Math.max(merged.replyPad, CONSUMER_REPLY_PADDING), DEFAULT_MINIMUM);
            }
        }

        private void doConsumerReplyResetIfNecessary(
            long traceId)
        {
            if (!StreamState.replyClosed(state))
            {
                doConsumerReplyReset(traceId);
            }
        }

        private void doConsumerReplyReset(
            long traceId)
        {
            state = StreamState.closeReply(state);

            doReset(receiver, merged.routedId, merged.resolvedId, replyId, replySeq, replyAck, state, replyMax,
                traceId, merged.authorization, EMPTY_EXTENSION);
        }
    }

    private final class KafkaUnmergedOffsetFetchStream
    {
        private final KafkaMergedStream merged;

        private long initialId;
        private long replyId;
        private MessageConsumer receiver = NO_RECEIVER;

        private int state;

        private long initialSeq;
        private long initialAck;
        private int initialMax;

        private long replySeq;
        private long replyAck;
        private int replyMax;

        private KafkaUnmergedOffsetFetchStream(
            KafkaMergedStream merged)
        {
            this.merged = merged;
        }

        private void doOffsetFetchInitialBeginIfNecessary(
            long traceId)
        {
            if (!StreamState.initialOpening(state) || StreamState.closed(state))
            {
                doOffsetFetchInitialBegin(traceId);
            }
        }

        private void doOffsetFetchInitialBegin(
            long traceId)
        {
            if (StreamState.closed(state))
            {
                state = 0;
            }

            assert state == 0;

            state = StreamState.openingInitial(state);

            this.initialId = supplyInitialId.applyAsLong(merged.resolvedId);
            this.replyId = supplyReplyId.applyAsLong(initialId);
            this.receiver = newStream(this::onOffsetFetchReply,
                merged.routedId,  merged.resolvedId, initialId, initialSeq, initialAck, state, initialMax,
                traceId, merged.authorization, 0L,
                ex -> ex.set((b, o, l) -> kafkaBeginExRW.wrap(b, o, l)
                    .typeId(kafkaTypeId)
                    .offsetFetch(c -> c
                        .groupId(merged.groupId)
                        .host(merged.consumerStream.host)
                        .port(merged.consumerStream.port)
                        .topic(merged.topic)
                        .partitions(p -> merged.leadersByAssignedId.forEach((k, v) ->
                            p.item(tp -> tp.partitionId(k))))
                    )
                    .build()
                    .sizeof()));
        }

        private void doOffsetFetchInitialEndIfNecessary(
            long traceId)
        {
            if (StreamState.initialOpening(state) && !StreamState.initialClosed(state))
            {
                doOffsetFetchInitialEnd(traceId);
            }
        }

        private void doOffsetFetchInitialEnd(
            long traceId)
        {
            state = StreamState.closeInitial(state);

            doEnd(receiver, merged.routedId, merged.resolvedId, initialId, initialSeq, initialAck, state, initialMax,
                traceId, merged.authorization, EMPTY_EXTENSION);
        }

        private void doOffsetFetchInitialAbortIfNecessary(
            long traceId)
        {
            if (StreamState.initialOpening(state) && !StreamState.initialClosed(state))
            {
                doOffsetFetchInitialAbort(traceId);
            }
        }

        private void doOffsetFetchInitialAbort(
            long traceId)
        {
            state = StreamState.closeInitial(StreamState.abortingInitial(state));

            doAbort(receiver, merged.routedId, merged.resolvedId, initialId, initialSeq, initialAck, state, initialMax,
                traceId, merged.authorization, EMPTY_EXTENSION);
        }

        private void onOffsetFetchReply(
            int msgTypeId,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            switch (msgTypeId)
            {
            case BeginFW.TYPE_ID:
                final BeginFW begin = beginRO.wrap(buffer, index, index + length);
                onOffsetFetchReplyBegin(begin);
                break;
            case DataFW.TYPE_ID:
                final DataFW data = dataRO.wrap(buffer, index, index + length);
                onOffsetFetchReplyData(data);
                break;
            case EndFW.TYPE_ID:
                final EndFW end = endRO.wrap(buffer, index, index + length);
                onOffsetFetchReplyEnd(end);
                break;
            case AbortFW.TYPE_ID:
                final AbortFW abort = abortRO.wrap(buffer, index, index + length);
                onOffsetFetchReplyAbort(abort);
                break;
            case ResetFW.TYPE_ID:
                final ResetFW reset = resetRO.wrap(buffer, index, index + length);
                onOffsetFetchInitialReset(reset);
                break;
            case WindowFW.TYPE_ID:
                final WindowFW window = windowRO.wrap(buffer, index, index + length);
                onOffsetFetchInitialWindow(window);
                break;
            default:
                break;
            }
        }

        private void onOffsetFetchReplyBegin(
            BeginFW begin)
        {
            final long traceId = begin.traceId();

            state = StreamState.openingReply(state);

            doOffsetFetchReplyWindow(traceId, 0, 8192);
        }

        private void onOffsetFetchReplyData(
            DataFW data)
        {
            final long sequence = data.sequence();
            final long acknowledge = data.acknowledge();
            final long traceId = data.traceId();
            final int reserved = data.reserved();
            final OctetsFW extension = data.extension();

            assert acknowledge <= sequence;
            assert sequence >= replySeq;

            replySeq = sequence + reserved;

            assert replyAck <= replySeq;

            if (replySeq > replyAck + replyMax)
            {
                merged.doMergedCleanup(traceId);
            }
            else
            {
                final KafkaDataExFW kafkaDataEx = extension.get(kafkaDataExRO::wrap);
                final KafkaOffsetFetchDataExFW kafkaOffsetFetchDataEx = kafkaDataEx.offsetFetch();
                final Array32FW<KafkaTopicPartitionOffsetFW> partitions = kafkaOffsetFetchDataEx.partitions();
                merged.onTopicOffsetFetchDataChanged(traceId, partitions);

                doOffsetFetchInitialEndIfNecessary(traceId);
                doOffsetFetchReplyResetIfNecessary(traceId);
            }
        }

        private void onOffsetFetchReplyEnd(
            EndFW end)
        {
            final long traceId = end.traceId();

            state = StreamState.closeReply(state);

            merged.doMergedReplyBeginIfNecessary(traceId);
            merged.doMergedReplyEndIfNecessary(traceId);

            doOffsetFetchInitialEndIfNecessary(traceId);
        }

        private void onOffsetFetchReplyAbort(
            AbortFW abort)
        {
            final long traceId = abort.traceId();

            state = StreamState.closeReply(state);

            merged.doMergedReplyAbortIfNecessary(traceId);

            doOffsetFetchInitialAbortIfNecessary(traceId);
        }

        private void onOffsetFetchInitialReset(
            ResetFW reset)
        {
            final long traceId = reset.traceId();

            state = StreamState.closeInitial(state);

            merged.doMergedInitialResetIfNecessary(traceId, EMPTY_EXTENSION);

            doOffsetFetchReplyResetIfNecessary(traceId);
        }

        private void onOffsetFetchInitialWindow(
            WindowFW window)
        {
            if (!StreamState.initialOpened(state))
            {
                final long traceId = window.traceId();

                state = StreamState.openInitial(state);

                merged.doMergedInitialWindow(traceId, 0L);
            }
        }

        private void doOffsetFetchReplyWindow(
            long traceId,
            int minReplyNoAck,
            int minReplyMax)
        {
            final long newReplyAck = Math.max(replySeq - minReplyNoAck, replyAck);

            if (newReplyAck > replyAck || minReplyMax > replyMax || !StreamState.replyOpened(state))
            {
                replyAck = newReplyAck;
                assert replyAck <= replySeq;

                replyMax = minReplyMax;

                state = StreamState.openReply(state);

                doWindow(receiver, merged.routedId, merged.resolvedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, merged.authorization, 0L, merged.replyPad, DEFAULT_MINIMUM);
            }
        }

        private void doOffsetFetchReplyResetIfNecessary(
            long traceId)
        {
            if (!StreamState.replyClosed(state))
            {
                doOffsetFetchReplyReset(traceId);
            }
        }

        private void doOffsetFetchReplyReset(
            long traceId)
        {
            state = StreamState.closeReply(state);

            doReset(receiver, merged.routedId, merged.resolvedId, replyId, replySeq, replyAck, state, replyMax,
                traceId, merged.authorization, EMPTY_EXTENSION);
        }

        private void resetStreamIfNecessary(
            long traceId)
        {
            if (StreamState.initialOpening(state))
            {
                doOffsetFetchInitialAbortIfNecessary(traceId);
                doOffsetFetchReplyResetIfNecessary(traceId);
            }
        }
    }

    private final class KafkaUnmergedFetchStream
    {
        private final int partitionId;
        private final KafkaMergedStream merged;

        private int leaderId;

        private long initialId;
        private long replyId;
        private MessageConsumer receiver = NO_RECEIVER;

        private int state;

        private long initialSeq;
        private long initialAck;
        private int initialMax;

        private long replySeq;
        private long replyAck;
        private int replyMax;

        private KafkaUnmergedFetchStream(
            int partitionId,
            int leaderId,
            KafkaMergedStream merged)
        {
            this.partitionId = partitionId;
            this.leaderId = leaderId;
            this.merged = merged;
        }

        private void doFetchInitialBeginIfNecessary(
            long traceId,
            long partitionOffset)
        {
            if (!StreamState.initialOpening(state))
            {
                doFetchInitialBegin(traceId, partitionOffset);
            }
        }

        private void doFetchInitialBegin(
            long traceId,
            long partitionOffset)
        {
            if (StreamState.closed(state))
            {
                state = 0;
            }

            assert state == 0;

            state = StreamState.openingInitial(state);

            this.initialId = supplyInitialId.applyAsLong(merged.resolvedId);
            this.replyId = supplyReplyId.applyAsLong(initialId);
            this.receiver = newStream(this::onFetchReply,
                merged.routedId, merged.resolvedId, initialId, initialSeq, initialAck, state, initialMax,
                traceId, merged.authorization, leaderId,
                ex -> ex.set((b, o, l) -> kafkaBeginExRW.wrap(b, o, l)
                        .typeId(kafkaTypeId)
                        .fetch(f -> f.topic(merged.topic)
                                     .partition(p -> p.partitionId(partitionId)
                                                      .partitionOffset(partitionOffset)
                                                      .latestOffset(merged.maximumOffset.value()))
                                     .filters(fs -> merged.filters.forEach(mf -> fs.item(i -> setFetchFilter(i, mf))))
                                     .evaluation(e -> e.set(merged.evaluation))
                                     .isolation(i -> i.set(merged.isolation))
                                     .deltaType(t -> t.set(merged.deltaType)))
                        .build()
                        .sizeof()));
        }

        private void doFetchInitialFlush(
            long traceId)
        {
            KafkaFlushExFW kafkaFlushEx = kafkaFlushExRW.wrap(extBuffer, 0, extBuffer.capacity())
                .typeId(kafkaTypeId)
                .fetch(f -> f.filters(fs -> merged.filters.forEach(mf -> fs.item(i -> setFetchFilter(i, mf)))))
                .build();

            doFlush(receiver, merged.routedId, merged.resolvedId, initialId, initialSeq, initialAck, state, initialMax,
                traceId, merged.authorization, leaderId, kafkaFlushEx);
        }

        private void onMergedInitialEnd(
            long traceId)
        {
            if (!StreamState.replyClosing(state))
            {
                doFetchInitialEndIfNecessary(traceId);
            }
        }

        private void doFetchInitialEndIfNecessary(
            long traceId)
        {
            if (!StreamState.initialClosed(state))
            {
                doFetchInitialEnd(traceId);
            }
        }

        private void doFetchInitialEnd(
            long traceId)
        {
            state = StreamState.closeInitial(state);

            doEnd(receiver, merged.routedId, merged.resolvedId, initialId, initialSeq, initialAck, state, initialMax,
                    traceId, merged.authorization, EMPTY_EXTENSION);
        }

        private void onMergedInitialAbort(
            long traceId)
        {
            if (!StreamState.replyClosing(state))
            {
                doFetchInitialAbortIfNecessary(traceId);
            }
        }

        private void doFetchInitialAbortIfNecessary(
            long traceId)
        {
            if (!StreamState.initialClosed(state))
            {
                doFetchInitialAbort(traceId);
            }
        }

        private void doFetchInitialAbort(
            long traceId)
        {
            state = StreamState.closeInitial(StreamState.abortingInitial(state));

            doAbort(receiver, merged.routedId, merged.resolvedId, initialId, initialSeq, initialAck, state, initialMax,
                    traceId, merged.authorization, EMPTY_EXTENSION);
        }

        private void onFetchInitialReset(
            ResetFW reset)
        {
            final long traceId = reset.traceId();
            final OctetsFW extension = reset.extension();

            state = StreamState.closeInitial(state);

            final KafkaResetExFW kafkaResetEx = extension.get(kafkaResetExRO::tryWrap);
            final int error = kafkaResetEx != null ? kafkaResetEx.error() : -1;

            if (error == ERROR_NOT_LEADER_FOR_PARTITION)
            {
                merged.doMergedReplyAbortIfNecessary(traceId);
            }
            doFetchReplyResetIfNecessary(traceId);

            assert StreamState.closed(state);

            merged.onFetchPartitionError(traceId, partitionId, error);
        }

        private void onFetchInitialWindow(
            WindowFW window)
        {
            if (!StreamState.initialOpened(state))
            {
                final long traceId = window.traceId();

                state = StreamState.openInitial(state);

                merged.doMergedInitialWindow(traceId, 0L);
            }
        }

        private void onFetchReply(
            int msgTypeId,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            switch (msgTypeId)
            {
            case BeginFW.TYPE_ID:
                final BeginFW begin = beginRO.wrap(buffer, index, index + length);
                onFetchReplyBegin(begin);
                break;
            case DataFW.TYPE_ID:
                final DataFW data = dataRO.wrap(buffer, index, index + length);
                onFetchReplyData(data);
                break;
            case EndFW.TYPE_ID:
                final EndFW end = endRO.wrap(buffer, index, index + length);
                onFetchReplyEnd(end);
                break;
            case FlushFW.TYPE_ID:
                final FlushFW flush = flushRO.wrap(buffer, index, index + length);
                onFetchReplyFlush(flush);
                break;
            case AbortFW.TYPE_ID:
                final AbortFW abort = abortRO.wrap(buffer, index, index + length);
                onFetchReplyAbort(abort);
                break;
            case ResetFW.TYPE_ID:
                final ResetFW reset = resetRO.wrap(buffer, index, index + length);
                onFetchInitialReset(reset);
                break;
            case WindowFW.TYPE_ID:
                final WindowFW window = windowRO.wrap(buffer, index, index + length);
                onFetchInitialWindow(window);
                break;
            default:
                break;
            }
        }

        private void onFetchReplyBegin(
            BeginFW begin)
        {
            state = StreamState.openingReply(state);

            final long traceId = begin.traceId();

            final OctetsFW extension = begin.extension();
            final ExtensionFW beginEx = extensionRO.tryWrap(extension.buffer(), extension.offset(), extension.limit());
            final KafkaBeginExFW kafkaBeginEx = beginEx != null && beginEx.typeId() == kafkaTypeId ?
                kafkaBeginExRO.tryWrap(extension.buffer(), extension.offset(), extension.limit()) : null;

            assert kafkaBeginEx != null;

            final KafkaOffsetFW partition = kafkaBeginEx.fetch().partition();
            final long latestOffset = partition.latestOffset();
            final long stableOffset = partition.stableOffset();

            merged.onFetchPartitionLeaderReady(traceId, partitionId, stableOffset, latestOffset);

            doFetchReplyWindowIfNecessary(traceId);
        }

        private void onFetchReplyData(
            DataFW data)
        {
            final long sequence = data.sequence();
            final long acknowledge = data.acknowledge();
            final long traceId = data.traceId();
            final long budgetId = data.budgetId();
            final int reserved = data.reserved();

            assert budgetId == merged.mergedReplyBudgetId;

            assert acknowledge <= sequence;
            assert sequence >= replySeq;

            replySeq = sequence + reserved;

            assert replyAck <= replySeq;

            if (replySeq > replyAck + replyMax)
            {
                merged.doMergedCleanup(traceId);
            }
            else
            {
                final int flags = data.flags();
                final OctetsFW payload = data.payload();
                final OctetsFW extension = data.extension();
                final KafkaDataExFW kafkaDataEx = extension.get(kafkaDataExRO::tryWrap);

                merged.doMergedReplyData(traceId, flags, reserved, payload, kafkaDataEx);
            }
        }

        private void onFetchReplyEnd(
            EndFW end)
        {
            final long traceId = end.traceId();

            state = StreamState.closeReply(state);

            if (merged.maximumOffset != HISTORICAL)
            {
                merged.doMergedReplyEndIfNecessary(traceId);
            }
            doFetchInitialEndIfNecessary(traceId);

            merged.onFetchPartitionError(traceId, partitionId, ERROR_NOT_LEADER_FOR_PARTITION);

            if (merged.maximumOffset == HISTORICAL && merged.fetchStreams.isEmpty())
            {
                merged.doMergedReplyEndIfNecessary(traceId);
            }
        }

        private void onFetchReplyFlush(
                FlushFW flush)
        {
            final long sequence = flush.sequence();
            final long acknowledge = flush.acknowledge();
            final long traceId = flush.traceId();
            final int reserved = flush.reserved();

            assert acknowledge <= sequence;
            assert sequence >= replySeq;

            replySeq = sequence + reserved;

            assert replyAck <= replySeq;

            if (replySeq > replyAck + replyMax)
            {
                merged.doMergedCleanup(traceId);
            }
            else
            {
                final OctetsFW extension = flush.extension();
                final ExtensionFW flushEx = extension.get(extensionRO::tryWrap);

                final KafkaFlushExFW kafkaFlushEx = flushEx != null && flushEx.typeId() == kafkaTypeId ?
                        extension.get(kafkaFlushExRO::tryWrap) : null;

                merged.doMergedFetchReplyFlush(traceId, reserved, kafkaFlushEx);
            }
        }

        private void onFetchReplyAbort(
            AbortFW abort)
        {
            final long traceId = abort.traceId();

            state = StreamState.closeReply(state);

            merged.doMergedReplyAbortIfNecessary(traceId);
            doFetchInitialAbortIfNecessary(traceId);

            merged.onFetchPartitionError(traceId, partitionId, ERROR_NOT_LEADER_FOR_PARTITION);
        }

        private void doFetchReplyWindowIfNecessary(
            long traceId)
        {
            if (StreamState.replyOpened(merged.state) &&
                StreamState.replyOpening(state) &&
                !StreamState.replyClosing(state))
            {
                final int minReplyMax = merged.replyMax;
                final int minReplyNoAck = (int)(merged.replySeq - merged.replyAck);
                final long newReplyAck = Math.max(replySeq - minReplyNoAck, replyAck);

                if (newReplyAck > replyAck || minReplyMax > replyMax || !StreamState.replyOpened(state))
                {
                    replyAck = newReplyAck;
                    assert replyAck <= replySeq;

                    replyMax = minReplyMax;

                    state = StreamState.openReply(state);

                    doWindow(receiver, merged.routedId, merged.resolvedId, replyId, replySeq, replyAck, state, replyMax,
                            traceId, merged.authorization, merged.mergedReplyBudgetId, merged.replyPad, merged.replyMin);
                }
            }
        }

        private void onMergedReplyReset(
            long traceId)
        {
            if (!StreamState.initialClosing(state))
            {
                doFetchReplyResetIfNecessary(traceId);
            }
        }

        private void doFetchReplyResetIfNecessary(
            long traceId)
        {
            if (!StreamState.replyClosed(state))
            {
                doFetchReplyReset(traceId);
            }
        }

        private void doFetchReplyReset(
            long traceId)
        {
            state = StreamState.closeReply(state);

            doReset(receiver, merged.routedId, merged.resolvedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, merged.authorization, EMPTY_EXTENSION);
        }

        private void setFetchFilter(
            KafkaFilterFW.Builder builder,
            KafkaMergedFilter filter)
        {
            filter.conditions.forEach(c -> builder.conditionsItem(ci -> c.set(ci)));
        }
    }

    private final class KafkaUnmergedProduceStream
    {
        private final int partitionId;
        private final KafkaMergedStream merged;

        private int leaderId;

        private long initialId;
        private long replyId;
        private MessageConsumer receiver = NO_RECEIVER;

        private int state;

        private long initialBudgetId;
        private long initialSeq;
        private long initialAck;
        private int initialMax;
        private int initialPad;

        private long replySeq;
        private long replyAck;
        private int replyMax;

        private KafkaUnmergedProduceStream(
            int partitionId,
            int leaderId,
            KafkaMergedStream merged)
        {
            this.partitionId = partitionId;
            this.leaderId = leaderId;
            this.merged = merged;
        }

        private int initialNoAck()
        {
            return (int)(initialSeq - initialAck);
        }

        private void doProduceInitialBeginIfNecessary(
            long traceId)
        {
            if (!StreamState.initialOpening(state))
            {
                doProduceInitialBegin(traceId);
            }
        }

        private void doProduceInitialBegin(
            long traceId)
        {
            if (StreamState.closed(state))
            {
                state = 0;
            }

            assert state == 0;

            state = StreamState.openingInitial(state);

            this.initialId = supplyInitialId.applyAsLong(merged.resolvedId);
            this.replyId = supplyReplyId.applyAsLong(initialId);
            this.receiver = newStream(this::onProduceReply,
                merged.routedId, merged.resolvedId, initialId, initialSeq, initialAck, state, initialMax,
                traceId, merged.authorization, leaderId,
                ex -> ex.set((b, o, l) -> kafkaBeginExRW.wrap(b, o, l)
                        .typeId(kafkaTypeId)
                        .produce(pr -> pr
                            .transaction((String) null) // TODO: default in kafka.idl
                            .topic(merged.topic)
                            .partition(part -> part
                                .partitionId(partitionId)
                                .partitionOffset(HISTORICAL.value())))
                        .build()
                        .sizeof()));
        }

        private void doProduceInitialData(
            long traceId,
            int reserved,
            int flags,
            long budgetId,
            OctetsFW payload,
            OctetsFW extension)
        {
            Flyweight newKafkaDataEx = EMPTY_OCTETS;

            final ExtensionFW dataEx = extension.get(extensionRO::tryWrap);
            if (flags != NONE && flags != INCOMPLETE && dataEx != null)
            {
                final KafkaDataExFW kafkaDataEx = dataEx.typeId() == kafkaTypeId ?
                        extension.get(kafkaDataExRO::tryWrap) : null;

                assert kafkaDataEx != null;
                assert kafkaDataEx.kind() == KafkaFlushExFW.KIND_MERGED;
                final KafkaMergedProduceDataExFW kafkaMergedProduceDataEx = kafkaDataEx.merged().produce();
                final int deferred = kafkaMergedProduceDataEx.deferred();
                final long timestamp = kafkaMergedProduceDataEx.timestamp();
                final long producerId = kafkaMergedProduceDataEx.producerId();
                final short producerEpoch = kafkaMergedProduceDataEx.producerEpoch();
                final KafkaOffsetFW partition = kafkaMergedProduceDataEx.partition();
                final KafkaKeyFW key = kafkaMergedProduceDataEx.key();
                final Array32FW<KafkaHeaderFW> headers = kafkaMergedProduceDataEx.headers();

                final int partitionId = partition.partitionId();
                assert partitionId == DYNAMIC_PARTITION || partitionId == this.partitionId;
                final int sequence = (int) partition.partitionOffset();
                final KafkaAckMode ackMode = merged.ackMode;

                switch (flags)
                {
                case COMPLETE:
                case INIT:
                    newKafkaDataEx = kafkaDataExRW.wrap(extBuffer, 0, extBuffer.capacity())
                            .typeId(kafkaTypeId)
                            .produce(pr -> pr
                                .deferred(deferred)
                                .timestamp(timestamp)
                                .producerId(producerId)
                                .producerEpoch(producerEpoch)
                                .sequence(sequence)
                                .ackMode(a -> a.set(ackMode))
                                .key(k -> k
                                    .length(key.length())
                                    .value(key.value()))
                                .headers(hs -> headers.forEach(h -> hs
                                    .item(i -> i
                                        .nameLen(h.nameLen())
                                        .name(h.name())
                                        .valueLen(h.valueLen())
                                        .value(h.value())))))
                            .build();
                    break;
                case FIN:
                    newKafkaDataEx = kafkaDataExRW.wrap(extBuffer, 0, extBuffer.capacity())
                            .typeId(kafkaTypeId)
                            .produce(pr -> pr.headers(hs -> headers.forEach(h -> hs.item(i -> i.nameLen(h.nameLen())
                                                                                             .name(h.name())
                                                                                             .valueLen(h.valueLen())
                                                                                             .value(h.value())))))
                            .build();
                    break;
                }
            }

            doData(receiver, merged.routedId, merged.resolvedId, initialId, initialSeq, initialAck, state, initialMax,
                    traceId, merged.authorization, budgetId, reserved, flags, payload, newKafkaDataEx);

            initialSeq += reserved;

            assert initialAck <= initialSeq;
        }

        private void doProduceInitialFlush(
            long traceId,
            int reserved,
            KafkaMergedFlushExFW kafkaMergedFlushEx)
        {
            Flyweight newKafkaFlushEx = kafkaFlushExRW.wrap(extBuffer, 0, extBuffer.capacity())
                .typeId(kafkaTypeId)
                .produce(c ->
                {
                    c.partition(kafkaMergedFlushEx.fetch().partition());
                    c.key(kafkaMergedFlushEx.fetch().key());
                })
                .build();

            doFlush(receiver, merged.routedId, merged.resolvedId, initialId, initialSeq, initialAck, state, initialMax,
                traceId, merged.authorization, reserved, newKafkaFlushEx);

            initialSeq += reserved;

            assert initialAck <= initialSeq;
        }

        private void doProduceInitialEndIfNecessary(
            long traceId)
        {
            if (!StreamState.initialClosed(state))
            {
                doProduceInitialEnd(traceId);
            }
        }

        private void doProduceInitialEnd(
            long traceId)
        {
            state = StreamState.closeInitial(state);

            doEnd(receiver, merged.routedId, merged.resolvedId, initialId, initialSeq, initialAck, state, initialMax,
                    traceId, merged.authorization, EMPTY_EXTENSION);
        }

        private void doProduceInitialAbortIfNecessary(
            long traceId)
        {
            if (!StreamState.initialClosed(state))
            {
                doProduceInitialAbort(traceId);
            }
        }

        private void doProduceInitialAbort(
            long traceId)
        {
            state = StreamState.closeInitial(StreamState.abortingInitial(state));

            doAbort(receiver, merged.routedId, merged.resolvedId, initialId, initialSeq, initialAck, state, initialMax,
                    traceId, merged.authorization, EMPTY_EXTENSION);
        }

        private void onProduceInitialReset(
            ResetFW reset)
        {
            final long traceId = reset.traceId();
            final OctetsFW extension = reset.extension();

            state = StreamState.closeInitial(state);

            final KafkaResetExFW kafkaResetEx = extension.get(kafkaResetExRO::tryWrap);
            final int error = kafkaResetEx != null ? kafkaResetEx.error() : ERROR_UNKNOWN;

            doProduceReplyResetIfNecessary(traceId);

            assert StreamState.closed(state);

            merged.onProducePartitionLeaderError(traceId, partitionId, error);
        }

        private void onProduceInitialWindow(
            WindowFW window)
        {
            final long sequence = window.sequence();
            final long acknowledge = window.acknowledge();
            final int maximum = window.maximum();
            final long traceId = window.traceId();
            final long budgetId = window.budgetId();
            final int padding = window.padding();

            assert acknowledge <= sequence;
            assert sequence <= initialSeq;
            assert acknowledge >= initialAck;
            assert maximum + acknowledge >= initialMax + initialAck;

            this.initialAck = acknowledge;
            this.initialMax = maximum;
            this.initialPad = padding;
            this.initialBudgetId = budgetId;

            assert initialAck <= initialSeq;

            state = StreamState.openInitial(state);

            merged.doMergedInitialWindow(traceId, initialBudgetId);
        }

        private void onProduceReply(
            int msgTypeId,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            switch (msgTypeId)
            {
            case BeginFW.TYPE_ID:
                final BeginFW begin = beginRO.wrap(buffer, index, index + length);
                onProduceReplyBegin(begin);
                break;
            case DataFW.TYPE_ID:
                final DataFW data = dataRO.wrap(buffer, index, index + length);
                onProduceReplyData(data);
                break;
            case EndFW.TYPE_ID:
                final EndFW end = endRO.wrap(buffer, index, index + length);
                onProduceReplyEnd(end);
                break;
            case AbortFW.TYPE_ID:
                final AbortFW abort = abortRO.wrap(buffer, index, index + length);
                onProduceReplyAbort(abort);
                break;
            case FlushFW.TYPE_ID:
                final FlushFW flush = flushRO.wrap(buffer, index, index + length);
                onProduceReplyFlush(flush);
                break;
            case ResetFW.TYPE_ID:
                final ResetFW reset = resetRO.wrap(buffer, index, index + length);
                onProduceInitialReset(reset);
                break;
            case WindowFW.TYPE_ID:
                final WindowFW window = windowRO.wrap(buffer, index, index + length);
                onProduceInitialWindow(window);
                break;
            default:
                break;
            }
        }

        private void onProduceReplyFlush(
            FlushFW flush)
        {
            final long traceId = flush.traceId();
            final OctetsFW extension = flush.extension();
            final KafkaFlushExFW kafkaFlushEx = extension.get(kafkaFlushExRO::wrap);
            final KafkaProduceFlushExFW kafkaProduceFlushEx = kafkaFlushEx.produce();
            final long partitionOffset = kafkaProduceFlushEx.partition().partitionOffset();
            final long timestamp = kafkaProduceFlushEx.timestamp();

            merged.doMergedProduceReplyFlush(traceId, partitionId, partitionOffset, timestamp);
        }

        private void onProduceReplyBegin(
            BeginFW begin)
        {
            state = StreamState.openingReply(state);

            final long traceId = begin.traceId();

            merged.onProducePartitionLeaderReady(traceId, partitionId);

            doProduceReplyWindowIfNecessary(traceId);
        }

        private void onProduceReplyData(
            DataFW data)
        {
            final long sequence = data.sequence();
            final long acknowledge = data.acknowledge();
            final long traceId = data.traceId();
            final long budgetId = data.budgetId();
            final int reserved = data.reserved();

            assert budgetId == merged.mergedReplyBudgetId;

            assert acknowledge <= sequence;
            assert sequence >= replySeq;

            replySeq = sequence + reserved;

            assert replyAck <= replySeq;

            if (replySeq > replyAck + replyMax)
            {
                merged.doMergedCleanup(traceId);
            }
            else
            {
                final int flags = data.flags();
                final OctetsFW payload = data.payload();
                final OctetsFW extension = data.extension();
                final KafkaDataExFW kafkaDataEx = extension.get(kafkaDataExRO::tryWrap);

                merged.doMergedReplyData(traceId, flags, reserved, payload, kafkaDataEx);
            }
        }

        private void onProduceReplyEnd(
            EndFW end)
        {
            final long traceId = end.traceId();

            state = StreamState.closeReply(state);

            merged.doMergedReplyEndIfNecessary(traceId);

            doProduceInitialEndIfNecessary(traceId);
        }

        private void onProduceReplyAbort(
            AbortFW abort)
        {
            final long traceId = abort.traceId();

            state = StreamState.closeReply(state);

            merged.doMergedReplyAbortIfNecessary(traceId);

            doProduceInitialAbortIfNecessary(traceId);
        }

        private void doProduceReplyWindowIfNecessary(
            long traceId)
        {
            if (StreamState.replyOpened(merged.state) &&
                StreamState.replyOpening(state) &&
                !StreamState.replyClosing(state))
            {
                final int minReplyMax = merged.replyMax;
                final int minReplyNoAck = (int)(merged.replySeq - merged.replyAck);
                final long newReplyAck = Math.max(replySeq - minReplyNoAck, replyAck);

                if (newReplyAck > replyAck || minReplyMax > replyMax || !StreamState.replyOpened(state))
                {
                    replyAck = newReplyAck;
                    assert replyAck <= replySeq;

                    replyMax = minReplyMax;

                    state = StreamState.openReply(state);

                    doWindow(receiver, merged.routedId, merged.resolvedId, replyId, replySeq, replyAck, state, replyMax,
                            traceId, merged.authorization, merged.mergedReplyBudgetId, merged.replyPad, DEFAULT_MINIMUM);
                }
            }
        }

        private void doProduceReplyResetIfNecessary(
            long traceId)
        {
            if (!StreamState.replyClosed(state))
            {
                doProduceReplyReset(traceId);
            }
        }

        private void doProduceReplyReset(
            long traceId)
        {
            state = StreamState.closeReply(state);

            doReset(receiver, merged.routedId, merged.resolvedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, merged.authorization, EMPTY_EXTENSION);
        }
    }
}
