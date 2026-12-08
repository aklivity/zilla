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

package io.aklivity.zilla.runtime.binding.llm.internal.stream;

import java.util.Arrays;
import java.util.function.Predicate;
import java.util.function.Supplier;

import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.runtime.common.json.JsonGeneratorEx;
import io.aklivity.zilla.runtime.common.json.JsonGeneratorEx.Completion;

final class LlmControlHold
{
    @FunctionalInterface
    interface Reference
    {
        void accept(
            int offset,
            int length);
    }

    private static final int NONE = -1;
    private static final DirectBufferEx EMPTY = new UnsafeBufferEx(new byte[0]);
    private static final int INITIAL_CAPACITY = 16;
    private static final int KEY_FRAMING = 4;

    private Supplier<MutableDirectBufferEx> store;

    private String[] names;
    private int[] offsets;
    private int[] lengths;
    private int[] kinds;
    private int count;
    private int limit;
    private int open;
    private int stageFrom = NONE;
    private int regionFrom = NONE;
    private boolean failed;

    LlmControlHold()
    {
        this.open = NONE;
    }

    LlmControlHold(
        Supplier<MutableDirectBufferEx> store)
    {
        this.store = store;
        this.open = NONE;
    }

    void bind(
        Supplier<MutableDirectBufferEx> store)
    {
        this.store = store;
    }

    boolean begin(
        String name)
    {
        return begin(name, 0);
    }

    boolean begin(
        String name,
        int kind)
    {
        final boolean stored = store.get() != null;

        failed |= !stored;

        if (stored)
        {
            if (names == null)
            {
                names = new String[INITIAL_CAPACITY];
                offsets = new int[INITIAL_CAPACITY];
                lengths = new int[INITIAL_CAPACITY];
                kinds = new int[INITIAL_CAPACITY];
            }
            else if (count == names.length)
            {
                names = Arrays.copyOf(names, count << 1);
                offsets = Arrays.copyOf(offsets, count << 1);
                lengths = Arrays.copyOf(lengths, count << 1);
                kinds = Arrays.copyOf(kinds, count << 1);
            }

            names[count] = name;
            offsets[count] = limit;
            lengths[count] = 0;
            kinds[count] = kind;
            open = count;
        }

        return stored;
    }

    boolean put(
        DirectBufferEx buffer,
        int offset,
        int length)
    {
        final MutableDirectBufferEx held = store.get();
        final boolean fits = held != null && limit + length <= held.capacity();

        failed |= !fits;

        if (fits)
        {
            held.putBytes(limit, buffer, offset, length);
            limit += length;
            lengths[open] += length;
        }

        return fits;
    }

    boolean stage(
        DirectBufferEx buffer,
        int offset,
        int length)
    {
        final MutableDirectBufferEx held = store.get();
        final boolean fits = held != null && limit + length <= held.capacity();

        failed |= !fits;

        if (fits)
        {
            if (stageFrom == NONE)
            {
                stageFrom = limit;
            }

            held.putBytes(limit, buffer, offset, length);
            limit += length;
        }

        return fits;
    }

    MutableDirectBufferEx reserve()
    {
        return store.get();
    }

    int room()
    {
        final MutableDirectBufferEx held = store.get();

        return held != null ? held.capacity() - limit : 0;
    }

    int limit()
    {
        return limit;
    }

    void commit(
        int length)
    {
        if (stageFrom == NONE)
        {
            stageFrom = limit;
        }

        limit += length;
    }

    void commitPut(
        int length)
    {
        limit += length;
        lengths[open] += length;
    }

    void fail()
    {
        failed = true;
    }

    int stageFrom()
    {
        return stageFrom;
    }

    int staged()
    {
        return stageFrom == NONE ? 0 : limit - stageFrom;
    }

    void unstage()
    {
        if (stageFrom != NONE)
        {
            limit = stageFrom;
            stageFrom = NONE;
        }
    }

    boolean openRegion()
    {
        final boolean opened = regionFrom != NONE || store.get() != null && stageFrom == NONE;

        if (opened && regionFrom == NONE)
        {
            regionFrom = limit;
        }

        return opened;
    }

    boolean regionOpen()
    {
        return regionFrom != NONE;
    }

    int regionOffset()
    {
        return regionFrom == NONE ? 0 : regionFrom;
    }

    int regionLength()
    {
        return regionFrom == NONE ? 0 : limit - regionFrom;
    }

    void commitRegion(
        int length)
    {
        limit += length;
    }

    void closeRegion()
    {
        if (regionFrom != NONE)
        {
            limit = regionFrom;
            regionFrom = NONE;
        }
    }

    String end()
    {
        String name = null;

        if (open != NONE)
        {
            name = names[open];
            count++;
            open = NONE;
        }

        return name;
    }

    boolean failed()
    {
        return failed;
    }

    int count()
    {
        return count;
    }

    int held()
    {
        return limit;
    }

    int indexOf(
        String name)
    {
        int found = NONE;

        for (int index = count - 1; found == NONE && index >= 0; index--)
        {
            found = names[index].equals(name) ? index : NONE;
        }

        return found;
    }

    String name(
        int index)
    {
        return names[index];
    }

    DirectBufferEx buffer()
    {
        return store.get();
    }

    int offset(
        int index)
    {
        return offsets[index];
    }

    int length(
        int index)
    {
        return lengths[index];
    }

    void write(
        JsonGeneratorEx generator,
        Predicate<String> included)
    {
        write(generator, 0, included);
    }

    void write(
        JsonGeneratorEx generator,
        int kind,
        Predicate<String> included)
    {
        for (int index = 0; index < count; index++)
        {
            if (kinds[index] == kind && included.test(names[index]))
            {
                generator.writeKey(names[index]);
                generator.writeRaw(store.get(), offsets[index], lengths[index]);
            }
        }
    }

    int writeSize(
        int kind,
        Predicate<String> included)
    {
        int size = 0;

        for (int index = 0; index < count; index++)
        {
            if (kinds[index] == kind && included.test(names[index]))
            {
                size += KEY_FRAMING + MutableDirectBufferEx.utf8Length(names[index], 0, names[index].length()) + lengths[index];
            }
        }

        return size;
    }

    void reference(
        JsonGeneratorEx generator,
        int kind,
        Predicate<String> included,
        Reference reference)
    {
        for (int index = 0; index < count; index++)
        {
            if (kinds[index] == kind && included.test(names[index]))
            {
                generator.writeKey(names[index]);
                generator.writeSegment(EMPTY, 0, 0, Completion.INCOMPLETE);
                reference.accept(offsets[index], lengths[index]);
                generator.writeSegment(EMPTY, 0, 0, Completion.COMPLETE);
            }
        }
    }

    void reset()
    {
        count = 0;
        limit = 0;
        open = NONE;
        stageFrom = NONE;
        regionFrom = NONE;
        failed = false;
    }
}
