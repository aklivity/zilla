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
package io.aklivity.zilla.runtime.binding.mqtt.internal.stream.server.v5;

import static io.aklivity.zilla.runtime.binding.mqtt.internal.MqttConfiguration.PUBLISH_TIMEOUT;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.MqttConfigurationTest.MAXIMUM_PACKET_SIZE_NAME;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.MqttConfigurationTest.PUBLISH_TIMEOUT_NAME;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.MqttConfigurationTest.TOPIC_ALIAS_MAXIMUM_NAME;
import static io.aklivity.zilla.runtime.engine.EngineConfiguration.ENGINE_DRAIN_ON_CLOSE;
import static io.aklivity.zilla.runtime.engine.test.EngineRule.ENGINE_BUFFER_SLOT_CAPACITY_NAME;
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
import io.aklivity.zilla.runtime.engine.test.TestClock;
import io.aklivity.zilla.runtime.engine.test.annotation.Configuration;
import io.aklivity.zilla.runtime.engine.test.annotation.Configure;

public class PublishIT
{
    private final K3poRule k3po = new K3poRule()
        .addScriptRoot("net", "io/aklivity/zilla/specs/binding/mqtt/streams/network/v5")
        .addScriptRoot("app", "io/aklivity/zilla/specs/binding/mqtt/streams/application");

    private final TestRule timeout = new DisableOnDebug(new Timeout(10, SECONDS));

    private final TestClock clock = TestClock.of(1000L);

    private final EngineRule engine = new EngineRule()
        .clock(clock)
        .directory("target/zilla-itests")
        .countersBufferCapacity(8192)
        .configure(PUBLISH_TIMEOUT, 1L)
        .configure(ENGINE_DRAIN_ON_CLOSE, false)
        .configurationRoot("io/aklivity/zilla/specs/binding/mqtt/config")
        .external("app0")
        .clean();

    @Rule
    public final TestRule chain = outerRule(engine).around(k3po).around(timeout);

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.messages.no.carry.over.properties/client",
        "${app}/publish.messages.no.carry.over.properties/server"})
    public void shouldPublishMessagesWithoutCarryOverProperties() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.one.message.properties/client",
        "${app}/publish.one.message.properties/server"})
    public void shouldPublishOneMessage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.session.takeover/client",
        "${app}/publish.session.takeover/server"})
    public void shouldPublishAfterSessionTakeover() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.one.message.disconnect/client",
        "${app}/publish.one.message.properties/server"})
    public void shouldPublishOneMessageAndDisconnect() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.validator.yaml")
    @Specification({
        "${net}/publish.invalid.message/client",
        "${app}/session.publish/server"})
    public void shouldPublishInvalidMessage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.validator.yaml")
    @Specification({
        "${net}/publish.valid.message/client",
        "${app}/publish.valid.message/server"})
    public void shouldPublishValidMessage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.user.properties.validator.yaml")
    @Specification({
        "${net}/publish.valid.user.property/client",
        "${app}/publish.valid.user.property/server"})
    public void shouldPublishValidUserProperty() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.user.properties.validator.yaml")
    @Specification({
        "${net}/publish.invalid.user.property/client",
        "${app}/session.connect/server"})
    public void shouldNotPublishInvalidUserProperty() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.validator.yaml")
    @Configure(name = "zilla.engine.buffer.slot.capacity", value = "8192")
    @Specification({
        "${net}/publish.message.too.large/client",
        "${app}/session.publish/server"})
    public void shouldRejectPublishMessageTooLarge() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.content.transform.grow.yaml")
    @Specification({
        "${net}/publish.message.transform.grow/client",
        "${app}/publish.message.transform.grow/server"})
    public void shouldPublishMessageTransformGrow() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.content.transform.shrink.yaml")
    @Specification({
        "${net}/publish.message.transform.shrink/client",
        "${app}/publish.message.transform.shrink/server"})
    public void shouldPublishMessageTransformShrink() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.user.property.transform.yaml")
    @Specification({
        "${net}/publish.user.property.transform.shrink/client",
        "${app}/publish.user.property.transform.shrink/server"})
    public void shouldPublishUserPropertyTransformShrink() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.user.property.transform.grow.yaml")
    @Specification({
        "${net}/publish.user.property.transform.grow/client",
        "${app}/publish.user.property.transform.grow/server"})
    public void shouldPublishUserPropertyTransformGrow() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.retained/client",
        "${app}/publish.retained/server"})
    public void shouldPublishRetainedMessage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.retained.multiple.topic/client",
        "${app}/publish.retained.multiple.topic/server"})
    public void shouldPublishRetainedMessageMultipleTopic() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.message.with.topic.alias/client",
        "${app}/publish.message.with.topic.alias/server"})
    @Configure(name = TOPIC_ALIAS_MAXIMUM_NAME, value = "2")
    public void shouldPublishMessageWithTopicAlias() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.multiple.messages/client",
        "${app}/publish.multiple.messages/server"})
    public void shouldPublishMultipleMessages() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.multiple.clients/client",
        "${app}/publish.multiple.clients/server"})
    public void shouldPublishMultipleClients() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.multiple.messages.unfragmented/client",
        "${app}/publish.multiple.messages/server"})
    public void shouldPublishMultipleMessagesUnfragmented() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.subscribe.batched/client",
        "${app}/publish.subscribe.batched/server"})
    public void shouldPublishSubscribeBatched() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.multiple.messages.with.delay/client",
        "${app}/publish.multiple.messages/server"})
    @Configure(name = PUBLISH_TIMEOUT_NAME, value = "5")
    public void shouldPublishMultipleMessagesWithDelay() throws Exception
    {
        k3po.start();
        k3po.awaitBarrier("PUBLISHED_MESSAGE_TWO");
        clock.advanceBy(500L);
        k3po.notifyBarrier("PUBLISH_MESSAGE_THREE");
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.multiple.messages.with.delay/client",
        "${app}/publish.multiple.messages.timeout/server"})
    @Configure(name = PUBLISH_TIMEOUT_NAME, value = "1")
    public void shouldPublishMultipleMessagesTimeout() throws Exception
    {
        k3po.start();
        k3po.awaitBarrier("PUBLISHED_MESSAGE_TWO");
        k3po.awaitBarrier("MESSAGE_TWO_RECEIVED");
        clock.advanceBy(2500L);
        k3po.awaitBarrier("PUBLISH_TIMED_OUT");
        k3po.notifyBarrier("PUBLISH_MESSAGE_THREE");
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.messages.with.topic.alias.distinct/client",
        "${app}/publish.messages.with.topic.alias.distinct/server"})
    @Configure(name = TOPIC_ALIAS_MAXIMUM_NAME, value = "2")
    public void shouldPublishMessagesWithTopicAliasDistinct() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.messages.with.topic.alias.repeated/client",
        "${app}/publish.messages.with.topic.alias.repeated/server"})
    @Configure(name = TOPIC_ALIAS_MAXIMUM_NAME, value = "2")
    public void shouldPublishMessagesWithTopicAliasRepeated() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.messages.with.topic.alias.replaced/client",
        "${app}/publish.messages.with.topic.alias.replaced/server"})
    @Configure(name = TOPIC_ALIAS_MAXIMUM_NAME, value = "1")
    public void shouldPublishMessagesWithTopicAliasReplaced() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.messages.with.topic.alias.invalid.scope/client",
        "${app}/publish.messages.with.topic.alias.invalid.scope/server"})
    @Configure(name = TOPIC_ALIAS_MAXIMUM_NAME, value = "1")
    public void shouldSendMessagesWithTopicAliasInvalidScope() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.topic.not.routed/client",
        "${app}/session.connect/server"})
    public void shouldRejectTopicNotRouted() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.reject.topic.alias.exceeds.maximum/client",
        "${app}/session.connect/server"})
    public void shouldRejectPublishWhenTopicAliasExceedsMaximum() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.reject.topic.alias.repeated/client",
        "${app}/session.connect/server"})
    @Configure(name = TOPIC_ALIAS_MAXIMUM_NAME, value = "2")
    public void shouldRejectPublishWithMultipleTopicAliases() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.reject.client.sent.subscription.id/client",
        "${app}/session.connect/server"})
    @Configure(name = TOPIC_ALIAS_MAXIMUM_NAME, value = "2")
    public void shouldRejectPublishClientSentSubscriptionId() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.reject.invalid.payload.format/client",
        "${app}/session.publish/server"})
    public void shouldRejectPublishInvalidPayloadFormat() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.reject.qos1.not.supported/client",
        "${app}/publish.reject.qos.not.supported/server"})
    public void shouldRejectPublishQos1NotSupported() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.reject.qos2.not.supported/client",
        "${app}/publish.reject.qos.not.supported/server"})
    public void shouldRejectPublishQos2NotSupported() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.reject.retain.not.supported/client",
        "${app}/publish.reject.retain.not.supported/server"})
    public void shouldRejectPublishRetainNotSupported() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.qos1.reject.retain.not.supported/client",
        "${app}/publish.reject.retain.not.supported/server"})
    public void shouldRejectPublishQos1RetainNotSupported() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.qos2.reject.retain.not.supported/client",
        "${app}/publish.qos2.reject.retain.not.supported/server"})
    public void shouldRejectPublishQos2RetainNotSupported() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.qos1.reset.mid.payload/client",
        "${app}/publish.qos1.reset.mid.payload/server"})
    public void shouldAcknowledgeQos1PublishResetMidPayload() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.qos1.reset.in.flight/client",
        "${app}/publish.qos1.reset.in.flight/server"})
    public void shouldAcknowledgeQos1PublishesInFlightReset() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.qos2.reset/client",
        "${app}/publish.qos2.reset/server"})
    public void shouldAcknowledgeQos2PublishReset() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.qos1.reset/client",
        "${app}/publish.qos1.reset/server"})
    public void shouldAcknowledgeQos1PublishReset() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.qos1.empty.reset.before.window/client",
        "${app}/publish.qos1.empty.reset.before.window/server"})
    public void shouldAcknowledgeQos1EmptyPublishResetBeforeWindow() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.qos2.empty.reset.before.window/client",
        "${app}/publish.qos2.empty.reset.before.window/server"})
    public void shouldAcknowledgeQos2EmptyPublishResetBeforeWindow() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.with.user.property/client",
        "${app}/publish.with.user.property/server"})
    public void shouldPublishWithUserProperty() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.with.user.properties.distinct/client",
        "${app}/publish.with.user.properties.distinct/server"})
    public void shouldPublishWithDistinctUserProperties() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.with.user.properties.repeated/client",
        "${app}/publish.with.user.properties.repeated/server"})
    public void shouldPublishWithRepeatedUserProperties() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.empty.retained.message/client",
        "${app}/publish.empty.retained.message/server"})
    public void shouldPublishEmptyRetainedMessage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.empty.message/client",
        "${app}/publish.empty.message/server"})
    public void shouldPublishEmptyMessage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.route.non.default.yaml")
    @Specification({
        "${net}/publish.unroutable/client",
        "${app}/publish.unroutable/server"})
    public void shouldRejectUnroutable() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.qos1.dup.after.puback/client",
        "${app}/publish.qos1.dup.after.puback/server"})
    public void shouldPublishQoS1Message() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.qos1.two.topics.interleaved.acks/client",
        "${app}/publish.qos1.two.topics.interleaved.acks/server"})
    public void shouldPublishQoS1MessagesToTwoTopicsWithInterleavedAcks() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.qos1.two.messages.one.ack/client",
        "${app}/publish.qos1.two.messages.one.ack/server"})
    public void shouldPublishTwoQoS1MessagesAcknowledgedTogether() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.qos2.two.topics.interleaved.acks/client",
        "${app}/publish.qos2.two.topics.interleaved.acks/server"})
    public void shouldPublishQoS2MessagesToTwoTopicsWithInterleavedAcks() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.qos2.two.messages.one.ack/client",
        "${app}/publish.qos2.two.messages.one.ack/server"})
    public void shouldPublishTwoQoS2MessagesAcknowledgedTogether() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.qos2.no.dupicate.before.pubrel/client",
        "${app}/publish.qos2.no.dupicate.before.pubrel/server"})
    public void shouldPublishQoS2Message() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.qos2.ack.with.reasoncode/client",
        "${app}/publish.qos2.ack.with.reasoncode/server"})
    public void shouldPublishQoS2MessageAckWithReasoncode() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.qos2.recovery/client",
        "${app}/publish.qos2.recovery/server"})
    public void shouldReleaseQos2PacketIdDuringRecovery() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.qos2.recovery.duplicate/client",
        "${app}/publish.qos2.recovery.duplicate/server"})
    public void shouldAcknowledgeDuplicateQos2PublishDuringRecovery() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.mixture.qos/client",
        "${app}/publish.mixture.qos/server"})
    public void shouldPublishMixtureQos() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.pipelined.qos1.ack.out.of.order/client",
        "${app}/publish.pipelined.qos1.ack.out.of.order/server"})
    public void shouldPublishPipelinedQos1AckOutOfOrder() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.pipelined.qos2.ack.out.of.order/client",
        "${app}/publish.pipelined.qos2.ack.out.of.order/server"})
    public void shouldPublishPipelinedQos2AckOutOfOrder() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.10k/client",
        "${app}/publish.10k/server"})
    @Configure(name = ENGINE_BUFFER_SLOT_CAPACITY_NAME, value = "8192")
    public void shouldPublish10k() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.fragmented.message.shared.budget/client",
        "${app}/publish.fragmented.message.shared.budget/server"})
    @Configure(name = ENGINE_BUFFER_SLOT_CAPACITY_NAME, value = "64")
    public void shouldPublishFragmentedMessageSharedBudget() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.messages.parked.on.shared.budget/client",
        "${app}/publish.messages.parked.on.shared.budget/server"})
    public void shouldPublishMessagesParkedOnSharedBudget() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.message.parked.on.shared.budget.client.sent.abort/client",
        "${app}/publish.message.parked.on.shared.budget.client.sent.abort/server"})
    public void shouldPublishMessageParkedOnSharedBudgetClientSentAbort() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.retained.message.shared.budget/client",
        "${app}/publish.retained.message.shared.budget/server"})
    public void shouldPublishRetainedMessageSharedBudget() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.reject.large.message/client",
        "${app}/publish.reject.large.message/server"})
    public void shouldRejectLargeMessage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.when.topic.params.yaml")
    @Specification({
        "${net}/publish.topic.guarded.identity.param/client",
        "${app}/publish.topic.guarded.identity.param/server"})
    public void shouldPublishToTopicWithGuardedIdentityParam() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.when.topic.params.yaml")
    @Specification({
        "${net}/publish.invalid.topic.guarded.identity.param/client",
        "${app}/publish.invalid.topic.guarded.identity.param/server"})
    public void shouldRejectTopicWithInvalidGuardedIdentityParam() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.retained.per.connection/client",
        "${app}/publish.retained.per.connection/server"})
    public void shouldPublishNonRetainedAfterRetainedOnOtherConnection() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/ack.pubrel.unknown.packet.id/client",
        "${app}/session.connect/server"})
    public void shouldCompletePubrelWithUnknownPacketId() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/recovery.pubrel.unknown.packet.id/client",
        "${app}/recovery.pubrel.unknown.packet.id/server"})
    public void shouldCompleteRecoveredPubrelWithUnknownPacketId() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.route.non.default.yaml")
    @Specification({
        "${net}/publish.qos1.unroutable/client",
        "${app}/publish.qos1.unroutable/server"})
    public void shouldPublishQos1Unroutable() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.route.non.default.yaml")
    @Specification({
        "${net}/publish.qos2.unroutable/client",
        "${app}/publish.qos2.unroutable/server"})
    public void shouldPublishQos2Unroutable() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.qos1.message.rejected/client",
        "${app}/publish.qos1.message.rejected/server"})
    public void shouldPublishQos1MessageRejected() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.qos1.message.rejected.in.flight.acknowledged/client",
        "${app}/publish.qos1.message.rejected.in.flight.acknowledged/server"})
    public void shouldPublishQos1MessageRejectedInFlightAcknowledged() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.qos2.message.rejected/client",
        "${app}/publish.qos2.message.rejected/server"})
    public void shouldPublishQos2MessageRejected() throws Exception
    {
        k3po.finish();
    }

    // 2.2.2.2 Malformed Packet, 4.13.1 [MQTT-4.13.1-1]
    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.reject.invalid.property.identifier/client",
        "${app}/session.connect/server"})
    public void shouldPublishRejectInvalidPropertyIdentifier() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.reject.topic.name.wildcard/client",
        "${app}/session.connect/server"})
    public void shouldRejectPublishTopicNameWithWildcard() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.reject.topic.name.empty/client",
        "${app}/session.connect/server"})
    public void shouldRejectPublishTopicNameEmpty() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.reject.topic.name.null.character/client",
        "${app}/session.connect/server"})
    public void shouldRejectPublishTopicNameWithNullCharacter() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.reject.response.topic.wildcard/client",
        "${app}/session.connect/server"})
    public void shouldRejectPublishResponseTopicWithWildcard() throws Exception
    {
        k3po.finish();
    }

    // [MQTT-1.5.4-1]
    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.reject.topic.name.ill.formed.utf8/client",
        "${app}/session.connect/server"})
    public void shouldRejectPublishTopicNameIllFormedUtf8() throws Exception
    {
        k3po.finish();
    }

    // [MQTT-1.5.4-1]
    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.reject.content.type.ill.formed.utf8/client",
        "${app}/session.connect/server"})
    public void shouldRejectPublishContentTypeIllFormedUtf8() throws Exception
    {
        k3po.finish();
    }

    // [MQTT-1.5.4-1]
    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.reject.user.property.key.ill.formed.utf8/client",
        "${app}/session.connect/server"})
    public void shouldRejectPublishUserPropertyKeyIllFormedUtf8() throws Exception
    {
        k3po.finish();
    }

    // [MQTT-1.5.4-1]
    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.reject.user.property.value.ill.formed.utf8/client",
        "${app}/session.connect/server"})
    public void shouldRejectPublishUserPropertyValueIllFormedUtf8() throws Exception
    {
        k3po.finish();
    }

    // [MQTT-1.5.4-2]
    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.reject.content.type.null.character/client",
        "${app}/session.connect/server"})
    public void shouldRejectPublishContentTypeNullCharacter() throws Exception
    {
        k3po.finish();
    }

    // [MQTT-1.5.4-2]
    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.reject.user.property.key.null.character/client",
        "${app}/session.connect/server"})
    public void shouldRejectPublishUserPropertyKeyNullCharacter() throws Exception
    {
        k3po.finish();
    }

    // [MQTT-1.5.4-2]
    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.reject.user.property.value.null.character/client",
        "${app}/session.connect/server"})
    public void shouldRejectPublishUserPropertyValueNullCharacter() throws Exception
    {
        k3po.finish();
    }

    // [MQTT-1.5.4-1]
    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.reject.response.topic.ill.formed.utf8/client",
        "${app}/session.connect/server"})
    public void shouldRejectPublishResponseTopicIllFormedUtf8() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Configure(name = MAXIMUM_PACKET_SIZE_NAME, value = "64")
    @Specification({
        "${net}/publish.reject.maximum.packet.size/client",
        "${app}/session.connect/server"})
    public void shouldRejectPublishExceedingMaximumPacketSize() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.reject.qos.both.bits/client",
        "${app}/session.connect/server"})
    public void shouldRejectPublishWithBothQosBitsSet() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.reject.dup.qos0/client",
        "${app}/session.connect/server"})
    public void shouldRejectPublishDupWithQos0() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.reject.packet.id.zero/client",
        "${app}/session.connect/server"})
    public void shouldRejectPublishPacketIdZero() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/publish.reject.truncated.body/client",
        "${app}/session.connect/server"})
    public void shouldRejectPublishTruncatedBody() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/puback.reject.truncated.body/client",
        "${app}/session.connect/server"})
    public void shouldRejectPubackTruncatedBody() throws Exception
    {
        k3po.finish();
    }
}
