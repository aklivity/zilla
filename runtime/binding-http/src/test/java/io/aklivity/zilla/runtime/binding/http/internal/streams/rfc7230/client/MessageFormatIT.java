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
package io.aklivity.zilla.runtime.binding.http.internal.streams.rfc7230.client;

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
import io.aklivity.zilla.runtime.engine.test.EngineRule;
import io.aklivity.zilla.runtime.engine.test.annotation.Configuration;

public class MessageFormatIT
{
    private final K3poRule k3po = new K3poRule()
        .addScriptRoot("net", "io/aklivity/zilla/specs/binding/http/streams/network/rfc7230/message.format")
        .addScriptRoot("app", "io/aklivity/zilla/specs/binding/http/streams/application/rfc7230/message.format");

    private final TestRule timeout = new DisableOnDebug(new Timeout(10, SECONDS));

    private final EngineRule engine = new EngineRule()
        .directory("target/zilla-itests")
        .countersBufferCapacity(8192)
        .configurationRoot("io/aklivity/zilla/specs/binding/http/config/v1.1")
        .external("net0")
        .clean();

    @Rule
    public final TestRule chain = outerRule(engine).around(k3po).around(timeout);

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/request.with.headers/client",
        "${net}/request.with.headers/server" })
    public void requestWithHeaders() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/request.with.content.length/client",
        "${net}/request.with.content.length/server" })
    public void requestWithContentLength() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/response.with.headers/client",
        "${net}/response.with.headers/server" })
    public void responseWithHeaders() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/response.with.content.length/client",
        "${net}/response.with.content.length/server" })
    public void responseWithContentLength() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/post.request.with.no.content/client",
        "${net}/post.request.with.no.content/server" })
    public void postRequestWithNoContent() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/head.request.and.response/client",
        "${net}/head.request.and.response/server" })
    public void headRequestAndResponse() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/head.request.and.response.with.content.length/client",
        "${net}/head.request.and.response.with.content.length/server" })
    public void headRequestAndResponseWithContentLength() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/on.response.proxy.must.remove.space.in.header.with.space.between.header.name.and.colon/client",
        "${net}/on.response.proxy.must.remove.space.in.header.with.space.between.header.name.and.colon/server",
        "${proxy}/on.response.proxy.must.remove.space.in.header.with.space.between.header.name.and.colon/proxy" })
    @Ignore("proxy tests not tests implemented")
    public void onResponseProxyMustRemoveSpaceInHeaderWithSpaceBetweenHeaderNameAndColon() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/proxy.gets.response.with.multiple.content.lengths/client",
        "${net}/proxy.gets.response.with.multiple.content.lengths/server" })
    @Ignore("proxy tests not tests implemented")
    public void proxyGetsResponseWithMultipleContentLengths() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/proxy.or.gateway.must.reject.obs.in.header.value/client",
        "${net}/proxy.or.gateway.must.reject.obs.in.header.value/server" })
    @Ignore("proxy tests not tests implemented")
    public void proxyOrGatewayMustRejectOBSInHeaderValue() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/proxy.should.preserve.unrecognized.headers/client",
        "${net}/proxy.should.preserve.unrecognized.headers/server",
        "${proxy}/proxy.should.preserve.unrecognized.headers/proxy" })
    @Ignore("proxy tests not tests implemented")
    public void proxyShouldPreserveUnrecognizedHeaders() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/response.start.line.invalid/client",
        "${net}/response.start.line.invalid/server" })
    public void shouldRejectResponseWithInvalidStartLine() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/response.header.line.invalid/client",
        "${net}/response.header.line.invalid/server" })
    public void shouldRejectResponseWithInvalidHeaderLine() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/response.chunk.header.invalid/client",
        "${net}/response.chunk.header.invalid/server" })
    public void shouldRejectResponseWithInvalidChunkHeader() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/request.with.content.length.exceeded/client",
        "${net}/request.with.content.length.exceeded/server" })
    public void shouldRequestWithContentLengthExceeded() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/request.with.content.length.incomplete/client",
        "${net}/request.with.content.length.incomplete/server" })
    public void shouldRequestWithContentLengthIncomplete() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/response.with.headers/client",
        "${net}/response.with.whitespace.separated.status.line/server" })
    public void responseWithWhitespaceSeparatedStatusLine() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/response.with.headers/client",
        "${net}/response.with.whitespace.before.header.value/server" })
    public void responseWithWhitespaceBeforeHeaderValue() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/response.with.headers/client",
        "${net}/response.with.mixed.case.header.name/server" })
    public void responseWithMixedCaseHeaderName() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/response.with.headers/client",
        "${net}/response.with.empty.reason.phrase/server" })
    public void responseWithEmptyReasonPhrase() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/reject.request.header.value.with.crlf/client",
        "${net}/reject.request.header.value.with.crlf/server" })
    public void shouldRejectRequestHeaderValueWithCrlf() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/reject.request.header.name.with.crlf/client",
        "${net}/reject.request.header.name.with.crlf/server" })
    public void shouldRejectRequestHeaderNameWithCrlf() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/reject.request.method.with.crlf/client",
        "${net}/reject.request.method.with.crlf/server" })
    public void shouldRejectRequestMethodWithCrlf() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/reject.request.path.with.crlf/client",
        "${net}/reject.request.path.with.crlf/server" })
    public void shouldRejectRequestPathWithCrlf() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.exit.yaml")
    @Specification({
        "${app}/reject.request.authority.with.crlf/client",
        "${net}/reject.request.authority.with.crlf/server" })
    public void shouldRejectRequestAuthorityWithCrlf() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/reject.response.content.length.invalid/client",
        "${net}/reject.response.content.length.invalid/server" })
    public void shouldRejectResponseContentLengthInvalid() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/reject.response.content.length.overflow/client",
        "${net}/reject.response.content.length.overflow/server" })
    public void shouldRejectResponseContentLengthOverflow() throws Exception
    {
        k3po.finish();
    }
}
