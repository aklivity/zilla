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

import java.util.Collection;

import io.aklivity.zilla.runtime.common.json.view.JsonStringView;

final class LlmReasoningScanner
{
    interface Visitor
    {
        void text(
            JsonStringView chars,
            int from,
            int to);

        void reasoningBegin(
            String tag);

        void reasoning(
            JsonStringView chars,
            int from,
            int to);

        void reasoningEnd();
    }

    static final int IDLE = 0;
    static final int RUN = 1;
    static final int RELEASE = 2;
    static final int BEGIN = 3;
    static final int END = 4;

    private static final int OUTSIDE = -1;
    private static final char DELIMITER_START = '<';
    private static final Delimiters DEFAULT_DELIMITERS = new Delimiters(LlmReasoningTags.DEFAULTS);

    private final String[] tags;
    private final char[][] openDelimiters;
    private final char[][] closeDelimiters;
    private final char[] held;
    private final JsonStringView heldChars;
    private final int minBlock;

    private int heldLength;
    private int inside;
    private int releasing;
    private int event;
    private int eventTag;
    private int runTo;
    private int taken;

    LlmReasoningScanner(
        Collection<String> tags)
    {
        final Delimiters delimiters = tags == LlmReasoningTags.DEFAULTS ? DEFAULT_DELIMITERS : new Delimiters(tags);

        this.tags = delimiters.tags;
        this.openDelimiters = delimiters.open;
        this.closeDelimiters = delimiters.close;
        this.minBlock = delimiters.minBlock;
        this.held = new char[delimiters.capacity];
        this.heldChars = new HeldChars();
        this.inside = OUTSIDE;
    }

    int minBlock()
    {
        return minBlock;
    }

    int pending()
    {
        return heldLength;
    }

    int capacity()
    {
        return held.length;
    }

    String tag()
    {
        return inside != OUTSIDE ? tags[inside] : null;
    }

    void begin()
    {
        heldLength = 0;
        inside = OUTSIDE;
        releasing = 0;
        event = IDLE;
    }

    boolean reasoning()
    {
        return inside != OUTSIDE;
    }

    int step(
        JsonStringView chars,
        int from,
        int to)
    {
        int kind = releasing > 0 ? RELEASE : event;

        taken = 0;

        if (kind == IDLE && from < to)
        {
            final char next = chars.charAt(from);

            if (heldLength == 0 && next != DELIMITER_START)
            {
                int index = from + 1;
                while (index < to && chars.charAt(index) != DELIMITER_START)
                {
                    index++;
                }

                runTo = index;
                kind = RUN;
            }
            else
            {
                hold(next);
                kind = releasing > 0 ? RELEASE : event;
            }
        }

        return kind;
    }

    int taken()
    {
        return taken;
    }

    int runTo()
    {
        return runTo;
    }

    int releasing()
    {
        return releasing;
    }

    boolean drained()
    {
        return releasing == 0 && event == IDLE;
    }

    JsonStringView released()
    {
        return heldChars;
    }

    void released(
        int count)
    {
        heldLength -= count;
        releasing -= count;
        System.arraycopy(held, count, held, 0, heldLength);
    }

    void settled()
    {
        heldLength = 0;
        inside = event == BEGIN ? eventTag : OUTSIDE;
        event = IDLE;
    }

    void finish()
    {
        if (event == IDLE)
        {
            releasing = heldLength;
            event = inside != OUTSIDE ? END : IDLE;
        }
    }

    void accept(
        JsonStringView chars,
        int from,
        int to,
        Visitor visitor)
    {
        int run = from;
        int index = from;

        while (index < to)
        {
            final char next = chars.charAt(index);

            if (heldLength == 0 && next != DELIMITER_START)
            {
                index++;
            }
            else
            {
                emit(visitor, chars, run, index);
                run = absorb(visitor, next) ? index + 1 : index;
                index++;
            }
        }

        emit(visitor, chars, run, to);
    }

    void flush(
        Visitor visitor)
    {
        emit(visitor, heldChars, 0, heldLength);
        heldLength = 0;
    }

    void end(
        Visitor visitor)
    {
        flush(visitor);

        if (inside != OUTSIDE)
        {
            visitor.reasoningEnd();
        }

        begin();
    }

    private void hold(
        char next)
    {
        held[heldLength] = next;

        final int length = heldLength + 1;
        int shift = 0;
        while (shift < length - 1 && candidate(shift, length) == OUTSIDE)
        {
            shift++;
        }

        final int match = candidate(shift, length);
        final boolean absorbed = shift < length - 1 || match != OUTSIDE;

        if (absorbed)
        {
            taken = 1;
            heldLength = length;
            releasing = shift;

            if (length - shift == delimiters()[match].length)
            {
                event = inside == OUTSIDE ? BEGIN : END;
                eventTag = match;
            }
        }
        else
        {
            releasing = heldLength;
        }
    }

    private boolean absorb(
        Visitor visitor,
        char next)
    {
        held[heldLength] = next;

        final int length = heldLength + 1;
        int shift = 0;
        while (shift < length - 1 && candidate(shift, length) == OUTSIDE)
        {
            shift++;
        }

        final boolean absorbed = shift < length - 1 || candidate(shift, length) != OUTSIDE;
        final int released = absorbed ? shift : heldLength;

        emit(visitor, heldChars, 0, released);
        heldLength = absorbed ? length - shift : 0;
        System.arraycopy(held, released, held, 0, heldLength);

        if (absorbed)
        {
            final int match = candidate(0, heldLength);
            final char[] delimiter = delimiters()[match];

            if (heldLength == delimiter.length)
            {
                heldLength = 0;

                if (inside == OUTSIDE)
                {
                    inside = match;
                    visitor.reasoningBegin(tags[match]);
                }
                else
                {
                    inside = OUTSIDE;
                    visitor.reasoningEnd();
                }
            }
        }

        return absorbed;
    }

    private int candidate(
        int from,
        int to)
    {
        final char[][] delimiters = delimiters();
        final int first = inside == OUTSIDE ? 0 : inside;
        final int last = inside == OUTSIDE ? delimiters.length : inside + 1;

        int match = OUTSIDE;
        for (int index = first; match == OUTSIDE && index < last; index++)
        {
            final char[] delimiter = delimiters[index];
            final int length = to - from;

            if (length <= delimiter.length)
            {
                int offset = 0;
                while (offset < length && held[from + offset] == delimiter[offset])
                {
                    offset++;
                }

                if (offset == length)
                {
                    match = index;
                }
            }
        }

        return match;
    }

    private char[][] delimiters()
    {
        return inside == OUTSIDE ? openDelimiters : closeDelimiters;
    }

    private void emit(
        Visitor visitor,
        JsonStringView chars,
        int from,
        int to)
    {
        if (to > from)
        {
            if (inside == OUTSIDE)
            {
                visitor.text(chars, from, to);
            }
            else
            {
                visitor.reasoning(chars, from, to);
            }
        }
    }

    private final class HeldChars implements JsonStringView
    {
        private final JsonStringView.Decoded decoded = new JsonStringView.Decoded();

        @Override
        public int length()
        {
            return held.length;
        }

        @Override
        public char charAt(
            int index)
        {
            return held[index];
        }

        @Override
        public CharSequence subSequence(
            int start,
            int end)
        {
            return new String(held, start, end - start);
        }

        @Override
        public Kind kind()
        {
            return Kind.DECODED;
        }

        @Override
        public int transferLength(
            int fromChar,
            int toChar)
        {
            return decoded.wrap(this).transferLength(fromChar, toChar);
        }

        @Override
        public int transferTo(
            int fromChar,
            int toChar,
            TransferTarget target)
        {
            return decoded.wrap(this).transferTo(fromChar, toChar, target);
        }

        @Override
        public String toString()
        {
            return new String(held, 0, heldLength);
        }
    }

    private static final class Delimiters
    {
        private final String[] tags;
        private final char[][] open;
        private final char[][] close;
        private final int capacity;
        private final int minBlock;

        private Delimiters(
            Collection<String> tags)
        {
            this.tags = tags.toArray(String[]::new);
            this.open = new char[this.tags.length][];
            this.close = new char[this.tags.length][];

            int capacity = 0;
            int minBlock = Integer.MAX_VALUE;
            for (int index = 0; index < this.tags.length; index++)
            {
                open[index] = ("<" + this.tags[index] + ">").toCharArray();
                close[index] = ("</" + this.tags[index] + ">").toCharArray();
                capacity = Math.max(capacity, close[index].length);
                minBlock = Math.min(minBlock, open[index].length + close[index].length);
            }

            this.capacity = capacity;
            this.minBlock = minBlock;
        }
    }
}
