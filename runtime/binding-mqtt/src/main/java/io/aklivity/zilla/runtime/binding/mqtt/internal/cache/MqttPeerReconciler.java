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
package io.aklivity.zilla.runtime.binding.mqtt.internal.cache;

import java.util.Iterator;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.LongFunction;
import java.util.function.ToLongFunction;

public final class MqttPeerReconciler
{
    private MqttPeerReconciler()
    {
    }

    public static <S> void reconcile(
        List<S> streams,
        ToLongFunction<S> ownerOf,
        long[] owners,
        LongFunction<S> opener,
        Consumer<S> closer)
    {
        final Iterator<S> iterator = streams.iterator();
        while (iterator.hasNext())
        {
            final S stream = iterator.next();
            if (!contains(owners, ownerOf.applyAsLong(stream)))
            {
                iterator.remove();
                closer.accept(stream);
            }
        }

        for (long owner : owners)
        {
            if (!hasStream(streams, ownerOf, owner))
            {
                streams.add(opener.apply(owner));
            }
        }
    }

    private static boolean contains(
        long[] owners,
        long owner)
    {
        boolean found = false;

        for (int index = 0; index < owners.length && !found; index++)
        {
            found = owners[index] == owner;
        }

        return found;
    }

    private static <S> boolean hasStream(
        List<S> streams,
        ToLongFunction<S> ownerOf,
        long owner)
    {
        boolean found = false;

        for (int index = 0; index < streams.size() && !found; index++)
        {
            found = ownerOf.applyAsLong(streams.get(index)) == owner;
        }

        return found;
    }
}
