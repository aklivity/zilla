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

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.is;

import java.util.ArrayList;
import java.util.List;

import org.junit.Test;

public class MqttTopicFilterTrieTest
{
    private final MqttTopicFilterTrie<String> trie = new MqttTopicFilterTrie<>();

    @Test
    public void shouldMatchExactFilter()
    {
        trie.add("sensor/one", "a");

        assertThat(match("sensor/one"), containsInAnyOrder("a"));
        assertThat(match("sensor/two"), empty());
        assertThat(match("sensor"), empty());
    }

    @Test
    public void shouldMatchSingleLevelWildcard()
    {
        trie.add("sensor/+/temp", "a");

        assertThat(match("sensor/one/temp"), containsInAnyOrder("a"));
        assertThat(match("sensor/one/two/temp"), empty());
        assertThat(match("sensor/temp"), empty());
    }

    @Test
    public void shouldMatchMultiLevelWildcardIncludingParent()
    {
        trie.add("sensor/#", "a");

        assertThat(match("sensor"), containsInAnyOrder("a"));
        assertThat(match("sensor/one"), containsInAnyOrder("a"));
        assertThat(match("sensor/one/two"), containsInAnyOrder("a"));
        assertThat(match("other/one"), empty());
    }

    @Test
    public void shouldMatchOverlappingFilters()
    {
        trie.add("sensor/one", "a");
        trie.add("sensor/+", "b");
        trie.add("#", "c");

        assertThat(match("sensor/one"), containsInAnyOrder("a", "b", "c"));
    }

    @Test
    public void shouldNotMatchWildcardAgainstSystemTopics()
    {
        trie.add("#", "a");
        trie.add("+/info", "b");
        trie.add("$SYS/info", "c");

        assertThat(match("$SYS/info"), containsInAnyOrder("c"));
    }

    @Test
    public void shouldRemoveFilter()
    {
        trie.add("sensor/one", "a");
        trie.add("sensor/one", "b");

        assertThat(trie.remove("sensor/one", "a"), is(true));
        assertThat(trie.remove("sensor/one", "a"), is(false));
        assertThat(match("sensor/one"), containsInAnyOrder("b"));

        assertThat(trie.remove("sensor/one", "b"), is(true));
        assertThat(match("sensor/one"), empty());
    }

    @Test
    public void shouldMatchEmptyLevels()
    {
        trie.add("a//b", "exact");
        trie.add("a/+/b", "single");
        trie.add("a/b", "short");

        assertThat(match("a//b"), containsInAnyOrder("exact", "single"));
        assertThat(match("a/b"), containsInAnyOrder("short"));
        assertThat(match("a/x/b"), containsInAnyOrder("single"));
    }

    @Test
    public void shouldMatchLeadingAndTrailingSeparators()
    {
        trie.add("/a", "leading");
        trie.add("+/a", "leadingSingle");
        trie.add("a/", "trailing");
        trie.add("a/+", "trailingSingle");
        trie.add("a/#", "trailingMulti");
        trie.add("a", "plain");

        assertThat(match("/a"), containsInAnyOrder("leading", "leadingSingle"));
        assertThat(match("a/"), containsInAnyOrder("trailing", "trailingSingle", "trailingMulti"));
        assertThat(match("a"), containsInAnyOrder("plain", "trailingMulti"));
    }

    @Test
    public void shouldMatchEmptyTopic()
    {
        trie.add("", "empty");
        trie.add("+", "single");
        trie.add("#", "multi");
        trie.add("a", "other");

        assertThat(match(""), containsInAnyOrder("empty", "single", "multi"));
    }

    @Test
    public void shouldMatchMultiLevelWildcardAlone()
    {
        trie.add("#", "a");

        assertThat(match("one"), containsInAnyOrder("a"));
        assertThat(match("one/two/three"), containsInAnyOrder("a"));
        assertThat(match("$SYS/one"), empty());
    }

    @Test
    public void shouldNotMatchLongerOrShorterFilter()
    {
        trie.add("a/b/c", "long");
        trie.add("a/b", "short");
        trie.add("a/+/c", "single");

        assertThat(match("a/b"), containsInAnyOrder("short"));
        assertThat(match("a/b/c/d"), empty());
        assertThat(match("a"), empty());
    }

    @Test
    public void shouldNotMatchLevelPrefix()
    {
        trie.add("a/b", "short");
        trie.add("a/bc", "long");

        assertThat(match("a/b"), containsInAnyOrder("short"));
        assertThat(match("a/bc"), containsInAnyOrder("long"));
        assertThat(match("a/bcd"), empty());
        assertThat(match("a/"), empty());
    }

    @Test
    public void shouldMatchLevelsWithSameHashCode()
    {
        trie.add("Aa/x", "first");
        trie.add("BB/x", "second");
        trie.add("+/y", "single");

        assertThat(match("Aa/x"), containsInAnyOrder("first"));
        assertThat(match("BB/x"), containsInAnyOrder("second"));
        assertThat(match("Aa/y"), containsInAnyOrder("single"));
        assertThat(match("C#/x"), empty());

        assertThat(trie.remove("Aa/x", "first"), is(true));
        assertThat(match("Aa/x"), empty());
        assertThat(match("BB/x"), containsInAnyOrder("second"));
    }

    @Test
    public void shouldMatchNonAsciiLevels()
    {
        trie.add("sensör/温度", "exact");
        trie.add("sensör/+", "single");

        assertThat(match("sensör/温度"), containsInAnyOrder("exact", "single"));
        assertThat(match("sensor/温度"), empty());
    }

    @Test
    public void shouldMatchSystemTopicsOnlyByExplicitFirstLevel()
    {
        trie.add("$SYS/#", "multi");
        trie.add("$SYS/+", "single");
        trie.add("+/a", "wildcard");
        trie.add("a/+", "inner");

        assertThat(match("$SYS/a"), containsInAnyOrder("multi", "single"));
        assertThat(match("$SYS"), containsInAnyOrder("multi"));
        assertThat(match("a/$b"), containsInAnyOrder("inner"));
    }

    @Test
    public void shouldKeepValuesInRegistrationOrder()
    {
        trie.add("a/b", "first");
        trie.add("a/b", "second");
        trie.add("a/+", "third");

        assertThat(match("a/b"), contains("first", "second", "third"));
    }

    @Test
    public void shouldRemoveOnlyTheFilterRequested()
    {
        trie.add("a/b", "x");
        trie.add("a/b/c", "y");

        assertThat(trie.remove("a/b/c", "y"), is(true));
        assertThat(match("a/b"), containsInAnyOrder("x"));
        assertThat(match("a/b/c"), empty());

        assertThat(trie.remove("a/b", "z"), is(false));
        assertThat(trie.remove("q", "x"), is(false));
        assertThat(trie.remove("a/b", "x"), is(true));
        assertThat(match("a/b"), empty());
    }

    private List<String> match(
        String topic)
    {
        final List<String> matched = new ArrayList<>();
        trie.match(topic, matched::add);
        return matched;
    }
}
