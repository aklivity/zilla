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
package io.aklivity.zilla.specs.binding.kafka.streams.application;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.junit.rules.RuleChain.outerRule;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.DisableOnDebug;
import org.junit.rules.TestRule;
import org.junit.rules.Timeout;

import io.aklivity.k3po.runtime.junit.annotation.Specification;
import io.aklivity.k3po.runtime.junit.rules.K3poRule;

public class ConsumerIT
{
    private final K3poRule k3po = new K3poRule()
        .addScriptRoot("app", "io/aklivity/zilla/specs/binding/kafka/streams/application/consumer");

    private final TestRule timeout = new DisableOnDebug(new Timeout(5, SECONDS));

    @Rule
    public final TestRule chain = outerRule(k3po).around(timeout);

    @Test
    @Specification({
        "${app}/partition.assignment/client",
        "${app}/partition.assignment/server"})
    public void shouldAssignPartition() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/acknowledge.message.offset.after.split/client",
        "${app}/acknowledge.message.offset.after.split/server"})
    public void shouldAcknowledgeMessageOffsetAfterSplit() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/commit.acknowledge.message.offset.after.split/client",
        "${app}/commit.acknowledge.message.offset.after.split/server"})
    public void shouldCommitAcknowledgeMessageOffsetAfterSplit() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/partition.assignment.split/client",
        "${app}/partition.assignment.split/server"})
    public void shouldSplitPartitionAssignmentAcrossConsumers() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/partition.assignment.window.before.begin/client",
        "${app}/partition.assignment.window.before.begin/server"})
    public void shouldPartitionAssignmentWindowBeforeBegin() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/reassign.new.topic/client",
        "${app}/reassign.new.topic/server"})
    public void shouldReassignOnNewTopic() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/acknowledge.message.offset/client",
        "${app}/acknowledge.message.offset/server"})
    public void shouldAcknowledgeMessageOffset() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/commit.acknowledge.message.offset/client",
        "${app}/commit.acknowledge.message.offset/server"})
    public void shouldCommitAcknowledgeMessageOffset() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/acknowledge.message.offset.before.join/client",
        "${app}/acknowledge.message.offset.before.join/server"})
    public void shouldAcknowledgeMessageOffsetBeforeJoin() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/commit.acknowledge.message.offset.before.join/client",
        "${app}/commit.acknowledge.message.offset.before.join/server"})
    public void shouldCommitAcknowledgeMessageOffsetBeforeJoin() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/acknowledge.message.offsets.coalesced/client",
        "${app}/acknowledge.message.offsets.coalesced/server"})
    public void shouldAcknowledgeMessageOffsetsCoalesced() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/acknowledge.message.offsets.queued/client",
        "${app}/acknowledge.message.offsets.queued/server"})
    public void shouldAcknowledgeMessageOffsetsQueued() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/commit.acknowledge.message.offsets.coalesced/client",
        "${app}/commit.acknowledge.message.offsets.coalesced/server"})
    public void shouldCommitAcknowledgeMessageOffsetsCoalesced() throws Exception
    {
        k3po.finish();
    }
}
