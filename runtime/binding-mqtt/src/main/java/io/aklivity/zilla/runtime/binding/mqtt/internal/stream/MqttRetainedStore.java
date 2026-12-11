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
package io.aklivity.zilla.runtime.binding.mqtt.internal.stream;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.function.Consumer;

import io.aklivity.zilla.runtime.engine.store.StoreHandler;
import io.aklivity.zilla.runtime.engine.store.StoreHandler.Expiration;

final class MqttRetainedStore
{
    static final int ATTEMPTS_MAX = 16;

    private static final String KEY_POSTFIX = "#retained";
    private static final String FORMAT = "1";
    private static final long EPOCH_FIRST = 1L;

    private final StoreHandler store;

    MqttRetainedStore(
        StoreHandler store)
    {
        this.store = store;
    }

    static String key(
        String topic)
    {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(topic.getBytes(StandardCharsets.UTF_8)) + KEY_POSTFIX;
    }

    void write(
        String topic,
        int flags,
        int extensionLength,
        byte[] body,
        Duration ttl,
        Runnable completed,
        Runnable failed)
    {
        doWrite(key(topic), flags, extensionLength, body, ttl, 1, completed, failed);
    }

    void clear(
        String topic,
        Runnable completed)
    {
        store.delete(key(topic), existing -> completed.run());
    }

    void read(
        String topic,
        Consumer<Retained> found)
    {
        store.get(key(topic), (k, value) -> found.accept(value != null ? Retained.parse(value) : null));
    }

    private void doWrite(
        String key,
        int flags,
        int extensionLength,
        byte[] body,
        Duration ttl,
        int attempt,
        Runnable completed,
        Runnable failed)
    {
        store.get(key, (k, value) ->
        {
            final Retained current = value != null ? Retained.parse(value) : null;
            final long epoch = current != null ? current.epoch + 1L : EPOCH_FIRST;
            final String next = new Retained(epoch, flags, extensionLength, body).format();

            if (value == null)
            {
                store.putIfAbsent(key, next, ttl, Expiration.UNTRACKED, existing ->
                    onWritten(existing == null, key, flags, extensionLength, body, ttl, attempt, completed, failed));
            }
            else
            {
                store.replace(key, value, next, ttl, Expiration.UNTRACKED, replaced ->
                    onWritten(replaced, key, flags, extensionLength, body, ttl, attempt, completed, failed));
            }
        });
    }

    private void onWritten(
        boolean written,
        String key,
        int flags,
        int extensionLength,
        byte[] body,
        Duration ttl,
        int attempt,
        Runnable completed,
        Runnable failed)
    {
        if (written)
        {
            completed.run();
        }
        else if (attempt < ATTEMPTS_MAX)
        {
            doWrite(key, flags, extensionLength, body, ttl, attempt + 1, completed, failed);
        }
        else
        {
            failed.run();
        }
    }

    static final class Retained
    {
        final long epoch;
        final int flags;
        final int extensionLength;
        final byte[] body;

        Retained(
            long epoch,
            int flags,
            int extensionLength,
            byte[] body)
        {
            this.epoch = epoch;
            this.flags = flags;
            this.extensionLength = extensionLength;
            this.body = body;
        }

        String format()
        {
            return String.format("%s;%d;%d;%d;%s", FORMAT, epoch, flags, extensionLength,
                Base64.getEncoder().encodeToString(body));
        }

        static Retained parse(
            String value)
        {
            Retained retained = null;
            final String[] parts = value.split(";", 5);

            if (parts.length == 5 && FORMAT.equals(parts[0]))
            {
                try
                {
                    retained = new Retained(Long.parseLong(parts[1]), Integer.parseInt(parts[2]),
                        Integer.parseInt(parts[3]), Base64.getDecoder().decode(parts[4]));
                }
                catch (IllegalArgumentException ex)
                {
                    retained = null;
                }
            }

            return retained;
        }
    }
}
