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
package io.aklivity.zilla.runtime.engine.internal;

import static io.aklivity.zilla.runtime.engine.test.EngineRule.ENGINE_LOCAL_CONFIG_URI_NAME;
import static io.aklivity.zilla.runtime.engine.test.EngineRule.ENGINE_ROUTER_NAME;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.junit.rules.RuleChain.outerRule;

import java.util.function.IntSupplier;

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

public class EngineIT
{
    private final K3poRule k3po = new K3poRule()
        .addScriptRoot("net", "io/aklivity/zilla/specs/engine/streams/network")
        .addScriptRoot("app", "io/aklivity/zilla/specs/engine/streams/application");

    private final TestRule timeout = new DisableOnDebug(new Timeout(10, SECONDS));

    private final EngineRule engine = new EngineRule()
        .directory("target/zilla-itests")
        .countersBufferCapacity(4096)
        .configurationRoot("io/aklivity/zilla/specs/engine/config")
        .external("app0")
        .external("app1")
        .clean();

    @Rule
    public final TestRule chain = outerRule(engine).around(k3po).around(timeout);

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/handshake/client",
        "${app}/handshake.authorized/server"})
    public void shouldHandshake() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Configure(name = "zilla.engine.workers", value = "2")
    @Configure(name = "zilla.engine.worker.wakeup", value = "true")
    @Specification({
        "${net}/handshake/client",
        "${app}/handshake.authorized/server"})
    public void shouldHandshakeWithWorkerWakeup() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configure(name = ENGINE_LOCAL_CONFIG_URI_NAME, value = "src/main/resources/config/local.server.yaml")
    @Specification({
        "${net}/handshake/client",
        "${app}/handshake.authorized/server"})
    public void shouldHandshakeWithEngineLocalConfig() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Configure(name = ENGINE_ROUTER_NAME, value = "test")
    @Specification({
        "${net}/handshake/client",
        "${app}/handshake.authorized/server"})
    public void shouldHandshakeWithRouter() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/client.sent.data/client",
        "${app}/client.sent.data.authorized/server"})
    public void shouldReceiveClientSentData() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/handshake/client",
        "${app}/handshake.authorized/server"})
    public void shouldSupplyEmbedding() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/handshake/client",
        "${app}/handshake.authorized/server"})
    public void shouldSupplyClassifier() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.metrics.yaml")
    @Specification({
        "${net}/handshake/client",
        "${app}/handshake/server"})
    public void shouldExportMetrics() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.value.envelope.yaml")
    @Specification({
        "${net}/value.envelope/client",
        "${app}/value.envelope/server"})
    public void shouldExchangeValueEnvelope() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.value.envelope.bootstrap.yaml")
    @Specification({
        "${net}/value.envelope.bootstrap/client",
        "${app}/value.envelope.bootstrap/server"})
    public void shouldExchangeValueEnvelopeBootstrap() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/client.sent.read.advise.challenge/client",
        "${app}/client.sent.read.advise.challenge.authorized/server"})
    public void shouldReceiveClientSentReadAdviseChallenge() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/client.sent.write.advise.flush/client",
        "${app}/client.sent.write.advise.flush.authorized/server"})
    public void shouldReceiveClientSentWriteAdviseFlush() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/client.sent.read.abort/client",
        "${app}/client.sent.read.abort.authorized/server"})
    public void shouldReceiveClientSentReadAbort() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/client.sent.write.abort/client",
        "${app}/client.sent.write.abort.authorized/server"})
    public void shouldReceiveClientSentWriteAbort() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/client.write.close/client",
        "${app}/client.write.close.authorized/server"})
    public void shouldReceiveClientSentWriteClose() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/server.sent.data/client",
        "${app}/server.sent.data.authorized/server"})
    public void shouldReceiveServerSentData() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/server.sent.read.advise.challenge/client",
        "${app}/server.sent.read.advise.challenge.authorized/server"})
    public void shouldReceiveServerSentReadAdviseChallenge() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/server.sent.write.advise.flush/client",
        "${app}/server.sent.write.advise.flush.authorized/server"})
    public void shouldReceiveServerSentWriteAdviseFlush() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/server.sent.read.abort/client",
        "${app}/server.sent.read.abort.authorized/server"})
    public void shouldReceiveServerSentReadAbort() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/server.sent.write.abort/client",
        "${app}/server.sent.write.abort.authorized/server"})
    public void shouldReceiveServerSentWriteAbort() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/server.write.close/client",
        "${app}/server.write.close.authorized/server"})
    public void shouldReceiveServerSentWriteClose() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.release.on.end.yaml")
    @Specification({
        "${net}/client.write.close/client",
        "${app}/client.write.close.authorized/server"})
    public void shouldReleaseGuardSessionOnClientSentWriteClose() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.vault.options.delegate.yaml")
    @Specification({
        "${net}/vault.options.delegate/client",
        "${app}/vault.options.delegate/server"})
    public void shouldResolveVaultReferencedByAnotherVaultsOptions() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.guard.options.vault.yaml")
    @Specification({
        "${net}/vault.options.delegate/client",
        "${app}/vault.options.delegate/server"})
    public void shouldResolveVaultReferencedByGuardOptions() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.value.pipeline.identity.identity.yaml")
    @Specification({
        "${net}/exchange.value.pipeline.identity.identity/client",
        "${app}/exchange.value.pipeline.identity.identity/server" })
    public void shouldExchangeValuePipelineIdentityIdentity() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.value.pipeline.transform.identity.yaml")
    @Specification({
        "${net}/exchange.value.pipeline.transform.identity/client",
        "${app}/exchange.value.pipeline.transform.identity/server" })
    public void shouldExchangeValuePipelineTransformIdentity() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.value.pipeline.identity.transform.yaml")
    @Specification({
        "${net}/exchange.value.pipeline.identity.transform/client",
        "${app}/exchange.value.pipeline.identity.transform/server" })
    public void shouldExchangeValuePipelineIdentityTransform() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.value.pipeline.transform.transform.yaml")
    @Specification({
        "${net}/exchange.value.pipeline.transform.transform/client",
        "${app}/exchange.value.pipeline.transform.transform/server" })
    public void shouldExchangeValuePipelineTransformTransform() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.value.pipeline.transform.transform.shrink.grow.yaml")
    @Specification({
        "${net}/exchange.value.pipeline.transform.transform.shrink.grow/client",
        "${app}/exchange.value.pipeline.transform.transform.shrink.grow/server" })
    public void shouldExchangeValuePipelineTransformTransformShrinkGrow() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.value.pipeline.fragmented.identity.yaml")
    @Specification({
        "${net}/exchange.value.pipeline.fragmented.identity/client",
        "${app}/exchange.value.pipeline.fragmented.identity/server" })
    public void shouldExchangeValuePipelineFragmentedIdentity() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.value.pipeline.fragmented.transform.identity.yaml")
    @Specification({
        "${net}/exchange.value.pipeline.fragmented.transform.identity/client",
        "${app}/exchange.value.pipeline.fragmented.transform.identity/server" })
    public void shouldExchangeValuePipelineFragmentedTransformIdentity() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.value.pipeline.fragmented.identity.transform.yaml")
    @Specification({
        "${net}/exchange.value.pipeline.fragmented.identity.transform/client",
        "${app}/exchange.value.pipeline.fragmented.identity.transform/server" })
    public void shouldExchangeValuePipelineFragmentedIdentityTransform() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.value.pipeline.fragmented.reject.yaml")
    @Specification({
        "${net}/exchange.value.pipeline.fragmented.reject/client",
        "${app}/exchange.value.pipeline.fragmented.reject/server" })
    public void shouldExchangeValuePipelineFragmentedReject() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.value.pipeline.overflow.identity.yaml")
    @Specification({
        "${net}/exchange.value.pipeline.overflow.identity/client",
        "${app}/exchange.value.pipeline.overflow.identity/server" })
    public void shouldExchangeValuePipelineOverflowIdentity() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.value.pipeline.overflow.transform.yaml")
    @Configure(name = "zilla.engine.buffer.slot.capacity", value = "1024")
    @Specification({
        "${net}/exchange.value.pipeline.overflow.transform/client",
        "${app}/exchange.value.pipeline.overflow.transform/server" })
    public void shouldExchangeValuePipelineOverflowTransform() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.value.pipeline.suspend.second.yaml")
    @Specification({
        "${net}/exchange.value.pipeline.suspend.second/client",
        "${app}/exchange.value.pipeline.suspend.second/server" })
    public void shouldExchangeValuePipelineSuspendSecond() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.value.pipeline.suspend.first.yaml")
    @Specification({
        "${net}/exchange.value.pipeline.suspend.first/client",
        "${app}/exchange.value.pipeline.suspend.first/server" })
    public void shouldExchangeValuePipelineSuspendFirst() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.value.pipeline.nondeterministic.yaml")
    @Specification({
        "${net}/exchange.value.pipeline.nondeterministic/client",
        "${app}/exchange.value.pipeline.nondeterministic/server" })
    public void shouldExchangeValuePipelineNondeterministic() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.value.pipeline.identity.run.yaml")
    @Specification({
        "${net}/exchange.value.pipeline.identity.run/client",
        "${app}/exchange.value.pipeline.identity.run/server" })
    public void shouldExchangeValuePipelineIdentityRun() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.value.pipeline.identity.run.permuted.yaml")
    @Specification({
        "${net}/exchange.value.pipeline.identity.run/client",
        "${app}/exchange.value.pipeline.identity.run/server" })
    public void shouldExchangeValuePipelineIdentityRunPermuted() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.value.pipeline.reject.first.yaml")
    @Specification({
        "${net}/reject.value.pipeline.first/client",
        "${app}/reject.value.pipeline.first/server" })
    public void shouldRejectValuePipelineFirst() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.value.pipeline.reject.second.yaml")
    @Specification({
        "${net}/reject.value.pipeline.second/client",
        "${app}/reject.value.pipeline.second/server" })
    public void shouldRejectValuePipelineSecond() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.value.pipeline.assertion.identity.yaml")
    @Specification({
        "${net}/reject.value.pipeline.assertion/client",
        "${app}/reject.value.pipeline.assertion/server" })
    public void shouldRejectValuePipelineAssertionIdentity() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.value.pipeline.assertion.deterministic.yaml")
    @Specification({
        "${net}/reject.value.pipeline.assertion/client",
        "${app}/reject.value.pipeline.assertion/server" })
    public void shouldRejectValuePipelineAssertionDeterministic() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/server.sent.write.abort.before.begin/client",
        "${app}/server.sent.write.abort.before.begin.authorized/server"})
    public void shouldReceiveServerSentWriteAbortBeforeBegin() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/exchange.closed/client",
        "${app}/exchange.closed.authorized/server"})
    public void shouldReleaseStreamIdWhenStreamEnds() throws Exception
    {
        k3po.finish();

        assertThat(awaitEmpty(engine::streamSetSize), equalTo(0));
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/client.sent.write.abort/client",
        "${app}/client.sent.write.abort.authorized/server"})
    public void shouldReleaseStreamIdWhenStreamAborts() throws Exception
    {
        k3po.finish();

        assertThat(awaitEmpty(engine::streamSetSize), equalTo(0));
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/exchange.rejected/client",
        "${app}/exchange.rejected.authorized/server"})
    public void shouldReleaseStreamsWhenRejected() throws Exception
    {
        k3po.finish();

        assertThat(awaitEmpty(engine::streamSetSize), equalTo(0));
        assertThat(awaitEmpty(engine::streamSize), equalTo(0));
        assertThat(awaitEmpty(engine::throttleSize), equalTo(0));
        assertThat(awaitEmpty(engine::correlationSize), equalTo(0));
    }

    @Test
    @Configuration("server.exit.unattached.yaml")
    @Specification({
        "${net}/exchange.rejected/client"})
    public void shouldResetStreamWhenExitUnattached() throws Exception
    {
        k3po.finish();

        assertThat(awaitEmpty(engine::streamSetSize), equalTo(0));
        assertThat(awaitEmpty(engine::streamSize), equalTo(0));
        assertThat(awaitEmpty(engine::throttleSize), equalTo(0));
        assertThat(awaitEmpty(engine::correlationSize), equalTo(0));
    }

    @Test
    @Configuration("server.exit.unattached.begin.end.yaml")
    @Specification({
        "${net}/exchange.rejected/client"})
    public void shouldResetEndedStreamWhenExitUnattached() throws Exception
    {
        k3po.finish();

        assertThat(awaitEmpty(engine::streamSetSize), equalTo(0));
        assertThat(awaitEmpty(engine::streamSize), equalTo(0));
        assertThat(awaitEmpty(engine::throttleSize), equalTo(0));
        assertThat(awaitEmpty(engine::correlationSize), equalTo(0));
    }

    private int awaitEmpty(
        IntSupplier size) throws InterruptedException
    {
        final long deadline = System.nanoTime() + SECONDS.toNanos(5);

        int current = size.getAsInt();
        while (current != 0 && System.nanoTime() < deadline)
        {
            Thread.sleep(10);
            current = size.getAsInt();
        }

        return current;
    }

    @Test
    @Configuration("server.store.increment.yaml")
    @Specification({
        "${net}/store.assert/client",
        "${app}/store.assert/server"})
    public void shouldIncrementCounterInTestStore() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.store.get.keys.yaml")
    @Specification({
        "${net}/store.assert/client",
        "${app}/store.assert/server"})
    public void shouldGetMultipleKeysFromTestStore() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.store.delete.keys.yaml")
    @Specification({
        "${net}/store.assert/client",
        "${app}/store.assert/server"})
    public void shouldDeleteMultipleKeysFromTestStore() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.store.replace.yaml")
    @Specification({
        "${net}/store.assert/client",
        "${app}/store.assert/server"})
    public void shouldReplaceValueInTestStore() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.store.assertions.atomic.yaml")
    @Specification({
        "${net}/store.assert/client",
        "${app}/store.assert/server"})
    public void shouldAssertAtomicOperationsInTestStore() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.store.expire.yaml")
    @Specification({
        "${net}/store.expire/client",
        "${app}/store.expire/server"})
    public void shouldExpireEntryInTestStore() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.store.touch.yaml")
    @Specification({
        "${net}/store.touch/client",
        "${app}/store.touch/server"})
    public void shouldKeepEntryReadablePastOriginalTtlWhenTouchedInTestStore() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.store.touch.absent.yaml")
    @Specification({
        "${net}/store.touch.absent/client",
        "${app}/store.touch.absent/server"})
    public void shouldNotFindAbsentEntryWhenTouchedInTestStore() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.store.touch.watch.yaml")
    @Specification({
        "${net}/store.touch.watch/client",
        "${app}/store.touch.watch/server"})
    public void shouldNotNotifyWatchWhenTouchedInTestStore() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.store.touch.expire.yaml")
    @Specification({
        "${net}/store.touch.expire/client",
        "${app}/store.touch.expire/server"})
    public void shouldExpireEntryAtNewDeadlineWhenTouchedInTestStore() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.store.touch.expired.yaml")
    @Specification({
        "${net}/store.touch.expired/client",
        "${app}/store.touch.expired/server"})
    public void shouldReportExpiryAndNotFindExpiredEntryWhenTouchedInTestStore() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.store.touch.shorter.yaml")
    @Specification({
        "${net}/store.touch.shorter/client",
        "${app}/store.touch.shorter/server"})
    public void shouldShortenCountdownWhenTouchedInTestStore() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.store.touch.persistent.yaml")
    @Specification({
        "${net}/store.touch.persistent/client",
        "${app}/store.touch.persistent/server"})
    public void shouldGiveTimeToLiveToEntryWithoutOneWhenTouchedInTestStore() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.store.expiration.assertions.yaml")
    @Specification({
        "${net}/store.assert/client",
        "${app}/store.assert/server"})
    public void shouldAssertExpirationInTestStore() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.store.expiration.put.yaml")
    @Specification({
        "${net}/store.expire/client",
        "${app}/store.expire/server"})
    public void shouldNotReportExpiryOfUntrackedPutInTestStore() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.store.expiration.put.if.absent.yaml")
    @Specification({
        "${net}/store.expire/client",
        "${app}/store.expire/server"})
    public void shouldNotReportExpiryOfUntrackedPutIfAbsentInTestStore() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.store.expiration.replace.yaml")
    @Specification({
        "${net}/store.expire/client",
        "${app}/store.expire/server"})
    public void shouldNotReportExpiryOfUntrackedReplaceInTestStore() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.store.expiration.touch.yaml")
    @Specification({
        "${net}/store.expire/client",
        "${app}/store.expire/server"})
    public void shouldKeepUntrackedWhenTouchedInTestStore() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.store.expiration.tracked.over.untracked.yaml")
    @Specification({
        "${net}/store.expire/client",
        "${app}/store.expire/server"})
    public void shouldReportExpiryOfTrackedWriteOverUntrackedEntryInTestStore() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.store.expiration.untracked.over.tracked.yaml")
    @Specification({
        "${net}/store.expire/client",
        "${app}/store.expire/server"})
    public void shouldNotReportExpiryOfUntrackedWriteOverTrackedEntryInTestStore() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.store.expiration.increment.yaml")
    @Specification({
        "${net}/store.expire/client",
        "${app}/store.expire/server"})
    public void shouldNotReportExpiryOfCounterInTestStore() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.store.expiration.increment.tracked.yaml")
    @Specification({
        "${net}/store.expire/client",
        "${app}/store.expire/server"})
    public void shouldNotReportExpiryOfIncrementedTrackedEntryInTestStore() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.binding.authorization.each.yaml")
    @Specification({
        "${net}/handshake.authorized/client",
        "${app}/handshake.authorized/server"
    })
    public void shouldAuthorizeEachBindingWithItsOwnOptions() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.binding.authorization.inherit.yaml")
    @Specification({
        "${net}/handshake/client",
        "${app}/handshake/server"
    })
    public void shouldNotInheritAuthorizationFromAnotherBinding() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.binding.authorization.inherit.options.yaml")
    @Specification({
        "${net}/handshake/client",
        "${app}/handshake/server"
    })
    public void shouldNotInheritAuthorizationWhenOnlyOtherOptionsAreConfigured() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.binding.authorization.reject.yaml")
    @Specification({
        "${net}/exchange.rejected/client",
        "${app}/exchange.rejected.authorized/server"
    })
    public void shouldAuthorizeStreamWithGuardOfBinding() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.binding.vault.each.yaml")
    @Specification({
        "${net}/handshake/client",
        "${app}/handshake/server"
    })
    public void shouldAssertVaultOfEachBinding() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.binding.credentials.encrypted.yaml")
    @Specification({
        "${net}/client.sent.data/client",
        "${app}/client.sent.data.authorized/server"
    })
    public void shouldAcceptCredentialsEncryptedUnderVaultKey() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.binding.credentials.encrypted.ciphertext.tampered.yaml")
    @Specification({
        "${net}/exchange.rejected/client",
        "${app}/handshake.authorized/server"
    })
    public void shouldResetWhenCredentialsEncryptedCiphertextTampered() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.binding.credentials.encrypted.aad.mismatch.yaml")
    @Specification({
        "${net}/exchange.rejected/client",
        "${app}/handshake.authorized/server"
    })
    public void shouldResetWhenCredentialsEncryptedHeaderBytesDifferFromAuthenticated() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.binding.credentials.encrypted.header.inexact.yaml")
    @Specification({
        "${net}/exchange.rejected/client",
        "${app}/handshake.authorized/server"
    })
    public void shouldResetWhenCredentialsEncryptedHeaderNotExact() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.binding.credentials.encrypted.alg.invalid.yaml")
    @Specification({
        "${net}/exchange.rejected/client",
        "${app}/handshake.authorized/server"
    })
    public void shouldResetWhenCredentialsEncryptedAlgorithmInvalid() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.binding.credentials.encrypted.enc.invalid.yaml")
    @Specification({
        "${net}/exchange.rejected/client",
        "${app}/handshake.authorized/server"
    })
    public void shouldResetWhenCredentialsEncryptedEncryptionInvalid() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.binding.credentials.encrypted.key.unknown.yaml")
    @Specification({
        "${net}/exchange.rejected/client",
        "${app}/handshake.authorized/server"
    })
    public void shouldResetWhenCredentialsEncryptedKeyUnknownToVault() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.binding.credentials.encrypted.parts.invalid.yaml")
    @Specification({
        "${net}/exchange.rejected/client",
        "${app}/handshake.authorized/server"
    })
    public void shouldResetWhenCredentialsEncryptedPartsInvalid() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.binding.credentials.encrypted.plaintext.differs.yaml")
    @Specification({
        "${net}/exchange.rejected/client",
        "${app}/handshake.authorized/server"
    })
    public void shouldResetWhenCredentialsEncryptedPlaintextDiffers() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.binding.credentials.encrypted.key.forged.yaml")
    @Specification({
        "${net}/exchange.rejected/client",
        "${app}/handshake.authorized/server"
    })
    public void shouldResetWhenCredentialsEncryptedKeyForged() throws Exception
    {
        k3po.finish();
    }
}
