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
package io.aklivity.zilla.specs.binding.mqtt.streams.cache;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.junit.rules.RuleChain.outerRule;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.DisableOnDebug;
import org.junit.rules.TestRule;
import org.junit.rules.Timeout;

import io.aklivity.k3po.runtime.junit.annotation.Specification;
import io.aklivity.k3po.runtime.junit.rules.K3poRule;

public class CacheDownstreamIT
{
    private final K3poRule k3po = new K3poRule()
        .addScriptRoot("downstream", "io/aklivity/zilla/specs/binding/mqtt/streams/cache/downstream");

    private final TestRule timeout = new DisableOnDebug(new Timeout(5, SECONDS));

    @Rule
    public final TestRule chain = outerRule(k3po).around(timeout);

    @Test
    @Specification({
        "${downstream}/session.connect/client",
        "${downstream}/session.connect/server"})
    public void shouldSessionConnect() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${downstream}/publish.qos0.no.subscribers/client",
        "${downstream}/publish.qos0.no.subscribers/server"})
    public void shouldPublishQos0NoSubscribers() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${downstream}/publish.qos0.deliver.one.subscriber/client",
        "${downstream}/publish.qos0.deliver.one.subscriber/server"})
    public void shouldPublishQos0DeliverOneSubscriber() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${downstream}/publish.qos0.deliver.many.subscribers/client",
        "${downstream}/publish.qos0.deliver.many.subscribers/server"})
    public void shouldPublishQos0DeliverManySubscribers() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${downstream}/subscribe.topic.filter.single.level.wildcard/client",
        "${downstream}/subscribe.topic.filter.single.level.wildcard/server"})
    public void shouldSubscribeTopicFilterSingleLevelWildcard() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${downstream}/publish.retained.replay.on.subscribe/client",
        "${downstream}/publish.retained.replay.on.subscribe/server"})
    public void shouldPublishRetainedReplayOnSubscribe() throws Exception
    {
        k3po.finish();
    }
}
