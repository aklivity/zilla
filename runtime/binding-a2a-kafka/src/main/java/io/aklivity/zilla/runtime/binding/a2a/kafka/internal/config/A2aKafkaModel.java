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
package io.aklivity.zilla.runtime.binding.a2a.kafka.internal.config;

import static io.aklivity.zilla.runtime.engine.util.Flags.FIN;
import static io.aklivity.zilla.runtime.engine.util.Flags.INIT;
import static io.aklivity.zilla.runtime.engine.util.Flags.hasFin;

import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.ExpandableArrayBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.engine.model.ModelEnvelope;
import io.aklivity.zilla.runtime.engine.model.ModelHandler;
import io.aklivity.zilla.runtime.engine.model.ModelPipeline;
import io.aklivity.zilla.runtime.engine.model.ModelPipelineResult;
import io.aklivity.zilla.runtime.engine.model.ModelStatus;
import io.aklivity.zilla.runtime.engine.model.ModelTransform;

public final class A2aKafkaModel
{
    public static final A2aKafkaModel NONE = new A2aKafkaModel();

    @FunctionalInterface
    public interface Output
    {
        void accept(
            DirectBufferEx buffer,
            int index,
            int length);
    }

    public static final class Result
    {
        private ModelStatus status;
        private int consumed;
        private int produced;

        public ModelStatus status()
        {
            return status;
        }

        public int consumed()
        {
            return consumed;
        }

        public int produced()
        {
            return produced;
        }

        private Result set(
            ModelStatus status,
            int consumed,
            int produced)
        {
            this.status = status;
            this.consumed = consumed;
            this.produced = produced;
            return this;
        }
    }

    private static final DirectBufferEx EMPTY = new ExpandableArrayBufferEx(0);

    private final ModelPipeline pipeline;
    private final MutableDirectBufferEx transformBuffer;
    private final ExpandableArrayBufferEx carry;
    private final Result result;

    private int carried;
    private int suspendedFlags;

    public static A2aKafkaModel encoder(
        ModelHandler handler,
        MutableDirectBufferEx transformBuffer,
        Runnable resumed)
    {
        return handler != null
            ? new A2aKafkaModel(handler.supplyEncoder(ModelEnvelope.NONE, ModelTransform.NONE, resumed), transformBuffer)
            : NONE;
    }

    public static A2aKafkaModel reader(
        ModelHandler handler,
        MutableDirectBufferEx transformBuffer,
        Runnable resumed)
    {
        return handler != null
            ? new A2aKafkaModel(handler.supplyDecoder(ModelEnvelope.NONE, ModelTransform.NONE, resumed), transformBuffer)
            : NONE;
    }

    private A2aKafkaModel()
    {
        this.pipeline = null;
        this.transformBuffer = null;
        this.carry = null;
        this.result = null;
    }

    private A2aKafkaModel(
        ModelPipeline pipeline,
        MutableDirectBufferEx transformBuffer)
    {
        this.pipeline = pipeline;
        this.transformBuffer = transformBuffer;
        this.carry = new ExpandableArrayBufferEx();
        this.result = new Result();
    }

    public boolean identity()
    {
        return pipeline == null;
    }

    public Result transform(
        long traceId,
        long bindingId,
        long authorization,
        int flags,
        DirectBufferEx data,
        int index,
        int limit,
        Output next)
    {
        final int inputLength = limit - index;

        DirectBufferEx src = data;
        int srcAt = index;
        int srcLimit = limit;
        if (carried > 0)
        {
            carry.putBytes(carried, data, index, inputLength);
            src = carry;
            srcAt = 0;
            srcLimit = carried + inputLength;
            carried = 0;
        }

        return drive(traceId, bindingId, authorization, flags, src, srcAt, srcLimit, inputLength, next);
    }

    public Result resume(
        long traceId,
        long bindingId,
        long authorization,
        Output next)
    {
        return drive(traceId, bindingId, authorization, suspendedFlags, EMPTY, 0, 0, 0, next);
    }

    public void reset()
    {
        if (pipeline != null)
        {
            pipeline.reset();
        }
        carried = 0;
        suspendedFlags = 0;
    }

    private Result drive(
        long traceId,
        long bindingId,
        long authorization,
        int flags,
        DirectBufferEx src,
        int srcIndex,
        int srcLimit,
        int inputLength,
        Output next)
    {
        int callFlags = flags;
        int srcAt = srcIndex;
        int total = 0;
        ModelStatus finalStatus = null;

        while (finalStatus == null)
        {
            final ModelPipelineResult step = pipeline.transform(traceId, bindingId, authorization, callFlags,
                src, srcAt, srcLimit, transformBuffer, 0, transformBuffer.capacity());
            final ModelStatus status = step.status();
            final int consumed = step.consumed();
            final int produced = step.produced();

            if (produced > 0)
            {
                next.accept(transformBuffer, 0, produced);
                total += produced;
            }

            if (status == ModelStatus.REJECTED || status == ModelStatus.UNDERFLOW && hasFin(callFlags))
            {
                reset();
                finalStatus = ModelStatus.REJECTED;
            }
            else if (status == ModelStatus.COMPLETE && hasFin(callFlags))
            {
                reset();
                finalStatus = ModelStatus.COMPLETE;
            }
            else if (status == ModelStatus.SUSPENDED)
            {
                suspendedFlags = callFlags & FIN;
                finalStatus = ModelStatus.SUSPENDED;
            }
            else if (status == ModelStatus.COMPLETE)
            {
                pipeline.reset();
                finalStatus = ModelStatus.UNDERFLOW;
            }
            else if (status == ModelStatus.UNDERFLOW || consumed == 0 && produced == 0)
            {
                final int tailAt = srcAt + consumed;
                final int tailLength = srcLimit - tailAt;
                if (tailLength > 0)
                {
                    carry.putBytes(0, src, tailAt, tailLength);
                }
                carried = tailLength;
                finalStatus = ModelStatus.UNDERFLOW;
            }
            else
            {
                srcAt += consumed;
                callFlags &= ~INIT;
            }
        }

        return result.set(finalStatus, inputLength, total);
    }
}
