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
package io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.stream;

import static io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.MqttKafkaConfigurationTest.BOOTSTRAP_AVAILABLE_NAME;
import static io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.MqttKafkaConfigurationTest.INSTANCE_ID_NAME;
import static io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.MqttKafkaConfigurationTest.KAFKA_PRODUCE_KEY_HEADERS_SIZE_MAX_NAME;
import static io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.MqttKafkaConfigurationTest.SESSION_ID_NAME;
import static io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.MqttKafkaConfigurationTest.SESSION_STATE_STORE_ENABLED_NAME;
import static io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.MqttKafkaConfigurationTest.SHARED_SUBSCRIPTION_AVAILABLE_NAME;
import static io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.MqttKafkaConfigurationTest.WILL_AVAILABLE_NAME;
import static io.aklivity.zilla.runtime.engine.EngineConfiguration.ENGINE_BUFFER_SLOT_CAPACITY;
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
import io.aklivity.zilla.runtime.engine.test.annotation.Configuration;
import io.aklivity.zilla.runtime.engine.test.annotation.Configure;

public class MqttKafkaPublishProxyIT
{
    private final K3poRule k3po = new K3poRule()
        .addScriptRoot("mqtt", "io/aklivity/zilla/specs/binding/mqtt/kafka/streams/mqtt")
        .addScriptRoot("kafka", "io/aklivity/zilla/specs/binding/mqtt/kafka/streams/kafka");

    private final TestRule timeout = new DisableOnDebug(new Timeout(10, SECONDS));

    private final EngineRule engine = new EngineRule()
        .directory("target/zilla-itests")
        .countersBufferCapacity(8192)
        .configure(ENGINE_BUFFER_SLOT_CAPACITY, 8192)
        .configure(SHARED_SUBSCRIPTION_AVAILABLE_NAME, "false")
        .configure(SESSION_ID_NAME,
            "io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.stream.MqttKafkaSessionProxyIT::supplySessionId")
        .configure(INSTANCE_ID_NAME,
            "io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.stream.MqttKafkaSessionProxyIT::supplyInstanceId")
        .configurationRoot("io/aklivity/zilla/specs/binding/mqtt/kafka/config")
        .external("kafka0")
        .clean();

    @Rule
    public final TestRule chain = outerRule(engine).around(k3po).around(timeout);

    @Test
    @Configuration("proxy.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Specification({
        "${mqtt}/publish.client.sent.abort/client",
        "${kafka}/publish.client.sent.abort/server"})
    public void shouldReceiveClientSentAbort() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Specification({
        "${mqtt}/publish.client.sent.reset/client",
        "${kafka}/publish.client.sent.reset/server"})
    public void shouldReceiveClientSentReset() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Specification({
        "${mqtt}/publish.server.sent.abort/client",
        "${kafka}/publish.server.sent.abort/server"})
    public void shouldReceiveServerSentAbort() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Specification({
        "${mqtt}/publish.server.sent.reset/client",
        "${kafka}/publish.server.sent.reset/server"})
    public void shouldReceiveServerSentReset() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Specification({
        "${mqtt}/publish.server.sent.data/client",
        "${kafka}/publish.server.sent.data/server"})
    public void shouldAbortWhenServerSentData() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Specification({
        "${mqtt}/publish.retained.server.sent.abort/client",
        "${kafka}/publish.retained.server.sent.abort/server"})
    public void shouldPublishRetainedThenReceiveServerSentAbort() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Specification({
        "${mqtt}/publish.retained.server.sent.reset/client",
        "${kafka}/publish.retained.server.sent.reset/server"})
    public void shouldPublishRetainedThenReceiveServerSentReset() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Specification({
        "${mqtt}/publish.retained.server.sent.data/client",
        "${kafka}/publish.retained.server.sent.data/server"})
    public void shouldPublishRetainedThenAbortWhenServerSentData() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Specification({
        "${mqtt}/publish.one.message/client",
        "${kafka}/publish.one.message/server"})
    public void shouldSendOneMessage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Specification({
        "${mqtt}/publish.topic.trailing.empty.level/client",
        "${kafka}/publish.topic.trailing.empty.level/server"})
    public void shouldSendTopicWithTrailingEmptyLevel() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.options.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Specification({
        "${mqtt}/publish.one.message/client",
        "${kafka}/publish.one.message.changed.topic.name/server"})
    public void shouldSendOneMessageWithChangedTopicName() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.when.publish.topic.with.messages.params.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Specification({
        "${mqtt}/publish.one.message/client",
        "${kafka}/publish.one.message.resolve.topic.params/server"})
    public void shouldSendOneMessageWithResolvingParams() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.when.publish.topic.with.messages.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Specification({
        "${mqtt}/publish.topic.space/client",
        "${kafka}/publish.topic.space/server"})
    public void shouldSendUsingTopicSpace() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.when.publish.topic.with.messages.params.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Specification({
        "${mqtt}/publish.topic.space.with.params/client",
        "${kafka}/publish.topic.space.with.params/server"})
    public void shouldSendUsingTopicSpaceWithParams() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.when.publish.topic.with.messages.params.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Specification({
        "${mqtt}/publish.reject.qos2/client",
        "${kafka}/publish.reject.qos2/server"})
    public void shouldRejectPublishWhenTopicSpaceWithParams() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.publish.qos.max.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Specification({
        "${mqtt}/publish.reject.qos2/client",
        "${kafka}/publish.reject.qos2/server"})
    public void shouldRejectPublishWhenQosMaxSet() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.when.client.topic.space.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Configure(name = BOOTSTRAP_AVAILABLE_NAME, value = "false")
    @Specification({
        "${mqtt}/publish.client.topic.space/client",
        "${kafka}/publish.client.topic.space/server"})
    public void shouldSendUsingClientTopicSpace() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Specification({
        "${mqtt}/publish.retained/client",
        "${kafka}/publish.retained/server"})
    public void shouldPublishRetainedMessage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Specification({
        "${mqtt}/publish.many.messages.retain.available/client",
        "${kafka}/publish.many.messages.retain.available/server"})
    public void shouldPublishManyMessagesRetainAvailable() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Specification({
        "${mqtt}/publish.empty.message/client",
        "${kafka}/publish.empty.message/server"})
    public void shouldSendEmptyMessage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Specification({
        "${mqtt}/publish.multiple.messages/client",
        "${kafka}/publish.multiple.messages/server"})
    public void shouldSendMultipleMessages() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Specification({
        "${mqtt}/publish.multiple.clients/client",
        "${kafka}/publish.multiple.clients/server"})
    public void shouldSendMultipleClients() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Specification({
        "${mqtt}/publish.with.user.property/client",
        "${kafka}/publish.with.user.property/server"})
    public void shouldSendWithUserProperty() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Specification({
        "${mqtt}/publish.with.user.properties.distinct/client",
        "${kafka}/publish.with.user.properties.distinct/server"})
    public void shouldSendWithDistinctUserProperties() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Specification({
        "${mqtt}/publish.with.user.properties.repeated/client",
        "${kafka}/publish.with.user.properties.repeated/server"})
    public void shouldSendWithRepeatedUserProperties() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Specification({
        "${mqtt}/publish.qos1/client",
        "${kafka}/publish.qos1/server"})
    public void shouldSendMessageQos1() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Specification({
        "${mqtt}/publish.qos2/client",
        "${kafka}/publish.qos2/server"})
    public void shouldSendMessageQos2() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Configure(name = KAFKA_PRODUCE_KEY_HEADERS_SIZE_MAX_NAME, value = "16")
    @Specification({
        "${mqtt}/publish.qos2.reject.key.headers/client",
        "${kafka}/publish.qos2.reject.key.headers/server"})
    public void shouldPublishQos2RejectKeyHeaders() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Configure(name = SESSION_STATE_STORE_ENABLED_NAME, value = "true")
    @Specification({
        "${mqtt}/publish.qos2.session.store/client",
        "${kafka}/publish.qos2.session.store/server"})
    public void shouldSendMessageQos2WithSessionStateStore() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Configure(name = SESSION_STATE_STORE_ENABLED_NAME, value = "true")
    @Specification({
        "${mqtt}/publish.qos2.session.store.server.sent.reset/client",
        "${kafka}/publish.qos2.session.store.server.sent.reset/server"})
    public void shouldPublishQos2SessionStoreServerSentReset() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Specification({
        "${mqtt}/publish.qos2.server.sent.reset/client",
        "${kafka}/publish.qos2.server.sent.reset/server"})
    public void shouldPublishQos2ServerSentReset() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Configure(name = SESSION_STATE_STORE_ENABLED_NAME, value = "true")
    @Specification({
        "${mqtt}/publish.qos2.session.store.before.offsets/client",
        "${kafka}/publish.qos2.session.store.before.offsets/server"})
    public void shouldSendMessageQos2WithSessionStateStoreBeforeOffsets() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Configure(name = SESSION_STATE_STORE_ENABLED_NAME, value = "true")
    @Specification({
        "${mqtt}/publish.qos2.session.store.in.flight/client",
        "${kafka}/publish.qos2.session.store/server"})
    public void shouldSendMessagesQos2InFlightWithSessionStateStore() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Configure(name = SESSION_STATE_STORE_ENABLED_NAME, value = "true")
    @Specification({
        "${mqtt}/publish.qos2.session.store.persistent.resume/client",
        "${kafka}/publish.qos2.session.store.persistent.resume/server"})
    public void shouldSendMessageQos2ResumingInboundStateFromSessionStateStore() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Configure(name = SESSION_STATE_STORE_ENABLED_NAME, value = "true")
    @Specification({
        "${mqtt}/publish.qos2.session.store.persistent.resume.resend/client",
        "${kafka}/publish.qos2.session.store.persistent.resume.resend/server"})
    public void shouldPublishQos2SessionStorePersistentResumeResend() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Configure(name = SESSION_STATE_STORE_ENABLED_NAME, value = "true")
    @Specification({
        "${mqtt}/publish.qos2.session.store.persistent.no.inbound/client",
        "${kafka}/publish.qos2.session.store.persistent.no.inbound/server"})
    public void shouldSendMessageQos2WithoutStoredInboundStateFromSessionStateStore() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Configure(name = SESSION_STATE_STORE_ENABLED_NAME, value = "true")
    @Specification({
        "${mqtt}/publish.qos2.session.store.persistent.close/client",
        "${kafka}/publish.qos2.session.store.persistent.close/server"})
    public void shouldSendInboundStateWhenSessionEndsWithSessionStateStore() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Configure(name = SESSION_STATE_STORE_ENABLED_NAME, value = "true")
    @Specification({
        "${mqtt}/publish.qos2.session.store.never.expires.close/client",
        "${kafka}/publish.qos2.session.store.persistent.close/server"})
    public void shouldHandBackInboundStateWhenNeverExpiringSessionEndsWithSessionStateStore() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Configure(name = SESSION_STATE_STORE_ENABLED_NAME, value = "true")
    @Specification({
        "${mqtt}/publish.qos2.session.store.never.expires.resume/client",
        "${kafka}/publish.qos2.session.store.persistent.resume/server"})
    public void shouldSendMessageQos2ResumingInboundStateOfNeverExpiringSessionFromSessionStateStore() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Configure(name = SESSION_STATE_STORE_ENABLED_NAME, value = "true")
    @Specification({
        "${mqtt}/publish.qos2.session.store.clean.start.close.unacknowledged/client",
        "${kafka}/publish.qos2.session.store.clean.start.close.unacknowledged/server"})
    public void shouldSendOnlyAcknowledgedInboundStateWhenSessionEndsWithSessionStateStore() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Specification({
        "${mqtt}/publish.qos2.before.session.offsets/client",
        "${kafka}/publish.qos2.before.session.offsets/server"})
    public void shouldSendMessageQos2BeforeSessionOffsets() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Specification({
        "${mqtt}/publish.qos2.pipelined/client",
        "${kafka}/publish.qos2.pipelined/server"})
    public void shouldSendMessagesQos2Pipelined() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Specification({
        "${mqtt}/publish.qos2.pipelined.offset.commit.window/client",
        "${kafka}/publish.qos2.pipelined.offset.commit.window/server"})
    public void shouldSendMessagesQos2PipelinedWithinOffsetCommitWindow() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Specification({
        "${mqtt}/publish.qos2.pipelined.abort/client",
        "${kafka}/publish.qos2.pipelined.abort/server"})
    public void shouldAbortMessagesQos2PipelinedWhileQueued() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Specification({
        "${mqtt}/publish.qos2.abort.before.commit/client",
        "${kafka}/publish.qos2.abort.before.commit/server"})
    public void shouldPublishQos2AbortBeforeCommit() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Specification({
        "${mqtt}/publish.qos2.in.flight/client",
        "${kafka}/publish.qos2.in.flight/server"})
    public void shouldSendMessagesQos2InFlight() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Specification({
        "${mqtt}/publish.qos2.in.flight.reverse.release/client",
        "${kafka}/publish.qos2.in.flight.reverse.release/server"})
    public void shouldSendMessagesQos2InFlightReverseRelease() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Specification({
        "${mqtt}/publish.qos2/client",
        "${kafka}/publish.qos2.offset.commit.credit.window/server"})
    public void shouldSendMessageQos2OffsetCommitCreditWindow() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Specification({
        "${mqtt}/publish.qos2.complete.after.acknowledge/client",
        "${kafka}/publish.qos2.complete.after.acknowledge/server"})
    public void shouldSendMessageQos2CompleteAfterAcknowledge() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Specification({
        "${mqtt}/publish.qos2.no.prior.offsets/client",
        "${kafka}/publish.qos2.no.prior.offsets/server"})
    public void shouldSendMessageQos2NoPriorOffsets() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Specification({
        "${mqtt}/publish.qos2.retained/client",
        "${kafka}/publish.qos2.retained/server"})
    public void shouldSendMessageQos2Retained() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Specification({
        "${mqtt}/publish.qos2.retained.in.flight/client",
        "${kafka}/publish.qos2.retained.in.flight/server"})
    public void shouldSendMessagesQos2RetainedInFlight() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Specification({
        "${mqtt}/publish.qos2.recovery/client",
        "${kafka}/publish.qos2.recovery/server"})
    public void shouldSendMessageQos2DuringRecovery() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Specification({
        "${mqtt}/publish.qos2.recovery.in.flight/client",
        "${kafka}/publish.qos2.recovery.in.flight/server"})
    public void shouldSendMessageQos2InFlightDuringRecovery() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Specification({
        "${mqtt}/publish.qos2.abort/client",
        "${kafka}/publish.qos2.meta.abort/server"})
    public void shouldSessionReceiveQos2MetaSentAbort() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Specification({
        "${mqtt}/publish.qos2.non.clean.abort/client",
        "${kafka}/publish.qos2.offset.fetch.abort/server"})
    public void shouldSessionReceiveQos2OffsetFetchSentAbort() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Specification({
        "${mqtt}/publish.qos2.abort/client",
        "${kafka}/publish.qos2.init.producer.abort/server"})
    public void shouldSessionReceiveQos2InitProducerSentAbort() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Specification({
        "${mqtt}/publish.qos2.offset.commit.abort.phase1/client",
        "${kafka}/publish.qos2.offset.commit.abort.phase1/server"})
    public void shouldPublishReceiveQos2OffsetCommitSentAbort() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Specification({
        "${mqtt}/publish.qos2.offset.commit.abort.phase2/client",
        "${kafka}/publish.qos2.offset.commit.abort.phase2/server"})
    public void shouldSessionReceiveQos2OffsetCommitSentAbort() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Specification({
        "${mqtt}/publish.mixture.qos/client",
        "${kafka}/publish.mixture.qos/server"})
    public void shouldSendMessageMixtureQos() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Configure(name = ENGINE_BUFFER_SLOT_CAPACITY_NAME, value = "8192")
    @Specification({
        "${mqtt}/publish.10k/client",
        "${kafka}/publish.10k/server"})
    public void shouldSendMessage10k() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Specification({
        "${mqtt}/publish.retained.10k/client",
        "${kafka}/publish.retained.10k/server"})
    public void shouldSendRetainedMessageM10k() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Specification({
        "${mqtt}/publish.reject.large.message/client",
        "${kafka}/publish.reject.large.message/server"})
    public void shouldRejectLargeMessage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Configure(name = KAFKA_PRODUCE_KEY_HEADERS_SIZE_MAX_NAME, value = "16")
    @Specification({
        "${mqtt}/publish.reject.key.headers/client",
        "${kafka}/publish.reject.key.headers/server"})
    public void shouldPublishRejectKeyHeaders() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Specification({
        "${mqtt}/publish.retained.window.padding/client",
        "${kafka}/publish.retained.window.padding/server"})
    public void shouldPublishRetainedWindowPadding() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Specification({
        "${mqtt}/publish.server.sent.abort.before.begin/client",
        "${kafka}/publish.server.sent.abort.before.begin/server"})
    public void shouldReceiveServerSentAbortBeforeBegin() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Specification({
        "${mqtt}/publish.empty.retained.message/client",
        "${kafka}/publish.empty.retained.message/server"})
    public void shouldPublishEmptyRetainedMessageAsTombstone() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Specification({
        "${mqtt}/publish.qos1.server.sent.reset/client",
        "${kafka}/publish.qos1.server.sent.reset/server"})
    public void shouldPublishQos1ServerSentReset() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Specification({
        "${mqtt}/publish.qos1.server.sent.reset.in.flight/client",
        "${kafka}/publish.qos1.server.sent.reset.in.flight/server"})
    public void shouldPublishQos1ServerSentResetInFlight() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Specification({
        "${mqtt}/publish.qos1.retain.available.server.sent.reset.in.flight/client",
        "${kafka}/publish.qos1.retain.available.server.sent.reset.in.flight/server"})
    public void shouldPublishQos1RetainAvailableServerSentResetInFlight() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Specification({
        "${mqtt}/publish.qos1.server.sent.reset.after.acknowledged/client",
        "${kafka}/publish.qos1.server.sent.reset.after.acknowledged/server"})
    public void shouldPublishQos1ServerSentResetAfterAcknowledged() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Specification({
        "${mqtt}/publish.qos1.reject.large.message/client",
        "${kafka}/publish.qos1.reject.large.message/server"})
    public void shouldPublishQos1RejectLargeMessage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Configure(name = KAFKA_PRODUCE_KEY_HEADERS_SIZE_MAX_NAME, value = "16")
    @Specification({
        "${mqtt}/publish.qos1.reject.key.headers/client",
        "${kafka}/publish.qos1.reject.key.headers/server"})
    public void shouldPublishQos1RejectKeyHeaders() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Configure(name = WILL_AVAILABLE_NAME, value = "false")
    @Specification({
        "${mqtt}/publish.qos1.retained.server.sent.reset/client",
        "${kafka}/publish.qos1.retained.server.sent.reset/server"})
    public void shouldPublishQos1RetainedServerSentReset() throws Exception
    {
        k3po.finish();
    }
}
