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

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.nullValue;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.junit.Test;

import io.aklivity.zilla.runtime.common.json.view.JsonStringView;

public class LlmReasoningScannerTest
{
    private static final String[] STEP_CORPUS =
    {
        "plain 1 < 2 > 0",
        "Sure. <think>plan</think>Done",
        "ab <t<thinking>x</thinking> c <reas<reason>z</reason>",
        "<<think>x</think>",
        "x<thi",
        "<think>unclosed",
        "<think>a<b</think>",
        "</think>stray",
        "<think></think>",
        "a</think>b<think>c</think>d<think>e",
        "<thinking>x</thinking><think>y</think>"
    };

    private final JsonStringView.Decoded decoded = new JsonStringView.Decoded();

    private final LlmReasoningScanner scanner = new LlmReasoningScanner(LlmReasoningTags.DEFAULTS);
    private final List<String> pieces = new ArrayList<>();
    private final LlmReasoningScanner.Visitor visitor = new LlmReasoningScanner.Visitor()
    {
        @Override
        public void text(
            JsonStringView chars,
            int from,
            int to)
        {
            pieces.add("text:" + chars.subSequence(from, to));
        }

        @Override
        public void reasoningBegin(
            String tag)
        {
            pieces.add("begin:" + tag);
        }

        @Override
        public void reasoning(
            JsonStringView chars,
            int from,
            int to)
        {
            pieces.add("reasoning:" + chars.subSequence(from, to));
        }

        @Override
        public void reasoningEnd()
        {
            pieces.add("end");
        }
    };

    @Test
    public void shouldPassTextWithoutDelimiters()
    {
        scanner.begin();
        accept("plain 1 < 2 > 0");
        scanner.end(visitor);

        assertThat(merged(pieces), contains("text:plain 1 < 2 > 0"));
    }

    @Test
    public void shouldSplitBlockAmongText()
    {
        scanner.begin();
        accept("Sure. <think>plan</think>Done");
        scanner.end(visitor);

        assertThat(pieces, contains("text:Sure. ", "begin:think", "reasoning:plan", "end", "text:Done"));
    }

    @Test
    public void shouldRecognizeEveryDefaultTag()
    {
        for (String tag : LlmReasoningTags.DEFAULTS)
        {
            pieces.clear();
            scanner.begin();
            accept("<" + tag + ">x</" + tag + ">y");
            scanner.end(visitor);

            assertThat(tag, pieces, contains("begin:" + tag, "reasoning:x", "end", "text:y"));
        }
    }

    @Test
    public void shouldRecognizeOnlyConfiguredTags()
    {
        final LlmReasoningScanner scanner = new LlmReasoningScanner(Set.of("scratchpad"));
        scanner.begin();
        accept(scanner, "<think>x</think><scratchpad>y</scratchpad>");
        scanner.end(visitor);

        assertThat(merged(pieces), contains("text:<think>x</think>", "begin:scratchpad", "reasoning:y", "end"));
    }

    @Test
    public void shouldSplitSeveralBlocksWithDifferentTags()
    {
        scanner.begin();
        accept("A<think>x</think>B<reasoning>y</reasoning>C");
        scanner.end(visitor);

        assertThat(pieces, contains("text:A", "begin:think", "reasoning:x", "end",
            "text:B", "begin:reasoning", "reasoning:y", "end", "text:C"));
    }

    @Test
    public void shouldDistinguishTagsSharingPrefix()
    {
        scanner.begin();
        accept("<thinking>x</thinking><think>y</think>");
        scanner.end(visitor);

        assertThat(pieces, contains("begin:thinking", "reasoning:x", "end", "begin:think", "reasoning:y", "end"));
    }

    @Test
    public void shouldCloseOnlyWithOpeningTag()
    {
        scanner.begin();
        accept("<think>x</reasoning>y</think>z");
        scanner.end(visitor);

        assertThat(merged(pieces), contains("begin:think", "reasoning:x</reasoning>y", "end", "text:z"));
    }

    @Test
    public void shouldHoldOpeningDelimiterSplitAcrossFrames()
    {
        scanner.begin();
        accept("a <thi");
        accept("nk>x</think>b");
        scanner.end(visitor);

        assertThat(pieces, contains("text:a ", "begin:think", "reasoning:x", "end", "text:b"));
    }

    @Test
    public void shouldHoldClosingDelimiterSplitAcrossFrames()
    {
        scanner.begin();
        accept("<think>Let me th");
        accept("ink.</thi");
        accept("nk>Hello");
        scanner.end(visitor);

        assertThat(pieces, contains("begin:think", "reasoning:Let me th", "reasoning:ink.", "end", "text:Hello"));
    }

    @Test
    public void shouldReleaseHeldPrefixWhenDelimiterDoesNotComplete()
    {
        scanner.begin();
        accept("a <thi");
        accept("s is");
        scanner.end(visitor);

        assertThat(pieces, contains("text:a ", "text:<thi", "text:s is"));
    }

    @Test
    public void shouldRestartDelimiterAfterNearMiss()
    {
        scanner.begin();
        accept("<t<think>x</think>");
        scanner.end(visitor);

        assertThat(pieces, contains("text:<t", "begin:think", "reasoning:x", "end"));
    }

    @Test
    public void shouldNormalizeUnclosedBlockToClosed()
    {
        scanner.begin();
        accept("<think>plan");
        scanner.end(visitor);

        assertThat(pieces, contains("begin:think", "reasoning:plan", "end"));
    }

    @Test
    public void shouldReleaseHeldClosingPrefixAsReasoningAtEnd()
    {
        scanner.begin();
        accept("<think>plan</thi");
        scanner.end(visitor);

        assertThat(pieces, contains("begin:think", "reasoning:plan", "reasoning:</thi", "end"));
    }

    @Test
    public void shouldReleaseHeldOpeningPrefixAsTextAtEnd()
    {
        scanner.begin();
        accept("hi <thi");
        scanner.end(visitor);

        assertThat(pieces, contains("text:hi ", "text:<thi"));
    }

    @Test
    public void shouldFlushHeldOpeningPrefixAsTextAndScanOn()
    {
        scanner.begin();
        accept("a <thi");
        scanner.flush(visitor);
        accept("nk>x");
        scanner.end(visitor);

        assertThat(merged(pieces), contains("text:a <think>x"));
    }

    @Test
    public void shouldFlushHeldClosingPrefixAsReasoningAndKeepBlockOpen()
    {
        scanner.begin();
        accept("<think>x</thi");
        scanner.flush(visitor);
        accept("y</think>z");
        scanner.end(visitor);

        assertThat(merged(pieces), contains("begin:think", "reasoning:x</thiy", "end", "text:z"));
    }

    @Test
    public void shouldKeepBlockOpenAcrossFrames()
    {
        scanner.begin();
        accept("<think>x");
        scanner.flush(visitor);
        accept("y");
        scanner.flush(visitor);
        accept("</think>z");
        scanner.end(visitor);

        assertThat(merged(pieces), contains("begin:think", "reasoning:xy", "end", "text:z"));
    }

    @Test
    public void shouldExposeTagWhileInsideBlock()
    {
        scanner.begin();
        assertThat(scanner.tag(), nullValue());
        accept("<think>x");
        assertThat(scanner.tag(), equalTo("think"));
        accept("</think>");
        assertThat(scanner.tag(), nullValue());
    }

    @Test
    public void shouldReportShortestBlockLength()
    {
        assertThat(new LlmReasoningScanner(Set.of("think", "ab")).minBlock(), equalTo(9));
    }

    @Test
    public void shouldEmitEmptyBlock()
    {
        scanner.begin();
        accept("<think></think>");
        scanner.end(visitor);

        assertThat(pieces, contains("begin:think", "end"));
    }

    @Test
    public void shouldEmitNothingForEmptyPayload()
    {
        scanner.begin();
        accept("");
        scanner.end(visitor);

        assertThat(pieces, empty());
    }

    @Test
    public void shouldScanAgainAfterBegin()
    {
        scanner.begin();
        accept("<think>x");
        scanner.end(visitor);
        scanner.begin();
        accept("<reasoning>y</reasoning>z");
        scanner.end(visitor);

        assertThat(pieces, contains("begin:think", "reasoning:x", "end", "begin:reasoning", "reasoning:y", "end", "text:z"));
    }

    @Test
    public void shouldPassNonAsciiTextAroundBlocks()
    {
        scanner.begin();
        accept("caf\u00e9 \ud83d\ude00 <think>pl\u00e0n \u20ac</think>d\u00f4ne");
        scanner.end(visitor);

        assertThat(merged(pieces), contains("text:caf\u00e9 \ud83d\ude00 ", "begin:think", "reasoning:pl\u00e0n \u20ac", "end",
            "text:d\u00f4ne"));
    }

    @Test
    public void shouldReportRangesOfTheSourceText()
    {
        final List<String> ranges = new ArrayList<>();
        final LlmReasoningScanner.Visitor visitor = new LlmReasoningScanner.Visitor()
        {
            @Override
            public void text(
                JsonStringView chars,
                int from,
                int to)
            {
                ranges.add("text:" + from + "-" + to);
            }

            @Override
            public void reasoningBegin(
                String tag)
            {
            }

            @Override
            public void reasoning(
                JsonStringView chars,
                int from,
                int to)
            {
                ranges.add("reasoning:" + from + "-" + to);
            }

            @Override
            public void reasoningEnd()
            {
            }
        };

        scanner.begin();
        scanner.accept(decoded.wrap("Sure. <think>plan</think>Done"), 0, 29, visitor);
        scanner.end(visitor);

        assertThat(ranges, contains("text:0-6", "reasoning:13-17", "text:25-29"));
    }

    @Test
    public void shouldProduceSameSequenceForEveryFrameSize()
    {
        final String text = "ab <t<thinking>x</thin</think>y</thinking> c <reas<reason>z</reason>";
        final List<String> expected = merged(scan(text, text.length()));

        for (int size = 1; size < text.length(); size++)
        {
            assertThat("size " + size, merged(scan(text, size)), contains(expected.toArray()));
        }
    }

    @Test
    public void shouldStepSameSequenceForEveryFrameAndTakeSize()
    {
        for (String text : STEP_CORPUS)
        {
            final List<String> expected = merged(scan(text, text.length()));

            for (int size = 1; size <= text.length(); size++)
            {
                for (int take : new int[] {1, 2, 3, Integer.MAX_VALUE})
                {
                    assertThat(text + " size " + size + " take " + take,
                        merged(step(text, size, take)), contains(expected.toArray()));
                }
            }
        }
    }

    @Test
    public void shouldStepRunUpToDelimiterStart()
    {
        scanner.begin();

        final JsonStringView chars = decoded.wrap("abc<d");

        assertThat(scanner.step(chars, 0, 5), equalTo(LlmReasoningScanner.RUN));
        assertThat(scanner.taken(), equalTo(0));
        assertThat(scanner.runTo(), equalTo(3));
    }

    @Test
    public void shouldStepHoldDelimiterCandidateWithoutOutput()
    {
        scanner.begin();

        final JsonStringView chars = decoded.wrap("<thi");

        assertThat(scanner.step(chars, 0, 4), equalTo(LlmReasoningScanner.IDLE));
        assertThat(scanner.taken(), equalTo(1));
        assertThat(scanner.pending(), equalTo(1));
        assertThat(scanner.releasing(), equalTo(0));
    }

    @Test
    public void shouldStepReleaseHeldCharsBeforeTheirEvent()
    {
        scanner.begin();

        final JsonStringView chars = decoded.wrap("<x<think>");
        int index = 0;

        index += stepTaken(chars, index, LlmReasoningScanner.IDLE);
        assertThat(scanner.step(chars, index, chars.length()), equalTo(LlmReasoningScanner.RELEASE));
        assertThat(scanner.releasing(), equalTo(1));
        assertThat(scanner.released().subSequence(0, 1).toString(), equalTo("<"));
        assertThat(scanner.taken(), equalTo(0));

        scanner.released(1);
        assertThat(scanner.step(chars, index, chars.length()), equalTo(LlmReasoningScanner.RUN));
    }

    @Test
    public void shouldStepStallWithoutLosingPendingEvent()
    {
        scanner.begin();

        final JsonStringView chars = decoded.wrap("<think>x");
        int index = 0;
        int kind = LlmReasoningScanner.IDLE;
        while (kind == LlmReasoningScanner.IDLE)
        {
            kind = scanner.step(chars, index, chars.length());
            index += scanner.taken();
        }

        assertThat(kind, equalTo(LlmReasoningScanner.BEGIN));
        assertThat(scanner.step(chars, index, chars.length()), equalTo(LlmReasoningScanner.BEGIN));
        assertThat(scanner.step(chars, index, chars.length()), equalTo(LlmReasoningScanner.BEGIN));
        assertThat(scanner.taken(), equalTo(0));

        scanner.settled();

        assertThat(scanner.reasoning(), equalTo(true));
        assertThat(scanner.tag(), equalTo("think"));
        assertThat(scanner.step(chars, index, chars.length()), equalTo(LlmReasoningScanner.RUN));
    }

    @Test
    public void shouldFinishReleaseHeldCharsAndEndOpenBlock()
    {
        scanner.begin();

        final JsonStringView chars = decoded.wrap("<think>a</th");
        drain(chars, 0, chars.length(), Integer.MAX_VALUE);
        scanner.finish();
        drain(chars, chars.length(), chars.length(), Integer.MAX_VALUE);

        assertThat(merged(pieces), contains("begin:think", "reasoning:a</th", "end"));
        assertThat(scanner.reasoning(), equalTo(false));
    }

    @Test
    public void shouldFinishEndBlockOpenedByLastDelimiter()
    {
        scanner.begin();

        final JsonStringView chars = decoded.wrap("x<think>");
        drain(chars, 0, chars.length(), Integer.MAX_VALUE);
        scanner.finish();
        drain(chars, chars.length(), chars.length(), Integer.MAX_VALUE);

        assertThat(merged(pieces), contains("text:x", "begin:think", "end"));
    }

    @Test
    public void shouldFinishKeepPendingEventAndNotReleaseItsDelimiter()
    {
        scanner.begin();

        final JsonStringView chars = decoded.wrap("x<think>");
        int index = 0;
        int kind = LlmReasoningScanner.IDLE;
        while (kind != LlmReasoningScanner.BEGIN)
        {
            kind = scanner.step(chars, index, chars.length());
            index += scanner.taken();
            index = kind == LlmReasoningScanner.RUN ? scanner.runTo() : index;
        }

        scanner.finish();

        assertThat(scanner.step(chars, index, chars.length()), equalTo(LlmReasoningScanner.BEGIN));
        assertThat(scanner.releasing(), equalTo(0));

        scanner.settled();

        assertThat(scanner.step(chars, index, chars.length()), equalTo(LlmReasoningScanner.IDLE));
        assertThat(scanner.taken(), equalTo(0));
    }

    private int stepTaken(
        JsonStringView chars,
        int index,
        int expected)
    {
        assertThat(scanner.step(chars, index, chars.length()), equalTo(expected));

        return scanner.taken();
    }

    private List<String> step(
        String text,
        int size,
        int take)
    {
        pieces.clear();
        scanner.begin();
        final JsonStringView chars = decoded.wrap(text);
        for (int offset = 0; offset < text.length(); offset += size)
        {
            drain(chars, offset, Math.min(offset + size, text.length()), take);
        }
        scanner.finish();
        drain(chars, text.length(), text.length(), take);
        return new ArrayList<>(pieces);
    }

    private void drain(
        JsonStringView chars,
        int from,
        int to,
        int take)
    {
        int index = from;
        int kind;
        do
        {
            kind = scanner.step(chars, index, to);
            index += scanner.taken();

            switch (kind)
            {
            case LlmReasoningScanner.RUN:
                final int run = (int) Math.min(scanner.runTo() - index, take);
                pieces.add(kindOf() + chars.subSequence(index, index + run));
                index += run;
                break;
            case LlmReasoningScanner.RELEASE:
                final int release = Math.min(scanner.releasing(), take);
                pieces.add(kindOf() + scanner.released().subSequence(0, release));
                scanner.released(release);
                break;
            case LlmReasoningScanner.BEGIN:
                scanner.settled();
                pieces.add("begin:" + scanner.tag());
                break;
            case LlmReasoningScanner.END:
                scanner.settled();
                pieces.add("end");
                break;
            default:
                break;
            }
        }
        while (kind != LlmReasoningScanner.IDLE || scanner.taken() > 0);
    }

    private String kindOf()
    {
        return scanner.reasoning() ? "reasoning:" : "text:";
    }

    private List<String> scan(
        String text,
        int size)
    {
        pieces.clear();
        scanner.begin();
        for (int offset = 0; offset < text.length(); offset += size)
        {
            scanner.accept(decoded.wrap(text), offset, Math.min(offset + size, text.length()), visitor);
        }
        scanner.end(visitor);
        return new ArrayList<>(pieces);
    }

    private static List<String> merged(
        List<String> pieces)
    {
        final List<String> merged = new ArrayList<>();
        for (String piece : pieces)
        {
            final int last = merged.size() - 1;
            final boolean data = piece.startsWith("text:") || piece.startsWith("reasoning:");
            final String kind = piece.substring(0, piece.indexOf(':') + 1);
            if (data && last >= 0 && merged.get(last).startsWith(kind))
            {
                merged.set(last, merged.get(last) + piece.substring(kind.length()));
            }
            else
            {
                merged.add(piece);
            }
        }
        return merged;
    }

    private void accept(
        String text)
    {
        accept(scanner, text);
    }

    private void accept(
        LlmReasoningScanner scanner,
        String text)
    {
        scanner.accept(decoded.wrap(text), 0, text.length(), visitor);
    }
}
