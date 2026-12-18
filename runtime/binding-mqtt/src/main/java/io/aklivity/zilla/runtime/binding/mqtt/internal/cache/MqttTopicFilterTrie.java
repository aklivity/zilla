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

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import org.agrona.collections.Int2ObjectHashMap;

public final class MqttTopicFilterTrie<T>
{
    private static final String SINGLE_LEVEL = "+";
    private static final String MULTI_LEVEL = "#";
    private static final char SEPARATOR = '/';
    private static final char DOLLAR = '$';

    private final Node<T> root = new Node<>(null);

    public void add(
        String filter,
        T value)
    {
        Node<T> node = root;
        for (String level : filter.split("/", -1))
        {
            node = node.children.computeIfAbsent(level);
        }
        node.values.add(value);
    }

    public boolean remove(
        String filter,
        T value)
    {
        final String[] levels = filter.split("/", -1);
        final List<Node<T>> path = new ArrayList<>(levels.length + 1);

        Node<T> node = root;
        path.add(node);
        for (int index = 0; node != null && index < levels.length; index++)
        {
            node = node.children.get(levels[index]);
            path.add(node);
        }

        final boolean removed = node != null && node.values.remove(value);

        for (int index = levels.length; removed && index > 0; index--)
        {
            final Node<T> candidate = path.get(index);
            if (candidate.values.isEmpty() && candidate.children.isEmpty())
            {
                path.get(index - 1).children.remove(levels[index - 1]);
            }
        }

        return removed;
    }

    public void match(
        String topic,
        Consumer<T> matched)
    {
        match(root, topic, 0, topic.length() > 0 && topic.charAt(0) == DOLLAR, matched);
    }

    private void match(
        Node<T> node,
        String topic,
        int start,
        boolean system,
        Consumer<T> matched)
    {
        final boolean wildcards = !(system && start == 0);

        final Node<T> multi = wildcards ? node.children.get(MULTI_LEVEL) : null;
        if (multi != null)
        {
            multi.values.forEach(matched);
        }

        if (start > topic.length())
        {
            node.values.forEach(matched);
        }
        else
        {
            final int separator = topic.indexOf(SEPARATOR, start);
            final int end = separator != -1 ? separator : topic.length();

            final Node<T> exact = node.children.get(topic, start, end);
            if (exact != null)
            {
                match(exact, topic, end + 1, system, matched);
            }

            final Node<T> single = wildcards ? node.children.get(SINGLE_LEVEL) : null;
            if (single != null)
            {
                match(single, topic, end + 1, system, matched);
            }
        }
    }

    public static boolean matches(
        String filter,
        String topic)
    {
        final MqttTopicFilterTrie<String> trie = new MqttTopicFilterTrie<>();
        trie.add(filter, filter);
        final boolean[] matched = new boolean[1];
        trie.match(topic, f -> matched[0] = true);
        return matched[0];
    }

    private static final class Node<T>
    {
        private final String level;
        private final Children<T> children = new Children<>();
        private final List<T> values = new ArrayList<>();
        private Node<T> sibling;

        private Node(
            String level)
        {
            this.level = level;
        }

        private boolean matches(
            CharSequence topic,
            int from,
            int to)
        {
            final int length = to - from;
            boolean equal = level.length() == length;

            for (int index = 0; equal && index < length; index++)
            {
                equal = level.charAt(index) == topic.charAt(from + index);
            }

            return equal;
        }
    }

    private static final class Children<T>
    {
        private final Int2ObjectHashMap<Node<T>> buckets = new Int2ObjectHashMap<>();

        private Node<T> get(
            String level)
        {
            return get(level, 0, level.length());
        }

        private Node<T> get(
            CharSequence topic,
            int from,
            int to)
        {
            Node<T> node = buckets.get(hash(topic, from, to));

            while (node != null && !node.matches(topic, from, to))
            {
                node = node.sibling;
            }

            return node;
        }

        private Node<T> computeIfAbsent(
            String level)
        {
            Node<T> node = get(level);

            if (node == null)
            {
                final int hash = hash(level, 0, level.length());

                node = new Node<>(level);
                node.sibling = buckets.get(hash);
                buckets.put(hash, node);
            }

            return node;
        }

        private void remove(
            String level)
        {
            final int hash = hash(level, 0, level.length());
            final Node<T> head = buckets.get(hash);

            if (head != null && head.matches(level, 0, level.length()))
            {
                if (head.sibling != null)
                {
                    buckets.put(hash, head.sibling);
                }
                else
                {
                    buckets.remove(hash);
                }
            }
            else
            {
                Node<T> previous = head;
                while (previous != null && previous.sibling != null && !previous.sibling.matches(level, 0, level.length()))
                {
                    previous = previous.sibling;
                }

                if (previous != null && previous.sibling != null)
                {
                    previous.sibling = previous.sibling.sibling;
                }
            }
        }

        private boolean isEmpty()
        {
            return buckets.isEmpty();
        }

        private static int hash(
            CharSequence topic,
            int from,
            int to)
        {
            int hash = 0;

            for (int index = from; index < to; index++)
            {
                hash = 31 * hash + topic.charAt(index);
            }

            return hash;
        }
    }
}
