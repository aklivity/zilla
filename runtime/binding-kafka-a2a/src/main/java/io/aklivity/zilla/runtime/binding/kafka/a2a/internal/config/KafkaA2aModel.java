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
package io.aklivity.zilla.runtime.binding.kafka.a2a.internal.config;

import static io.aklivity.zilla.runtime.engine.util.Flags.COMPLETE;
import static io.aklivity.zilla.runtime.engine.util.Flags.FIN;

import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.ExpandableArrayBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.runtime.engine.model.ModelEnvelope;
import io.aklivity.zilla.runtime.engine.model.ModelHandler;
import io.aklivity.zilla.runtime.engine.model.ModelPipeline;
import io.aklivity.zilla.runtime.engine.model.ModelPipelineResult;
import io.aklivity.zilla.runtime.engine.model.ModelStatus;
import io.aklivity.zilla.runtime.engine.model.ModelTransform;
import io.aklivity.zilla.runtime.engine.util.Flags;

public final class KafkaA2aModel
{
    public static final KafkaA2aModel NONE = new KafkaA2aModel();

    private static final DirectBufferEx EMPTY_SOURCE = new UnsafeBufferEx(new byte[0]);

    private final ModelPipeline pipeline;
    private final MutableDirectBufferEx transformBuffer;
    private final ExpandableArrayBufferEx value;

    private int produced;
    private DirectBufferEx source;
    private int sourceAt;
    private int sourceLimit;

    public static KafkaA2aModel decoder(
        ModelHandler handler,
        MutableDirectBufferEx transformBuffer,
        Runnable resumed)
    {
        return handler != null
            ? new KafkaA2aModel(handler.supplyDecoder(ModelEnvelope.NONE, ModelTransform.NONE, resumed), transformBuffer)
            : NONE;
    }

    public static KafkaA2aModel encoder(
        ModelHandler handler,
        MutableDirectBufferEx transformBuffer,
        Runnable resumed)
    {
        return handler != null
            ? new KafkaA2aModel(handler.supplyEncoder(ModelEnvelope.NONE, ModelTransform.NONE, resumed), transformBuffer)
            : NONE;
    }

    private KafkaA2aModel()
    {
        this.pipeline = null;
        this.transformBuffer = null;
        this.value = null;
    }

    private KafkaA2aModel(
        ModelPipeline pipeline,
        MutableDirectBufferEx transformBuffer)
    {
        this.pipeline = pipeline;
        this.transformBuffer = transformBuffer;
        this.value = new ExpandableArrayBufferEx();
    }

    public boolean active()
    {
        return pipeline != null;
    }

    public ModelStatus transform(
        long traceId,
        long bindingId,
        long authorization,
        DirectBufferEx data,
        int index,
        int limit)
    {
        produced = 0;
        source = data;
        sourceAt = index;
        sourceLimit = limit;

        return drive(traceId, bindingId, authorization, COMPLETE);
    }

    public ModelStatus resume(
        long traceId,
        long bindingId,
        long authorization)
    {
        source = EMPTY_SOURCE;
        sourceAt = 0;
        sourceLimit = 0;

        return drive(traceId, bindingId, authorization, Flags.NONE);
    }

    public DirectBufferEx buffer()
    {
        return value;
    }

    public int produced()
    {
        return produced;
    }

    private ModelStatus drive(
        long traceId,
        long bindingId,
        long authorization,
        int flags)
    {
        int callFlags = flags;
        ModelStatus status = null;

        while (status == null)
        {
            final ModelPipelineResult result = pipeline.transform(traceId, bindingId, authorization, callFlags,
                source, sourceAt, sourceLimit, transformBuffer, 0, transformBuffer.capacity());

            if (result.produced() > 0)
            {
                value.putBytes(produced, transformBuffer, 0, result.produced());
                produced += result.produced();
            }

            sourceAt += result.consumed();

            switch (result.status())
            {
            case OVERFLOW:
                callFlags = FIN;
                break;
            case COMPLETE:
                pipeline.reset();
                status = ModelStatus.COMPLETE;
                break;
            case SUSPENDED:
                status = ModelStatus.SUSPENDED;
                break;
            default:
                pipeline.reset();
                status = ModelStatus.REJECTED;
                break;
            }
        }

        return status;
    }
}
