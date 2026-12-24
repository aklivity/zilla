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
package io.aklivity.zilla.runtime.binding.mcp.internal.transform;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BiPredicate;

import jakarta.json.stream.JsonLocation;

import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.json.JsonController;
import io.aklivity.zilla.runtime.common.json.JsonEvent;
import io.aklivity.zilla.runtime.common.json.JsonPipeline.Status;
import io.aklivity.zilla.runtime.common.json.JsonSink;
import io.aklivity.zilla.runtime.common.json.JsonSource;
import io.aklivity.zilla.runtime.common.json.JsonTransform;
import io.aklivity.zilla.runtime.common.json.JsonVerbatim;
import io.aklivity.zilla.runtime.common.json.view.JsonStringView;

public final class McpScopeFilter implements JsonTransform
{
    private static final String NAME_KEY = "name";

    @FunctionalInterface
    private interface State
    {
        Status apply(
            JsonSource source,
            JsonEvent event,
            JsonSink sink);
    }

    private String arrayKey;
    private Map<CharSequence, List<String>> scopesByName;
    private BiPredicate<CharSequence, List<String>> admits;
    private final Mediator mediator = new Mediator();
    private final Replay replay = new Replay();
    private final List<JsonEvent> pendingEvents = new ArrayList<>();
    private final List<String> pendingTexts = new ArrayList<>();

    private final State outer = this::onOuter;
    private final State items = this::onItems;
    private final State pending = this::onPending;
    private final State copying = this::onCopying;
    private final State skipping = this::onSkipping;

    private State state = outer;
    private int depth;
    private int itemDepth;
    private boolean itemsArmed;
    private boolean nameArmed;
    private int replayed;

    public void init(
        String arrayKey,
        Map<CharSequence, List<String>> scopesByName,
        BiPredicate<CharSequence, List<String>> admits)
    {
        this.arrayKey = arrayKey;
        this.scopesByName = scopesByName;
        this.admits = admits;
        reset();
    }

    @Override
    public void reset()
    {
        state = outer;
        depth = 0;
        itemDepth = 0;
        itemsArmed = false;
        nameArmed = false;
        clearPending();
    }

    @Override
    public Status transform(
        JsonController control,
        JsonSource source,
        JsonEvent event,
        JsonSink sink)
    {
        mediator.delegate = control;
        return state.apply(source, event, sink);
    }

    @Override
    public Status resume(
        JsonController control,
        JsonSource source,
        JsonEvent event,
        JsonSink sink)
    {
        mediator.delegate = control;

        Status status;
        if (replayed < pendingEvents.size())
        {
            status = sink.resume(replay, replay, pendingEvents.get(replayed));
            if (status == Status.ADVANCED)
            {
                replayed++;
                status = replayItem(source, event, sink);
            }
        }
        else
        {
            status = sink.resume(mediator, source, event);
        }
        return status;
    }

    @Override
    public boolean deterministic()
    {
        return true;
    }

    // outside the target array: pass everything through, arming when the target array key is seen
    private Status onOuter(
        JsonSource source,
        JsonEvent event,
        JsonSink sink)
    {
        Status status;
        if (event == JsonEvent.KEY_NAME)
        {
            status = onOuterKey(source, sink);
        }
        else
        {
            switch (event)
            {
            case START_OBJECT:
            case START_ARRAY:
                depth++;
                if (itemsArmed && event == JsonEvent.START_ARRAY)
                {
                    itemsArmed = false;
                    itemDepth = 0;
                    state = items;
                }
                break;
            case END_OBJECT:
            case END_ARRAY:
                depth--;
                break;
            default:
                break;
            }
            status = sink.transform(mediator, source, event);
        }
        return status;
    }

    private Status onOuterKey(
        JsonSource source,
        JsonSink sink)
    {
        if (depth == 1)
        {
            itemsArmed = arrayKey.contentEquals(source.getStringView());
        }
        return sink.transform(mediator, source, JsonEvent.KEY_NAME);
    }

    // between items in the target array: each item object defers its emission until its name resolves
    private Status onItems(
        JsonSource source,
        JsonEvent event,
        JsonSink sink)
    {
        Status status;
        switch (event)
        {
        case START_OBJECT:
            itemDepth = 1;
            nameArmed = false;
            state = pending;
            status = retain(event, null);
            break;
        case END_ARRAY:
            state = outer;
            status = sink.transform(mediator, source, event);
            break;
        default:
            status = sink.transform(mediator, source, event);
            break;
        }
        return status;
    }

    // inside an item whose admission is undecided: retain events until the name value is seen; an item that
    // ends without one cannot be checked against its scopes, so it is dropped
    private Status onPending(
        JsonSource source,
        JsonEvent event,
        JsonSink sink)
    {
        Status status;
        switch (event)
        {
        case START_OBJECT:
        case START_ARRAY:
            itemDepth++;
            status = retain(event, null);
            break;
        case END_OBJECT:
            itemDepth--;
            if (itemDepth == 0)
            {
                clearPending();
                state = items;
                status = Status.ADVANCED;
            }
            else
            {
                status = retain(event, null);
            }
            break;
        case END_ARRAY:
            itemDepth--;
            status = retain(event, null);
            break;
        case KEY_NAME:
            nameArmed = NAME_KEY.contentEquals(source.getStringView());
            status = retain(event, nameArmed ? NAME_KEY : source.getString());
            break;
        case VALUE_STRING:
            if (source.deferredBytes())
            {
                // admits.test()/scopesByName.get() need the whole name value, and a retained value is replayed
                // whole; decline the fragment so the source accumulates it whole and re-presents it complete
                // on a later window.
                mediator.delegate.consumed(0);
                status = Status.STARVED;
            }
            else
            {
                status = nameArmed && itemDepth == 1
                    ? resolveItem(source, event, sink)
                    : retain(event, source.getString());
            }
            break;
        case VALUE_NUMBER:
            status = retain(event, source.getString());
            break;
        default:
            status = retain(event, null);
            break;
        }
        return status;
    }

    // inside an admitted item: copy its remaining content through verbatim
    private Status onCopying(
        JsonSource source,
        JsonEvent event,
        JsonSink sink)
    {
        switch (event)
        {
        case START_OBJECT:
        case START_ARRAY:
            itemDepth++;
            break;
        case END_ARRAY:
            itemDepth--;
            break;
        case END_OBJECT:
            itemDepth--;
            if (itemDepth == 0)
            {
                state = items;
            }
            break;
        default:
            break;
        }
        return sink.transform(mediator, source, event);
    }

    // inside a rejected item: swallow its remaining content
    private Status onSkipping(
        JsonSource source,
        JsonEvent event,
        JsonSink sink)
    {
        switch (event)
        {
        case START_OBJECT:
        case START_ARRAY:
            itemDepth++;
            break;
        case END_ARRAY:
            itemDepth--;
            break;
        case END_OBJECT:
            itemDepth--;
            if (itemDepth == 0)
            {
                state = items;
            }
            break;
        default:
            break;
        }
        return Status.ADVANCED;
    }

    private Status retain(
        JsonEvent event,
        String text)
    {
        pendingEvents.add(event);
        pendingTexts.add(text);
        return Status.ADVANCED;
    }

    private void clearPending()
    {
        pendingEvents.clear();
        pendingTexts.clear();
        replayed = 0;
    }

    private Status resolveItem(
        JsonSource source,
        JsonEvent event,
        JsonSink sink)
    {
        final CharSequence name = source.getStringView();
        final List<String> scopes = scopesByName.get(name);

        nameArmed = false;

        Status status;
        if (scopes != null && !admits.test(name, scopes))
        {
            clearPending();
            state = skipping;
            status = Status.ADVANCED;
        }
        else
        {
            state = copying;
            status = replayItem(source, event, sink);
        }
        return status;
    }

    // emits the retained events, which carry no source bytes, then the real name value through the byte-tracking
    // mediator; an event the sink suspends on stays current until resume() completes it
    private Status replayItem(
        JsonSource source,
        JsonEvent event,
        JsonSink sink)
    {
        Status status = Status.ADVANCED;
        while (status == Status.ADVANCED && replayed < pendingEvents.size())
        {
            status = sink.transform(replay, replay.with(pendingTexts.get(replayed)), pendingEvents.get(replayed));
            if (status == Status.ADVANCED)
            {
                replayed++;
            }
        }
        if (status == Status.ADVANCED)
        {
            clearPending();
            status = sink.transform(mediator, source, event);
        }
        return status;
    }

    private static final class Mediator implements JsonController
    {
        private JsonController delegate;

        @Override
        public void segmentable()
        {
        }

        @Override
        public void verbatim()
        {
        }

        @Override
        public void consumed(
            int sourceBytes)
        {
            delegate.consumed(sourceBytes);
        }
    }

    // presents a retained event downstream, consumed() advancing past the text already written so that a
    // suspended write resumes from the remainder
    private static final class Replay implements JsonSource, JsonController
    {
        private final JsonStringView.Decoded decoded = new JsonStringView.Decoded();

        private String text;

        private Replay with(
            String text)
        {
            this.text = text;
            return this;
        }

        @Override
        public void segmentable()
        {
        }

        @Override
        public void consumed(
            int sourceBytes)
        {
            text = text.substring(sourceBytes);
        }

        @Override
        public String getString()
        {
            return text;
        }

        @Override
        public JsonStringView getStringView()
        {
            return decoded.wrap(text);
        }

        @Override
        public BigDecimal getBigDecimal()
        {
            throw new UnsupportedOperationException();
        }

        @Override
        public boolean isIntegralNumber()
        {
            throw new UnsupportedOperationException();
        }

        @Override
        public int getInt()
        {
            throw new UnsupportedOperationException();
        }

        @Override
        public long getLong()
        {
            throw new UnsupportedOperationException();
        }

        @Override
        public JsonLocation getLocation()
        {
            throw new UnsupportedOperationException();
        }

        @Override
        public DirectBufferEx getSegment()
        {
            throw new UnsupportedOperationException();
        }

        @Override
        public JsonVerbatim getVerbatim(
            int limit)
        {
            throw new UnsupportedOperationException();
        }

        @Override
        public void skipValue()
        {
            throw new UnsupportedOperationException();
        }

        @Override
        public boolean deferredBytes()
        {
            return false;
        }
    }
}
