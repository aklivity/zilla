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
package io.aklivity.zilla.specs.binding.http.streams.network.rfc7540;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.junit.rules.RuleChain.outerRule;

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
        .addScriptRoot("net", "io/aklivity/zilla/specs/binding/http/streams/network/rfc7540/message.format");

    private final TestRule timeout = new DisableOnDebug(new Timeout(10, SECONDS));

    @Rule
    public final TestRule chain = outerRule(k3po).around(timeout);

    @Test
    @Specification({
        "${net}/continuation.frames/client",
        "${net}/continuation.frames/server",
    })
    public void continuationFrames() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/dynamic.table.requests/client",
        "${net}/dynamic.table.requests/server",
    })
    public void dynamicTableRequests() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/server.max.frame.size/client",
        "${net}/server.max.frame.size/server",
    })
    public void serverMaxFrameSize() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/client.max.frame.size/client",
        "${net}/client.max.frame.size/server",
    })
    public void clientMaxFrameSize() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/max.frame.size.error/client",
        "${net}/max.frame.size.error/server",
    })
    public void maxFrameSizeError() throws Exception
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
        "${net}/ping.frame.size.error/client",
        "${net}/ping.frame.size.error/server"
    })
    public void pingFrameSizeError() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/connection.window.frame.size.error/client",
        "${net}/connection.window.frame.size.error/server"
    })
    public void connectionWindowFrameSizeError() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/window.frame.size.error/client",
        "${net}/window.frame.size.error/server"
    })
    public void windowFrameSizeError() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/rst.stream.frame.size.error/client",
        "${net}/rst.stream.frame.size.error/server"
    })
    public void rstStreanFrameSizeError() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/priority.frame.size.error/client",
        "${net}/priority.frame.size.error/server"
    })
    public void priorityFrameSizeError() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/max.zilla.data.frame.size/client",
        "${net}/max.zilla.data.frame.size/server",
    })
    public void maxZillaDataFrameSize() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/connection.headers/client",
        "${net}/connection.headers/server",
    })
    public void connectionHeaders() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/stream.id.order/client",
        "${net}/stream.id.order/server",
    })
    public void streamIdOrder() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/invalid.hpack.index/client",
        "${net}/invalid.hpack.index/server",
    })
    public void invalidHpackIndex() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/data.padding.length.error/client",
        "${net}/data.padding.length.error/server",
    })
    public void shouldDataPaddingLengthError() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/client.data.padding.length.error/client",
        "${net}/client.data.padding.length.error/server",
    })
    public void shouldClientDataPaddingLengthError() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/window.update.overflow.error/client",
        "${net}/window.update.overflow.error/server"
    })
    public void shouldWindowUpdateOverflowError() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/client.window.update.overflow.error/client",
        "${net}/client.window.update.overflow.error/server"
    })
    public void shouldClientWindowUpdateOverflowError() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/request.trailer/client",
        "${net}/request.trailer/server"
    })
    public void shouldForwardRequestTrailer() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/request.with.duplicate.headers/client",
        "${net}/request.with.duplicate.headers/server"
    })
    public void requestWithDuplicateHeaders() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/response.with.duplicate.headers/client",
        "${net}/response.with.duplicate.headers/server"
    })
    public void responseWithDuplicateHeaders() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/reject.request.header.value.with.crlf/client",
        "${net}/reject.request.header.value.with.crlf/server",
    })
    public void shouldRejectRequestHeaderValueWithCrlf() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/reject.request.header.value.with.lf/client",
        "${net}/reject.request.header.value.with.lf/server",
    })
    public void shouldRejectRequestHeaderValueWithLf() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/reject.request.header.value.with.nul/client",
        "${net}/reject.request.header.value.with.nul/server",
    })
    public void shouldRejectRequestHeaderValueWithNul() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/reject.request.header.value.with.leading.whitespace/client",
        "${net}/reject.request.header.value.with.leading.whitespace/server",
    })
    public void shouldRejectRequestHeaderValueWithLeadingWhitespace() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/reject.request.header.value.with.trailing.whitespace/client",
        "${net}/reject.request.header.value.with.trailing.whitespace/server",
    })
    public void shouldRejectRequestHeaderValueWithTrailingWhitespace() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/reject.request.header.name.with.crlf/client",
        "${net}/reject.request.header.name.with.crlf/server",
    })
    public void shouldRejectRequestHeaderNameWithCrlf() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/reject.request.header.name.with.space/client",
        "${net}/reject.request.header.name.with.space/server",
    })
    public void shouldRejectRequestHeaderNameWithSpace() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/reject.request.method.with.crlf/client",
        "${net}/reject.request.method.with.crlf/server",
    })
    public void shouldRejectRequestMethodWithCrlf() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/reject.request.method.with.space/client",
        "${net}/reject.request.method.with.space/server",
    })
    public void shouldRejectRequestMethodWithSpace() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/reject.request.authority.with.crlf/client",
        "${net}/reject.request.authority.with.crlf/server",
    })
    public void shouldRejectRequestAuthorityWithCrlf() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/reject.request.scheme.with.crlf/client",
        "${net}/reject.request.scheme.with.crlf/server",
    })
    public void shouldRejectRequestSchemeWithCrlf() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/reject.request.transfer.encoding/client",
        "${net}/reject.request.transfer.encoding/server",
    })
    public void shouldRejectRequestTransferEncoding() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/reject.request.keep.alive/client",
        "${net}/reject.request.keep.alive/server",
    })
    public void shouldRejectRequestKeepAlive() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/reject.request.proxy.connection/client",
        "${net}/reject.request.proxy.connection/server",
    })
    public void shouldRejectRequestProxyConnection() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/reject.request.upgrade/client",
        "${net}/reject.request.upgrade/server",
    })
    public void shouldRejectRequestUpgrade() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/reject.request.trailer.value.with.crlf/client",
        "${net}/reject.request.trailer.value.with.crlf/server",
    })
    public void shouldRejectRequestTrailerValueWithCrlf() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/reject.request.trailer.name.with.crlf/client",
        "${net}/reject.request.trailer.name.with.crlf/server",
    })
    public void shouldRejectRequestTrailerNameWithCrlf() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/reject.response.header.value.with.crlf/client",
        "${net}/reject.response.header.value.with.crlf/server",
    })
    public void shouldRejectResponseHeaderValueWithCrlf() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/reject.response.header.name.with.crlf/client",
        "${net}/reject.response.header.name.with.crlf/server",
    })
    public void shouldRejectResponseHeaderNameWithCrlf() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/reject.response.header.value.with.nul/client",
        "${net}/reject.response.header.value.with.nul/server",
    })
    public void shouldRejectResponseHeaderValueWithNul() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/reject.response.transfer.encoding/client",
        "${net}/reject.response.transfer.encoding/server",
    })
    public void shouldRejectResponseTransferEncoding() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/reject.response.trailer.value.with.crlf/client",
        "${net}/reject.response.trailer.value.with.crlf/server",
    })
    public void shouldRejectResponseTrailerValueWithCrlf() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/reject.request.hpack.index.overflow/client",
        "${net}/reject.request.hpack.index.overflow/server"
    })
    public void shouldRejectRequestHpackIndexOverflow() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/reject.response.hpack.index.overflow/client",
        "${net}/reject.response.hpack.index.overflow/server"
    })
    public void shouldRejectResponseHpackIndexOverflow() throws Exception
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
