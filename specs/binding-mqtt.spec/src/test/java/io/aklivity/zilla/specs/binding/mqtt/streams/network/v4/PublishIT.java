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
package io.aklivity.zilla.specs.binding.mqtt.streams.network.v4;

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
        .addScriptRoot("net", "io/aklivity/zilla/specs/binding/mqtt/streams/network/v4");

    private final TestRule timeout = new DisableOnDebug(new Timeout(5, SECONDS));

    @Rule
    public final TestRule chain = outerRule(k3po).around(timeout);

    @Test
    @Specification({
        "${net}/publish.reject.retain.not.supported/client",
        "${net}/publish.reject.retain.not.supported/server"})
    public void shouldRejectPublishRetainNotSupported() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/publish.multiple.messages/client",
        "${net}/publish.multiple.messages/server"})
    public void shouldSendMultipleMessages() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/publish.multiple.messages.100c/client",
        "${net}/publish.multiple.messages.100c/server"})
    public void shouldSendMultipleMessages100c() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/publish.multiple.messages.disconnect/client",
        "${net}/publish.multiple.messages.disconnect/server"})
    public void shouldPublishMultipleMessagesAndDisconnect() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/publish.multiple.messages.unfragmented/client",
        "${net}/publish.multiple.messages.unfragmented/server"})
    public void shouldSendMultipleMessagesUnfragmented() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/publish.multiple.messages.with.delay/client",
        "${net}/publish.multiple.messages.with.delay/server"})
    public void shouldSendMultipleMessagesWithDelay() throws Exception
    {
        k3po.start();
        k3po.awaitBarrier("PUBLISHED_MESSAGE_TWO");
        k3po.notifyBarrier("PUBLISH_MESSAGE_THREE");
        k3po.finish();
    }

    // [MQTT-2.2.1-2]
    @Test
    @Specification({
        "${net}/publish.reject.qos0.with.packet.id/client",
        "${net}/publish.reject.qos0.with.packet.id/server"})
    public void shouldRejectQos0WithPackedId() throws Exception
    {
        k3po.finish();
    }

    // [MQTT-2.2.1-3]
    @Test
    @Specification({
        "${net}/publish.reject.qos1.without.packet.id/client",
        "${net}/publish.reject.qos1.without.packet.id/server"})
    public void shouldRejectQos1WithoutPackedId() throws Exception
    {
        k3po.finish();
    }

    // [MQTT-2.2.1-3]
    @Test
    @Specification({
        "${net}/publish.reject.qos2.without.packet.id/client",
        "${net}/publish.reject.qos2.without.packet.id/server"})
    public void shouldRejectQos2WithoutPackedId() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/publish.topic.not.routed/client",
        "${net}/publish.topic.not.routed/server"})
    public void shouldRejectTopicNotRouted() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/publish.retained/client",
        "${net}/publish.retained/server"})
    public void shouldPublishRetainedMessage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/publish.retained.multiple.topic/client",
        "${net}/publish.retained.multiple.topic/server"})
    public void shouldPublishRetainedMessageMultipleTopic() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/publish.empty.retained.message/client",
        "${net}/publish.empty.retained.message/server"})
    public void shouldSendEmptyRetainedMessage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/publish.empty.message/client",
        "${net}/publish.empty.message/server"})
    public void shouldSendEmptyMessage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/publish.subscribe.batched/client",
        "${net}/publish.subscribe.batched/server"})
    public void shouldPublishSubscribeBatched() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/publish.invalid.message/client",
        "${net}/publish.invalid.message/server"})
    public void shouldPublishInvalidMessage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/publish.valid.message/client",
        "${net}/publish.valid.message/server"})
    public void shouldPublishValidMessage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/publish.message.transform.grow/client",
        "${net}/publish.message.transform.grow/server"})
    public void shouldPublishMessageTransformGrow() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/publish.message.transform.shrink/client",
        "${net}/publish.message.transform.shrink/server"})
    public void shouldPublishMessageTransformShrink() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/publish.unroutable/client",
        "${net}/publish.unroutable/server"})
    public void shouldRejectUnroutable() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/publish.qos1.unroutable/client",
        "${net}/publish.qos1.unroutable/server"})
    public void shouldRejectQos1Unroutable() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/publish.qos1.dup.after.puback/client",
        "${net}/publish.qos1.dup.after.puback/server"})
    public void shouldPublishQoS1Message() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/publish.qos1.two.topics.interleaved.acks/client",
        "${net}/publish.qos1.two.topics.interleaved.acks/server"})
    public void shouldPublishQoS1MessagesToTwoTopicsWithInterleavedAcks() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/publish.qos1.two.messages.one.ack/client",
        "${net}/publish.qos1.two.messages.one.ack/server"})
    public void shouldPublishTwoQoS1MessagesAcknowledgedTogether() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/publish.qos2.two.topics.interleaved.acks/client",
        "${net}/publish.qos2.two.topics.interleaved.acks/server"})
    public void shouldPublishQoS2MessagesToTwoTopicsWithInterleavedAcks() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/publish.qos2.two.messages.one.ack/client",
        "${net}/publish.qos2.two.messages.one.ack/server"})
    public void shouldPublishTwoQoS2MessagesAcknowledgedTogether() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/publish.qos2.no.dupicate.before.pubrel/client",
        "${net}/publish.qos2.no.dupicate.before.pubrel/server"})
    public void shouldPublishQoS2NoDupBeforePubrel() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/publish.mixture.qos/client",
        "${net}/publish.mixture.qos/server"})
    public void shouldPublishMixtureQos() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/publish.pipelined.qos1.ack.out.of.order/client",
        "${net}/publish.pipelined.qos1.ack.out.of.order/server"})
    public void shouldPublishPipelinedQos1AckOutOfOrder() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/publish.10k/client",
        "${net}/publish.10k/server"})
    public void shouldPublish10k() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/publish.topic.guarded.identity.param/client",
        "${net}/publish.topic.guarded.identity.param/server"})
    public void shouldPublishToTopicWithGuardedIdentityParam() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/publish.invalid.topic.guarded.identity.param/client",
        "${net}/publish.invalid.topic.guarded.identity.param/server"})
    public void shouldRejectTopicWithInvalidGuardedIdentityParam() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/ack.pubrel.unknown.packet.id/client",
        "${net}/ack.pubrel.unknown.packet.id/server"})
    public void shouldCompletePubrelWithUnknownPacketId() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/recovery.pubrel.unknown.packet.id/client",
        "${net}/recovery.pubrel.unknown.packet.id/server"})
    public void shouldCompleteRecoveredPubrelWithUnknownPacketId() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/publish.qos1.message.rejected.close.connection/client",
        "${net}/publish.qos1.message.rejected.close.connection/server"})
    public void shouldPublishQos1MessageRejectedCloseConnection() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/publish.abort.mid.payload.close.connection/client",
        "${net}/publish.abort.mid.payload.close.connection/server"})
    public void shouldPublishAbortMidPayloadCloseConnection() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/publish.reject.topic.name.wildcard/client",
        "${net}/publish.reject.topic.name.wildcard/server"})
    public void shouldRejectPublishTopicNameWithWildcard() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/publish.reject.topic.name.empty/client",
        "${net}/publish.reject.topic.name.empty/server"})
    public void shouldRejectPublishTopicNameEmpty() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/publish.reject.topic.name.null.character/client",
        "${net}/publish.reject.topic.name.null.character/server"})
    public void shouldRejectPublishTopicNameWithNullCharacter() throws Exception
    {
        k3po.finish();
    }

    // [MQTT-1.5.3-1]
    @Test
    @Specification({
        "${net}/publish.reject.topic.name.ill.formed.utf8/client",
        "${net}/publish.reject.topic.name.ill.formed.utf8/server"})
    public void shouldRejectPublishTopicNameIllFormedUtf8() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/publish.limit.refused/client",
        "${net}/publish.limit.refused/server" })
    public void shouldRefusePublishBeyondLimit() throws Exception
    {
        k3po.finish();
    }
}
