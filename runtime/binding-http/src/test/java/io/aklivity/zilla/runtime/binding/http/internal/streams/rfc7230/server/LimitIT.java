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
package io.aklivity.zilla.runtime.binding.http.internal.streams.rfc7230.server;

import static io.aklivity.zilla.runtime.binding.http.internal.HttpConfiguration.HTTP_SERVER_HEADER;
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

public class LimitIT
{
    private final K3poRule k3po = new K3poRule()
        .addScriptRoot("net", "io/aklivity/zilla/specs/binding/http/streams/network/rfc7230/limit")
        .addScriptRoot("app", "io/aklivity/zilla/specs/binding/http/streams/application/rfc7230/limit");

    private final TestRule timeout = new DisableOnDebug(new Timeout(10, SECONDS));

    private final EngineRule engine = new EngineRule()
        .directory("target/zilla-itests")
        .countersBufferCapacity(8192)
        .configure(HTTP_SERVER_HEADER, "Zilla")
        .configurationRoot("io/aklivity/zilla/specs/binding/http/config/v1.1")
        .external("app0")
        .external("app1")
        .clean();

    @Rule
    public final TestRule chain = outerRule(engine).around(k3po).around(timeout);

    @Test
    @Configuration("server.limited.yaml")
    @Specification({
        "${net}/request.refused/client",
    })
    public void shouldRefuseRequest() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.limited.yaml")
    @Specification({
        "${net}/request.refused.after.limit.reached/client",
        "${app}/request.refused.after.limit.reached/server",
    })
    public void shouldRefuseRequestAfterLimitReached() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.limited.yaml")
    @Specification({
        "${net}/request.refused.after.bytes.consumed/client",
        "${app}/request.refused.after.bytes.consumed/server",
    })
    public void shouldRefuseRequestAfterBytesConsumed() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.limited.yaml")
    @Specification({
        "${net}/request.falls.through.to.next.route/client",
        "${app}/request.falls.through.to.next.route/server",
    })
    public void shouldFallThroughToNextRoute() throws Exception
    {
        k3po.finish();
    }
}
