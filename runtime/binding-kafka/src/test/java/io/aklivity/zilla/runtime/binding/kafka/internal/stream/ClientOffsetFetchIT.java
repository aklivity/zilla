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
package io.aklivity.zilla.runtime.binding.kafka.internal.stream;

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

public class ClientOffsetFetchIT
{
    private final K3poRule k3po = new K3poRule()
        .addScriptRoot("net", "io/aklivity/zilla/specs/binding/kafka/streams/network/offset.fetch.v6")
        .addScriptRoot("app", "io/aklivity/zilla/specs/binding/kafka/streams/application/offset.fetch");

    private final TestRule timeout = new DisableOnDebug(new Timeout(15, SECONDS));

    private final EngineRule engine = new EngineRule()
        .directory("target/zilla-itests")
        .countersBufferCapacity(8192)
        .configurationRoot("io/aklivity/zilla/specs/binding/kafka/config")
        .external("net0")
        .clean();

    @Rule
    public final TestRule chain = outerRule(engine).around(k3po).around(timeout);


    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/topic.offset.info/client",
        "${net}/topic.offset.info/server"})
    public void shouldFetchPartitionLastCommittedOffset() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/topic.offset.info/client",
        "${net}/topic.offset.info.fragmented/server"})
    public void shouldFetchPartitionLastCommittedOffsetFragmentedResponse() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/topic.offset.no.partition/client",
        "${net}/topic.offset.no.partition/server"})
    public void shouldRejectPartitionOffsetOnNoPartition() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/topic.offset.info.incomplete/client",
        "${net}/topic.offset.info.incomplete/server"})
    public void shouldReceiveTopicOffsetInfoIncomplete() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Configure(name = ENGINE_BUFFER_SLOT_CAPACITY_NAME, value = "512")
    @Specification({
        "${app}/abort.during.response/client",
        "${net}/abort.during.response/server"})
    public void shouldAbortDuringResponse() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/topic.offset.info/client",
        "${net}/retry.coordinator.load.in.progress/server"})
    public void shouldRetryCoordinatorLoadInProgress() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/topic.offset.info/client",
        "${net}/retry.coordinator.not.available/server"})
    public void shouldRetryCoordinatorNotAvailable() throws Exception
    {
        k3po.finish();
    }
}
