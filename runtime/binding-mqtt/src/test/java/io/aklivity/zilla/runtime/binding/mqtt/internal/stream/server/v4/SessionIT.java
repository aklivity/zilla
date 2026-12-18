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
package io.aklivity.zilla.runtime.binding.mqtt.internal.stream.server.v4;

import static io.aklivity.zilla.runtime.binding.mqtt.internal.MqttConfiguration.PUBLISH_TIMEOUT;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.MqttConfigurationTest.KEEP_ALIVE_MINIMUM_NAME;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.MqttConfigurationTest.SESSION_LEASE_NAME;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.MqttConfigurationTest.SESSION_RENEW_NAME;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.MqttConfigurationTest.SESSION_STATE_STORE_ENABLED_NAME;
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

public class SessionIT
{
    private final K3poRule k3po = new K3poRule()
        .addScriptRoot("net", "io/aklivity/zilla/specs/binding/mqtt/streams/network/v4")
        .addScriptRoot("app", "io/aklivity/zilla/specs/binding/mqtt/streams/application");

    private final TestRule timeout = new DisableOnDebug(new Timeout(10, SECONDS));

    private final EngineRule engine = new EngineRule()
        .directory("target/zilla-itests")
        .countersBufferCapacity(8192)
        .configure(PUBLISH_TIMEOUT, 1L)
        .configure(ENGINE_DRAIN_ON_CLOSE, false)
        .configurationRoot("io/aklivity/zilla/specs/binding/mqtt/config")
        .external("app0")
        .external("app1")
        .clean();

    @Rule
    public final TestRule chain = outerRule(engine).around(k3po).around(timeout);

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/session.subscribe/client",
        "${app}/session.subscribe.v4/server"})
    public void shouldSubscribeSaveSubscriptionsInSession() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/session.subscribe.multiple.isolated/client",
        "${app}/session.subscribe.multiple.isolated.v4/server"})
    public void shouldSubscribeMultipleSaveSubscriptionsInSession() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/session.subscribe.via.session.state/client",
        "${app}/session.subscribe.via.session.state/server"})
    public void shouldSubscribeViaSessionState() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/session.unsubscribe.after.subscribe/client",
        "${app}/session.unsubscribe.after.subscribe.v4/server"})
    public void shouldUnsubscribeSaveNewSessionState() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/session.unsubscribe.after.subscribe.deferred/client",
        "${app}/session.unsubscribe.after.subscribe.deferred.v4/server"})
    public void shouldUnsubscribeAfterSubscribeDeferred() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/session.subscribe/client",
        "${app}/session.unsubscribe.via.session.state.v4/server"})
    public void shouldUnsubscribeViaSessionState() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/session.will.message.retain/client",
        "${app}/session.will.message.retain/server"})
    public void shouldStoreWillMessageInSessionState() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/session.connect.payload.fragmented/client",
        "${app}/session.will.message.retain/server"})
    public void shouldStoreWillMessageInSessionStatePayloadFragmented() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/session.will.message.normal.disconnect/client",
        "${app}/session.will.message.normal.disconnect/server"})
    public void shouldCloseSessionNormalDisconnect() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/session.will.message.no.ping.within.keep.alive/client",
        "${app}/session.will.message.abort/server"})
    @Configure(name = KEEP_ALIVE_MINIMUM_NAME, value = "1")
    public void shouldCloseSessionWithKeepAliveExpired() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Configure(name = SESSION_LEASE_NAME, value = "PT1S")
    @Configure(name = SESSION_RENEW_NAME, value = "PT0.1S")
    @Specification({
        "${net}/session.exists.clean.start/client",
        "${app}/session.exists.clean.start.v4/server"})
    public void shouldCloseExistingConnectionCleanStart() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.store.takeover.yaml")
    @Configure(name = SESSION_STATE_STORE_ENABLED_NAME, value = "true")
    @Specification({
        "${net}/session.reconnect.non.clean.start.stored/client",
        "${app}/session.reconnect.non.clean.start.stored/server"})
    public void shouldReconnectNonCleanStartStored() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.store.takeover.yaml")
    @Configure(name = SESSION_STATE_STORE_ENABLED_NAME, value = "true")
    @Specification({
        "${net}/session.reconnect.non.clean.start.stored.outbound/client",
        "${app}/session.reconnect.non.clean.start.stored.outbound/server"})
    public void shouldReconnectNonCleanStartStoredOutbound() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.store.takeover.yaml")
    @Configure(name = SESSION_STATE_STORE_ENABLED_NAME, value = "true")
    @Specification({
        "${net}/session.reconnect.non.clean.start.stored.outbound.stale/client",
        "${app}/session.reconnect.non.clean.start.stored.outbound.stale/server"})
    public void shouldReconnectNonCleanStartStoredOutboundStale() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.store.takeover.yaml")
    @Configure(name = SESSION_STATE_STORE_ENABLED_NAME, value = "true")
    @Configure(name = SESSION_LEASE_NAME, value = "PT1S")
    @Configure(name = SESSION_RENEW_NAME, value = "PT0.1S")
    @Specification({
        "${net}/session.reconnect.non.clean.start.stored.outbound.reply.reset/client",
        "${app}/session.reconnect.non.clean.start.stored.outbound.reply.reset/server"})
    public void shouldReconnectNonCleanStartStoredOutboundReplyReset() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/session.connect.non.clean.start/client",
        "${app}/session.connect.non.clean.start/server"})
    public void shouldConnectNonCleanStart() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/session.connect.clean.start/client",
        "${app}/session.connect.clean.start/server"})
    public void shouldConnectCleanStart() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/session.abort.reconnect.non.clean.start/client",
        "${app}/session.abort.reconnect.non.clean.start.v4/server"})
    public void shouldClientAbortAndReconnectWithNonCleanStart() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Configure(name = SESSION_LEASE_NAME, value = "PT1S")
    @Configure(name = SESSION_RENEW_NAME, value = "PT0.1S")
    @Specification({
        "${net}/session.client.takeover/client",
        "${app}/session.client.takeover.v4/server"})
    public void shouldClientTakeOverSession() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.store.takeover.yaml")
    @Configure(name = SESSION_LEASE_NAME, value = "PT60S")
    @Configure(name = SESSION_RENEW_NAME, value = "PT30S")
    @Specification({
        "${net}/session.client.takeover/client",
        "${app}/session.client.takeover.v4/server"})
    public void shouldTakeOverSessionBeforeRenew() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/session.server.sent.reset.before.connack/client",
        "${app}/session.server.sent.reset.before.connack/server"})
    public void shouldRejectConnectWhenServerSentResetBeforeConnack() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/session.reject.non.compacted.sessions.topic/client",
        "${app}/session.reject.non.compacted.sessions.topic/server"})
    public void shouldRejectSessionNonCompactedSessionsTopic() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.route.non.default.yaml")
    @Specification({
        "${net}/session.subscribe.publish.routing/client",
        "${app}/session.subscribe.publish.routing.v4/server"})
    public void shouldSubscribeAndPublishToNonDefaultRoute() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.route.non.default.yaml")
    @Specification({
        "${net}/session.subscribe.unroutable.resume/client",
        "${app}/session.subscribe.unroutable.resume.session.expiry.never/server"})
    public void shouldSessionSubscribeUnroutableResume() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/session.subscribe.non.successful.resume/client",
        "${app}/session.subscribe.non.successful.resume.session.expiry.never/server"})
    public void shouldSessionSubscribeNonSuccessfulResume() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.redirect.yaml")
    @Specification({
        "${net}/session.redirect/client"})
    public void shouldRejectConnectRedirectedWithServerUnavailable() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/session.will.reject.will.qos.exceeds.publish.qos.max/client",
        "${app}/session.will.reject.will.qos.exceeds.publish.qos.max/server"})
    public void shouldRejectWillQosExceedsPublishQosMax() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Configure(name = SESSION_LEASE_NAME, value = "PT1S")
    @Configure(name = SESSION_RENEW_NAME, value = "PT0.1S")
    @Specification({
        "${net}/session.client.takeover.before.connack/client",
        "${app}/session.client.takeover.before.connack/server"})
    public void shouldClientTakeOverBeforeConnack() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.store.takeover.yaml")
    @Configure(name = SESSION_STATE_STORE_ENABLED_NAME, value = "true")
    @Configure(name = SESSION_LEASE_NAME, value = "PT1S")
    @Configure(name = SESSION_RENEW_NAME, value = "PT0.1S")
    @Specification({
        "${net}/session.non.clean.start.inbound.state/client",
        "${app}/session.non.clean.start.inbound.state/server"})
    public void shouldCarryInboundStateAcrossNonCleanStartSessions() throws Exception
    {
        k3po.start();
        k3po.awaitBarrier("ECHOED");
        k3po.notifyBarrier("DISCONNECT_NOW");
        k3po.finish();
    }

    @Test
    @Configuration("server.store.held.inbound.yaml")
    @Configure(name = SESSION_STATE_STORE_ENABLED_NAME, value = "true")
    @Specification({
        "${net}/session.non.clean.start.store.held.inbound.state/client",
        "${app}/session.non.clean.start.store.held.inbound.state/server"})
    public void shouldDiscardInboundStateOfHeldNonCleanStartSession() throws Exception
    {
        k3po.finish();
    }
}
