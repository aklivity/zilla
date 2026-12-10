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
package io.aklivity.zilla.runtime.common.lang;

import java.lang.foreign.MemorySegment;

import javax.net.ssl.SSLEngine;
import javax.net.ssl.SSLEngineResult;
import javax.net.ssl.SSLException;

/**
 * An {@link SSLEngine} that also wraps and unwraps directly between {@link MemorySegment} regions, so that
 * callers holding off-heap or heap memory need not create {@link java.nio.ByteBuffer} views per call.
 * <p>
 * Each region is addressed by a segment, an offset and a length. A call consumes from the source region and
 * produces into the destination region, reporting the counts through the returned {@link SSLEngineResult}.
 * Implementations are not thread safe, as is the case for {@link SSLEngine}.
 */
public abstract class SSLEngineEx extends SSLEngine
{
    /**
     * Encodes application data from the source region into at most one TLS record in the destination region.
     *
     * @param src        the application data segment
     * @param srcOffset  the offset of the application data within {@code src}
     * @param srcLength  the number of application data bytes available
     * @param dst        the segment receiving the TLS record
     * @param dstOffset  the offset within {@code dst} at which the TLS record is written
     * @param dstLength  the number of bytes available for the TLS record
     * @return the result, whose consumed and produced counts are relative to the source and destination regions
     * @throws SSLException  if the engine fails to encode
     */
    public abstract SSLEngineResult wrap(
        MemorySegment src,
        long srcOffset,
        int srcLength,
        MemorySegment dst,
        long dstOffset,
        int dstLength) throws SSLException;

    /**
     * Decodes at most one TLS record from the source region into the destination region.
     *
     * @param src        the segment holding the TLS record
     * @param srcOffset  the offset of the TLS record within {@code src}
     * @param srcLength  the number of TLS record bytes available
     * @param dst        the segment receiving the application data
     * @param dstOffset  the offset within {@code dst} at which the application data is written
     * @param dstLength  the number of bytes available for the application data
     * @return the result, whose consumed and produced counts are relative to the source and destination regions
     * @throws SSLException  if the engine fails to decode
     */
    public abstract SSLEngineResult unwrap(
        MemorySegment src,
        long srcOffset,
        int srcLength,
        MemorySegment dst,
        long dstOffset,
        int dstLength) throws SSLException;

    /**
     * Returns the engine as an {@code SSLEngineEx}, adapting it to the segment based methods when it is not one.
     *
     * @param engine  the engine
     * @return {@code engine} if it is already an {@code SSLEngineEx}, otherwise an adapter that delegates to it
     */
    public static SSLEngineEx of(
        SSLEngine engine)
    {
        return engine instanceof SSLEngineEx ex ? ex : new SSLEngineAdapter(engine);
    }
}
