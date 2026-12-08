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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

public final class MqttTopicFilterTrie<T>
{
    private static final String SINGLE_LEVEL = "+";
    private static final String MULTI_LEVEL = "#";
    private static final char DOLLAR = '$';

    private final Node<T> root = new Node<>();

    public void add(
        String filter,
        T value)
    {
        Node<T> node = root;
        for (String level : filter.split("/", -1))
        {
            node = node.children.computeIfAbsent(level, l -> new Node<>());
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
        match(root, topic.split("/", -1), 0, topic.length() > 0 && topic.charAt(0) == DOLLAR, matched);
    }

    private void match(
        Node<T> node,
        String[] levels,
        int index,
        boolean system,
        Consumer<T> matched)
    {
        final boolean wildcards = !(system && index == 0);

        final Node<T> multi = wildcards ? node.children.get(MULTI_LEVEL) : null;
        if (multi != null)
        {
            multi.values.forEach(matched);
        }

        if (index == levels.length)
        {
            node.values.forEach(matched);
        }
        else
        {
            final Node<T> exact = node.children.get(levels[index]);
            if (exact != null)
            {
                match(exact, levels, index + 1, system, matched);
            }

            final Node<T> single = wildcards ? node.children.get(SINGLE_LEVEL) : null;
            if (single != null)
            {
                match(single, levels, index + 1, system, matched);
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
        private final Map<String, Node<T>> children = new HashMap<>();
        private final List<T> values = new ArrayList<>();
    }
}
