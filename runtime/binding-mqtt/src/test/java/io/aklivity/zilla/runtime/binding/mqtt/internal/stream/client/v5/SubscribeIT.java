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
package io.aklivity.zilla.runtime.binding.mqtt.internal.stream.client.v5;

import static io.aklivity.zilla.runtime.binding.mqtt.internal.MqttConfiguration.PUBLISH_TIMEOUT;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.MqttConfigurationTest.TOPIC_ALIAS_MAXIMUM_NAME;
import static io.aklivity.zilla.runtime.engine.EngineConfiguration.ENGINE_DRAIN_ON_CLOSE;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.junit.rules.RuleChain.outerRule;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.DisableOnDebug;
import org.junit.rules.TestRule;
import org.junit.rules.Timeout;

import io.aklivity.k3po.runtime.junit.annotation.Specification;
import io.aklivity.k3po.runtime.junit.rules.K3poRule;
import io.aklivity.zilla.runtime.engine.test.EngineRule;
import io.aklivity.zilla.runtime.engine.test.annotation.Configuration;
import io.aklivity.zilla.runtime.engine.test.annotation.Configure;

public class SubscribeIT
{
    private final K3poRule k3po = new K3poRule()
        .addScriptRoot("net", "io/aklivity/zilla/specs/binding/mqtt/streams/network/v5")
        .addScriptRoot("app", "io/aklivity/zilla/specs/binding/mqtt/streams/application");

    private final TestRule timeout = new DisableOnDebug(new Timeout(5, SECONDS));

    private final EngineRule engine = new EngineRule()
        .directory("target/zilla-itests")
        .countersBufferCapacity(8192)
        .configure(PUBLISH_TIMEOUT, 1L)
        .configure(ENGINE_DRAIN_ON_CLOSE, false)
        .configurationRoot("io/aklivity/zilla/specs/binding/mqtt/config")
        .external("net0")
        .clean();

    @Rule
    public final TestRule chain = outerRule(engine).around(k3po).around(timeout);

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${net}/session.subscribe/server",
        "${app}/session.subscribe/client"})
    public void shouldSubscribe() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${net}/subscribe.one.message/server",
        "${app}/subscribe.one.message/client"})
    public void shouldReceiveOneMessage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${net}/subscribe.retain.as.published/server",
        "${app}/subscribe.retain.as.published/client"})
    public void shouldReceiveRetainAsPublished() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${net}/subscribe.one.message.receive.response.topic.and.correlation.data/server",
        "${app}/subscribe.one.message.receive.response.topic.and.correlation.data/client"})
    public void shouldReceiveCorrelationData() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${net}/subscribe.one.message.user.properties.unaltered/server",
        "${app}/subscribe.one.message.user.properties.unaltered/client"})
    public void shouldReceiveOneMessageWithUserPropertiesUnaltered() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${net}/subscribe.one.message.user.properties.large/server",
        "${app}/subscribe.one.message.user.properties.large/client"})
    public void shouldReceiveOneMessageWithLargeUserProperties() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${net}/subscribe.publish.no.local/server",
        "${app}/subscribe.publish.no.local/client"})
    public void shouldNotReceivePublishLocal() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${net}/subscribe.qos0.publish.retained.no.replay/server",
        "${app}/subscribe.qos0.publish.retained.no.replay/client"})
    public void shouldNotReplayRetained() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${net}/subscribe.qos0.replay.retained.no.packet.id/server",
        "${app}/subscribe.qos0.replay.retained.no.packet.id/client"})
    public void shouldReceiveAndReplayRetainedQos0() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${net}/subscribe.receive.message/server",
        "${app}/subscribe.receive.message/client"})
    public void shouldReceiveOneMessageAfterPublish() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${net}/subscribe.receive.messages.topic.alias.repeated/server",
        "${app}/subscribe.receive.messages.topic.alias.repeated/client"})
    @Configure(name = TOPIC_ALIAS_MAXIMUM_NAME, value = "2")
    public void shouldReceiveMessagesTopicAliasRepeated() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${net}/subscribe.receive.message.overlapping.wildcard/server",
        "${app}/subscribe.receive.message.overlapping.wildcard/client"})
    public void shouldReceiveMessageOverlappingWildcard() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${net}/subscribe.receive.message.wildcard/server",
        "${app}/subscribe.receive.message.wildcard/client"})
    public void shouldReceiveOneMessageWithPatternTopic() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${net}/subscribe.topic.filter.multi.level.wildcard/server",
        "${app}/subscribe.topic.filter.multi.level.wildcard/client"})
    public void shouldFilterMultiLevelWildcard() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${net}/subscribe.topic.filter.single.and.multi.level.wildcard/server",
        "${app}/subscribe.topic.filter.single.and.multi.level.wildcard/client"})
    public void shouldFilterSingleAndMultiLevelWildcard() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${net}/subscribe.topic.filter.single.exact/server",
        "${app}/subscribe.topic.filter.single.exact/client"})
    public void shouldFilterExact() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${net}/subscribe.topic.filter.two.single.level.wildcard/server",
        "${app}/subscribe.topic.filter.two.single.level.wildcard/client"})
    public void shouldFilterTwoSingleLevelWildcard() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${net}/subscribe.topic.filters.aggregated.both.exact/server",
        "${app}/subscribe.topic.filters.aggregated.both.exact/client"})
    public void shouldFilterAggregatedBothExact() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${net}/subscribe.topic.filters.aggregated.exact.and.wildcard/server",
        "${app}/subscribe.topic.filters.aggregated.exact.and.wildcard/client"})
    public void shouldFilterAggregatedExactAndWildcard() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${net}/subscribe.topic.filter.single.level.wildcard/server",
        "${app}/subscribe.topic.filter.single.level.wildcard/client"})
    public void shouldFilterSingleLevelWildcard() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${net}/subscribe.topic.filters.disjoint.wildcards/server",
        "${app}/subscribe.topic.filters.disjoint.wildcards/client"})
    public void shouldFilterDisjointWildcard() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${net}/subscribe.topic.filters.isolated.both.exact/server",
        "${app}/subscribe.topic.filters.isolated.both.exact/client"})
    public void shouldFilterIsolatedBothExact() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${net}/subscribe.topic.filters.isolated.both.wildcard/server",
        "${app}/subscribe.topic.filters.isolated.both.wildcard/client"})
    public void shouldFilterIsolatedBothWildcard() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${net}/subscribe.topic.filters.isolated.exact.and.wildcard/server",
        "${app}/subscribe.topic.filters.isolated.exact.and.wildcard/client"})
    public void shouldFilterIsolatedExactAndWildcard() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${net}/subscribe.topic.filters.overlapping.wildcards/server",
        "${app}/subscribe.topic.filters.overlapping.wildcards/client"})
    public void shouldFilterOverlappingWildcard() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${net}/subscribe.topic.filters.non.successful/server",
        "${app}/subscribe.topic.filters.non.successful/client"})
    public void shouldFilterNonSuccessful() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${net}/subscribe.reconnect.publish.no.subscription/server",
        "${app}/subscribe.reconnect.publish.no.subscription/client"})
    public void shouldReceiveReconnectNoSubscription() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/subscribe.publish.invalid.affinity/client"})
    public void shouldAbortSubscribeAndPublishInvalidAffinity() throws Exception
    {
        k3po.finish();
    }

    // 3.3.2.3.2 Payload format invalid, 4.13.1
    @Test
    @Configuration("client.yaml")
    @Specification({
        "${net}/server.sent.publish.payload.format.invalid/server",
        "${app}/server.sent.publish.payload.format.invalid/client"})
    public void shouldServerSentPublishPayloadFormatInvalid() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${net}/subscribe.receive.message.qos1/server",
        "${app}/subscribe.receive.message.qos1/client"})
    public void shouldSubscribeReceiveMessageQos1() throws Exception
    {
        k3po.finish();
    }

    // 1.2 Malformed Packet, 4.13.1
    @Test
    @Configuration("client.yaml")
    @Specification({
        "${net}/server.sent.suback.too.short/server",
        "${app}/session.abort.on.network.error/client"})
    public void shouldServerSentSubackTooShort() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${net}/subscribe.receive.message.qos2/server",
        "${app}/subscribe.receive.message.qos2/client"})
    public void shouldSubscribeReceiveMessageQos2() throws Exception
    {
        k3po.finish();
    }

    // 2.1.3 Malformed Packet, 4.13.1
    @Test
    @Configuration("client.yaml")
    @Specification({
        "${net}/server.sent.suback.invalid.fixed.header.flags/server",
        "${app}/session.abort.on.network.error/client"})
    public void shouldServerSentSubackInvalidFixedHeaderFlags() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${net}/subscribe.receive.message.qos1.ack.with.reasoncode/server",
        "${app}/subscribe.receive.message.qos1.ack.with.reasoncode/client"})
    public void shouldSubscribeReceiveMessageQos1AckWithReasoncode() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${net}/subscribe.receive.message.qos2.ack.with.reasoncode/server",
        "${app}/subscribe.receive.message.qos2.ack.with.reasoncode/client"})
    public void shouldSubscribeReceiveMessageQos2AckWithReasoncode() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${net}/subscribe.receive.message.qos2.duplicate.before.ack/server",
        "${app}/subscribe.receive.message.qos2.duplicate.before.ack/client"})
    public void shouldSubscribeReceiveMessageQos2DuplicateBeforeAck() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${net}/subscribe.receive.message.qos2.duplicate.after.ack/server",
        "${app}/subscribe.receive.message.qos2.duplicate.after.ack/client"})
    public void shouldSubscribeReceiveMessageQos2DuplicateAfterAck() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${net}/subscribe.receive.message.qos2.reuse.packet.id.after.complete/server",
        "${app}/subscribe.receive.message.qos2.reuse.packet.id.after.complete/client"})
    public void shouldSubscribeReceiveMessageQos2ReusePacketIdAfterComplete() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${net}/subscribe.receive.message.qos2.reuse.packet.id.after.error/server",
        "${app}/subscribe.receive.message.qos2.reuse.packet.id.after.error/client"})
    public void shouldSubscribeReceiveMessageQos2ReusePacketIdAfterError() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${net}/subscribe.shared.subscription.upstream/server",
        "${app}/subscribe.shared.subscription/client"})
    public void shouldSubscribeSharedSubscriptionUpstream() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${net}/subscribe.shared.receive.message.qos1/server",
        "${app}/subscribe.shared.receive.message.qos1/client"})
    public void shouldSubscribeSharedReceiveMessageQos1() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${net}/subscribe.shared.receive.message.qos2/server",
        "${app}/subscribe.shared.receive.message.qos2/client"})
    public void shouldSubscribeSharedReceiveMessageQos2() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${net}/subscribe.shared.receive.message.qos1.ack.with.reasoncode/server",
        "${app}/subscribe.shared.receive.message.qos1.ack.with.reasoncode/client"})
    public void shouldSubscribeSharedReceiveMessageQos1AckWithReasoncode() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${net}/subscribe.shared.and.non.shared/server",
        "${app}/subscribe.shared.and.non.shared/client"})
    public void shouldSubscribeSharedAndNonShared() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${net}/subscribe.shared.resubscribe.change.qos/server",
        "${app}/subscribe.shared.resubscribe.change.qos/client"})
    public void shouldSubscribeSharedResubscribeChangeQos() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${net}/subscribe.shared.and.non.shared.receive.messages/server",
        "${app}/subscribe.shared.and.non.shared.receive.messages/client"})
    public void shouldSubscribeSharedAndNonSharedReceiveMessages() throws Exception
    {
        k3po.finish();
    }
}
