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
package io.aklivity.zilla.specs.binding.mqtt.streams.network.v5;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.junit.rules.RuleChain.outerRule;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.DisableOnDebug;
import org.junit.rules.TestRule;
import org.junit.rules.Timeout;

import io.aklivity.k3po.runtime.junit.annotation.Specification;
import io.aklivity.k3po.runtime.junit.rules.K3poRule;

public class SessionIT
{
    private final K3poRule k3po = new K3poRule()
        .addScriptRoot("net", "io/aklivity/zilla/specs/binding/mqtt/streams/network/v5");

    private final TestRule timeout = new DisableOnDebug(new Timeout(5, SECONDS));

    @Rule
    public final TestRule chain = outerRule(k3po).around(timeout);


    @Test
    @Specification({
        "${net}/session.connect.with.session.expiry/client",
        "${net}/session.connect.with.session.expiry/server"})
    public void shouldConnectWithSessionExpiry() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/session.connect.with.session.expiry.never/client",
        "${net}/session.connect.with.session.expiry.never/server"})
    public void shouldConnectWithSessionExpiryNever() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/session.connect.override.session.expiry/client",
        "${net}/session.connect.override.session.expiry/server"})
    public void shouldConnectServerOverridesSessionExpiry() throws Exception
    {
        k3po.finish();
    }

    // [MQTT-3.1.2-5], [MQTT-3.1.2-23]
    @Test
    @Specification({
        "${net}/session.abort.reconnect.non.clean.start/client",
        "${net}/session.abort.reconnect.non.clean.start/server"})
    public void shouldReconnectNonCleanStart() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/session.client.takeover/client",
        "${net}/session.client.takeover/server"})
    public void shouldTakeOverSession() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/session.client.takeover.persistent/client",
        "${net}/session.client.takeover.persistent/server"})
    public void shouldTakeOverPersistentSession() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/session.inbound.state/client",
        "${net}/session.inbound.state/server"})
    public void shouldSessionInboundState() throws Exception
    {
        k3po.start();
        k3po.notifyBarrier("DISCONNECT_NOW");
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/session.disconnect.raise.session.expiry.stored/client",
        "${net}/session.disconnect.raise.session.expiry.stored/server"})
    public void shouldSessionDisconnectRaiseSessionExpiryStored() throws Exception
    {
        k3po.start();
        k3po.awaitBarrier("FIRST_CLOSED");
        k3po.notifyBarrier("RECONNECT");
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/session.disconnect.zero.session.expiry/client",
        "${net}/session.disconnect.zero.session.expiry/server"})
    public void shouldSessionDisconnectZeroSessionExpiry() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/session.disconnect.with.error.raise.session.expiry.stored/client",
        "${net}/session.disconnect.with.error.raise.session.expiry.stored/server"})
    public void shouldSessionDisconnectWithErrorRaiseSessionExpiryStored() throws Exception
    {
        k3po.start();
        k3po.awaitBarrier("FIRST_CLOSED");
        k3po.notifyBarrier("RECONNECT");
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/session.client.takeover.persistent.pipelined.subscribe/client",
        "${net}/session.client.takeover.persistent.pipelined.subscribe/server"})
    public void shouldTakeOverPersistentSessionPipelinedSubscribe() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/session.client.takeover.persistent.stored.window.too.small/client",
        "${net}/session.client.takeover.persistent.stored.window.too.small/server"})
    public void shouldTakeOverPersistentSessionStoredWindowTooSmall() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/session.connect.non.clean.start.store.unreadable.state/client",
        "${net}/session.connect.non.clean.start.store.unreadable.state/server"})
    public void shouldConnectNonCleanStartStoreUnreadableState() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/session.client.takeover.after.lease/client",
        "${net}/session.client.takeover.after.lease/server"})
    public void shouldTakeOverSessionAfterLease() throws Exception
    {
        k3po.start();
        k3po.awaitBarrier("FIRST_CONNECTED");
        k3po.notifyBarrier("LEASE_ELAPSED");
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/session.will.message.takeover/client",
        "${net}/session.will.message.takeover/server"})
    public void shouldDeliverWillMessageOnSessionTakeover() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/session.subscribe/client",
        "${net}/session.subscribe/server"})
    public void shouldSubscribeSaveSubscriptionsInSession() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/session.will.message.disconnect.with.will.message/client",
        "${net}/session.will.message.disconnect.with.will.message/server"})
    public void shouldConnectWithWillMessageThenDisconnectWithWillMessage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/session.exists.clean.start/client",
        "${net}/session.exists.clean.start/server"})
    public void shouldRemoveSessionAtCleanStart() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/session.will.message.no.ping.within.keep.alive/client",
        "${net}/session.will.message.no.ping.within.keep.alive/server"})
    public void shouldConnectWithWillMessageThenNoPingWithinKeepAlive() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/session.will.message.normal.disconnect/client",
        "${net}/session.will.message.normal.disconnect/server"})
    public void shouldConnectWithWillMessageThenNormalDisconnect() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/session.will.message.max.delay/client",
        "${net}/session.will.message.max.delay/server"})
    public void shouldConnectWithWillMessageMaximumDelay() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/session.will.message.32k/client",
        "${net}/session.will.message.32k/server"})
    public void shouldSendWillMessage32k() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/session.will.message.end.without.disconnect/client",
        "${net}/session.will.message.end.without.disconnect/server"})
    public void shouldEndWithoutDisconnect() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/session.will.message.abort.while.deferred/client",
        "${net}/session.will.message.abort.while.deferred/server"})
    public void shouldAbortWhileDeferred() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/session.will.message.disconnect.while.deferred/client",
        "${net}/session.will.message.disconnect.while.deferred/server"})
    public void shouldDisconnectWhileDeferred() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/session.will.message.zero.window.on.connect/client",
        "${net}/session.will.message.zero.window.on.connect/server"})
    public void shouldSendWillMessageWhenSessionWindowStartsAtZero() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/session.will.message.with.user.properties/client",
        "${net}/session.will.message.with.user.properties/server"})
    public void shouldSendWillMessageWithUserProperties() throws Exception
    {
        k3po.finish();
    }

    // [MQTT-3.1.2-15]
    @Test
    @Specification({
        "${net}/session.will.message.retain/client",
        "${net}/session.will.message.retain/server"})
    public void shouldConnectWithWillMessageWithRetain() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/session.unsubscribe.after.subscribe/client",
        "${net}/session.unsubscribe.after.subscribe/server"})
    public void shouldUnsubscribeAndUpdateSessionState() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/session.subscribe.via.session.state/client",
        "${net}/session.subscribe.via.session.state/server"})
    public void shouldReceiveMessageSubscribedViaSessionState() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/session.unsubscribe.after.subscribe.deferred/client",
        "${net}/session.unsubscribe.after.subscribe.deferred/server"})
    public void shouldUnsubscribeAfterSubscribeDeferred() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/session.server.redirect.before.connack/client",
        "${net}/session.server.redirect.before.connack/server"})
    public void shouldRedirectBeforeConnack() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/session.server.sent.reset.before.connack/client",
        "${net}/session.server.sent.reset.before.connack/server"})
    public void shouldRejectConnectWhenServerSentResetBeforeConnack() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/session.server.sent.reset.buffered.disconnect/client",
        "${net}/session.server.sent.reset.buffered.disconnect/server"})
    public void shouldDisconnectWhenServerSentResetWithBufferedDisconnect() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/session.server.sent.reset.after.connack/client",
        "${net}/session.server.sent.reset.after.connack/server"})
    public void shouldDisconnectWhenServerSentResetAfterConnack() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/session.server.redirect.after.connack.with.reason.and.user.property/client",
        "${net}/session.server.redirect.after.connack.with.reason.and.user.property/server"})
    public void shouldRedirectAfterConnackWithReasonAndUserProperty() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/session.server.redirect.after.connack/client",
        "${net}/session.server.redirect.after.connack/server"})
    public void shouldRedirectAfterConnack() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/session.redirect/client",
        "${net}/session.redirect/server"})
    public void shouldRedirect() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/session.subscribe.multiple.isolated/client",
        "${net}/session.subscribe.multiple.isolated/server"})
    public void shouldSubscribeMultipleSaveSubscriptionsInSession() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/session.subscribe.publish.routing/client",
        "${net}/session.subscribe.publish.routing/server"})
    public void shouldSubscribeAndPublishToNonDefaultRoute() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/session.reject.non.compacted.sessions.topic/client",
        "${net}/session.reject.non.compacted.sessions.topic/server"})
    public void shouldRejectSessionNonCompactedSessionsTopic() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/session.invalid.session.timeout.after.connack/client",
        "${net}/session.invalid.session.timeout.after.connack/server"})
    public void shouldPropagateMqttReasonCodeAndStringAfterConnack() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/session.invalid.session.timeout.before.connack/client",
        "${net}/session.invalid.session.timeout.before.connack/server"})
    public void shouldPropagateMqttReasonCodeAndStringBeforeConnack() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/session.publish.qos.max.per.connection/client",
        "${net}/session.publish.qos.max.per.connection/server"})
    public void shouldRejectPublishQosAboveSessionMaximumPerConnection() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/session.subscribe.unroutable.resume/client",
        "${net}/session.subscribe.unroutable.resume/server"})
    public void shouldSessionSubscribeUnroutableResume() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/session.subscribe.non.successful.resume/client",
        "${net}/session.subscribe.non.successful.resume/server"})
    public void shouldSessionSubscribeNonSuccessfulResume() throws Exception
    {
        k3po.finish();
    }
    @Test
    @Specification({
        "${net}/session.resume.subscription.id.127/client",
        "${net}/session.resume.subscription.id.127/server"})
    public void shouldSessionResumeSubscriptionId127() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/session.resume.session.state.version.1.generated.subscription.id/client",
        "${net}/session.resume.session.state.version.1.generated.subscription.id/server"})
    public void shouldSessionResumeSessionStateVersion1GeneratedSubscriptionId() throws Exception
    {
        k3po.finish();
    }

    // [MQTT-3.2.0-1]
    @Test
    @Specification({
        "${net}/session.client.takeover.before.connack/client",
        "${net}/session.client.takeover.before.connack/server"})
    public void shouldClientTakeOverBeforeConnack() throws Exception
    {
        k3po.finish();
    }

    // [MQTT-3.1.2-8]
    @Test
    @Specification({
        "${net}/session.will.message.disconnect.with.error/client",
        "${net}/session.will.message.disconnect.with.error/server"})
    public void shouldDisconnectWithErrorPublishWill() throws Exception
    {
        k3po.finish();
    }

    // [MQTT-3.14.2-1]
    @Test
    @Specification({
        "${net}/session.will.message.disconnect.invalid.reason.code/client",
        "${net}/session.will.message.disconnect.invalid.reason.code/server"})
    public void shouldRejectDisconnectInvalidReasonCode() throws Exception
    {
        k3po.finish();
    }

    // [MQTT-3.14.2.1]
    @Test
    @Specification({
        "${net}/session.will.message.disconnect.reason.code.only/client",
        "${net}/session.will.message.disconnect.reason.code.only/server"})
    public void shouldDisconnectWithReasonCodeOnlyWillMessage() throws Exception
    {
        k3po.finish();
    }

    // [MQTT-3.14.2.1]
    @Test
    @Specification({
        "${net}/session.will.message.disconnect.reason.code.only.error/client",
        "${net}/session.will.message.disconnect.reason.code.only.error/server"})
    public void shouldDisconnectWithReasonCodeOnlyError() throws Exception
    {
        k3po.finish();
    }

    // [MQTT-3.14.2.2]
    @Test
    @Specification({
        "${net}/session.server.redirect.with.reason.after.connack/client",
        "${net}/session.server.redirect.with.reason.after.connack/server"})
    public void shouldRedirectWithReasonAfterConnack() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/session.connect.non.clean.start.store.empty.state/client",
        "${net}/session.connect.non.clean.start.store.empty.state/server"})
    public void shouldConnectNonCleanStartStoreEmptyState() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/session.inbound.state.oversize/client",
        "${net}/session.inbound.state.oversize/server"})
    public void shouldSessionInboundStateOversize() throws Exception
    {
        k3po.start();
        k3po.notifyBarrier("DISCONNECT_NOW");
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/session.inbound.state.abort/client",
        "${net}/session.inbound.state.abort/server"})
    public void shouldSessionInboundStateAbort() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/session.will.message.limit.charged/client",
        "${net}/session.will.message.limit.charged/server" })
    public void shouldChargeWillMessageAtConnect() throws Exception
    {
        k3po.finish();
    }
}
