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
package io.aklivity.zilla.specs.binding.http.streams.application.rfc7230;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.junit.rules.RuleChain.outerRule;

import org.junit.Ignore;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.DisableOnDebug;
import org.junit.rules.TestRule;
import org.junit.rules.Timeout;

import io.aklivity.k3po.runtime.junit.annotation.Specification;
import io.aklivity.k3po.runtime.junit.rules.K3poRule;

public class MessageFormatIT
{
    private final K3poRule k3po = new K3poRule()
        .addScriptRoot("app", "io/aklivity/zilla/specs/binding/http/streams/application/rfc7230/message.format");

    private final TestRule timeout = new DisableOnDebug(new Timeout(5, SECONDS));

    @Rule
    public final TestRule chain = outerRule(k3po).around(timeout);

    @Test
    @Specification({
        "${app}/request.with.headers/client",
        "${app}/request.with.headers/server" })
    public void requestWithHeaders() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/request.with.headers.override/client",
        "${app}/request.with.headers.override/server" })
    public void requestWithHeadersOverride() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/request.with.content.length/client",
        "${app}/request.with.content.length/server" })
    public void requestWithContentLength() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/request.with.content.length.shared.budget/client",
        "${app}/request.with.content.length.shared.budget/server" })
    public void requestWithContentLengthSharedBudget() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/response.with.headers/client",
        "${app}/response.with.headers/server" })
    public void responseWithHeaders() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/response.with.content.length/client",
        "${app}/response.with.content.length/server" })
    public void responseWithContentLength() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/response.with.alt.svc.placeholder/client",
        "${app}/response.with.alt.svc.placeholder/server" })
    public void responseWithAltSvcPlaceholder() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/response.with.alt.svc.explicit/client",
        "${app}/response.with.alt.svc.explicit/server" })
    public void responseWithAltSvcExplicit() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/request.with.extra.CRLF.before.request.line/client",
        "${app}/request.with.extra.CRLF.before.request.line/server" })
    public void robustServerShouldAllowExtraCRLFBeforeRequestLine() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/post.request.with.no.content/client",
        "${app}/post.request.with.no.content/server" })
    public void postRequestWithNoContent() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/head.request.and.response/client",
        "${app}/head.request.and.response/server" })
    public void headRequestAndResponse() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/head.request.and.response.with.content.length/client",
        "${app}/head.request.and.response.with.content.length/server" })
    public void headRequestAndResponseWithContentLength() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/gateway.must.reject.request.with.multiple.different.content.length/client",
        "${app}/gateway.must.reject.request.with.multiple.different.content.length/gateway",
        "${app}/gateway.must.reject.request.with.multiple.different.content.length/server" })
    @Ignore("proxy tests not tests implemented")
    public void gatewayMustRejectResponseWithMultipleDifferentContentLength() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/on.response.proxy.must.remove.space.in.header.with.space.between.header.name.and.colon/client",
        "${app}/on.response.proxy.must.remove.space.in.header.with.space.between.header.name.and.colon/server",
        "${app}/on.response.proxy.must.remove.space.in.header.with.space.between.header.name.and.colon/proxy" })
    @Ignore("proxy tests not tests implemented")
    public void onResponseProxyMustRemoveSpaceInHeaderWithSpaceBetweenHeaderNameAndColon() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/proxy.gets.response.with.multiple.content.lengths/client",
        "${app}/proxy.gets.response.with.multiple.content.lengths/server" })
    @Ignore("proxy tests not tests implemented")
    public void proxyGetsResponseWithMultipleContentLengths() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/proxy.or.gateway.must.reject.obs.in.header.value/client",
        "${app}/proxy.or.gateway.must.reject.obs.in.header.value/server" })
    @Ignore("proxy tests not tests implemented")
    public void proxyOrGatewayMustRejectOBSInHeaderValue() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/proxy.should.preserve.unrecognized.headers/client",
        "${app}/proxy.should.preserve.unrecognized.headers/server",
        "${app}/proxy.should.preserve.unrecognized.headers/proxy" })
    @Ignore("proxy tests not tests implemented")
    public void proxyShouldPreserveUnrecognizedHeaders() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/response.start.line.invalid/client",
        "${app}/response.start.line.invalid/server" })
    public void shouldRejectResponseWithInvalidStartLine() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/response.header.line.invalid/client",
        "${app}/response.header.line.invalid/server" })
    public void shouldRejectResponseWithInvalidHeaderLine() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/response.chunk.header.invalid/client",
        "${app}/response.chunk.header.invalid/server" })
    public void shouldRejectResponseWithInvalidChunkHeader() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/request.with.content.length.exceeded/client",
        "${app}/request.with.content.length.exceeded/server"})
    public void shouldRequestWithContentLengthExceeded() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/request.with.content.length.incomplete/client",
        "${app}/request.with.content.length.incomplete/server"})
    public void shouldRequestWithContentLengthIncomplete() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/reject.request.header.value.with.crlf/client",
        "${app}/reject.request.header.value.with.crlf/server" })
    public void shouldRejectRequestHeaderValueWithCrlf() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/reject.request.header.name.with.crlf/client",
        "${app}/reject.request.header.name.with.crlf/server" })
    public void shouldRejectRequestHeaderNameWithCrlf() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/reject.request.method.with.crlf/client",
        "${app}/reject.request.method.with.crlf/server" })
    public void shouldRejectRequestMethodWithCrlf() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/reject.request.path.with.crlf/client",
        "${app}/reject.request.path.with.crlf/server" })
    public void shouldRejectRequestPathWithCrlf() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/reject.request.authority.with.crlf/client",
        "${app}/reject.request.authority.with.crlf/server" })
    public void shouldRejectRequestAuthorityWithCrlf() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/reject.response.header.value.with.crlf/client",
        "${app}/reject.response.header.value.with.crlf/server"
    })
    public void shouldRejectResponseHeaderValueWithCrlf() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/reject.response.header.name.with.crlf/client",
        "${app}/reject.response.header.name.with.crlf/server"
    })
    public void shouldRejectResponseHeaderNameWithCrlf() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/reject.response.header.value.with.nul/client",
        "${app}/reject.response.header.value.with.nul/server"
    })
    public void shouldRejectResponseHeaderValueWithNul() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/reject.response.status.with.crlf/client",
        "${app}/reject.response.status.with.crlf/server"
    })
    public void shouldRejectResponseStatusWithCrlf() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/reject.response.trailer.value.with.crlf/client",
        "${app}/reject.response.trailer.value.with.crlf/server"
    })
    public void shouldRejectResponseTrailerValueWithCrlf() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/reject.response.content.length.invalid/client",
        "${app}/reject.response.content.length.invalid/server"
    })
    public void shouldRejectResponseContentLengthInvalid() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/reject.response.content.length.overflow/client",
        "${app}/reject.response.content.length.overflow/server"
    })
    public void shouldRejectResponseContentLengthOverflow() throws Exception
    {
        k3po.finish();
    }
}
