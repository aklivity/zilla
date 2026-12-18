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
package io.aklivity.zilla.specs.binding.kafka.streams.network;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.junit.rules.RuleChain.outerRule;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.DisableOnDebug;
import org.junit.rules.TestRule;
import org.junit.rules.Timeout;

import io.aklivity.k3po.runtime.junit.annotation.Specification;
import io.aklivity.k3po.runtime.junit.rules.K3poRule;

public class OffsetCommitIT
{
    private final K3poRule k3po = new K3poRule()
        .addScriptRoot("net", "io/aklivity/zilla/specs/binding/kafka/streams/network/offset.commit.v8");

    private final TestRule timeout = new DisableOnDebug(new Timeout(5, SECONDS));

    @Rule
    public final TestRule chain = outerRule(k3po).around(timeout);

    @Test
    @Specification({
        "${net}/update.topic.partition.offset/client",
        "${net}/update.topic.partition.offset/server"})
    public void shouldUpdateTopicPartitionOffset() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/update.topic.partition.offsets/client",
        "${net}/update.topic.partition.offsets/server"})
    public void shouldUpdateTopicPartitionOffsets() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/update.unknown.topic.partition.offset/client",
        "${net}/update.unknown.topic.partition.offset/server"})
    public void shouldRejectUnknownTopicPartitionOffset() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/offset.commit.error/client",
        "${net}/offset.commit.error/server"})
    public void shouldHandleOffsetCommitError() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/update.topic.partition.offsets.fragmented/client",
        "${net}/update.topic.partition.offsets.fragmented/server"})
    public void shouldUpdateTopicPartitionOffsetsFragmented() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/retry.coordinator.load.in.progress/client",
        "${net}/retry.coordinator.load.in.progress/server"})
    public void shouldRetryCoordinatorLoadInProgress() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/retry.coordinator.not.available/client",
        "${net}/retry.coordinator.not.available/server"})
    public void shouldRetryCoordinatorNotAvailable() throws Exception
    {
        k3po.finish();
    }
}
