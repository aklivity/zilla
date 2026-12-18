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

import static io.aklivity.zilla.runtime.binding.mqtt.internal.MqttConfiguration.KEEP_ALIVE_MINIMUM;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.MqttConfiguration.PUBLISH_TIMEOUT;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.MqttConfigurationTest.KEEP_ALIVE_MINIMUM_NAME;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.MqttConfigurationTest.SESSION_LEASE_NAME;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.MqttConfigurationTest.SESSION_RENEW_NAME;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.MqttConfigurationTest.SESSION_STATE_STORE_ENABLED_NAME;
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
import io.aklivity.zilla.runtime.engine.test.annotation.Configuration;
import io.aklivity.zilla.runtime.engine.test.annotation.Configure;

public class SessionIT
{
    private final K3poRule k3po = new K3poRule()
        .addScriptRoot("net", "io/aklivity/zilla/specs/binding/mqtt/streams/network/v5")
        .addScriptRoot("app", "io/aklivity/zilla/specs/binding/mqtt/streams/application");

    private final TestRule timeout = new DisableOnDebug(new Timeout(10, SECONDS));

    private final EngineRule engine = new EngineRule()
        .directory("target/zilla-itests")
        .countersBufferCapacity(8192)
        .configure(PUBLISH_TIMEOUT, 1L)
        .configure(KEEP_ALIVE_MINIMUM, (short) 10)
        .configure(ENGINE_DRAIN_ON_CLOSE, false)
        .configurationRoot("io/aklivity/zilla/specs/binding/mqtt/config")
        .external("app0")
        .clean();

    @Rule
    public final TestRule chain = outerRule(engine).around(k3po).around(timeout);

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/session.connect.with.session.expiry/client",
        "${app}/session.connect.with.session.expiry/server"})
    public void shouldConnectWithSessionExpiry() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/session.connect.with.session.expiry.never/client",
        "${app}/session.connect.with.session.expiry.never/server"})
    public void shouldConnectWithSessionExpiryNever() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/session.connect.override.session.expiry/client",
        "${app}/session.connect.override.session.expiry/server"})
    public void shouldConnectServerOverridesSessionExpiry() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/session.subscribe/client",
        "${app}/session.subscribe/server"})
    public void shouldSubscribeSaveSubscriptionsInSession() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/session.subscribe/client",
        "${app}/session.subscribe.invalid.state/server"})
    public void shouldSubscribeInvalidSessionState() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/session.subscribe.multiple.isolated/client",
        "${app}/session.subscribe.multiple.isolated/server"})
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
        "${app}/session.unsubscribe.after.subscribe/server"})
    public void shouldUnsubscribeSaveNewSessionState() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/session.unsubscribe.after.subscribe.deferred/client",
        "${app}/session.unsubscribe.after.subscribe.deferred/server"})
    public void shouldUnsubscribeAfterSubscribeDeferred() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/session.subscribe/client",
        "${app}/session.unsubscribe.via.session.state/server"})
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
        "${net}/session.will.message.max.delay/client",
        "${app}/session.will.message.max.delay/server"})
    public void shouldConnectWithWillMessageMaximumDelay() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/session.will.message.10k/client",
        "${app}/session.will.message.10k/server"})
    @Configure(name = ENGINE_BUFFER_SLOT_CAPACITY_NAME, value = "8192")
    public void shouldSendWillMessage10k() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/session.will.message.32k/client",
        "${app}/session.will.message.32k/server"})
    @Configure(name = ENGINE_BUFFER_SLOT_CAPACITY_NAME, value = "8192")
    public void shouldSendWillMessage32k() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/session.will.message.zero.window.on.connect/client",
        "${app}/session.will.message.zero.window.on.connect/server"})
    public void shouldSendWillMessageWhenSessionWindowStartsAtZero() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/session.will.message.with.user.properties/client",
        "${app}/session.will.message.with.user.properties/server"})
    public void shouldSendWillMessageWithUserProperties() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/session.will.message.end.without.disconnect/client",
        "${app}/session.will.message.end.without.disconnect/server"})
    @Configure(name = ENGINE_BUFFER_SLOT_CAPACITY_NAME, value = "8192")
    public void shouldAbortSessionOnEndWithoutDisconnect() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/session.will.message.abort.while.deferred/client",
        "${app}/session.will.message.abort.while.deferred/server"})
    @Configure(name = ENGINE_BUFFER_SLOT_CAPACITY_NAME, value = "16384")
    public void shouldAbortSessionOnNetworkAbortWhileDeferred() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/session.will.message.disconnect.while.deferred/client",
        "${app}/session.will.message.disconnect.while.deferred/server"})
    @Configure(name = ENGINE_BUFFER_SLOT_CAPACITY_NAME, value = "16384")
    public void shouldDisconnectWhileDeferred() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/session.will.message.disconnect.with.will.message/client",
        "${app}/session.will.message.abort/server"})
    public void shouldCloseSessionDisconnectWithWill() throws Exception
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
        "${app}/session.exists.clean.start/server"})
    public void shouldCloseExistingConnectionCleanStart() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/session.abort.reconnect.non.clean.start/client",
        "${app}/session.abort.reconnect.non.clean.start/server"})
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
        "${app}/session.client.takeover/server"})
    public void shouldClientTakeOverSession() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.store.takeover.yaml")
    @Configure(name = SESSION_LEASE_NAME, value = "PT1S")
    @Configure(name = SESSION_RENEW_NAME, value = "PT0.1S")
    @Specification({
        "${net}/session.client.takeover/client",
        "${app}/session.client.takeover/server"})
    public void shouldTakeOverSession() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.store.takeover.yaml")
    @Configure(name = SESSION_LEASE_NAME, value = "PT60S")
    @Configure(name = SESSION_RENEW_NAME, value = "PT30S")
    @Specification({
        "${net}/session.client.takeover/client",
        "${app}/session.client.takeover/server"})
    public void shouldTakeOverSessionBeforeRenew() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.store.takeover.yaml")
    @Configure(name = SESSION_LEASE_NAME, value = "PT1S")
    @Configure(name = SESSION_RENEW_NAME, value = "PT0.1S")
    @Specification({
        "${net}/session.client.takeover.persistent/client",
        "${app}/session.client.takeover.persistent/server"})
    public void shouldTakeOverPersistentSession() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.store.takeover.yaml")
    @Configure(name = SESSION_STATE_STORE_ENABLED_NAME, value = "true")
    @Configure(name = SESSION_LEASE_NAME, value = "PT1S")
    @Configure(name = SESSION_RENEW_NAME, value = "PT0.1S")
    @Specification({
        "${net}/session.inbound.state/client",
        "${app}/session.inbound.state/server"})
    public void shouldCarryInboundStateAcrossSessions() throws Exception
    {
        k3po.start();
        k3po.awaitBarrier("ECHOED");
        k3po.notifyBarrier("DISCONNECT_NOW");
        k3po.finish();
    }

    @Test
    @Configuration("server.store.takeover.yaml")
    @Configure(name = SESSION_STATE_STORE_ENABLED_NAME, value = "true")
    @Configure(name = SESSION_LEASE_NAME, value = "PT1S")
    @Configure(name = SESSION_RENEW_NAME, value = "PT0.1S")
    @Specification({
        "${net}/session.disconnect.raise.session.expiry.stored/client",
        "${app}/session.disconnect.raise.session.expiry.stored/server"})
    public void shouldKeepStoredSessionWhenDisconnectRaisesSessionExpiry() throws Exception
    {
        k3po.start();
        k3po.awaitBarrier("FIRST_CLOSED");
        Thread.sleep(2000L);
        k3po.notifyBarrier("RECONNECT");
        k3po.finish();
    }

    @Test
    @Configuration("server.store.takeover.yaml")
    @Configure(name = SESSION_STATE_STORE_ENABLED_NAME, value = "true")
    @Configure(name = SESSION_LEASE_NAME, value = "PT1S")
    @Configure(name = SESSION_RENEW_NAME, value = "PT0.1S")
    @Specification({
        "${net}/session.disconnect.zero.session.expiry/client",
        "${app}/session.disconnect.zero.session.expiry/server"})
    public void shouldDiscardStoredSessionWhenDisconnectSetsSessionExpiryToZero() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.store.takeover.yaml")
    @Configure(name = SESSION_STATE_STORE_ENABLED_NAME, value = "true")
    @Configure(name = SESSION_LEASE_NAME, value = "PT1S")
    @Configure(name = SESSION_RENEW_NAME, value = "PT0.1S")
    @Specification({
        "${net}/session.disconnect.with.error.raise.session.expiry.stored/client",
        "${app}/session.disconnect.with.error.raise.session.expiry.stored/server"})
    public void shouldKeepStoredSessionWhenDisconnectWithErrorRaisesSessionExpiry() throws Exception
    {
        k3po.start();
        k3po.awaitBarrier("FIRST_CLOSED");
        Thread.sleep(2000L);
        k3po.notifyBarrier("RECONNECT");
        k3po.finish();
    }

    @Test
    @Configuration("server.store.takeover.yaml")
    @Configure(name = SESSION_LEASE_NAME, value = "PT1S")
    @Configure(name = SESSION_RENEW_NAME, value = "PT0.1S")
    @Configure(name = SESSION_STATE_STORE_ENABLED_NAME, value = "true")
    @Specification({
        "${net}/session.client.takeover.persistent/client",
        "${app}/session.client.takeover.persistent.stored/server"})
    public void shouldRestoreSubscriptionsFromStoreOnPersistentTakeOver() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.store.takeover.yaml")
    @Configure(name = SESSION_LEASE_NAME, value = "PT1S")
    @Configure(name = SESSION_RENEW_NAME, value = "PT0.1S")
    @Configure(name = SESSION_STATE_STORE_ENABLED_NAME, value = "true")
    @Specification({
        "${net}/session.client.takeover.persistent.pipelined.subscribe/client",
        "${app}/session.client.takeover.persistent.pipelined.subscribe/server"})
    public void shouldHoldPipelinedSubscribeUntilStoredSubscriptionsAreRestored() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.store.unreadable.yaml")
    @Configure(name = SESSION_STATE_STORE_ENABLED_NAME, value = "true")
    @Specification({
        "${net}/session.connect.non.clean.start.store.unreadable.state/client",
        "${app}/session.connect.non.clean.start.store.unreadable.state/server"})
    public void shouldConnectAsNewSessionWhenStoredStateIsUnreadable() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.store.takeover.yaml")
    @Configure(name = SESSION_LEASE_NAME, value = "PT1S")
    @Configure(name = SESSION_RENEW_NAME, value = "PT0.1S")
    @Configure(name = SESSION_STATE_STORE_ENABLED_NAME, value = "true")
    @Specification({
        "${net}/session.client.takeover.persistent/client",
        "${app}/session.client.takeover.persistent.stored.window.after.ready/server"})
    public void shouldWaitForSessionWindowBeforeRestoringStoredSubscriptions() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.store.takeover.yaml")
    @Configure(name = SESSION_LEASE_NAME, value = "PT1S")
    @Configure(name = SESSION_RENEW_NAME, value = "PT0.1S")
    @Configure(name = SESSION_STATE_STORE_ENABLED_NAME, value = "true")
    @Specification({
        "${net}/session.client.takeover.persistent.stored.window.too.small/client",
        "${app}/session.client.takeover.persistent.stored.window.too.small/server"})
    public void shouldStartNewSessionWhenStoredSubscriptionsExceedSessionWindow() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.store.takeover.yaml")
    @Configure(name = SESSION_STATE_STORE_ENABLED_NAME, value = "true")
    @Configure(name = SESSION_LEASE_NAME, value = "PT1S")
    @Configure(name = SESSION_RENEW_NAME, value = "PT0.1S")
    @Specification({
        "${net}/session.client.takeover.after.lease/client",
        "${app}/session.client.takeover/server"})
    public void shouldTakeOverSessionAfterLease() throws Exception
    {
        k3po.start();
        k3po.awaitBarrier("FIRST_CONNECTED");
        Thread.sleep(1500L);
        k3po.notifyBarrier("LEASE_ELAPSED");
        k3po.finish();
    }

    @Test
    @Configuration("server.store.takeover.yaml")
    @Configure(name = SESSION_LEASE_NAME, value = "PT1S")
    @Configure(name = SESSION_RENEW_NAME, value = "PT0.1S")
    @Specification({
        "${net}/session.exists.clean.start/client",
        "${app}/session.exists.clean.start/server"})
    public void shouldRemoveSessionAtCleanStart() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.store.takeover.yaml")
    @Configure(name = SESSION_LEASE_NAME, value = "PT1S")
    @Configure(name = SESSION_RENEW_NAME, value = "PT0.1S")
    @Specification({
        "${net}/session.will.message.takeover/client",
        "${app}/session.will.message.takeover/server"})
    public void shouldDeliverWillMessageOnSessionTakeover() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/session.server.redirect.after.connack.with.reason.and.user.property/client",
        "${app}/session.server.redirect.after.connack.with.reason.and.user.property/server"})
    public void shouldRedirectAfterConnackWithReasonAndUserProperty() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/session.server.redirect.after.connack/client",
        "${app}/session.server.redirect.after.connack/server"})
    public void shouldRedirectAfterConnack() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/session.server.redirect.before.connack/client",
        "${app}/session.server.redirect.before.connack/server"})
    public void shouldRedirectBeforeConnack() throws Exception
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
        "${net}/session.server.sent.reset.buffered.disconnect/client",
        "${app}/session.server.sent.reset.buffered.disconnect/server"})
    public void shouldDisconnectWhenServerSentResetWithBufferedDisconnect() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/session.server.sent.reset.after.connack/client",
        "${app}/session.server.sent.reset.after.connack/server"})
    public void shouldDisconnectWhenServerSentResetAfterConnack() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.redirect.yaml")
    @Specification({
        "${net}/session.redirect/client"})
    public void shouldRedirect() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.protocol.version.yaml")
    @Specification({
        "${net}/connect.successful/client",
        "${app}/session.connect.redirect.support/server"})
    public void shouldConnectSupportSharding() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.route.non.default.yaml")
    @Specification({
        "${net}/session.subscribe.publish.routing/client",
        "${app}/session.subscribe.publish.routing/server"})
    public void shouldSubscribeAndPublishToNonDefaultRoute() throws Exception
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
    @Configuration("server.yaml")
    @Specification({
        "${net}/session.invalid.session.timeout.after.connack/client",
        "${app}/session.invalid.session.timeout.after.connack/server"})
    public void shouldPropagateMqttReasonCodeAndStringAfterConnack() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/session.invalid.session.timeout.before.connack/client",
        "${app}/session.invalid.session.timeout.before.connack/server"})
    public void shouldPropagateMqttReasonCodeAndStringBeforeConnack() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/session.publish.qos.max.per.connection/client",
        "${app}/session.publish.qos.max.per.connection/server"})
    public void shouldRejectPublishQosAboveSessionMaximumPerConnection() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.route.non.default.yaml")
    @Specification({
        "${net}/session.subscribe.unroutable.resume/client",
        "${app}/session.subscribe.unroutable.resume/server"})
    public void shouldSessionSubscribeUnroutableResume() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/session.subscribe.non.successful.resume/client",
        "${app}/session.subscribe.non.successful.resume/server"})
    public void shouldSessionSubscribeNonSuccessfulResume() throws Exception
    {
        k3po.finish();
    }
    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/session.resume.subscription.id.127/client",
        "${app}/session.resume.subscription.id.127/server"})
    public void shouldSessionResumeSubscriptionId127() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/session.resume.session.state.version.1.generated.subscription.id/client",
        "${app}/session.resume.session.state.version.1.generated.subscription.id/server"})
    public void shouldSessionResumeSessionStateVersion1GeneratedSubscriptionId() throws Exception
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
    @Configuration("server.yaml")
    @Specification({
        "${net}/session.will.message.disconnect.with.error/client",
        "${app}/session.will.message.abort/server"})
    public void shouldDisconnectWithErrorPublishWill() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/session.will.message.disconnect.invalid.reason.code/client",
        "${app}/session.will.message.abort/server"})
    public void shouldRejectDisconnectInvalidReasonCode() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/session.will.message.disconnect.reason.code.only/client",
        "${app}/session.will.message.abort/server"})
    public void shouldDisconnectWithReasonCodeOnlyWillMessage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/session.will.message.disconnect.reason.code.only.error/client",
        "${app}/session.will.message.abort/server"})
    public void shouldDisconnectWithReasonCodeOnlyError() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/session.server.redirect.with.reason.after.connack/client",
        "${app}/session.server.redirect.with.reason.after.connack/server"})
    public void shouldRedirectWithReasonAfterConnack() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/session.connect.non.clean.start.store.empty.state/client",
        "${app}/session.connect.non.clean.start.store.empty.state/server"})
    public void shouldConnectNonCleanStartStoreEmptyState() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.store.held.yaml")
    @Specification({
        "${net}/session.connect.non.clean.start.store.empty.state/client",
        "${app}/session.connect.non.clean.start.store.held.state/server"})
    public void shouldConnectNonCleanStartStoreHeldState() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.store.oversize.yaml")
    @Configure(name = SESSION_STATE_STORE_ENABLED_NAME, value = "true")
    @Configure(name = SESSION_LEASE_NAME, value = "PT1S")
    @Configure(name = SESSION_RENEW_NAME, value = "PT0.1S")
    @Specification({
        "${net}/session.inbound.state.oversize/client",
        "${app}/session.inbound.state.oversize/server"})
    public void shouldDropStoredInboundStateThatExceedsSessionBegin() throws Exception
    {
        k3po.start();
        k3po.awaitBarrier("ECHOED");
        k3po.notifyBarrier("DISCONNECT_NOW");
        k3po.finish();
    }

    @Test
    @Configuration("server.store.takeover.yaml")
    @Configure(name = SESSION_STATE_STORE_ENABLED_NAME, value = "true")
    @Configure(name = SESSION_LEASE_NAME, value = "PT1S")
    @Configure(name = SESSION_RENEW_NAME, value = "PT0.1S")
    @Specification({
        "${net}/session.inbound.state.abort/client",
        "${app}/session.inbound.state.abort/server"})
    public void shouldStoreInboundStateSentAfterNetworkAbort() throws Exception
    {
        k3po.finish();
    }
}
