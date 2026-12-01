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
package io.aklivity.zilla.specs.binding.mcp.kafka.streams;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.junit.rules.RuleChain.outerRule;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.DisableOnDebug;
import org.junit.rules.TestRule;
import org.junit.rules.Timeout;

import io.aklivity.k3po.runtime.junit.annotation.Specification;
import io.aklivity.k3po.runtime.junit.rules.K3poRule;

public class KafkaIT
{
    private final K3poRule k3po = new K3poRule()
        .addScriptRoot("kafka", "io/aklivity/zilla/specs/binding/mcp/kafka/streams/kafka");

    private final TestRule timeout = new DisableOnDebug(new Timeout(10, SECONDS));

    @Rule
    public final TestRule chain = outerRule(k3po).around(timeout);

    @Test
    @Specification({
        "${kafka}/produce_message/client",
        "${kafka}/produce_message/server"})
    public void shouldProduce() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/produce_message.shared.budget/client",
        "${kafka}/produce_message.shared.budget/server"})
    public void shouldProduceSharedBudget() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/produce_message.rejected/client",
        "${kafka}/produce_message.rejected/server"})
    public void shouldRejectProduce() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/produce_message.rejected.invalid.record/client",
        "${kafka}/produce_message.rejected.invalid.record/server"})
    public void shouldRejectProduceWithInvalidRecord() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/consume/client",
        "${kafka}/consume/server"})
    public void shouldConsume() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/consume.limit/client",
        "${kafka}/consume.limit/server"})
    public void shouldStopConsumeAtLimit() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/consume.timeout/client",
        "${kafka}/consume.timeout/server"})
    public void shouldTimeoutConsume() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/consume.without.limit/client",
        "${kafka}/consume.without.limit/server"})
    public void shouldConsumeWithoutLimit() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/produce_message.args.fragmented/client",
        "${kafka}/produce_message.args.fragmented/server"})
    public void shouldProduceArgsFragmented() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/consume.result.fragmented/client",
        "${kafka}/consume.result.fragmented/server"})
    public void shouldConsumeResultFragmented() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/produce_message.topic.glob/client",
        "${kafka}/produce_message.topic.glob/server"})
    public void shouldProduceWhenTopicMatchesGlob() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/create.topics/client",
        "${kafka}/create.topics/server"})
    public void shouldCreateTopics() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/create.topics.negotiated/client",
        "${kafka}/create.topics.negotiated/server"})
    public void shouldCreateTopicsNegotiated() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/delete.topics/client",
        "${kafka}/delete.topics/server"})
    public void shouldDeleteTopics() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/delete.topics.negotiated/client",
        "${kafka}/delete.topics.negotiated/server"})
    public void shouldDeleteTopicsNegotiated() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/describe.configs/client",
        "${kafka}/describe.configs/server"})
    public void shouldDescribeConfigs() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/describe.configs.negotiated/client",
        "${kafka}/describe.configs.negotiated/server"})
    public void shouldDescribeConfigsNegotiated() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/alter.configs/client",
        "${kafka}/alter.configs/server"})
    public void shouldAlterConfigs() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/alter.configs.negotiated/client",
        "${kafka}/alter.configs.negotiated/server"})
    public void shouldAlterConfigsNegotiated() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/describe.broker.configs/client",
        "${kafka}/describe.broker.configs/server"})
    public void shouldDescribeBrokerConfigs() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/alter.broker.configs/client",
        "${kafka}/alter.broker.configs/server"})
    public void shouldAlterBrokerConfigs() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/list.acls/client",
        "${kafka}/list.acls/server"})
    public void shouldListAcls() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/list.acls.negotiated/client",
        "${kafka}/list.acls.negotiated/server"})
    public void shouldListAclsNegotiated() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/create.acls/client",
        "${kafka}/create.acls/server"})
    public void shouldCreateAcls() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/create.acls.negotiated/client",
        "${kafka}/create.acls.negotiated/server"})
    public void shouldCreateAclsNegotiated() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/delete.acls/client",
        "${kafka}/delete.acls/server"})
    public void shouldDeleteAcls() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/delete.acls.negotiated/client",
        "${kafka}/delete.acls.negotiated/server"})
    public void shouldDeleteAclsNegotiated() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/list.topics/client",
        "${kafka}/list.topics/server"})
    public void shouldListTopics() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/list.topics.negotiated/client",
        "${kafka}/list.topics.negotiated/server"})
    public void shouldListTopicsNegotiated() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/describe.topic/client",
        "${kafka}/describe.topic/server"})
    public void shouldDescribeTopic() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/describe.topic.negotiated/client",
        "${kafka}/describe.topic.negotiated/server"})
    public void shouldDescribeTopicNegotiated() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/cluster.overview/client",
        "${kafka}/cluster.overview/server"})
    public void shouldClusterOverview() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/cluster.overview.negotiated/client",
        "${kafka}/cluster.overview.negotiated/server"})
    public void shouldClusterOverviewNegotiated() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/describe.cluster/client",
        "${kafka}/describe.cluster/server"})
    public void shouldDescribeCluster() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/describe.cluster.negotiated/client",
        "${kafka}/describe.cluster.negotiated/server"})
    public void shouldDescribeClusterNegotiated() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/list.consumer.groups/client",
        "${kafka}/list.consumer.groups/server"})
    public void shouldListConsumerGroups() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/describe.consumer.group/client",
        "${kafka}/describe.consumer.group/server"})
    public void shouldDescribeConsumerGroup() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/find.coordinator.for.reset/client",
        "${kafka}/find.coordinator.for.reset/server"})
    public void shouldFindCoordinatorForReset() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/describe.groups.for.reset/client",
        "${kafka}/describe.groups.for.reset/server"})
    public void shouldDescribeGroupsForReset() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/offset.commit.for.reset/client",
        "${kafka}/offset.commit.for.reset/server"})
    public void shouldCommitOffsetForReset() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/reset.offsets.dead/client",
        "${kafka}/reset.offsets.dead/server"})
    public void shouldResetOffsetsForDeadGroup() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/find.coordinator.error/client",
        "${kafka}/find.coordinator.error/server"})
    public void shouldFindCoordinatorError() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/offset.fetch.for.lag/client",
        "${kafka}/offset.fetch.for.lag/server"})
    public void shouldFetchOffsetsForLag() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/list.offsets.for.lag/client",
        "${kafka}/list.offsets.for.lag/server"})
    public void shouldListOffsetsForLag() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/describe.consumer.group.lag/client",
        "${kafka}/describe.consumer.group.lag/server"})
    public void shouldDescribeConsumerGroupLag() throws Exception
    {
        k3po.finish();
    }
}
