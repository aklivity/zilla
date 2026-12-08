/*
 * Copyright 2021-2026 Aklivity Inc
 *
 * Licensed under the Aklivity Community License (the "License"); you may not use
 * this file except in compliance with the License.  You may obtain a copy of the
 * License at
 *
 *   https://www.aklivity.io/aklivity-community-license/
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS, WITHOUT
 * WARRANTIES OF ANY KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations under the License.
 */
package io.aklivity.zilla.runtime.binding.kafka.grpc.internal.bench;

enum Rpc
{
    UNARY("EchoUnary", 1, 1, false),
    CLIENT_STREAM("EchoClientStream", 3, 1, false),
    SERVER_STREAM("EchoServerStream", 1, 3, false),
    BIDI_STREAM("EchoBidiStream", 3, 3, true);

    static final String SERVICE = "example.EchoService";

    final String method;
    final int requests;
    final int responses;
    final boolean echo;

    Rpc(
        String method,
        int requests,
        int responses,
        boolean echo)
    {
        this.method = method;
        this.requests = requests;
        this.responses = responses;
        this.echo = echo;
    }
}
