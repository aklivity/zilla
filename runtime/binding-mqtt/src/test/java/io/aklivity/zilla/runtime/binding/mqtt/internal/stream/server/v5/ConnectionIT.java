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
import static io.aklivity.zilla.runtime.binding.mqtt.internal.MqttConfigurationTest.CLIENT_ID_NAME;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.MqttConfigurationTest.CONNECT_TIMEOUT_NAME;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.MqttConfigurationTest.KEEP_ALIVE_MINIMUM_NAME;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.MqttConfigurationTest.PUBLISH_QOS_MAX_NAME;
import static io.aklivity.zilla.runtime.engine.EngineConfiguration.ENGINE_DRAIN_ON_CLOSE;
import static io.aklivity.zilla.runtime.engine.test.EngineRule.ENGINE_TIMER_WHEEL_TICK_MILLIS_NAME;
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

public class ConnectionIT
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
        .configure(ENGINE_TIMER_WHEEL_TICK_MILLIS_NAME, "1")
        .configurationRoot("io/aklivity/zilla/specs/binding/mqtt/config")
        .external("app0")
        .clean();

    @Rule
    public final TestRule chain = outerRule(engine).around(k3po).around(timeout);

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/connect.successful/client",
        "${app}/session.connect/server"})
    public void shouldConnect() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.log.event.yaml")
    @Specification({
        "${net}/connect.successful/client",
        "${app}/session.connect/server"})
    public void shouldConnectAndLog() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.credentials.username.yaml")
    @Specification({
        "${net}/connect.username.authentication.successful/client",
        "${app}/session.connect.authorization/server"})
    public void shouldAuthenticateUsernameAndConnect() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.credentials.username.route.not.authorized.yaml")
    @Specification({
        "${net}/connect.route.not.authorized/client"})
    public void shouldConnectRouteNotAuthorized() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.credentials.username.yaml")
    @Specification({
        "${net}/connect.username.authentication.failed/client"})
    public void shouldFailUsernameAuthentication() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.credentials.password.yaml")
    @Specification({
        "${net}/connect.password.authentication.successful/client",
        "${app}/session.connect.authorization/server"})
    public void shouldAuthenticatePasswordAndConnect() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.credentials.password.yaml")
    @Specification({
        "${net}/connect.password.authentication.failed/client"})
    public void shouldFailPasswordAuthentication() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/connect.server.assigned.client.id/client",
        "${app}/session.connect/server"})
    @Configure(name = CLIENT_ID_NAME, value = "client")
    public void shouldConnectWithServerAssignedClientId() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/connect.reject.missing.client.id/client"})
    public void shouldRejectMissingClientId() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/connect.reject.exceeding.max.client.id/client"})
    public void shouldRejectExceedingClientIdMax() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/disconnect/client",
        "${app}/session.connect/server"})
    public void shouldConnectThenDisconnect() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/disconnect.no.reasoncode.no.properties/client",
        "${app}/session.connect/server"})
    public void shouldConnectThenDisconnectWithNoReasonCodeNoProperties() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/disconnect.after.subscribe.and.publish/client",
        "${app}/disconnect.after.subscribe.and.publish/server"})
    public void shouldDisconnectAfterSubscribeAndPublish() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/connect.invalid.protocol.version/client"})
    public void shouldRejectInvalidProtocolVersion() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.protocol.version.v4.yaml")
    @Specification({
        "${net}/connect.unsupported.protocol.version/client"})
    public void shouldRejectUnsupportedProtocolVersion() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/connect.invalid.flags/client"})
    public void shouldRejectMalformedConnectPacket() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/connect.invalid.authentication.method/client"})
    public void shouldRejectBadAuthenticationMethod() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/disconnect.reject.invalid.fixed.header.flags/client",
        "${app}/session.connect/server"})
    public void shouldRejectMalformedDisconnectPacket() throws Exception
    {
        k3po.finish();
    }

    // [MQTT-3.1.0-2]
    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/connect.reject.second.connect/client",
        "${app}/session.connect/server"})
    public void shouldRejectSecondConnectPacket() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/connect.successful.fragmented/client",
        "${app}/session.connect/server"})
    public void shouldConnectFragmented() throws Exception
    {
        k3po.finish();
    }

    // [MQTT-3.1.0-1]
    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/connect.reject.other.packet.before.connect/client"})
    public void shouldRejectOtherPacketBeforeConnect() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/connect.reject.topic.alias.maximum.repeated/client"})
    public void shouldRejectConnectWhenTopicAliasMaximumRepeated() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/client.sent.close/client",
        "${app}/client.sent.close/server"})
    public void shouldReceiveClientSentClose() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/client.sent.abort/client",
        "${app}/client.sent.abort/server"})
    public void shouldReceiveClientSentAbort() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/client.sent.reset/client",
        "${app}/client.sent.abort/server"})
    public void shouldReceiveClientSentReset() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/disconnect.after.keep.alive.timeout/client",
        "${app}/session.connect/server"})
    @Configure(name = KEEP_ALIVE_MINIMUM_NAME, value = "1")
    public void shouldDisconnectClientAfterKeepAliveTimeout() throws Exception
    {
        k3po.start();
        k3po.awaitBarrier("CONNECTED");
        clock.advanceBy(1500L);
        k3po.finish();
    }

    @Test
    @Configuration("server.credentials.username.expiring.yaml")
    @Specification({
        "${net}/disconnect.after.guard.session.expired/client",
        "${app}/session.connect.authorization/server"})
    public void shouldDisconnectClientAfterGuardSessionExpired() throws Exception
    {
        k3po.start();
        k3po.awaitBarrier("CONNECTED");
        clock.advanceBy(1000L);
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/connect.timeout.before.connect/client"})
    @Configure(name = CONNECT_TIMEOUT_NAME, value = "1")
    public void shouldTimeoutBeforeConnect() throws Exception
    {
        k3po.start();
        k3po.awaitBarrier("CONNECTED");
        clock.advanceBy(1000L);
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/connect.maximum.qos.0/client",
        "${app}/connect.maximum.qos.0/server"})
    public void shouldConnectWithMaximumQos0() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/connect.retain.not.supported/client",
        "${app}/connect.retain.not.supported/server"})
    public void shouldConnectWithRetainNotSupported() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/connect.reject.will.retain.not.supported/client",
        "${app}/connect.reject.will.retain.not.supported/server"})
    public void shouldRejectConnectWillRetainNotSupported() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/connect.reject.password.flag.no.password/client"})
    public void shouldRejectConnectWithPasswordFlagSetNoPassword() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/connect.reject.password.no.password.flag/client"})
    public void shouldRejectConnectWithPasswordNoPasswordFlag() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/connect.reject.username.flag.only/client"})
    public void shouldRejectConnectWithUsernameFlagNoUsername() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/connect.reject.username.flag.missing/client"})
    public void shouldRejectConnectWithUsernameNoUsernameFlag() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/connect.reject.will.payload.missing/client"})
    public void shouldRejectConnectWillPayloadMissing() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/connect.reject.will.properties.missing/client"})
    public void shouldRejectConnectWillPropertiesMissing() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/connect.reject.will.topic.missing/client"})
    public void shouldRejectConnectWillTopicMissing() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/connect.will.invalid.will.qos/client"})
    public void shouldRejectInvalidWillQos() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/connect.will.reject.will.qos.1.without.will.flag/client"})
    public void shouldRejectWillQos1WithoutWillFlag() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/connect.will.reject.will.qos.2.without.will.flag/client"})
    public void shouldRejectWillQos2WithoutWillFlag() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/connect.will.reject.will.retain.without.will.flag/client"})
    public void shouldRejectWillRetainWithoutWillFlag() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/connect.max.packet.size.exceeded/client",
        "${app}/connect.max.packet.size.exceeded/server"})
    public void shouldRejectMaxPacketSizeExceeded() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/connect.server.defined.keep.alive.default.minimum/client",
        "${app}/session.connect/server"})
    public void shouldConnectWithServerDefinedKeepAliveDefaultMinimum() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/connect.server.defined.keep.alive/client",
        "${app}/session.connect/server"})
    @Configure(name = KEEP_ALIVE_MINIMUM_NAME, value = "10")
    public void shouldConnectWithServerDefinedKeepAlive() throws Exception
    {
        k3po.start();
        k3po.awaitBarrier("CONNECTED");
        clock.advanceBy(2000L);
        k3po.notifyBarrier("WAIT_2_SECONDS");
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/connect.subscribe.batched/client",
        "${app}/subscribe.topic.filter.single.exact/server"})
    public void shouldConnectAndSubscribeFalseStart() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/connect.subscribe.batched.session.window.after.connack/client",
        "${app}/subscribe.topic.filter.single.exact.session.window.after.connack/server"})
    public void shouldConnectAndSubscribeBatchedWithSessionWindowAfterConnack() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/disconnect.invalid.session.expiry/client",
        "${app}/session.connect/server"})
    public void shouldRejectInvalidSessionExpiryOnDisconnect() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/connect.non.successful.connack/client",
        "${app}/connect.non.successful.connack/server"})
    public void shouldResetWithReasonCodeOnNonSuccessfulConnack() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/connect.non.successful.disconnect/client",
        "${app}/connect.non.successful.disconnect/server"})
    public void shouldResetWithReasonCodeOnNonSuccessfulDisconnect() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/connect.non.successful.connack.reason.string.exceeds.maximum.packet.size/client",
        "${app}/connect.non.successful.connack.reason.string.exceeds.maximum.packet.size/server"})
    public void shouldOmitReasonStringFromConnackWhenExceedingMaximumPacketSize() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/connect.non.successful.disconnect.reason.exceeds.maximum.packet.size/client",
        "${app}/connect.non.successful.disconnect.reason.exceeds.maximum.packet.size/server"})
    public void shouldOmitReasonAndUserPropertiesFromDisconnectWhenExceedingMaximumPacketSize() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/connect.non.successful.disconnect.reason.within.maximum.packet.size/client",
        "${app}/connect.non.successful.disconnect.reason.within.maximum.packet.size/server"})
    public void shouldSendReasonAndUserPropertiesOnDisconnectWithinMaximumPacketSize() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.credentials.username.max.sessions.yaml")
    @Specification({
        "${net}/connect.username.reauthorize.after.disconnect/client",
        "${app}/connect.username.reauthorize.after.disconnect/server"})
    public void shouldReauthorizeUsernameAfterDisconnect() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/server.sent.abort.before.begin/client",
        "${app}/server.sent.abort.before.begin/server"})
    public void shouldReceiveServerSentAbortBeforeBegin() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/connect.max.packet.size.other.connection.publish/client",
        "${app}/connect.max.packet.size.other.connection.publish/server"})
    public void shouldPublishLargerThanOtherConnectionMaximumPacketSize() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/connect.max.packet.size.other.connection.subscribe/client",
        "${app}/connect.max.packet.size.other.connection.subscribe/server"})
    public void shouldSubscribeLargerThanOtherConnectionMaximumPacketSize() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/connect.reject.maximum.packet.size.repeated/client"})
    public void shouldRejectRepeatedMaximumPacketSize() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/connect.max.packet.size.exceeded.by.packet.overhead/client",
        "${app}/connect.max.packet.size.exceeded.by.packet.overhead/server"})
    public void shouldDropPublishWhenPacketExceedsMaximumPacketSize() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/connect.reject.receive.maximum.zero/client"})
    public void shouldRejectZeroReceiveMaximum() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/connect.reject.receive.maximum.repeated/client"})
    public void shouldRejectRepeatedReceiveMaximum() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/connect.publish.maximum.qos.1/client",
        "${app}/connect.publish.maximum.qos.1/server"})
    public void shouldConnectWithPublishMaximumQos1() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/connect.publish.maximum.qos.0/client",
        "${app}/connect.publish.maximum.qos.0/server"})
    public void shouldConnectWithPublishMaximumQos0() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Configure(name = PUBLISH_QOS_MAX_NAME, value = "at_least_once")
    @Specification({
        "${net}/connect.will.reject.will.qos.2.publish.maximum.qos.1/client",
        "${app}/connect.will.reject.will.qos.2.publish.maximum.qos.1/server"})
    public void shouldRejectWillQos2WhenPublishMaximumQos1() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/connect.will.reject.will.qos.2.publish.maximum.qos.1/client",
        "${app}/connect.will.reject.will.qos.2.session.reply.publish.maximum.qos.1/server"})
    public void shouldRejectWillQos2WhenSessionReplyPublishMaximumQos1() throws Exception
    {
        k3po.finish();
    }

    // 2.2.2.2 Malformed Packet, 4.13.1
    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/connect.reject.invalid.property.identifier/client"})
    public void shouldConnectRejectInvalidPropertyIdentifier() throws Exception
    {
        k3po.finish();
    }

    // 2.2.2.2 Malformed Packet, 4.13.1
    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/connect.will.reject.invalid.property.identifier/client"})
    public void shouldConnectWillRejectInvalidPropertyIdentifier() throws Exception
    {
        k3po.finish();
    }

    // 2.2.2.2 Malformed Packet, 4.13.1 [MQTT-4.13.1-1]
    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/disconnect.reject.invalid.property.identifier/client",
        "${app}/session.connect/server"})
    public void shouldDisconnectRejectInvalidPropertyIdentifier() throws Exception
    {
        k3po.finish();
    }

    // [MQTT-1.5.4-1]
    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/connect.reject.client.id.ill.formed.utf8/client"})
    public void shouldRejectConnectClientIdIllFormedUtf8() throws Exception
    {
        k3po.finish();
    }

    // [MQTT-1.5.4-2]
    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/connect.reject.client.id.null.character/client"})
    public void shouldRejectConnectClientIdNullCharacter() throws Exception
    {
        k3po.finish();
    }

    // [MQTT-1.5.4-1]
    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/connect.reject.user.name.ill.formed.utf8/client"})
    public void shouldRejectConnectUserNameIllFormedUtf8() throws Exception
    {
        k3po.finish();
    }

    // [MQTT-1.5.4-2]
    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/connect.reject.user.name.null.character/client"})
    public void shouldRejectConnectUserNameNullCharacter() throws Exception
    {
        k3po.finish();
    }

    // [MQTT-1.5.4-1]
    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/connect.reject.will.topic.ill.formed.utf8/client"})
    public void shouldRejectConnectWillTopicIllFormedUtf8() throws Exception
    {
        k3po.finish();
    }

    // [MQTT-1.5.4-2]
    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/connect.reject.will.topic.null.character/client"})
    public void shouldRejectConnectWillTopicNullCharacter() throws Exception
    {
        k3po.finish();
    }

    // [MQTT-1.5.4-1]
    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/connect.reject.will.content.type.ill.formed.utf8/client"})
    public void shouldRejectConnectWillContentTypeIllFormedUtf8() throws Exception
    {
        k3po.finish();
    }

    // [MQTT-1.5.4-1]
    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/connect.reject.will.response.topic.ill.formed.utf8/client"})
    public void shouldRejectConnectWillResponseTopicIllFormedUtf8() throws Exception
    {
        k3po.finish();
    }

    // [MQTT-1.5.4-1]
    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/connect.reject.will.user.property.key.ill.formed.utf8/client"})
    public void shouldRejectConnectWillUserPropertyKeyIllFormedUtf8() throws Exception
    {
        k3po.finish();
    }

    // [MQTT-1.5.4-1]
    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/connect.reject.will.user.property.value.ill.formed.utf8/client"})
    public void shouldRejectConnectWillUserPropertyValueIllFormedUtf8() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/disconnect.after.shared.subscription/client",
        "${app}/disconnect.after.shared.subscription/server"})
    public void shouldDisconnectAfterSharedSubscription() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/connect.shared.subscriptions.not.supported/client",
        "${app}/session.connect.shared.subscriptions.not.supported/server"})
    public void shouldConnectSharedSubscriptionsNotSupported() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/connect.reject.will.topic.no.will.flag/client"})
    public void shouldRejectConnectWillTopicNoWillFlag() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/connect.reject.second.connect.before.connack/client",
        "${app}/session.reject.second.connect.before.connack/server"})
    public void shouldRejectSecondConnectBeforeConnack() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Configure(name = KEEP_ALIVE_MINIMUM_NAME, value = "1")
    @Specification({
        "${net}/connect.keep.alive.timeout.before.connack/client",
        "${app}/session.keep.alive.timeout.before.connack/server"})
    public void shouldCloseWithoutConnackAfterKeepAliveTimeoutBeforeConnack() throws Exception
    {
        k3po.start();
        k3po.awaitBarrier("SESSION_OPENED");
        clock.advanceBy(1500L);
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/disconnect.reason.string/client",
        "${app}/session.connect/server"})
    public void shouldDisconnectWithReasonString() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/disconnect.user.property/client",
        "${app}/session.connect/server"})
    public void shouldDisconnectWithUserProperty() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/disconnect.session.expiry/client",
        "${app}/session.connect.with.session.expiry/server"})
    public void shouldDisconnectWithSessionExpiryAfterConnectWithSessionExpiry() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/disconnect.reject.server.reference/client",
        "${app}/session.connect/server"})
    public void shouldRejectDisconnectWithServerReference() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/disconnect.reject.invalid.fixed.header.flags.no.reason.code/client",
        "${app}/session.connect/server"})
    public void shouldRejectDisconnectInvalidFixedHeaderFlagsNoReasonCode() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/disconnect.followed.by.pingreq/client",
        "${app}/session.connect/server"})
    public void shouldDisconnectFollowedByPingreq() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/connect.reject.packet.type.zero/client",
        "${app}/session.connect/server"})
    public void shouldRejectPacketTypeZero() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/connect.reject.will.topic.wildcard/client"})
    public void shouldRejectWillTopicWildcard() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/connect.reject.will.response.topic.wildcard/client"})
    public void shouldRejectWillResponseTopicWildcard() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/disconnect.update.session.expiry/client",
        "${app}/session.disconnect.update.session.expiry/server"})
    public void shouldDisconnectWithUpdatedSessionExpiry() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.will.limited.yaml")
    @Specification({
        "${net}/connect.will.limit.refused/client" })
    public void shouldRefuseConnectWithWillBeyondLimit() throws Exception
    {
        k3po.finish();
    }
}
