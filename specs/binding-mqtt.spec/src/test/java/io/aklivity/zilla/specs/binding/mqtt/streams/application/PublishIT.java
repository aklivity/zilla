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
package io.aklivity.zilla.specs.binding.mqtt.streams.application;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.junit.rules.RuleChain.outerRule;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.DisableOnDebug;
import org.junit.rules.TestRule;
import org.junit.rules.Timeout;

import io.aklivity.k3po.runtime.junit.annotation.Specification;
import io.aklivity.k3po.runtime.junit.rules.K3poRule;

public class PublishIT
{
    private final K3poRule k3po = new K3poRule()
        .addScriptRoot("app", "io/aklivity/zilla/specs/binding/mqtt/streams/application");

    private final TestRule timeout = new DisableOnDebug(new Timeout(5, SECONDS));

    @Rule
    public final TestRule chain = outerRule(k3po).around(timeout);

    @Test
    @Specification({
        "${app}/publish.messages.no.carry.over.properties/client",
        "${app}/publish.messages.no.carry.over.properties/server"})
    public void shouldSendMessagesWithoutCarryOverProperties() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.one.message.properties/client",
        "${app}/publish.one.message.properties/server"})
    public void shouldSendOneMessage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.subscribe.batched/client",
        "${app}/publish.subscribe.batched/server"})
    public void shouldSendOneMessageSubscribeBatched() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.multiple.messages/client",
        "${app}/publish.multiple.messages/server"})
    public void shouldSendMultipleMessages() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.multiple.messages.100c/client",
        "${app}/publish.multiple.messages.100c/server"})
    public void shouldSendMultipleMessages100c() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.session.takeover/client",
        "${app}/publish.session.takeover/server"})
    public void shouldSendMessageAfterSessionTakeover() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.multiple.clients/client",
        "${app}/publish.multiple.clients/server"})
    public void shouldSendMultipleClients() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.multiple.messages.timeout/client",
        "${app}/publish.multiple.messages.timeout/server"})
    public void shouldPublishMultipleMessagesTimeout() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.with.user.property/client",
        "${app}/publish.with.user.property/server"})
    public void shouldSendWithUserProperty() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.with.user.properties.repeated/client",
        "${app}/publish.with.user.properties.repeated/server"})
    public void shouldSendWithRepeatedUserProperties() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.with.user.properties.distinct/client",
        "${app}/publish.with.user.properties.distinct/server"})
    public void shouldSendWithDistinctUserProperties() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.message.with.topic.alias/client",
        "${app}/publish.message.with.topic.alias/server"})
    public void shouldSendMessageWithTopicAlias() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.messages.with.topic.alias.distinct/client",
        "${app}/publish.messages.with.topic.alias.distinct/server"})
    public void shouldSendMessagesWithTopicAliasDistinct() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.messages.with.topic.alias.repeated/client",
        "${app}/publish.messages.with.topic.alias.repeated/server"})
    public void shouldSendMessagesWithTopicAliasRepeated() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.messages.with.topic.alias.replaced/client",
        "${app}/publish.messages.with.topic.alias.replaced/server"})
    public void shouldSendMessagesWithTopicAliasesReplaced() throws Exception
    {
        k3po.finish();
    }

    // [MQTT-3.3.2-7]
    @Test
    @Specification({
        "${app}/publish.messages.with.topic.alias.invalid.scope/client",
        "${app}/publish.messages.with.topic.alias.invalid.scope/server"})
    public void shouldSendMessagesWithTopicAliasInvalidScope() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.retained/client",
        "${app}/publish.retained/server"})
    public void shouldPublishRetainedMessage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.retained.multiple.topic/client",
        "${app}/publish.retained.multiple.topic/server"})
    public void shouldPublishRetainedMessageMultipleTopic() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.empty.retained.message/client",
        "${app}/publish.empty.retained.message/server"})
    public void shouldSendEmptyRetainedMessage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.empty.message/client",
        "${app}/publish.empty.message/server"})
    public void shouldSendEmptyMessage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.valid.message/client",
        "${app}/publish.valid.message/server"})
    public void shouldPublishValidMessage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.valid.user.property/client",
        "${app}/publish.valid.user.property/server"})
    public void shouldPublishValidUserProperty() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.message.transform.grow/client",
        "${app}/publish.message.transform.grow/server"})
    public void shouldPublishMessageTransformGrow() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.message.transform.shrink/client",
        "${app}/publish.message.transform.shrink/server"})
    public void shouldPublishMessageTransformShrink() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.user.property.transform.shrink/client",
        "${app}/publish.user.property.transform.shrink/server"})
    public void shouldPublishUserPropertyTransformShrink() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.user.property.transform.grow/client",
        "${app}/publish.user.property.transform.grow/server"})
    public void shouldPublishUserPropertyTransformGrow() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.unroutable/client",
        "${app}/publish.unroutable/server"})
    public void shouldRejectUnroutable() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.qos1.dup.after.puback/client",
        "${app}/publish.qos1.dup.after.puback/server"})
    public void shouldPublishQoS1Message() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.qos1.two.topics.interleaved.acks/client",
        "${app}/publish.qos1.two.topics.interleaved.acks/server"})
    public void shouldPublishQoS1MessagesToTwoTopicsWithInterleavedAcks() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.qos1.two.messages.one.ack/client",
        "${app}/publish.qos1.two.messages.one.ack/server"})
    public void shouldPublishTwoQoS1MessagesAcknowledgedTogether() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.qos2.two.topics.interleaved.acks/client",
        "${app}/publish.qos2.two.topics.interleaved.acks/server"})
    public void shouldPublishQoS2MessagesToTwoTopicsWithInterleavedAcks() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.qos2.two.messages.one.ack/client",
        "${app}/publish.qos2.two.messages.one.ack/server"})
    public void shouldPublishTwoQoS2MessagesAcknowledgedTogether() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.qos2.no.dupicate.before.pubrel/client",
        "${app}/publish.qos2.no.dupicate.before.pubrel/server"})
    public void shouldPublishQoS2NoDupBeforePubrel() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.qos2.ack.with.reasoncode/client",
        "${app}/publish.qos2.ack.with.reasoncode/server"})
    public void shouldPublishQoS2MessageAckWithReasoncode() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.qos2.recovery/client",
        "${app}/publish.qos2.recovery/server"})
    public void shouldReleaseQos2PacketIdDuringRecovery() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.qos2.recovery.duplicate/client",
        "${app}/publish.qos2.recovery.duplicate/server"})
    public void shouldPublishQos2RecoveryDuplicate() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.mixture.qos/client",
        "${app}/publish.mixture.qos/server"})
    public void shouldPublishMixtureQos() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.pipelined.qos1.ack.out.of.order/client",
        "${app}/publish.pipelined.qos1.ack.out.of.order/server"})
    public void shouldPublishPipelinedQos1AckOutOfOrder() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.pipelined.qos2.ack.out.of.order/client",
        "${app}/publish.pipelined.qos2.ack.out.of.order/server"})
    public void shouldPublishPipelinedQos2AckOutOfOrder() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.10k/client",
        "${app}/publish.10k/server"})
    public void shouldPublish10k() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.fragmented.message.shared.budget/client",
        "${app}/publish.fragmented.message.shared.budget/server"})
    public void shouldPublishFragmentedMessageSharedBudget() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.message.shared.budget/client",
        "${app}/publish.message.shared.budget/server"})
    public void shouldPublishMessageSharedBudget() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.message.shared.budget.client.sent.abort/client",
        "${app}/publish.message.shared.budget.client.sent.abort/server"})
    public void shouldPublishMessageSharedBudgetClientSentAbort() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.retained.message.shared.budget/client",
        "${app}/publish.retained.message.shared.budget/server"})
    public void shouldPublishRetainedMessageSharedBudget() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.reject.large.message/client",
        "${app}/publish.reject.large.message/server"})
    public void shouldRejectLargeMessage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.topic.guarded.identity.param/client",
        "${app}/publish.topic.guarded.identity.param/server"})
    public void shouldPublishToTopicWithGuardedIdentityParam() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.invalid.topic.guarded.identity.param/client",
        "${app}/publish.invalid.topic.guarded.identity.param/server"})
    public void shouldRejectTopicWithInvalidGuardedIdentityParam() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.retained.per.connection/client",
        "${app}/publish.retained.per.connection/server"})
    public void shouldPublishNonRetainedAfterRetainedOnOtherConnection() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/recovery.pubrel.unknown.packet.id/client",
        "${app}/recovery.pubrel.unknown.packet.id/server"})
    public void shouldCompleteRecoveredPubrelWithUnknownPacketId() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.qos1.unroutable/client",
        "${app}/publish.qos1.unroutable/server"})
    public void shouldPublishQos1Unroutable() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.qos2.unroutable/client",
        "${app}/publish.qos2.unroutable/server"})
    public void shouldPublishQos2Unroutable() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.qos2.reject.retain.not.supported/client",
        "${app}/publish.qos2.reject.retain.not.supported/server"})
    public void shouldRejectQos2RetainedRetainNotSupported() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.qos1.reset.mid.payload/client",
        "${app}/publish.qos1.reset.mid.payload/server"})
    public void shouldAcknowledgeQos1PublishResetMidPayload() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.qos1.reset.in.flight/client",
        "${app}/publish.qos1.reset.in.flight/server"})
    public void shouldAcknowledgeQos1PublishesInFlightReset() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.qos2.reset/client",
        "${app}/publish.qos2.reset/server"})
    public void shouldAcknowledgeQos2PublishReset() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.qos1.reset/client",
        "${app}/publish.qos1.reset/server"})
    public void shouldAcknowledgeQos1PublishReset() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.qos1.empty.reset.before.window/client",
        "${app}/publish.qos1.empty.reset.before.window/server"})
    public void shouldAcknowledgeQos1EmptyPublishResetBeforeWindow() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.qos2.empty.reset.before.window/client",
        "${app}/publish.qos2.empty.reset.before.window/server"})
    public void shouldAcknowledgeQos2EmptyPublishResetBeforeWindow() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.qos1.message.rejected/client",
        "${app}/publish.qos1.message.rejected/server"})
    public void shouldPublishQos1MessageRejected() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.qos1.message.rejected.in.flight.acknowledged/client",
        "${app}/publish.qos1.message.rejected.in.flight.acknowledged/server"})
    public void shouldPublishQos1MessageRejectedInFlightAcknowledged() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.qos2.message.rejected/client",
        "${app}/publish.qos2.message.rejected/server"})
    public void shouldPublishQos2MessageRejected() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.qos1.message.rejected.close.connection/client",
        "${app}/publish.qos1.message.rejected.close.connection/server"})
    public void shouldPublishQos1MessageRejectedCloseConnection() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.abort.mid.payload.close.connection/client",
        "${app}/publish.abort.mid.payload.close.connection/server"})
    public void shouldPublishAbortMidPayloadCloseConnection() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.subscribe.batched.v4/client",
        "${app}/publish.subscribe.batched.v4/server"})
    public void shouldPublishSubscribeBatchedV4() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/server.sent.publish.qos.exceeds.maximum/client",
        "${app}/server.sent.publish.qos.exceeds.maximum/server"})
    public void shouldServerSentPublishQosExceedsMaximum() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.topic.multibyte/client",
        "${app}/publish.topic.multibyte/server"})
    public void shouldSendOneMessageWithMultibyteTopic() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.one.message.second.client/client",
        "${app}/publish.one.message.second.client/server"})
    public void shouldPublishOneMessageFromSecondClient() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.qos1.acks.reordered.with.reason.codes/client",
        "${app}/publish.qos1.acks.reordered.with.reason.codes/server"})
    public void shouldPublishQos1AcksReorderedWithReasonCodes() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.qos2.exchange.complete/client",
        "${app}/publish.qos2.exchange.complete/server"})
    public void shouldPublishQos2ExchangeComplete() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.qos2.pubrec.failure.reason.code/client",
        "${app}/publish.qos2.pubrec.failure.reason.code/server"})
    public void shouldPublishQos2PubrecFailureReasonCode() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.qos2.pubcomp.packet.id.not.found/client",
        "${app}/publish.qos2.pubcomp.packet.id.not.found/server"})
    public void shouldPublishQos2PubcompPacketIdNotFound() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.qos2.acks.reordered/client",
        "${app}/publish.qos2.acks.reordered/server"})
    public void shouldPublishQos2AcksReordered() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/publish.many.messages/client",
        "${app}/publish.many.messages/server"})
    public void shouldPublishManyMessages() throws Exception
    {
        k3po.finish();
    }
}
