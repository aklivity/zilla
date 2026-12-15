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
package io.aklivity.zilla.specs.binding.http.streams.network.rfc7230;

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
        .addScriptRoot("net", "io/aklivity/zilla/specs/binding/http/streams/network/rfc7230/message.format");

    private final TestRule timeout = new DisableOnDebug(new Timeout(10, SECONDS));

    @Rule
    public final TestRule chain = outerRule(k3po).around(timeout);

    @Test
    @Specification({
        "${net}/request.with.headers/client",
        "${net}/request.with.headers/server" })
    public void requestWithHeaders() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/request.with.content.length/client",
        "${net}/request.with.content.length/server" })
    public void requestWithContentLength() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/response.with.headers/client",
        "${net}/response.with.headers/server" })
    public void responseWithHeaders() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/response.with.content.length/client",
        "${net}/response.with.content.length/server" })
    public void responseWithContentLength() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/response.with.alt.svc.placeholder/client",
        "${net}/response.with.alt.svc.placeholder/server" })
    public void responseWithAltSvcPlaceholder() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/response.with.alt.svc.explicit/client",
        "${net}/response.with.alt.svc.explicit/server" })
    public void responseWithAltSvcExplicit() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/invalid.request.whitespace.after.start.line/client",
        "${net}/invalid.request.whitespace.after.start.line/server" })
    public void invalidRequestWhitespaceAfterStartLine() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/request.with.lowercase.method/client",
        "${net}/request.with.lowercase.method/server" })
    public void requestWithLowercaseMethod() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/request.with.whitespace.separated.start.line/client",
        "${net}/request.with.whitespace.separated.start.line/server" })
    public void requestWithWhitespaceSeparatedStartLine() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/request.with.whitespace.before.header.value/client",
        "${net}/request.with.whitespace.before.header.value/server" })
    public void requestWithWhitespaceBeforeHeaderValue() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/request.with.mixed.case.header.name/client",
        "${net}/request.with.mixed.case.header.name/server" })
    public void requestWithMixedCaseHeaderName() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/invalid.request.missing.target/client",
        "${net}/invalid.request.missing.target/server" })
    public void invalidRequestMissingTarget() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/invalid.request.not.http/client",
        "${net}/invalid.request.not.http/server" })
    public void invalidRequestNotHttp() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/request.with.unimplemented.method/client",
        "${net}/request.with.unimplemented.method/server" })
    public void requestWithUnimplementedMethod() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/incomplete.request.with.unimplemented.method/client",
        "${net}/incomplete.request.with.unimplemented.method/server" })
    public void incompleteRequestWithUnimplementedMethod() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/request.with.extra.CRLF.before.request.line/client",
        "${net}/request.with.extra.CRLF.before.request.line/server" })
    public void robustServerShouldAllowExtraCRLFBeforeRequestLine() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/request.with.start.line.too.long/client",
        "${net}/request.with.start.line.too.long/server" })
    public void requestWithStartLineTooLong() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/invalid.request.space.before.colon.in.header/client",
        "${net}/invalid.request.space.before.colon.in.header/server" })
    public void invalidRequestSpaceBeforeColonInHeader() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/request.with.obsolete.line.folding/client",
        "${net}/request.with.obsolete.line.folding/server" })
    public void requestWithObsoleteLineFolding() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/request.with.header.value.too.long/client",
        "${net}/request.with.header.value.too.long/server" })
    public void requestWithHeaderValueTooLong() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/request.with.unknown.transfer.encoding/client",
        "${net}/request.with.unknown.transfer.encoding/server" })
    public void requestWithUnknownTransferEncoding() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/post.request.with.no.content/client",
        "${net}/post.request.with.no.content/server" })
    public void postRequestWithNoContent() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/head.request.and.response/client",
        "${net}/head.request.and.response/server" })
    public void headRequestAndResponse() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/head.request.and.response.with.content.length/client",
        "${net}/head.request.and.response.with.content.length/server" })
    public void headRequestAndResponseWithContentLength() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/invalid.request.multiple.content.lengths/client",
        "${net}/invalid.request.multiple.content.lengths/server" })
    public void invalidRequestMultipleContentLengths() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/gateway.must.reject.request.with.multiple.different.content.length/client",
        "${net}/gateway.must.reject.request.with.multiple.different.content.length/gateway",
        "${net}/gateway.must.reject.request.with.multiple.different.content.length/server" })
    @Ignore("proxy tests not tests implemented")
    public void gatewayMustRejectResponseWithMultipleDifferentContentLength() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/on.response.proxy.must.remove.space.in.header.with.space.between.header.name.and.colon/client",
        "${net}/on.response.proxy.must.remove.space.in.header.with.space.between.header.name.and.colon/server",
        "${net}/on.response.proxy.must.remove.space.in.header.with.space.between.header.name.and.colon/proxy" })
    @Ignore("proxy tests not tests implemented")
    public void onResponseProxyMustRemoveSpaceInHeaderWithSpaceBetweenHeaderNameAndColon() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/proxy.or.gateway.must.reject.obs.in.header.value/client",
        "${net}/proxy.or.gateway.must.reject.obs.in.header.value/server" })
    @Ignore("proxy tests not tests implemented")
    public void proxyOrGatewayMustRejectOBSInHeaderValue() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/proxy.should.preserve.unrecognized.headers/client",
        "${net}/proxy.should.preserve.unrecognized.headers/server",
        "${net}/proxy.should.preserve.unrecognized.headers/proxy" })
    @Ignore("proxy tests not tests implemented")
    public void proxyShouldPreserveUnrecognizedHeaders() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/response.start.line.invalid/client",
        "${net}/response.start.line.invalid/server" })
    public void shouldRejectResponseWithInvalidStartLine() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/response.header.line.invalid/client",
        "${net}/response.header.line.invalid/server" })
    public void shouldRejectResponseWithInvalidHeaderLine() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/response.chunk.header.invalid/client",
        "${net}/response.chunk.header.invalid/server" })
    public void shouldRejectResponseWithInvalidChunkHeader() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/request.with.content.length.exceeded/client",
        "${net}/request.with.content.length.exceeded/server"})
    public void shouldRequestWithContentLengthExceeded() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/request.with.content.length.incomplete/client",
        "${net}/request.with.content.length.incomplete/server"})
    public void shouldRequestWithContentLengthIncomplete() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/response.with.whitespace.separated.status.line/client",
        "${net}/response.with.whitespace.separated.status.line/server" })
    public void responseWithWhitespaceSeparatedStatusLine() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/response.with.whitespace.before.header.value/client",
        "${net}/response.with.whitespace.before.header.value/server" })
    public void responseWithWhitespaceBeforeHeaderValue() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/response.with.mixed.case.header.name/client",
        "${net}/response.with.mixed.case.header.name/server" })
    public void responseWithMixedCaseHeaderName() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/response.with.empty.reason.phrase/client",
        "${net}/response.with.empty.reason.phrase/server" })
    public void responseWithEmptyReasonPhrase() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/request.with.vertical.whitespace.before.header.value/client",
        "${net}/request.with.vertical.whitespace.before.header.value/server" })
    public void requestWithVerticalWhitespaceBeforeHeaderValue() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/reject.request.content.length.zero.with.transfer.encoding/client",
        "${net}/reject.request.content.length.zero.with.transfer.encoding/server" })
    public void shouldRejectRequestContentLengthZeroWithTransferEncoding() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/reject.request.transfer.encoding.with.content.length.zero/client",
        "${net}/reject.request.transfer.encoding.with.content.length.zero/server" })
    public void shouldRejectRequestTransferEncodingWithContentLengthZero() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/reject.request.content.length.zero.with.content.length/client",
        "${net}/reject.request.content.length.zero.with.content.length/server" })
    public void shouldRejectRequestContentLengthZeroWithContentLength() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/reject.request.header.value.with.crlf/client",
        "${net}/reject.request.header.value.with.crlf/server" })
    public void shouldRejectRequestHeaderValueWithCrlf() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/reject.request.header.name.with.crlf/client",
        "${net}/reject.request.header.name.with.crlf/server" })
    public void shouldRejectRequestHeaderNameWithCrlf() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/reject.request.method.with.crlf/client",
        "${net}/reject.request.method.with.crlf/server" })
    public void shouldRejectRequestMethodWithCrlf() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/reject.request.path.with.crlf/client",
        "${net}/reject.request.path.with.crlf/server" })
    public void shouldRejectRequestPathWithCrlf() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/reject.request.authority.with.crlf/client",
        "${net}/reject.request.authority.with.crlf/server" })
    public void shouldRejectRequestAuthorityWithCrlf() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/reject.response.header.value.with.crlf/client",
        "${net}/reject.response.header.value.with.crlf/server"
    })
    public void shouldRejectResponseHeaderValueWithCrlf() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/reject.response.header.name.with.crlf/client",
        "${net}/reject.response.header.name.with.crlf/server"
    })
    public void shouldRejectResponseHeaderNameWithCrlf() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/reject.response.header.value.with.nul/client",
        "${net}/reject.response.header.value.with.nul/server"
    })
    public void shouldRejectResponseHeaderValueWithNul() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/reject.response.status.with.crlf/client",
        "${net}/reject.response.status.with.crlf/server"
    })
    public void shouldRejectResponseStatusWithCrlf() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/reject.response.trailer.value.with.crlf/client",
        "${net}/reject.response.trailer.value.with.crlf/server"
    })
    public void shouldRejectResponseTrailerValueWithCrlf() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/reject.request.content.length.invalid/client",
        "${net}/reject.request.content.length.invalid/server"
    })
    public void shouldRejectRequestContentLengthInvalid() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/reject.request.content.length.overflow/client",
        "${net}/reject.request.content.length.overflow/server"
    })
    public void shouldRejectRequestContentLengthOverflow() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/reject.response.content.length.invalid/client",
        "${net}/reject.response.content.length.invalid/server"
    })
    public void shouldRejectResponseContentLengthInvalid() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/reject.response.content.length.overflow/client",
        "${net}/reject.response.content.length.overflow/server"
    })
    public void shouldRejectResponseContentLengthOverflow() throws Exception
    {
        k3po.finish();
    }
}
